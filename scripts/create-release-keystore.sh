#!/usr/bin/env bash
# Baki Notes-এর release signing keystore তৈরি করে GitHub Secrets-এ যোগ করে।
#
# দরকার: keytool (JDK 17), openssl, এবং GitHub CLI (gh) — `gh auth login` করা থাকতে হবে।
# চালানো: bash scripts/create-release-keystore.sh
#
# গুরুত্বপূর্ণ: keystore ও পাসওয়ার্ড কখনো Git-এ commit করবেন না। keystore হারালে
# আর কখনো একই app আপডেট করা যাবে না। পাসওয়ার্ড ফাইলটি পাসওয়ার্ড ম্যানেজারে রেখে
# স্থানীয় ফোল্ডার থেকে মুছে ফেলুন।
set -euo pipefail

KEYSTORE="${1:-baki-release.jks}"
ALIAS="baki-release"
CREDS_FILE="baki-release.credentials.txt"

command -v keytool >/dev/null || { echo "keytool পাওয়া যায়নি (JDK 17 ইনস্টল করুন)" >&2; exit 1; }
command -v openssl >/dev/null || { echo "openssl পাওয়া যায়নি" >&2; exit 1; }
if [ -e "$KEYSTORE" ]; then
  echo "$KEYSTORE আগে থেকেই আছে। সেটি রেখে দিন, অথবা অন্য নাম দিয়ে চালান।" >&2
  exit 1
fi

STORE_PASS="$(openssl rand -base64 30 | tr -dc 'A-Za-z0-9' | cut -c1-28)"

keytool -genkeypair -v \
  -keystore "$KEYSTORE" -storetype PKCS12 \
  -alias "$ALIAS" -keyalg RSA -keysize 4096 -validity 10000 \
  -storepass "$STORE_PASS" -keypass "$STORE_PASS" \
  -dname "CN=Baki Notes, O=Baki Notes, C=BD" -noprompt >/dev/null

echo "Keystore তৈরি হয়েছে: $KEYSTORE"

# পাসওয়ার্ড শুধু একটি ব্যক্তিগত ফাইলে, নিজের ফোল্ডারে থাকবে (শুধু আপনি পড়তে পারবেন)।
umask 177
cat > "$CREDS_FILE" << CREDS
BAKI_KEY_ALIAS=$ALIAS
BAKI_KEYSTORE_PASSWORD=$STORE_PASS
BAKI_KEY_PASSWORD=$STORE_PASS
CREDS
echo "পাসওয়ার্ড সংরক্ষিত হয়েছে: $CREDS_FILE (এটি পাসওয়ার্ড ম্যানেজারে সরিয়ে মুছে ফেলুন)"

if command -v gh >/dev/null && gh auth status >/dev/null 2>&1; then
  base64 < "$KEYSTORE" | tr -d '\n' | gh secret set BAKI_KEYSTORE_BASE64
  gh secret set BAKI_KEYSTORE_PASSWORD --body "$STORE_PASS"
  gh secret set BAKI_KEY_PASSWORD --body "$STORE_PASS"
  gh secret set BAKI_KEY_ALIAS --body "$ALIAS"
  echo "GitHub Secrets যোগ হয়েছে: BAKI_KEYSTORE_BASE64, BAKI_KEYSTORE_PASSWORD, BAKI_KEY_PASSWORD, BAKI_KEY_ALIAS"
else
  echo "gh CLI লগইন করা নেই। নিচের ধাপে নিজে যোগ করুন:"
  echo "  GitHub repo > Settings > Secrets and variables > Actions > New repository secret"
  echo "  BAKI_KEYSTORE_BASE64 = base64 < $KEYSTORE | tr -d '\\n' এর ফলাফল"
  echo "  বাকি তিনটি মান $CREDS_FILE ফাইলে আছে"
fi
