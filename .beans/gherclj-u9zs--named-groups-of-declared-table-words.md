---
# gherclj-u9zs
title: Named groups of declared table words
status: draft
type: feature
priority: normal
created_at: 2026-12-04T20:56:15Z
updated_at: 2026-12-05T03:31:29Z
---

Follow-up to gherclj-fjdh. Evidence: a real suite that adopted table steps (72 features, 700 scenarios, 2,953 tables, 48 table steps).

## Problem

Large table steps cluster naturally. A step for "the state of the game" has words about the door, the quest, the clock and the last request. Splitting such a step into several did not help in practice, because a table mixes a key column or two with one cluster. Today the catalog prints a step's words as one flat list, and a shared set of words is an anonymous `def` vector with no name the catalog can show.

## Proposal

A named group of declared words:

```clojure
(def quest-columns
  (group "quest"
    (column "relic" "the relic sought")
    (column "scenes left" "how many scenes remain" :int)))

(defgiven "the game:" game.state
  "The state of the game."
  (column "name" "the game" :required)
  quest-columns)
```

- `group` returns data, like `column`, so a group is reusable with `def` and replaces the anonymous vector as the way to share words.
- `gherclj steps` prints each group as a heading under the step, with its words beneath; `--edn`/`--json` carry the group name on each word (or nest words under groups).
- A word's checks are unchanged by its group.
- gherclj-3eqc's limits can apply per group as well as per step.

## Open design questions (settle before this leaves draft)

1. Can groups nest? (Suggest no.)
2. Can a `row` table use groups too, or `column` only?
3. Does a plain vector stay supported alongside `group`? (Suggest yes, as an unnamed group.)
4. EDN/JSON shape: a `:group` key on each word, or words nested under groups?

## Acceptance (draft; scenarios to be drafted and reviewed)

- A step declares words inside a named group; the words are checked as before.
- A group declared once with `def` is used by several steps.
- `gherclj steps` prints groups as headings; `--edn`/`--json` carry the group.
- A plain vector of columns still works.
- Dogfood scenarios under features/; unit specs. `bb spec`, `bb features` and `bb test-all` green. README and SKILL.md document `group`.

## From a real-suite trial of declared columns (2026-12-05)

A 56-column step had six natural groups; headings among the columns would let `steps` show them. That supports this bean.
