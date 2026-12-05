---
# gherclj-3eqc
title: 'Measure and police table vocabulary: unused words, limits, require-declarations, steps --brief'
status: draft
type: feature
priority: normal
created_at: 2026-12-04T19:58:01Z
updated_at: 2026-12-05T03:31:29Z
---

Second slice of gherclj-fjdh, part 3 of 3. Design: fjdh decision 7 and "What gherclj does with it" items 2 and 3.

## Problem

Once tables declare their vocabulary, step explosion can move into column and value explosion, and nothing measures it. Projects also cannot yet require that declarations be used, and `gherclj steps` has no compact view for a reader with little room.

## Proposal

- **`gherclj unused`** also lists declared words (`column`, `row`) and `:one-of` values that no feature uses, with the step and its source line.
- **Limits on what a step declares, not on table width.** Config `:max-columns` counts the `column`/`row` words a step declares (including words from shared groups), and `:max-values` counts the entries of one `:one-of`. Checked when the routing namespace loads. Whether exceeding one is a warning or a failure is set in config, so growth is a decision, not a drift. With gherclj-u9zs (named groups), a limit can also apply per group. A limit on the width of a table in a feature is not part of this: the evidence below shows width is not where steps grow.
- **`gherclj steps --usage`.** For each declared word (and `:one-of` value), how many scenarios use it, so single-use words are visible alongside unused ones.
- **Typical table size per step.** A report of each table step's median table size (rows × columns) in the features. A step whose table is nearly always one cell is a sentence in disguise.
- **`:require-declarations`.** Config `:tables {:require-declarations true}`, off by default: a table or doc-string given to a step that declares nothing fails generation. Lets a project lock in after migrating.
- **`gherclj steps --brief`.** One line per step: the phrase, then its declared words, with `*` for required (`{who} acts:  does*, to, roll`).

## Evidence (2026-12-04)

From a real suite that adopted table steps: 72 features, 700 scenarios, 2,953 tables, 48 table steps, counted by script.

- Tables as written are narrow: 96% have 4 columns or fewer, 81% are a single row, and only 26 tables (0.9%) have 7 or more columns.
- What grew is what a step accepts. The widest step declares 54 columns, yet its widest table in any feature has 6 and its median table has 1. Another declares 32 columns with a median table of 3.
- A width limit of 6 would flag 26 tables and none of the steps that are too big. A limit of about 20 declared words per step flags exactly the five oversized steps.
- Of 659 declared words (columns, action verbs, list names), 33 were used by no feature and 129 by exactly one scenario.
- 851 tables (29%) were a single cell.

## Open design questions (settle before this leaves draft)

1. **Limit defaults.** No limit unless configured, or a default (the evidence suggests about 20 declared words per step)?
2. **Warning vs failure.** One switch for both limits, or per limit? What does a warning look like in a run that otherwise passes?
3. **`unused` and shared groups.** A word from a shared group used by one step but not another: unused for that step, or used once anywhere?
4. **`--brief` and steps without declarations.** Just the phrase, or left out?

## Acceptance (draft; scenarios to be drafted and reviewed)

- `gherclj unused` lists declared words and `:one-of` values that no feature uses; a word or value used anywhere is not listed.
- A step that declares more words than `:max-columns`, or a `:one-of` with more entries than `:max-values`, is reported as configured (warning or failure) when the namespace loads; table width in features is not limited.
- `gherclj steps --usage` shows the number of scenarios using each declared word and value.
- A report shows each table step's typical table size.
- With `:require-declarations`, a table or doc-string given to an undeclared step fails generation; without it, nothing changes.
- `gherclj steps --brief` prints one line per step with its words.
- Dogfood scenarios under features/; unit specs. `bb spec`, `bb features` and `bb test-all` green. README and SKILL.md document the config keys and `--brief`.

## From a real-suite trial of declared columns (2026-12-05)

1 of 526 declared columns was unused. 96 of 355 `:one-of` values were unused per step, but 50 of those were values of a shared list that another step uses: measure a shared list's values per list, not per step.
