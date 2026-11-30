package auk.sdt202.team4.app;

import auk.sdt202.team4.app.RetentionRadarApp.TrainingSession;
import auk.sdt202.team4.optimization.OptimizationResult;
import auk.sdt202.team4.optimization.StopReason;
import java.awt.Component;
import java.awt.Container;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.lang.reflect.InvocationTargetException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

public final class GuiWorkflowCheck {
    private static final Duration WORKER_TIMEOUT = Duration.ofSeconds(45);

    private record NamedCheck(String name, Runnable action) {
    }

    private GuiWorkflowCheck() {
    }

    public static void main(String[] arguments) {
        runAll();
    }

    public static void runAll() {
        require(!SwingUtilities.isEventDispatchThread(),
                "GUI workflow checks must wait for workers outside the EDT.");
        ButtonWorkflow workflow = onEventThread(() -> new ButtonWorkflow(new RetentionRadarGui().buildContent()));
        List<NamedCheck> checks = List.of(
                new NamedCheck("Shared GUI driver preserves synthetic and real training results",
                        GuiWorkflowCheck::sharedDriver),
                new NamedCheck("GUI requires a loaded cohort before training", workflow::initialControls),
                new NamedCheck("GUI loads synthetic data and trains each optimizer", workflow::syntheticTraining),
                new NamedCheck("Loading another cohort clears stale model views", workflow::loadRealCohort),
                new NamedCheck("GUI comparison displays the real held-out metrics and counts",
                        workflow::realComparison),
                new NamedCheck("Cost Apply changes eligibility without changing metrics or scores",
                        workflow::changeCosts),
                new NamedCheck("Invalid GUI costs preserve the last usable result", workflow::invalidCosts),
                new NamedCheck("Show ranking uses the current held-out model", workflow::showRanking),
                new NamedCheck("Quadratic example clears student prediction views", workflow::quadraticExample),
                new NamedCheck("GUI verification runs in a worker and restores controls", workflow::verification));

        System.out.println("Headless-safe GUI workflow checks");
        for (NamedCheck check : checks) {
            check.action().run();
            System.out.println("PASS: " + check.name());
        }
        System.out.println("All " + checks.size() + " GUI workflow checks passed.");
    }

    private static void sharedDriver() {
        TrainingSession synthetic = RetentionRadarApp.createSyntheticSession();
        OptimizationResult syntheticClassical = RetentionRadarApp.trainClassicalModel(synthetic);
        OptimizationResult syntheticAccelerated = RetentionRadarApp.trainAcceleratedModel(synthetic);
        requireConverged(syntheticClassical, 64, "Synthetic classical GD");
        requireConverged(syntheticAccelerated, 53, "Synthetic Nesterov");
        Evaluation.Metrics syntheticMetrics = evaluate(synthetic, syntheticAccelerated);
        require(syntheticMetrics.count() == 120 && syntheticMetrics.truePositive() == 2
                        && syntheticMetrics.falsePositive() == 0 && syntheticMetrics.falseNegative() == 34,
                "Shared synthetic driver must evaluate the expected held-out split.");

        TrainingSession real;
        try {
            real = RetentionRadarApp.createRealSession(RetentionRadarApp.DEFAULT_CSV);
        } catch (IOException exception) {
            throw new UncheckedIOException("GUI workflow checks require the bundled UCI CSV.", exception);
        }
        OptimizationResult realClassical = RetentionRadarApp.trainClassicalModel(real);
        OptimizationResult realAccelerated = RetentionRadarApp.trainAcceleratedModel(real);
        requireConverged(realClassical, 865, "Real classical GD");
        requireConverged(realAccelerated, 375, "Real Nesterov");
        Evaluation.Metrics realMetrics = evaluate(real, realAccelerated);
        require(realMetrics.count() == 726 && realMetrics.truePositive() == 216
                        && realMetrics.falsePositive() == 16 && realMetrics.trueNegative() == 426
                        && realMetrics.falseNegative() == 68,
                "Shared real driver must preserve the held-out confusion matrix.");

        double[] fittedWeights = realAccelerated.point();
        double fittedLoss = realAccelerated.value();
        int usualEligibility = eligibleRecords(real, fittedWeights, new DecisionCosts(1.0, 1.0));
        int lowerThresholdEligibility = eligibleRecords(real, fittedWeights, new DecisionCosts(9.0, 1.0));
        require(usualEligibility == 232 && lowerThresholdEligibility == 558,
                "Illustrative costs must change eligibility through the threshold alone.");
        require(Arrays.equals(fittedWeights, realAccelerated.point()) && realAccelerated.value() == fittedLoss,
                "Cost-based scoring must not change fitted model coefficients or loss.");
        require(realMetrics.equals(evaluate(real, realAccelerated)),
                "Cost-based scoring must preserve metrics evaluated at threshold 0.5.");
    }

    private static Evaluation.Metrics evaluate(TrainingSession session, OptimizationResult result) {
        return Evaluation.evaluate(session.objective(), result.point(),
                session.testCohort().features(), session.testCohort().labels(),
                RetentionRadarApp.EVALUATION_THRESHOLD);
    }

    private static int eligibleRecords(TrainingSession session, double[] weights, DecisionCosts costs) {
        int eligibleCount = 0;
        for (double[] features : session.testCohort().features()) {
            if (session.objective().probability(weights, features) >= costs.threshold()) {
                eligibleCount++;
            }
        }
        return eligibleCount;
    }

    private static void requireConverged(OptimizationResult result, int updates, String description) {
        require(result.stopReason() == StopReason.CONVERGED && result.iterations() == updates,
                description + " must converge after " + updates + " updates.");
    }

    private static final class ButtonWorkflow {
        private final JPanel content;
        private List<List<String>> metricsBeforeCosts;
        private List<List<String>> rankingBeforeCosts;

        private ButtonWorkflow(JPanel content) {
            this.content = content;
        }

        private void initialControls() {
            runOnEventThread(() -> {
                for (String label : List.of("Train classical GD", "Train Nesterov", "Compare both", "Show ranking")) {
                    require(!button(label).isEnabled(), "Before loading data, " + label + " must be disabled.");
                }
                require(metricsTable().getRowCount() == 0 && rankingTable().getRowCount() == 0,
                        "A new GUI must not contain another cohort's results.");
                require(onlyComponent(content, JTabbedPane.class).getTabCount() == 5,
                        "The GUI must preserve all five application tabs.");
            });
        }

        private void syntheticTraining() {
            clickWorkerAction("Load synthetic cohort");
            runOnEventThread(() -> {
                require(namedLabel("datasetLabel").getText().contains("Synthetic demonstration"),
                        "Synthetic load must identify the active cohort.");
                require(button("Train classical GD").isEnabled() && !button("Show ranking").isEnabled(),
                        "Loading enables training, while ranking still requires a model.");
            });
            clickWorkerAction("Train classical GD");
            runOnEventThread(() -> {
                require(metricValue("Records").equals("120") && metricValue("Accuracy").equals("0.71667"),
                        "Classical synthetic training must populate held-out metrics.");
                require(namedLabel("statusLabel").getText().contains("updates: 64"),
                        "Classical synthetic status must show its actual update count.");
                require(rankingTable().getRowCount() == 2, "Synthetic ranking must contain the eligible two records.");
            });
            clickWorkerAction("Train Nesterov");
            runOnEventThread(() -> {
                require(namedLabel("statusLabel").getText().contains("updates: 53"),
                        "Nesterov synthetic status must show its actual update count.");
                require(metricValue("TP / FP / TN / FN").equals("2 / 0 / 84 / 34"),
                        "Nesterov must evaluate the held-out synthetic records.");
            });
        }

        private void loadRealCohort() {
            clickWorkerAction("Load UCI cohort");
            runOnEventThread(() -> {
                String dataset = namedLabel("datasetLabel").getText();
                require(dataset.contains("UCI") && dataset.contains("726") && dataset.contains("no model trained"),
                        "UCI load must identify the new held-out split and reset model context.");
                require(metricsTable().getRowCount() == 0 && rankingTable().getRowCount() == 0,
                        "A cohort reload must clear old metrics and ranking rows.");
                require(!button("Show ranking").isEnabled(), "A cohort reload must discard the previous fitted model.");
            });
        }

        private void realComparison() {
            clickWorkerAction("Compare both");
            runOnEventThread(() -> {
                require(metricValue("Records").equals("726") && metricValue("Accuracy").equals("0.88430"),
                        "Real comparison must show the expected held-out metrics.");
                require(metricValue("TP / FP / TN / FN").equals("216 / 16 / 426 / 68"),
                        "Real comparison must preserve the held-out confusion matrix.");
                String status = namedLabel("statusLabel").getText();
                require(status.contains("865 updates / 866 gradient calls") && status.contains("375 / 749"),
                        "Comparison status must distinguish updates from gradient calls.");
                require(rankingTable().getRowCount() == 25 && rankingSummary().contains("232 eligible"),
                        "Real comparison must show 25 of 232 eligible held-out records.");
                require(namedLabel("datasetLabel").getText().contains("model: Nesterov"),
                        "Comparison must identify which fitted model supplies the held-out views.");
                metricsBeforeCosts = tableRows(metricsTable());
                rankingBeforeCosts = tableRows(rankingTable());
            });
        }

        private void changeCosts() {
            runOnEventThread(() -> {
                namedField("missedPositiveCost").setText("9");
                namedField("unnecessaryOutreachCost").setText("1");
                button("Apply").doClick(0);
                require(rankingSummary().contains("558 eligible") && rankingSummary().contains("threshold 0.100000"),
                        "Cost Apply must update the full eligibility count and threshold.");
                require(metricsBeforeCosts.equals(tableRows(metricsTable())),
                        "Cost Apply must preserve fixed-threshold held-out metrics.");
                require(rankingBeforeCosts.equals(tableRows(rankingTable())),
                        "Lowering the threshold must preserve existing top scores and contributions.");
            });
        }

        private void invalidCosts() {
            runOnEventThread(() -> {
                namedField("missedPositiveCost").setText("NaN");
                button("Apply").doClick(0);
                require(onlyComponent(content, CostControlPanel.class).appliedCosts().equals(new DecisionCosts(9, 1)),
                        "An invalid GUI cost must preserve the previous applied values.");
                require(rankingSummary().contains("558 eligible")
                                && metricsBeforeCosts.equals(tableRows(metricsTable())),
                        "Invalid costs must not replace usable results.");
                require(rankingBeforeCosts.equals(tableRows(rankingTable())),
                        "Invalid costs must not change displayed scores.");
            });
        }

        private void showRanking() {
            runOnEventThread(() -> {
                button("Show ranking").doClick(0);
                require(onlyComponent(content, JTabbedPane.class).getSelectedIndex() == 3,
                        "Show ranking must select the Ranking tab.");
                require(rankingSummary().contains("558 eligible"),
                        "Show ranking must use applied costs rather than uncommitted invalid field text.");
                require(rankingBeforeCosts.equals(tableRows(rankingTable())),
                        "Show ranking must preserve the current fitted scores.");
            });
        }

        private void quadraticExample() {
            clickWorkerAction("Quadratic comparison");
            runOnEventThread(() -> {
                require(metricsTable().getRowCount() == 0 && rankingTable().getRowCount() == 0,
                        "Quadratic mode must not retain unrelated student prediction tables.");
                require(!button("Show ranking").isEnabled(),
                        "Quadratic mode must not present its optimizer point as student model weights.");
                require(onlyComponent(content, JTabbedPane.class).getSelectedIndex() == 0,
                        "Quadratic mode must select its contour.");
                require(button("Train classical GD").isEnabled(),
                        "The previously loaded cohort must remain available for retraining.");
            });
        }

        private void verification() {
            clickWorkerAction("Run verification");
            runOnEventThread(() -> {
                require(namedLabel("statusLabel").getText().startsWith("Verification complete"),
                        "GUI verification must report success after its worker completes.");
                require(button("Train classical GD").isEnabled() && button("Compare both").isEnabled(),
                        "Verification completion must restore cohort actions.");
            });
        }

        private void clickWorkerAction(String label) {
            runOnEventThread(() -> {
                JButton action = button(label);
                require(action.isEnabled(), "Requested GUI action is unavailable: " + label);
                action.doClick(0);
                for (String control : List.of("Load UCI cohort", "Load synthetic cohort", "Train classical GD",
                        "Train Nesterov", "Compare both", "Show ranking", "Quadratic comparison",
                        "Run verification", "Apply")) {
                    require(!button(control).isEnabled(),
                            "Worker execution must disable overlapping actions and cost Apply.");
                }
                for (JTextField field : components(content, JTextField.class)) {
                    require(!field.isEnabled(), "Worker execution must disable cost inputs.");
                }
            });
            long deadline = System.nanoTime() + WORKER_TIMEOUT.toNanos();
            while (!onEventThread(() -> button("Load synthetic cohort").isEnabled())) {
                if (System.nanoTime() > deadline) {
                    throw new AssertionError("GUI worker timed out: " + label);
                }
                try {
                    Thread.sleep(15);
                } catch (InterruptedException exception) {
                    Thread.currentThread().interrupt();
                    throw new IllegalStateException("GUI worker checks were interrupted.", exception);
                }
            }
            String status = onEventThread(() -> namedLabel("statusLabel").getText());
            require(!status.startsWith("Action failed:") && !status.startsWith("Could not display results:"),
                    label + " did not complete: " + status);
        }

        private JButton button(String label) {
            return components(content, JButton.class).stream().filter(button -> label.equals(button.getText()))
                    .findFirst().orElseThrow(() -> new AssertionError("Missing GUI action: " + label));
        }

        private JLabel namedLabel(String name) {
            return components(content, JLabel.class).stream().filter(label -> name.equals(label.getName()))
                    .findFirst().orElseThrow(() -> new AssertionError("Missing GUI label: " + name));
        }

        private JTextField namedField(String name) {
            return components(content, JTextField.class).stream().filter(field -> name.equals(field.getName()))
                    .findFirst().orElseThrow(() -> new AssertionError("Missing GUI input: " + name));
        }

        private JTable metricsTable() {
            return onlyComponent(onlyComponent(content, MetricsPanel.class), JTable.class);
        }

        private JTable rankingTable() {
            return onlyComponent(onlyComponent(content, RankingPanel.class), JTable.class);
        }

        private String metricValue(String metric) {
            JTable table = metricsTable();
            for (int rowIndex = 0; rowIndex < table.getRowCount(); rowIndex++) {
                if (metric.equals(table.getValueAt(rowIndex, 0))) {
                    return table.getValueAt(rowIndex, 1).toString();
                }
            }
            throw new AssertionError("Missing held-out metric: " + metric);
        }

        private String rankingSummary() {
            RankingPanel panel = onlyComponent(content, RankingPanel.class);
            return components(panel, JLabel.class).stream()
                    .filter(label -> "Ranking summary".equals(label.getAccessibleContext().getAccessibleName()))
                    .findFirst().orElseThrow(() -> new AssertionError("Missing ranking summary.")).getText();
        }
    }

    private static List<List<String>> tableRows(JTable table) {
        List<List<String>> rows = new ArrayList<>();
        for (int rowIndex = 0; rowIndex < table.getRowCount(); rowIndex++) {
            List<String> row = new ArrayList<>();
            for (int columnIndex = 0; columnIndex < table.getColumnCount(); columnIndex++) {
                row.add(String.valueOf(table.getValueAt(rowIndex, columnIndex)));
            }
            rows.add(List.copyOf(row));
        }
        return List.copyOf(rows);
    }

    private static <T extends Component> T onlyComponent(Container container, Class<T> componentType) {
        List<T> matches = components(container, componentType);
        require(matches.size() == 1, "Expected one " + componentType.getSimpleName() + ", found " + matches.size());
        return matches.get(0);
    }

    private static <T extends Component> List<T> components(Container container, Class<T> componentType) {
        List<T> matches = new ArrayList<>();
        for (Component component : container.getComponents()) {
            if (componentType.isInstance(component)) {
                matches.add(componentType.cast(component));
            }
            if (component instanceof Container childContainer) {
                matches.addAll(components(childContainer, componentType));
            }
        }
        return matches;
    }

    private static void runOnEventThread(Runnable action) {
        onEventThread(() -> {
            action.run();
            return null;
        });
    }

    private static <T> T onEventThread(Supplier<T> action) {
        if (SwingUtilities.isEventDispatchThread()) {
            return action.get();
        }
        AtomicReference<T> result = new AtomicReference<>();
        try {
            SwingUtilities.invokeAndWait(() -> result.set(action.get()));
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("GUI workflow checks were interrupted.", exception);
        } catch (InvocationTargetException exception) {
            if (exception.getCause() instanceof Error error) {
                throw error;
            }
            if (exception.getCause() instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw new IllegalStateException("GUI workflow check failed.", exception.getCause());
        }
        return result.get();
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
