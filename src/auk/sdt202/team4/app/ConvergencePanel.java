package auk.sdt202.team4.app;

import auk.sdt202.team4.optimization.OptimizationResult.TraceEntry;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.util.List;
import java.util.Locale;
import javax.swing.JPanel;

/**
 * Line chart of objective value against update number for both optimizers.
 *
 * A log-scaled vertical axis keeps both the early fast decrease and the long
 * flat tail visible, which is what makes the comparison between classical
 * gradient descent and Nesterov acceleration readable in one view. Like
 * {@link ContourPanel}, this component only consumes trace entries and never
 * calls an optimizer itself.
 */
public final class ConvergencePanel extends JPanel {
    private static final int MARGIN = 56;
    private static final Color CLASSICAL_COLOR = new Color(0x1f, 0x77, 0xb4);
    private static final Color ACCELERATED_COLOR = new Color(0xd6, 0x27, 0x28);

    private List<TraceEntry> classicalTrace = List.of();
    private List<TraceEntry> acceleratedTrace = List.of();
    private int maximumUpdate;
    private double minimumLevel;
    private double maximumLevel;

    public ConvergencePanel() {
        setPreferredSize(new Dimension(760, 360));
        setBackground(Color.WHITE);
    }

    /** Replaces both traces and repaints. Pass empty lists to clear the chart. */
    public void setComparison(List<TraceEntry> newClassical, List<TraceEntry> newAccelerated) {
        this.classicalTrace = List.copyOf(newClassical);
        this.acceleratedTrace = List.copyOf(newAccelerated);
        computeScale();
        repaint();
    }

    private void computeScale() {
        maximumUpdate = 1;
        minimumLevel = Double.POSITIVE_INFINITY;
        maximumLevel = Double.NEGATIVE_INFINITY;
        measure(classicalTrace);
        measure(acceleratedTrace);
        if (!Double.isFinite(minimumLevel)) {
            minimumLevel = 0.0;
            maximumLevel = 1.0;
        }
    }

    private void measure(List<TraceEntry> trace) {
        for (TraceEntry entry : trace) {
            maximumUpdate = Math.max(maximumUpdate, entry.iteration());
            double level = Math.log1p(Math.max(0.0, entry.value()));
            minimumLevel = Math.min(minimumLevel, level);
            maximumLevel = Math.max(maximumLevel, level);
        }
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        super.paintComponent(graphics);
        Graphics2D g = (Graphics2D) graphics.create();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        try {
            if (classicalTrace.isEmpty() && acceleratedTrace.isEmpty()) {
                g.setColor(Color.DARK_GRAY);
                g.drawString("Run a comparison to plot objective convergence.",
                        MARGIN, getHeight() / 2);
                return;
            }
            drawAxes(g);
            drawLine(g, classicalTrace, CLASSICAL_COLOR);
            drawLine(g, acceleratedTrace, ACCELERATED_COLOR);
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
        g.setColor(Color.LIGHT_GRAY);
        g.drawRect(plotLeft, plotTop, plotRight - plotLeft, plotBottom - plotTop);
        g.setColor(Color.BLACK);
        g.drawString("0", plotLeft - 8, plotBottom + 14);
        g.drawString(String.valueOf(maximumUpdate), plotRight - 30, plotBottom + 14);
        g.drawString("update", (plotLeft + plotRight) / 2 - 18, plotBottom + 28);
        g.drawString(formatLevel(maximumLevel), 2, plotTop + 8);
        g.drawString(formatLevel(minimumLevel), 2, plotBottom);
        g.drawString("log(1+objective)", 2, plotTop - 10);
    }

    private static String formatLevel(double level) {
        return String.format(Locale.ROOT, "%.3g", level);
    }

    private void drawLine(Graphics2D g, List<TraceEntry> trace, Color color) {
        g.setColor(color);
        g.setStroke(new BasicStroke(1.8f));
        int plotLeft = MARGIN;
        int plotRight = getWidth() - MARGIN;
        int plotTop = MARGIN;
        int plotBottom = getHeight() - MARGIN;
        int[] xPixels = new int[trace.size()];
        int[] yPixels = new int[trace.size()];
        for (int index = 0; index < trace.size(); index++) {
            TraceEntry entry = trace.get(index);
            xPixels[index] = plotLeft + (int) Math.round(
                    (double) entry.iteration() / maximumUpdate * (plotRight - plotLeft));
            double level = Math.log1p(Math.max(0.0, entry.value()));
            double normalized = maximumLevel == minimumLevel
                    ? 0.5
                    : (level - minimumLevel) / (maximumLevel - minimumLevel);
            yPixels[index] = plotBottom - (int) Math.round(normalized * (plotBottom - plotTop));
        }
        g.drawPolyline(xPixels, yPixels, trace.size());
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
}
