# RetentionRadar background GUI check

These PNGs are actual offscreen Swing renders, not native-window screenshots. The process asserted headless mode, created no top-level window, and painted the real GUI component tree to 1180 x 720 BufferedImages. Table headers were attached to their scroll panes for the undisplayed component hierarchy.

Before each render, every component and cached layout manager was invalidated and laid out again. The harness asserted that the complete loaded-cohort header and cost validation message fit their label bounds, and that the selected table headers have nonzero layout bounds.

The real Load UCI cohort and Compare both buttons ran their background tasks. The harness waited outside the event-dispatch thread until completion and re-enabled controls. It checked the actual held-out accuracy 0.88430 and AUC 0.91960, read-only tables, 25 sorted source-row records, and the real Apply cost callback. Changing costs from 1/1 to 9/1 produced threshold 0.1 while the fixed-threshold metrics and leading 25 scores remained unchanged. A zero cost was rejected inline and the last valid threshold was retained.

| PNG | Tab | Observed state |
|---|---|---|
| 01-metrics.png | Metrics | UCI held-out metrics after comparing both trained methods. |
| 02-ranking.png | Ranking | Held-out source-row ranking at threshold 0.5; Showing 25 of 232 eligible records (726 held-out; threshold 0.500000). |
| 03-contour.png | Contour | Actual cohort coefficient projection and optimizer traces. |
| 04-convergence.png | Convergence | Actual ordinary-iterate objective histories. |
| 05-costs.png | Costs | Initial applied costs 1 and 1, giving threshold 0.5. |
| 06-costs-lower-threshold.png | Costs | Actual Apply action with costs 9 and 1 changes the threshold to 0.1. |
| 07-ranking-lower-threshold.png | Ranking | Ranking refreshed by the real cost callback, without retraining; Showing 25 of 558 eligible records (726 held-out; threshold 0.100000). |
| 08-costs-invalid-input.png | Costs | Rejected zero cost with visible inline error and the prior valid threshold retained. |

Scope: background behavior and offscreen layout; native desktop focus, window scaling and platform-specific interaction were not exercised.
