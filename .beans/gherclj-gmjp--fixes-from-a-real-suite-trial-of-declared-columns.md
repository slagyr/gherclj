---
# gherclj-gmjp
title: Fixes from a real-suite trial of declared columns, before 1.7.0
status: completed
type: bug
priority: high
tags:
    - unverified
created_at: 2026-12-05T03:26:44Z
updated_at: 2026-12-05T03:49:17Z
---

## Problem

Every table step of a real suite (712 scenarios, 3,151 tables, 49 table and doc-string steps, 526 declared columns) was declared on master 7f1ab6b. Generated specs were byte-identical, generation took 0.4 s, and the checks caught real mistakes. The trial also found problems that should not ship in 1.7.0, because they are new in it or would be breaking to change afterwards.

1. **gherclj's test code is on every user's classpath.** Users depend on gherclj as a git dependency, so `deps.edn` `:paths` (`["src" "spec" "resources" "target/gherclj/generated"]`) is what they get: the sample step namespaces in `src/gherclj/sample/` and gherclj's own feature steps in `spec/`. The new samples define phrases such as `{who} acts:`, `the heroes:` and `a game at the door:`, which collided with the suite's real steps. Generation then died with `ambiguous step match` as a raw stack trace. (On 1.6.0 the leak was quiet: `unused` listed 40 extra steps.)
2. **Declaration mistakes are accepted silently.**
   - `(column "a" :required)` with the description forgotten returns `{:name "a", :description :required, :required false}`.
   - A column declared twice in one step gives two entries.
   - `:one-of` accepts only a literal vector (a set or `(distinct (concat a b))` throws), and accepts an empty vector and duplicate values.
   - "a step declares columns or rows, not both" does not name the step.
   - A header given twice (`| does | does | to |`) on a declared step is not reported (a row table reports "given twice").
   - Problem paths are relative to the features directory, not the working directory, so they are not clickable.
3. **`:int` with `:one-of` requires both**, which no cell can satisfy. About 16 real columns are "a whole number or none".
4. **The catalog layout does not scale.** The values column is padded to the longest description in the step (one long description pushed `yes | no` 270 spaces right); a long `:one-of` prints on one line (1,514 characters); `steps` output grew from 62 KB to 91 KB with 44 lines over 300 characters. `steps <word>` now also matches descriptions and values, so common words over-match (`steps hp` returned 9 steps).

## Decisions (settled 2026-12-05, Micah)

1. **Test code leaves the user's classpath.** `deps.edn` `:paths` becomes `["src" "resources"]`. The sample namespaces move from `src/gherclj/sample/` to `spec/gherclj/sample/` with their names unchanged, so every `-s gherclj.sample.…` keeps working. The spec, features and test aliases add `spec` and `target/gherclj/generated` through `:extra-paths` (bb.edn keeps its own paths; it is gherclj's dev setup only).
2. **An ambiguous step during generation is a problem like a table problem.** It is reported on stderr in the `gherclj ambiguity` format (phrase, then each matching step with its source line), with no stack trace, and the run exits 1. All generation problems share one list and one summary, `N problem(s); no specs were generated.`, replacing `N table problem(s)`.
3. **Generation problem paths are relative to the working directory** (`features/battle.feature:4`), so they are clickable. The `gherclj ambiguity` report keeps its current paths.
4. **Declaration mistakes throw when the namespace loads:**

   | Mistake | Error |
   |---|---|
   | `(column "a" :required)` | `column "a": the description is missing (it comes before the options)` |
   | a column or row declared twice in one step | `"{who} acts:" declares column "to" twice` |
   | `:one-of` not a collection of strings | `column "does": :one-of takes strings` |
   | `:one-of` empty | `column "does": :one-of is empty` |
   | a `:one-of` value listed twice | `column "does": :one-of lists "moves" twice` |
   | columns and rows together | `"a game at the door:" declares columns and rows; a step takes one or the other` |

   `:one-of` accepts any collection of strings (vector, list, set, a computed seq); a set prints sorted. Duplicates throw rather than being removed, so a combined list needs `distinct`. The same rules apply to `row`.
5. **A header given twice on a declared step fails generation** (`column "does" is given twice`).
6. **`:int` with `:one-of` means a whole number or one of those words.** The refusal reuses the one-of message, with `Allowed: a whole number, none`. Same for rows.
7. **Catalog layout: values go on their own line** under the description, not in a column padded to the longest description. Descriptions and value lists wrap at 80 characters, continuation lines indented to where the description starts; value lists break after ` |`. `gherclj match` uses the same lines.
8. **`steps <word>` matches the phrase and declared words** (column and row names) only: not descriptions, `:one-of` values or doc-string descriptions.

## Acceptance

Scenarios, each tagged `@wip` (done means every `@wip` in this list is removed and all pass):

- `bb gherclj features/ambiguous_steps.feature:155`: an ambiguous step stops generation with its feature line, not a stack trace.
- `bb gherclj features/table_vocabulary.feature:292`: a header given twice.
- `bb gherclj features/table_vocabulary.feature:307`: `:int` with `:one-of` takes a whole number or one of its words.
- `bb gherclj features/table_vocabulary.feature:322`: and refuses anything else, `Allowed: a whole number, none`.
- `bb gherclj features/table_vocabulary.feature:338`: `steps` wraps a long description and value list at 80 characters.
- `bb gherclj features/table_vocabulary.feature:352`: `steps` shows `whole number | none`.
- `bb gherclj features/table_vocabulary.feature:364`: `steps <word>` matches phrases and declared words only.
- The edited catalog scenarios (see Exceptions) pass: `features/table_vocabulary.feature:226`, `:240`, `features/row_tables_and_doc_strings.feature:242`.

Fixture additions in `gherclj.sample.table-steps` (after it moves to `spec/`):

```clojure
(defgiven "the clock:" table-steps/clock
  "How long is left."
  (column "turns" "turns left, or none" :int :one-of ["none"]))

(defgiven "the weather:" table-steps/weather
  "What the sky is doing."
  (column "sky" "what the sky looks like from the door, which the narrator mentions when a scene opens outdoors"
          :one-of ["clear" "cloudy" "overcast" "drizzle" "rain" "downpour" "storm" "fog" "mist" "snow" "sleet" "hail" "wind"]))
```

with helpers printing `clock got: <headers>` and `weather got: <headers>` like the others.

Unit specs:

- `deps.edn` `:paths` is exactly `["src" "resources"]`, and no `gherclj.sample` or `gherclj.features` namespace is under `src/`.
- Each load-time error in decision 4, for `column` and `row`; `:one-of` given a list, a set (printed sorted) and a computed seq.
- `:int` with `:one-of` for rows.
- Line wrapping: a description or value list exactly at, and one past, 80 characters; a single value longer than the line.

By hand (for `/verify`): a throwaway project with `{:deps {io.github.slagyr/gherclj {:local/root "<this repo>"}}}`: `clojure -Spath` lists neither `spec` nor `target/gherclj/generated`, and `(require 'gherclj.sample.table-steps)` fails there.

Also: CHANGES (the classpath fix prominently; the new layout; `steps <word>` narrowed; problems summary wording); README and SKILL.md where they show catalog output, `:one-of` or `:int`; `bb test-all` green and the everyday runs within the speed baseline.

## Exceptions

Approved 2026-12-05, Micah (decision 7, the new catalog layout). The expected catalog text changes in three verified scenarios, and only there:

- `features/table_vocabulary.feature:226` ("steps shows a table step's columns under its docstring"): `moves | attacks | dodges` and `whole number` move to their own lines.
- `features/table_vocabulary.feature:240` ("A step that includes a shared group shows its full list"): `whole number` moves to its own line.
- `features/row_tables_and_doc_strings.feature:242` ("steps shows a row step's words under its docstring"): `full | streamlined | balanced` and `whole number` move to their own lines.

## Summary of Changes

- **Classpath.** `deps.edn` `:paths` is `["src" "resources"]`. The sample namespaces moved from `src/gherclj/sample/` to `spec/gherclj/sample/` with their names unchanged; the `test`, `spec`, `spec-slow`, `features*` and `cov` aliases add `spec` and `target/gherclj/generated` through `:extra-paths`. bb.edn, CI and the examples needed no change (the examples' `:local/root` now gets `src` and `resources` only). `spec/gherclj/classpath_spec.clj` checks `:paths` and that no `gherclj.sample`/`gherclj.features` namespace is under `src/`. By hand: a throwaway project with a `:local/root` dependency gets only `<repo>/src` and `<repo>/resources` from gherclj on `clojure -Spath`, and `(require 'gherclj.sample.table-steps)` fails there with "Could not locate".
- **Loading a step namespace twice.** With the samples under `spec/gherclj`, speclj loads each sample file by path after a spec has required it, so its steps registered twice and became ambiguous. Registration is now idempotent: a step with the same type, phrase and line replaces the earlier one (`core/register-once`), and helper imports and every framework's setup registries add a value once (`core/conj-once`). Steps with no line are never merged, so two definitions of one phrase are still found ambiguous.
- **Step lines under clj.** `defgiven`/`defwhen`/`defthen` now pass their form's metadata on to `defstep*`, so steps record their line under clj, not only under bb (before, every step's `:line` was nil under clj, and the catalog, `match` and `ambiguity` printed `file.clj:` with no line there).
- **Generation problems.** `generator/generation-problems` (was `table-problems`) reports a step matching more than one definition as a problem: `"<text>" matches more than one step:` and each definition `phrase  (file.clj:line)`. In an outline, `(step at line N)` goes before the colon. `pipeline` names each feature relative to the working directory (`problem-source`; an absolute path outside it stays absolute), joins every problem into one list and ends with `N problem(s); no specs were generated.` The ex-data key is `:gherclj/problems` (bash's \x1f refusal uses it too). `columns/format-problem` indents every line of a multi-line detail.
- **Declarations.** `column`/`row` throw on a missing description (also for a one-argument call), and `:one-of` takes any non-map collection of strings: a set is stored sorted, an empty collection throws, and so does a value listed twice. `declarations` takes the step's phrase (from `defstep*` via `step-declaration`) and throws on a word declared twice and on columns with rows, naming the step. Doc-string conflicts read `"…" declares rows and a doc-string; a step takes one or the other`, and two doc-strings read `declares a doc-string twice`.
- **Checks.** A header given twice is reported (`column "does" is given twice for …`); an unknown header is now reported once, however often it is given. `:int` with `:one-of` accepts a whole number or a listed word, and otherwise reports the one-of refusal with `Allowed: a whole number, …` (columns and rows).
- **Catalog.** `columns/column-lines` puts the allowed values (`whole number` first for `:int`) on their own line, and wraps descriptions and value lists to 80 characters minus the caller's indent (`catalog` 4, `match` 2), breaking value lists after ` |`. A single value or word longer than the line gets a line of its own. Catalog doc-string descriptions wrap the same way. `steps <word>` matches the phrase, the step's docstring and declared names only.
- Fixtures `the clock:` and `the weather:` added to `gherclj.sample.table-steps`. `@wip` removed from the seven scenarios. CHANGES, README and SKILL.md updated.

Decisions not settled by the bean:
- `steps <word>` still matches the step's own docstring, as in 1.6.0 and `features/step_catalog.feature` ("Keyword filter matches against docstring content"). Only column/row descriptions, values and doc-string descriptions were dropped.
- Idempotent registration (above) was needed for the move. Without it, `bb spec` saw ambiguous sample steps.
- An undeclared header given twice gets both problems: unknown and given twice.
- The doc-string description in the `steps` catalog wraps at 80 too. Step docstrings and `match`'s `Doc-string:` line do not wrap.
