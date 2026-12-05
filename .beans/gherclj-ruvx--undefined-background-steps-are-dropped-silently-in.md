---
# gherclj-ruvx
title: Undefined Background steps are dropped silently instead of marking the scenario pending
status: draft
type: bug
created_at: 2026-12-05T02:49:05Z
updated_at: 2026-12-05T02:49:05Z
---

## Problem

Reported 2026-12-05 while planning gherclj-cdj6: a Background step that matches no step definition is dropped from the generated scenario, and the scenario runs without it. An undefined step in a scenario body marks the scenario pending ("not yet implemented"). An undefined Background step should do the same, because the scenario's setup is missing.

## Questions

1. Confirm with a reproduction, for both feature and Rule Backgrounds, and in the frameworks that render Backgrounds differently (speclj vs node-test, for example).
2. Should the pending message name the undefined Background step?

## Acceptance (draft)

- A scenario: a feature whose Background has an undefined step generates its scenarios as pending, the way an undefined scenario step does.
