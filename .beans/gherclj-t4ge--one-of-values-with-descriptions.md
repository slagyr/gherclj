---
# gherclj-t4ge
title: :one-of values with descriptions
status: draft
type: feature
created_at: 2026-12-05T03:31:29Z
updated_at: 2026-12-05T03:31:29Z
---

## Problem

From a real-suite trial of declared columns (2026-12-05). An action table's `does` column has 70 verbs, each with a meaning. `:one-of` takes bare values, so the descriptions live elsewhere and the list exists twice.

## Proposal (draft)

`:one-of {"joins" "sits down at a game" …}` (or pairs), printed one per line in `steps`.
