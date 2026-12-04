---
# gherclj-a680
title: Tables reach Go, Java, C#, Rust and Bash helpers as data, not an EDN string
status: in-progress
type: bug
priority: normal
created_at: 2026-12-04T20:50:45Z
updated_at: 2026-12-04T21:03:11Z
---

## Problem

A step table reaches the helper as data in Clojure, Python, Ruby, JavaScript and TypeScript, but not in the other five frameworks. Their literal renderers have no case for a map, so the table falls through to a string of its EDN. Rendering one table step (`acts`, args `["Finn"]`, headers `does to`, one row `attacks Grik`) on master 36e1da3:

```
go      Acts("Finn", "{:headers [\"does\" \"to\"], :rows [[\"attacks\" \"Grik\"]]}")
java    acts("Finn", "{:headers [\"does\" \"to\"], :rows [[\"attacks\" \"Grik\"]]}");
csharp  Acts("Finn", "{:headers ["does" "to"], :rows [["attacks" "Grik"]]}");
rust    acts("Finn", "{:headers ["does" "to"], :rows [["attacks" "Grik"]]}");
bash    acts 'Finn' '{:headers ["does" "to"], :rows [["attacks" "Grik"]]}'
python  acts('Finn', {'headers': ['does', 'to'], 'rows': [['attacks', 'Grik']]})
```

- **C# and Rust:** the inner quotes are not escaped, so any scenario with a table generates code that does not compile.
- **Go and Java:** it compiles, but the helper receives EDN text it would have to parse.
- **Bash:** a string, but EDN is a poor format for a shell helper.

No generation scenario covers a table in these five frameworks, which is how this went unnoticed. gherclj-crfw (row tables) needs the same native rendering for maps, so this lands first.

## Proposal

Each of the five frameworks renders a table as a native literal the helper can read without parsing, with the same content as Python's: headers, then rows of string cells. Cells stay strings (gherclj-fjdh decision 9). Doc-strings are unaffected; they already render as strings.

## Decisions (settled 2026-12-04, Micah)

1. **A grid of strings from the standard library, header as row 0.** No custom type: gherclj declaring one in each generated file breaks (two Go test files in one package cannot both declare it; Java and C# helpers live in project code and cannot name a type nested in a generated class), and a project-declared type is setup every project must do. A Gherkin table is rectangular, so a grid holds it exactly; the helper reads `table[0]` for the headers. Fully typed, no casts.

   | Language | Generated literal | Helper takes |
   |---|---|---|
   | Go | `[][]string{{"does", "to"}, {"attacks", "Grik"}}` | `table [][]string` |
   | Java | `new String[][] {{"does", "to"}, {"attacks", "Grik"}}` | `String[][] table` |
   | C# | `new[] { new[] { "does", "to" }, new[] { "attacks", "Grik" } }` | `string[][] table` |
   | Rust | `&[&["does", "to"], &["attacks", "Grik"]]` | `table: &[&[&str]]` |
   | Bash | one argument: one line per row, cells separated by the ASCII unit separator `\x1f` | `IFS=$'\x1f' read -r -a cells <<< "$line"$'\x1f'` |

   (Amended 2026-12-04, Micah: the separator was a tab, but `read` treats a tab as whitespace and merges empty cells, so `Finn<TAB><TAB>hi` read as two cells. `\x1f` is not whitespace; the recipe works in bash 3.2, and the trailing separator keeps a final empty cell.)

2. **Bash cannot carry the unit separator (`\x1f`) in a cell.** (Was "a tab" until the decision 1 amendment.) Generation refuses such a cell with the feature line instead of corrupting the table. (Corrected 2026-12-04: a newline cannot occur, because gherclj's parser has no Gherkin cell escapes and each row is one line.)
3. **Python, Ruby, JavaScript, TypeScript and Clojure keep their `{headers, rows}` maps.** The typed and dynamic languages differ in shape; that is accepted rather than breaking the five that work.
4. **Row maps later (gherclj-crfw) use each language's string map** (`map[string]string`, `Map<String, String>`, `Dictionary<string, string>`, `HashMap<&str, &str>`, and likely `key=value` lines in Bash). A different declaration, a different argument type; no conflict with the grid.
5. **A breaking fix, no config switch.** C# and Rust never compiled, so nothing depends on them; Go, Java and Bash projects parsing the EDN string are unlikely, and a switch would keep the broken path alive. CHANGES says so plainly; the release is a minor version, not a patch.

## Acceptance

The contract is `features/generation/table_rendering.feature` (tagged `@wip`). Run the whole feature with `bb gherclj features/generation/table_rendering.feature`, or one scenario with the commands below. Done means `@wip` is removed and every scenario passes.

Fixture to write: `src/gherclj/sample/table_render_steps.clj` (namespace `gherclj.sample.table-render-steps`) with one step, `(defgiven "the party:" table-render-steps/party)`, and whatever each framework needs to generate a file for it.

- `bb gherclj features/generation/table_rendering.feature:28`: Go helpers get a `[][]string`, header as row 0.
- `bb gherclj features/generation/table_rendering.feature:34`: Java helpers get a `String[][]`.
- `bb gherclj features/generation/table_rendering.feature:40`: C# helpers get a `string[][]`; quotes in cells are escaped.
- `bb gherclj features/generation/table_rendering.feature:46`: Rust helpers get a `&[&[&str]]`; quotes in cells are escaped.
- `bb gherclj features/generation/table_rendering.feature:52`: Bash helpers get one `$'…'` argument, a line per row, cells separated by `\x1f`.
- `bb gherclj features/generation/table_rendering.feature:58`: Python output is unchanged.

Unit specs (not scenarios):

- Each of the five renderers escapes quotes and backslashes in cells; Bash also escapes single quotes inside `$'…'`.
- Bash: a cell containing `\x1f` fails generation with the feature line. (A scenario would need a literal control character in a feature file, which is invisible.)
- Ruby, JavaScript, TypeScript and Clojure render a table exactly as before.
- Where the toolchain is on the PATH (`dotnet`, `rustc`, `go`, `javac`), a generated table step compiles, using the existing sample apps; the spec is skipped, and says so, when the toolchain is missing.

Also:

- CHANGES describes the change as a breaking fix (decision 5), with the helper signature for each language. README's per-framework sections show it too.
- `bb spec`, `bb features` and `bb test-all` green.

Out of scope: Gherkin cell escapes (`\|`, `\n`, `\\`), which gherclj's parser does not handle; the `airlock/` directory in Java's generated file path (`pipeline.clj:95`).

## Progress (2026-12-04, worker)

Done (commits ddfb051, d6b5c79, 8d8a69a): the five renderers; unit specs for escaping, the Bash tab refusal and the unchanged map frameworks; compile checks for Go (`go vet`), Java (`javac`), C# (`dotnet build`) and Rust (`rustc --test`), each pending when its toolchain is missing; CHANGES and README. Scenarios :28, :34, :40, :46 and :52 pass.

**Blocked: scenario :58 (Python) contradicts "Python output is unchanged".** A parsed table carries `:header-line` and `:row-lines` (added in v1.4.0 for failure provenance), and Python, Ruby, JavaScript and TypeScript have always rendered every key of the map. So today's real Python output is `party({'headers': ['name', 'says'], 'rows': [['Finn', 'say "hi"']], 'header-line': 4, 'row-lines': [5]})`, and the scenario's `…]]})` cannot match without changing it. Clojure needs those keys (`g/each-row`, `g/should-table=` read `:row-lines`). Options: (a) the scenario checks only the headers and rows part (edit the scenario); (b) the non-Clojure map frameworks stop passing the line keys to helpers, a second behavior change for CHANGES, which also changes Ruby/JS/TS output the bean says stays exactly as before. `@wip` stays on the feature until this is decided.

Also noticed: the Bash reading recipe in decision 1, `while IFS=$'\t' read -r -a cells`, merges empty cells, because `read` treats a tab as whitespace (`Finn<TAB><TAB>hi` reads as two cells). The README says so; the format itself is unchanged.

## Exceptions

- `features/generation/table_rendering.feature`, Python scenario (line 58): the expected text now stops after the rows, `party({'headers': ['name', 'says'], 'rows': [['Finn', 'say "hi"']]`. The original `…]]})` was a planning mistake: a parsed table also carries `:header-line` and `:row-lines`, which Python has always rendered, so it contradicted "Python output is unchanged". Approved 2026-12-04, Micah.
- `features/generation/table_rendering.feature`, Bash scenario (line 52) and the feature description: the cell separator changed from a tab to `\x1f` (decision 1 amendment), so the expected text is now `party $'name\x1fsays\nFinn\x1fsay "hi"'`. Approved 2026-12-04, Micah.
