package auk.sdt202.team4.app;

import java.awt.BorderLayout;
import java.util.Locale;
import java.util.Objects;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;

public final class MetricsPanel extends JPanel {
    private final DefaultTableModel tableModel;
    private final JLabel statusLabel = new JLabel();

    public MetricsPanel() {
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createTitledBorder("Held-out metrics"));

        String[] columns = {"Metric", "Value"};
        tableModel = new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int rowIndex, int columnIndex) {
                return false;
            }
        };

        JTable metricsTable = new JTable(tableModel);
        metricsTable.setName("heldOutMetricsTable");
        metricsTable.getAccessibleContext().setAccessibleName("Held-out evaluation metrics");
        metricsTable.setFillsViewportHeight(true);
        metricsTable.setRowHeight(24);
        metricsTable.getTableHeader().setReorderingAllowed(false);
        metricsTable.getColumnModel().getColumn(0).setPreferredWidth(240);
        metricsTable.getColumnModel().getColumn(1).setPreferredWidth(200);
        add(new JScrollPane(metricsTable), BorderLayout.CENTER);

        statusLabel.getAccessibleContext().setAccessibleName("Metrics status");
        add(statusLabel, BorderLayout.SOUTH);
        clearMetrics();
    }

    public void setMetrics(Evaluation.Metrics metrics) {
        Objects.requireNonNull(metrics, "Held-out metrics are required.");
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
        statusLabel.setText("Held-out evaluation at threshold " + formatMetric(metrics.threshold()) + ".");
    }

    public void clearMetrics() {
        tableModel.setRowCount(0);
        statusLabel.setText("Load a cohort and train a model to view held-out metrics.");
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
