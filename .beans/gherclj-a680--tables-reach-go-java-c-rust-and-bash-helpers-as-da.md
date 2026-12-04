---
# gherclj-a680
title: Tables reach Go, Java, C#, Rust and Bash helpers as data, not an EDN string
status: draft
type: bug
created_at: 2026-12-04T20:50:45Z
updated_at: 2026-12-04T20:50:45Z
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
   | Bash | one argument: one line per row, cells separated by a tab | `while IFS=$'\t' read -r -a cells` |

2. **Bash cannot carry a tab or newline in a cell.** Generation refuses such a cell with the feature line instead of corrupting the table.
3. **Python, Ruby, JavaScript, TypeScript and Clojure keep their `{headers, rows}` maps.** The typed and dynamic languages differ in shape; that is accepted rather than breaking the five that work.
4. **Row maps later (gherclj-crfw) use each language's string map** (`map[string]string`, `Map<String, String>`, `Dictionary<string, string>`, `HashMap<&str, &str>`, and likely `key=value` lines in Bash). A different declaration, a different argument type; no conflict with the grid.
5. **A breaking fix, no config switch.** C# and Rust never compiled, so nothing depends on them; Go, Java and Bash projects parsing the EDN string are unlikely, and a switch would keep the broken path alive. CHANGES says so plainly; the release is a minor version, not a patch.

## Acceptance (draft; scenarios to be drafted and reviewed)

- For each of Go, Java, C#, Rust and Bash, a generation scenario shows a table step rendered as the agreed literal (headers and rows, special characters escaped).
- The generated code for a table step compiles in C# and Rust; quotes and backslashes in cells are escaped.
- Bash: a cell containing a tab or newline fails generation with the feature line.
- Where the project's test setup can run the toolchain, a sample helper in each language reads a header and a cell from the table (the existing sample app steps per framework are the place for it).
- Python, Ruby, JavaScript, TypeScript and Clojure output is unchanged.
- CHANGES describes the change and any compatibility note. README's per-framework sections show the helper signature for a table.
- `bb spec`, `bb features` and `bb test-all` green.
