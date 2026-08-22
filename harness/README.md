# Minimal Harness

This is intentionally a small first harness.

It does four things:

1. Selects a feature specification.
2. Invokes an external coding agent.
3. Runs the repository's executable verification contract.
4. Feeds the failure output back into the next agent attempt.

The harness itself does not decide whether the Java code is correct.
`./mvnw verify` does.

## Why this is useful

The Markdown files are context.
The Maven checks/tests are enforcement.
The harness connects the coding agent to the enforcement loop.

## First experiment

Start with a clean git worktree.

Then choose:

    docs/features/feature-02-prevent-overlapping-rentals.md

Run your coding agent through `harness/harness.sh`, driving Claude Code via
`--agent-cmd`. The command runs with the repo as its working directory and
can read:

- `$HARNESS_PROMPT` — the generated instructions, including feature spec path
  and (from the second attempt on) prior verification failure output
- `$FEATURE_SPEC` — absolute path to the feature file
- `$REPO_ROOT` — absolute path to the repository

The agent must run non-interactively and exit on its own once it believes the
implementation is ready — the harness is driving the loop, not a human
approving each step. That means auto-approval / skip-permissions flags are
required, not optional, for this to work unattended.

### Claude Code

    harness/harness.sh \
      --agent-cmd 'claude -p "$HARNESS_PROMPT" --dangerously-skip-permissions' \
      --feature docs/features/feature-02-prevent-overlapping-rentals.md \
      --max-attempts 5

Verified against Claude Code 2.1.238: `-p`/`--print` runs one-shot and exits;
`--dangerously-skip-permissions` is required so it can edit files and run
`mvn`/tests without prompting. Add `--model <name>` to pin a specific model.

Within a Claude Code session itself, use the `harness-agent` custom subagent
(`.claude/agents/harness-agent.md`) instead of shelling out to `claude -p` —
same role, no recursive subprocess.

### Transparency when orchestrating from inside a Claude Code session

Before attempt 1, `harness.sh` runs a **baseline check** — `mvn compile`,
then `mvn verify`, against the repository exactly as it was found, before
any agent has touched it. This is the first thing the harness does, full
stop, ahead of even generating the first prompt. If the baseline already
fails (for example, locked tests already reference a contract the main
code doesn't implement yet — the normal starting state for an unimplemented
feature), that failure output seeds attempt 1's "previous verification
feedback" instead of the placeholder "(none; this is the first attempt)".
This distinguishes what the repository already looked like going in from
what a given attempt broke.

Then, per attempt, `harness.sh` runs verification as discrete, fail-fast
**stages** — in order: Compilation, Unit tests, Architecture tests
(ArchUnit), Integration tests, E2E tests, then the full `mvn verify` as the
authoritative gate CLAUDE.md names — and prints each stage's own result
before the next stage starts. A stage that fails skips the remaining stages
(no point running e2e if unit already failed) and its output becomes the
feedback for the next attempt. Test classes are discovered by directory
convention (`.../integration/**`, `.../e2e/**`, `.../architecture/**`,
everything else counts as unit), not hardcoded, so this keeps working as
tests are added.

Architecture tests get their own stage rather than being folded silently
into "unit" specifically so their result is always visible on its own line
— including a reported test count of 0, which `run_stage` flags with an
explicit warning rather than letting it read as an ordinary pass. A
"PASS (Tests run: 0, ...)" is not the same claim as "the ArchUnit rules
were evaluated and none were violated," and the harness should never blur
that distinction for you.

Whoever orchestrates this loop from *inside* a Claude Code session —
instead of shelling out to `harness.sh` — must match that same behavior,
narrated inline in the conversation, not left to run silently:

- Run the baseline check first — `mvn compile`, then `mvn verify`, against
  the untouched repository — before invoking any agent or writing any code,
  and show its result. If it fails, that's the seed for attempt 1's
  "previous verification feedback," not "(none; this is the first attempt)".
- Show the exact prompt before each `harness-agent` attempt, not just a
  description of it.
- Run each attempt so its progress is visible as it happens — do not let it
  run as an unattended/backgrounded task the user can't see.
- Run verification in the same stages, in the same order, each as its own
  visible command with its own reported result before moving to the next
  ("Running unit tests... 30/30 pass. Moving on to architecture tests." is
  the expected shape) — never bundle everything into one `mvn verify` call
  and summarize it after the fact. Architecture tests are their own stage,
  not folded into "unit" — and a reported test count of 0 for that stage is
  worth calling out explicitly, not read as a clean pass.
- Independently verify the agent's own claim of success — never report
  "passed" on the agent's word; run the verification command yourself.
- Never truncate verification output before showing it (no piping through
  `tail` to shorten what the user sees) — show it in full, or hand over the
  log file, so results aren't taken on faith.
- On failure, state which stage failed and show the regenerated prompt —
  including the spliced-in verification feedback — that the next attempt
  will receive.

This is a repository rule, not a one-off preference: it applies to every
harness run in this repo, regardless of which session or agent is driving
it.

After it passes, inspect:

    git diff
    git status

Then run mutation testing:

    ./mvnw test-compile org.pitest:pitest-maven:mutationCoverage

Do not let the agent modify the verification configuration during this first
experiment.

## Locked tests

A feature can ship with a `<feature-file>.locked-tests` manifest next to its
spec — one repo-relative test file path per line. Those files are meant to
be pre-written and committed as the acceptance oracle *before* any agent
attempt runs. After each attempt, the harness reverts any changes to files
on that list (`git checkout --`) before running verification, and — if it
had to revert anything — prepends a note to the next attempt's feedback
naming the files and reminding the agent they're fixed.

This exists so the agent implementing a feature can't get to green by
loosening or rewriting the tests that define correctness. It also removes
the failure mode where an agent writes both the implementation and its
tests in one pass and encodes the same misunderstanding into both — a
locked, pre-committed test suite is judging the implementation, not
co-evolving with it.

The manifest mechanism only works if the listed files are already committed
with their intended (correct) content before the loop starts — a revert
restores from the git index/HEAD, not from some separate "golden" copy.
`docs/features/feature-02-prevent-overlapping-rentals.locked-tests` is the
first feature using this.
