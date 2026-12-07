# Baki Notes

**Author / Developer:** Mahidul Islam Abdul Baki  
**Application:** Baki Notes  
**Version:** 1.0.0  
**Platform:** Native Android (Kotlin + Jetpack Compose)

A newly authored Android notes and task manager. This repository is an independent implementation. It does not contain source files, branding, logos, screenshots, or copied implementation code from the two reference archives.

## Implemented features
- Local notes and tasks stored in Room / SQLite
- Create and edit note/task records
- Search across title, body, tags and list name
- Tags and user-defined list/folder labels
- Pin, archive, trash, restore and permanent delete
- Task completion and three priority levels
- Revision history viewer with previous snapshots and timestamps
- JSON backup export and import
- Basic Org-mode `.org` import/export (TODO/DONE, priority, tags, list headings, title and body)
- Task reordering with up/down controls and long-press drag-and-drop in the Tasks view
- One-time, daily and weekly reminder scheduling through WorkManager and Android notifications
- Home-screen widget with active item count
- Light and dark appearance toggle
- Android share-to-app text intent
- Bengali-first UI
- Room repository / ViewModel / Compose separation
- SQLCipher encrypted Room database with Android Keystore-wrapped database key
- Password gate, exponential failed-attempt throttling, foreground auto-lock and screenshot protection
- Password change and one-time recovery-code reset flow
- Android Keystore-backed BiometricPrompt unlock with password fallback
- AES-256-GCM encrypted private vault and encrypted backup export

## Build
1. Install Android Studio (current stable) and JDK 17.
2. Open this folder in Android Studio.
3. Allow Gradle sync and Android SDK installation (API 35).
4. Run the `app` configuration on an Android 8.0+ device or emulator.

Command line:
```bash
./gradlew test
./gradlew assembleDebug
```
The generated debug APK is at `app/build/outputs/apk/debug/app-debug.apk`.

## Backup and privacy
Normal Notes/Tasks data is stored in a SQLCipher-encrypted Room database. Its random database passphrase is wrapped by Android Keystore. When the app password is active and unlocked, backup export uses AES-256-GCM `.bakinotes.enc`; legacy plaintext JSON backups remain importable. If no app password is configured, export remains plaintext JSON. Android Auto Backup is disabled to avoid restoring a wrapped database key without its Keystore key. See `SECURITY_CHANGELOG_BN.md` for migration, recovery and device-security limitations.

## Feature boundaries
This independent release implements local notes and tasks, one-time and recurring reminders with a date/time picker, revision history, basic Org-mode interchange (including pinned and archived state), task up/down and drag-and-drop ordering, a home-screen widget, SQLCipher database encryption, password/recovery/biometric security and an encrypted vault and backup (notes, history and vault). Google Tasks and cloud sync are out of scope for this project.

## Dependencies
This project uses AndroidX, Jetpack Compose, Room, DataStore, WorkManager and Gson. Their own upstream license notices remain applicable to those third-party dependencies. No third-party source implementation is vendored into this repository.

## GitHub Actions CI/CD

- Push বা pull request to `main`: unit tests চালায় এবং Debug APK artifact প্রকাশ করে।
- `v*` Git tag push: signing secrets দিয়ে signed Release APK তৈরি করে, SHA-256 checksum বানায় এবং APK-সহ GitHub Release প্রকাশ করে।
- Release setup, required secrets এবং commands-এর জন্য `GITHUB_CICD_SETUP_BN.md` দেখুন।

## Publishing on GitHub
Create an empty GitHub repository, unzip this project, then:
```bash
git init
git add .
git commit -m "Initial Baki Notes release"
git branch -M main
git remote add origin https://github.com/YOUR-USERNAME/baki-notes.git
git push -u origin main
```

See `LICENSE` for the project owner's proprietary terms.

## Security features

Settings থেকে ৮+ অক্ষরের app password চালু করুন। App background-এ গেলে auto-lock হয়; manual lock এবং fingerprint/strong biometric unlock-ও আছে। Password change ও Recovery Code reset করা যায়। Recovery Code তৈরি করে নিরাপদ অফলাইন স্থানে রাখুন। Normal Notes/Tasks Room database SQLCipher দিয়ে encrypted; database key Android Keystore-এ wrapped থাকে। Encrypted Vault ও password-enabled backup AES-256-GCM ব্যবহার করে। পুরোনো plaintext Room database-এর one-time SQLCipher migration path রয়েছে। বিস্তারিত ও সীমাবদ্ধতা `SECURITY_CHANGELOG_BN.md`-এ।

**Release সতর্কতা:** সোর্স কোড সম্পূর্ণ, কিন্তু এই তৈরি পরিবেশে Android SDK ছিল না, তাই APK build, unit test, Room migration ও device QA চালানো হয়নি। Release-এর আগে Android Studio বা clean CI-তে `./gradlew test` ও `./gradlew assembleDebug` চালান। Signed release-এর জন্য `bash scripts/create-release-keystore.sh` চালান; এটি keystore বানিয়ে GitHub Secrets যোগ করে। keystore কখনো repository-তে commit করবেন না (`.gitignore` তা আটকায়)।
