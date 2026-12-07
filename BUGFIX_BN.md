# Baki Notes — বাগ ফিক্স ও সম্পূর্ণ করা ফিচার (v1.0.1 থেকে v1.0.4)

এই পরিবর্তনগুলো শুধু Baki Notes-এর জন্য। Android SDK ছাড়া এই পরিবেশে build বা test চালানো যায়নি; `./gradlew test` ও `./gradlew assembleDebug` দিয়ে যাচাই করুন।

## বাগ ফিক্স

### এডিটর ও UI
- **শেয়ার করা টেক্সট বারবার নোট হতো**: প্রতিবার unlock করলে একই টেক্সট নতুন নোট হতো। এখন একবারই ব্যবহার হয়।
- **Reminder/Trash চাপলে আনসেভ লেখা হারাত**: এডিটরের বর্তমান অবস্থাই এখন ব্যবহার হয়।
- **সিস্টেম Back চাপলে লেখা সেভ হতো না**: এখন Back-এও সেভ হয়।
- **Backup ও Org import/export নিঃশব্দে ব্যর্থ হতো**: এখন সফল বা ব্যর্থ হলে জানানো হয়।

### Reminder
- **WorkManager-এ নোটের লেখা plaintext থাকত**: এখন শুধু note id যায়; লেখা encrypted database থেকে পড়া হয়।
- **মুছে ফেলা বা সম্পন্ন নোটের reminder বাজত**: এখন মুছলে বা সম্পন্ন করলে reminder বাতিল হয়, এবং worker নিজেও এমন নোটের notification দেখায় না।
- **একই নোটে reminder জমত**: নির্দিষ্ট নামে unique work ব্যবহার হয়, নতুনটা পুরোনোটা replace করে।
- **লক স্ক্রিনে নোটের লেখা দেখা যেত**: notification-এর public version এখন সাধারণ লেখা।

### কাজের ক্রম (Task ordering)
- **ক্রম বদলালে `updatedAt` নষ্ট হতো**: "শেষ সম্পাদনার সময়" বদলে যেত। এখন ক্রম আলাদা `sortOrder` কলামে থাকে। ডাটাবেস v1 থেকে v2-তে migration যোগ হয়েছে।
- **Up/Down ও drag-এর ক্রম দৃশ্যের সঙ্গে মিলত না**: পিন করা কাজ আগে আসে, সেই নিয়ম সব জায়গায় একই।

### Backup ও Import
- **পুরোনো JSON backup import করলে crash হতে পারত**: nullable DTO দিয়ে পড়া হয়, পুরোনো ফরম্যাটে field না থাকলে default বসে।
- **পুরোনো backup নতুন সম্পাদনা overwrite করত**: একই id-র ডিভাইসের নোট backup-এর চেয়ে নতুন হলে সেটি রাখা হয়।

### Org-mode
- **body-র `*` দিয়ে শুরু লাইন নতুন heading হয়ে যেত**: Org-এর নিয়মে escape (`,*`) হয়, import-এ ফেরানো হয়।

### Security
- **Password change বা recovery reset-এ commit ব্যর্থ হলে vault আটকে যেতে পারত**: এখন ব্যর্থ হলে vault আগের key-তে ফিরিয়ে আনা হয়।
- **Vault ফাইল বদলের কোড দুই জায়গায় ছিল**: একটি `replaceVaultFile` helper-এ একত্র হয়েছে।
- **`decrypt`-এর off-by-one**: IV + tag-এর সমান আকারের envelope এখন বৈধ।

## সম্পূর্ণ করা ফিচার

- **Reminder-এর তারিখ ও সময় বাছাই**: আগের "১ মিনিট" ডেমো dialog-এর জায়গায় তারিখ, সময় ও পুনরাবৃত্তি (একবার / প্রতিদিন / সাপ্তাহিক) বাছাইয়ের dialog। অতীতের সময় নিষেধ।
- **Reminder বন্ধ করা**: নোটের reminder এখন পুরোপুরি মুছে ফেলা যায়।
- **Notification-এ ট্যাপ করলে নোট খোলা**: reminder-এর notification ট্যাপ করলে সরাসরি ওই নোটের এডিটর খোলে (unlock করা থাকলে বা unlock-এর পর)।
- **Signed release build**: `BAKI_KEYSTORE_*` environment variable থাকলে release APK সই হয়। `.github/workflows/release.yml` ট্যাগ (`v*`) দিলে GitHub Secrets থেকে সই করা APK বানায়।
- **Room schema export**: `schemas/` ফোল্ডারে schema সংরক্ষিত হয়।

## এখনো বাকি (বাইরের সেটআপ বা সিদ্ধান্ত লাগে)

- **Signed release চালানো**: keystore তৈরি করে GitHub Secrets-এ যোগ করতে হবে।
- **Clean build, device QA, legacy database migration পরীক্ষা**: Android SDK ও ডিভাইসে করতে হবে।
- **Org export-এ archive/pin তথ্য রাখা হয় না**: Org ফরম্যাটে এর জন্য property drawer লাগবে।
- **Backup restore-এ একই id-র দুই সংস্করণের merge নয়**: বর্তমানে নতুনটা রাখা হয়।
- **পাসওয়ার্ড Compose-এর String-এ থাকে**: memory থেকে সরানো যায় না।
- **আগের version-এর reminder-এর পুরোনো WorkManager data**: তা পরিষ্কার হয় না; চালু হলে কিছু দেখায় না।

## v1.0.2 — দ্বিতীয় পর্যালোচনার ফিক্স

- **ফোন ঘোরালে অ্যাপ আবার লক হতো ও এডিটরের লেখা হারাত**: এখন rotation ও system UI বদলালে activity আবার তৈরি হয় না (`configChanges`)।
- **অন্য ট্যাবে যাওয়া, অ্যাপ লক হওয়া বা অন্য নোট খুললে সেভ না-হওয়া লেখা হারাত**: এডিটর বন্ধ হওয়ার সময় বদল থাকলে তা সেভ হয়। Trash, archive, delete বা restore করার পর পুরোনো লেখা আবার সেভ হয় না।
- **"চিরতরে মুছুন" করলেও revision history থেকে যেত**: এখন history-ও মুছে যায়।
- **Org ফাইল আবার import করলে ডুপ্লিকেট হতো**: একই বিষয়বস্তুর নোট আগে থেকে থাকলে নতুন করে যোগ হয় না (`newOrgNotes`, unit test সহ)।
- **পাসওয়ার্ড লক থাকলে "পাসওয়ার্ড সঠিক নয়" দেখাত**: এখন কতক্ষণ অপেক্ষা করতে হবে তা দেখায়।
- **দ্রুত পরপর কাজ সরালে ক্রম ওলটপালট হতে পারত**: ক্রম বদল এখন একটার পর একটা চলে (Mutex)।

## v1.0.3

- **Backup-এ revision history ও ভল্ট ছিল না**: নতুন ফরম্যাট (সংস্করণ ২) নোট, history এবং পাসওয়ার্ড চালু থাকলে ভল্ট একসাথে রাখে; পুরো ফাইল AES-256-GCM দিয়ে এনক্রিপ্ট হয়। পুরোনো JSON backup এখনও import করা যায়। একই history বা ভল্ট-এন্ট্রি দুবার যোগ হয় না।
- **Keystore কী হারালে অ্যাপ শুরুতেই crash করত**: এখন একটি পুনরুদ্ধার পর্দা দেখায় এবং নিশ্চিত করে সব স্থানীয় ডেটা মুছে নতুন করে শুরু করা যায়।
- **Widget-এ database সমস্যা হলে পুরো অ্যাপ crash করতে পারত**: background coroutine-এ exception ধরা হয়, তখন widget "অ্যাপ খুলে দেখুন" দেখায়।

## সিদ্ধান্ত: যে দুটি বিষয় বাকি ছিল

### ১. Database key পাসওয়ার্ডের সঙ্গে জোড়া হবে না (বর্তমান নকশা রাখা হলো)
- **কারণ**: পাসওয়ার্ডের সঙ্গে জুড়লে অ্যাপ লক থাকা অবস্থায় reminder-এর worker ও home-screen widget database পড়তে পারত না। তখন reminder নোটের আসল লেখা দেখাতে পারত না, widget-এ কিছুই থাকত না।
- **ঝুঁকি**: পাসওয়ার্ড বদলানো বা recovery code দিয়ে reset করলে SQLCipher database পুনরায় key করতে হতো। এর জন্য `PRAGMA rekey`, migration এবং recovery envelope-এ database key যোগ করা লাগত। এটা Android SDK বা ডিভাইস ছাড়া যাচাই করা যায় না, তাই ভাঙার ঝুঁকি বেশি।
- **এখনকার নিরাপত্তা**: database key Keystore-এ hardware-backed ও non-exportable। ডেটাবেস ফাইল একা নিলে পড়া যায় না। রিমাইন্ডারের notification-এ আসল লেখা শুধু unlock অবস্থায় দেখায়।
- **ভবিষ্যৎ পথ**: API 28+ ডিভাইসে `setUnlockedDeviceRequired(true)` দিয়ে key তৈরি করলে ডিভাইস লক থাকা অবস্থায় key ব্যবহার করা যায় না। এটা আলাদা ধাপে, মাইগ্রেশনসহ, একটি আসল ডিভাইসে পরীক্ষা করে করা উচিত।

### ২. পাসওয়ার্ড memory-তে থাকা (মেনে নেওয়া হলো)
- Compose-এর text field-এর মান `String`, এবং JVM-এর String সরাসরি মুছে ফেলা যায় না। এটা প্ল্যাটফর্মের সীমাবদ্ধতা, পুরোপুরি ঠিক করা যায় না।
- পাসওয়ার্ড ব্যবহারের পর state খালি করা হয়, এবং ভল্ট ও database-এর key কোনো String নয়, byte array-তে থাকে।

## v1.0.4

- **Org export-এ pin ও archive হারাত**: এখন PROPERTIES drawer-এ `:PINNED:` ও `:ARCHIVED:` লেখা হয় এবং import-এ ফেরানো হয়। Body-র `:` দিয়ে শুরু লাইনও escape হয়।
- **Notification বা share অ্যাপ খোলা থাকলে নতুন activity খুলত**: এখন activity একটাই (`singleTask`), নতুন অনুরোধ `onNewIntent`-এ আসে। অনুরোধ unlock-এর পর একবারই কাজ করে।
- **ভল্টের এন্ট্রি এক ট্যাপে স্থায়ীভাবে মুছে যেত**: এখন নিশ্চিতকরণ চাওয়া হয়।

## সিদ্ধান্ত (চূড়ান্ত)

- **Database key পাসওয়ার্ড বা ডিভাইস-লকের সঙ্গে জোড়া হবে না।** `setUnlockedDeviceRequired` ব্যবহার করলে ব্যবহারকারী স্ক্রিন লক সরালে key অকেজো হতে পারে, যাতে নোট চিরতরে হারাতে পারে। এই আচরণ আমি পরীক্ষা করতে পারছি না, তাই এই ঝুঁকি নেওয়া হয়নি। বর্তমান Keystore-ভিত্তিক নকশা রাখা হয়েছে।
- **পাসওয়ার্ড String-এর memory** Compose-এর সীমাবদ্ধতা। ব্যবহারের পর state খালি করা হয়; বাকি ঝুঁকি মেনে নেওয়া হয়েছে।

## এখনো বাকি (আপনার কাজ, কোডে নয়)

- **Signed release APK চালানো:** `bash scripts/create-release-keystore.sh` চালান। এটি keystore বানায় এবং `gh` লগইন থাকলে GitHub Secrets যোগ করে। ব্যর্থ হলে ধাপগুলো স্ক্রিপ্টেই লেখা আছে।
- **Clean build, unit test ও device QA:** Android Studio বা clean CI-তে `./gradlew test` ও `./gradlew assembleDebug` চালান। পুরোনো database থেকে migration (v1 -> v2 -> v3) একটি আসল ডিভাইসে যাচাই করুন।

## v1.0.5

- **ব্যাকআপ restore করলে reminder আর শিডিউল হতো না:** অ্যাপ শুরুতে ও restore-এর পর সব সক্রিয় reminder আবার শিডিউল হয়।
- **পুনরাবৃত্তি (দৈনিক/সাপ্তাহিক) reminder আপগ্রেডের পর ও backup-এ হারাত:** পুনরাবৃত্তির ধাপ এখন নোটের সঙ্গে database-এ থাকে (v3 migration) এবং backup-এ যায়।
- **Reminder edit করলে সব সময় "একবার" দেখাত:** সংরক্ষিত পুনরাবৃত্তি এখন দেখায়।
- **আগের সংস্করণের WorkManager-এ থাকা নোটের লেখা:** অ্যাপ শুরুতে একবার বাতিল করা হয়।
- **Reminder-এর সময় গণনা** আলাদা `ReminderMath` ফাংশনে, unit test সহ।
