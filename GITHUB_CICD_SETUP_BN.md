# Baki Notes — GitHub CI/CD সেটআপ

এই repository-তে দুটি GitHub Actions workflow আছে:

- `.github/workflows/android.yml`: `main` branch push, pull request এবং manual run-এ unit test চালায় ও Debug APK তৈরি করে।
- `.github/workflows/release.yml`: `v*` tag push হলে unit test চালায়, keystore দিয়ে Release APK sign করে, checksum তৈরি করে এবং APK-সহ GitHub Release প্রকাশ করে।

## ১. Debug CI চালানো

`main` branch-এ push বা `main`-এ pull request খুললেই CI চলবে। চাইলে GitHub → Actions → Android CI → Run workflow থেকেও চালানো যাবে।

সফল হলে Actions run-এর Artifacts অংশে `baki-notes-debug-apk-<run number>` নামে Debug APK পাবেন।

## ২. Release signing key তৈরি

Release signing key একবারই তৈরি করুন। একই app-এর পরবর্তী update-গুলোর জন্য একই keystore এবং alias ব্যবহার করতে হবে।

JDK 17, OpenSSL ও GitHub CLI ইনস্টল করে repository root থেকে চালান:

```bash
gh auth login
bash scripts/create-release-keystore.sh
```

স্ক্রিপ্টটি `baki-release.jks` তৈরি করে এবং GitHub CLI-তে login করা থাকলে এই চারটি repository secrets নিজে সেট করে:

- `BAKI_KEYSTORE_BASE64`
- `BAKI_KEYSTORE_PASSWORD`
- `BAKI_KEY_ALIAS`
- `BAKI_KEY_PASSWORD`

স্ক্রিপ্টটি ব্যবহার করতে না চাইলে GitHub repository → Settings → Secrets and variables → Actions → New repository secret-এ একই নামের চারটি secret হাতে যোগ করুন।

**অত্যন্ত গুরুত্বপূর্ণ:** `baki-release.jks` ও credentials file নিরাপদ offline/password-manager backup-এ রাখুন। এগুলো Git-এ commit করবেন না। Keystore হারালে একই signing identity দিয়ে app update প্রকাশ করা সম্ভব নাও হতে পারে। Password বা Base64 keystore কখনো chat, issue, log বা source file-এ দেবেন না।

## ৩. Version বাড়িয়ে Release tag push

`app/build.gradle.kts`-এ release-এর আগে `versionCode` বাড়ান এবং `versionName` আপডেট করুন। উদাহরণ:

```kotlin
versionCode = 7
versionName = "1.0.6"
```

তারপর commit ও tag push করুন:

```bash
git add app/build.gradle.kts
git commit -m "Prepare Baki Notes 1.0.6"
git push origin main

git tag v1.0.6
git push origin v1.0.6
```

Tag push করলে Release workflow চালু হবে। সফল হলে GitHub → Releases-এ `Baki Notes v1.0.6` প্রকাশিত হবে এবং সেখানে signed APK ও `.sha256` checksum সংযুক্ত থাকবে।

## ৪. Permission fix

Workflow-এ প্রতিবার `chmod +x ./gradlew` চালানো হয়। Repository-তেও executable bit স্থায়ীভাবে commit করুন:

```bash
git update-index --chmod=+x gradlew
git add .github/workflows/android.yml .github/workflows/release.yml
git add GITHUB_CICD_SETUP_BN.md
git commit -m "Configure Android CI and release pipeline"
git push origin main
```

যাচাই:

```bash
git ls-files --stage gradlew
```

সঠিক mode হবে `100755`।

## ৫. Release workflow-এর GitHub permission

Release workflow-এ শুধু `contents: write` দেওয়া হয়েছে, কারণ GitHub Release তৈরি করতে repository contents write permission লাগে। CI workflow-তে `contents: read`-ই যথেষ্ট।

## ৬. Build verification

এই workflow source-এ Android API 35, Build Tools 35.0.0 এবং JDK 17 ব্যবহার করে; এগুলো বর্তমান project configuration-এর সঙ্গে মেলে। এই ZIP প্রস্তুত করার সময় GitHub-hosted runner-এ workflow চালানো হয়নি। তাই প্রথম push-এর পর Actions log দেখে বাস্তব build/test success নিশ্চিত করতে হবে।

## Room KSP `Empty schema file` সমাধান

Room Gradle Plugin `2.6.1` যুক্ত করা হয়েছে এবং `room.schemaLocation`-এর পুরোনো সরাসরি KSP argument সরানো হয়েছে। এখন Room Gradle Plugin variant অনুযায়ী schema directory তৈরি করবে, যাতে Debug ও Release KSP একই schema JSON-এ write না করে। CI-তে `test` task `--max-workers=1` দিয়ে চালানো হয় অতিরিক্তভাবে parallel task race এড়াতে।

Room schema JSON ফাইলগুলো `app/schemas/`-এ generated হবে। এগুলো source control-এ commit করুন, বিশেষত migration history/auto-migration ব্যবহারের জন্য। কোনো schema JSON ফাইল খালি বা 0-byte হলে সেটি commit করবেন না; Room দিয়ে পুনরায় generate করে valid JSON commit করুন।
