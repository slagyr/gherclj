---
# gherclj-crfw
title: Row tables and doc-string declarations
status: draft
type: feature
priority: normal
created_at: 2026-12-04T19:58:01Z
updated_at: 2026-12-04T20:50:46Z
blocked_by:
    - gherclj-a680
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

## Decisions (settled 2026-12-04, Micah)

1. **Native maps in every framework.** gherclj-a680 (completed) gave the typed languages native table literals; row tables use the string-map types it chose (its decision 4):

   | Language | Generated literal | Helper takes |
   |---|---|---|
   | Go | `map[string]string{"heroes": "Finn, Sola", …}` | `map[string]string` |
   | Java | `Map.ofEntries(Map.entry("heroes", "Finn, Sola"), …)` (`Map.of` stops at 10 pairs) | `Map<String, String>` |
   | C# | `new Dictionary<string, string> { ["heroes"] = "Finn, Sola", … }` | `Dictionary<string, string>` |
   | Rust | `&HashMap::from([("heroes", "Finn, Sola"), …])` | `&HashMap<&str, &str>` |
   | Bash | one argument: one line per word, `word\x1fvalue` (the same format and reading recipe as a680's column tables, so a value may hold `=`) | `IFS=$'\x1f' read -r -a cells <<< "$line"$'\x1f'` |
   | Python, Ruby, JS, TS, Clojure | the language's map literal | |

2. **No promised order.** The helper receives a map, nothing more. Go maps, Java's `Map.ofEntries`, Rust's `HashMap` and Clojure maps over eight entries do not keep order, and promising it would mean ordered types in each language. A step that cares about order uses a `column` table. Python, Ruby and JS happen to keep insertion order, but the docs do not promise it. (Refines fjdh decision 6's "in table order where the target keeps order".)
3. **Placeholders in an outline's word column are allowed.** A `row` table is checked after substitution, words and values alike, so `| <setting> | 3 |` passes or fails per Examples row, and a problem names the Examples row the way `column` tables do. Refusing would be extra code for nothing.

## Acceptance (draft; scenarios to be drafted and reviewed)

- A step declares `row`s; its table is read with no header, and the helper receives a map of word → value.
- A `row` word used twice, a word not declared, a missing `:required` word, a value outside `:one-of`, a non-number where `:int`, and a line with two value cells each fail generation with the feature line.
- A step declaring both `column` and `row` is refused when the routing namespace loads.
- `(doc-string …)`: a declared step given no doc-string fails; a declared step given a doc-string or table it does not declare fails.
- A step that declares nothing behaves as before.
- `gherclj steps`, `--edn`/`--json` and `gherclj match` show rows and doc-strings.
- Dogfood scenarios under features/; unit specs. `bb spec`, `bb features` and `bb test-all` green. README and SKILL.md document `row` and `doc-string`.
