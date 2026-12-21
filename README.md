# MultiHost Manager

একাধিক hosting account এক app থেকে পরিচালনার Android app। বর্তমান অবস্থা: **Phase 1**।

## এখন যা আছে

- Dashboard, Hosting account add / edit / delete / search, প্রতি account-এ একাধিক domain ও tag
- Room database; password Android Keystore-এর AES-GCM key দিয়ে encrypted
- Activity log (search ও filter), Dark / Light / System theme
- GitHub Actions: lint, unit test, debug APK, optional signed release

**এখনো নেই:** connection test, FTP/FTPS, file manager (Phase 2), transfer (Phase 3), editor (Phase 4), SFTP/cPanel (Phase 5), backup ও GitHub deploy (Phase 6)। তাই app-এ INTERNET permission-ও নেই। Protocol বেছে রাখা যায়, কিন্তু এখনো কোনো server-এ সংযোগ হয় না।

## Structure

একটি `app` module, ভেতরে package দিয়ে layer আলাদা (ছোট project-এ multi-module দরকার নেই, পরে ভাগ করা যাবে)।

```
app/src/main/java/com/multihost/manager/
  MainActivity.kt, MultiHostApp.kt (Hilt modules)
  core/database, core/security, core/ui
  data/repository
  domain/model, domain/repository, domain/usecase
  feature/dashboard, hosting, transfer, activity, settings
```

## Versions

JDK 17, Gradle 8.14.3, AGP 8.13.0, Kotlin 2.2.20, compileSdk/targetSdk 36, minSdk 26। ইচ্ছা করে পরিচিত, পরস্পর-সামঞ্জস্যপূর্ণ set নেওয়া হয়েছে; এগুলো সর্বশেষ version নয়। প্রথম build সফল হওয়ার পর upgrade করুন।

## GitHub-এ ZIP upload করে build

**একবারই:** repository-তে **Add file > Create new file**, নাম দিন `.github/workflows/android-build.yml`, workflow-এর content paste করে commit করুন।

**প্রতিবার:** **Add file > Upload files** দিয়ে project ZIP root-এ upload করে commit করুন। Workflow নিজে unzip করে commit করবে, ZIP মুছবে এবং APK build করবে।

মনে রাখুন: `app/src` folder ZIP-এর content দিয়ে পুরো বদলে যায়, আর ZIP-এর `.github` folder উপেক্ষা করা হয় (workflow বদলাতে হলে হাতে edit করতে হবে)।

## Build ও APK download

- `main`-এ push করলেই build শুরু হয়। হাতে চালাতে: **Actions > Android Build > Run workflow**।
- সবুজ হলে run খুলে নিচের **Artifacts > debug-apk** download করুন, unzip করে APK install করুন ("Install unknown apps" অনুমতি লাগবে)।
- Lal হলে ব্যর্থ step-এর log-এর প্রথম error অংশটি copy করে পাঠান।

**সতর্কতা:** প্রতিটি CI run আলাদা debug key দিয়ে sign করে। নতুন debug APK বসাতে আগেরটি uninstall করতে হবে, তাতে সেভ করা account মুছে যায়। আসল ব্যবহারের আগে release signing যোগ করুন।

## Release signing

Keystore একবারই বানান (Codespace বা JDK থাকা কম্পিউটারে, repository folder-এর বাইরে):

```bash
keytool -genkeypair -v -keystore ~/release.jks -keyalg RSA -keysize 3072 -validity 10000 -alias multihost
base64 -w0 ~/release.jks > ~/release.b64
```

**Settings > Secrets and variables > Actions**-এ চারটি secret দিন: `KEYSTORE_BASE64` (release.b64-এর content), `SIGNING_STORE_PASSWORD`, `SIGNING_KEY_ALIAS` (`multihost`), `SIGNING_KEY_PASSWORD` (PKCS12 keystore-এ store password-এর সমান)।

`release.jks` download করে নিরাপদ জায়গায় রাখুন। এটি হারালে app update দেওয়া যাবে না। কখনো commit করবেন না।

Tag দিয়ে Release: `git tag v0.1.0 && git push origin v0.1.0`

## Provider নিয়ে নোট

Free host-গুলোর FTP/FTPS/SFTP সুবিধা এক নয়, নিজের hosting control panel থেকে hostname, port ও username নিন। InfinityFree-তে website-এর ফাইল সাধারণত `htdocs` folder-এ থাকে। FTPS কাজ করে কি না Phase 2-তে পরীক্ষা করা হবে।
