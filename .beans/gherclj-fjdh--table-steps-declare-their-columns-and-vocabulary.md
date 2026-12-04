---
# gherclj-fjdh
title: Table steps declare their columns and vocabulary
status: draft
type: feature
created_at: 2026-12-04T17:41:56Z
updated_at: 2026-12-04T17:41:56Z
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

- A line is a name, a description for the catalog, then optional plain words: `:required`, `:int`, `:one-of [...]`. Nothing else to begin with: no custom validators, patterns or nested structure. Anything cleverer stays in the helper, where it is reviewed as code.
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
   - a table given to a step that declares none, and a step that declares one given none.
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

## First slice

Build in this order, so the first release already fixes discovery and misspelled columns:

1. `column` declarations, the generation-time check (undeclared word, `:required`, `:one-of`, `:int`), the `gherclj steps` output, and dropping `#` columns.
2. Then: `row` tables, `unused` words and values, the column and value limits.

Settle open question 2 (words that depend on a value, such as `:with`) early: an action table is where a missing `to` for `attacks` is most likely.

## Open design questions (settle before this leaves draft)

1. **Sharing words between steps.** Several steps often take the same columns (a hero's `hp`, `carries`, `status`). The line form needs a way to name a group once and include it (`(columns hero-columns)`), or the lines are repeated.
2. **Words that depend on a value.** An action table's verb decides which other columns make sense (`attacks` wants `to`, `dodges` wants nothing). Leave it to the helper at first; add something (`:with ["attacks" "casts"]`) only if real projects need it?
3. **Words that depend on the phrase.** A step such as `{who} sees these {list}:` takes different columns for each `list`. Either the declaration is chosen by a captured word, or such a step should be several steps.
4. **Declared values for template parameters, not only cells.** `{mode}` in a phrase with `:one-of`. Same machinery, and `steps` could show it. In scope here or a separate bean?
5. **Matching semantics.** Whether a Then compares exactly or sparsely is the helper's business today. Declare it for the catalog only (`:exact`, `:sparse`), or leave it out until gherclj owns table matching (`should-table=` is the seed of that)?
6. **What a `row` table's helper receives** in each framework (a map, pairs, the same table with a `:pairs` key), and whether a `row` table may carry more than one value cell per line.
7. **Severity and migration.** Is an undeclared word an error from the first release, or a warning with a config switch (`:tables :strict`)? Should a project be able to require that every step used with a table declares one?
8. **Doc-strings.** The same question exists for a step that takes a doc-string; likely one word (`(doc-string "the hero's words")`) and nothing more.
9. **`:int` across frameworks.** Tables are rendered as string matrices today. Validate everywhere and coerce nowhere, or coerce where the target can carry it?

## Acceptance (draft; scenarios to be reviewed)

- A step declares `column`s; a feature using an undeclared column fails generation, naming the feature line, the column, and the declared columns.
- A step declares `row`s; its table is read with no header, a word used twice or not declared fails, and the helper receives each word with its value.
- A missing `:required` word, an empty required cell, a value outside `:one-of` and a non-number where `:int` each fail the same way.
- A step declaring both `column` and `row` is refused when the routing namespace loads.
- A table given to a step that declares none fails; a declared table that is absent fails.
- An outline is checked after substitution, and the failure names the Examples row.
- `#` columns never reach a helper, declared table or not.
- `gherclj steps` shows words, descriptions and allowed values; `--edn` and `--json` carry them.
- `gherclj unused` reports declared words and values no feature uses.
- A configured column or value limit is reported when exceeded.
- A step that declares neither generates and runs exactly as before.
- Dogfood scenarios under features/; unit specs for the check and the catalog output.
- `bb spec`, `bb features` and `bb test-all` green. README and SKILL.md document the declaration.
