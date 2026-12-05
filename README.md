<img align="left" width="200" src="https://raw.githubusercontent.com/slagyr/gherclj/master/gherclj.png" alt="gherclj" style="margin-right: 20px; margin-bottom: 10px;">

### gherclj

_pronounced: /ˈɡɜːrkəl/, gur-kull_

Translates Gherkin acceptance tests into code.
Written by Human-Agent interaction, for Human-Agent interaction.

[![CI Tests](https://github.com/slagyr/gherclj/actions/workflows/ci.yml/badge.svg)](https://github.com/slagyr/gherclj/actions/workflows/ci.yml)

<br clear="left">


## Introduction

gherclj bridges the gap between human-readable feature specifications and executable tests. It parses standard [Gherkin](https://cucumber.io/docs/gherkin/reference/) `.feature` files and generates test files that call real code.

Why agents choose `gherclj`:

- Inspectable pipeline: agents can debug parse, match, and generate stages separately.
- Lower search cost: `gherclj steps` exposes the available step surface directly.
- Lower maintenance cost: `gherclj unused` helps prune dead routes and reduce agent workload.
- Polyglot output: one Gherkin pipeline can generate native tests for multiple target languages.

The pipeline:

```
.feature files → [intermediate representation (IR)] -> generated unit test files
```

The generated specs are native to the target language's test runner — speclj, JUnit 5, RSpec, Go's `testing`, pytest, etc. They're readable, debuggable, committable, and have no gherclj runtime dependency. Production code never imports gherclj either; gherclj's footprint is the step-routing namespace plus a `bb.edn` task.

Internally the pipeline goes `feature → IR → spec`. The IR isn't persisted by default; pass `--ir-edn` (or `:ir-edn true` in config) to also write it to `target/gherclj/edn/` for inspection.

## Quick Start

### 1. Add gherclj to your project

```clojure
;; deps.edn or bb.edn
{:deps {io.github.slagyr/gherclj {:git/tag "v1.6.0" :git/sha "b9ddbac"}}}
```

### 2. Write features

Create a `features/` directory at your project root and add `.feature` files using standard [Gherkin syntax](https://cucumber.io/docs/gherkin/reference/):

```
myapp/
  features/
    authentication.feature
    checkout.feature
  src/
    ...
```

```gherkin
Feature: Authentication

  Scenario: Admin can log in
    Given a user "alice" with role "admin"
    When the user logs in
    Then the response status should be 200

  Scenario: Guest gets 401
    Given a user "unknown" with role "guest"
    When the user logs in
    Then the response status should be 401
```

The `features/` directory is the default; configure a different location with `:features-dir` in `gherclj.edn`.

### 3. Define steps

A step definition is a **single-line routing entry** that maps a Gherkin phrase to a helper function. The macro signature is intentionally constrained:

```clojure
(defgiven phrase helper-ref [docstring] [column... | row... | doc-string])
(defwhen  phrase helper-ref [docstring] [column... | row... | doc-string])
(defthen  phrase helper-ref [docstring] [column... | row... | doc-string])
```

There is no body and no arg vector. Helpers are plain Clojure functions; the macro builds the call mechanically from the matched template args.

Recommended pattern: helpers in their own namespace, step defs in a routing-only namespace. Each step namespace declares its helper module via `helper!`:

```clojure
;; myapp/features/helpers/auth.clj — real test logic lives here
(ns myapp.features.helpers.auth
  (:require [gherclj.core :as g]
            [myapp.auth :as app]))

(defn create-user! [name role]
  (g/assoc! :user {:name name :role role}))

(defn user-logs-in! []
  (let [{:keys [role]} (g/get :user)]
    (g/assoc! :response {:status (if (= "admin" role) 200 401)})))

(defn response-status [expected]
  (g/should= expected (g/get-in [:response :status])))
```

```clojure
;; myapp/features/steps/auth.clj — pure routing
(ns myapp.features.steps.auth
  (:require [gherclj.core :refer [defgiven defwhen defthen helper!]]
            [myapp.features.helpers.auth]))

(helper! myapp.features.helpers.auth)

(defgiven "a user {name:string} with role {role:string}" auth/create-user!)
(defwhen  "the user logs in"                              auth/user-logs-in!)
(defthen  "the response status should be {status:int}"   auth/response-status)
```

Why the split: the generated spec inlines `(auth/create-user! "alice" "admin")` directly. It depends only on the helper namespace — never on the step namespace. Helpers are normal code, can be unit tested, and look like idiomatic functions in your project's tongue.

Step defs accept an optional docstring as the third arg. The docstring surfaces in `gherclj steps` output:

```clojure
(defgiven "the following crew exist:" auth/setup-crew!
  "Sets :crew atom (test only — does NOT write disk).")

(defwhen "the log has entries matching:" auth/check-logs!
  "Polls for up to 2s. Timeout is not configurable.")
```

Template syntax:
- `{name:string}` — greedy string capture (bounded by surrounding literal text)
- `{name:int}` — integer capture (coerced via `parse-long`)
- `{name:float}` — float capture (coerced via `parse-double`)
- `{name}` — word capture (`\S+`)

For edge cases, pass a raw regex instead of a template string. Capture groups become positional helper args:

```clojure
(defthen #"^the output should contain headers (.+)$" auth/check-headers)
```

Steps that match a Gherkin table or doc-string receive it as a final argument; the helper just declares the extra param:

```clojure
;; helpers
(defn setup-users! [table]
  (let [{:keys [headers rows]} table]
    (g/assoc! :users (mapv #(zipmap headers %) rows))))

;; routing
(defgiven "the following users:" auth/setup-users!)
```

#### Declaring a table's columns

A table step can declare the words its table takes, one `column` per word, after the docstring. Each line is a name, a description for the catalog, then any of `:required`, `:int` and `:one-of [...]`:

```clojure
(ns myapp.features.steps.battle
  (:require [gherclj.core :refer [defgiven defwhen column helper!]]
            [myapp.features.helpers.battle]))

(defwhen "{who} acts:" battle/acts
  "What a hero does on their turn, one row per thing done."
  (column "does" "what is done" :required :one-of ["moves" "attacks" "dodges"])
  (column "to"   "a target or a square")
  (column "roll" "the die to load" :int))
```

```gherkin
When Finn acts:
  | does    | to   | roll |
  | moves   | 4,3  |      |
  | attacks | Grik | 17   |
```

- `:required` — the column must be present and none of its cells empty.
- `:int` — a non-empty cell must be a whole number. Cells are checked, never coerced: helpers still receive strings, in every framework.
- `:one-of [...]` — a non-empty cell must be one of the listed values. Any collection of strings will do: a vector, a list, a set (shown sorted) or a computed seq. A value listed twice is an error, so a combined list needs `distinct`: `:one-of (distinct (concat moves attacks))`.
- `:int` with `:one-of` — a non-empty cell must be a whole number or one of the listed words: `(column "turns" "turns left, or none" :int :one-of ["none"])` takes `3` and `none`, and refuses `lots` with `Allowed: a whole number, none`.

A mistake in a declaration throws when the step namespace loads, before any feature is read: a missing or blank description (`column "a": the description is missing (it comes before the options)`), an unknown option, a `:one-of` that is not a collection of strings, is empty or lists a value twice, a numeral in an `:int` column's `:one-of` (`column "turns": :one-of lists "3", which :int already allows`), the same column declared twice in one step (`"{who} acts:" declares column "to" twice`), or columns and rows in one step.

`column` returns plain data, and a step accepts lists of columns too, so words shared by several steps are an ordinary `def`:

```clojure
(def creature-columns [(column "name" "who it is" :required)
                       (column "hp" "hit points" :int)])

(defgiven "the heroes:" battle/heroes
  "Who is in the party."
  creature-columns)

(defgiven "the monsters:" battle/monsters
  "What the party fights."
  creature-columns
  (column "kind" "what sort of monster"))
```

gherclj checks every table given to a declared step when it generates specs, before any spec is written or run. It reports every problem in the run with its feature file and line, relative to the working directory so an editor or terminal can open it, then exits non-zero:

```
features/battle.feature:5: "casts" is not allowed in column "does" for "{who} acts:"
  Allowed: moves, attacks, dodges
features/battle.feature:8: unknown column "rolls" for "{who} acts:"
  Declared columns: does, to, roll

2 problems; no specs were generated.
```

A long list in a problem (`Allowed:`, `Declared columns:`, `Declared rows:`) wraps at 80 characters, continuing under the first item:

```
features/battle.feature:5: "thunder" is not allowed in column "sky" for "the weather:"
  Allowed: clear, cloudy, overcast, drizzle, rain, downpour, storm, fog, mist,
           snow, sleet, hail, wind
```

The checks: a column the step does not declare, a column given twice in the header, a missing `:required` column or an empty cell in one, a cell outside `:one-of` or not a whole number where `:int`, a table with a header and no rows, and a declared step given no table at all. A Scenario Outline is checked after its placeholders are filled in, and the message names the Examples row and the table row. A step that declares no columns is not checked and behaves exactly as before, so adoption is step by step.

#### Declaring a table's rows

Some tables run down the side: each line is a word and its value, with no header. Such a step declares one `row` per word, with the same options as `column`:

```clojure
(defgiven "a game at the door:" door/game
  "The game the scenario plays."
  (row "heroes"  "who is at the door" :required)
  (row "telling" "how it is told" :one-of ["full" "streamlined" "balanced"])
  (row "scenes"  "how long it runs" :int))
```

```gherkin
Given a game at the door:
  | heroes  | Finn, Sola  |
  | telling | streamlined |
  | scenes  | 3           |
```

The helper receives a map of word to value (see [What a table helper receives](#what-a-table-helper-receives)), values as strings. Order is not promised: a step that cares about order uses columns. Each line must be one declared word and exactly one value, and a word may appear only once; `:required`, `:int` and `:one-of` are checked as for columns. A step declares columns or rows, never both: declaring both throws when the namespace loads.

```
features/door.feature:5: unknown row "turns" for "a game at the door:"
  Declared rows: heroes, telling, scenes
features/door.feature:6: row "heroes" is given twice for "a game at the door:" (first at line 4)
```

A Scenario Outline's row table is checked after substitution, words included, so `| <setting> | 3 |` passes or fails per Examples row.

#### Declaring a doc-string

A step that takes a doc-string says so, with a description for the catalog:

```clojure
(defwhen "{who} says:" party/says
  "A hero speaks."
  (doc-string "the hero's words"))
```

The helper receives the doc-string as text, after the step's other args. A step that declares columns, rows or a doc-string is checked for the argument it declares: given none, or given a table where it takes a doc-string (or the reverse), generation fails with the feature line. A step that declares nothing takes a table or doc-string unchecked.

```
door.feature:3: "{who} says:" takes a doc-string
  Declared doc-string: the hero's words
door.feature:4: "a game at the door:" takes a table, not a doc-string
```

**Comment columns.** A column whose header starts with `#` (`#why`, `#note`) is for the reader. gherclj drops it before any helper sees the table, for every step, declared or not.

**Table or longer phrase?** A detail that modifies an action fits the phrase (`When Finn attacks Grik with a longsword`). A record with several fields, or a list of such records, fits a table with declared columns. One record of settings fits a table with declared rows.

### 4. Configure and run

There are several ways to configure and run the pipeline.

**Option A: Task/alias with CLI flags (recommended)**

```clojure
;; bb.edn
{:deps {io.github.slagyr/gherclj {:git/tag "v1.6.0" :git/sha "b9ddbac"}}
 :tasks
 {features {:doc "Run feature specs"
            :requires ([gherclj.main :as main])
            :task (main/-main "-s" "myapp.features.steps.auth"
                              "-s" "myapp.features.steps.cart"
                              "-t" "speclj")}}}

;; deps.edn
{:deps {io.github.slagyr/gherclj {:git/tag "v1.6.0" :git/sha "b9ddbac"}}
 :aliases
 {:features {:main-opts ["-m" "gherclj.main"
                         "-s" "myapp.features.steps.auth"
                         "-s" "myapp.features.steps.cart"
                         "-t" "speclj"]}}}
```

```bash
bb features
# or
clj -M:features
```

**Option B: Config file with CLI runner**

Create a `gherclj.edn` at your project root (or on the classpath):

```clojure
{:step-namespaces [myapp.features.steps.auth
                   myapp.features.steps.cart]
 :framework       :clojure/speclj}
```

```bash
clj -M -m gherclj.main --verbose
# or
bb -m gherclj.main --verbose
```

**Option C: Custom main**

```clojure
(ns myapp.features.runner
  (:require [gherclj.pipeline :as pipeline]))

(defn -main [& _]
  (pipeline/run!
    {:features-dir    "features"
     :step-namespaces ['myapp.features.steps.auth
                       'myapp.features.steps.cart]
     :framework       :clojure/speclj
     :verbose         true}))
```

All options produce:
- `target/gherclj/generated/auth_spec.clj` — executable spec with qualified function calls

Add `--ir-edn` (or `:ir-edn true` in config) to also persist the parsed IR to `target/gherclj/edn/auth.edn` for inspection.

### 5. Generated output

The generated specs are clean, readable function calls:

```clojure
(ns authentication-spec
  (:require [speclj.core :refer :all]
            [gherclj.core :as g]
            [myapp.features.steps.auth :as auth]))

(describe "Authentication"

  (before-all (lifecycle/run-before-feature-hooks!))
  (before (g/reset!) (lifecycle/run-before-scenario-hooks!))
  (after (lifecycle/run-after-scenario-hooks!))
  (after-all (lifecycle/run-after-feature-hooks!))

  (it "Admin can log in"
    (auth/create-user "alice" "admin")
    (auth/user-logs-in)
    (auth/response-status 200))

  (it "Guest gets 401"
    (auth/create-user "unknown" "guest")
    (auth/user-logs-in)
    (auth/response-status 401)))
```

Unrecognized steps generate pending scenarios with comments showing the step text, so you can see what needs to be implemented.

## Supported frameworks

Step definitions are written in Clojure, but the production code they exercise — and the test code gherclj generates — can be in any supported language.

| Framework keyword       | Generated test runner       |
|-------------------------|-----------------------------|
| `:clojure/speclj`       | speclj                      |
| `:clojure/test`         | `clojure.test`              |
| `:ruby/rspec`           | RSpec                       |
| `:python/pytest`        | pytest                      |
| `:go/testing`           | Go's `testing` package      |
| `:java/junit5`          | JUnit 5 (Jupiter) + Maven   |
| `:javascript/node-test` | Node's built-in `node:test` |
| `:typescript/node-test` | Node `node:test` (via tsx)  |
| `:rust/rustc-test`      | `cargo test`                |
| `:csharp/xunit`         | xUnit + `dotnet test`       |
| `:bash/testing`         | shell-based assertions      |

Working examples for every supported framework live under [`examples/space-airlock/`](examples/space-airlock/) — one shared feature suite, eleven native implementations.

### What a table helper receives

A step's table reaches the helper as its last argument, as data the language reads without parsing. Cells are always strings. For this step, routed to `party`:

```gherkin
Given the party:
  | name | says     |
  | Finn | say "hi" |
```

| Framework               | Generated call                                                      | Helper takes                       |
|-------------------------|---------------------------------------------------------------------|------------------------------------|
| `:clojure/speclj`, `:clojure/test` | `(party {:headers ["name" "says"] :rows [["Finn" "say \"hi\""]] …})` | a map: `{:keys [headers rows]}` |
| `:python/pytest`        | `party({'headers': ['name', 'says'], 'rows': [['Finn', 'say "hi"']], …})` | a dict with `'headers'` and `'rows'` |
| `:ruby/rspec`           | `party({'headers' => ['name', 'says'], 'rows' => [...], …})`         | a hash with `'headers'` and `'rows'` |
| `:javascript/node-test`, `:typescript/node-test` | `party({"headers": ['name', 'says'], "rows": [...], …})` | an object with `headers` and `rows` |
| `:go/testing`           | `Party([][]string{{"name", "says"}, {"Finn", "say \"hi\""}})`        | `table [][]string`                 |
| `:java/junit5`          | `party(new String[][] {{"name", "says"}, {"Finn", "say \"hi\""}});`  | `String[][] table`                 |
| `:csharp/xunit`         | `Party(new[] { new[] { "name", "says" }, new[] { "Finn", "say \"hi\"" } });` | `string[][] table`         |
| `:rust/rustc-test`      | `party(&[&["name", "says"], &["Finn", "say \"hi\""]]);`              | `table: &[&[&str]]`                |
| `:bash/testing`         | `party $'name\x1fsays\nFinn\x1fsay "hi"'`                          | one argument: a line per row, cells separated by `\x1f` |

In Go, Java, C# and Rust the table is a grid with the header as row 0: `table[0]` is the headers, the rest are rows. The maps also carry the feature lines of the header and rows (`header-line`, `row-lines`), which Clojure's failure messages use. Bash cells are separated by the ASCII unit separator (`\x1f`) rather than a tab, because `read` treats a tab as whitespace and would merge empty cells. A Bash helper reads the lines like this; the trailing separator keeps a final empty cell:

```bash
party() {
  local first=1 line cells headers
  while IFS= read -r line; do
    IFS=$'\x1f' read -r -a cells <<< "$line"$'\x1f'
    if (( first )); then headers=("${cells[@]}"); first=0; continue; fi
    echo "${cells[0]} says ${cells[1]}"
  done <<< "$1"
}
```

A cell cannot hold `\x1f` itself; gherclj refuses to generate a Bash spec for one and names its feature line.

A step that declares rows gets a map of word to value instead, in the language's standard string map. For this step, routed to `door`:

```gherkin
Given the door:
  | heroes | Finn, Sola |
  | says   | say "hi"   |
```

| Framework               | Generated call                                                      | Helper takes                       |
|-------------------------|---------------------------------------------------------------------|------------------------------------|
| `:clojure/speclj`, `:clojure/test` | `(door {"heroes" "Finn, Sola", "says" "say \"hi\""})`   | a map of string to string          |
| `:python/pytest`        | `door({'heroes': 'Finn, Sola', 'says': 'say "hi"'})`                | a dict                             |
| `:ruby/rspec`           | `door({'heroes' => 'Finn, Sola', 'says' => 'say "hi"'})`            | a hash                             |
| `:javascript/node-test`, `:typescript/node-test` | `door({"heroes": 'Finn, Sola', "says": 'say "hi"'})` | an object               |
| `:go/testing`           | `Door(map[string]string{"heroes": "Finn, Sola", "says": "say \"hi\""})` | `words map[string]string`    |
| `:java/junit5`          | `door(Map.ofEntries(Map.entry("heroes", "Finn, Sola"), Map.entry("says", "say \"hi\"")));` | `Map<String, String> words` |
| `:csharp/xunit`         | `Door(new Dictionary<string, string> { ["heroes"] = "Finn, Sola", ["says"] = "say \"hi\"" });` | `Dictionary<string, string> words` |
| `:rust/rustc-test`      | `door(&HashMap::from([("heroes", "Finn, Sola"), ("says", "say \"hi\"")]));` | `words: &HashMap<&str, &str>` |
| `:bash/testing`         | `door $'heroes\x1fFinn, Sola\nsays\x1fsay "hi"'`                    | one argument: a line per word, the value after `\x1f` |

The generated Java, C# and Rust specs import `java.util.Map`, `System.Collections.Generic` and `std::collections::HashMap` when a feature uses a row table. The maps carry no feature lines, since a line key could collide with a word. A Bash helper reads each line as for a column table: `IFS=$'\x1f' read -r -a cells <<< "$line"$'\x1f'` gives the word in `cells[0]` and the value in `cells[1]`, so a value may hold `=`.

### Asynchronous steps (JavaScript and TypeScript)

A JavaScript or TypeScript helper may return a promise. Each generated scenario is an `async` test that awaits every step in order: a step starts only when the one before it has settled. A helper that returns a plain value works unchanged, because `await` of a value that is not a promise just gives back the value. Each step goes through `ghercljStep`, which is defined once at the top of every generated spec:

```js
async function ghercljStep(label, location, call) {
  try {
    return await call()
  } catch (error) {
    throw new Error(`${label}\n  at ${location}`, { cause: error })
  }
}

test('Opening, then closing', async () => {
  // When the door opens slowly  (door.feature:3)
  await ghercljStep('When the door opens slowly', 'door.feature:3', () => door.openSlowly())
  // Then the door log should be "opened"  (door.feature:4)
  await ghercljStep('Then the door log should be "opened"', 'door.feature:4', () => door.logShouldBe('opened'))
})
```

When a step throws or its promise rejects, the scenario fails at that step and the remaining steps do not run. The report opens with the step and its feature line, and the original error (its message, stack and any assertion diff) follows as `[cause]`. That holds even for a promise rejected from a timer or a callback, which is where database drivers and HTTP clients create their errors: there, JavaScript's own stack no longer reaches the generated call.

- **Timeouts.** node:test has no timeout by default, so a step that never settles hangs the run. Pass one through, for example `-- --test-timeout=5000` (see [Framework passthrough options](#framework-passthrough-options)). A timed-out scenario is reported by name as cancelled (`'test timed out after 5000ms'`). The report does not say which step was waiting. Node also does not stop timers or sockets the hung helper started, so they can keep the process alive after the timeout.
- **Return the promise.** gherclj can only wait for a promise the helper returns. A promise the helper starts without returning or awaiting it is invisible to `ghercljStep`: if it rejects, the failure has no step or feature line, and it may land after the scenario ended.
- **Types.** In TypeScript, a helper typed `void` and one typed `Promise<void>` both type-check under `await`. `ghercljStep` passes `cause` to `Error`, which TypeScript knows from `lib` `es2022` on (Node 16.9+ supports it). That matters only if you type-check the generated specs; tsx does not type-check.
- **Lint.** Generated specs are not meant to be linted. A rule such as `@typescript-eslint/await-thenable` flags the `await` of a synchronous helper, so keep `target/gherclj/generated` out of your lint configuration.
- **Setup lines are yours.** gherclj leaves `describe-setup!`, `file-setup!` and `scenario-setup!` strings as you wrote them. A JavaScript `scenario-setup!` line now sits inside an `async` test body, so it may use `await`.

## Configuration

gherclj reads configuration from `gherclj.edn` (project root or classpath), with CLI flags as overrides.

| Key | Default | Description |
|-----|---------|-------------|
| `:features-dir` | `"features"` | Directory containing `.feature` files |
| `:output-dir` | `"target/gherclj/generated"` | Directory for generated spec files |
| `:edn-dir` | `"target/gherclj/edn"` | Directory for parsed EDN IR files (only used when `:ir-edn` is true, or when invoking `parse!`/`generate!` directly) |
| `:ir-edn` | `false` | When true, `pipeline/run!` also persists the parsed IR to `:edn-dir` |
| `:step-namespaces` | `[]` | Namespace symbols or glob pattern strings |
| `:framework` | `:clojure/speclj` | Target test framework — see [Supported frameworks](#supported-frameworks) |
| `:verbose` | `false` | Print progress to stdout |
| `:framework-opts` | `[]` | Options passed to the test runner |
| `:include-tags` | `[]` | Include scenarios that match any listed tag |
| `:exclude-tags` | `[]` | Exclude scenarios that match any listed tag |

Step namespaces support glob patterns for discovery:

```clojure
{:step-namespaces [myapp.steps.manual           ;; concrete symbol
                   "myapp.features.steps.*"      ;; glob pattern
                   "myapp.*-steps"]}             ;; glob in the middle
```

### Tag filtering

Tags are filtered uniformly. Use `-t` to include tags and `-t '~tag'` to exclude tags:

```bash
gherclj -t smoke          # only @smoke scenarios
gherclj -t '~slow'        # exclude @slow
gherclj -t wip            # only @wip scenarios
gherclj -t smoke -t '~slow'  # combine include and exclude
```

### Scenario location selection

You can run only specific scenarios by passing `file:line` selectors as positional arguments. A selector matches the scenario whose declaration contains the given line.

```bash
gherclj features/adventure/dragon_cave.feature:42

# Multiple selectors run all selected scenarios in one invocation
gherclj features/adventure/dragon_cave.feature:42 \
        features/adventure/moon_castle.feature:73
```

Location selectors combine with normal options like `-f`, `-e`, `-o`, and tag filters.

### Framework passthrough options

Pass framework-specific options to the test runner via `--` on the CLI or `:framework-opts` in config. When provided, these are appended to the default runner arguments.

```bash
# Pass options to speclj after --
clj -M -m gherclj.main -- -f documentation -c -P

# Under babashka, bb takes the first -- for itself: write it twice
bb -m gherclj.main -- -- -f documentation -c -P

# Or in gherclj.edn
{:framework-opts ["-f" "documentation" "-c" "-P"]}
```

CLI `--` arguments override `:framework-opts` from the config file.

For `:javascript/node-test` and `:typescript/node-test` the options go to `node --test` (or `tsx --test`) before the spec files. node:test has no timeout by default, so a step whose promise never settles hangs the run; give it one:

```bash
clj -M -m gherclj.main -F javascript/node-test -- --test-timeout=5000

# babashka takes the first -- for itself, so write it twice
bb -m gherclj.main -F javascript/node-test -- -- --test-timeout=5000
```

### Useful speclj options

The documentation reporter (`-f documentation`) with profiling (`-P`) and color (`-c`) gives a readable, timed overview of all scenarios:

```bash
gherclj -- -f documentation -c -P
```

```
          Authentication
[0.00003s]  - Admin can log in
[0.00002s]  - Guest gets 401

          Checkout
[0.00005s]  - Empty cart shows error
[0.00003s]  - Valid cart creates order
```

Add a bb task for easy access:

```clojure
;; bb.edn
feature-docs {:requires ([gherclj.main :as main])
              :task     (main/-main "-t" "~wip" "--" "-f" "documentation" "-c" "-P")}

features-slow {:requires ([gherclj.main :as main])
               :task     (main/-main "-t" "slow" "-t" "~wip" "--" "-f" "documentation" "-P")}
```

## Step Catalog

`gherclj steps` lists all registered step definitions grouped by type. Each entry shows the phrase and source location on one line, with an optional docstring on the next, wrapped at 80 characters. Output is colorized by default.

```bash
gherclj -s myapp.features.steps.* steps
```

```
Given:
  a user {name:string}  (auth_steps.clj:4)
  the following crew exist:  (crew_steps.clj:18)
    Sets :crew atom (test only — does NOT write disk).

When:
  the user logs in  (auth_steps.clj:12)
    Polls for up to 2s. Timeout is not configurable.

Then:
  the response status should be {status:int}  (auth_steps.clj:20)
```

A step that declares its table's columns (or rows) lists them under its docstring, `*` marking a required word:

```
When:
  {who} acts:  (battle_steps.clj:12)
    What a hero does on their turn, one row per thing done.
    columns
      does *  what is done
              one of: moves | attacks | dodges
      to      a target or a square
      roll    the die to load
              whole number
```

What a word's cells may hold goes on a line of its own under the description, marked so it does not read as more description: `one of: a | b | c`, `whole number` for `:int`, or `whole number, or one of: none` for `:int` with `:one-of`. Descriptions and value lists wrap at 80 characters, continuing where the description starts; a value list breaks after a ` |`:

```
Given:
  the weather:  (weather_steps.clj:9)
    What the sky is doing.
    columns
      sky  what the sky looks like from the door, which the narrator mentions when
           a scene opens outdoors
           one of: clear | cloudy | overcast | drizzle | rain | downpour | storm |
           fog | mist | snow | sleet | hail | wind
```

A step that declares rows lists them under `rows`, and a step that declares a doc-string shows its description:

```
Given:
  a game at the door:  (door_steps.clj:8)
    The game the scenario plays.
    rows
      heroes *  who is at the door
      telling   how it is told
                one of: full | streamlined | balanced
      scenes    how long it runs
                whole number

When:
  {who} says:  (door_steps.clj:14)
    A hero speaks.
    doc-string  the hero's words
```

**Type filters** (`--given`, `--when`, `--then`) are additive — each flag includes that type; no flags means all types:

```bash
gherclj -s myapp.features.steps.* steps --given --when   # Given + When only
```

**Keyword filter** — pass a word as a positional argument to narrow results by phrase, docstring, or the name of a declared column or row. Column and row descriptions, allowed values and doc-string descriptions are not searched, so a common word does not match every table step:

```bash
gherclj -s myapp.features.steps.* steps crew   # only steps mentioning "crew"
```

**Color** — colorized by default; suppress with `--no-color` for scripted or piped use:

```bash
gherclj -s myapp.features.steps.* steps --no-color
```

**Machine-readable output** — `--json` and `--edn` emit the catalog in pretty-printed structured form (kebab-case in both, mutually exclusive). Each step carries its `columns` and `rows` (name, description, required, type, values; empty when none are declared) and its `doc-string` description (nil when none is declared). Existing filters compose:

```bash
gherclj -s myapp.features.steps.* steps --json --given
```

**Help:**

```bash
gherclj steps --help
```

## Step Matching

`gherclj match "<phrase>"` classifies a step phrase against the registered step set and reports how it resolves: matched, no match, or ambiguous. Useful for understanding what an existing phrase routes to before writing similar steps.

```bash
gherclj -s myapp.features.steps.* match "Given a user \"alice\""
```

```
Phrase: a user "alice"  (Given)

Matched step:
  Pattern: a user {name:string}
  Source:  auth_steps.clj:4
  Helper:  auth/create-user
  Doc:     (none)

Args:
  name (string) = "alice"
```

When the matched step declares columns or rows, `match` lists them under `Columns:` or `Rows:` in the same layout as `gherclj steps`; a declared doc-string shows as `Doc-string: <description>`.

Matching is type-blind, in line with Cucumber semantics. A leading Gherkin keyword (`Given`/`When`/`Then`/`And`/`But`) is stripped from the input but does not constrain the search — a stepdef registered as `defwhen` will match a phrase pasted with a leading `Given`. The keyword is narrative; the regex/template is identity.

**Machine-readable output** — `--json` and `--edn` emit a structured report:

```bash
gherclj -s myapp.features.steps.* match --json "Given the user logs in"
```

**Help:**

```bash
gherclj match --help
```

## Unused Step Detection

`gherclj unused` compares registered step definitions against all step texts in your feature files and reports any that are never referenced. Useful for keeping step namespaces clean as features evolve.

```bash
gherclj -f features -s myapp.features.steps.* unused
```

```
Scanned 42 scenarios. No tag filtering applied.
38 of 40 registered steps are in use (2 unused).
Unused steps:

Given:
  setup legacy auth  (auth_steps.clj:87)

When:
  the legacy system responds  (auth_steps.clj:93)
```

**Tag filtering** — use the same `-t` flags as the pipeline. Steps that only appear in excluded scenarios are reported as unused, and the output is explicit about what was scanned:

```bash
gherclj -f features -s myapp.features.steps.* unused -t ~slow
```

```
Scanned 35 of 42 scenarios. 7 scenarios filtered out by tags: ~slow.
38 of 40 registered steps are in use (2 unused).
```

**Machine-readable output** — `--json` and `--edn` emit the unused report in structured form. Tag filters compose with it:

```bash
gherclj -f features -s myapp.features.steps.* unused --json -t ~slow
```

**Note:** Steps used as test data (looked up by name via the registry rather than matched by step text) will appear as unused. This is a known limitation.

## Ambiguity Detection

`gherclj ambiguity` walks your feature files and reports any step phrase that matches more than one registered step, as a structured pre-flight report. The pipeline makes the same check when it generates specs: an ambiguous step in the scenarios being run is reported with the table problems, and no spec is generated:

```
features/auth.feature:3: "a user "alice"" matches more than one step:
  a user {name:string}  (auth_steps.clj:4)
  a user {handle:string}  (auth_steps.clj:8)

1 problem; no specs were generated.
```

```bash
gherclj -f features -s myapp.features.steps.* ambiguity
```

```
Scanned 42 scenarios. No tag filtering applied.
Ambiguous step phrases:
  a user "alice"  (auth.feature:3)
    Matches:
      a user {name:string}    (auth_steps.clj:4)
      a user {handle:string}  (auth_steps.clj:8)
```

A phrase is reported once per occurrence (per `feature-file:line`).

**Tag filtering** — same `-t` semantics as the pipeline. The output states explicitly what was scanned:

```bash
gherclj -f features -s myapp.features.steps.* ambiguity -t ~slow
```

**Machine-readable output** — `--json` and `--edn` emit a structured report:

```bash
gherclj -f features -s myapp.features.steps.* ambiguity --json
```

**Help:**

```bash
gherclj ambiguity --help
```

## State Management

gherclj provides a global state atom that is automatically reset before each scenario. Steps interact with state through `gherclj.core`:

```clojure
(g/assoc! :key val)            ;; set a key
(g/assoc-in! [:a :b] val)      ;; set nested
(g/get :key)                   ;; read a key (or full map with no args)
(g/get-in [:a :b])             ;; read nested
(g/update! :key f & args)      ;; update a key
(g/update-in! [:a :b] f)       ;; update nested
(g/dissoc! :key)               ;; remove a key
(g/swap! f & args)             ;; arbitrary transformation
(g/reset!)                     ;; clear all state
```

## Lifecycle Hooks

Step namespaces can register lifecycle hooks through `gherclj.core`:

```clojure
(ns myapp.features.steps.hooks
  (:require [gherclj.core :as g]))

(g/before-all #(println "starting feature run"))
(g/before-feature #(println "starting feature"))
(g/before-scenario #(println "starting scenario"))

(g/after-scenario cleanup!)
(g/after-feature #(println "finished feature"))
(g/after-all #(println "finished feature run"))
```

Hook timing:
- `g/before-all` - once before the generated test run starts
- `g/before-feature` - once per generated feature file
- `g/before-scenario` - before each generated scenario, after `g/reset!`
- `g/after-scenario` - after each generated scenario, even when it fails
- `g/after-feature` - once after each generated feature file finishes
- `g/after-all` - once after the generated test run finishes

Example cleanup hook:

```clojure
(defn cleanup! []
  (app/stop!)
  (when-let [s @mock-ollama-server]
    (httpkit/server-stop! s)
    (reset! mock-ollama-server nil)))

(g/after-scenario cleanup!)
```

`g/before-all` and `g/after-all` run when specs are executed through gherclj's runner. If you invoke generated Speclj or `clojure.test` files directly, feature and scenario hooks still run, but the `all` hooks do not.

## Assertions

gherclj provides framework-agnostic assertion functions that delegate to the active test framework:

```clojure
(g/should= expected actual)
(g/should (some-predicate?))          ; captures the form in the failure message
(g/should-not (bad-predicate?))
(g/should-be-nil value)
(g/should-not-be-nil value)
(g/should-include expected actual)    ; substring (string) or membership (coll/set/map key)
(g/should-not-include expected actual)
```

These work under both `:clojure/speclj` and `:clojure/test`. Prefer `should-include` over `(should (str/includes? …))` so failures show expected vs actual. If your project uses a single framework, you can use its native assertions directly (e.g., speclj's `should=`). Use `g/should*` when helpers need to be framework-agnostic.

## Test Framework Support

gherclj ships with `:clojure/speclj` and `:clojure/test` output formats. Add your own by implementing the generator multimethods:

```clojure
(defmethod gherclj.generator/generate-ns-form :my-framework [config source step-ns-syms] ...)
(defmethod gherclj.generator/wrap-feature :my-framework [config feature-name scenario-blocks] ...)
(defmethod gherclj.generator/wrap-scenario :my-framework [config scenario background] ...)
(defmethod gherclj.generator/wrap-pending :my-framework [config scenario background] ...)
(defmethod gherclj.generator/run-specs :my-framework [config] ...)
```

## AI Agent Skills

The following skills are available for AI coding agents working with gherclj:

- [`gherkin`](https://raw.githubusercontent.com/slagyr/agent-lib/main/skills/gherkin/SKILL.md) — How to specify features. Gherkin writing guide: scenario design, step conventions, anti-patterns 
- [`gherclj`](https://raw.githubusercontent.com/slagyr/agent-lib/main/skills/gherclj/SKILL.md) — How to implement features. Step implementation conventions: assertions, state management, definition of done

## Development

### Prerequisites

- [Babashka](https://github.com/babashka/babashka)
- Clojure 1.12+

### Dev commands

```bash
bb parse      # Parse .feature files → EDN IR (writes to disk; explicit two-stage flow)
bb generate   # Generate spec files from EDN (reads disk; pair with `bb parse`)
bb spec       # Run unit specs, except those tagged :slow
bb spec-slow  # Run only the :slow unit specs: compile checks for Go, Java, C# and Rust (each pending when its toolchain is missing)
bb features   # Run feature specs (in-memory parse + generate + execute, excludes @wip and @slow by default)
bb features-slow  # Run only the @slow feature specs (they start node, tsx, … ; node must be on the PATH)
bb test       # Run all tests, slow specs and slow features included
bb test-all   # Run every spec and feature run under both bb and clj, slow specs and slow features included
bb clean      # Remove generated files
```
