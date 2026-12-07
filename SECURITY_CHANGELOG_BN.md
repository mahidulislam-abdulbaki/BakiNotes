# Baki Notes — Security Update

## যুক্ত করা হয়েছে
1. App password gate: PBKDF2-HMAC-SHA256 (210,000 iterations), salted verifier; password plaintext সংরক্ষণ করা হয় না।
2. ভুল password বারবার দিলে ক্রমবর্ধমান delay/temporary lockout।
3. অ্যাপ foreground ছেড়ে গেলে auto-lock; manual lock-ও আছে।
4. Android `FLAG_SECURE` দিয়ে screenshot/recents preview block করা হয়েছে।
5. Normal Notes ও Tasks Room database SQLCipher দিয়ে at-rest encrypted।
6. SQLCipher database key random; Android Keystore AES-GCM key দিয়ে সেটি wrap করে রাখা হয়।
7. আগের plaintext Room database থাকলে প্রথম open-এ SQLCipher export migration চালানোর ব্যবস্থা; মূল database backup করে export যাচাইয়ের পর সরানো হয়।
8. Encrypted Vault-এ AES-256-GCM; প্রতিটি write-এ নতুন 96-bit IV।
9. Password change: পুরোনো password যাচাই করে vault নতুন derived key দিয়ে re-encrypt করা হয়।
10. Recovery code: 20-character high-entropy code; PBKDF2-HMAC-SHA256 দিয়ে derive করা key-তে vault key envelope encrypt করে রাখা হয়। Lock screen-এর Forgot Password flow-তে ব্যবহার করা যায়।
11. Fingerprint/strong biometric unlock: Android Keystore authentication-required key এবং BiometricPrompt CryptoObject ব্যবহার করে; biometric enrollment বদলালে key invalidated হয়। Password fallback থাকে।
12. Password পরিবর্তন/Recovery reset হলে পুরোনো biometric এবং recovery envelope বাতিল হয়; নতুন Recovery Code ও biometric enrollment করতে হবে।
13. Password unlock অবস্থায় JSON backup AES-256-GCM encrypted `.bakinotes.enc` ফাইলে export হয়; পুরোনো plaintext JSON import compatibility রাখা হয়েছে।
14. Android Auto Backup বন্ধ (`allowBackup=false`) রাখা হয়েছে, যাতে Keystore-wrapped DB key backup restore-এর সময় orphan না হয়।

## ব্যবহারকারীর জন্য জরুরি নির্দেশনা
- Password চালু করার পর Settings থেকে Recovery Code তৈরি করুন এবং কাগজে/বিশ্বস্ত password manager-এ অফলাইনে রাখুন। Code হারালে encrypted Vault/Recovery backup পুনরুদ্ধার সম্ভব নাও হতে পারে।
- Password পরিবর্তন বা recovery reset-এর পর নতুন Recovery Code তৈরি করুন; পুরোনো code বাতিল হয়।
- Encrypted backup বর্তমান app password-derived key-র সঙ্গে বাঁধা। Password পরিবর্তনের আগে backup export করে রাখলে সেটি নতুন password দিয়ে আর decrypt নাও হতে পারে; password পরিবর্তনের পরে নতুন encrypted backup নিন।
- Android biometric API-তে device-এর strong biometric (fingerprint বা device-supported equivalent) ব্যবহার হয়; device-এ biometric hardware/enrollment না থাকলে password ব্যবহার করুন।
- Database encryption at-rest সুরক্ষা দেয়; unlocked অবস্থায় rooted/compromised device, memory dump, malicious accessibility/service বা user-exported plaintext content-এর বিরুদ্ধে absolute protection নয়।

## Migration ও compatibility
- পুরোনো plaintext `baki_notes.db` থাকলে প্রথম SQLCipher open-এ encrypted copy তৈরি করে swap করার চেষ্টা হয়। Migration ব্যর্থ হলে app database open fail করে এবং original DB রেখে দেয়; user যেন পুরোনো database delete না করেন।
- প্রথম run-এর পরে Android app data clear/uninstall করলে local database key হারিয়ে data decrypt করা যাবে না।
- এই workspace-এ Android SDK/Gradle executable নেই; তাই source-level changes করা হলেও APK build, automated Android tests, SQLCipher migration execution এবং physical-device biometric QA যাচাই করা হয়নি। Release-এর আগে এগুলো চালানো আবশ্যক।
