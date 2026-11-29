package auk.sdt202.team4.app;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.util.Locale;

/**
 * Held-out metrics display. This is a teammate-owned panel.
 *
 * Contract: expose {@code void setMetrics(Evaluation.Metrics metrics)} and
 * refresh a two-column table (Metric | Value). Suggested rows: accuracy,
 * precision, recall, F1, ROC AUC, log-loss, Brier score, and the four confusion
 * counts (TP/FP/TN/FN). Use {@link #formatMetric(double)} for finite values and
 * show "N/A" for NaN, exactly as the console output does.
 *
 * The host ({@link RetentionRadarGui}) will call this after a held-out
 * evaluation completes.
 */
public final class MetricsPanel extends JPanel {
    private final DefaultTableModel tableModel;

    public MetricsPanel() {
        setLayout(new BorderLayout());
        setBorder(BorderFactory.createTitledBorder("Held-out metrics"));
        String[] columns = {"Metric", "Value"};
        tableModel = new DefaultTableModel(columns, 0);
        add(new JLabel("Metrics table — to be implemented"), BorderLayout.CENTER);
    }

    // TODO teammate: replace the placeholder label above with:
    //   add(new JTable(tableModel), BorderLayout.CENTER);
    // and implement the method below.
    public void setMetrics(Evaluation.Metrics metrics) {
        tableModel.setRowCount(0);
        addRow("Records", String.valueOf(metrics.count()));
        addRow("Accuracy", formatMetric(metrics.accuracy()));
        addRow("Precision", formatMetric(metrics.precision()));
        addRow("Recall", formatMetric(metrics.recall()));
        addRow("F1", formatMetric(metrics.f1()));
        addRow("ROC AUC", formatMetric(metrics.auc()));
        addRow("Log-loss", formatMetric(metrics.logLoss()));
        addRow("Brier", formatMetric(metrics.brierScore()));
        addRow("TP / FP / TN / FN",
                metrics.truePositive() + " / " + metrics.falsePositive()
                        + " / " + metrics.trueNegative() + " / " + metrics.falseNegative());
    }

    private void addRow(String metric, String value) {
        tableModel.addRow(new Object[] {metric, value});
    }

    private static String formatMetric(double value) {
        if (!Double.isFinite(value)) {
            return "N/A";
        }
        return String.format(Locale.ROOT, "%.5f", value);
    }
}
