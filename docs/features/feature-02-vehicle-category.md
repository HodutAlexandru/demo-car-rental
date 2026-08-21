# Feature 02: Add vehicle category

Add a required vehicle category to rentals.

Acceptance criteria:

1. Category values are ECONOMY, STANDARD, PREMIUM.
2. New rentals require a category.
3. Category is persisted in PostgreSQL.
4. Create and update responses expose category.
5. Existing rentals cannot silently receive a random category.
6. Invalid category input returns HTTP 400.
7. Existing CRUD behavior remains unchanged.

Implementation constraints:

- Add a Flyway migration; never modify V1.
- Keep Controller -> Service -> Repository.
- Add unit, integration, and E2E coverage.
- Make the smallest coherent change.
