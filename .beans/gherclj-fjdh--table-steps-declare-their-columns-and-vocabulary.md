---
# gherclj-fjdh
title: Table steps declare their columns and vocabulary
status: completed
type: feature
priority: normal
created_at: 2026-12-04T17:41:56Z
updated_at: 2026-12-04T19:57:28Z
---

## Problem

A table step is a small language of its own, and gherclj cannot see it.

A project that replaces one-off sentences with table steps ends up with a few dozen steps and several hundred words of vocabulary behind them: the words a table takes, and the values a word allows (the verbs of an action table, the names of a state). Today all of that lives in the helper's code and in prose docstrings:

```clojure
(defwhen "{who} acts:" battle.acts
  "Rows: does (moves, attacks, casts, uses, dodges), to, with, roll. One row per thing done.")
```

Consequences:

- **Discovery.** `gherclj steps` prints each phrase and its docstring, so a table's words are shown only as well as someone wrote them up in prose: one step's docstring is a tidy list, the next a 600-character sentence, a third says nothing. The words cannot be searched, counted or given to a tool as data, and nothing keeps the prose in step with what the helper accepts.
- **Late, hand-written validation.** A misspelled column is caught only if each helper checks its own headers, and only when the test runs. Every project writes the same "unknown column, expected one of …" code, in every helper, in its own way.
- **No measure.** Step explosion moves into column and verb explosion, where no report can see it. `unused` finds an unused step but not an unused column or verb. Nothing can warn that a table has grown to forty columns.
- **Two shapes, one assumption.** A table's vocabulary may run across the top (a header row, then data rows) or down the side (each line a word and its value, no header). gherclj treats every table as the first kind, so a side table reaches the helper with its first line mislabelled as headers.

## Proposal

A step declares its table's vocabulary one word per line, after the docstring: `column` for a word across the top, `row` for a word down the side.

### Vocabulary across the top

```gherkin
When Finn acts:
  | does    | to   | with      | roll |
  | moves   | 4,3  |           |      |
  | attacks | Grik | Longsword | 17   |
```

```clojure
(defwhen "{who} acts:" battle.acts
  "What a hero does on their turn, one row per thing done."
  (column "does" "what is done" :required
          :one-of ["moves" "attacks" "casts" "dodges"])
  (column "to"   "a target or a square")
  (column "with" "a weapon, spell or item")
  (column "roll" "dice to load: 17, or 2 15, or {d20 [17] d6 [4 6]}")
  (column "hp"   "hit points" :int))
```

### Vocabulary down the side

```gherkin
Given a game at the door:
  | heroes  | Finn, Sola  |
  | telling | streamlined |
  | scenes  | 3           |
```

```clojure
(defgiven "a game at the door:" door.game
  "The game the scenario plays."
  (row "heroes"  "who is at the door" :required)
  (row "telling" "how it is told" :one-of ["full" "streamlined" "balanced"])
  (row "scenes"  "how long it runs" :int))
```

### The rules

- A line is a name, a description for the catalog, then optional plain words: `:required`, `:int`, `:one-of [...]`, and in the second slice `:when {...}` (decision 2). Nothing else: no custom validators, patterns or nested structure. Anything cleverer stays in the helper, where it is reviewed as code.
- A step declares `column`s or `row`s, never both, and that says which shape its table has.
  - `column`s: a header row, then any number of data rows.
  - `row`s: no header. Each line is a word and its value; a word appears at most once. gherclj hands the helper name and value pairs instead of a mislabelled header.
- A step that declares neither behaves exactly as today. Adoption is step by step.

### Why this form

- **The routing namespace is the one place every target language shares.** gherclj generates for ten frameworks; a declaration written as TypeScript types or Go structs could not be read at generation time, and would be written ten ways.
- **One line per word.** Adding a column is adding a line: no editing inside nested brackets, clean diffs, and two branches that each add a word do not conflict. `grep '(column "hp"'` finds every table that takes hit points.
- **A small fixed set of options resists over-building.** A general schema invites validators and nesting; three plain words keep the declaration a list.
- **No new dependency or dialect.** (A schema-map form in the style of an existing schema library was considered and set aside for the reasons above.)

### What gherclj does with it

1. **Checks at generation time**, with the feature file and line, before any test runs:
   - a word the step does not declare (the message lists the declared ones);
   - a `:required` word missing, or its cell empty;
   - a cell outside `:one-of`, or not a whole number where `:int`;
   - the wrong shape: a `row` table with a word twice, a `column` table with no data rows;
   - a declared step given a table or doc-string it does not declare, or not given one it does. A step that declares nothing is not checked (decision 7).
   A Scenario Outline is checked after its placeholders are filled in.
2. **Shows it.** `gherclj steps` prints each table step's words in one layout, generated from the declaration rather than written by hand:

   ```
   When:
   {who} acts:  (fight_steps.clj:66)
     What a hero does on their turn, one row per thing done.
     columns
       does *   what is done               moves | attacks | casts | dodges
       to       a target or a square
       with     a weapon, spell or item
       roll     dice to load: 17, or 2 15, or {d20 [17] d6 [4 6]}
       hp       hit points                 whole number

   Given:
   a game at the door:  (door_steps.clj:20)
     The game the scenario plays.
     rows
       heroes * who is at the door
       telling  how it is told             full | streamlined | balanced
       scenes   how long it runs           whole number
   ```

   `*` marks a required word. `gherclj steps hp` finds every step whose table takes `hp`, as it finds phrases today. `--brief` prints the phrase and its words on one line each, for a reader with little room. `--edn`/`--json` carry the words as data (name, description, required, type, values). `gherclj match` shows the declaration of the step a line matched.
3. **Measures it.** `gherclj unused` also lists declared words and `:one-of` values that no feature uses. A config limit (`:max-columns`, `:max-values`) turns a table that has grown too wide into a warning or a failure, so growth is a decision, not a drift.
4. **Hands the helper a clean table.** Comment columns are dropped (below) and the helper no longer validates headers. For `column` tables the shape (`headers`, `rows`, `row-lines`) is unchanged, so existing helpers keep working.

### Comment columns

A column whose header starts with `#` (`#comment`, `#why`) is for the reader. gherclj drops such columns before the helper sees the table, for every step, declared or not. Projects do this by hand today.

## Decisions (settled 2026-12-04)

1. **Sharing words between steps.** No new keyword. `column` and `row` return data, and a step accepts lists of them, so a shared group is an ordinary `def`:

   ```clojure
   (def hero-columns [(column "hp" "hit points" :int)
                      (column "carries" "what the hero holds")])

   (defgiven "the heroes:" party.heroes
     "Who is in the party."
     (column "name" "the hero" :required)
     hero-columns)
   ```

   `grep '(column "hp"'` still finds the definition; `gherclj steps` shows each step's full list.
2. **Words that depend on a value.** One option on the dependent word, still one line per word: `(column "to" "a target or a square" :required :when {"does" ["moves" "attacks" "casts"]})`. The word may have a value only on rows where `does` is one of those values, and `:required` applies only on those rows. Second slice.
3. **Words that depend on the phrase.** Not supported. A step whose columns change with a captured word is several steps, each with its own declaration. Such a step may stay undeclared and behave as today.
4. **Declared values for template parameters.** A separate bean, gherclj-p434. Same `:one-of` idea, but a different failure: a phrase that does not match is an undefined step, not a bad cell.
5. **Matching semantics.** Out of scope. A flag only the catalog reads would drift from what the helper does, which is the problem this bean fixes. It comes with gherclj owning table comparison (`should-table=`).
   Reopened 2026-12-04 (Micah) in gherclj-5kol, on evidence from a real suite: the list separator and the absent word are checked at generation; match and compare mode are shown in the catalog only.
6. **What a `row` table's helper receives.** A map of word → value in each target's native form (Clojure map, Python dict, JS object, Ruby hash, Java `Map`, Go `map`, C# `Dictionary`, Rust `HashMap`). Values are strings, in table order where the target keeps order. One value cell per line; a line with several values is a `column` table.
7. **Severity and migration.** A declared step is strict from the first release: every check is an error, with no warning mode. Declaring is opt-in, so strictness only reaches steps whose author asked for it. A project switch that requires every step used with a table or doc-string to declare one comes in the second slice, off by default (`:tables {:require-declarations true}`), so a project can lock in after migrating.
8. **Doc-strings.** `(doc-string "the hero's words")`: the step requires a doc-string and the catalog shows its description. Second slice.
9. **`:int` across frameworks.** Validated everywhere, coerced nowhere. Tables keep reaching helpers as strings; the helper's parse of a `:int` cell can no longer fail. Coercion is out of scope; a separate bean if anyone needs it.

## Slices

1. **First slice.** `column` declarations with `:required`, `:one-of` and `:int`; shared groups (decision 1); the generation-time checks for `column` tables; the `gherclj steps` output (including `--edn`/`--json`) and `gherclj match`; dropping `#` columns. This alone fixes discovery and misspelled columns.
2. **Second slice.** `:when` (decision 2); `row` tables (decision 6); `doc-string` (decision 8); the `:require-declarations` switch (decision 7); `gherclj unused` words and values; the `:max-columns`/`:max-values` limits; `gherclj steps --brief`. Scenarios for this slice are drafted before it starts.

## Acceptance

### First slice

The contract is `features/table_vocabulary.feature` (tagged `@wip`). Run the whole feature with `bb gherclj features/table_vocabulary.feature`, or one scenario with the commands below. Done means `@wip` is removed and every scenario passes.

Fixture to write: `src/gherclj/sample/table_steps.clj` (namespace `gherclj.sample.table-steps`):

- `"{who} acts:"` → `table-steps/acts`, docstring "What a hero does on their turn, one row per thing done.", columns `does` "what is done" `:required :one-of ["moves" "attacks" "dodges"]`, `to` "a target or a square", `roll` "the die to load" `:int`.
- `(def creature-columns [(column "name" "who it is" :required) (column "hp" "hit points" :int)])`, used by `"the heroes:"` (docstring "Who is in the party.") and `"the monsters:"` (docstring "What the party fights.", plus `kind` "what sort of monster").
- `"the log:"` → `table-steps/log`, declaring nothing.
- Each helper prints the headers it receives: `acts got: does, to`, `log got: entry`.

New feature steps to write: `the EDN output for {phrase:string} should have columns:` and `the JSON output for {phrase:string} should have columns:`.

Checks:

- `bb gherclj features/table_vocabulary.feature:23`: only declared columns, generates and runs.
- `bb gherclj features/table_vocabulary.feature:36`: an undeclared column fails, naming the line and the declared columns.
- `bb gherclj features/table_vocabulary.feature:51`: a missing required column fails.
- `bb gherclj features/table_vocabulary.feature:65`: an empty required cell fails.
- `bb gherclj features/table_vocabulary.feature:80`: a value outside `:one-of` fails, listing the allowed values.
- `bb gherclj features/table_vocabulary.feature:95`: a non-number in an `:int` column fails.
- `bb gherclj features/table_vocabulary.feature:109`: every problem in a run is reported, not only the first.
- `bb gherclj features/table_vocabulary.feature:129`: a declared table step given no table fails.
- `bb gherclj features/table_vocabulary.feature:142`: a header with no rows fails.
- `bb gherclj features/table_vocabulary.feature:155`: a shared group is checked in every step that includes it.
- `bb gherclj features/table_vocabulary.feature:173`: an outline is checked after substitution; the failure names the Examples row and the table row.
- `bb gherclj features/table_vocabulary.feature:192`: `#` columns never reach the helper, declared or not.
- `bb gherclj features/table_vocabulary.feature:211`: a step that declares nothing is not checked.

Catalog:

- `bb gherclj features/table_vocabulary.feature:226`: `steps` shows a table step's columns under its docstring.
- `bb gherclj features/table_vocabulary.feature:238`: a step with a shared group shows its full list.
- `bb gherclj features/table_vocabulary.feature:250`: `steps <word>` finds steps by a declared word.
- `bb gherclj features/table_vocabulary.feature:256`: no columns section for a step that declares nothing.
- `bb gherclj features/table_vocabulary.feature:261`: `steps --edn` carries the columns as data.
- `bb gherclj features/table_vocabulary.feature:270`: `steps --json` carries the columns as data.
- `bb gherclj features/table_vocabulary.feature:279`: `match` shows the matched step's declared columns.

Also:

- `:int` cells still reach the helper as strings in every framework (decision 9).
- Unit specs for the check and the catalog output.
- `bb spec`, `bb features` and `bb test-all` green. README and SKILL.md document the declaration, including when to use a table rather than a longer phrase.

### Second slice

Not part of this bean's work. A worker stops after the first slice and marks the bean completed + `unverified`. The second slice becomes its own bean once its scenarios are drafted; the items below are its design record.


- `:when`: a word given a value on a row whose controlling cell is not listed fails; a `:required` word missing on a row whose controlling cell is listed fails.
- A step declares `row`s; its table is read with no header, a word used twice or not declared fails, and the helper receives a map of word → value in each framework.
- A step declaring both `column` and `row` is refused when the routing namespace loads.
- `(doc-string …)`: a declared step given no doc-string fails; a declared step given a doc-string or table it does not declare fails.
- With `:require-declarations`, a table or doc-string given to an undeclared step fails; without it, nothing changes.
- `gherclj unused` reports declared words and `:one-of` values no feature uses.
- A configured column or value limit is reported when exceeded.
- `gherclj steps --brief` prints each step on one line with its declared words (`{who} acts:  does*, to, roll`). Scenarios to be drafted with the second slice.

## Exceptions

- `features/table_vocabulary.feature`, commit 9f1b6d9 (Micah, 2026-12-04 review): table problems go to stderr like gherclj's other errors. In the ten problem scenarios, `Then the output should contain lines:` becomes `Then the error output should contain lines:`, and the two `And the output should not contain …` checks for problem text (`"battle.feature:8"`, `"unknown column"`) become `And the error output should not contain …`. The expected text of every line is unchanged.

- `features/table_vocabulary.feature`, follow-up after verify (Micah, 2026-12-04): "A table that uses only declared columns generates and runs" gains `Then the output should contain "acts got: does, to, roll"` before the exit-code check (now `And`), so it shows the helper ran with the declared columns. Nothing else changes.

## Summary of Changes

First slice implemented; the second slice is untouched.

- **Declaring.** New `gherclj.columns` namespace: `column` (name, description, `:required`, `:int`, `:one-of [strings]`; any other option throws when the namespace loads), `flatten-columns` (columns and vectors of columns, so a shared group is a plain `def`), the table check, the catalog layout and data. `gherclj.core/column` re-exports it. `defgiven`/`defwhen`/`defthen` take `template helper-ref [docstring] [column-or-group...]`; registered steps carry `:columns` only when something is declared.
- **Checks.** `generator/table-problems` classifies each step in the scenarios the config selects (locations and tags), checks those that match exactly one step with declared columns, and formats `source:line: message` (plus an indented `Declared columns:` / `Allowed:` line). `pipeline/run!` and `pipeline/generate!` check every IR before writing any spec and throw `ex-info` with `:gherclj/table-problems`; `main/run` prints the message to stderr and returns 1, without running specs.
- **Comment columns.** Dropped in the parser (`attach-table`), so the IR, every framework and the checks see clean tables.
- **Outlines.** Expanded scenarios carry `:example-line`; a problem in an outline is reported at the Examples row with `(table row at line N)`, `(table header at line N)` or `(step at line N)`.
- **Catalog.** `gherclj steps` text lists `columns` under the docstring; `--edn`/`--json` give every step a `:columns` vector (each column with name, description, required, type, values; empty vector when undeclared); the keyword filter also matches column names, descriptions and `:one-of` values; `gherclj match` prints `Columns:` and carries `:columns` in its data.
- Fixture `gherclj.sample.table-steps`; feature steps `the EDN/JSON output for {phrase:string} should have columns:`; unit specs in `columns_spec`, `core_spec`, `generator_spec`, `pipeline_spec`, `main_spec`, `parser_spec`, `catalog_spec`, `match_spec`. README, SKILL.md and CHANGES (Unreleased) document it.

Design choices the bean left open:

- Comment columns are dropped at parse time, not at render time, so the EDN IR and the provenance comments in generated specs no longer show them.
- Problems print to stderr, like gherclj's other errors, followed by a count line: `N table problems; no specs were generated.` (Review 2026-12-04: moved from stdout; the scenarios read "the error output".)
- Scenarios left out by `-t` tags or by location selectors are not checked, since they are not generated. A Background is checked once per feature, and only when at least one scenario is selected; duplicate problems (shared rule backgrounds) are reported once.
- A step whose text is ambiguous or undefined is not checked; generation reports it as before.
- Empty cells in non-required columns are not checked against `:int` or `:one-of`.
- `:int` accepts `-?\d+`.
- The docstring stays optional with columns: if the value after the helper-ref is not a string or nil, it is taken as a column (or group). This is decided at runtime, so a docstring held in a var still works.
- A column can carry both `:one-of` and `:int`; the catalog then shows `a | b  whole number`.
- The no-rows check also runs the header checks on that header.
