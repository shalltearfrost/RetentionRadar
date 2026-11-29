package auk.sdt202.team4.app;

import javax.swing.BorderFactory;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;
import java.awt.GridLayout;

/**
 * Illustrative error-cost controls. This is a teammate-owned panel.
 *
 * Contract: two text fields for the missed-positive and unnecessary-outreach
 * costs, an "Apply" action that constructs a {@link DecisionCosts}, and a label
 * showing the resulting threshold. Costs change only the ranking threshold; the
 * trained model weights must not be touched, exactly as menu option 7 behaves.
 *
 * The host ({@link RetentionRadarGui}) owns the fitted model and re-derives the
 * ranking when the threshold changes; this panel only collects costs and reports
 * the threshold through {@link #currentCosts()}.
 */
public final class CostControlPanel extends JPanel {
    private final JTextField missedPositiveField = new JTextField("1.0");
    private final JTextField unnecessaryOutreachField = new JTextField("1.0");
    private final JLabel thresholdLabel = new JLabel("Threshold: 0.500000");

    public CostControlPanel() {
        setBorder(BorderFactory.createTitledBorder("Decision costs"));
        setLayout(new GridLayout(0, 2, 8, 8));
        add(new JLabel("Missed positive cost:"));
        add(missedPositiveField);
        add(new JLabel("Unnecessary outreach cost:"));
        add(unnecessaryOutreachField);
        add(thresholdLabel);
        add(new JLabel("(weights are not retrained)"));
    }

    // TODO teammate: wire an "Apply" button that calls this and refreshes the
    // ranking through the host using the returned costs.
    public DecisionCosts currentCosts() {
        double missed = Double.parseDouble(missedPositiveField.getText().trim());
        double outreach = Double.parseDouble(unnecessaryOutreachField.getText().trim());
        DecisionCosts costs = new DecisionCosts(missed, outreach);
        thresholdLabel.setText(String.format(java.util.Locale.ROOT,
                "Threshold: %.6f", costs.threshold()));
        return costs;
    }
}
