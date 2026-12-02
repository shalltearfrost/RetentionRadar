package auk.sdt202.team4.app;

import auk.sdt202.team4.app.ContourProjection.PreparedContour;
import auk.sdt202.team4.app.RetentionRadarApp.TrainingSession;
import auk.sdt202.team4.app.RankingPanel.RankedRecord;
import auk.sdt202.team4.data.SyntheticCohort.Cohort;
import auk.sdt202.team4.optimization.OptimizationResult;
import auk.sdt202.team4.optimization.OptimizationResult.TraceEntry;
import auk.sdt202.team4.optimization.ObjectiveFunction;
import auk.sdt202.team4.optimization.OptimizerConfig;
import auk.sdt202.team4.optimization.StopReason;
import auk.sdt202.team4.optimization.VectorMath;
import auk.sdt202.team4.verify.GuiCheck;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Component;
import java.awt.Dimension;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JFileChooser;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JProgressBar;
import javax.swing.JTabbedPane;
import javax.swing.JTextArea;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;

public final class RetentionRadarGui {
    private final ContourPanel contourPanel = new ContourPanel();
    private final ConvergencePanel convergencePanel = new ConvergencePanel();
    private final MetricsPanel metricsPanel = new MetricsPanel();
    private final RankingPanel rankingPanel = new RankingPanel();
    private final CostControlPanel costControlPanel = new CostControlPanel();
    private final JTabbedPane tabs = new JTabbedPane();
    private final JLabel datasetLabel = new JLabel("Cohort: none loaded.");
    private final JLabel statusLabel = new JLabel("Ready. Load a cohort to train a model.");
    private final JProgressBar progressBar = new JProgressBar();
    private final JTextArea contourDescription = descriptionArea("Run a comparison to display its contour.");
    private final JTextArea convergenceDescription = descriptionArea("Run a model to display its loss history.");
    private final JTextArea metricsDescription = descriptionArea("Train a cohort model to evaluate held-out records.");
    private final List<JButton> actionButtons = new ArrayList<>();

    private JButton trainClassicalButton;
    private JButton trainNesterovButton;
    private JButton compareButton;
    private JButton rankingButton;
    private TrainingSession session;
    private OptimizationResult latestResult;
    private String latestMethod = "";
    private boolean busy;
    private JFrame frame;
    private TrainingSession pendingExternalSession;
    private Consumer<TrainingSession> cohortChanged = cohort -> {};

    private record TrainingView(String method, OptimizationResult result, Evaluation.Metrics metrics) {
    }

    private record ComparisonView(
            ComparisonReport.Comparison comparison,
            String selectedMethod,
            OptimizationResult selectedResult,
            Evaluation.Metrics metrics,
            PreparedContour contour) {
    }

    private record QuadraticView(ComparisonReport.Comparison comparison, PreparedContour contour) {
    }

    RetentionRadarGui() {
    }

    JPanel buildContent() {
        JPanel content = new JPanel(new BorderLayout(12, 8));
        content.setBorder(BorderFactory.createEmptyBorder(10, 10, 10, 10));
        datasetLabel.setName("datasetLabel");
        statusLabel.setName("statusLabel");

        JPanel header = new JPanel();
        header.setLayout(new BoxLayout(header, BoxLayout.Y_AXIS));
        header.add(new JLabel("Team 4 | Uliana Matviienko; Andrii Moroz | Gradient descent algorithm"));
        header.add(Box.createVerticalStrut(6));
        header.add(datasetLabel);
        content.add(header, BorderLayout.NORTH);

        tabs.addTab("Contour", describedPanel(contourDescription, contourPanel));
        tabs.addTab("Convergence", describedPanel(convergenceDescription, convergencePanel));
        tabs.addTab("Metrics", describedPanel(metricsDescription, metricsPanel));
        tabs.addTab("Ranking", rankingPanel);
        tabs.addTab("Costs", costControlPanel);
        content.add(tabs, BorderLayout.CENTER);
        content.add(buildControls(), BorderLayout.WEST);

        JPanel footer = new JPanel(new BorderLayout(8, 0));
        statusLabel.setBorder(BorderFactory.createEmptyBorder(4, 2, 2, 2));
        progressBar.setIndeterminate(true);
        progressBar.setPreferredSize(new Dimension(110, 16));
        progressBar.setVisible(false);
        footer.add(statusLabel, BorderLayout.CENTER);
        footer.add(progressBar, BorderLayout.EAST);
        content.add(footer, BorderLayout.SOUTH);

        costControlPanel.setOnApply(this::applyDecisionCosts);
        updateActionAvailability();
        return content;
    }

    private JPanel buildControls() {
        JPanel controls = new JPanel();
        controls.setLayout(new BoxLayout(controls, BoxLayout.Y_AXIS));
        controls.setBorder(BorderFactory.createTitledBorder("Actions"));

        addAction(controls, "Load UCI cohort", this::loadUciCohort);
        addAction(controls, "Load synthetic cohort", this::loadSyntheticCohort);
        addAction(controls, "Load Dataset…", this::chooseDataset);
        controls.add(Box.createVerticalStrut(12));
        trainClassicalButton = addAction(controls, "Train classical GD", this::trainClassical);
        trainNesterovButton = addAction(controls, "Train Nesterov", this::trainNesterov);
        compareButton = addAction(controls, "Compare both", this::compareBoth);
        rankingButton = addAction(controls, "Show ranking", this::showRanking);
        controls.add(Box.createVerticalStrut(12));
        addAction(controls, "Quadratic comparison", this::runQuadraticComparison);
        addAction(controls, "Run verification", this::runVerification);
        controls.add(Box.createVerticalGlue());
        return controls;
    }

    private JButton addAction(JPanel controls, String label, Runnable action) {
        JButton button = new JButton(label);
        button.setName(label);
        button.setAlignmentX(Component.LEFT_ALIGNMENT);
        button.setMaximumSize(new Dimension(225, 32));
        button.addActionListener(event -> action.run());
        controls.add(button);
        controls.add(Box.createVerticalStrut(6));
        actionButtons.add(button);
        return button;
    }

    private static JTextArea descriptionArea(String text) {
        JTextArea description = new JTextArea(text, 3, 30);
        description.setEditable(false);
        description.setFocusable(false);
        description.setLineWrap(true);
        description.setWrapStyleWord(true);
        description.setOpaque(false);
        description.setFont(new JLabel().getFont());
        description.setBorder(BorderFactory.createEmptyBorder(4, 6, 6, 6));
        return description;
    }

    private static JPanel describedPanel(JTextArea description, JPanel body) {
        JPanel container = new JPanel(new BorderLayout());
        container.add(description, BorderLayout.NORTH);
        container.add(body, BorderLayout.CENTER);
        return container;
    }

    private void loadUciCohort() {
        runBackgroundTask("Loading the bundled UCI cohort...",
                () -> RetentionRadarApp.createRealSession(RetentionRadarApp.DEFAULT_CSV),
                this::publishSession);
    }

    private void loadSyntheticCohort() {
        runBackgroundTask("Loading the synthetic cohort...",
                RetentionRadarApp::createSyntheticSession,
                this::publishSession);
    }

    private void chooseDataset() {
        JFileChooser chooser = new JFileChooser();
        chooser.setDialogTitle("Load Dataset");
        chooser.setFileFilter(new FileNameExtensionFilter("CSV datasets", "csv"));
        if (chooser.showOpenDialog(frame) != JFileChooser.APPROVE_OPTION) {
            return;
        }
        loadDataset(chooser.getSelectedFile().toPath());
    }

    void loadDataset(java.nio.file.Path path) {
        runBackgroundTask("Loading " + path.getFileName() + "...",
                () -> RetentionRadarApp.createRealSession(path), this::publishSession);
    }

    private void publishSession(TrainingSession loadedSession) {
        if (pendingExternalSession != null) {
            return;
        }
        installSession(loadedSession);
        cohortChanged.accept(loadedSession);
    }

    void syncSession(TrainingSession loadedSession) {
        if (busy) {
            pendingExternalSession = loadedSession;
        } else if (session != loadedSession) {
            installSession(loadedSession);
            updateActionAvailability();
        }
    }

    void installSession(TrainingSession loadedSession) {
        session = loadedSession;
        clearModelViews();
        datasetLabel.setText(String.format(Locale.ROOT,
                "Cohort: %s | training: %,d | held-out: %,d | no model trained",
                session.name(), session.trainingCohort().labels().length, session.testCohort().labels().length));
        setStatus("Loaded: " + session.name() + ". Previous model results were cleared.", false);
    }

    private void clearModelViews() {
        latestResult = null;
        latestMethod = "";
        metricsPanel.clearMetrics();
        rankingPanel.clearRanking();
        contourPanel.setComparison(null, List.of(), List.of());
        convergencePanel.setComparison(List.of(), List.of());
        contourDescription.setText("Compare both methods to display the cohort's projected contour.");
        convergenceDescription.setText("No model has been trained for the current cohort.");
        metricsDescription.setText("Train a cohort model to evaluate held-out records at the fixed threshold 0.5.");
    }

    private void trainClassical() {
        if (!requireSession()) {
            return;
        }
        TrainingSession snapshot = session;
        runBackgroundTask("Training classical gradient descent...", () -> {
            OptimizationResult result = RetentionRadarApp.trainClassicalModel(snapshot);
            return new TrainingView("Classical GD", result, evaluate(snapshot, result));
        }, this::installTraining);
    }

    private void trainNesterov() {
        if (!requireSession()) {
            return;
        }
        TrainingSession snapshot = session;
        runBackgroundTask("Training Nesterov accelerated gradient...", () -> {
            OptimizationResult result = RetentionRadarApp.trainAcceleratedModel(snapshot);
            return new TrainingView("Nesterov", result, evaluate(snapshot, result));
        }, this::installTraining);
    }

    private void installTraining(TrainingView view) {
        latestResult = view.result();
        latestMethod = view.method();
        List<TraceEntry> validTrace = finiteTrace(view.result());
        if (view.method().equals("Classical GD")) {
            convergencePanel.setComparison(validTrace, List.of());
        } else {
            convergencePanel.setComparison(List.of(), validTrace);
        }
        convergenceDescription.setText(view.method()
                + " only. The other method has not been plotted for this run. Values use ordinary iterates.");
        contourPanel.setComparison(null, List.of(), List.of());
        contourDescription.setText("Run Compare both for a contour with two genuine optimizer trajectories.");
        installMetrics(view.metrics(), view.method());
        refreshRanking();
        tabs.setSelectedIndex(2);
        setStatus(String.format(Locale.ROOT, "%s: %s; updates: %d; held-out views refreshed.",
                view.method(), view.result().stopReason(), view.result().iterations()),
                view.result().stopReason() == StopReason.DIVERGED);
    }

    private void compareBoth() {
        if (!requireSession()) {
            return;
        }
        TrainingSession snapshot = session;
        runBackgroundTask("Comparing both methods and preparing the contour...", () -> {
            ComparisonReport.Comparison comparison = ComparisonReport.compare(
                    snapshot.objective(), new double[snapshot.objective().dimension()], snapshot.optimizerConfig());
            ComparisonReport.print(comparison, snapshot.optimizerConfig());
            boolean useAccelerated = comparison.accelerated().result().stopReason() == StopReason.CONVERGED;
            OptimizationResult selectedResult = useAccelerated
                    ? comparison.accelerated().result() : comparison.classical().result();
            String method = useAccelerated ? "Nesterov" : "Classical GD";
            PreparedContour contour = prepareContour(snapshot.objective(), comparison,
                    snapshot.trainingCohort().featureNames());
            return new ComparisonView(comparison, method, selectedResult,
                    evaluate(snapshot, selectedResult), contour);
        }, this::installComparison);
    }

    private void installComparison(ComparisonView view) {
        latestResult = view.selectedResult();
        latestMethod = view.selectedMethod();
        installContour(view.contour());
        convergencePanel.setComparison(
                finiteTrace(view.comparison().classical().result()),
                finiteTrace(view.comparison().accelerated().result()));
        convergenceDescription.setText("Current cohort: " + session.name()
                + ". Both curves show ordinary-iterate loss; update counts are not equal gradient-evaluation work.");
        installMetrics(view.metrics(), view.selectedMethod());
        refreshRanking();
        tabs.setSelectedIndex(2);
        setStatus(String.format(Locale.ROOT,
                "Comparison complete. GD: %d updates / %d gradient calls; Nesterov: %d / %d.",
                view.comparison().classical().result().iterations(), view.comparison().classical().gradientCalls(),
                view.comparison().accelerated().result().iterations(), view.comparison().accelerated().gradientCalls()),
                !hasUsableModel());
    }

    private static PreparedContour prepareContour(
            ObjectiveFunction objective,
            ComparisonReport.Comparison comparison, String[] featureNames) {
        if (finiteTrace(comparison.classical().result()).isEmpty()
                || finiteTrace(comparison.accelerated().result()).isEmpty()) {
            return null;
        }
        return ContourProjection.prepare(objective, comparison, featureNames);
    }

    private void installContour(PreparedContour contour) {
        if (contour == null) {
            contourPanel.setComparison(null, List.of(), List.of());
            contourDescription.setText("No finite two-method contour is available for this result.");
            return;
        }
        contourPanel.setComparison(contour.objective(), contour.classicalTrace(), contour.acceleratedTrace());
        contourDescription.setText(contour.description());
    }

    private static List<TraceEntry> finiteTrace(OptimizationResult result) {
        if (!isUsable(result)) {
            return List.of();
        }
        for (TraceEntry entry : result.trace()) {
            if (!Double.isFinite(entry.value()) || !VectorMath.allFinite(entry.point())) {
                return List.of();
            }
        }
        return result.trace();
    }

    private static Evaluation.Metrics evaluate(TrainingSession session, OptimizationResult result) {
        if (!isUsable(result)) {
            return null;
        }
        return Evaluation.evaluate(session.objective(), result.point(),
                session.testCohort().features(), session.testCohort().labels(),
                RetentionRadarApp.EVALUATION_THRESHOLD);
    }

    private void installMetrics(Evaluation.Metrics metrics, String method) {
        if (metrics == null) {
            metricsPanel.clearMetrics();
            metricsDescription.setText("The optimizer did not return a usable finite model.");
            return;
        }
        metricsPanel.setMetrics(metrics);
        metricsDescription.setText(method + " | " + session.name()
                + " | held-out records only | fixed evaluation threshold: 0.5.\n"
                + "Costs affect ranking only; contributions and scores do not establish intervention benefits.");
        datasetLabel.setText(String.format(Locale.ROOT,
                "Cohort: %s | training: %,d | held-out: %,d | model: %s",
                session.name(), session.trainingCohort().labels().length,
                session.testCohort().labels().length, method));
    }

    private void showRanking() {
        if (!hasUsableModel()) {
            setStatus("Train a usable cohort model before displaying a ranking.", true);
            return;
        }
        refreshRanking();
        tabs.setSelectedIndex(3);
        setStatus("Ranking refreshed for " + latestMethod + "; model weights were not changed.", false);
    }

    private void refreshRanking() {
        if (!hasUsableModel()) {
            rankingPanel.clearRanking();
            return;
        }
        Cohort cohort = session.testCohort();
        double[][] features = cohort.features();
        String[] identifiers = cohort.studentIds();
        String[] featureNames = cohort.featureNames();
        double[] weights = latestResult.point();
        double threshold = costControlPanel.appliedCosts().threshold();
        List<RankedRecord> eligibleRecords = new ArrayList<>();

        for (int rowIndex = 0; rowIndex < features.length; rowIndex++) {
            double probability = session.objective().probability(weights, features[rowIndex]);
            if (probability >= threshold) {
                String contributions = contributionsSummary(weights, features[rowIndex], featureNames);
                eligibleRecords.add(new RankedRecord(identifiers[rowIndex], probability, contributions));
            }
        }
        rankingPanel.setRanking(eligibleRecords);
        rankingPanel.setSummary(eligibleRecords.size(), features.length, threshold);
    }

    private static String contributionsSummary(double[] weights, double[] features, String[] names) {
        int firstFeature = 1;
        int secondFeature = -1;
        for (int featureIndex = 2; featureIndex < weights.length; featureIndex++) {
            double contribution = weights[featureIndex] * features[featureIndex];
            if (contribution > weights[firstFeature] * features[firstFeature]) {
                secondFeature = firstFeature;
                firstFeature = featureIndex;
            } else if (secondFeature < 0 || contribution > weights[secondFeature] * features[secondFeature]) {
                secondFeature = featureIndex;
            }
        }
        String summary = String.format(Locale.ROOT, "%s=%+.3f",
                names[firstFeature], weights[firstFeature] * features[firstFeature]);
        if (secondFeature >= 0) {
            summary += String.format(Locale.ROOT, "; %s=%+.3f",
                    names[secondFeature], weights[secondFeature] * features[secondFeature]);
        }
        return summary;
    }

    private void applyDecisionCosts(DecisionCosts costs) {
        refreshRanking();
        setStatus(String.format(Locale.ROOT,
                "Threshold applied: %.6f; model weights and fixed-threshold metrics were not changed.%s",
                costs.threshold(), hasUsableModel() ? "" : " Train a cohort model to populate ranking."), false);
    }

    private void runQuadraticComparison() {
        runBackgroundTask("Preparing the quadratic comparison...", () -> {
            QuadraticObjective objective = new QuadraticObjective(1000.0);
            OptimizerConfig config = new OptimizerConfig(0.001, 1e-6, 100_000, 25);
            ComparisonReport.Comparison comparison = ComparisonReport.compare(
                    objective, new double[] {1.0, 1.0}, config);
            PreparedContour contour = prepareContour(objective, comparison, new String[] {"x", "y"});
            return new QuadraticView(comparison, contour);
        }, view -> {
            clearModelViews();
            installContour(view.contour());
            convergencePanel.setComparison(view.comparison().classical().result().trace(),
                    view.comparison().accelerated().result().trace());
            convergenceDescription.setText("Quadratic demonstration: f(x,y)=0.5*(x^2+1000*y^2). "
                    + "No student predictions are produced by this example.");
            if (session != null) {
                datasetLabel.setText("Cohort: " + session.name() + " | no model trained; displaying quadratic example.");
            }
            tabs.setSelectedIndex(0);
            setStatus("Quadratic comparison complete. Train a cohort model for metrics and ranking.", false);
        });
    }

    private void runVerification() {
        runBackgroundTask("Running optimizer, data and GUI panel checks...", () -> {
            RetentionRadarApp.runVerification();
            GuiCheck.runAll();
            return Boolean.TRUE;
        }, passed -> setStatus("Verification complete: all optimizer, data and GUI panel checks passed.", false));
    }

    private boolean requireSession() {
        if (session != null) {
            return true;
        }
        setStatus("Load a cohort first.", true);
        return false;
    }

    private boolean hasUsableModel() {
        return session != null && isUsable(latestResult);
    }

    private static boolean isUsable(OptimizationResult result) {
        return result != null && result.stopReason() != StopReason.DIVERGED
                && Double.isFinite(result.value()) && VectorMath.allFinite(result.point());
    }

    private void updateActionAvailability() {
        for (JButton button : actionButtons) {
            button.setEnabled(!busy);
        }
        boolean canTrain = !busy && session != null;
        trainClassicalButton.setEnabled(canTrain);
        trainNesterovButton.setEnabled(canTrain);
        compareButton.setEnabled(canTrain);
        rankingButton.setEnabled(!busy && hasUsableModel());
        costControlPanel.setControlsEnabled(!busy);
        progressBar.setVisible(busy);
    }

    private void setStatus(String message, boolean failed) {
        statusLabel.setText(message);
        statusLabel.setToolTipText(message);
        statusLabel.setForeground(failed ? new Color(160, 25, 25) : Color.DARK_GRAY);
    }

    private <Result> void runBackgroundTask(
            String progressMessage, Callable<Result> operation, Consumer<Result> onSuccess) {
        if (busy) {
            return;
        }
        busy = true;
        updateActionAvailability();
        setStatus(progressMessage, false);

        SwingWorker<Result, Void> worker = new SwingWorker<>() {
            @Override
            protected Result doInBackground() throws Exception {
                return operation.call();
            }

            @Override
            protected void done() {
                try {
                    onSuccess.accept(get());
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    setStatus("Action interrupted. Current cohort was not replaced.", true);
                } catch (ExecutionException exception) {
                    Throwable cause = exception.getCause();
                    setStatus("Action failed: " + failureMessage(cause)
                            + ". Existing cohort and results were kept.", true);
                } catch (RuntimeException exception) {
                    setStatus("Could not display results: " + failureMessage(exception), true);
                } finally {
                    busy = false;
                    if (pendingExternalSession != null) {
                        TrainingSession nextSession = pendingExternalSession;
                        pendingExternalSession = null;
                        syncSession(nextSession);
                    }
                    updateActionAvailability();
                }
            }
        };
        worker.execute();
    }

    private static String failureMessage(Throwable failure) {
        if (failure.getMessage() == null || failure.getMessage().isBlank()) {
            return failure.getClass().getSimpleName();
        }
        return failure.getMessage();
    }

    JFrame buildWindow(int closeOperation) {
        frame = new JFrame("RetentionRadar — Debug Mode");
        frame.setDefaultCloseOperation(closeOperation);
        frame.setContentPane(buildContent());
        frame.setSize(1180, 760);
        frame.setMinimumSize(new Dimension(900, 600));
        frame.setLocationRelativeTo(null);
        if (session == null) {
            runQuadraticComparison();
        }
        return frame;
    }

    void onCohortChanged(Consumer<TrainingSession> listener) {
        cohortChanged = listener;
    }

    public static void launch() {
        SwingUtilities.invokeLater(() ->
                new RetentionRadarGui().buildWindow(JFrame.DISPOSE_ON_CLOSE).setVisible(true));
    }
}
