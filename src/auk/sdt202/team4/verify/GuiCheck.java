package auk.sdt202.team4.verify;

import auk.sdt202.team4.app.ComparisonReport;
import auk.sdt202.team4.app.ContourPanel;
import auk.sdt202.team4.app.ContourProjection;
import auk.sdt202.team4.app.CostControlPanel;
import auk.sdt202.team4.app.DecisionCosts;
import auk.sdt202.team4.app.Evaluation;
import auk.sdt202.team4.app.MetricsPanel;
import auk.sdt202.team4.app.RankingPanel;
import auk.sdt202.team4.app.RankingPanel.RankedRecord;
import auk.sdt202.team4.optimization.ObjectiveFunction;
import auk.sdt202.team4.optimization.OptimizationResult;
import auk.sdt202.team4.optimization.OptimizationResult.TraceEntry;
import auk.sdt202.team4.optimization.StopReason;
import auk.sdt202.team4.optimization.VectorMath;
import java.awt.Component;
import java.awt.Container;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.lang.reflect.InvocationTargetException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.JTextField;
import javax.swing.SwingUtilities;

public final class GuiCheck {
    private static final int HEATMAP_WIDTH = 220;
    private static final int HEATMAP_HEIGHT = 160;

    private record NamedCheck(String name, Runnable action) {
    }

    private GuiCheck() {
    }

    public static void main(String[] arguments) {
        runAll();
    }

    public static void runAll() {
        require(!SwingUtilities.isEventDispatchThread(),
                "Run GUI checks outside the event dispatch thread.");
        List<NamedCheck> componentChecks = List.of(
                new NamedCheck("Metrics table shows held-out values and is read-only", GuiCheck::metricsTable),
                new NamedCheck("Metrics replace old rows, show N/A, and clear", GuiCheck::metricsReplacement),
                new NamedCheck("Ranking sorts exact scores and identifier ties, keeping top 25",
                        GuiCheck::rankingOrder),
                new NamedCheck("Ranking validates records and replaces or clears old rows",
                        GuiCheck::rankingReplacement),
                new NamedCheck("Valid cost Apply calls its host on the EDT", GuiCheck::costCallback),
                new NamedCheck("Invalid costs preserve the applied threshold and skip callbacks",
                        GuiCheck::invalidCosts),
                new NamedCheck("Cost controls disable and re-enable together", GuiCheck::costControlState));
        List<NamedCheck> projectionChecks = List.of(
                new NamedCheck("Contour grid is prepared off EDT and reused during display", GuiCheck::contourCache),
                new NamedCheck("Contour slice fixes other weights and projects true coordinates",
                        GuiCheck::projectionMath),
                new NamedCheck("Two-dimensional contour preserves objective values and gradients",
                        GuiCheck::twoDimensions),
                new NamedCheck("Contour rejects empty or divergent optimizer histories", GuiCheck::invalidProjection));

        System.out.println("Headless-safe GUI component checks");
        for (NamedCheck check : componentChecks) {
            runOnEventDispatchThread(check.action());
            System.out.println("PASS: " + check.name());
        }
        for (NamedCheck check : projectionChecks) {
            check.action().run();
            System.out.println("PASS: " + check.name());
        }
        System.out.println("All " + (componentChecks.size() + projectionChecks.size()) + " GUI checks passed.");
    }

    private static void metricsTable() {
        MetricsPanel panel = new MetricsPanel();
        JTable table = onlyComponent(panel, JTable.class);
        require(table.getRowCount() == 0, "A new metrics table must be empty.");
        require(SwingUtilities.getAncestorOfClass(JScrollPane.class, table) != null,
                "Metrics must be in a scroll pane.");

        panel.setMetrics(new Evaluation.Metrics(
                10, 2, 1, 5, 2, 0.7, 2.0 / 3.0, 0.5, 4.0 / 7.0, 0.75, 0.4, 0.2, 0.5));
        require(metricValue(table, "Records").equals("10"), "Metrics record count is incorrect.");
        require(metricValue(table, "Accuracy").equals("0.70000"), "Metrics accuracy is incorrect.");
        require(metricValue(table, "Precision").equals("0.66667"), "Metrics precision is incorrect.");
        require(metricValue(table, "TP / FP / TN / FN").equals("2 / 1 / 5 / 2"),
                "Metrics confusion counts are incorrect.");
        requireReadOnly(table);
    }

    private static void metricsReplacement() {
        MetricsPanel panel = new MetricsPanel();
        JTable table = onlyComponent(panel, JTable.class);
        Evaluation.Metrics unavailable = new Evaluation.Metrics(
                2, 0, 0, 2, 0, 1.0, Double.NaN, Double.NaN, Double.NaN,
                Double.NaN, 0.2, 0.1, 0.5);
        panel.setMetrics(unavailable);
        int displayedRows = table.getRowCount();
        for (String metric : List.of("Precision", "Recall", "F1", "ROC AUC")) {
            require(metricValue(table, metric).equals("N/A"), "Undefined " + metric + " must display N/A.");
        }
        panel.setMetrics(unavailable);
        require(table.getRowCount() == displayedRows, "A metrics refresh must replace rows rather than append.");
        panel.clearMetrics();
        require(table.getRowCount() == 0, "Clearing metrics must remove stale rows.");
    }

    private static void rankingOrder() {
        RankingPanel panel = new RankingPanel();
        JTable table = onlyComponent(panel, JTable.class);
        List<RankedRecord> records = new ArrayList<>();
        for (int recordIndex = 0; recordIndex < 35; recordIndex++) {
            records.add(new RankedRecord(String.format(Locale.ROOT, "ROW-%02d", recordIndex),
                    recordIndex / 100.0, "fixture contribution"));
        }
        records.add(new RankedRecord("TIE-B", 0.99, "second tied identifier"));
        records.add(new RankedRecord("TIE-A", 0.99, "first tied identifier"));
        records.add(new RankedRecord("A-LOW", 0.90001, "lower exact score"));
        records.add(new RankedRecord("Y-HIGH", 0.90002, "higher exact score"));
        List<RankedRecord> originalOrder = List.copyOf(records);
        panel.setRanking(records);

        require(records.equals(originalOrder), "Ranking must not sort the caller's list in place.");
        require(table.getRowCount() == 25, "The ranking must retain at most 25 rows.");
        require(table.getValueAt(0, 0).equals("TIE-A") && table.getValueAt(1, 0).equals("TIE-B"),
                "Equal probabilities must sort by identifier.");
        require(table.getValueAt(2, 0).equals("Y-HIGH") && table.getValueAt(3, 0).equals("A-LOW"),
                "Sorting must use exact numeric probabilities rather than rounded display strings.");
        require(table.getValueAt(0, 1).equals("99.00%"), "Ranking scores must display percentages.");
        records.clear();
        require(table.getRowCount() == 25, "Changing the input list must not alter displayed rows.");
        requireReadOnly(table);
    }

    private static void rankingReplacement() {
        RankingPanel panel = new RankingPanel();
        JTable table = onlyComponent(panel, JTable.class);
        panel.setRanking(List.of(new RankedRecord("OLD", 0.8, "old contribution")));
        panel.setRanking(List.of(new RankedRecord("NEW", 0.4, "new contribution")));
        require(table.getRowCount() == 1 && table.getValueAt(0, 0).equals("NEW"),
                "Ranking refresh must replace the previous model's rows.");
        expectInvalidArgument(() -> panel.setRanking(List.of(new RankedRecord("", 0.5, "reason"))));
        expectInvalidArgument(() -> panel.setRanking(List.of(new RankedRecord("BAD", Double.NaN, "reason"))));
        expectInvalidArgument(() -> panel.setRanking(List.of(new RankedRecord("BAD", 1.1, "reason"))));
        panel.clearRanking();
        require(table.getRowCount() == 0, "Clearing a ranking must remove stale rows.");
        panel.setRanking(List.of());
        require(table.getRowCount() == 0, "An empty eligible list must display no records.");
    }

    private static void costCallback() {
        CostControlPanel panel = new CostControlPanel();
        List<DecisionCosts> applied = new ArrayList<>();
        AtomicBoolean callbackOnEventThread = new AtomicBoolean();
        panel.setOnApply(costs -> {
            callbackOnEventThread.set(SwingUtilities.isEventDispatchThread());
            applied.add(costs);
        });
        namedTextField(panel, "missedPositiveCost").setText(" 9.0 ");
        namedTextField(panel, "unnecessaryOutreachCost").setText("1.0");
        applyButton(panel).doClick(0);
        require(applied.equals(List.of(new DecisionCosts(9.0, 1.0))),
                "Valid Apply must report the parsed costs exactly once.");
        require(callbackOnEventThread.get(), "The Apply callback must run on the EDT.");
        requireClose(panel.appliedCosts().threshold(), 0.1, "Applied threshold");
        require(thresholdLabel(panel).getText().contains("0.100000"), "The applied threshold must be visible.");
    }

    private static void invalidCosts() {
        CostControlPanel panel = new CostControlPanel();
        AtomicInteger callbacks = new AtomicInteger();
        panel.setOnApply(costs -> callbacks.incrementAndGet());
        JTextField missedCost = namedTextField(panel, "missedPositiveCost");
        JTextField outreachCost = namedTextField(panel, "unnecessaryOutreachCost");
        missedCost.setText("9");
        outreachCost.setText("1");
        applyButton(panel).doClick(0);
        String appliedThreshold = thresholdLabel(panel).getText();
        List<String[]> invalidPairs = List.of(
                new String[] {"", "1"}, new String[] {"not-a-number", "1"},
                new String[] {"0", "1"}, new String[] {"-2", "1"},
                new String[] {"NaN", "1"}, new String[] {"Infinity", "1"},
                new String[] {"9", "0"}, new String[] {"9", "-1"},
                new String[] {"9", "NaN"}, new String[] {"9", "Infinity"},
                new String[] {"1,5", "1"});
        for (String[] pair : invalidPairs) {
            missedCost.setText(pair[0]);
            outreachCost.setText(pair[1]);
            applyButton(panel).doClick(0);
            require(callbacks.get() == 1, "Invalid costs must not call the host.");
            require(panel.appliedCosts().equals(new DecisionCosts(9.0, 1.0)),
                    "Invalid costs must preserve the last applied costs.");
            require(thresholdLabel(panel).getText().equals(appliedThreshold),
                    "Invalid costs must preserve the visible applied threshold.");
        }
    }

    private static void costControlState() {
        CostControlPanel panel = new CostControlPanel();
        panel.setControlsEnabled(false);
        require(!applyButton(panel).isEnabled(), "Busy state must disable cost Apply.");
        for (JTextField field : components(panel, JTextField.class)) {
            require(!field.isEnabled(), "Busy state must disable both cost inputs.");
        }
        panel.setControlsEnabled(true);
        require(applyButton(panel).isEnabled(), "Cost Apply must re-enable after work finishes.");
        for (JTextField field : components(panel, JTextField.class)) {
            require(field.isEnabled(), "Both cost inputs must re-enable after work finishes.");
        }
    }

    private static void contourCache() {
        CountingQuadraticObjective original = new CountingQuadraticObjective(4);
        ComparisonReport.Comparison comparison = comparisonFixture(original,
                new double[] {1, 2, 3, 4}, new double[] {5, 6, 7, 8}, new double[] {9, 10, 11, 12});
        original.resetCounts();
        ContourProjection.PreparedContour prepared = ContourProjection.prepare(
                original, comparison, new String[] {"bias", "first", "second", "third"});
        require(original.valueCalls.get() == HEATMAP_WIDTH * HEATMAP_HEIGHT,
                "Preparation must evaluate the source objective once per heatmap sample.");
        require(!original.sourceEvaluatedOnEventThread.get(), "Source heatmap evaluations must run off EDT.");
        runOnEventDispatchThread(() -> {
            ContourPanel panel = new ContourPanel();
            panel.setComparison(prepared.objective(), prepared.classicalTrace(), prepared.acceleratedTrace());
            panel.setSize(760, 520);
            BufferedImage image = new BufferedImage(760, 520, BufferedImage.TYPE_INT_RGB);
            Graphics2D graphics = image.createGraphics();
            try {
                panel.paint(graphics);
                panel.paint(graphics);
            } finally {
                graphics.dispose();
            }
        });
        require(original.valueCalls.get() == HEATMAP_WIDTH * HEATMAP_HEIGHT,
                "Installing and repainting the contour must use cached objective samples.");
        require(!original.sourceEvaluatedOnEventThread.get(),
                "Contour installation must not evaluate the source on EDT.");
    }

    private static void projectionMath() {
        CountingQuadraticObjective original = new CountingQuadraticObjective(4);
        ComparisonReport.Comparison comparison = comparisonFixture(original,
                new double[] {1, 2, 3, 4}, new double[] {5, 6, 7, 8}, new double[] {9, 10, 11, 12});
        ContourProjection.PreparedContour prepared = ContourProjection.prepare(
                original, comparison, new String[] {"bias", "first", "second", "third"});
        double[] projectedPoint = {0.123456789, 0.987654321};
        int callsBeforeFallback = original.valueCalls.get();
        double expected = 0.5 * (9.0 * 9.0 + 2.0 * 10.0 * 10.0
                + 3.0 * projectedPoint[0] * projectedPoint[0] + 4.0 * projectedPoint[1] * projectedPoint[1]);
        requireClose(prepared.objective().value(projectedPoint), expected, "Off-grid slice value");
        require(original.valueCalls.get() == callsBeforeFallback + 1,
                "An off-grid point must evaluate the true full objective.");
        double[] gradient = prepared.objective().gradient(projectedPoint);
        requireClose(gradient[0], 3.0 * projectedPoint[0], "Projected first gradient coordinate");
        requireClose(gradient[1], 4.0 * projectedPoint[1], "Projected second gradient coordinate");
        require(Arrays.equals(prepared.classicalTrace().get(0).point(), new double[] {3.0, 4.0}),
                "Contour traces must project the selected full-vector coordinates.");
        require(prepared.description().contains("second") && prepared.description().contains("third"),
                "Contour description must identify the two displayed coefficients.");
        double[] exposedPoint = prepared.classicalTrace().get(0).point();
        exposedPoint[0] = 999.0;
        require(prepared.classicalTrace().get(0).point()[0] == 3.0,
                "Projected history must preserve defensive copies.");
        require(Arrays.equals(comparison.classical().result().trace().get(0).point(), new double[] {1, 2, 3, 4}),
                "Contour preparation must not modify optimizer histories.");

        OptimizationResult accelerated = comparison.accelerated().result();
        OptimizationResult unfinished = new OptimizationResult(
                accelerated.point(), accelerated.value(), accelerated.gradientNorm(),
                accelerated.iterations(), StopReason.MAX_ITERATIONS, accelerated.trace());
        ComparisonReport.Comparison withoutAcceleratedConvergence = new ComparisonReport.Comparison(
                comparison.classical(), new ComparisonReport.Run("Nesterov", unfinished, 0, 0));
        ContourProjection.PreparedContour fallback = ContourProjection.prepare(
                original, withoutAcceleratedConvergence, new String[] {"bias", "first", "second", "third"});
        double expectedClassicalReference = 0.5 * (5.0 * 5.0 + 2.0 * 6.0 * 6.0
                + 3.0 * projectedPoint[0] * projectedPoint[0] + 4.0 * projectedPoint[1] * projectedPoint[1]);
        requireClose(fallback.objective().value(projectedPoint), expectedClassicalReference,
                "Unfinished acceleration must use the classical reference coefficients");
    }

    private static void twoDimensions() {
        CountingQuadraticObjective original = new CountingQuadraticObjective(2);
        ComparisonReport.Comparison comparison = comparisonFixture(original,
                new double[] {1, 2}, new double[] {0.2, 0.3}, new double[] {0.1, 0.2});
        ContourProjection.PreparedContour prepared = ContourProjection.prepare(
                original, comparison, new String[] {"horizontal", "vertical"});
        double[] point = {1.234, -2.345};
        requireClose(prepared.objective().value(point), 0.5 * (point[0] * point[0] + 2.0 * point[1] * point[1]),
                "Two-dimensional objective value");
        require(Arrays.equals(prepared.objective().gradient(point), new double[] {point[0], 2.0 * point[1]}),
                "Two-dimensional contour must preserve the original gradient.");
        require(Arrays.equals(prepared.acceleratedTrace().get(1).point(), new double[] {0.1, 0.2}),
                "Two-dimensional traces must retain both coordinates.");
    }

    private static void invalidProjection() {
        ObjectiveFunction objective = new CountingQuadraticObjective(2);
        ComparisonReport.Comparison valid = comparisonFixture(objective,
                new double[] {1, 2}, new double[] {0.2, 0.3}, new double[] {0.1, 0.2});
        OptimizationResult emptyHistory = new OptimizationResult(
                new double[] {0, 0}, 0.0, 0.0, 1, StopReason.CONVERGED, List.of());
        ComparisonReport.Comparison empty = new ComparisonReport.Comparison(
                new ComparisonReport.Run("GD", emptyHistory, 0, 0), valid.accelerated());
        expectInvalidArgument(() -> ContourProjection.prepare(objective, empty, new String[] {"x", "y"}));
        OptimizationResult divergent = new OptimizationResult(
                new double[] {0, 0}, 0.0, 0.0, 1, StopReason.DIVERGED, valid.classical().result().trace());
        ComparisonReport.Comparison unusable = new ComparisonReport.Comparison(
                new ComparisonReport.Run("GD", divergent, 0, 0), valid.accelerated());
        expectInvalidArgument(() -> ContourProjection.prepare(objective, unusable, new String[] {"x", "y"}));
    }

    private static ComparisonReport.Comparison comparisonFixture(
            ObjectiveFunction objective, double[] initialPoint, double[] classicalPoint, double[] acceleratedPoint) {
        OptimizationResult classical = resultFixture(
                objective, initialPoint, classicalPoint, StopReason.MAX_ITERATIONS);
        OptimizationResult accelerated = resultFixture(objective, initialPoint, acceleratedPoint, StopReason.CONVERGED);
        return new ComparisonReport.Comparison(
                new ComparisonReport.Run("GD", classical, 0, 0),
                new ComparisonReport.Run("Nesterov", accelerated, 0, 0));
    }

    private static OptimizationResult resultFixture(
            ObjectiveFunction objective, double[] initialPoint, double[] finalPoint, StopReason stopReason) {
        double initialValue = objective.value(initialPoint);
        double finalValue = objective.value(finalPoint);
        double initialNorm = VectorMath.norm(objective.gradient(initialPoint));
        double finalNorm = VectorMath.norm(objective.gradient(finalPoint));
        return new OptimizationResult(finalPoint, finalValue, finalNorm, 1, stopReason, List.of(
                new TraceEntry(0, initialPoint, initialValue, initialNorm),
                new TraceEntry(1, finalPoint, finalValue, finalNorm)));
    }

    private static String metricValue(JTable table, String metric) {
        for (int rowIndex = 0; rowIndex < table.getRowCount(); rowIndex++) {
            if (metric.equals(table.getValueAt(rowIndex, 0))) {
                return table.getValueAt(rowIndex, 1).toString();
            }
        }
        throw new AssertionError("Missing metric row: " + metric);
    }

    private static JTextField namedTextField(Container container, String name) {
        return components(container, JTextField.class).stream()
                .filter(field -> name.equals(field.getName()))
                .findFirst().orElseThrow(() -> new AssertionError("Missing cost input: " + name));
    }

    private static JButton applyButton(CostControlPanel panel) {
        return components(panel, JButton.class).stream().filter(button -> button.getText().equals("Apply"))
                .findFirst().orElseThrow(() -> new AssertionError("Missing cost Apply button."));
    }

    private static JLabel thresholdLabel(CostControlPanel panel) {
        return components(panel, JLabel.class).stream()
                .filter(label -> label.getText().startsWith("Threshold:"))
                .findFirst().orElseThrow(() -> new AssertionError("Missing threshold label."));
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

    private static void requireReadOnly(JTable table) {
        for (int rowIndex = 0; rowIndex < table.getRowCount(); rowIndex++) {
            for (int columnIndex = 0; columnIndex < table.getColumnCount(); columnIndex++) {
                require(!table.getModel().isCellEditable(rowIndex, columnIndex), "GUI result cells must be read-only.");
            }
        }
    }

    private static void runOnEventDispatchThread(Runnable action) {
        try {
            SwingUtilities.invokeAndWait(action);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("GUI checks were interrupted.", exception);
        } catch (InvocationTargetException exception) {
            if (exception.getCause() instanceof Error error) {
                throw error;
            }
            if (exception.getCause() instanceof RuntimeException runtimeException) {
                throw runtimeException;
            }
            throw new IllegalStateException("GUI check failed.", exception.getCause());
        }
    }

    private static void expectInvalidArgument(Runnable action) {
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Invalid input must be rejected.");
    }

    private static void requireClose(double actual, double expected, String description) {
        require(Double.isFinite(actual) && Math.abs(actual - expected) <= 1e-11 * Math.max(1.0, Math.abs(expected)),
                description + ": expected " + expected + ", received " + actual);
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }

    private static final class CountingQuadraticObjective implements ObjectiveFunction {
        private final int dimension;
        private final AtomicInteger valueCalls = new AtomicInteger();
        private final AtomicBoolean sourceEvaluatedOnEventThread = new AtomicBoolean();

        private CountingQuadraticObjective(int dimension) {
            this.dimension = dimension;
        }

        @Override
        public int dimension() {
            return dimension;
        }

        @Override
        public double value(double[] point) {
            valueCalls.incrementAndGet();
            if (SwingUtilities.isEventDispatchThread()) {
                sourceEvaluatedOnEventThread.set(true);
            }
            double value = 0.0;
            for (int coordinateIndex = 0; coordinateIndex < dimension; coordinateIndex++) {
                value += 0.5 * (coordinateIndex + 1.0) * point[coordinateIndex] * point[coordinateIndex];
            }
            return value;
        }

        @Override
        public double[] gradient(double[] point) {
            double[] gradient = new double[dimension];
            for (int coordinateIndex = 0; coordinateIndex < dimension; coordinateIndex++) {
                gradient[coordinateIndex] = (coordinateIndex + 1.0) * point[coordinateIndex];
            }
            return gradient;
        }

        private void resetCounts() {
            valueCalls.set(0);
            sourceEvaluatedOnEventThread.set(false);
        }
    }
}
