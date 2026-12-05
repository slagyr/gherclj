---
# gherclj-vh01
title: Smaller rough edges from the declared-columns trial
status: draft
type: bug
created_at: 2026-12-05T03:31:29Z
updated_at: 2026-12-05T03:31:29Z
---

## Problem

From a real-suite trial of declared columns (2026-12-05), minor items not fixed by gherclj-gmjp:

- Ragged rows are fitted silently on declared column tables: extra cells vanish and a short row is padded. A declared step could report them.
- `gherclj ambiguity` reports "Scanned 712 scenarios" and `unused` "Scanned 727" for the same suite (also on v1.6.0).
- `:int` accepts `-3`. Many real columns are non-negative; consider a `:min`, or a non-negative variant.
- The `gherclj ambiguity` report still prints feature paths relative to the features directory (generation problems became clickable in gherclj-gmjp).
