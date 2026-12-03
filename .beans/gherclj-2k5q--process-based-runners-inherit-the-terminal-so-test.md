---
# gherclj-2k5q
title: Process-based runners inherit the terminal, so test output streams live and in color
status: completed
type: task
priority: normal
tags:
    - unverified
created_at: 2026-12-03T22:25:07Z
updated_at: 2026-12-03T22:36:22Z
---

## Problem

All nine process-based runners start the test runner with `clojure.java.shell/sh`, which captures stdout and stderr into strings and prints them only once the process has exited. These are bash/testing, csharp/xunit, go/testing, java/junit5, javascript/node-test, python/pytest, ruby/rspec, rust/rustc-test (both the compile and the run), and typescript/node-test. This causes two problems:

1. **No color.** The child's stdout is a pipe, not a terminal, so node, rspec, pytest, go, cargo and dotnet all turn color off. Seen with `:typescript/node-test` on Node 24: `node --test` prints plain text through `shell/sh`, but colors the same output when `FORCE_COLOR=1` is set.
2. **No live progress.** Nothing prints until the whole suite finishes. A run that takes minutes looks hung, and a run that is killed prints nothing at all.

The speclj and clojure.test runners run in-process, so they already color (`-c`) and stream.

## Change

- Add one shared helper in `gherclj.framework` (name it, e.g., `run-process!`). It takes a command vector and starts the process with the parent's stdin, stdout and stderr inherited (`ProcessBuilder` with `inheritIO`, or `babashka.process` with `:inherit`). Both must work under bb and under clj. `bb test-all` runs both, and `babashka.process` is not a clj dependency today. The helper waits for the process and returns its exit code.
- Every runner listed above calls the helper instead of `shell/sh`. Keep each runner's command, options and exit handling as they are: throw the same `ex-info` message on a non-zero exit, with `:exit` (and `:file` where it has it) in ex-data.
- `:stderr` drops out of that ex-data, because stderr now goes straight to the terminal. Check that nothing reads it. As of this writing, only the `ex-info` calls themselves mention it.
- python/pytest: keep the interpreter fallback. A missing executable still raises `IOException` when the process starts, before any output, so falling back to the next interpreter still works.
- Color is up to the child: inheriting a terminal is what turns it on. gherclj does not set `FORCE_COLOR` or add color flags. When gherclj's own stdout is a pipe (CI, agents), the child sees that pipe and stays plain.

## Not in this bean

- New `--color` / `--no-color` passthrough for the test runners. Users already pass runner flags after `--`.
- The in-process speclj and clojure.test runners.

## Acceptance

- Each runner that started a process with `shell/sh` now starts it through the shared helper with inherited IO. No `shell/sh` call is left in `src/gherclj/frameworks/`.
- The runner specs (`spec/gherclj/frameworks/*_spec.clj`) redefine the helper instead of `clojure.java.shell/sh`. They check, for each runner, the command it builds, that exit 0 returns 0, and that a non-zero exit throws the runner's `ex-info` with `:exit`.
- A spec of the helper itself runs a real short command (for example `sh -c 'echo out; echo err >&2; exit 3'`) and checks that the helper returns 3. It needs no output capture: output inherited from a spec process goes to the spec's own stdout.
- By hand, once, in a `:typescript/node-test` project from a terminal: `bb features` prints node's results in color and as each file finishes. Piped through `| cat`, the output has no ANSI codes.
- `bb spec`, `bb features` and `bb test-all` are green. Note the new behaviour in CHANGES.md under the next version.

## Summary of Changes

- `gherclj.framework/run-process!`: runs a command with inherited stdin/stdout/stderr (`ProcessBuilder.inheritIO`, works under bb and clj), flushes gherclj's own `*out*`/`*err*` first so output stays in order, returns the exit code. Spec: `spec/gherclj/framework_spec.clj` (real `sh -c 'exit 3'`, success, lazy seq argument, missing executable → IOException).
- All nine runners call it; no `shell/sh` is left in `src/gherclj/frameworks/`. Failure messages, `:exit` and `:file` unchanged; `:stderr` dropped (nothing read it). pytest keeps its interpreter fallback.
- Runner specs redefine `fw/run-process!`; each checks the command, exit 0 → 0, non-zero → its `ex-info` with `:exit`. New spec files for go, junit5 and pytest, which had none (pytest also covers the fallback).
- CHANGES.md: Unreleased entry.
- `bb test-all`: all passed (bb spec 371, clj spec 614, bb/clj features 243 each, features-ct both).
- Manual check, scratch copy of a `:typescript/node-test` server pointing at this checkout: under a pseudo-terminal (`script`) node's output had 3034 ANSI sequences; piped through `cat`, 0. Timestamped lines arrived in batches during the run (half at 47s, the rest at 58s), not all at exit; node itself reports per file. 681/682 passed; the one failure read `../ios/project.yml`, which the scratch copy lacked, and it streamed node's error then `tsx failed {:exit 1}`.
- Note: `:ruby/rspec` still passes `--tty` (command unchanged per this bean), so rspec colors even when piped.
