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

## Open design questions (settle before this leaves draft)

1. **The type in each language.** These languages need a type the helper can declare:
   - Go: a small struct (`Headers []string; Rows [][]string`) declared in the generated preamble, a `map[string]any`, or `[][]string` with the header as row 0.
   - Java: `Map<String, Object>` from `Map.of`/`List.of`, or a record declared in the generated test class.
   - C#: a `Dictionary<string, object>`, or a record declared in the generated file.
   - Rust: a struct declared in the generated file, or `Vec<Vec<&str>>` with the header as row 0.
   - Bash: no maps. A documented flat format (for example, header and rows as tab-separated lines in one argument), or a set of positional arguments.
2. **Declared in generated code or by the project.** A type gherclj declares in each generated file needs no project setup, but each generated file gets its own copy. A type the project declares (named in config) lets helpers share it. Which, per language?
3. **Same shape as row maps later.** gherclj-crfw will hand `row` tables over as a map of word → value. Pick types here that leave room for that (a string map type in each language).
4. **Compatibility.** A Go or Java project whose helpers parse today's EDN string breaks when the argument's type changes. Call it out in CHANGES as a breaking fix, or keep the string behind a config switch for a release?

## Acceptance (draft; scenarios to be drafted and reviewed)

- For each of Go, Java, C#, Rust and Bash, a generation scenario shows a table step rendered as the agreed literal (headers and rows, special characters escaped).
- The generated code for a table step compiles in C# and Rust; quotes and backslashes in cells are escaped.
- Where the project's test setup can run the toolchain, a sample helper in each language reads a header and a cell from the table (the existing sample app steps per framework are the place for it).
- Python, Ruby, JavaScript, TypeScript and Clojure output is unchanged.
- CHANGES describes the change and any compatibility note. README's per-framework sections show the helper signature for a table.
- `bb spec`, `bb features` and `bb test-all` green.
