---
# gherclj-xys0
title: 'Catalog variants: a step whose columns depend on the situation'
status: draft
type: feature
created_at: 2026-12-05T03:31:29Z
updated_at: 2026-12-05T03:31:29Z
---

## Problem

From a real-suite trial of declared columns (2026-12-05). Some steps take different columns or verbs depending on run-time state (said in a battle, outside one, at a door). That can never be checked at generation, but the catalog could still say so.

## Proposal (draft)

`(variant "at a door" (column …) …)`: a table must fit at least one variant, and `steps` prints the variants separately.
