#!/usr/bin/env bash
#
# Minimal harness-engineering loop.
#
# The harness deliberately does NOT implement features itself.
# It gives a coding agent a feature spec, lets the agent edit the repo,
# runs the executable verification contract, and feeds failures back.
#
# Usage:
#   harness/harness.sh --agent-cmd 'YOUR_AGENT_COMMAND' \
#       --feature docs/features/feature-02-prevent-overlapping-rentals.md --max-attempts 5
#
# The agent command receives the feature file path in FEATURE_SPEC, the
# repository root in REPO_ROOT, and the generated prompt in HARNESS_PROMPT.
#
# Your agent command should edit the current repository and return when it
# believes the implementation is complete.

set -euo pipefail

AGENT_CMD=""
FEATURE=""
MAX_ATTEMPTS=5

while [[ $# -gt 0 ]]; do
  case "$1" in
    --agent-cmd)
      AGENT_CMD="$2"
      shift 2
      ;;
    --feature)
      FEATURE="$2"
      shift 2
      ;;
    --max-attempts)
      MAX_ATTEMPTS="$2"
      shift 2
      ;;
    *)
      echo "Unknown argument: $1" >&2
      exit 2
      ;;
  esac
done

if [[ -z "$AGENT_CMD" ]]; then
  echo "--agent-cmd is required" >&2
  exit 2
fi

if [[ -z "$FEATURE" ]]; then
  echo "--feature is required" >&2
  exit 2
fi

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
FEATURE_SPEC="$REPO_ROOT/$FEATURE"

if [[ ! -f "$FEATURE_SPEC" ]]; then
  echo "Feature spec not found: $FEATURE_SPEC"
  exit 2
fi

BASELINE_STATUS="$(cd "$REPO_ROOT" && git status --short || true)"

echo "=== HARNESS START ==="
echo "Feature: $FEATURE"
echo "Baseline git status: ${BASELINE_STATUS:-(clean)}"

FEEDBACK="(none; this is the first attempt)"

for ((attempt = 1; attempt <= MAX_ATTEMPTS; attempt++)); do
  echo
  echo "=== AGENT ATTEMPT ${attempt}/${MAX_ATTEMPTS} ==="

  HARNESS_PROMPT="$(cat <<EOF
You are implementing one feature in a small Spring Boot car-rental repository.

Read:
- CLAUDE.md
- $FEATURE

You must make a minimal, surgical implementation.
Do not modify tests merely to make them pass.
Do not weaken verification rules.
Do not refactor unrelated code.

Previous verification feedback:
$FEEDBACK

Inspect the repository, implement the feature, and stop when you believe it
is ready for verification. The harness will run the verification command.
EOF
)"

  export FEATURE_SPEC
  export REPO_ROOT
  export HARNESS_PROMPT

  if ! (cd "$REPO_ROOT" && eval "$AGENT_CMD"); then
    agent_status=$?
    echo "Agent command failed with exit code ${agent_status}."
    exit "$agent_status"
  fi

  echo
  echo "=== VERIFICATION ==="
  set +e
  VERIFY_OUTPUT="$(cd "$REPO_ROOT" && ./mvnw verify 2>&1)"
  verify_status=$?
  set -e
  echo "$VERIFY_OUTPUT"

  if [[ $verify_status -eq 0 ]]; then
    echo
    echo "=== HARNESS SUCCESS ==="
    echo "Full Maven verification passed."
    exit 0
  fi

  FEEDBACK="$(echo "$VERIFY_OUTPUT" | tail -c 12000)"
  echo
  echo "Verification failed; feeding the failure back to the agent."
done

echo
echo "=== HARNESS FAILED ==="
echo "Maximum attempts reached without a passing verification run."
exit 1
