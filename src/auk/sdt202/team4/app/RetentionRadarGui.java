package auk.sdt202.team4.app;

import auk.sdt202.team4.optimization.OptimizerConfig;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Dimension;
import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.JButton;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JPanel;
import javax.swing.JTabbedPane;
import javax.swing.SwingUtilities;

/**
 * Graphical shell for RetentionRadar, launched by {@code RetentionRadarApp --gui}.
 *
 * Completed in this file: the window, the tabbed layout, and the wiring that
 * runs the bundled quadratic comparison and feeds both visualisation panels
 * ({@link ContourPanel} and {@link ConvergencePanel}) on launch and on demand.
 *
 * TODO (teammate): extend {@link #buildControls()} with buttons that mirror the
 * console menu — Load UCI cohort, Load synthetic cohort, Train classical GD,
 * Train Nesterov, Compare and evaluate, Show ranking, Run verification. Each
 * button should reuse the training/evaluation methods already in
 * {@link RetentionRadarApp} and feed the results into {@link MetricsPanel},
 * {@link RankingPanel} and {@link CostControlPanel}. Keep all data loading and
 * optimization in the driver methods; this shell only calls them and displays
 * results.
 */
public final class RetentionRadarGui {
    private final ContourPanel contourPanel = new ContourPanel();
    private final ConvergencePanel convergencePanel = new ConvergencePanel();
    private final MetricsPanel metricsPanel = new MetricsPanel();
    private final RankingPanel rankingPanel = new RankingPanel();
    private final CostControlPanel costControlPanel = new CostControlPanel();

    private void buildAndShow() {
        JFrame frame = new JFrame("RetentionRadar - gradient descent GUI");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setLayout(new BorderLayout());

        JTabbedPane tabs = new JTabbedPane();
        tabs.addTab("Contour", contourPanel);
        tabs.addTab("Convergence", convergencePanel);
        tabs.addTab("Metrics", metricsPanel);
        tabs.addTab("Ranking", rankingPanel);
        tabs.addTab("Costs", costControlPanel);
        frame.add(tabs, BorderLayout.CENTER);
        frame.add(buildControls(), BorderLayout.WEST);

        frame.setSize(960, 620);
        frame.setMinimumSize(new Dimension(720, 480));
        frame.setLocationRelativeTo(null);
        frame.setVisible(true);

        runQuadraticComparison();
    }

    private JPanel buildControls() {
        JPanel panel = new JPanel();
        panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
        panel.setBorder(BorderFactory.createTitledBorder("Actions"));

        JButton quadraticButton = new JButton("Quadratic comparison");
        quadraticButton.addActionListener(event -> runQuadraticComparison());
        quadraticButton.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(quadraticButton);

        // TODO teammate: add the buttons below, each calling the matching
        // RetentionRadarApp method and updating the relevant tab(s).
        panel.add(Box.createVerticalStrut(12));
        JLabel pending = new JLabel("<html>UCI, training, ranking<br>and cost controls:<br>to be implemented</html>");
        pending.setAlignmentX(Component.LEFT_ALIGNMENT);
        panel.add(pending);
        return panel;
    }

    // Uses the same objective, start and configuration as the --compare mode so
    // the GUI and console output stay directly comparable.
    private void runQuadraticComparison() {
        QuadraticObjective objective = new QuadraticObjective(1000.0);
        OptimizerConfig config = new OptimizerConfig(0.001, 1e-6, 100_000, 25);
        double[] start = {1.0, 1.0};
        ComparisonReport.Comparison comparison = ComparisonReport.compare(objective, start, config);
        contourPanel.setComparison(objective,
                comparison.classical().result().trace(),
                comparison.accelerated().result().trace());
        convergencePanel.setComparison(
                comparison.classical().result().trace(),
                comparison.accelerated().result().trace());
    }

    /** Entry point called from RetentionRadarApp when the --gui flag is used. */
    public static void launch() {
        SwingUtilities.invokeLater(() -> new RetentionRadarGui().buildAndShow());
    }
}
