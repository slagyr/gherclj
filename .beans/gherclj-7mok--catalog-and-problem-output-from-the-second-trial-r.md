---
# gherclj-7mok
title: Catalog and problem output from the second trial round, before 1.7.0
status: completed
type: bug
priority: high
tags:
    - unverified
created_at: 2026-12-05T04:04:53Z
updated_at: 2026-12-05T04:12:06Z
---

## Problem

A second round of the real-suite trial, on gherclj 25e4e4e (after gherclj-gmjp), confirmed every gmjp fix. It also found five problems in output gmjp introduced. Fix them before 1.7.0, so the new catalog layout is settled once:

1. **Step docstrings are not wrapped in the catalog.** All 51 lines still over 120 characters in the suite's `gherclj steps` were docstrings; the longest was 1,842.
2. **The values line reads like more description.** It sits at the description's indent with no marker, so a single value looks like a stray word (`status  dead: fell on the way` / `dead`).
3. **`(column "a" "")` is accepted.** An empty description gets past the missing-description check.
4. **`Allowed:` in a generation problem is not wrapped.** 78 values printed on one line of about 1,000 characters, while the catalog wraps the same list.
5. **`:int` with `:one-of ["3" "none"]` is accepted.** A numeral among the words is redundant with `:int`, and probably a mistake.

## Decisions (settled 2026-12-05, Micah)

1. **The values line is marked:** `one of: a | b | c`; `whole number`; `whole number, or one of: none`. Continuation lines are indented to the description column, as in gmjp. The same for rows and in `gherclj match`.
2. **Step docstrings wrap at 80 in `gherclj steps`,** at their two-space indent. `match` and the doc-string line are unchanged.
3. **Lists in a generation problem's detail wrap at 80** (`Allowed:`, `Declared columns:`, `Declared rows:`), with continuation lines aligned after the label.
4. **These throw when the namespace loads:** a blank description (`""` or only spaces), with the same error as a missing one; and a numeral in the `:one-of` of an `:int` column or row (`column "turns": :one-of lists "3", which :int already allows`).

## Acceptance

Scenarios (done means every `@wip` here is removed and all pass):

- `bb gherclj features/table_vocabulary.feature:367`: `steps` wraps a long step docstring at 80. Fixture: add `(defgiven "the forecast is read" table-steps/forecast "What the narrator says about tomorrow's weather when the party rests, which changes nothing in the game but sets the mood for the next scene.")` to `spec/gherclj/sample/table_steps.clj`.
- `bb gherclj features/table_vocabulary.feature:377`: a long `Allowed:` list in a generation problem wraps at 80.
- The edited catalog scenarios pass (see Exceptions): `features/table_vocabulary.feature:226`, `:334`, `:347` and `features/row_tables_and_doc_strings.feature:242`.

Unit specs: a blank description throws for `column` and `row`; a numeral in an `:int` column's or row's `:one-of` throws; `Declared columns:`/`Declared rows:` wrap like `Allowed:`; a docstring exactly at, and one past, the width.

Also: CHANGES (fold into the Unreleased catalog entry), README and SKILL.md where they show catalog output; `bb test-all` green; everyday runs within the speed baseline.

## Exceptions

Approved 2026-12-05, Micah (decision 1). Expected catalog text changes in these scenarios, and only in their values lines:

- `features/table_vocabulary.feature:226`: `moves | attacks | dodges` becomes `one of: moves | attacks | dodges`.
- `features/table_vocabulary.feature:334`: the weather values become `one of: …`, rewrapped (`storm |` now ends the first line).
- `features/table_vocabulary.feature:347`: `whole number | none` becomes `whole number, or one of: none`.
- `features/row_tables_and_doc_strings.feature:242`: `full | streamlined | balanced` becomes `one of: full | streamlined | balanced`.

## Summary of Changes

- **Values line marked.** `columns/column-lines` now shows `one of: a | b | c`, `whole number`, or `whole number, or one of: none`. `one of:` stays attached to the first value, so the line never breaks straight after the marker. In the `:int` case the line can break after `whole number,`. Continuation lines indent to the description column, as before. `steps` and `match` both get this through `column-lines`.
- **Step docstrings wrap at 80 in `gherclj steps`** (`catalog/render-doc`), at their two-space indent, and the color is applied to each line. `match`'s `Doc:` line and the doc-string line are unchanged.
- **Problem lists wrap at 80.** The new `columns/labelled-list` builds the `Allowed:`, `Declared columns:` and `Declared rows:` details. It breaks only after a comma, lines continuation lines up after the label, and counts `format-problem`'s two-space indent so that every printed line is at most 80 characters. `format-problem` takes that indent from a single shared constant.
- **Load-time refusals.** A blank description (`""` or only spaces) throws the missing-description error, for `column` and `row`. So does a numeral in an `:int` word's `:one-of` (`column "turns": :one-of lists "3", which :int already allows`); this is checked after all options are parsed, so the order of `:int` and `:one-of` doesn't matter.
- The `the forecast is read` fixture was added to `gherclj.sample.table-steps`, with a `forecast` helper. `@wip` was removed from the two scenarios.
- Unit specs: blank description and int-one-of numeral for column and row (a numeral in a non-`:int` `:one-of` is still accepted); the marker and its wrapping (exact width, one past, marker kept with the first value, the `:int` with `:one-of` case); `labelled-list` exact width and one past; `Declared columns:`, `Declared rows:` and `Allowed:` wrapping from the checks; docstring exactly 80 and 81 characters, and color on each wrapped line. Existing `column-lines` and `match` expectations were updated for the marker; the exact-width value specs were resized because of it.
- CHANGES (folded into the Unreleased declaration, `:int`/`:one-of` and catalog entries), README (catalog examples, the marker, the problem-wrapping example, the new load-time errors) and SKILL.md.

Decisions not settled by the bean:
- A step docstring is wrapped like a description: its whitespace, including any newlines in a multi-line docstring, collapses to single spaces, and paragraph breaks are not kept. An empty docstring no longer prints an empty indented line.
- `labelled-list` with no items prints the label alone. The checks never produce this case.
