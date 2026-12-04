---
# gherclj-fbrn
title: Full features run reports fewer assertions than its files do separately
status: draft
type: bug
created_at: 2026-12-04T23:13:11Z
updated_at: 2026-12-04T23:13:11Z
---

## Problem

The assertion total from a full features run is lower than the sum of running each feature file on its own. Found while verifying gherclj-a680 (2026-12-04):

- master at 7119c14: `bb features` reports 263 examples, 469 assertions; the per-file runs add up to 647 assertions.
- After gherclj-a680: 269 examples (six new table_rendering scenarios, 18 assertions on their own), still 469 assertions; the per-file runs add up to 665.

Example counts and failures look right (breaking an expected value in table_rendering fails the right scenarios in the full run), so this appears to be counting, not missed checks. Not yet known: whether the counter is reset or overwritten between generated spec files, whether it's speclj's count or gherclj's, and whether `clj -M:features` behaves the same as bb.

## Questions

1. Where does the total come from, and which assertions go uncounted?
2. Is any assertion actually skipped in the full run, or only uncounted? (Confirm before deciding severity.)
