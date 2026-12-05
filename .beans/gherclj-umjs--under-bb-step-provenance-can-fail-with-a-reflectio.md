---
# gherclj-umjs
title: Under bb, step provenance can fail with a reflection error that hides the real failure
status: draft
type: bug
created_at: 2026-12-05T02:49:05Z
updated_at: 2026-12-05T02:49:05Z
---

## Problem

Reported 2026-12-05 while planning gherclj-cdj6: under babashka, `g/with-step*` can fail inside `enrich-throwable` (`src/gherclj/core.clj:185`) with "Cannot reflectively invoke Constructor.newInstance". That error replaces the step's real failure, so the report shows the reflection problem instead of what went wrong.

`enrich-throwable` rebuilds the throwable through `(.newInstance (.getConstructor (class t) …))` and falls back to `AssertionError` on `Exception`. Under bb the reflection failure apparently escapes that fallback (it may not be an `Exception`, or it may be thrown outside the `try`).

## Questions

1. Which throwable classes trigger it under bb? Reproduce with a step that throws, say, `ex-info`, `RuntimeException` and `AssertionError`.
2. Fix by catching `Throwable` in the fallback, or by avoiding reflection under bb (for example, always building an `AssertionError` or `ex-info` with the original as the cause).

## Acceptance (draft)

- A unit spec, run under bb and clj, that a failing step's report keeps the original message and the step provenance for each throwable class found in Q1.
