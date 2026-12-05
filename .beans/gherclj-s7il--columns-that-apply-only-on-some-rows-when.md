---
# gherclj-s7il
title: Columns that apply only on some rows (:when)
status: draft
type: feature
priority: normal
created_at: 2026-12-04T19:58:01Z
updated_at: 2026-12-05T03:31:29Z
---

Second slice of gherclj-fjdh, part 2 of 3. Design: fjdh decision 2.

## Problem

In an action table, one column decides which others make sense. `attacks` needs a target in `to`; `dodges` takes nothing else:

```gherkin
When Finn acts:
  | does    | to   | roll |
  | attacks |      | 17   |
  | dodges  | Grik |      |
```

Both rows pass the first slice's checks: `to` is optional, so a missing target for `attacks` and a stray target for `dodges` are accepted, and the mistake surfaces only when the helper runs, if at all. Action tables are where agents are most likely to make it.

## Proposal

One option on the dependent word, still one line per word:

```clojure
(column "to" "a target or a square" :required :when {"does" ["moves" "attacks" "casts"]})
```

- The word may have a value only on rows where the controlling column holds one of the listed values. A value elsewhere fails.
- `:required` with `:when` means required on those rows only.
- Checked at generation time with the feature line of the row, like the other checks. An outline is checked after substitution.
- `gherclj steps` shows the condition (for example `when does is moves | attacks | casts`), and `--edn`/`--json` carry it.

## Open design questions (settle before this leaves draft)

1. **One controlling column or several.** `{"does" [...]}` names one; is a map with two keys (both must hold) worth allowing, or refused?
2. **`:when` on `row` tables.** It applies naturally to a `row` word controlled by another row's value. In scope here (after the table-shapes bean), or `column` only?
3. **Errors in the declaration.** `:when` naming a column the step does not declare, or a value outside that column's `:one-of`, should be refused when the namespace loads. Confirm.

## Acceptance (draft; scenarios to be drafted and reviewed)

- A word given a value on a row whose controlling cell is not listed fails generation, naming the row's line, the word and the condition.
- A `:required` word missing on a row whose controlling cell is listed fails; on other rows its absence is fine.
- A `:when` naming an undeclared column, or a value outside that column's `:one-of`, is refused when the namespace loads.
- `gherclj steps`, `--edn`/`--json` and `gherclj match` show the condition.
- Dogfood scenarios under features/; unit specs. `bb spec`, `bb features` and `bb test-all` green. README and SKILL.md document `:when`.

## From a real-suite trial of declared columns (2026-12-05)

Columns also depend on another cell's **presence**, not only its value: "a row with a `who` is about the hero, without one about the turn" (four steps). Consider `:when {"who" :present}` / `:absent` alongside value lists. Separately, which of several columns a verb takes (`to`/`with`/`words`/`roll` by `does`) is the value case this bean already covers.
