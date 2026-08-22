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
#
# Transparency contract for this repo: verification always runs as
# discrete, fail-fast stages (compile, unit, integration, e2e, then the
# full `mvn verify` as the authoritative gate CLAUDE.md names), and every
# stage prints its own result before the next stage runs. Anyone
# orchestrating this loop from inside a Claude Code session instead of via
# this script must match the same behavior — see harness/README.md.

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

# Prefer the Maven wrapper if the repo has one; fall back to a global mvn.
if [[ -x "$REPO_ROOT/mvnw" ]]; then
  MVN_CMD="./mvnw"
else
  MVN_CMD="mvn"
fi

# Discover test classes by directory convention under src/test/java, so
# stages stay generic instead of hardcoding class names:
#   .../integration/**  -> integration tests
#   .../e2e/**           -> e2e tests
#   .../architecture/**  -> architecture tests (ArchUnit) — its own stage,
#                           never silently folded into "unit"
#   everything else      -> unit tests
discover_classes() {
  local filter="$1" # "integration", "e2e", "architecture", or "unit"
  local all
  all="$(find "$REPO_ROOT/src/test/java" -name '*.java' 2>/dev/null \
    | sed -e "s#^$REPO_ROOT/src/test/java/##" -e 's#/#.#g' -e 's#\.java$##')"
  case "$filter" in
    integration) echo "$all" | grep '\.integration\.' || true ;;
    e2e) echo "$all" | grep '\.e2e\.' || true ;;
    architecture) echo "$all" | grep '\.architecture\.' || true ;;
    unit) echo "$all" | grep -v '\.integration\.' | grep -v '\.e2e\.' | grep -v '\.architecture\.' || true ;;
  esac
}

STAGE_OUTPUT=""

# Runs one verification stage and prints its own result before returning.
# $1 = human label, $2 = maven goal args (e.g. "compile" or "test -Dtest=Foo,Bar")
run_stage() {
  local label="$1"
  local goal_args="$2"
  echo
  echo "--- Stage: ${label} ---"
  echo "Running: $MVN_CMD $goal_args"
  set +e
  local out
  out="$(cd "$REPO_ROOT" && eval "$MVN_CMD $goal_args" 2>&1)"
  local status=$?
  set -e
  echo "$out"

  local result_line
  result_line="$(echo "$out" | grep -E '^\[INFO\] Tests run: [0-9]+, Failures' | tail -1)"

  if [[ $status -eq 0 ]]; then
    if [[ -n "$result_line" ]]; then
      echo ">>> ${label}: PASS (${result_line#*\[INFO\] })"
      if [[ "$result_line" == *"Tests run: 0,"* ]]; then
        echo ">>> WARNING: ${label} reported 0 tests run. A vacuous pass can hide"
        echo ">>> rules/assertions that never actually executed — don't take this"
        echo ">>> as a clean bill of health without checking why the count is 0."
      fi
    else
      echo ">>> ${label}: PASS"
    fi
  else
    echo ">>> ${label}: FAIL"
    STAGE_OUTPUT="$out"
  fi
  return $status
}

BASELINE_STATUS="$(cd "$REPO_ROOT" && git status --short || true)"

echo "=== HARNESS START ==="
echo "Feature: $FEATURE"
echo "Baseline git status: ${BASELINE_STATUS:-(clean)}"

echo
echo "=== BASELINE CHECK (before any agent attempt) ==="
echo "Running mvn compile, then mvn verify, against the repository exactly as"
echo "found — this distinguishes what the repo already looked like going in"
echo "from what a given attempt breaks."

baseline_failed=""
BASELINE_OUTPUT=""

if ! run_stage "Baseline: Compilation" "compile"; then
  baseline_failed="Compilation"
  BASELINE_OUTPUT="$STAGE_OUTPUT"
fi

if [[ -z "$baseline_failed" ]]; then
  if ! run_stage "Baseline: Full verification" "verify"; then
    baseline_failed="Full verification"
    BASELINE_OUTPUT="$STAGE_OUTPUT"
  fi
else
  echo
  echo "--- Stage: Baseline: Full verification --- (skipped; baseline compilation already failed)"
fi

FEEDBACK="(none; this is the first attempt)"
if [[ -n "$baseline_failed" ]]; then
  echo
  echo "Baseline ${baseline_failed} failed before any agent attempt ran. This is"
  echo "the repository's starting state, not something an attempt broke; it will"
  echo "be given to attempt 1 as its 'previous verification feedback'."
  FEEDBACK="Baseline verification (run against the unmodified repository, before any
agent attempt) failed at stage: ${baseline_failed}. This is the starting
state of the repository, not something a previous attempt broke — it is
the reason this feature needs work. Treat it as ground truth.

$(echo "$BASELINE_OUTPUT" | tail -c 12000)"
else
  echo
  echo "Baseline: PASS (compile and full verify both succeeded before any attempt)."
fi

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

  echo "--- prompt sent to the agent ---"
  echo "$HARNESS_PROMPT"
  echo "---------------------------------"

  export FEATURE_SPEC
  export REPO_ROOT
  export HARNESS_PROMPT

  echo
  echo "=== RUNNING AGENT (attempt ${attempt}) ==="
  if ! (cd "$REPO_ROOT" && eval "$AGENT_CMD"); then
    agent_status=$?
    echo "Agent command failed with exit code ${agent_status}."
    exit "$agent_status"
  fi
  echo "Agent attempt ${attempt} finished."

  echo
  echo "=== LOCKED TEST CHECK ==="
  LOCKED_MANIFEST="${FEATURE_SPEC%.md}.locked-tests"
  RESTORED_NOTE=""
  if [[ -f "$LOCKED_MANIFEST" ]]; then
    while IFS= read -r locked_path; do
      [[ -z "$locked_path" ]] && continue
      if [[ -n "$(cd "$REPO_ROOT" && git status --porcelain -- "$locked_path")" ]]; then
        echo "Locked test file was modified; reverting: $locked_path"
        (cd "$REPO_ROOT" && git checkout -- "$locked_path")
        RESTORED_NOTE="${RESTORED_NOTE}- $locked_path
"
      fi
    done < "$LOCKED_MANIFEST"
  else
    echo "(no locked-tests manifest for this feature)"
  fi

  echo
  echo "=== VERIFICATION (staged) ==="

  stage_failed=""
  STAGE_OUTPUT=""

  if ! run_stage "Compilation" "compile"; then
    stage_failed="Compilation"
  fi

  if [[ -z "$stage_failed" ]]; then
    unit_classes="$(discover_classes unit | paste -sd, -)"
    if [[ -n "$unit_classes" ]]; then
      if ! run_stage "Unit tests" "test -Dtest=$unit_classes"; then
        stage_failed="Unit tests"
      fi
    else
      echo
      echo "--- Stage: Unit tests --- (none found, skipping)"
    fi
  fi

  if [[ -z "$stage_failed" ]]; then
    architecture_classes="$(discover_classes architecture | paste -sd, -)"
    if [[ -n "$architecture_classes" ]]; then
      if ! run_stage "Architecture tests (ArchUnit)" "test -Dtest=$architecture_classes"; then
        stage_failed="Architecture tests"
      fi
    else
      echo
      echo "--- Stage: Architecture tests (ArchUnit) --- (none found, skipping)"
    fi
  fi

  if [[ -z "$stage_failed" ]]; then
    integration_classes="$(discover_classes integration | paste -sd, -)"
    if [[ -n "$integration_classes" ]]; then
      if ! run_stage "Integration tests" "test -Dtest=$integration_classes"; then
        stage_failed="Integration tests"
      fi
    else
      echo
      echo "--- Stage: Integration tests --- (none found, skipping)"
    fi
  fi

  if [[ -z "$stage_failed" ]]; then
    e2e_classes="$(discover_classes e2e | paste -sd, -)"
    if [[ -n "$e2e_classes" ]]; then
      if ! run_stage "E2E tests" "test -Dtest=$e2e_classes"; then
        stage_failed="E2E tests"
      fi
    else
      echo
      echo "--- Stage: E2E tests --- (none found, skipping)"
    fi
  fi

  if [[ -z "$stage_failed" ]]; then
    if ! run_stage "Full verification (authoritative)" "verify"; then
      stage_failed="Full verification"
    fi
  else
    echo
    echo "--- Stage: Full verification (authoritative) --- (skipped; an earlier stage failed)"
  fi

  if [[ -z "$stage_failed" ]]; then
    echo
    echo "=== HARNESS SUCCESS (attempt ${attempt}/${MAX_ATTEMPTS}) ==="
    echo "Compilation, unit, architecture, integration, e2e, and full verification all passed."
    exit 0
  fi

  echo
  echo "=== VERIFICATION FAILED (attempt ${attempt}/${MAX_ATTEMPTS}) ==="
  echo "Failed at stage: ${stage_failed}"

  FEEDBACK="$(echo "$STAGE_OUTPUT" | tail -c 12000)"
  if [[ -n "$RESTORED_NOTE" ]]; then
    echo "Loop action: locked test file(s) were modified and have been reverted;"
    echo "the next attempt's feedback will call this out explicitly:"
    echo "$RESTORED_NOTE"
    FEEDBACK="You modified one or more locked test files in your previous attempt. They have
been reverted to their required contents and must not be edited:
${RESTORED_NOTE}
These files encode the acceptance criteria; treat a compile or assertion
failure against them as a bug in the main code, not the test.

$FEEDBACK"
  fi

  if (( attempt < MAX_ATTEMPTS )); then
    echo "Loop action: retrying — attempt $((attempt + 1))/${MAX_ATTEMPTS} will receive the"
    echo "${stage_failed} failure above as its 'Previous verification feedback'."
  fi
done

echo
echo "=== HARNESS FAILED ==="
echo "Maximum attempts reached without a passing verification run."
exit 1
