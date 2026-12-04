---
# gherclj-odp9
title: Optional parts in step templates, with parameters inside
status: scrapped
type: feature
priority: normal
created_at: 2026-12-04T00:43:24Z
updated_at: 2026-12-04T17:52:07Z
---

## Problem

A step often has details that are only sometimes present. An action sentence such as

```gherkin
When Finn attacks Thok
When Finn attacks Thok rolling 15
When Finn attacks Thok with Javelin rolling 2
```

is one step to the reader, but a template cannot say "this part may be absent". Today the author either writes one definition per combination, which multiplies step definitions, or falls back to a raw regex:

```clojure
(defwhen #"(\S+) attacks (.+?)(?: with (.+?))?(?: rolling (\d+))?" battle/attacks)
```

The regex works, but it loses what templates give: named and typed captures, a readable phrase in `gherclj steps`, and protection from an over-greedy group. Scenarios should be easy to read; when that makes steps awkward to define, the tool should help.

## Proposal

An optional part in a template, which may contain literal text and parameters:

```clojure
(defwhen "{who} attacks {target:string}[ with {weapon:string}][ rolling {roll:int}]" battle/attacks)
```

- The step matches with or without each optional part.
- A parameter inside an absent part reaches the helper as nil (rendered as each framework's null: `null`, `None`, `nil`). Every framework's literal renderer already renders nil.
- The helper always receives the same number of arguments, in template order.

Cucumber Expressions has optional text in parentheses, `cucumber(s)`, but forbids a parameter inside it. This goes further on purpose.

## Open design questions (settle before this leaves draft)

1. Syntax: square brackets as above, or Cucumber's parentheses. Either one makes a character special that is a plain literal in templates today; a way to write it literally (an escape) is needed, and existing templates that contain the character must keep working or fail loudly.
2. Whether plain optional text without a parameter, `cucumber(s)`, and alternatives, `belly/stomach`, are in scope or a separate bean.
3. Statically typed targets (Java, Go, Rust, C#): what an absent `{n:int}` renders as, and what the helper's signature must be. nil is not an int in Go; Rust wants `Option`.
4. Ambiguity: `{target:string}` is greedy, so "Thok with Javelin" could be swallowed into the target. Captures before an optional part likely need to match reluctantly.
5. How `gherclj steps`, `match`, `unused` and the ambiguous-step report show and treat a template with optional parts.

## Acceptance (draft; scenarios to be reviewed)

- A template with an optional part matches the step text with and without that part.
- Parameters in an absent part arrive as nil; typed parameters in a present part are coerced as usual.
- Two optional parts match in each of the four combinations.
- A capture before an optional part does not swallow it.
- The bracket character can still be written literally.
- `gherclj steps` shows the template as written.
- Dogfood scenarios under features/steps/; unit specs for `gherclj.template`.
- `bb spec`, `bb features` and `bb test-all` green.
- README and SKILL.md document the syntax.

## Scrapped (2026-12-04)

Set aside in favour of gherclj-fjdh. With declared table vocabulary, a short fixed phrase plus a table covers the optional details this bean wanted, with the words listed by `gherclj steps` and checked at generation time. Having both would give agents two ways to write the same step. The design notes above stay for reference if optional parts are wanted later.
