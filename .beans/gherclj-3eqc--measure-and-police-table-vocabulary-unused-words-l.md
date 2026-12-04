---
# gherclj-3eqc
title: 'Measure and police table vocabulary: unused words, limits, require-declarations, steps --brief'
status: draft
type: feature
created_at: 2026-12-04T19:58:01Z
updated_at: 2026-12-04T19:58:01Z
---

Second slice of gherclj-fjdh, part 3 of 3. Design: fjdh decision 7 and "What gherclj does with it" items 2 and 3.

## Problem

Once tables declare their vocabulary, step explosion can move into column and value explosion, and nothing measures it. Projects also cannot yet require that declarations be used, and `gherclj steps` has no compact view for a reader with little room.

## Proposal

- **`gherclj unused`** also lists declared words (`column`, `row`) and `:one-of` values that no feature uses, with the step and its source line.
- **Limits.** Config `:max-columns` and `:max-values` (per step) report a declaration that exceeds them. Whether that is a warning or a failure is set in config, so growth is a decision, not a drift.
- **`:require-declarations`.** Config `:tables {:require-declarations true}`, off by default: a table or doc-string given to a step that declares nothing fails generation. Lets a project lock in after migrating.
- **`gherclj steps --brief`.** One line per step: the phrase, then its declared words, with `*` for required (`{who} acts:  does*, to, roll`).

## Open design questions (settle before this leaves draft)

1. **Limit defaults.** No limit unless configured, or a generous default (for example 12 columns, 20 values)?
2. **Warning vs failure.** One switch for both limits, or per limit? What does a warning look like in a run that otherwise passes?
3. **`unused` and shared groups.** A word from a shared group used by one step but not another: unused for that step, or used once anywhere?
4. **`--brief` and steps without declarations.** Just the phrase, or left out?

## Acceptance (draft; scenarios to be drafted and reviewed)

- `gherclj unused` lists declared words and `:one-of` values that no feature uses; a word or value used anywhere is not listed.
- A step over `:max-columns` or `:max-values` is reported as configured (warning or failure).
- With `:require-declarations`, a table or doc-string given to an undeclared step fails generation; without it, nothing changes.
- `gherclj steps --brief` prints one line per step with its words.
- Dogfood scenarios under features/; unit specs. `bb spec`, `bb features` and `bb test-all` green. README and SKILL.md document the config keys and `--brief`.
