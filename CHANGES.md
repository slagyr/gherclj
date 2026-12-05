# Changes

## Unreleased

- **Fixed: gherclj's own test code is no longer on your classpath.** A project that depends on gherclj gets its `deps.edn` `:paths`, which were `["src" "spec" "resources" "target/gherclj/generated"]`: gherclj's sample step namespaces (`gherclj.sample.*`, then under `src/`) and its own feature steps (`gherclj.features.steps.*`, under `spec/`) came along. Their phrases could collide with a project's steps (`{who} acts:`, `the heroes:`, …) and stop generation with an ambiguous match, and `gherclj unused` listed them. `:paths` is now `["src" "resources"]`. The samples moved to `spec/gherclj/sample/` under the same namespace names, and gherclj's `spec`, `features` and `test` aliases add `spec` and `target/gherclj/generated` through `:extra-paths`. A step namespace loaded twice (required, then loaded again by a spec runner that loads every file in a directory) now registers its steps, helper imports and setup lines once (gherclj-gmjp).
- **An ambiguous step stops generation as a reported problem, not a stack trace.** A step in the scenarios being run that matches more than one definition is reported on stderr with its feature line and each matching step with its source line, the way `gherclj ambiguity` shows them, and the run exits 1 with no spec generated. All generation problems share one list and one summary, `N problem(s); no specs were generated.` (it was `N table problem(s)`), and name the feature relative to the working directory (`features/battle.feature:4`, it was `battle.feature:4`), so the path can be clicked. The exception's data key is `:gherclj/problems` (it was `:gherclj/table-problems`) (gherclj-gmjp).
- **Declaration mistakes throw when the step namespace loads**: a missing or blank description (`(column "a" :required)` or `(column "a" "")` gives `column "a": the description is missing (it comes before the options)`), a column or row declared twice in one step (`"{who} acts:" declares column "to" twice`), a `:one-of` that is not a collection of strings, is empty, or lists a value twice, a numeral in the `:one-of` of an `:int` column or row (`column "turns": :one-of lists "3", which :int already allows`), and columns with rows (the message now names the step: `"a game at the door:" declares columns and rows; a step takes one or the other`). `:one-of` takes any collection of strings (vector, list, set, a computed seq); a set is shown sorted. Duplicates throw rather than being dropped, so a combined list needs `distinct` (gherclj-gmjp, gherclj-7mok).
- **A header given twice on a declared step fails generation** (`column "does" is given twice for "{who} acts:"`), as a row given twice already did (gherclj-gmjp).
- **`:int` with `:one-of` means a whole number or one of those words** (it required both, which no cell could satisfy). Anything else is refused with `Allowed: a whole number, none`. The catalog shows `whole number, or one of: none` (gherclj-gmjp, gherclj-7mok).
- **Catalog layout: values on their own line, wrapping at 80 characters.** `gherclj steps` and `gherclj match` put what a declared word's cells may hold on a line under its description, instead of in a column padded to the step's longest description. The line is marked so a single value does not read as more description: `one of: moves | attacks | dodges`, `whole number`, or `whole number, or one of: none`. Descriptions, value lists and doc-string descriptions wrap at 80 characters, continuation lines starting where the description starts; a value list breaks after a ` |`. In `gherclj steps`, step docstrings wrap at 80 too, at their two-space indent (`match` shows them unwrapped). A long list in a generation problem (`Allowed:`, `Declared columns:`, `Declared rows:`) wraps at 80, continuation lines lined up after the label (gherclj-gmjp, gherclj-7mok).
- **`gherclj steps <word>` matches the phrase, the docstring and declared words only**: column and row names, no longer their descriptions, `:one-of` values or doc-string descriptions, which made common words match most table steps (gherclj-gmjp).
- **Generated JavaScript and TypeScript specs await each step (a change in generated output).** Every `:javascript/node-test` and `:typescript/node-test` scenario is now `test('…', async () => { … })`. Each step call becomes `await ghercljStep('<step>', '<feature>:<line>', () => helper(…))`, and each spec defines `ghercljStep` once, after its imports. So a helper may return a promise: it is waited for, steps run strictly in order, and a rejection fails the scenario at that step. A helper that returns a plain value behaves as before. When a step fails, `ghercljStep` rethrows an error that names the step and its feature line, with the original as `cause`. The rethrown error is a plain `Error`: code that read `error.code === 'ERR_ASSERTION'` or a top-level `actual`/`expected` must now read them from `error.cause`. Previously a promise rejected from a timer or callback reported only the scenario, and a promise the generated code never awaited could let the scenario pass. Feature and Rule Background steps and Scenario Outline steps are awaited the same way. `describe-setup!`, `file-setup!` and `scenario-setup!` strings are untouched. node:test has no default timeout, so pass one through, for example `-- --test-timeout=5000` (under babashka write `-- -- --test-timeout=5000`, because bb takes the first `--` for itself). Generated specs are not meant to be linted (`@typescript-eslint/await-thenable` flags synchronous helpers under `await`). Type-checking them needs `lib` es2022 or later for `Error`'s `cause` option. Anything that matched the old generated text (a call line with no `await`, or `() => {` test bodies) must be updated (gherclj-cdj6).
- **`bb features` skips `@slow` scenarios**, the way `bb spec` skips `:slow` specs. So do `bb features-ct`, `clj -M:features` and `clj -M:features-ct`. `bb features-slow`, `bb features-ct-slow`, `clj -M:features-slow` and `clj -M:features-ct-slow` run only the `@slow` ones. `bb test` and `bb test-all` still run them all. `features/pipeline/pipeline.feature` and `features/parsing/recursive_discovery.feature` are tagged `@slow` and now run only in those slow runs, together with the new asynchronous-step scenarios that start node and tsx.

- **BREAKING (fix): tables reach Go, Java, C#, Rust and Bash helpers as data, not an EDN string.** These five frameworks had no rendering for a table, so a table step passed the helper a string of the table's EDN. In C# and Rust that string was not even escaped, so any scenario with a table generated code that did not compile; Go, Java and Bash helpers got text they would have had to parse. Now each gets a native value, header first, cells as strings:
  - Go: `[][]string{{"name", "says"}, {"Finn", "say \"hi\""}}`, helper takes `table [][]string`
  - Java: `new String[][] {{"name", "says"}, {"Finn", "say \"hi\""}}`, helper takes `String[][] table`
  - C#: `new[] { new[] { "name", "says" }, new[] { "Finn", "say \"hi\"" } }`, helper takes `string[][] table`
  - Rust: `&[&["name", "says"], &["Finn", "say \"hi\""]]`, helper takes `table: &[&[&str]]`
  - Bash: one `$'…'` argument, a line per row with cells separated by the ASCII unit separator (`party $'name\x1fsays\nFinn\x1fsay "hi"'`); read each line with `IFS=$'\x1f' read -r -a cells <<< "$line"$'\x1f'`, which keeps empty cells (a tab would not: `read` treats it as whitespace). A cell holding `\x1f` cannot be carried, so generation stops with the feature line (`party.feature:5: a table cell holds \x1f (the unit separator), which Bash cannot pass to a helper`) on stderr and exits non-zero.

  In the grids `table[0]` is the headers. A Go, Java or Bash helper that parsed the EDN string must change to take the new value; there is no switch to keep the old string. Python, Ruby, JavaScript, TypeScript and Clojure keep their headers-and-rows maps, unchanged. Also fixed: C# and Rust string arguments now escape quotes, backslashes, newlines and tabs (they escaped none of them).

- **Table steps declare their columns**: `defgiven`/`defwhen`/`defthen` accept `(column name description & options)` declarations after the docstring, with `:required`, `:int` and `:one-of [...]`. `column` returns data and a step accepts vectors of columns, so a shared group is an ordinary `def`. At generation time, before any spec is written, gherclj checks every table given to a declared step (unknown column, missing required column, empty required cell, value outside `:one-of`, non-number in an `:int` column, header with no rows, no table at all), reports every problem with its `file:line` on stderr and exits non-zero. Outline scenarios are checked after substitution and name the Examples row. `:int` is validated, never coerced. Steps that declare nothing behave as before. `gherclj steps` (text, `--edn`, `--json`) and `gherclj match` show the declared columns, and the `steps` keyword filter matches their names. First slice of gherclj-fjdh; `row` tables, `:when`, `doc-string` and the measures come later.
- **Row tables and doc-strings are declared**: a step whose table runs down the side declares `(row name description & options)` per word, with the same options as `column`; a step that takes a doc-string declares `(doc-string description)`. A step declares columns or rows, never both (declaring both, or either with a doc-string, throws when the namespace loads). At generation time gherclj checks a row table (unknown word, word given twice, a line with more or fewer than one value, missing required word, empty required value, value outside `:one-of`, non-number in an `:int` word), and checks that a declared step got the argument it declares: a table step given a doc-string, a doc-string step given a table, or either given nothing fails with the feature line. (A declared column step given a doc-string now reports `takes a table, not a doc-string` at the doc-string's line; it used to report `takes a table` at the step's line.) Outline row tables are checked after substitution, words included. A row table reaches the helper as a map of word to value, values as strings, order not promised: Go `map[string]string{…}`, Java `Map.ofEntries(Map.entry(…), …)`, C# `new Dictionary<string, string> { […] = …, … }`, Rust `&HashMap::from([(…), …])`, Bash one `$'…'` argument with a `word\x1fvalue` line per word, and the map literal in Python, Ruby, JavaScript, TypeScript and Clojure (no line keys). The generated Java, C# and Rust specs import `java.util.Map`, `System.Collections.Generic` and `std::collections::HashMap` when a feature uses one. `gherclj steps` (text, `--edn`, `--json`) and `gherclj match` show `rows` and `doc-string`, and the `steps` keyword filter matches row words. The parser now records a doc-string's feature line (`:doc-string-line`), and keeps a table's cells as written under `:raw-cells` when dropping comment columns or fitting rows to the header's width changed them. Second slice of gherclj-fjdh, part 1 (gherclj-crfw).
- **Fixed: Python string arguments escape backslashes, single quotes and newlines.** The escapes were written as regex replacements that turned them into no-ops, so `Finn's` or `C:\door` in a step argument or table cell generated invalid or wrong Python.
- **Comment columns are dropped, in every table**: a step-table column whose header starts with `#` (`#why`, `#note`) is removed by the parser, so no helper sees it, in any framework. This applies to every table, including those of steps that declare nothing: a project whose real column header starts with `#` (for example `#id`) loses that column and should rename the header. A helper that reads columns by position sees the later columns move left. Dropped columns also no longer appear in a table's `:headers` and `:rows` in the EDN IR, or in the provenance comments of generated specs; the cells as written are kept under `:raw-cells` (see row tables).
- **Fixed: running gherclj in-process no longer leaves the assertion framework switched.** `run-specs` for speclj and clojure.test now sets the framework only for the length of the run. Before, a run started from inside another run (for example from a step) switched the caller's `g/should…` assertions to the inner framework for good, so later assertions could go uncounted and their failures unreported. Also, a clojure.test assertion that fails outside a clojure.test run now throws with its message instead of only printing it.

## v1.6.0

- **Test runners write straight to the terminal**: the bash, xunit, go, junit5, JavaScript and TypeScript node-test, pytest, rspec and rust runners start their test runner through `gherclj.framework/run-process!`, which inherits gherclj's stdin, stdout and stderr. Previously `clojure.java.shell/sh` captured the output and printed it only after the runner exited. Results now stream as the runner produces them, and runners that color at a terminal (node, pytest, go, …) now do. When gherclj's own output is piped (CI, agents), the runner sees the pipe and stays plain. The exception thrown on failure keeps its message and `:exit` (and `:file`), but no longer carries `:stderr`, which went to the terminal.

## v1.5.0

- **Outline placeholders reach data tables and doc strings**: `expand-outline` substitutes `<placeholder>` in a step's data table (headers and row cells) and doc-string, not only in its `:text`. Previously a table cell such as `| stop-reason | <expected> |` compared against the literal `<expected>`, and a step definition could not fix it downstream because the expanded scenario carries no example row. Outline *titles* still keep their placeholders (unchanged). Covered by `features/parsing/scenario_outline.feature`.
- **Stale generated specs are swept**: `pipeline/run!` deletes generated files belonging to the run's framework that no parsed feature accounts for. Runners execute whatever sits in `:output-dir`, and `emit-spec-for-ir!` only deleted a file while regenerating that same IR — so a deleted `.feature` kept failing the suite forever and a renamed one ran under both names. Positional selectors stay safe: `run!` always parses every feature and only filters scenarios within each IR. Other frameworks' output in the same tree (`_spec.clj` beside `_test.clj`) is left alone.

## v1.4.0

- **Gherkin `Rule:` with nested `Background:`**: parse `Rule` blocks (name, optional description, tags, nested `Background`, scenarios/outlines). Scenarios under a rule carry `:rule`, `:rule-line`, and `:rule-background` in the IR. Generators apply feature-level Background then rule Background (Cucumber order). Top-level scenarios without a rule are unchanged. Covered by `features/parsing/rule.feature`.
- **Runtime failure provenance**: parser records 1-based `:line` on scenarios and steps; tables gain `:header-line` and `:row-lines` (row vectors unchanged). Generated specs emit language-aware provenance comments (`feature:line` + step text, including table rows). Clojure targets wrap each step in `g/with-step*` so assertion failures name the Gherkin step and source location.
- **Table failure helpers**: `g/should-table=` compares cell-by-cell with row index, column header, and feature line in the message; `g/each-row` binds table row context so plain `g/should*` failures name the row. Dynamic step and table context compose.
- **Assertion kit**: `g/should-include` / `g/should-not-include` (substring or membership) and form-aware `g/should` / `g/should-not` macros that capture the expression in failure messages (speclj and clojure.test adapters).
- **Dogfood**: `features/failure_provenance.feature` exercises parse line numbers, generated annotations, and runtime failure messages through gherclj itself.
- **CI**: GitHub Actions workflow runs `bb test-all` (all 6 bb/clj × framework combinations) on push and pull requests.
- **Issue tracking**: migrated from beads to beans (markdown issues under `.beans/`).

## v1.3.0

- **`**` cross-segment matching in `-s` namespace globs**: glob patterns now support `**` to cross segment boundaries, following the conventional zero-or-more semantics from bash globstar / gitignore / Java NIO `PathMatcher` (separators around `**` collapse). `isaac.**.acp-steps` matches `isaac.acp-steps`, `isaac.x.acp-steps`, and `isaac.x.y.acp-steps`. `**.acp-steps` matches `acp-steps` through any depth of prefix; `isaac.**` matches `isaac` and every namespace below it. Bare `**` and `**` mid-segment (e.g. `isaac.**-steps`) match one or more characters including dots. Single-`*` semantics are unchanged: it still matches within a single segment. Replaces the per-depth fan-out (`-s isaac.*-steps -s isaac.*.*-steps -s isaac.*.*.*-steps …`) with a single suffix glob.

## v1.2.0

- **Repeatable `-f / --features-dir` with glob support**: pass `-f` more than once, or use a glob like `-f 'modules/*/features'`, to compose feature suites from a base directory plus per-module roots. Globs expand at config-resolve time (sorted lexicographically); patterns matching no directories fail fast with the offending pattern. When more than one root contributes, each IR's `:source` is qualified with its root path so cross-root collisions never overwrite generated output. Single-root behavior is unchanged — bare `:source` is preserved.
- **Selector resolution across multiple roots**: positional `file[:line]` selectors try each `-f` root. Bare selectors must match exactly one root; ambiguous matches error with the candidate list and a "Qualify with the root path" hint. Selectors starting with a known root prefix are honored as-given.
- **BREAKING**: `:features-dir` (singular) config key is removed. Configs must use `:features-dirs` (a list of strings). Existing files with `:features-dir` fail with a targeted message: `:features-dir is no longer supported; use :features-dirs (a list)`.
- **Per-scenario state isolation via dynamic binding**: `gherclj.core/*state*` is now a `^:dynamic` var (was a private atom). Each generated scenario binds its own atom, unblocking parallel scenario execution when speclj/clojure.test runners support it. Sequential behavior is unchanged. Public `g/get`, `g/assoc!`, `g/swap!`, etc. APIs are unchanged.
- **BREAKING (generator output)**: generated speclj specs now use `(around [it] (binding [g/*state* (atom @g/*state*)] ...))` instead of `(before-all)`/`(before)`/`(after)`/`(after-all)`. Generated clojure.test specs use `use-fixtures :once`/`:each` with corresponding `binding` wrappers. Two-level binding (feature outer, scenario inner with snapshot copy) preserves `before-feature` seed semantics — every scenario starts with the feature's seed state, and per-scenario writes don't leak back. Generated specs regenerate every run, so committed-stale-spec divergence is cosmetic only.
- **`:_framework` moved out of state into a separate `*framework*` dynvar.** Assertion dispatch reads `g/*framework*` directly. `g/reset!` now simply clears the current scenario binding (no preserved keys).
- **Skill in-tree**: the gherclj agent skill (`SKILL.md`) lives at the project root instead of in agent-lib, so prose and API change in the same PR. The skill has been generalized for downstream consumers (workflow-agnostic; no beads-specific terminology) and gained a "Parallel-safe Helpers" section documenting the helper-side discipline that parallel execution requires (per-scenario temp dirs, ephemeral ports, per-thread DB connections, no JVM-global mutation).

## v1.1.1

- **Revert type-aware classification** (introduced in v1.1.0). Step matching is type-blind, matching Cucumber/SpecFlow/Cucumber.js semantics. The Gherkin keyword on a step (`Given`/`When`/`Then`/`And`/`But`) is narrative — only the regex/template participates in matching. Two stepdefs registered with the same phrase but different types are ambiguous, as they should be.
- **Fixes silent-pending regressions in v1.1.0** for scenarios that mix keywords (e.g. a `defwhen "X"` used under `Given X` in a feature), scenarios starting with `When`/`Then` when only a `defgiven` was registered, and scenarios beginning with `And`/`But`. All now classify normally.
- **`gherclj.core/classify-step` signature** reverts to `(classify-step steps text)` from `(classify-step steps type text)`. Internal API; direct callers (uncommon) need to drop the type arg.
- **`gherclj match` simplified**: no `:requested-type` field in input or output. Schema is `{phrase, match-status, matches}`. The `:type` field on each match entry remains as registration-intent metadata.
- The `defgiven`/`defwhen`/`defthen` macros stay distinct (Cucumber convention) and the `:type` field stays in the registry and in `--json`/`--edn` output as intent metadata. They no longer drive matching.

## v1.1.0

- **`gherclj match "<phrase>"` subcommand**: classify a step phrase against the registered step set; reports matched/no-match/ambiguous with source location, helper-ref, docstring, and args paired with binding name + type + value. Leading `Given`/`When`/`Then` narrows by type; `And`/`But`/no-keyword spans all three with per-type grouping. `--json`/`--edn` supported
- **`gherclj ambiguity` subcommand**: walks feature files and reports any step phrase that matches more than one registered step — the same detection as the runtime ambiguous-match error, but as a structured pre-flight report. Per-occurrence; respects `-t` tag filters; `--json`/`--edn` supported
- **`--json` and `--edn` output for `gherclj steps` and `gherclj unused`**: pretty-printed, kebab-case in both formats, mutually exclusive. Existing filters (`--given`/`--when`/`--then`, positional keyword, `-t`) compose with the structured output
- **BREAKING**: `gherclj.core/classify-step` signature changed from `(classify-step steps text)` to `(classify-step steps type text)`. Two stepdefs registered with the same phrase but different types (`defgiven "logged in"` and `defwhen "logged in"`) now coexist without falsely throwing ambiguous; same-type duplicates still throw. Practical impact is small — `classify-step` is an internal API the generator calls; direct callers need to thread the type through
- **`--color` CLI flag removed**: redundant — color is on by default; `--no-color` disables it. Scripts passing the explicit `--color` flag will need to drop it

## v1.0.0

- **BREAKING**: framework keywords are now namespaced — `:speclj` → `:clojure/speclj`, `:rspec` → `:ruby/rspec`, etc. Validation rejects the old un-namespaced forms
- **BREAKING**: `pipeline/run!` no longer persists `target/gherclj/edn/*.edn` by default. Pass `:ir-edn true` (or `--ir-edn` on the CLI) to opt back in. `parse!` and `generate!` are unchanged — they remain the explicit two-stage entry points and continue to read/write EDN
- **BREAKING**: step bodies are constrained to a single helper-ref. `defgiven`/`defwhen`/`defthen` accept `(template helper-ref [docstring])` only — no body, no arg vector. The macro builds the helper call mechanically from matched template args
- **Framework adapters**: `bash/testing`, `csharp/xunit`, `java/junit5`, `javascript/node-test`, `python/pytest`, `rust/rustc-test`, `typescript/node-test` (joining the existing `clojure/speclj`, `clojure/test`, `go/testing`, `ruby/rspec`)
- **Multi-language space-airlock examples**: shared feature suite under `examples/space-airlock/features/` exercises native implementations in 11 languages, each producing idiomatic test code via the language's native runner with no gherclj runtime in production code
- **`helper!` macro**: declares per-step-namespace module imports. The active framework adapter interprets the value (Clojure symbol → `require`; Ruby path string → `require`; Go `"alias path"` string → import; Java FQN string → `import`)
- **Per-framework scenario setup hooks**: `gotest/scenario-setup!`, `junit5/scenario-setup!`, `rspec/describe-setup!` inject a setup line at the top of every generated scenario closure
- **`--ir-edn` CLI flag** and matching `:ir-edn` config key

## v0.9.0

- **Step docstrings**: `defgiven`, `defwhen`, and `defthen` accept an optional docstring between the template and arg vector; stored in the step registry alongside source file and line
- **`gherclj steps` subcommand**: lists all registered step definitions grouped by Given/When/Then, with phrase, source location, and docstring; supports `--given`/`--when`/`--then` type filters (additive), keyword positional filter, and `--no-color`; colorized by default
- **`gherclj unused` subcommand**: detects registered step definitions never referenced in any feature file; respects `-t` tag filters and reports exactly how many scenarios were scanned
- Step definitions moved from `src/` to `spec/` (gherclj's own feature test infrastructure)
- Reference step implementations in `gherclj.sample.app-steps` and `gherclj.sample.dragon-steps`

## v0.8.0

- Bare `.feature` paths on the CLI run every scenario in the file, and may be mixed with `file:line` selectors in one invocation
- Usage banner shows the current gherclj version, read from `resources/gherclj/VERSION`
- Usage text now documents feature targets (`file`, `file:line`) and shows defaults for `--features-dir`, `--edn-dir`, `--output-dir`, `--test-framework`
- Speclj bumped to 3.13.0

## v0.7.1

- `bb spec` and `bb features` no longer print `clojure.test` reporter noise during normal runs
- Scenario location selection ignores scenario-like lines that appear inside doc-strings

## v0.7.0

- Scenario location selection via `file:line` selectors, including multiple selectors in one invocation
- Step namespace globs now resolve from classpath roots, so globbed step discovery can find namespaces under `spec/`
- Grouped generated-file assertions in pipeline acceptance specs using `"{path}" should exist and:`
- `wip` is now treated like any other tag; default `~wip` behavior moved into the project tasks and aliases

## v0.6.1

- `gherclj.lifecycle` extracted into its own namespace; framework adapters call it directly
- `compile-template` refactored from `loop/recur` to `reduce` over literal/capture pairs
- Feature step namespaces excluded from coverage report (they are tests, not code under test)
- Test coverage improvements across clojure-test, pipeline, speclj, and template namespaces

## v0.6.0

- Lifecycle hooks for generated runs, features, and scenarios: `before-all`, `before-feature`, `before-scenario`, `after-scenario`, `after-feature`, `after-all`
- Tag-filtered generation skips empty Speclj files and removes stale generated specs when no scenarios survive filtering
- Speclj passthrough options now append to the default generated-spec runner args instead of replacing them
- Background-only step namespaces are included in generated requires
- `bb features-slow` task for running `@slow` feature specs with Speclj documentation output and profiling

## v0.5.0

- `@wip` tag always excluded unless explicitly included via `-t wip`
- Persists when other exclude tags are used (e.g. `-t ~slow` still excludes wip)
- Tag filtering documented in README
- Release process documented in AGENTS.md

## v0.4.0

- **Breaking**: `-t` is now tag filter, `-T` is test framework
- Tag CLI flag: `-t smoke` to include, `-t ~slow` to exclude (repeatable)
- `@smoke` and `@slow` tags on feature scenarios
- `bb gherclj` task for direct CLI access with passthrough args
- CLI help header with pronunciation and copyright
- LICENSE file (MIT)

## v0.3.0

- Recursive feature discovery — parser finds `.feature` files in subdirectories
- Generated specs preserve directory structure with matching namespaces
- Organized feature files into screaming architecture (parsing/, generation/, steps/, pipeline/)

## v0.2.0

- Framework passthrough options via `--` CLI separator and `:framework-opts` config key
- `bb feature-docs` task for speclj documentation reporter
- Removed redundant `context` wrapper from speclj generated code
- AI Agent Skills section in README

## v0.1.0

Initial release.

- **Pipeline**: `.feature` files → EDN IR → generated test specs
- **Step macros**: `defgiven`, `defwhen`, `defthen` with template pattern matching
- **Template types**: `{name}` (word), `{name:string}` (greedy), `{name:int}`, `{name:float}`
- **Raw regex**: escape hatch for complex step patterns
- **Frameworks**: `:clojure/speclj` and `:clojure/test` output formats with `run-specs` multimethod
- **State management**: `g/assoc!`, `g/get`, `g/swap!`, `g/update!`, `g/reset!` and friends in `gherclj.core`
- **Assertions**: framework-agnostic `g/should=`, `g/should`, etc. dispatched to active framework
- **Config**: `gherclj.edn` file with schema validation and defaults via c3kit/apron
- **CLI**: `gherclj.main/-main` with `-f`, `-e`, `-o`, `-s`, `-t`, `-v`, `-h` flags
- **Step discovery**: glob patterns in `:step-namespaces` (e.g. `"myapp.features.steps.*"`)
- **Tags**: parsed into IR, include/exclude filtering, `@wip` convention
- **Scenario Outline**: expanded to concrete scenarios at parse time
- **Doc-strings**: parsed as step arguments, similar to tables
- **Background**: steps injected into every scenario
- **Error reporting**: malformed features and ambiguous step matches
- **Babashka**: runs natively in bb, `.cljc` reader conditionals for platform-specific code
- **Mutation testing**: integrated via clj-mutate
