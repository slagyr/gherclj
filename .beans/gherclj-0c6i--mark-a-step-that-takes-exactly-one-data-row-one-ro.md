---
# gherclj-0c6i
title: Mark a step that takes exactly one data row (:one-row)
status: draft
type: feature
created_at: 2026-12-05T03:31:29Z
updated_at: 2026-12-05T03:31:29Z
---

## Problem

From a real-suite trial of declared columns (2026-12-05). Seven steps take exactly one data row under a header. Reshaping them into `row` tables would mean rewriting about 900 tables.

## Proposal (draft)

A `:one-row` marker on the step: generation fails on zero or several data rows, and the catalog says so.
