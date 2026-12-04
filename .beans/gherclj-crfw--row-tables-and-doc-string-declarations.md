---
# gherclj-crfw
title: Row tables and doc-string declarations
status: draft
type: feature
created_at: 2026-12-04T19:58:01Z
updated_at: 2026-12-04T19:58:01Z
---

Second slice of gherclj-fjdh, part 1 of 3. Design: fjdh decisions 6 and 8 ("Vocabulary down the side", "The rules").

## Problem

gherclj-fjdh's first slice lets a step declare `column`s, a header row then data rows. Two other shapes a step can take are still invisible to gherclj:

- **A table whose vocabulary runs down the side.** Each line is a word and its value, with no header:

  ```gherkin
  Given a game at the door:
    | heroes  | Finn, Sola  |
    | telling | streamlined |
    | scenes  | 3           |
  ```

  gherclj treats every table as header-first, so this one reaches the helper with its first line mislabelled as headers.
- **A doc-string.** A step that takes one says so only in prose, and a step given one it does not expect passes it along silently.

## Proposal

```clojure
(defgiven "a game at the door:" door.game
  "The game the scenario plays."
  (row "heroes"  "who is at the door" :required)
  (row "telling" "how it is told" :one-of ["full" "streamlined" "balanced"])
  (row "scenes"  "how long it runs" :int))

(defwhen "{who} says:" party.says
  "A hero speaks."
  (doc-string "the hero's words"))
```

- `row` takes the same options as `column` (`:required`, `:int`, `:one-of`) and is checked the same way, at generation time, with the feature line.
- A step declares `column`s or `row`s, never both. Both is refused when the routing namespace loads.
- A `row` table: no header; each line is one word and one value; a word appears at most once. A line with more than one value cell fails (that is a `column` table).
- The helper receives a map of word → value in the target's native form (decision 6). Values stay strings (decision 9).
- `(doc-string "…")`: the step requires a doc-string, and the catalog shows its description.
- A declared step (any of `column`, `row`, `doc-string`) given a table or doc-string it does not declare fails, and so does one not given what it declares. A step that declares nothing is not checked (decision 7).
- `gherclj steps`, `--edn`/`--json` and `gherclj match` show `rows` and `doc-string` the way the first slice shows `columns`.

## Open design questions (settle before this leaves draft)

1. **Frameworks without native map rendering.** The literal renderers for Clojure, Python, Ruby, JavaScript and TypeScript render maps. Go, Java, C#, Rust and Bash fall through to a string of the value, which suggests a table already reaches their helpers as a string today. Confirm that, then decide: give those five native map (and table) literals here, scope `row` tables to the five that render maps (and refuse the others at generation), or fix table rendering for all ten in a separate bean first.
2. **Map key order.** Clojure array-maps keep order only up to eight entries. Is table order promised, or only "a map"?
3. **Outlines.** A `row` table with `<placeholders>` in its values is checked after substitution, like a `column` table. Placeholders in the word column: allowed or refused?

## Acceptance (draft; scenarios to be drafted and reviewed)

- A step declares `row`s; its table is read with no header, and the helper receives a map of word → value.
- A `row` word used twice, a word not declared, a missing `:required` word, a value outside `:one-of`, a non-number where `:int`, and a line with two value cells each fail generation with the feature line.
- A step declaring both `column` and `row` is refused when the routing namespace loads.
- `(doc-string …)`: a declared step given no doc-string fails; a declared step given a doc-string or table it does not declare fails.
- A step that declares nothing behaves as before.
- `gherclj steps`, `--edn`/`--json` and `gherclj match` show rows and doc-strings.
- Dogfood scenarios under features/; unit specs. `bb spec`, `bb features` and `bb test-all` green. README and SKILL.md document `row` and `doc-string`.
