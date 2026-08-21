# Feature 01: Return a rental car

Implement the ability to return a car for a RESERVED rental.

Acceptance criteria:

1. `POST /rentals/{id}/return` changes a RESERVED rental to RETURNED.
2. The response is HTTP 200 and contains status `RETURNED`.
3. Returning an already RETURNED rental returns HTTP 409.
4. The `updatedAt` timestamp changes when the return occurs.
5. An unknown rental returns HTTP 404.
6. Existing CRUD behavior remains unchanged.

Implementation constraints:

- Keep the existing Controller -> Service -> Repository architecture.
- Add tests for the new behavior.
- Do not refactor unrelated code.
