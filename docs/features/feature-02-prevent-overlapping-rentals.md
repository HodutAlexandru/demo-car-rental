# Feature 02: Prevent overlapping rentals for the same vehicle

Add a vehicle identifier and a rental date range to rentals, and prevent two
RESERVED rentals for the same vehicle from overlapping.

Acceptance criteria:

1. Rentals require `vehicleId` (non-blank string), `startDate`, and `endDate`
   (ISO-8601 dates, `YYYY-MM-DD`).
2. `endDate` must be strictly after `startDate`; violating this returns
   HTTP 400.
3. A rental occupies its vehicle from `startDate` (inclusive) through
   `endDate` (exclusive) — a new rental may start on the same date an
   existing rental for that vehicle ends.
4. Creating a rental whose date range overlaps an existing RESERVED rental
   for the same `vehicleId` returns HTTP 409 and does not persist the new
   rental.
5. A RETURNED rental never blocks new rentals for its vehicle, regardless of
   its original `endDate`.
6. Two concurrent requests to create overlapping rentals for the same
   vehicle must not both succeed — exactly one must be persisted. A
   race-prone application-level check alone is not sufficient; the guarantee
   must hold under concurrent writes.
7. Non-overlapping rentals for the same vehicle, and any rentals for
   different vehicles, succeed as before.
8. Existing CRUD and return behavior remains unchanged for rentals that
   don't overlap with anything.

Implementation constraints:

- Add a Flyway migration; never modify V1.
- Keep Controller -> Service -> Repository.
- Enforce the no-overlap invariant at the database level so it holds under
  concurrent writes, not only via an in-service check before insert.
- Translate the database-level conflict into an HTTP 409 response; do not
  let it surface as a 500.
- Add unit, integration, and E2E coverage, including a concurrency test that
  fires overlapping create requests in parallel and asserts exactly one
  succeeds.
- Make the smallest coherent change.
