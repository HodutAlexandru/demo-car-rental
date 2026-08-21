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

After it passes, inspect:

    git diff
    git status

Then run mutation testing:

    ./mvnw test-compile org.pitest:pitest-maven:mutationCoverage

Do not let the agent modify the verification configuration during this first
experiment.
