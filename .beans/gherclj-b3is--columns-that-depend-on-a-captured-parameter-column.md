---
# gherclj-b3is
title: Columns that depend on a captured parameter (columns-for)
status: draft
type: feature
created_at: 2026-12-05T03:31:29Z
updated_at: 2026-12-05T03:31:29Z
---

## Problem

From a real-suite trial of declared columns (2026-12-05). `{who} sees these {list}:` took a different set of columns for each of 17 lists. It was declared as a union of 76 names, and the per-list check stayed at run time. gherclj cannot catch `odds` on the `tables` list, give a shared name (`status`, `level`, `who`) a meaning or `:one-of` per list, or show the catalog by list.

gherclj-fjdh decision 3 said "not supported, make it several steps". Here that is 17 steps and 17 helpers instead of one, so the decision deserves reopening.

## Proposal (draft)

`(columns-for "list" {"quests" [(column …)] "calls" […]})`: groups keyed by a captured parameter's value. It also gives the parameter's allowed values for free (compare gherclj-p434).
