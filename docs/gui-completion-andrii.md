# GUI completion — Andrii's half

Completed and checked on 30 November 2026 against `gui-handout-andrii.md`.

| Handout task | Result |
|---|---|
| Make the driver callable from the GUI | Only the requested session record, constants and driver operations became package-private. |
| Add loading/training/comparison/verification actions | All actions use the shared driver/optimizer paths; expensive operations run in Swing workers. |
| Complete Metrics and Ranking | Read-only tables with scroll panes, numerical ranking, source IDs and clear/reset states. |
| Connect cost Apply | Valid values update eligibility without retraining; invalid values preserve the last applied threshold and ranking. |

Uliana's `ContourPanel.java` and `ConvergencePanel.java` are unchanged. Existing report and slide files are preserved.

## Run

From the project root with JDK 17:

```powershell
javac --release 17 -encoding UTF-8 -d build/classes '@sources.txt'
java -cp build/classes auk.sdt202.team4.app.RetentionRadarApp --gui
```

PowerShell users can also run `.\run.ps1 -Gui`. In IntelliJ, select the project root as the working directory and use program argument `--gui`.

## Demonstration sequence

1. Load UCI cohort, then select Compare both.
2. Inspect Metrics: 726 held-out records; accuracy 0.88430; AUC 0.91960; confusion counts 216 / 16 / 426 / 68.
3. Inspect Contour and Convergence. The cohort contour is a labelled coefficient slice with projected full-model traces.
4. Inspect Ranking: 25 displayed out of 232 eligible records at threshold 0.5.
5. In Costs, apply missed-positive cost 9 and unnecessary-outreach cost 1. Threshold becomes 0.1 and eligibility becomes 558; weights and fixed-threshold metrics stay unchanged.
6. Try cost 0: inline validation rejects it and keeps the previous valid state.
7. Load another cohort to see old prediction views cleared, or use the independent quadratic example.

These costs are illustrative error costs. Scores and feature contributions do not establish the effects of an intervention.

## Background checks

```powershell
java '-Djava.awt.headless=true' -cp build/classes auk.sdt202.team4.app.RetentionRadarApp --verify-gui
```

This passes 58 original checks and 21 additional GUI checks. The full [transcript](evidence/gui/verification.txt) and [offscreen previews](evidence/gui/README.md) are included. All preview work was performed without opening a native window or controlling the desktop.

The GUI serializes operations and disables dependent controls while a worker is active. Cohort snapshots prevent mixed training/evaluation state. Single-method training displays only its actual trace. The selected ranking model is chosen by optimizer status, not test-set performance.

Contour values are sampled on a worker, cached exactly on the visualization panel's grid, and installed on the event-dispatch thread. The cache accepts rounded grid endpoints and delegates genuinely off-grid queries to the actual objective. This avoids expensive objective evaluation while the GUI is repainting.

## Final submission work

Prepare the final slides, recorded walkthrough and report using the completed GUI and measured results. Review the actual assignment format and contribution evidence, and have members write any required comments/header in their own words. The included preview images are clearly labelled offscreen renders; they do not replace a requested live screen recording.
