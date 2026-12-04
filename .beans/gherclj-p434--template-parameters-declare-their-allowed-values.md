---
# gherclj-p434
title: Template parameters declare their allowed values
status: draft
type: feature
created_at: 2026-12-04T17:56:07Z
updated_at: 2026-12-04T17:56:07Z
blocked_by:
    - gherclj-fjdh
---

## Problem

A template parameter often takes one of a few words, and gherclj cannot see which:

```clojure
(defgiven "the game is told {mode}" door.telling
  "mode: full, streamlined or balanced")
```

The allowed words live in the docstring and the helper. `gherclj steps` shows them only as well as the prose does, and a wrong word (`the game is told streamline`) matches anyway and fails at run time inside the helper, if it fails at all.

## Proposal

Split out of gherclj-fjdh (decision 4). A parameter is declared with the same line form fjdh gives table words, after the docstring:

```clojure
(defgiven "the game is told {mode}" door.telling
  "How the door tells the game."
  (param "mode" "how it is told" :one-of ["full" "streamlined" "balanced"]))
```

- `gherclj steps` shows each declared parameter with its description and allowed values, in the same layout as table words; `--edn`/`--json` carry them as data.
- A value outside `:one-of` fails generation, naming the feature file and line, the value and the allowed values.
- A `param` naming no parameter of the template is refused when the routing namespace loads.
- An undeclared parameter behaves as today.

## Open design questions (settle before this leaves draft)

1. **Match, then fail; or no match.** If a value outside `:one-of` still matches and then fails, the error names the allowed values (better feedback). If it does not match, another step whose template would take that value can still match it. Which, or is it a per-step choice?
2. **Other options.** Whether `param` takes anything besides `:one-of` and a description. `:int` already exists as `{n:int}`.
3. **`unused`.** Whether `gherclj unused` lists declared values no feature uses, as fjdh's second slice does for table values.

## Acceptance (draft; scenarios to be reviewed)

- A declared parameter's allowed values appear in `gherclj steps`, `--edn` and `--json`.
- A value outside `:one-of` is reported at generation with the feature line and the allowed values (or, per question 1, does not match).
- A `param` that names no parameter of its template is refused at load.
- A step with no `param` lines generates and runs exactly as before.
- Dogfood scenarios under features/; unit specs.
- `bb spec`, `bb features` and `bb test-all` green. README and SKILL.md document `param`.
