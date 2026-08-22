# Coding Agent Contract

This repository is a harness-engineering training project.

## Source of truth

The executable verification suite is authoritative. Markdown explains intent; tests and checks decide correctness.

## Entry point

Every feature request against this repository goes through `harness/harness.sh`, not direct hand-editing by whoever is orchestrating the work (human or assistant). This applies regardless of which assistant or tool is doing the orchestrating — it is a property of the repository, not a preference of any one operator.

- Each attempt is a fresh agent invocation with no memory of prior attempts. Only the harness's captured verification failure output carries forward, spliced into the next attempt's prompt.
- The orchestrator runs the real verification command itself between attempts and does not trust an agent's self-reported "tests pass" or "done."
- If a check the harness relies on cannot run in the current environment (for example, Docker being unavailable for Testcontainers-backed tests), that must be stated explicitly, and correctness for anything that check would have covered must be verified some other concrete way — not assumed.
- See `harness/README.md` for how to plug a specific coding-agent CLI in via `--agent-cmd`.
- The `harness-agent` custom subagent (`.claude/agents/harness-agent.md`) is the coding-agent role this loop drives when run from within Claude Code.

## Architecture

- Controller -> Service -> Repository.
- Controllers must not depend on repositories.
- Database changes must use Flyway migrations.
- JPA entities stay in the rental package.
- Constructor injection only.
- Do not introduce unrelated dependencies or abstractions.

## Change discipline

- Make the smallest change that satisfies the feature.
- Do not refactor unrelated code.
- Do not weaken or delete tests.
- Do not change verification rules to make a feature pass.
- Do not modify existing Flyway migrations; add a new migration instead.
- Preserve existing API behavior unless the feature explicitly changes it.

## Verification

Before declaring work complete, run:

    ./mvnw verify

For database-backed tests Docker must be available.

For mutation testing run:

    ./mvnw test-compile org.pitest:pitest-maven:mutationCoverage

A feature is complete only when the relevant tests and the full verification command pass.

`mvn verify` runs architecture (ArchUnit) checks as part of the suite — do
not skip or ignore that class. `ArchitectureTest` reports "Tests run: 0" as
a normal quirk of how ArchUnit's JUnit 5 rules surface to Surefire; that is
not the same thing as "the rules were not evaluated," but treat a 0 count
there as something to notice and account for, not a result to wave past
without registering what it does and doesn't tell you.

`harness.sh` runs verification as discrete stages — compile, unit,
architecture, integration, e2e, then the full `mvn verify` — each reported
before the next runs; see `harness/README.md`. Follow the same shape when
verifying your own work.

## Agent loop

1. Establish the baseline first: run `mvn compile`, then `mvn verify`, against
   the repository as you found it, before reading the spec or touching any
   code. This tells you whether the repo is already broken going in (for
   example, locked tests already written against a contract the main code
   doesn't implement yet) versus something a change you make breaks. `harness.sh`
   does this automatically before attempt 1 and seeds the first attempt's
   "previous verification feedback" with the result — but do it yourself too
   whenever you're not sure that already happened (e.g. orchestrating a loop
   by hand from inside a Claude Code session).
2. Read the feature specification.
3. Inspect the existing implementation and tests.
4. Make a minimal implementation.
5. Run the cheapest relevant checks first.
6. Run full verification before finishing.
7. If verification fails, use the failure output as feedback and fix the implementation.
8. Report exactly what changed and what verification passed.
