# Baki Notes — বর্তমান বাস্তবায়ন ও অবস্থা

এই নথিটি v1.0.5-এর অবস্থা বলে। বিস্তারিত বাগ-ফিক্সের তালিকা `BUGFIX_BN.md`-তে এবং কাজের ছক `GITHUB_TASK_STATUS_BN.md`-তে আছে।

## বাস্তবায়িত
1. নোট ও কাজ: তৈরি, সম্পাদনা, পিন, আর্কাইভ, ট্র্যাশ, পুনরুদ্ধার, সম্পন্ন চিহ্ন, priority, tags, list।
2. Revision history দেখা।
3. একবারের, দৈনিক ও সাপ্তাহিক reminder; তারিখ-সময় বাছাই, বন্ধ করা, এবং notification ট্যাপে নোট খোলা।
4. কাজের ক্রম: up/down ও TASKS view-তে long-press drag-and-drop।
5. Basic Org-mode `.org` import/export, pinned ও archived অবস্থাসহ। এটি পূর্ণ Org parser বা live sync নয়।
6. JSON backup ও restore (নোট, revision history এবং পাসওয়ার্ড চালু থাকলে ভল্ট)। পুরোনো JSON backup-ও import করা যায়।
7. পাসওয়ার্ড লক, ভুল চেষ্টায় অপেক্ষার সময়, auto-lock, biometric unlock, recovery code, এনক্রিপ্টেড ভল্ট।
8. SQLCipher-এ encrypted Room database; key Android Keystore-এ আবৃত।
9. Home-screen widget।
10. GitHub Actions: unit test ও debug APK; tag (`v*`) দিলে signed release APK (secrets লাগে)।

## পরিধির বাইরে
- Google Tasks sync ও cloud sync।
- Org-mode live sync।

## যাচাইয়ের সীমা
এই কোড তৈরির পরিবেশে Android SDK ছিল না, তাই build, unit test ও ডিভাইসে QA সম্পন্ন হয়নি। প্রথম কাজ হলো `./gradlew test` ও `./gradlew assembleDebug` চালানো। পুরোনো database থেকে migration (v1 -> v2 -> v3) একটি আসল ডিভাইসে যাচাই করতে হবে।

## নিরাপত্তা বিষয়ক সতর্কতা
- পাসওয়ার্ড বা recovery code বদলালে পুরোনো recovery code ও biometric enrollment বাতিল হয়। পাসওয়ার্ড বদলানোর পর নতুন encrypted backup তৈরি করুন।
- পাসওয়ার্ড না থাকলে backup JSON হিসেবে সাধারণ লেখায় থাকে।
- Keystore key হারালে স্থানীয় encrypted database আর পুনরুদ্ধার করা যায় না। অ্যাপ তখন পুনরুদ্ধারের পর্দা দেখায়।
- Database key পাসওয়ার্ডের সঙ্গে জোড়া নয়; কারণ `BUGFIX_BN.md`-তে লেখা আছে।
