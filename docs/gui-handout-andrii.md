# GUI handout — Andrii's half

**Team 4 · RetentionRadar GUI**
**Your files:** `RetentionRadarGui.java`, `MetricsPanel.java`, `RankingPanel.java`, `CostControlPanel.java`
**Uliana's files (done, do not edit):** `ContourPanel.java`, `ConvergencePanel.java`
**Framework:** Swing (built into the JDK — no external libraries, no Maven/Gradle)
**Java version:** 17

---

## What is already done

The GUI launches and works right now. Run it:

```
javac --release 17 -d build/classes @sources.txt
java -cp build/classes auk.sdt202.team4.app.RetentionRadarApp --gui
```

A window opens with five tabs: **Contour**, **Convergence**, **Metrics**, **Ranking**, **Costs**.
There is one working button on the left: **Quadratic comparison** — it runs the
`f(x,y)=0.5*(x^2+1000*y^2)` comparison and fills the Contour and Convergence tabs.
That button is your example of how a button should work.

Uliana built and completed the two visualisation panels (`ContourPanel` and
`ConvergencePanel`). They accept trace data through setter methods and repaint
themselves. You do **not** need to understand their drawing internals — you only
call their setters.

---

## What you need to do

Add the remaining menu buttons to the left control panel so the GUI mirrors the
console menu. There are four tasks, in order of dependency:

| # | Task | File(s) | Depends on |
|---|------|---------|------------|
| 1 | Make driver methods callable from the GUI | `RetentionRadarApp.java` | nothing |
| 2 | Add Load/Train/Compare/Verify buttons | `RetentionRadarGui.java` | task 1 |
| 3 | Finish the Metrics and Ranking table panels | `MetricsPanel.java`, `RankingPanel.java` | task 2 |
| 4 | Wire the cost "Apply" button to refresh the ranking | `CostControlPanel.java`, `RetentionRadarGui.java` | task 3 |

---

## Task 1 — Make driver methods accessible

**Problem:** The training methods in `RetentionRadarApp` are all `private static`,
and `TrainingSession` is a `private record`. The GUI (in the same package) cannot
call them.

**Fix:** Change the visibility of these specific items from `private` to
package-private (just remove the word `private`). Do **not** make everything
public — only what the GUI calls.

In `RetentionRadarApp.java`, change these lines:

| Line | Current | Change to |
|------|---------|-----------|
| 45 | `private record TrainingSession(` | `static record TrainingSession(` |
| 198 | `private static TrainingSession createSyntheticSession()` | `static TrainingSession createSyntheticSession()` |
| 204 | `private static TrainingSession createRealSession(Path csvPath)` | `static TrainingSession createRealSession(Path csvPath)` |
| 281 | `private static OptimizationResult trainClassicalModel(...)` | `static OptimizationResult trainClassicalModel(...)` |
| 289 | `private static OptimizationResult trainAcceleratedModel(...)` | `static OptimizationResult trainAcceleratedModel(...)` |
| 297 | `private static OptimizationResult compareCohortModels(...)` | `static OptimizationResult compareCohortModels(...)` |
| 403 | `private static void runVerification()` | `static void runVerification()` |

Also make these two constants accessible by removing `private`:
- line 34: `private static final Path DEFAULT_CSV` → `static final Path DEFAULT_CSV`
- line 42: `private static final double EVALUATION_THRESHOLD` → `static final double EVALUATION_THRESHOLD`

Leave everything else `private`. The console menu still works unchanged.

After this, verify:
```
javac --release 17 -d build/classes @sources.txt
java -cp build/classes auk.sdt202.team4.app.RetentionRadarApp --verify
```
All 58 checks must still pass.

---

## Task 2 — Add buttons to RetentionRadarGui

The pattern is already in the file — look at how the **Quadratic comparison**
button works (lines 67-70 and 83-94). Each new button follows the same shape:

```java
JButton button = new JButton("Button label");
button.addActionListener(event -> yourMethod());
button.setAlignmentX(Component.LEFT_ALIGNMENT);
panel.add(button);
```

Add these buttons inside `buildControls()`, replacing the placeholder `JLabel`
that says "to be implemented". Each button needs a corresponding private method
in `RetentionRadarGui` that does the work.

### State you need to add as fields in RetentionRadarGui

```java
private RetentionRadarApp.TrainingSession session;
private OptimizationResult latestResult;
private JLabel statusLabel = new JLabel("Ready.");
```

Add `statusLabel` to the bottom of the frame:
```java
frame.add(statusLabel, BorderLayout.SOUTH);
```

You will need these imports in `RetentionRadarGui.java`:
```java
import auk.sdt202.team4.optimization.OptimizationResult;
import auk.sdt202.team4.optimization.StopReason;
import java.io.IOException;
```

### Button: "Load UCI cohort"

```java
private void loadUciCohort() {
    try {
        session = RetentionRadarApp.createRealSession(RetentionRadarApp.DEFAULT_CSV);
        statusLabel.setText("Loaded: " + session.name());
    } catch (IOException exception) {
        statusLabel.setText("Load failed: " + exception.getMessage());
    }
}
```

### Button: "Load synthetic cohort"

```java
private void loadSyntheticCohort() {
    session = RetentionRadarApp.createSyntheticSession();
    statusLabel.setText("Loaded: " + session.name());
}
```

### Button: "Train classical GD"

```java
private void trainClassical() {
    if (session == null) {
        statusLabel.setText("Load a cohort first.");
        return;
    }
    OptimizationResult result = RetentionRadarApp.trainClassicalModel(session);
    latestResult = result;
    convergencePanel.setComparison(result.trace(), result.trace());
}
```

### Button: "Train Nesterov"

Same as above but call `RetentionRadarApp.trainAcceleratedModel(session)`.

### Button: "Compare both"

This is the most important button. It runs both methods and feeds all panels:

```java
private void compareBoth() {
    if (session == null) {
        statusLabel.setText("Load a cohort first.");
        return;
    }
    ComparisonReport.Comparison comparison = ComparisonReport.compare(
            session.objective(),
            new double[session.objective().dimension()],
            session.optimizerConfig());
    ComparisonReport.print(comparison, session.optimizerConfig());

    contourPanel.setComparison(session.objective(),
            comparison.classical().result().trace(),
            comparison.accelerated().result().trace());
    convergencePanel.setComparison(
            comparison.classical().result().trace(),
            comparison.accelerated().result().trace());

    OptimizationResult rankingModel = comparison.accelerated().result();
    if (rankingModel.stopReason() != StopReason.CONVERGED) {
        rankingModel = comparison.classical().result();
    }
    latestResult = rankingModel;

    Evaluation.Metrics metrics = Evaluation.evaluate(
            session.objective(), rankingModel.point(),
            session.testCohort().features(), session.testCohort().labels(),
            RetentionRadarApp.EVALUATION_THRESHOLD);
    metricsPanel.setMetrics(metrics);
    statusLabel.setText("Comparison complete.");
}
```

### Button: "Run verification"

```java
private void runVerification() {
    RetentionRadarApp.runVerification();
    statusLabel.setText("Verification complete (see console).");
}
```

**Important:** The code above calls `ComparisonReport.compare` directly (the same
call the driver makes internally) so you get the `Comparison` object with both
traces. This is the same pattern used in `runQuadraticComparison()` already in
your file.
