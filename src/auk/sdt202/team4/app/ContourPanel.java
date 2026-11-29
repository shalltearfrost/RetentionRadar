package auk.sdt202.team4.app;

import auk.sdt202.team4.optimization.ObjectiveFunction;
import auk.sdt202.team4.optimization.OptimizerConfig;
import auk.sdt202.team4.optimization.OptimizationResult.TraceEntry;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.util.List;
import java.util.Locale;
import javax.swing.JFrame;
import javax.swing.JPanel;
import javax.swing.SwingUtilities;

/**
 * Graphical counterpart of {@link AsciiContour}. It samples a two-dimensional
 * objective on a fixed grid, draws the result as a colour heatmap, and overlays
 * the sampled ordinary iterates of classical gradient descent and Nesterov
 * acceleration as polylines so the two trajectories can be compared visually.
 *
 * The panel only depends on the shared {@link ObjectiveFunction} and
 * {@link TraceEntry} types. It never loads data or calls an optimizer itself, so
 * it can be embedded in any window or exercised with mock data independently of
 * the console driver.
 */
public final class ContourPanel extends JPanel {
    private static final int SAMPLE_WIDTH = 220;
    private static final int SAMPLE_HEIGHT = 160;
    private static final int MARGIN = 48;
    private static final Color CLASSICAL_COLOR = new Color(0x1f, 0x77, 0xb4);
    private static final Color ACCELERATED_COLOR = new Color(0xd6, 0x27, 0x28);

    private ObjectiveFunction objective;
    private List<TraceEntry> classicalTrace = List.of();
    private List<TraceEntry> acceleratedTrace = List.of();
    private double minimumX;
    private double maximumX;
    private double minimumY;
    private double maximumY;
    private BufferedImage heatmap;

    public ContourPanel() {
        setPreferredSize(new Dimension(760, 520));
        setBackground(Color.WHITE);
    }

    /**
     * Replaces the displayed objective and both optimizer paths, then repaints.
     * Pass a null objective or empty traces to clear the panel.
     */
    public void setComparison(ObjectiveFunction newObjective,
            List<TraceEntry> newClassical, List<TraceEntry> newAccelerated) {
        this.objective = newObjective;
        this.classicalTrace = List.copyOf(newClassical);
        this.acceleratedTrace = List.copyOf(newAccelerated);
        if (objective == null || objective.dimension() != 2
                || classicalTrace.isEmpty() || acceleratedTrace.isEmpty()) {
            heatmap = null;
            repaint();
            return;
        }
        computeBounds();
        renderHeatmap();
        repaint();
    }

    private void computeBounds() {
        minimumX = Double.POSITIVE_INFINITY;
        maximumX = Double.NEGATIVE_INFINITY;
        minimumY = Double.POSITIVE_INFINITY;
        maximumY = Double.NEGATIVE_INFINITY;
        extendBounds(classicalTrace);
        extendBounds(acceleratedTrace);
        double marginX = Math.max(0.1, 0.12 * (maximumX - minimumX));
        double marginY = Math.max(0.1, 0.12 * (maximumY - minimumY));
        minimumX -= marginX;
        maximumX += marginX;
        minimumY -= marginY;
        maximumY += marginY;
    }

    private void extendBounds(List<TraceEntry> trace) {
        for (TraceEntry entry : trace) {
            double[] point = entry.point();
            minimumX = Math.min(minimumX, point[0]);
            maximumX = Math.max(maximumX, point[0]);
            minimumY = Math.min(minimumY, point[1]);
            maximumY = Math.max(maximumY, point[1]);
        }
    }

    // The objective is sampled once per comparison into a cached image, so window
    // resizes do not re-evaluate a potentially expensive objective function.
    private void renderHeatmap() {
        heatmap = new BufferedImage(SAMPLE_WIDTH, SAMPLE_HEIGHT, BufferedImage.TYPE_INT_RGB);
        double minimumLevel = Double.POSITIVE_INFINITY;
        double maximumLevel = Double.NEGATIVE_INFINITY;
        double[][] levels = new double[SAMPLE_HEIGHT][SAMPLE_WIDTH];
        for (int row = 0; row < SAMPLE_HEIGHT; row++) {
            for (int column = 0; column < SAMPLE_WIDTH; column++) {
                double level = Math.log1p(
                        Math.max(0.0, objective.value(new double[] {sampleX(column), sampleY(row)})));
                levels[row][column] = level;
                minimumLevel = Math.min(minimumLevel, level);
                maximumLevel = Math.max(maximumLevel, level);
            }
        }
        for (int row = 0; row < SAMPLE_HEIGHT; row++) {
            for (int column = 0; column < SAMPLE_WIDTH; column++) {
                double normalized = maximumLevel == minimumLevel
                        ? 0.0
                        : (levels[row][column] - minimumLevel) / (maximumLevel - minimumLevel);
                heatmap.setRGB(column, row, heatColor(normalized).getRGB());
            }
        }
    }

    private double sampleX(int column) {
        return minimumX + column * (maximumX - minimumX) / (SAMPLE_WIDTH - 1);
    }

    private double sampleY(int row) {
        return maximumY - row * (maximumY - minimumY) / (SAMPLE_HEIGHT - 1);
    }

    // Cool blue near the minimum, warm red near the maximum, mirroring the ASCII
    // shades in AsciiContour so the two representations stay consistent.
    private static Color heatColor(double normalized) {
        float hue = (float) ((1.0 - normalized) * 0.66);
        return Color.getHSBColor(hue, 0.85f, 0.95f);
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        try {
            if (heatmap == null) {
                g.setColor(Color.DARK_GRAY);
                g.drawString("Run a comparison to display the objective contour and optimizer paths.",
                        MARGIN, getHeight() / 2);
                return;
            }
            g.drawImage(heatmap, MARGIN, MARGIN,
                    getWidth() - 2 * MARGIN, getHeight() - 2 * MARGIN, null);
            drawAxes(g);
            drawPath(g, classicalTrace, CLASSICAL_COLOR);
            drawPath(g, acceleratedTrace, ACCELERATED_COLOR);
            drawLegend(g);
        } finally {
            g.dispose();
        }
    }

    private void drawAxes(Graphics2D g) {
        int plotLeft = MARGIN;
        int plotRight = getWidth() - MARGIN;
        int plotTop = MARGIN;
        int plotBottom = getHeight() - MARGIN;
        g.setColor(Color.BLACK);
        g.drawRect(plotLeft, plotTop, plotRight - plotLeft, plotBottom - plotTop);
        g.drawString(String.format(Locale.ROOT, "x: [%.3g, %.3g]", minimumX, maximumX),
                plotLeft, plotBottom + 18);
        g.drawString(String.format(Locale.ROOT, "y: [%.3g, %.3g]", minimumY, maximumY),
                plotLeft, plotBottom + 34);
    }

    private void drawPath(Graphics2D g, List<TraceEntry> trace, Color color) {
        g.setColor(color);
        g.setStroke(new BasicStroke(1.8f));
        int plotLeft = MARGIN;
        int plotRight = getWidth() - MARGIN;
        int plotTop = MARGIN;
        int plotBottom = getHeight() - MARGIN;
        int[] xPixels = new int[trace.size()];
        int[] yPixels = new int[trace.size()];
        for (int index = 0; index < trace.size(); index++) {
            double[] point = trace.get(index).point();
            xPixels[index] = plotLeft + (int) Math.round(
                    (point[0] - minimumX) / (maximumX - minimumX) * (plotRight - plotLeft));
            yPixels[index] = plotBottom - (int) Math.round(
                    (point[1] - minimumY) / (maximumY - minimumY) * (plotBottom - plotTop));
        }
        g.drawPolyline(xPixels, yPixels, trace.size());
        g.fillOval(xPixels[0] - 3, yPixels[0] - 3, 7, 7);
        int last = trace.size() - 1;
        g.fillRect(xPixels[last] - 3, yPixels[last] - 3, 7, 7);
    }

    private void drawLegend(Graphics2D g) {
        int x = getWidth() - MARGIN - 150;
        int y = MARGIN + 12;
        g.setColor(CLASSICAL_COLOR);
        g.drawLine(x, y, x + 24, y);
        g.setColor(Color.BLACK);
        g.drawString("Classical GD", x + 30, y + 4);
        g.setColor(ACCELERATED_COLOR);
        g.drawLine(x, y + 18, x + 24, y + 18);
        g.setColor(Color.BLACK);
        g.drawString("Nesterov", x + 30, y + 22);
    }

    // Standalone demo: runs the bundled quadratic comparison so the panel can be
    // developed and screenshotted without the full driver or a data file.
    public static void main(String[] arguments) {
        QuadraticObjective objective = new QuadraticObjective(1000.0);
        OptimizerConfig config = new OptimizerConfig(0.001, 1e-6, 100_000, 25);
        double[] start = {1.0, 1.0};
        ComparisonReport.Comparison comparison = ComparisonReport.compare(objective, start, config);

        SwingUtilities.invokeLater(() -> {
            ContourPanel panel = new ContourPanel();
            panel.setComparison(objective,
                    comparison.classical().result().trace(),
                    comparison.accelerated().result().trace());
            JFrame frame = new JFrame("RetentionRadar - contour demo");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.add(panel);
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
        });
    }
}
