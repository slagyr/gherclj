---
# gherclj-5kol
title: 'Declare how a table''s cells are read: list separator, absent value, match and compare mode'
status: draft
type: feature
priority: normal
created_at: 2026-12-04T20:56:15Z
updated_at: 2026-12-05T03:31:29Z
---

Follow-up to gherclj-fjdh; reopens its decision 5 (Micah, 2026-12-04). Evidence: a real suite that adopted table steps (72 features, 700 scenarios, 2,953 tables, 48 table steps).

## Problem

How a table's cells are read lives only in prose and helper code, and the real suite drifted where nothing declared it:

- **List cells:** the separator is a comma in 504 cells and a semicolon in 37 (used only where an item may hold a comma).
- **Absent values:** `none` marks "absent" in 77 columns; a few steps used other words for the same idea.
- **How a step matches** its table against the app's state: sparse, exact, ordered subsequence, or a count (`times`).
- **How a cell compares:** whole, or "contains".

fjdh decision 5 left matching out because a flag only the catalog reads would drift from what the helper does. That holds for match and compare mode. The separator and the absent word are different: gherclj can check them at generation, so they cannot drift.

## Proposal

Two kinds of declaration:

- **Checked at generation time:**
  - `:separator ","` on a column (or row word): the cell is a list split on that separator. gherclj checks each item against the word's `:one-of` and `:int`. Helpers still receive the cell as a string (fjdh decision 9).
  - `:absent "none"` on a column: the word that means "no value". It is accepted wherever the word is otherwise required or constrained, and `gherclj steps` shows it.
- **Shown in the catalog only, until gherclj owns table comparison (`should-table=`):**
  - `:match :sparse | :exact | :ordered | :count` on the step;
  - `:compare :whole | :contains` on a column.

  gherclj does not enforce these; they are labelled as the helper's promise in `gherclj steps`.

## Open design questions (settle before this leaves draft)

1. **Project defaults.** Should `:separator` and `:absent` have project-wide defaults in config (for example `:tables {:separator "," :absent "none"}`), with per-word overrides?
2. **Catalog-only flags.** Is showing an unenforced promise worth it, given decision 5's drift worry? The suite's evidence says yes. Should they at least be marked "(not checked)" in the catalog?
3. **Where `:match` lives.** On the step (one mode per table), or allowed per column?
4. **Separator plus `:int`.** Items are checked as whole numbers; is an empty item an error?

## Acceptance (draft; scenarios to be drafted and reviewed)

- A cell in a `:separator` column is split, and each item is checked against `:one-of`/`:int`, failing with the feature line and the item.
- The `:absent` word is accepted in a required or constrained column, and `gherclj steps` shows it.
- `:match` and `:compare` appear in `gherclj steps`, `--edn`/`--json` and `match`, marked as not checked.
- Helpers still receive cells as strings.
- Dogfood scenarios under features/; unit specs. `bb spec`, `bb features` and `bb test-all` green. README and SKILL.md document the options.

## From a real-suite trial of declared columns (2026-12-05)

Cells that are a small language (dice `2 15`, `N Thing`, lists) carry their format in 300–500-character descriptions. Suggestions: `:list ","` with each item checked by the column's other options, and an `:example` that the catalog prints apart from the description.
