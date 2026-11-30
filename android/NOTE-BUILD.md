# B Cash - build notes

Built from the uploaded project with these changes:

1. App name: `B Cash` (user app), `B Cash Admin` (admin app). New adaptive launcher icon.
2. The `com.google.gms.google-services` Gradle plugin is commented out in
   `app/build.gradle.kts` and `admin/build.gradle.kts`, because the zip had no
   `google-services.json`. Without it Firebase cannot initialise.
   - The user app now opens straight to the expense screen in local mode
     (SMS parsing, monthly totals, import, delete all work offline).
   - The admin app shows a "needs Firebase config" screen.

## To enable login, cloud sync and the admin dashboard
1. Create/choose your Firebase project (Auth: email/password, Firestore).
2. Put `google-services.json` in `app/` and `admin/`.
3. Uncomment the google-services plugin line in both `build.gradle.kts` files.
4. Rebuild.
5. Deploy `firestore.rules` (already in the project) and create a document in
   `admins/<uid>` for each admin account.
