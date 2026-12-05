---
# gherclj-i0qx
title: A doc-string in a Rule's Background attaches to the wrong step
status: draft
type: bug
created_at: 2026-12-05T02:49:05Z
updated_at: 2026-12-05T02:49:05Z
---

## Problem

Found 2026-12-05 while planning gherclj-cdj6. In a feature where a Rule's Background step takes a doc-string, the parser attaches the doc-string to the last step of the scenario before the Rule, and the Rule Background step gets none. Tables in Rule Backgrounds attach correctly.

Reproduction:

```gherkin
Feature: Rule doc-strings

  Scenario: Before the rule
    Given a step

  Rule: A rule

    Background:
      Given a rule background step with:
        """
        rule background text
        """

    Scenario: Inside the rule
      Given another step
```

Parse it: "a step" in "Before the rule" carries `rule background text`; "a rule background step with:" has no `:doc-string`.

Likely in `attach-doc-string` (`src/gherclj/parser.clj`), which attaches to "the last step in the state". Inside a Rule's Background, that apparently isn't the step that was just read.

## Acceptance (draft)

- A parsing scenario (next to features/parsing/rule.feature) for the case above: the doc-string belongs to the Rule Background step, and the earlier scenario's step is unchanged.
- The same with no scenario before the Rule, and with a doc-string in a Rule scenario's own steps.
