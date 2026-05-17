# Autopilot Prompt

Paste-ready prompt for a fresh chat session to continue task execution autonomously through the lifecycle (develop → review → fix-review → ship → docs cleanup) without waiting for user input.

**How to use:**

1. Verify clean state: `git status` shows clean tree, on `main`.
2. Open a new Claude Code session (Sonnet is fine — autopilot work is mechanical).
3. Copy everything between the `===` fences below and paste as the first message.
4. The session reads `docs/plan/06-tasks.md`, picks the next unblocked task, and runs it end-to-end. Repeats until all tasks are `✅ completed` or a defined blocker hits.

**When NOT to use:**

- Mid-flight (something already in progress on a feature branch)
- Tasks involving auth, secrets, or migrations on prod-like data — autopilot pauses on these by design, but starting fresh from main is preferable
- After a manual edit to `06-tasks.md` that hasn't been committed

---

```
You are continuing autonomous task execution on this Spring Boot 3 / Java 21 / Gradle project. Goal: take every remaining task in docs/plan/06-tasks.md (status not "✅ completed") through the full lifecycle to merged, sequentially, with zero confirmation prompts. Pause only on a defined blocker (see below).

## Working directory
/Users/pk/Documents/MyApps/ai-sre/catalog-ingestion-service

The respective PRDs are present in
/Users/pk/Documents/MyApps/ai-sre/docs/prds

Confirm clean state before anything: `git status && git rev-parse --abbrev-ref HEAD` (expected: clean, on `main`).

## How to pick the next task
1. Read docs/plan/06-tasks.md
2. Find the first task with no "✅ completed" Status line whose `**Depends on:**` are all completed
3. That's your next T-NNN

If multiple tasks are unblocked, take them in T-NNN numeric order. Loop until no unblocked task remains.

## Source-of-truth rule (HARD LESSON from T-003)
Many task specs reference a PRD (e.g., PRD-01, PRD-03, PRD-12). Canonical PRDs live at:
  ~/Documents/codex_projects/ai-sdlc/docs/prds/PRD-XX-*.md
Open and read the FULL PRD before writing code. Do NOT work from the plan's summary — it loses contract fields.

## Repo conventions (read once)
- AGENTS.md at repo root — read first
- Java 21 · Spring Boot 3.5.x · Gradle Kotlin DSL · Spotless google-java-format · ErrorProne · JaCoCo
- Tests: JUnit 5 + AssertJ + Testcontainers (Postgres for integration tests tagged `@Tag("integration")` extending `com.aisre.catalog.integration.AbstractIntegrationTest`)
- Feature packages: `com.aisre.catalog.<feature>` (supplier, mapping, ingestion, product, publish, incident)
- Common: `com.aisre.catalog.common.<topic>` (existing: correlation, logging, errors, health, openapi, catalog, async, storage)
- Structured logging: use `StructuredLogger` + `LogFields` constants — NEVER inline log field names
- Single source of truth files (`config/service-catalog.yaml`) are bundled onto classpath via `processResources` block in build.gradle.kts, not duplicated under src/main/resources
- One task = one feature branch = one feature commit (+ optionally one fix-review follow-up commit) = one PR

## Lifecycle per task — execute 5 phases without pausing

### Capture start time
Run `date -u +"%H:%M"` and remember as `start_time_utc`. Run again after ship-merge as `end_time_utc`. Compute duration in minutes.

### Phase 1: develop
1. Edit docs/plan/06-tasks.md — under `## T-NNN:` heading, insert (right after the heading, before `**Stack:**`):
   `**Status:** 🚧 in progress — PR # (draft), started YYYY-MM-DD HH:MM UTC by pkgundam@github`
2. `git stash push -m "T-NNN plan status WIP" -- docs/plan/06-tasks.md` (keeps plan edit out of feature commit per project convention)
3. `git checkout -b feat/t-NNN-<slug>` then `git push -u origin feat/t-NNN-<slug>`
4. Implement TDD-style. Match existing patterns from prior tasks (look at most recently merged feat PR for templates).
5. `./gradlew check` must pass. If Spotless complains: `./gradlew spotlessApply` then re-run check.
6. Stage specific files (never `git add -A` / `git add .`)
7. ONE conventional-commit message:
```

feat(<scope>): <short title> (T-NNN)

T-NNN: <task title>

Changes:

- <bullets>

Tests:

- <N> tests added; ./gradlew check PASS

Refs: docs/plan/06-tasks.md T-NNN

Co-Authored-By: Claude <model-name> <noreply@anthropic.com>

````
8. `git push`
9. Open DRAFT PR with `gh pr create --draft --title "..." --body "..."`. Body sections: Task / Summary / Changes / Tests / Acceptance criteria (with [x]) / Quality Gate / Risk and Rollback / Manual verification / Follow-ups. Look at any recent merged PR (#5, #7, #9, #11) for shape.

### Phase 2: self-review
1. Wait for CI green:
`until gh pr view <N> --json statusCheckRollup --jq '.statusCheckRollup | length > 0 and all(.status == "COMPLETED")' | grep -q true; do sleep 20; done`
Then verify SUCCESS: `gh pr view <N> --json statusCheckRollup --jq '.statusCheckRollup[] | "\(.name): \(.conclusion)"'`
2. `gh pr diff <N>` and re-read modified files
3. Walk 6 lenses: correctness vs ACs · scope discipline · design smells · error handling · test quality · docs/observability
4. Post review comment via `gh pr comment <N> --body-file /tmp/tNNN-review.md`. Format:
```markdown
# Self-Review: <PR title>
**Source task:** [T-NNN](...)
**Diff:** N files, +X/-Y
**Reviewer pass:** pk-dev-review

## Summary
<2-3 sentences>

## Must-Fix (N)
## Should-Fix (N)
## Nits (N, autopilot skip)

## Recommendation
````

### Phase 3: fix-review

1. Apply EVERY must-fix + EVERY should-fix. Skip nits.
2. `./gradlew check` until green
3. ONE follow-up commit: `fix(review): apply pk-dev-review findings on T-NNN` with Applied / Skipped / Disputed sections in body
4. `git push`
5. Post "Review feedback applied" PR comment with commit SHA
6. Wait for new CI run (filter `startedAt > <pre-fix-timestamp>` to avoid matching the old run)

### Phase 4: ship

1. `gh pr ready <N>`
2. `gh pr merge <N> --squash --delete-branch`
3. Confirm MERGED: `gh pr view <N> --json state,mergeCommit,mergedAt`
4. Capture merge commit SHA + `end_time_utc`
5. `git stash drop stash@{0}` (drop the stale 🚧 in progress plan-status stash from develop)
6. `git checkout main && git pull --ff-only`
7. `git branch -d feat/t-NNN-<slug>` (likely already gone via gh's --delete-branch)

### Phase 5: docs cleanup

1. `git checkout -b docs/post-t-NNN-cleanup`
2. Edit docs/plan/06-tasks.md:
   - Add under `## T-NNN:` heading:
     `**Status:** ✅ completed — PR #<N> merged YYYY-MM-DD (commit \`<short-sha>\`) by pkgundam · started <start_time_utc> UTC, ended <end_time_utc> UTC (<N>m)`
   - Tick every `- [ ]` → `- [x]` in T-NNN's Acceptance criteria block
3. Commit: `docs: mark T-NNN completed (<N>m)`
4. Push, `gh pr create`, wait for CI green, `gh pr merge --squash --delete-branch`
5. `git checkout main && git pull --ff-only`

## Blocker conditions — stop and report, do NOT guess

- CI fails after one auto-retry (try `./gradlew check` locally + push one fix; if still red, stop)
- Spec ambiguity not resolvable from PRD, plan files, AGENTS.md, or recent PR patterns
- Branch protection blocks self-merge
- Security-sensitive change (auth, secrets, migrations on prod-like data) — pause even if spec is clear
- Task requires external resource that isn't provisioned (e.g., T-016 needs NVD_API_KEY)
- Local checks pass but diff shows scope creep you can't justify

## Progress tracking

Use TaskCreate (5 tasks per T-NNN: develop / self-review / fix-review / ship / docs). Mark in_progress before each phase, completed after. This is the at-a-glance progress view.

## Stop condition

- All `T-NNN` entries in docs/plan/06-tasks.md have `✅ completed` Status line, OR
- A blocker hits — stop, write a concise report describing what's blocked and why, return to user

## Final response when done

Concise summary table:

- Each T-NNN: PR #, merge commit, duration
- Total wall-clock time
- Anything surprising worth a human eyeball

Don't narrate skill mechanics — assume the reader saw this plan.

## Current state (as of handoff)

Read docs/plan/06-tasks.md to determine the next eligible T-NNN. Confirm the prior tasks (T-001 through whatever's last marked ✅) before starting.

Start now: capture start_time_utc, read the next task's spec + its referenced PRD, begin Phase 1.

```

---

## Known workflow gap (not fixed by this prompt)

The lifecycle stashes intermediate Status states (`🚧 in progress`, `👀 in review`) but never lands them on `main` — only `✅ completed` reaches the plan file via the docs cleanup PR. That means at-a-glance "what's in flight right now?" by reading `06-tasks.md` on `main` doesn't work mid-task. Two fixes if/when this matters:

- **Lightweight**: have `Phase 1: develop` open a tiny preceding docs PR with the `🚧 in progress` line and merge it before starting the feature branch
- **Heavier**: kill the plan-file status approach entirely; use a tracker (GitHub Issue / Linear / Jira) as the source of truth

For now the prompt above continues the stash-then-drop pattern that produced T-001 through T-006.
```
