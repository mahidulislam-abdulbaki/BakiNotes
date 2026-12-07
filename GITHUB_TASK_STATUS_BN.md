# Baki Notes — কাজের অবস্থা

এই তালিকাটি বর্তমান source tree, test source ও workflow configuration পর্যালোচনা করে তৈরি। **কোডে থাকা** মানেই Android build/device-এ সফলভাবে যাচাই হয়েছে—এমন নয়।

## সোর্সে বাস্তবায়িত
- [x] Room-এ নোট ও কাজ সংরক্ষণ
- [x] নোট/কাজ তৈরি, সম্পাদনা ও লোকাল সার্চ
- [x] পিন, আর্কাইভ, ট্র্যাশ, রিস্টোর ও স্থায়ীভাবে মুছে ফেলা
- [x] ট্যাগ, লিস্ট/ফোল্ডার, কাজ সম্পন্ন ও priority
- [x] Revision History viewer
- [x] একবারের, দৈনিক ও সাপ্তাহিক reminder scheduling; তারিখ/সময় বাছাই, বন্ধ করা এবং notification ট্যাপে নোট খোলা
- [x] JSON backup import/export
- [x] Basic Org-mode `.org` import/export
- [x] Task ordering: up/down controls এবং TASKS view-তে long-press drag-and-drop; ক্রম আলাদা sortOrder কলামে (DB v2 migration)
- [x] Dark mode preference saved locally
- [x] Share-to-note text intent opens a new editable note
- [x] Home-screen widget with active count refreshed after data changes
- [x] App password gate, PBKDF2 verifier, failed-attempt backoff ও foreground auto-lock
- [x] SQLCipher-encrypted Room database এবং Android Keystore-wrapped database key
- [x] Legacy plaintext database migration path
- [x] AES-256-GCM encrypted private vault ও password-enabled backup export
- [x] Password change, recovery-code reset এবং biometric unlock source implementation
- [x] Screenshot/recents protection এবং Android Auto Backup disabled
- [x] GitHub Actions CI workflow: unit tests + debug APK artifact
- [x] Env-based release signing config এবং tag-triggered release workflow (secrets ছাড়া সই হয় না)

## অসম্পূর্ণ / বাহ্যিক সেটআপ বা বাস্তব ডিভাইস দরকার
- [ ] Signed release APK চালানো — `scripts/create-release-keystore.sh` চালিয়ে keystore ও GitHub Secrets তৈরি করতে হবে (কোড ও স্ক্রিপ্ট প্রস্তুত)
- [ ] Android SDK-সহ clean environment-এ Gradle build ও tests সফলভাবে চালানো (কোড প্রস্তুত, এখনো চালানো হয়নি)
- [ ] GitHub Actions-এ workflow run সফল হয়েছে কি না যাচাই
- [ ] SQLCipher legacy migration বাস্তব পুরোনো database-এ পরীক্ষা
- [ ] Android emulator/physical device-এ password/recovery/biometric/auto-lock/backup/notification/drag-drop QA
- [ ] Third-party dependency license/notice audit এবং প্রকাশের আগে চূড়ান্ত review
- [x] Org export/import-এ pinned ও archived অবস্থা (PROPERTIES drawer)
- [x] Share ও notification থেকে খোলা: single activity, onNewIntent
- [x] ভল্ট মোছার আগে নিশ্চিতকরণ

## যাচাইয়ের সীমাবদ্ধতা
এই কাজের পরিবেশে Android SDK এবং Gradle distribution cache নেই। আগে `./gradlew test` চালানোর চেষ্টা Gradle distribution download-এ DNS/network error-এ থেমেছিল। তাই এখানে APK build বা automated test success দাবি করা হচ্ছে না। GitHub Actions workflow ঠিক করা হয়েছে, কিন্তু GitHub-এ push/run না হওয়া পর্যন্ত সেটি যাচাইকৃত নয়।

## নিরাপত্তা সংক্রান্ত সতর্কতা
- Password change বা recovery reset-এর পর পুরোনো Recovery Code ও biometric enrollment বাতিল হয়; নতুন করে সেট করতে হবে।
- Password change-এর আগে তৈরি encrypted backup নতুন password দিয়ে decrypt নাও হতে পারে; password পরিবর্তনের পর নতুন backup নিন।
- Password চালু না থাকলে JSON backup plaintext থাকে।
- Android Keystore key হারালে (যেমন app data clear/uninstall) encrypted local database পুনরুদ্ধার করা নাও যেতে পারে।

## সিদ্ধান্ত রেকর্ড (v1.0.3)
- Database key পাসওয়ার্ডের সঙ্গে জোড়া হয়নি; কারণ ও ঝুঁকি `BUGFIX_BN.md`-তে আছে।
- পাসওয়ার্ড String-এর memory সীমাবদ্ধতা প্ল্যাটফর্মের, মেনে নেওয়া হয়েছে।
- [x] Reminder পুনরাবৃত্তি database-এ (v3), restore ও শুরুতে reminder পুনঃশিডিউল
- [x] Google Tasks ও cloud sync প্রকল্পের পরিধির বাইরে (বাদ)
