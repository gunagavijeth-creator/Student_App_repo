# Present

**School Dropout Tracking and Follow-up System** is a native Android app for teachers. A teacher can record attendance, find students who may need support, and schedule the next conversation. The app uses the school day in India (Asia/Kolkata).

## Try a fictional class

Open this directory in Android Studio with JDK 21, Android SDK Platform 37 and Build Tools 36.0.0. Install any missing SDK components when prompted. Select the app debug variant and run on Android 8.0 or newer. Tap **Open demo classroom**. No backend is needed for the sample class.

1. Open **Roll call**, choose a class and a date, and tap Present, Absent or Excused. A tap saves one record. Bulk marking preserves existing marks.
2. Check **Home** for totals, recent attendance, open reviews and due follow-ups.
3. Open **Students** to search by name or roll number. Select a student to see history, edit their record, add a manual review flag or record a conversation.
4. Open **Follow-ups** to complete or reopen actions. Tap the profile initial for the theme, sign-out and, with a live account, reminder settings.

Only use fictional records in the demo. Demo changes are in memory and reset on sign-out or process restart. The debug sample never reads school records. Release builds require live configuration and exclude the demo entry point.

## Build

Run from the repository root. On Windows, use `gradlew.bat` in place of `./gradlew`.

```sh
./gradlew :app:testDebugUnitTest :app:assembleDebug
./gradlew :app:lintDebug
```

The normal build uses Navigation Compose, Vico and WorkManager. A separate build option supports machines with only the core Android dependencies cached.

```sh
./gradlew --offline -PportableDemo=true :app:testDebugUnitTest :app:assembleDebug
```

The portable APK has the suffix `.demo`, disables server access and background reminders, and substitutes a Compose chart and in-memory tab navigation. Both builds share the same dashboard, data models, attendance forms and follow-up screens. The APK is generated under `app/build/outputs/apk/debug/`.

## Connect one school

Use a dedicated Supabase project per school. An approved admin can access all students in that project. An approved teacher can access only students they own. There is no shared roster between teachers in this version.

1. Apply [the migration](supabase/migrations/202612260001_present.sql) once in a fresh project's SQL Editor. Keep the public schema available to the Data API. Keep its maximum rows setting at 500 or higher for client pagination.
2. Enable email and password sign-in with email confirmation. In the **Reset password** email template include `{{ .Token }}` as the one-time code. The app verifies the code in the reset form. Configure a working mail provider before inviting staff.
3. Add the following entries to the ignored root `local.properties`, preserving any Android Studio SDK settings. The same names can be supplied through environment variables. Use only a publishable key. Never put a service role key, secret key or database password in the APK or Git.

```properties
SUPABASE_URL=https://YOUR_PROJECT_REF.supabase.co
SUPABASE_PUBLISHABLE_KEY=sb_publishable_REPLACE_ME
```

4. Sync and rebuild the default debug variant. Register a teacher and confirm their email. Verify the teacher's identity outside the app. A trusted school operator can then provision the confirmed user from the SQL Editor as follows.

```sql
insert into public.staff (id, display_name, role)
select id, 'Approved teacher name', 'teacher'
from auth.users
where email = 'teacher@example.org' and email_confirmed_at is not null;
```

Use `admin` only for authorized school-wide access. The registration form cannot set a role. To revoke database access set `public.staff.active` to false for the staff UUID. Have the user sign out on shared devices. Reassign students before deleting a staff account. Check [the verification checklist](docs/verification.md) with synthetic data before using real records.

## Attendance rules

The review window covers the latest 20 marked dates for each student. Three consecutive recorded absences trigger a review. A second trigger is attendance strictly below 75% with at least five counted marks. A teacher can also set or clear a manual flag. Excused days interrupt an absence streak and are excluded from the percentage. Missing marks never count as absences. Automatic flags clear when the rule no longer applies.

Percentages are rounded down for display. The dashboard plots up to seven recorded dates with at least one counted mark. The graph measures the percentage present among counted marks on each day. A flag prompts staff review. It does not predict withdrawal or determine eligibility for services.

## Design and data handling

- Kotlin and Material 3 screens observe a lifecycle-aware ViewModel. Domain calculations in [Models.kt](app/src/main/java/org/steadyschool/present/Models.kt) have JVM tests.
- The Supabase client uses HTTPS for Auth and PostgREST. It rotates refresh tokens under a mutex. DataStore holds an Android Keystore-encrypted refresh token and the theme preference. School records stay in process memory while signed in.
- Live edits require connectivity. On a connection interruption, refresh before resubmitting. Server policies limit access on every query. Reopening the app refreshes live data.
- Optional daily reminders use network-constrained periodic work. Android controls the actual timing. Notifications contain no names or attendance details.
- Review retention, backups, teacher access, device security and any local privacy obligations with the school before deployment. The app has no offline queue, audit log or automated parent messaging.
