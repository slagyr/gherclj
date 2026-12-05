---
# gherclj-crfw
title: Row tables and doc-string declarations
status: todo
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

## Acceptance

The contract is two features, both tagged `@wip`. Done means `@wip` is removed from both and every scenario passes. Run a whole feature with `bb gherclj <file>`, or one scenario with the commands below.

**`features/row_tables_and_doc_strings.feature`** (fixture to write: `src/gherclj/sample/row_steps.clj`, namespace `gherclj.sample.row-steps`, with `"a game at the door:"` declaring rows heroes (required, "who is at the door"), telling (one of full, streamlined, balanced, "how it is told") and scenes (int, "how long it runs"), docstring "The game the scenario plays."; `"{who} says:"` declaring `(doc-string "the hero's words")`, docstring "A hero speaks."; and `"the notes:"` declaring nothing. Helpers print `game got: k=v; …` with keys sorted, `says got: <text>`, `notes got: <text>`):

- `bb gherclj features/row_tables_and_doc_strings.feature:23`: a row table reaches the helper as a map of word to value.
- `bb gherclj features/row_tables_and_doc_strings.feature:37`: an undeclared word fails and lists the declared ones.
- `bb gherclj features/row_tables_and_doc_strings.feature:52`: a missing required word.
- `bb gherclj features/row_tables_and_doc_strings.feature:66`: an empty value in a required word.
- `bb gherclj features/row_tables_and_doc_strings.feature:80`: a word given twice names the first line.
- `bb gherclj features/row_tables_and_doc_strings.feature:95`: a line with more than one value.
- `bb gherclj features/row_tables_and_doc_strings.feature:108`: a value outside one-of lists the allowed values.
- `bb gherclj features/row_tables_and_doc_strings.feature:123`: a non-number in an int word.
- `bb gherclj features/row_tables_and_doc_strings.feature:137`: an outline is checked after substitution, words included.
- `bb gherclj features/row_tables_and_doc_strings.feature:156`: a row step given no table.
- `bb gherclj features/row_tables_and_doc_strings.feature:171`: a doc-string reaches the helper as text.
- `bb gherclj features/row_tables_and_doc_strings.feature:185`: a doc-string step given none.
- `bb gherclj features/row_tables_and_doc_strings.feature:198`: a doc-string step given a table.
- `bb gherclj features/row_tables_and_doc_strings.feature:212`: a table step given a doc-string.
- `bb gherclj features/row_tables_and_doc_strings.feature:227`: a step that declares nothing takes a doc-string unchecked.
- `bb gherclj features/row_tables_and_doc_strings.feature:243`: `steps` shows rows.
- `bb gherclj features/row_tables_and_doc_strings.feature:255`: `steps` shows the doc-string.
- `bb gherclj features/row_tables_and_doc_strings.feature:264`: `steps <word>` finds a row word.
- `bb gherclj features/row_tables_and_doc_strings.feature:269`: `steps --edn` carries rows and doc-string.
- `bb gherclj features/row_tables_and_doc_strings.feature:279`: `steps --json` carries rows and doc-string.
- `bb gherclj features/row_tables_and_doc_strings.feature:289`: `match` shows rows or doc-string.

New steps needed: "the EDN output for {phrase} should have rows:" and the JSON one (mirroring the `columns` steps in `spec/gherclj/features/steps/cli.clj`), and "the EDN/JSON output for {phrase} should have doc-string {text}".

**`features/generation/row_rendering.feature`** (add to `src/gherclj/sample/table_render_steps.clj`: `"the door:"` declaring rows heroes and says, routed to the helper `door`):

- `bb gherclj features/generation/row_rendering.feature:29`: Go `map[string]string`.
- `bb gherclj features/generation/row_rendering.feature:35`: Java `Map.ofEntries`.
- `bb gherclj features/generation/row_rendering.feature:41`: C# `Dictionary<string, string>`.
- `bb gherclj features/generation/row_rendering.feature:47`: Rust `&HashMap::from`.
- `bb gherclj features/generation/row_rendering.feature:53`: Bash `word\x1fvalue` lines.
- `bb gherclj features/generation/row_rendering.feature:59`: Python dict.

Unit specs (not scenarios):

- A step declaring both `column` and `row` is refused when its namespace loads.
- Each row renderer escapes quotes and backslashes; Bash escapes inside `$'…'` and refuses a word or value holding `\x1f`, with the feature line.
- Ruby, JavaScript, TypeScript and Clojure render a row table as their map literal (Clojure helpers get a plain map; no line keys in any language, since they would collide with words).
- Compile checks, tagged `:slow` like gherclj-a680's: a generated row step builds in Go, Java, C# and Rust (imports for `Map`, `Dictionary`, `HashMap` included), skipped with a message when the toolchain is missing.

Also:

- README and SKILL.md document `row` and `doc-string`, and README's "What a table helper receives" table gains the row-map types. CHANGES under Unreleased.
- Existing column-table behaviour unchanged; `bb spec`, `bb features` and `bb test-all` green.
