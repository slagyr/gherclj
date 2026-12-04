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

A project that replaces one-off sentences with table steps ends up with a few dozen steps and several hundred words of vocabulary behind them: the columns each table takes, and the values a column allows (the verbs of an action table, the names of a state). Today all of that lives in the helper's code and in prose docstrings:

```clojure
(defwhen "{who} acts:" battle.acts
  "Rows: does (moves, attacks, casts, uses, dodges), to, with, roll. One row per thing done.")
```

Consequences:

- **Discovery.** `gherclj steps` lists phrases. To learn what a table accepts, an author (human or agent) must open the helper. The catalog shows a tenth of the vocabulary.
- **Late, hand-written validation.** A misspelled column is caught only if each helper checks its own headers, and only when the test runs. Every project writes the same "unknown column, expected one of …" code, in every helper, in its own way.
- **No measure.** Step explosion moves into column and verb explosion, where no report can see it. `unused` finds an unused step but not an unused column or verb. Nothing can warn that a table has grown to forty columns.
- **Semantics by folklore.** Whether a table is matched exactly or sparsely, whether it takes one row or many, whether a step takes a table at all: none of it is declared, so none of it is checked or shown.

## Proposal

A step may declare its table as data, beside the template, in the routing namespace:

```clojure
(defwhen "{who} acts:" battle.acts
  {:doc   "What a hero does on their turn, one row per thing done."
   :table {:rows    :many                       ; :many (default) | :one | :key-value
           :columns {"does" {:doc      "what is done"
                             :required true
                             :values   {"moves"   "to a square"
                                        "attacks" "a target, with a weapon"
                                        "casts"   "a spell, at a target"
                                        "dodges"  nil}}
                     "to"   {:doc "a target or a square"}
                     "with" {:doc "a weapon, spell or item"}
                     "roll" {:doc     "dice to load"
                             :pattern #"\d+( \d+)*|\{.*\}"
                             :message "d20s in order (\"17\", \"2 15\") or a map of dice"}
                     "hp"   {:type :int}}}})
```

The declaration is plain Clojure data, so a project shares column sets the ordinary way (`(def hero-columns {...})`, `merge`).

### Why here, and why data

- **The routing namespace is the one place every target language shares.** gherclj generates for ten frameworks; a schema written as TypeScript types or Go structs could not be read at generation time, and would be written ten ways.
- **It is read before anything runs.** gherclj already parses every feature and matches every step in order to generate specs. With the table declared, it can check each table in each feature at that moment.
- **Field specs in the c3kit.apron.schema idiom** (`:type`, `:validate`, `:message`, `:coerce`), which gherclj already depends on, extended with what a table needs (`:doc`, `:required`, `:values`, `:pattern`). A column spec is a field spec; a row is an entity.

### What gherclj does with it

1. **Checks at generation time**, with the feature file and line, before any test runs:
   - a column the step does not declare (the message lists the declared ones);
   - a required column missing; an empty cell where `:required`;
   - a cell outside `:values`, not matching `:pattern`, or not of `:type`;
   - a table with the wrong shape (`:rows :one` given three rows);
   - a table given to a step that declares none, and a step that declares one given none.
   A Scenario Outline is checked after its placeholders are filled in.
2. **Shows it.** `gherclj steps` prints each table step's columns, values and docs under its phrase; `gherclj steps --edn`/`--json` gives the whole vocabulary to tools and agents; `gherclj match` shows the schema of the step a line matched.
3. **Measures it.** `gherclj unused` also lists declared columns and values that no feature uses. A config limit (`:max-columns`, `:max-values`) turns a table that has grown too wide into a warning or a failure, so growth is a decision, not a drift.
4. **Hands the helper a clean table.** Comment columns are dropped (see below), typed cells arrive coerced, and the helper no longer validates headers. The table's shape (`headers`, `rows`, `row-lines`) is otherwise unchanged, so existing helpers keep working.

A step with no `:table` behaves exactly as today. Adoption is step by step.

### Comment columns

A column whose header starts with `#` (`#comment`, `#why`) is for the reader. gherclj drops such columns before the helper sees the table, for every step, declared or not. Projects do this by hand today.

## Open design questions (settle before this leaves draft)

1. **The schema dialect.** Apron-style field specs as above, used literally through `c3kit.apron.schema` (coercion and validation for free, one idiom across the author's tools), or a small dialect of gherclj's own that only resembles it. And how a `:validate` function is written when the routing file must stay loadable by Babashka and the check runs at generation time.
2. **Columns that depend on a value.** An action table's verb decides which other columns make sense (`attacks` wants `to`, `dodges` wants nothing). Options: leave it to the helper; a `:when` on a column (`"to" {:when {"does" #{"moves" "attacks" "casts"}}}`); or row variants dispatched on one column. Start with nothing and add `:when` if real projects need it?
3. **Columns that depend on the phrase.** A step such as `{who} sees these {list}:` takes different columns for each `list`. The table needs to be chosen by a captured parameter (`:table-by "list"` with a schema per value, which also makes `list` itself a declared vocabulary). Or: such steps should be several steps.
4. **Declared values for template parameters, not only cells.** `{mode}` in a phrase with `:values`. Same machinery, and `steps` could show it. In scope here or a separate bean?
5. **Matching semantics.** `:match :sparse | :exact` documents how a Then compares, but gherclj does not do the comparing. Declare it for the catalog only, or leave it out until gherclj owns table matching (`should-table=` is the seed of that)?
6. **Where the declaration goes syntactically.** A map in place of the docstring (`{:doc … :table …}`) as above, a trailing options map after the docstring, or `^{:table …}` metadata. Whichever: the two- and three-argument forms keep working.
7. **Severity and migration.** Is an undeclared column an error from the first release, or a warning with a config switch (`:tables :strict`)? Should a project be able to require that every step used with a table declares one?
8. **Doc-strings.** The same question exists for a step that takes a doc-string (declare that it does; perhaps a content type). Likely `:doc-string true` here and nothing more.
9. **Coercion across frameworks.** A cell typed `:int` reaching a Go, Java or Rust helper inside a table of strings: tables are rendered as string matrices today. Coerce only where the target can carry it, or validate everywhere and coerce nowhere?

## Acceptance (draft; scenarios to be reviewed)

- A step declares its table's columns; a feature using an undeclared column fails generation, naming the feature line, the column, and the declared columns.
- A missing required column, an empty required cell, a value outside `:values`, a cell not matching `:pattern` or `:type`, and a wrong row count each fail the same way.
- A table given to a step that declares none fails; a declared table that is absent fails.
- An outline is checked after substitution, and the failure names the Examples row.
- `#` columns never reach a helper, declared table or not.
- `gherclj steps` shows columns, values and docs; `--edn` and `--json` carry them.
- `gherclj unused` reports declared columns and values no feature uses.
- A configured column or value limit is reported when exceeded.
- A step without `:table` generates and runs exactly as before.
- Dogfood scenarios under features/; unit specs for the schema check and the catalog output.
- `bb spec`, `bb features` and `bb test-all` green. README and SKILL.md document the declaration.
