package auk.sdt202.team4.app;

import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.GridLayout;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Consumer;
import javax.swing.BorderFactory;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTextField;

public final class CostControlPanel extends JPanel {
    private final JTextField missedPositiveField = new JTextField("1.0", 12);
    private final JTextField unnecessaryOutreachField = new JTextField("1.0", 12);
    private final JLabel thresholdLabel = new JLabel("Threshold: 0.500000");
    private final JLabel errorLabel = new JLabel(" ");
    private final JButton applyButton = new JButton("Apply");

    private DecisionCosts appliedCosts = new DecisionCosts(1.0, 1.0);
    private Consumer<DecisionCosts> onApply = costs -> {
    };

    public CostControlPanel() {
        setBorder(BorderFactory.createTitledBorder("Decision costs"));
        setLayout(new BorderLayout(8, 12));
        configureInputFields();

        JPanel formPanel = new JPanel(new GridLayout(0, 2, 8, 8));
        JLabel missedPositiveLabel = new JLabel("Missed positive cost:");
        missedPositiveLabel.setLabelFor(missedPositiveField);
        formPanel.add(missedPositiveLabel);
        formPanel.add(missedPositiveField);

        JLabel unnecessaryOutreachLabel = new JLabel("Unnecessary outreach cost:");
        unnecessaryOutreachLabel.setLabelFor(unnecessaryOutreachField);
        formPanel.add(unnecessaryOutreachLabel);
        formPanel.add(unnecessaryOutreachField);

        thresholdLabel.getAccessibleContext().setAccessibleName("Applied decision threshold");
        formPanel.add(thresholdLabel);
        applyButton.setName("applyDecisionCosts");
        applyButton.getAccessibleContext().setAccessibleName("Apply decision costs");
        applyButton.addActionListener(event -> applyCosts());
        formPanel.add(applyButton);
        add(formPanel, BorderLayout.NORTH);

        JPanel explanationPanel = new JPanel();
        explanationPanel.setLayout(new BoxLayout(explanationPanel, BoxLayout.Y_AXIS));
        errorLabel.setForeground(new Color(150, 20, 20));
        errorLabel.getAccessibleContext().setAccessibleName("Decision cost validation error");
        explanationPanel.add(errorLabel);
        explanationPanel.add(new JLabel(
                "<html>Apply updates the ranking threshold.<br>Model weights are not retrained.</html>"));
        add(explanationPanel, BorderLayout.CENTER);
    }

    public DecisionCosts currentCosts() {
        double missedPositive = parsePositiveCost(missedPositiveField, "Missed positive cost");
        double unnecessaryOutreach = parsePositiveCost(unnecessaryOutreachField, "Unnecessary outreach cost");
        DecisionCosts costs = new DecisionCosts(missedPositive, unnecessaryOutreach);
        appliedCosts = costs;
        thresholdLabel.setText(String.format(Locale.ROOT, "Threshold: %.6f", costs.threshold()));
        errorLabel.setText(" ");
        return costs;
    }

    public DecisionCosts appliedCosts() {
        return appliedCosts;
    }

    public void setOnApply(Consumer<DecisionCosts> callback) {
        onApply = Objects.requireNonNull(callback, "A cost-application callback is required.");
    }

    public void setControlsEnabled(boolean enabled) {
        missedPositiveField.setEnabled(enabled);
        unnecessaryOutreachField.setEnabled(enabled);
        applyButton.setEnabled(enabled);
    }

    private void configureInputFields() {
        missedPositiveField.setName("missedPositiveCost");
        missedPositiveField.getAccessibleContext().setAccessibleName("Missed positive cost");
        unnecessaryOutreachField.setName("unnecessaryOutreachCost");
        unnecessaryOutreachField.getAccessibleContext().setAccessibleName("Unnecessary outreach cost");
        missedPositiveField.addActionListener(event -> applyCosts());
        unnecessaryOutreachField.addActionListener(event -> applyCosts());
    }

    private void applyCosts() {
        if (!applyButton.isEnabled()) {
            return;
        }
        DecisionCosts costs;
        try {
            costs = currentCosts();
        } catch (IllegalArgumentException exception) {
            errorLabel.setText(exception.getMessage());
            return;
        }
        onApply.accept(costs);
    }

    private static double parsePositiveCost(JTextField field, String fieldName) {
        double value;
        try {
            value = Double.parseDouble(field.getText().trim());
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(
                    fieldName + " must be a positive finite decimal, such as 1.0.", exception);
        }
        if (!Double.isFinite(value) || value <= 0.0) {
            throw new IllegalArgumentException(fieldName + " must be positive and finite.");
        }
        return value;
    }
}
