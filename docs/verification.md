# Verification checklist

Use disposable test accounts and fictional records. Check the normal build separately from the portable demo.

## Android

- Run unit tests, assemble debug and run Android lint. Verify the package opens on an API 26 phone and a current Android tablet. Check large fonts, narrow widths and both themes.
- In the demo, open the dashboard. The initial sample has ten students, six present, one absent and three unmarked. Mark a student excused. Confirm that unmarked falls by one and absent stays unchanged.
- Change an existing mark on an earlier date. Check that there is still only one row per student and day. Verify that a future date cannot be selected.
- Filter a class, bulk mark remaining students, and confirm the other class stays unchanged. Check duplicate roll rejection within a class.
- Flag a student, add a dated check-in, complete it and reopen it. Sign out and check that the demo resets.

## Supabase staging

1. Register two teachers A and B and one administrator. Confirm their email addresses. Before approval, verify that sign-in cannot open a roster. Confirm an unauthenticated request cannot read any school table.
2. Approve each account using its actual verified UUID. Try to insert or modify a staff row as a teacher. The database must reject the request.
3. A adds a student, an absence and a note. Verify persistence after restarting the app. B must see none of A's rows, even through direct Data API requests using B's own session. B must be unable to create marks or check-ins for A's student.
4. Verify the admin sees both rosters. Have A mark a student absent while the admin has a stale roll sheet. Bulk filling the remaining marks as admin must preserve A's absence.
5. Set A inactive. Refresh as A and verify that access ends. Check password reset using a recovery code, an invalid code and an expired code.
6. Verify opt-in notifications with a due follow-up. Test denial, sign-out cancellation and an offline device. Lock-screen text must omit student information.
7. Review server policies and retention requirements before production deployment.
