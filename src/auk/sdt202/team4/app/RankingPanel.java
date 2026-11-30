package auk.sdt202.team4.app;

import java.awt.BorderLayout;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JScrollPane;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;

public final class RankingPanel extends JPanel {
    private static final int MAXIMUM_DISPLAYED_RECORDS = 25;

    private final DefaultTableModel tableModel;
    private final JLabel summaryLabel = new JLabel();

    public RankingPanel() {
        setLayout(new BorderLayout(8, 8));
        setBorder(BorderFactory.createTitledBorder("Held-out ranking (top 25)"));

        String[] columns = {"Record", "Score", "Top contributions"};
        tableModel = new DefaultTableModel(columns, 0) {
            @Override
            public boolean isCellEditable(int rowIndex, int columnIndex) {
                return false;
            }
        };

        JTable rankingTable = new JTable(tableModel);
        rankingTable.setName("heldOutRankingTable");
        rankingTable.getAccessibleContext().setAccessibleName("Held-out record score ranking");
        rankingTable.getAccessibleContext().setAccessibleDescription(
                "Scores descend numerically. Scroll horizontally to read full feature contributions.");
        rankingTable.setFillsViewportHeight(true);
        rankingTable.setRowHeight(24);
        rankingTable.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        rankingTable.getTableHeader().setReorderingAllowed(false);
        rankingTable.getColumnModel().getColumn(0).setPreferredWidth(150);
        rankingTable.getColumnModel().getColumn(1).setPreferredWidth(90);
        rankingTable.getColumnModel().getColumn(2).setPreferredWidth(700);
        add(new JScrollPane(rankingTable), BorderLayout.CENTER);

        summaryLabel.getAccessibleContext().setAccessibleName("Ranking summary");
        add(summaryLabel, BorderLayout.SOUTH);
        clearRanking();
    }

    public void setRanking(List<RankedRecord> records) {
        Objects.requireNonNull(records, "Ranking records are required.");
        List<RankedRecord> sortedRecords = new ArrayList<>(records);
        for (RankedRecord record : sortedRecords) {
            Objects.requireNonNull(record, "Ranking records cannot contain null rows.");
        }
        sortedRecords.sort(RankingPanel::compareRecords);

        tableModel.setRowCount(0);
        int displayedCount = Math.min(MAXIMUM_DISPLAYED_RECORDS, sortedRecords.size());
        for (int rowIndex = 0; rowIndex < displayedCount; rowIndex++) {
            RankedRecord record = sortedRecords.get(rowIndex);
            String score = String.format(Locale.ROOT, "%.2f%%", 100.0 * record.probability());
            tableModel.addRow(new Object[] {record.identifier(), score, record.contributionsSummary()});
        }

        if (sortedRecords.isEmpty()) {
            summaryLabel.setText("No held-out records meet the current threshold.");
        } else {
            summaryLabel.setText(String.format(Locale.ROOT,
                    "Showing %d of %d eligible held-out records.", displayedCount, sortedRecords.size()));
        }
    }

    public void setSummary(int eligibleCount, int totalCount, double threshold) {
        if (eligibleCount < 0 || totalCount < eligibleCount
                || !Double.isFinite(threshold) || threshold < 0.0 || threshold > 1.0) {
            throw new IllegalArgumentException("Ranking counts and threshold must be valid.");
        }
        summaryLabel.setText(String.format(Locale.ROOT,
                "Showing %d of %d eligible records (%d held-out; threshold %.6f).",
                tableModel.getRowCount(), eligibleCount, totalCount, threshold));
    }

    public void clearRanking() {
        tableModel.setRowCount(0);
        summaryLabel.setText("Train a model to show held-out record scores and feature contributions.");
    }

    private static int compareRecords(RankedRecord left, RankedRecord right) {
        int scoreComparison = Double.compare(right.probability(), left.probability());
        if (scoreComparison != 0) {
            return scoreComparison;
        }
        return left.identifier().compareTo(right.identifier());
    }

    public record RankedRecord(String identifier, double probability, String contributionsSummary) {
        public RankedRecord {
            if (identifier == null || identifier.isBlank()) {
                throw new IllegalArgumentException("A source-record identifier is required.");
            }
            if (!Double.isFinite(probability) || probability < 0.0 || probability > 1.0) {
                throw new IllegalArgumentException("Record probabilities must be finite and between zero and one.");
            }
            Objects.requireNonNull(contributionsSummary, "Feature contributions are required.");
        }
    }
}
