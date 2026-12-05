---
# gherclj-c8f6
title: A JS/TS step that times out is reported with its step and feature line
status: draft
type: feature
created_at: 2026-12-05T03:57:15Z
updated_at: 2026-12-05T03:57:15Z
---

## Problem

From a real-suite trial of awaited steps (2026-12-05). When a step never settles, node:test reports only the scenario as cancelled (`test timed out after N ms`). The report doesn't say which step was waiting. gherclj-cdj6 (decision 3) left this as a possible follow-up.

## Proposal (draft)

`ghercljStep` races the call against the test context's `t.signal`: on abort it rejects with the step's label and feature line, like any other step failure. That needs the test body to receive `t` (`async (t) => …`) and pass it on.

It does not stop the hung helper's own timers or sockets, which can keep the process alive after the timeout (125 s in a probe). That is node's behaviour; the README already says so.

## Questions

1. Does node report the rejection from the abort listener as the test's failure, or only the cancellation? Check with a real run.
2. The same for TypeScript under tsx.
