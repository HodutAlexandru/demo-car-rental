# Car Rental Service

A small Spring Boot CRUD service for managing car rentals.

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

## Architecture

Controller -> Service -> Repository. Controllers do not depend on
repositories. JPA entities live in the `rental` package. Constructor
injection only. Database changes go through Flyway migrations.

## Verification layers

### 1. Compile

    mvn compile

### 2. Checkstyle

Runs automatically during `verify`.

    mvn checkstyle:check

### 3. Unit tests

    mvn test

### 4. Integration tests

`RentalRepositoryIntegrationTest` uses a real PostgreSQL Testcontainer.

### 5. End-to-end HTTP test

`RentalApiE2ETest` starts the application and exercises the REST API over HTTP
against PostgreSQL.

### 6. Architecture

`ArchitectureTest` enforces Controller -> Service -> Repository boundaries.

### 7. Full verification

    mvn verify

### 8. Mutation testing

    mvn test-compile org.pitest:pitest-maven:mutationCoverage

The mutation threshold is 80%.

## Running locally

Requirements:

- JDK 21
- Docker
- Maven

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

## Manual API exploration

See `flows/rentals.http` for example requests against the running service.
