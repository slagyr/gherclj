---
name: gherclj
description: Use this skill when implementing gherclj feature steps, working on tasks that reference .feature files, or writing defgiven/defwhen/defthen definitions and their helpers. Ensures step definitions follow gherclj conventions — especially that defthen helpers assert results.
---

# gherclj Step Implementation

## When This Skill Applies

Use this skill whenever you are implementing step definitions for `.feature` files in a gherclj project. This includes any task that references a feature file or involves writing `defgiven`, `defwhen`, or `defthen` steps and their helper functions.

## Getting Started

If gherclj is not yet wired into the project, do this once:

1. **Add the dependency.** See the project README for the current `:git/tag` and `:git/sha`:

   ```clojure
   {:deps {io.github.slagyr/gherclj {:git/tag "vX.Y.Z" :git/sha "..."}}}
   ```

2. **Wire a babashka task** (or the equivalent runner alias for `deps.edn`/`project.clj`):

   ```clojure
   ;; bb.edn
   {:deps  {io.github.slagyr/gherclj {:git/tag "vX.Y.Z" :git/sha "..."}}
    :tasks
    {gherclj {:doc      "Run gherclj feature specs"
              :requires ([gherclj.main :as main])
              :task     (apply main/-main "-s" "myapp.features.steps.*"
                                          "-F" "clojure/speclj"
                                          *command-line-args*)}}}
   ```

   Forward `*command-line-args*` so callers can pass tag filters, `file:line` selectors, and other flags through.

   **`-s` glob semantics.** `*` matches within a single namespace segment (no dots crossed); `**` crosses segment boundaries (bash globstar / gitignore / Java NIO `PathMatcher`). Separators around `**` collapse, so `myapp.**.steps` matches `myapp.steps`, `myapp.auth.steps`, and `myapp.auth.admin.steps`. Use `**.steps` to match `steps` under any prefix, or `myapp.**` to match `myapp` and every namespace below it. Prefer a single `**` pattern over the old per-depth fan-out (`-s myapp.*.steps -s myapp.*.*.steps …`).

3. **Lay out features and steps.** Feature files live under `features/` at the project root (override with `-f` or `:features-dirs` in `gherclj.edn`). Step routing and helpers live under your spec tree:

   ```
   myapp/
     features/
       authentication.feature
     spec/myapp/features/
       steps/auth.clj    — phrase → helper routing
       helpers/auth.clj  — actual test logic
     src/...
   ```

4. **Run the suite** with `bb gherclj`. The runner invokes `gherclj.main`, which parses every `.feature` file under `:features-dirs`, generates spec files under `target/gherclj/generated/`, and executes them via the configured test framework.

Run `bb gherclj --help` to see all CLI flags and subcommands (`steps`, `match`, `unused`, `ambiguity`). The README has the full reference: configuration keys, supported frameworks, tag filtering, and `file:line` scenario selectors.

## Feature Contract Integrity

Approved `.feature` files are behavioral contracts.

- Do NOT semantically weaken, reinterpret, or rewrite approved scenarios without user approval.
- Clarifying wording changes are fine only when they preserve the approved behavior exactly.
- If implementation and approved feature text diverge, stop and raise the mismatch instead of changing the scenario to fit partial implementation.

## Step Definitions Must Exercise Real Behavior

Helper functions should test real product behavior through real code paths where feasible.

- Prefer calling production entry points, public APIs, application services, or other real seams the product already exposes.
- If a scenario needs a seam, prefer a real public seam or an explicitly approved test hook.
- Do not move product logic into helper functions just because the implementation is missing.

## Forbidden Acceptance-Test Shortcuts

- Do NOT inject unimplemented product behavior directly in helper functions just to make scenarios pass.
- Do NOT add acceptance-test-only shims that simulate promised behavior the product does not actually implement.
- Passing feature scenarios must reflect actual implemented behavior, not test-only shortcuts.
- A task is not complete if the feature passes only because the helpers fake missing behavior.

## Architecture: Steps and Helpers

Step definitions are pure routing — a phrase mapped to a helper function reference. All logic lives in a separate helpers namespace.

```
spec/<app>/features/steps/<feature>.clj   — phrase → helper routing
spec/<app>/features/helpers/<feature>.clj — actual test logic
```

### Steps file — pure routing

Use `helper!` to declare the helper namespace, then route each phrase to its helper function:

```clojure
(ns myapp.features.steps.auth
  (:require [gherclj.core :refer [defgiven defwhen defthen helper!]]
            [myapp.features.helpers.auth]))

(helper! myapp.features.helpers.auth)

(defgiven "a user {name:string} with role {role:string}" auth/create-user!)
(defwhen  "the user logs in"                              auth/user-logs-in!)
(defthen  "the response status should be {status:int}"   auth/response-status)
```

### Helpers file — logic and assertions

```clojure
(ns myapp.features.helpers.auth
  (:require [gherclj.core :as g]
            [myapp.auth :as app]))

(defn create-user! [name role]
  (g/assoc! :user {:name name :role role}))

(defn user-logs-in! []
  (let [{:keys [role]} (g/get :user)]
    (g/assoc! :response (app/authenticate role))))

(defn response-status [expected]
  (g/should= expected (g/get-in [:response :status])))
```

## Step Types and Their Responsibilities

### defgiven — Set up preconditions

Given helpers mutate state to establish preconditions. No assertions needed.

### defwhen — Perform actions

When helpers perform the action under test. No assertions needed.

### defthen — Assert results

Then helpers MUST assert. A `defthen` helper that returns a value without asserting is a bug — it produces 0 assertions and silently passes.

If your project uses a single framework, you can use its native assertions directly (e.g., speclj's `should=`). Use `g/should=` when helpers need to be framework-agnostic — for example, when the project runs tests under both speclj and clojure.test.

```clojure
;; WRONG — no assertion, silently passes
(defn response-status [expected]
  (g/get-in [:response :status]))

;; RIGHT — asserts the expected value
(defn response-status [expected]
  (g/should= expected (g/get-in [:response :status])))
```

## Common Assertion Patterns

```clojure
;; Exact match
(g/should= expected (g/get :key))

;; Truthiness (failure message includes the form)
(g/should (g/get :key))
(g/should-not (g/get :key))

;; Nil check
(g/should-be-nil (g/get :key))
(g/should-not-be-nil (g/get :key))

;; Substring / membership — prefer over (should (str/includes? …))
(g/should-include "Feature" error-message)
(g/should-not-include "traceback" output)

;; Collection equality
(g/should= expected-vec (g/get :items))
```

## State Management

Helpers use `gherclj.core` for state, aliased as `g`:

- `g/assoc!`, `g/assoc-in!` — set state
- `g/get`, `g/get-in` — read state
- `g/update!`, `g/update-in!` — modify state
- `g/swap!` — arbitrary state transformation
- `g/dissoc!` — remove state
- `g/reset!` — called automatically before each scenario

## Parallel-safe Helpers

gherclj can isolate `gherclj.core/*state*` per scenario, but parallel execution
is only safe when helper code also avoids shared external resources.

- Use a fresh temp directory per scenario instead of a singleton temp path
- Use ephemeral ports instead of fixed ports
- Use per-thread or per-scenario DB connections instead of singletons
- Avoid mutating JVM-global process state such as system properties; inject config instead
- Treat files, sockets, and other shared handles as scenario-local resources unless they are explicitly synchronized

## Running Features and Scenarios

You can run a whole feature file by passing its path, or run a specific scenario by passing a `file:line` selector as a positional argument. A selector matches the scenario whose declaration contains the given line.

```bash
gherclj features/adventure/dragon_cave.feature

# Run one scenario from a feature
gherclj features/adventure/dragon_cave.feature:42

# Mix full-feature and single-scenario targets
gherclj features/adventure/dragon_cave.feature \
        features/adventure/moon_castle.feature:73
```

Feature paths and location selectors combine with normal options like `-f`, `-e`, `-o`, and tag filters.

## Asynchronous Helpers (JavaScript and TypeScript)

With `:javascript/node-test` or `:typescript/node-test`, a helper may be `async` or return a promise. The generated scenario awaits every step in order through `ghercljStep`, so a Then sees everything the steps before it did. A rejection fails the scenario at that step, and the report names the step and its feature line. Synchronous helpers need no change.

- Return the promise, or `await` it inside an `async` helper. A promise started and dropped (fire and forget) is not awaited by anyone, and its failure is lost.
- Pass a runner timeout so a hung step cannot hang the run: `gherclj -F javascript/node-test -- --test-timeout=5000`. node:test has none by default. A bb task that forwards `*command-line-args*` passes `--` through as is, but `bb -m gherclj.main` takes the first `--` for itself, so write `-- -- --test-timeout=5000` there.
- A failed step arrives as a plain `Error` naming the step and its feature line, with the original error (an assertion's `actual`/`expected`, its `code`) under `error.cause`.
- Keep `target/gherclj/generated` out of lint. `@typescript-eslint/await-thenable` flags the `await` on synchronous helpers. If you type-check the generated specs, use `lib` es2022 or later; `ghercljStep` uses `Error`'s `cause` option.

## Reuse Before Inventing

Before drafting a new `defgiven`/`defwhen`/`defthen`, run `gherclj steps`
to see every registered step's phrase, docstring, and source location
grouped by Given/When/Then. This is the authoritative list — reuse before
inventing.

A new step-def is a real cost — one more thing to maintain, learn,
and grep for. Each scope that grows its own step-defs is a place
where future scenarios won't benefit from shared tooling. Start by
reusing, even if the existing step needs a small extension.

Common patterns that often already exist in mature projects:

- HTTP assertions → `the last outbound HTTP request matches:` and
  `an outbound HTTP request to "<url>" matches:` with k-v tables
- File/data inspection → `the EDN file "<relpath>" contains:` with
  path/value rows
- File existence → `a file "<name>" exists with content "<X>"` plus
  the negative variant for "does not exist"
- Tool invocation → `the tool "<name>" is called with:` + `the tool
  result lines match:` / `contains ...`
- Session state → `session "<name>" has transcript matching:`

If you're adding a new Given step phrase, run `gherclj match "<phrase>"`
(or grep the step files) first to avoid ambiguous match errors: every
namespace matched by `-s` contributes its steps, and a phrase that matches
two of them fails generation with the feature line.

## Docstrings on Step Defs

A step may carry a docstring after its helper:

```clojure
(defgiven "the following users exist:" users/setup-crew
  "Sets :users atom (test only — does NOT write disk).")
```

Add a docstring whenever the phrase alone doesn't convey the contract:

- side-effect surface (disk vs atom)
- sync/async behavior (polling, timeouts)
- state-slot being read/written
- gotchas (overwrites, bypasses production loader)

Skip docstrings on trivial matchers (`the exit code is N`) — the phrase is
the contract. Docstrings surface in `gherclj steps` output (wrapped at 80
characters), so they're the first thing the next agent reads.

## Table Steps Declare Their Columns, Rows or Doc-string

When a step takes a table, declare its words after the docstring, one
`column` per word, instead of describing them in prose or validating
headers in the helper:

```clojure
(ns myapp.features.steps.battle
  (:require [gherclj.core :refer [defwhen column helper!]]
            [myapp.features.helpers.battle]))

(defwhen "{who} acts:" battle/acts
  "What a hero does on their turn, one row per thing done."
  (column "does" "what is done" :required :one-of ["moves" "attacks" "dodges"])
  (column "to"   "a target or a square")
  (column "roll" "the die to load" :int))
```

- A line is a name, a description for the catalog, then any of
  `:required`, `:int`, `:one-of [...]`. Nothing else: anything cleverer
  stays in the helper.
- `:int` is checked, never coerced. The helper still receives strings.
- `:one-of` takes any collection of strings (a set shows sorted); a value
  listed twice throws, so combine lists with `distinct`. `:int` with
  `:one-of` means a whole number or one of those words (`:int :one-of
  ["none"]` for "a number or none"); a numeral in that `:one-of` throws,
  since `:int` already allows it.
- Declaration mistakes (a missing or blank description, an empty or
  non-string `:one-of`, a column declared twice) throw when the namespace
  loads.
- Words shared by several steps go in an ordinary `def` holding a vector
  of columns; pass the var where a column would go.
- gherclj checks every table given to a declared step at generation time
  and fails the run with `file:line` for each problem: unknown column, a
  column given twice, missing required column or empty required cell, a
  value outside `:one-of`, a non-number in an `:int` column, a header with
  no rows, or no table at all. Don't re-check headers in the helper. A
  step that matches more than one definition fails the run the same way.
- Columns whose header starts with `#` are comments for the reader;
  gherclj drops them before any helper sees the table, so a helper that
  reads columns by position sees the later ones shift left.
- What a column-table helper receives depends on the framework: Clojure,
  Python, Ruby, JavaScript and TypeScript get a `{headers, rows}` map; Go
  `[][]string`, Java `String[][]`, C# `string[][]` and Rust `&[&[&str]]`
  get a grid with the headers as row 0; Bash gets one argument, a line per
  row with cells separated by `\x1f` (read each line with
  `IFS=$'\x1f' read -r -a cells <<< "$line"$'\x1f'`). Cells are always
  strings.
- `gherclj steps`, `--edn`/`--json` and `gherclj match` show the
  declared columns, values on their own line (`one of: a | b`, `whole
  number`, or `whole number, or one of: none`); `gherclj steps <word>`
  finds steps by phrase, docstring or column name (not by descriptions or
  values).

A table whose words run down the side (a word and its value on each line,
no header) declares one `row` per word instead, with the same options. The
helper receives a map of word to value (Go `map[string]string`, Java
`Map<String, String>`, C# `Dictionary<string, string>`, Rust
`&HashMap<&str, &str>`, Bash `word\x1fvalue` lines, the dynamic
languages' own map). Order is not promised; use columns when order matters.

```clojure
(defgiven "a game at the door:" door/game
  "The game the scenario plays."
  (row "heroes"  "who is at the door" :required)
  (row "telling" "how it is told" :one-of ["full" "streamlined" "balanced"])
  (row "scenes"  "how long it runs" :int))

(defwhen "{who} says:" party/says
  "A hero speaks."
  (doc-string "the hero's words"))
```

- A step declares columns, rows or a doc-string, never two of them;
  declaring two throws when the namespace loads.
- Row tables fail generation on an unknown word, a word given twice, a
  line with more or fewer than one value, and the same `:required`,
  `:int` and `:one-of` problems as columns.
- `(doc-string "…")` says the step takes a doc-string and gives the
  catalog its description. A declared step given the argument it does not
  declare (a table instead of a doc-string, or none at all) fails
  generation with the feature line. A step that declares nothing is not
  checked.

**Table or longer phrase?** A detail that modifies an action fits the
phrase (`When Finn attacks Grik with a longsword`). A record with several
fields, or a list of such records, fits a table with declared columns;
one record of settings fits a table with declared rows.
Before adding a new one-off sentence, check whether an existing table
step already takes the words you need.

## Discovering and Auditing Steps

```bash
# List all registered steps organized by Given/When/Then, with phrase, source location, and docstring
gherclj steps

# Check whether a phrase matches a registered step (reports match/no-match/ambiguous, with arg bindings)
gherclj match "the user logs in"

# Detect phrases in feature files that match multiple registered steps
gherclj ambiguity

# Find steps unused by any feature file (respects tag filters)
gherclj unused
```

Use `gherclj steps` to understand what steps already exist before writing new ones. Use `gherclj match` to verify a phrase routes to the intended step. Use `gherclj ambiguity` as a pre-flight check before running. Use `gherclj unused` during cleanup to find dead step definitions.

All four subcommands support `--json` and `--edn` for structured output.

## Verification

After implementing steps, always run the feature specs and verify:

1. **Assertion count > 0** — If you see `0 assertions`, your `defthen` helpers are not asserting
2. **No unexpected pending** — Pending scenarios mean step text isn't matching registered steps
3. **Real behavior is exercised** — Scenarios pass because the product implements the behavior, not because helpers simulated it
4. **Run:** the project's feature-suite task (e.g. `bb gherclj`, `clj -M:features`, `lein test`)

```
# Good — assertions present
40 examples, 0 failures, 68 assertions, 5 pending

# Bad — no assertions means defthen helpers aren't asserting
40 examples, 0 failures, 0 assertions, 5 pending
```

## Definition of Done

A feature implementation task is NOT complete until:

1. **Step definition file exists** — `spec/<app>/features/steps/<feature>.clj`
2. **Helper file exists** — `spec/<app>/features/helpers/<feature>.clj`
3. **All scenarios run** — Remove the `@wip` tag from the feature file
4. **No pending scenarios** — Every scenario's step text matches a registered step
5. **Assertions > 0** — Every `defthen` helper asserts
6. **No fake behavior in helpers** — Helpers are not simulating missing product behavior
7. **All pass** — The feature-suite command shows 0 failures

If the project tracks work in a task/issue tracker (beads, Linear, Jira, GitHub issues, etc.), do NOT mark the task complete if the feature file still has `@wip`, if scenarios are pending, or if the feature only passes because the helpers fake missing behavior.
