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

    docs/features/feature-02-vehicle-category.md

Run your coding agent through `harness/harness.sh`.

Because different coding-agent CLIs have different syntax, pass the command
you normally use through `--agent-cmd`. The command can read:

- `$HARNESS_PROMPT`
- `$FEATURE_SPEC`
- `$REPO_ROOT`

Example shape:

    harness/harness.sh \
      --agent-cmd 'YOUR_AGENT_CLI ... "$HARNESS_PROMPT"' \
      --feature docs/features/feature-02-vehicle-category.md \
      --max-attempts 5

After it passes, inspect:

    git diff
    git status

Then run mutation testing:

    ./mvnw test-compile org.pitest:pitest-maven:mutationCoverage

Do not let the agent modify the verification configuration during this first
experiment.
