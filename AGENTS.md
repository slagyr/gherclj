# gherclj

## Toolbox

This project uses [toolbox](https://raw.githubusercontent.com/slagyr/toolbox/main/SKILL.md)
to manage agent components. If `.toolbox/` doesn't exist, fetch the toolbox
SKILL.md from the URL above and follow its instructions. Once bootstrapped:

- **Skills:** Load from `.toolbox/skills/{name}/SKILL.md` when their descriptions match the task at hand. The gherclj skill itself lives in-tree at `./SKILL.md` — load directly when a task touches feature steps.
- **Commands:** When the user invokes a command by name (e.g., "/plan"), read and follow `.toolbox/commands/{name}.md`.

### Skills

- [tdd](https://raw.githubusercontent.com/slagyr/agent-lib/main/skills/tdd/SKILL.md)
- [crap4clj](https://raw.githubusercontent.com/unclebob/crap4clj/master/SKILL.md)
- [clj-mutate](https://raw.githubusercontent.com/slagyr/clj-mutate/master/SKILL.md)
- [speclj-structure-check](https://raw.githubusercontent.com/unclebob/speclj-structure-check/master/.claude/skills/speclj-structure-check/SKILL.md)

### Commands

- [plan](https://raw.githubusercontent.com/slagyr/agent-lib/main/commands/plan.md)
- [todo](https://raw.githubusercontent.com/slagyr/agent-lib/main/commands/todo.md)
- [verify](https://raw.githubusercontent.com/slagyr/agent-lib/main/commands/verify.md)
- [work](https://raw.githubusercontent.com/slagyr/agent-lib/main/commands/work.md)
- [plan-with-features](https://raw.githubusercontent.com/slagyr/agent-lib/main/commands/plan-with-features.md)

## Bean Status Flow

This project tracks work with [beans](https://github.com/hmans/beans) (markdown
issues under `.beans/`). Statuses:

```
todo → in-progress → completed
```

- **todo** — ready to work (or blocked via `blocked_by`)
- **in-progress** — claimed / being actively worked
- **completed** — work finished
- **draft** — captured but not actionable yet (no acceptance contract)
- **scrapped** — abandoned

Verification is a **tag**, not a status: `completed` + `unverified`.

**Workers** (`/work`): when implementation is done and all tests pass:

```bash
beans update <id> --status=completed --tag=unverified
```

Do not drop `unverified` yourself — leave review to `/verify`.

**Reviewers** (`/verify`): inspect beans with `beans list --tag=unverified`.
Pass removes the tag; fail reopens to `in-progress` with notes.

## Releasing a New Version

When the user asks to bump/tag/release a version:

1. **Run `bb test-all`** — every run must pass (specs, slow specs, features and features-ct, each under bb and clj)
2. **Update CHANGES.md** — add a new section at the top with the version and bullet points summarizing changes since the last tag
3. **Update `resources/gherclj/VERSION`** — write the new X.Y.Z (no leading `v`)
4. **Update README.md** — replace git coordinates with the new tag and `"PENDING"` as the sha
5. **Commit** — `git commit` with message "Prepare vX.Y.Z release"
6. **Push** — `git push`
7. **Tag** — `git tag vX.Y.Z && git push origin vX.Y.Z`
8. **Get sha** — `git rev-parse vX.Y.Z | head -c 7`
9. **Update README.md** — replace `"PENDING"` with the actual short sha
10. **Commit and push** — "Update README with vX.Y.Z git coordinates"

## Parallel-safe Helpers

gherclj can isolate `gherclj.core/*state*` per scenario, but parallel execution
is only safe when helper code also avoids shared external resources.

- Use a fresh temp directory per scenario instead of a singleton temp path
- Use ephemeral ports instead of fixed ports
- Use per-thread or per-scenario DB connections instead of singletons
- Avoid mutating JVM-global process state such as system properties; inject config instead
- Treat files, sockets, and other shared handles as scenario-local resources unless they are explicitly synchronized
