---
# gherclj-g3cv
title: 'Declare columns that go together: exactly or at most one of several'
status: draft
type: feature
created_at: 2026-12-05T03:31:29Z
updated_at: 2026-12-05T03:31:29Z
---

## Problem

From a real-suite trial of declared columns (2026-12-05). Seven steps take exactly one, or at most one, of several columns (`line` or `has`; `dc` or `against`). Nothing declares this today.

## Proposal (draft)

A step-level `(one-of-columns "line" "has")` with `:exactly` or `:at-most`, checked at generation.
