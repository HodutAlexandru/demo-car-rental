# Car Rental Service — Harness Engineering Lab

A deliberately small Spring Boot CRUD service designed as a testbed for an
autonomous coding agent.

## Stack

- Java 21
- Spring Boot 3.5.3
- Maven
- PostgreSQL
- Flyway
- JUnit 5 / Mockito
- Testcontainers
- REST Assured
- ArchUnit
- Checkstyle
- PIT mutation testing

## Verification layers

### 1. Compile

    ./mvnw compile

### 2. Checkstyle

Runs automatically during `verify`.

    ./mvnw checkstyle:check

### 3. Unit tests

    ./mvnw test

### 4. Integration tests

`RentalRepositoryIntegrationTest` uses a real PostgreSQL Testcontainer.

### 5. End-to-end HTTP test

`RentalApiE2ETest` starts the application and exercises the REST API over HTTP
against PostgreSQL.

### 6. Architecture

`ArchitectureTest` enforces Controller -> Service -> Repository boundaries.

### 7. Full verification

    ./mvnw verify

### 8. Mutation testing

    ./mvnw test-compile org.pitest:pitest-maven:mutationCoverage

The mutation threshold is 80%.

## First run

Requirements:

- JDK 21
- Docker
- Maven (or generate/use the Maven Wrapper if you add it)

Run:

    mvn verify

If Docker is unavailable, unit/checkstyle/compile can still be used, but
Testcontainers integration/E2E tests cannot provide meaningful verification.

### Troubleshooting: Testcontainers can't find a valid Docker environment

If `mvn verify` fails at the Testcontainers stage with something like
`client version 1.32 is too old`, even though `docker version` shows a
recent daemon, the Docker socket is behind a proxy/shim that misreports its
API version during client negotiation. Force the version instead of letting
Testcontainers negotiate it:

    mvn verify -Dapi.version=1.44

This is a client-side workaround (`-Dapi.version` is a `docker-java`
property), not a project requirement — it's not baked into `pom.xml` because
it's specific to sandboxes with this kind of socket proxy, not something
every environment needs.

## Harness experiment

The harness is in `harness/harness.sh`.

It intentionally stays thin:

    feature specification
          ↓
       coding agent
          ↓
       repository
          ↓
     ./mvnw verify
          ↓
      PASS / FAIL
          ↓
    failure feedback
          ↓
       coding agent

Start with the feature:

    docs/features/feature-02-prevent-overlapping-rentals.md

The first experiment should be done in a clean git worktree.

The agent should be allowed to modify application code and tests needed to
implement the feature, but should not modify:

- `CLAUDE.md`
- `config/checkstyle/checkstyle.xml`
- `pom.xml`
- existing Flyway migrations

unless the feature specification explicitly requires it.

## Why there are two feature files

`feature-01-return-rental.md` is already implemented. It is a baseline example
of how requirements map to executable tests.

`feature-02-prevent-overlapping-rentals.md` is intentionally NOT implemented. It is the
first autonomous-agent challenge.

## Important experiment

Before trusting the harness, deliberately introduce small defects into the
application and confirm the verification layers catch them:

- wrong HTTP status
- missing validation
- broken Flyway column
- Controller -> Repository dependency
- formatting violation
- mutation not detected by tests

This proves that the harness has real feedback instead of merely producing a
large test suite.

## What is deliberately missing

This is V1. It does not yet contain:

- automatic PR creation
- multiple specialized agents
- long-term agent memory
- automatic test selection
- browser screenshots
- production observability
- sandboxed permissions

Those should be added only after the basic implement -> verify -> repair loop
works reliably.
