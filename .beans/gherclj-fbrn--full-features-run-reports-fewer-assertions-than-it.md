---
# gherclj-fbrn
title: A nested gherclj run switches the assertion framework for good; later scenarios check nothing
status: completed
type: bug
priority: high
tags:
    - unverified
created_at: 2026-12-04T23:13:11Z
updated_at: 2026-12-05T02:14:40Z
---

## Problem

Found as an assertion undercount while verifying gherclj-a680: `bb features` reported 269 examples and 469 assertions, while the per-file runs added up to 665. The cause is worse than a miscount: **in `bb features` and `clj -M:features`, every scenario after one particular scenario checks nothing.**

- `fw/run-specs` switches the assertion framework with `g/set-framework!` (`src/gherclj/frameworks/clojure/test.clj:83`, `src/gherclj/frameworks/clojure/speclj.clj:79`). Nothing binds `g/*framework*`, so `set-framework!` falls back to `alter-var-root` (`src/gherclj/core.clj:76-79`), which is permanent.
- "Gherclj runs record all lifecycle events" (`features/lifecycle_hooks.feature:109`) runs gherclj in-process with `:clojure/test` (`run-through-gherclj!`, `spec/gherclj/features/steps/lifecycle_hooks.clj`). From then on, every `g/should…` in the outer speclj run dispatches to clojure.test, whose `do-report` outside a clojure.test run only prints "FAIL in ()" and throws nothing.
- 91 scenarios after it (196 assertions) count 0 assertions, and their failures do not fail the run. Two deliberately broken expected values (in table_rendering and step_patterns) left `bb features` at 0 failures, exit 0; the same files run alone gave 2 failures. The 469 stayed constant because it is everything before the switch in run order.
- With the fix applied temporarily: 269 examples, 0 failures, 666 assertions (665 plus the lifecycle scenario's own last step). Nothing is failing unseen today.
- `bb features-ct` / `clj -M:features-ct` are not affected (everything is already `:clojure/test`; 659 passes both ways). `cli.clj:76-88` already saves and restores the framework around its nested run; `run-through-gherclj!` does not.

## Decisions (settled 2026-12-04, Micah)

1. **A run binds the framework for its own length.** Both `run-specs` methods wrap their body in `(binding [g/*framework* X] …)` (or a small `g/with-framework` macro) instead of calling `g/set-framework!`. The caller's framework is whatever it was before, whether bound or a root value.
2. **A clojure.test assertion made outside a clojure.test run throws** (when `clojure.test/*report-counters*` is nil), with the assertion's message, instead of only printing. A stray dispatch can no longer swallow a failure.
3. **Priority high; lands before the next release.** CHANGES gets a Fixed entry.

## Acceptance

The contract is the scenario at `features/lifecycle_hooks.feature:134` (tagged `@wip`): `bb gherclj features/lifecycle_hooks.feature:134`. Done means `@wip` is removed and it passes. Its new step, "the assertion framework should be the one in use before the run", compares against the framework recorded by the When step just before its nested run, so it holds under both `bb features` and `bb features-ct`.

Unit specs:

- With `g/*framework*` bound to `:clojure/speclj`, `fw/run-specs` with `:clojure/test` (on an empty output dir) leaves it `:clojure/speclj`; the mirror case for speclj inside clojure.test; and with the root value nil, a run leaves it nil.
- A clojure.test `g/should=` that fails outside a clojure.test run throws with the message; one that passes does not.

Also:

- `bb features` and `clj -M:features` report at least 666 assertions (all of them, as the per-file runs do), and a deliberately broken expected value in a scenario that runs after the lifecycle scenario fails the full run (check by hand, then revert).
- `bb spec`, `bb features` and `bb test-all` green.

## Summary of Changes

- `fw/run-specs` for `:clojure/speclj` and `:clojure/test` now wrap their body in `(binding [g/*framework* X] …)` instead of calling `g/set-framework!`, so the caller's framework (bound or root) is untouched after the run.
- clojure.test's `ct-assert` throws an `AssertionError` with the assertion's message when a failing assertion is made outside a clojure.test run (`ct/*report-counters*` nil). Passing assertions still report `:pass` and never throw.
- New step "the assertion framework should be the one in use before the run" (`spec/gherclj/features/steps/lifecycle_hooks.clj`): `run-through-gherclj!` records `g/*framework*` just before the nested run. Verified the scenario fails with the binding reverted (`Expected: :clojure/speclj, Actual: :clojure/test`) and passes with it; `@wip` removed from `features/lifecycle_hooks.feature:134`.
- Unit specs: framework scope for both run-specs (bound caller kept, framework in effect during the run, nil root stays nil) and clojure.test throw/no-throw outside a run. The existing clojure.test failure-path specs now bind `*report-counters*`, since they test reporting inside a run.
- `bb features` / `clj -M:features`: 270 examples, 0 failures, 667 assertions (was 269 / 469; 666 plus the new scenario's one). By hand: a broken expected value in `features/generation/table_rendering.feature:31` failed the full `bb features` run (1 failure, exit 1); reverted.
- `bb test-all` green. CHANGES.md Fixed entry under Unreleased.
