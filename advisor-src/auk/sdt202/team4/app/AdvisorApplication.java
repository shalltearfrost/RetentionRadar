package auk.sdt202.team4.app;

import auk.sdt202.team4.app.RetentionRadarApp.TrainingSession;
import auk.sdt202.team4.app.Watchlist.Entry;
import auk.sdt202.team4.optimization.GradientDescent;
import auk.sdt202.team4.optimization.StopReason;
import java.util.List;
import java.util.Comparator;
import java.util.Locale;
import java.nio.file.Path;
import javafx.application.Application;
import javafx.application.Platform;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.Label;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.TextField;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.Menu;
import javafx.scene.control.MenuBar;
import javafx.scene.control.MenuItem;
import javafx.scene.layout.VBox;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.Priority;
import javafx.stage.Stage;
import javafx.stage.FileChooser;
import javax.swing.JFrame;
import javax.swing.SwingUtilities;

public final class AdvisorApplication extends Application {
    private static final double REVIEW_THRESHOLD = 0.5;
    private static final Path NAMED_DEMO = Path.of("data", "students-demo-with-names.csv");

    private final Label status = new Label();
    private final Label details = new Label();
    private final ListView<Entry> reviews = new ListView<>();
    private final MenuItem debug = new MenuItem("Debug Mode");
    private final MenuItem loadDataset = new MenuItem("Load Dataset…");
    private final Button recalculate = new Button("Recalculate");
    private final TextField search = new TextField();
    private final ComboBox<String> sort = new ComboBox<>();
    private final ComboBox<String> riskFilter = new ComboBox<>();
    private List<Entry> scoredEntries = List.of();
    private Task<ScoredDataset> pending;
    private TrainingSession activeSession;
    private JFrame debugWindow; // Accessed only from the Swing event thread.
    private RetentionRadarGui debugGui; // Accessed only from the Swing event thread.

    private record ScoredDataset(TrainingSession session, List<Entry> entries) {}

    @Override
    public void start(Stage stage) {
        Menu files = new Menu("Files");
        files.getItems().add(loadDataset);
        loadDataset.setOnAction(event -> chooseDataset(stage));
        Menu tools = new Menu("Tools");
        tools.getItems().add(debug);
        debug.setOnAction(event -> openDebug());
        debug.setDisable(true);

        Label title = new Label("Students to review");
        title.setStyle("-fx-font-size: 25px; -fx-font-weight: bold; -fx-text-fill: #17333a;");
        Label explanation = new Label(
                "Review held-out records with an estimated dropout risk of 50% or higher. "
                + "Names in the built-in demo are fictional.");
        explanation.setWrapText(true);
        status.setWrapText(true);
        details.setWrapText(true);
        details.setMinHeight(96);
        reviews.setCellFactory(view -> new ListCell<>() {
            @Override
            protected void updateItem(Entry entry, boolean empty) {
                super.updateItem(entry, empty);
                setText(empty || entry == null ? null : displayRecord(entry) + "   "
                        + percentage(entry.probability()) + " estimated risk");
            }
        });
        reviews.getSelectionModel().selectedItemProperty().addListener(
                (observable, previous, current) -> showDetails(current));
        VBox.setVgrow(reviews, Priority.ALWAYS);
        search.setPromptText("Search by name or ID");
        search.textProperty().addListener((o, previous, value) -> applyFilters());
        sort.getItems().addAll("Highest risk first", "Lowest risk first", "Name or ID A–Z");
        sort.getSelectionModel().selectFirst();
        sort.valueProperty().addListener((o, previous, value) -> applyFilters());
        riskFilter.getItems().addAll("Risk ≥ 50%", "Risk ≥ 75%", "Risk ≥ 90%");
        riskFilter.getSelectionModel().selectFirst();
        riskFilter.valueProperty().addListener((o, previous, value) -> applyFilters());
        recalculate.setOnAction(event -> {
            TrainingSession session = activeSession;
            if (session != null) {
                refresh(displayName(session), () -> session);
            }
        });
        FlowPane filters = new FlowPane(8, 8, search, riskFilter, sort, recalculate);
        VBox content = new VBox(12, title, explanation, status, filters, reviews, details);
        content.setPadding(new Insets(22));
        VBox root = new VBox(new MenuBar(files, tools), content);
        VBox.setVgrow(content, Priority.ALWAYS);
        stage.setTitle("RetentionRadar — Advisor View");
        stage.setScene(new Scene(root, 760, 560));
        stage.setMinWidth(460);
        stage.setMinHeight(420);
        stage.show();
        refresh("UCI demo with fictional names",
                () -> RetentionRadarApp.createRealSession(NAMED_DEMO));
    }

    private void chooseDataset(Stage owner) {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Load Dataset");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV datasets", "*.csv"));
        java.io.File selected = chooser.showOpenDialog(owner);
        if (selected != null) {
            refresh(selected.getName(), () -> RetentionRadarApp.createRealSession(selected.toPath()));
        }
    }

    private String displayRecord(Entry entry) {
        String name = activeSession == null ? null : activeSession.studentNames().get(entry.identifier());
        return name == null ? entry.identifier() : name + " (" + entry.identifier() + ")";
    }

    private void applyFilters() {
        if (pending != null) {
            return;
        }
        String query = search.getText().strip().toLowerCase(Locale.ROOT);
        double minimum = switch (riskFilter.getSelectionModel().getSelectedIndex()) {
            case 1 -> 0.75;
            case 2 -> 0.90;
            default -> REVIEW_THRESHOLD;
        };
        Comparator<Entry> order = switch (sort.getSelectionModel().getSelectedIndex()) {
            case 1 -> Comparator.comparingDouble(Entry::probability);
            case 2 -> Comparator.comparing(this::displayRecord, String.CASE_INSENSITIVE_ORDER);
            default -> Comparator.comparingDouble(Entry::probability).reversed();
        };
        reviews.getItems().setAll(scoredEntries.stream()
                .filter(entry -> entry.probability() >= minimum)
                .filter(entry -> displayRecord(entry).toLowerCase(Locale.ROOT).contains(query))
                .sorted(order.thenComparing(Entry::identifier)).toList());
        reviews.setPlaceholder(new Label("No records match the current filters."));
        if (activeSession != null) {
            status.setText(displayName(activeSession) + "  |  " + reviews.getItems().size()
                    + " of " + scoredEntries.size() + " shown");
        }
    }

    private void openDebug() {
        TrainingSession snapshot = activeSession;
        SwingUtilities.invokeLater(() -> {
            if (debugWindow == null) {
                debugGui = new RetentionRadarGui();
                if (snapshot != null) {
                    debugGui.installSession(snapshot);
                }
                debugGui.onCohortChanged(session -> Platform.runLater(() ->
                        refresh(displayName(session), () -> session)));
                debugWindow = debugGui.buildWindow(JFrame.HIDE_ON_CLOSE);
            }
            debugWindow.setVisible(true);
            debugWindow.toFront();
        });
    }

    private void refresh(String dataset, java.util.concurrent.Callable<TrainingSession> load) {
        if (pending != null) {
            pending.cancel();
        }
        reviews.getItems().clear();
        showDetails(null);
        reviews.setPlaceholder(new Label("Preparing estimates…"));
        status.setText(dataset + "  |  Loading");
        recalculate.setDisable(true);
        loadDataset.setDisable(true);

        Task<ScoredDataset> task = new Task<>() {
            @Override
            protected ScoredDataset call() throws Exception {
                TrainingSession session = load.call();
                return new ScoredDataset(session, scoreSession(session));
            }
        };
        pending = task;
        task.setOnSucceeded(event -> {
            if (pending == task) {
                pending = null;
                TrainingSession session = task.getValue().session();
                activeSession = session;
                scoredEntries = task.getValue().entries();
                applyFilters();
                restoreActions();
                SwingUtilities.invokeLater(() -> {
                    if (debugGui != null) {
                        debugGui.syncSession(session);
                    }
                });
            }
        });
        task.setOnFailed(event -> {
            if (pending == task) {
                pending = null;
                applyFilters();
                status.setText("Could not prepare " + dataset + ": " + task.getException().getMessage()
                        + (activeSession == null ? "" : " Showing " + displayName(activeSession) + "."));
                reviews.setPlaceholder(new Label("Use Files > Load Dataset to choose a compatible CSV."));
                restoreActions();
            }
        });
        Thread worker = new Thread(task, "advisor-estimates");
        worker.setDaemon(true);
        worker.start();
    }

    private void restoreActions() {
        debug.setDisable(false);
        loadDataset.setDisable(false);
        recalculate.setDisable(activeSession == null);
    }

    static List<Entry> scoreSession(TrainingSession session) {
        var result = GradientDescent.minimize(session.objective(),
                new double[session.objective().dimension()], session.optimizerConfig());
        if (result.stopReason() == StopReason.DIVERGED) {
            throw new IllegalStateException("The model could not produce reliable estimates.");
        }
        return Watchlist.rank(session.testCohort(), session.objective(), result.point(), REVIEW_THRESHOLD);
    }

    private static String displayName(TrainingSession session) {
        return switch (session.name()) {
            case "students-demo-with-names.csv" -> "UCI demo with fictional names";
            case "UCI first-semester selected cohort" -> "Bundled UCI dataset (demo)";
            case "Synthetic demonstration" -> "Synthetic dataset (demo)";
            default -> session.name();
        };
    }

    private void showDetails(Entry entry) {
        if (entry == null) {
            details.setText("Select a record to see the factors behind its estimate.");
            return;
        }
        String first = explainFactor(entry.firstFeature(), entry.firstContribution());
        String second = explainFactor(entry.secondFeature(), entry.secondContribution());
        details.setText(displayRecord(entry) + "  |  " + percentage(entry.probability())
                + " estimated dropout risk\n" + first + second);
    }

    private static String explainFactor(String name, double contribution) {
        if (name == null || contribution == 0) {
            return "";
        }
        return name + (contribution > 0 ? " raised" : " lowered") + " the estimate.\n";
    }

    private static String percentage(double risk) {
        return String.format(Locale.ROOT, "%.1f%%", risk * 100);
    }

    @Override
    public void stop() {
        if (pending != null) {
            pending.cancel();
        }
        SwingUtilities.invokeLater(() -> {
            if (debugWindow != null) {
                debugWindow.dispose();
            }
        });
    }

    public static void main(String[] args) {
        launch(args);
    }
}
