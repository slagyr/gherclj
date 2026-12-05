---
# gherclj-wrpl
title: Generated TypeScript type-checks under a project's strict settings
status: draft
type: bug
created_at: 2026-12-05T03:57:15Z
updated_at: 2026-12-05T03:57:15Z
---

## Problem

From a real-suite trial of awaited steps (2026-12-05). Generated TypeScript specs don't type-check in a project using NodeNext module resolution and its own table type, for reasons older than awaited steps:

- **TS2835:** imports have no file extension, which NodeNext requires (`'../../../lib/door'` rather than `'../../../lib/door.js'`).
- **TS2353:** table literals carry `"header-line"` and `"row-lines"`, which a project's narrower table type (`{headers, rows}`) rejects.

`cause` itself raised no error at target ES2023. tsx doesn't type-check, so this only matters to projects that type-check generated specs.

## Questions

1. Extensions: always emit `.js` (valid under NodeNext, and fine for tsx), or make it configurable?
2. Line keys: keep them (they give provenance to `should-table=`-style helpers), drop them for TypeScript, or document a table type that includes them?
