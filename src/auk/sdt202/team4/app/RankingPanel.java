package auk.sdt202.team4.app;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTable;
import javax.swing.table.DefaultTableModel;
import java.awt.BorderLayout;
import java.util.List;
import java.util.Locale;

/**
 * Top-N held-out record ranking. This is a teammate-owned panel.
 *
 * Contract: expose {@code void setRanking(List<RankedRecord> records)} where
 * {@link RankedRecord} carries a source-row identifier, a probability score,
 * and the two largest signed feature contributions. Display them in a table
 * sorted by descending score, mirroring {@link Watchlist#print}.
 *
 * The host ({@link RetentionRadarGui}) computes the ranking from a fitted
 * model and a {@link DecisionCosts} threshold, then calls setRanking.
 */
public final class RankingPanel extends JPanel {
    private final DefaultTableModel tableModel;

    public RankingPanel() {
        setLayout(new BorderLayout());
        setBorder(BorderFactory.createTitledBorder("Held-out ranking (top 25)"));
        String[] columns = {"Record", "Score", "Top contributions"};
        tableModel = new DefaultTableModel(columns, 0);
        add(new JLabel("Ranking table — to be implemented"), BorderLayout.CENTER);
    }

    // TODO teammate: replace the placeholder label above with:
    //   add(new JTable(tableModel), BorderLayout.CENTER);
    // and implement the method below.
    public void setRanking(List<RankedRecord> records) {
        tableModel.setRowCount(0);
        for (RankedRecord record : records) {
            tableModel.addRow(new Object[] {
                    record.identifier(),
                    String.format(Locale.ROOT, "%.2f%%", 100.0 * record.probability()),
                    record.contributionsSummary()
            });
        }
    }

    /** Immutable row used by setRanking; build these in the host from Watchlist data. */
    public record RankedRecord(String identifier, double probability, String contributionsSummary) {
    }
}
