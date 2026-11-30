package auk.sdt202.team4.app;

import auk.sdt202.team4.optimization.ObjectiveFunction;
import auk.sdt202.team4.optimization.OptimizationResult;
import auk.sdt202.team4.optimization.OptimizationResult.TraceEntry;
import auk.sdt202.team4.optimization.StopReason;
import java.util.ArrayList;
import java.util.List;

public final class ContourProjection {
    private static final int SAMPLE_WIDTH = 220;
    private static final int SAMPLE_HEIGHT = 160;

    private ContourProjection() {
    }

    public static PreparedContour prepare(ObjectiveFunction objective,
            ComparisonReport.Comparison comparison, String[] featureNames) {
        validateComparison(objective, comparison, featureNames);
        OptimizationResult classicalResult = comparison.classical().result();
        OptimizationResult acceleratedResult = comparison.accelerated().result();
        int dimension = objective.dimension();
        validateTrace(classicalResult.trace(), dimension);
        validateTrace(acceleratedResult.trace(), dimension);

        ObjectiveFunction displayedObjective = objective;
        List<TraceEntry> classicalTrace = classicalResult.trace();
        List<TraceEntry> acceleratedTrace = acceleratedResult.trace();
        String description;
        if (dimension == 2) {
            description = "x: " + featureNames[0] + "; y: " + featureNames[1]
                    + ". Genuine two-dimensional objective; paths show ordinary optimizer iterates.";
        } else {
            int xCoefficient = dimension - 2;
            int yCoefficient = dimension - 1;
            boolean useAcceleratedReference = acceleratedResult.stopReason() == StopReason.CONVERGED;
            OptimizationResult referenceResult = useAcceleratedReference
                    ? acceleratedResult : classicalResult;
            double[] referenceWeights = referenceResult.point();
            validatePoint(referenceWeights, dimension);
            displayedObjective = new CoefficientSlice(
                    objective, referenceWeights, xCoefficient, yCoefficient);
            classicalTrace = project(classicalTrace, xCoefficient, yCoefficient);
            acceleratedTrace = project(acceleratedTrace, xCoefficient, yCoefficient);
            String referenceMethod = useAcceleratedReference ? "Nesterov" : "Classical GD";
            description = "x: " + featureNames[xCoefficient] + "; y: " + featureNames[yCoefficient]
                    + ". Other coefficients are held at " + referenceMethod + "'s final values. "
                    + "Paths project ordinary full-vector iterates, not two-dimensional slice updates.";
        }

        PlotBounds bounds = findBounds(classicalTrace, acceleratedTrace);
        ObjectiveFunction cachedObjective = new CachedGridObjective(displayedObjective, bounds);
        return new PreparedContour(cachedObjective, classicalTrace, acceleratedTrace, description);
    }

    private static void validateComparison(ObjectiveFunction objective,
            ComparisonReport.Comparison comparison, String[] featureNames) {
        if (objective == null || comparison == null || comparison.classical() == null
                || comparison.accelerated() == null || comparison.classical().result() == null
                || comparison.accelerated().result() == null) {
            throw new IllegalArgumentException("A contour requires an objective and both optimizer results.");
        }
        if (objective.dimension() < 2 || featureNames == null
                || featureNames.length != objective.dimension()) {
            throw new IllegalArgumentException("Contour feature names must match an objective of at least two dimensions.");
        }
        for (String featureName : featureNames) {
            if (featureName == null || featureName.isBlank()) {
                throw new IllegalArgumentException("Contour feature names must be nonempty.");
            }
        }
        if (comparison.classical().result().stopReason() == StopReason.DIVERGED
                || comparison.accelerated().result().stopReason() == StopReason.DIVERGED) {
            throw new IllegalArgumentException("Diverged optimizer results cannot be displayed as a contour.");
        }
    }

    private static void validateTrace(List<TraceEntry> trace, int dimension) {
        if (trace == null || trace.isEmpty()) {
            throw new IllegalArgumentException("Both contour traces must contain ordinary optimizer iterates.");
        }
        for (TraceEntry entry : trace) {
            if (entry == null || !Double.isFinite(entry.value())) {
                throw new IllegalArgumentException("Contour trace values must be finite.");
            }
            validatePoint(entry.point(), dimension);
        }
    }

    private static void validatePoint(double[] point, int dimension) {
        if (point == null || point.length != dimension) {
            throw new IllegalArgumentException("Contour point dimensions must match the objective.");
        }
        for (double coordinate : point) {
            if (!Double.isFinite(coordinate)) {
                throw new IllegalArgumentException("Contour coordinates must be finite.");
            }
        }
    }

    private static List<TraceEntry> project(List<TraceEntry> trace,
            int xCoefficient, int yCoefficient) {
        List<TraceEntry> projected = new ArrayList<>();
        for (TraceEntry entry : trace) {
            double[] fullPoint = entry.point();
            double[] projectedPoint = {fullPoint[xCoefficient], fullPoint[yCoefficient]};
            projected.add(new TraceEntry(entry.iteration(), projectedPoint,
                    entry.value(), entry.gradientNorm()));
        }
        return List.copyOf(projected);
    }

    private static PlotBounds findBounds(List<TraceEntry> classical,
            List<TraceEntry> accelerated) {
        double minimumX = Double.POSITIVE_INFINITY;
        double maximumX = Double.NEGATIVE_INFINITY;
        double minimumY = Double.POSITIVE_INFINITY;
        double maximumY = Double.NEGATIVE_INFINITY;
        for (List<TraceEntry> trace : List.of(classical, accelerated)) {
            for (TraceEntry entry : trace) {
                double[] point = entry.point();
                minimumX = Math.min(minimumX, point[0]);
                maximumX = Math.max(maximumX, point[0]);
                minimumY = Math.min(minimumY, point[1]);
                maximumY = Math.max(maximumY, point[1]);
            }
        }
        double marginX = Math.max(0.1, 0.12 * (maximumX - minimumX));
        double marginY = Math.max(0.1, 0.12 * (maximumY - minimumY));
        minimumX -= marginX;
        maximumX += marginX;
        minimumY -= marginY;
        maximumY += marginY;
        if (!Double.isFinite(minimumX) || !Double.isFinite(maximumX)
                || !Double.isFinite(minimumY) || !Double.isFinite(maximumY)
                || !Double.isFinite(maximumX - minimumX)
                || !Double.isFinite(maximumY - minimumY)) {
            throw new IllegalArgumentException("Contour coordinates are too large for a finite plot.");
        }
        return new PlotBounds(minimumX, maximumX, minimumY, maximumY);
    }

    public record PreparedContour(ObjectiveFunction objective,
            List<TraceEntry> classicalTrace, List<TraceEntry> acceleratedTrace,
            String description) {
        public PreparedContour {
            if (objective == null || objective.dimension() != 2 || description == null) {
                throw new IllegalArgumentException("A prepared contour requires a two-dimensional objective and description.");
            }
            classicalTrace = List.copyOf(classicalTrace);
            acceleratedTrace = List.copyOf(acceleratedTrace);
        }
    }

    private record PlotBounds(double minimumX, double maximumX,
            double minimumY, double maximumY) {
        private double sampleX(int column) {
            return minimumX + column * (maximumX - minimumX) / (SAMPLE_WIDTH - 1);
        }

        private double sampleY(int row) {
            return maximumY - row * (maximumY - minimumY) / (SAMPLE_HEIGHT - 1);
        }
    }

    private static final class CoefficientSlice implements ObjectiveFunction {
        private final ObjectiveFunction source;
        private final double[] referenceWeights;
        private final int xCoefficient;
        private final int yCoefficient;

        private CoefficientSlice(ObjectiveFunction source, double[] referenceWeights,
                int xCoefficient, int yCoefficient) {
            this.source = source;
            this.referenceWeights = referenceWeights.clone();
            this.xCoefficient = xCoefficient;
            this.yCoefficient = yCoefficient;
        }

        @Override
        public int dimension() {
            return 2;
        }

        @Override
        public double value(double[] point) {
            return source.value(fullWeights(point));
        }

        @Override
        public double[] gradient(double[] point) {
            double[] fullGradient = source.gradient(fullWeights(point));
            return new double[] {fullGradient[xCoefficient], fullGradient[yCoefficient]};
        }

        private double[] fullWeights(double[] point) {
            validatePoint(point, 2);
            double[] weights = referenceWeights.clone();
            weights[xCoefficient] = point[0];
            weights[yCoefficient] = point[1];
            return weights;
        }
    }

    private static final class CachedGridObjective implements ObjectiveFunction {
        private final ObjectiveFunction source;
        private final PlotBounds bounds;
        private final double[][] values;

        private CachedGridObjective(ObjectiveFunction source, PlotBounds bounds) {
            this.source = source;
            this.bounds = bounds;
            this.values = new double[SAMPLE_HEIGHT][SAMPLE_WIDTH];
            for (int row = 0; row < SAMPLE_HEIGHT; row++) {
                for (int column = 0; column < SAMPLE_WIDTH; column++) {
                    double[] point = {bounds.sampleX(column), bounds.sampleY(row)};
                    double value = source.value(point);
                    if (!Double.isFinite(value)) {
                        throw new IllegalArgumentException("Contour objective must be finite on the displayed grid.");
                    }
                    values[row][column] = value;
                }
            }
        }

        @Override
        public int dimension() {
            return 2;
        }

        @Override
        public double value(double[] point) {
            validatePoint(point, 2);
            long column = Math.round((point[0] - bounds.minimumX())
                    / (bounds.maximumX() - bounds.minimumX()) * (SAMPLE_WIDTH - 1));
            long row = Math.round((bounds.maximumY() - point[1])
                    / (bounds.maximumY() - bounds.minimumY()) * (SAMPLE_HEIGHT - 1));
            if (column >= 0 && column < SAMPLE_WIDTH && row >= 0 && row < SAMPLE_HEIGHT
                    && point[0] == bounds.sampleX((int) column)
                    && point[1] == bounds.sampleY((int) row)) {
                return values[(int) row][(int) column];
            }
            return source.value(point);
        }

        @Override
        public double[] gradient(double[] point) {
            validatePoint(point, 2);
            return source.gradient(point);
        }
    }
}
