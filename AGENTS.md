# Coding Agent Contract

This repository is a harness-engineering training project.

## Source of truth

The executable verification suite is authoritative. Markdown explains intent; tests and checks decide correctness.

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

## Agent loop

1. Read the feature specification.
2. Inspect the existing implementation and tests.
3. Make a minimal implementation.
4. Run the cheapest relevant checks first.
5. Run full verification before finishing.
6. If verification fails, use the failure output as feedback and fix the implementation.
7. Report exactly what changed and what verification passed.
