# MultiHost Manager

একাধিক hosting account এক app থেকে পরিচালনার Android app। বর্তমান অবস্থা: **Phase 1-3 (version 0.2.0)**।

## এখন যা আছে

- Hosting account add / edit / delete, encrypted password, activity log, theme
- FTP ও FTPS (explicit, implicit), connection test
- File manager: folder browse, search, নতুন folder, rename, delete, একাধিক file upload ও download
- Transfer queue: progress, cancel, retry

## সীমাবদ্ধতা

- SFTP ও cPanel এখনো নেই। Code editor (Phase 4), backup ও GitHub deploy (Phase 6) নেই।
- Copy, move, folder upload/download নেই। শুধু খালি folder delete করা যায়।
- Transfer চলে app চালু থাকা অবস্থায়; Android app বন্ধ করে দিলে Retry করতে হবে (resume নেই)।
- FTPS-এ valid certificate ও মিল থাকা hostname লাগে। কিছু server data connection-এ TLS session reuse চায়, সেগুলোতে FTPS কাজ নাও করতে পারে।
- Upload ব্যর্থ হলে server-এ `.mhm-*.part` file থেকে যেতে পারে, মুছে ফেলা যায়।

## Structure

একটি `app` module, ভেতরে package দিয়ে layer আলাদা (ছোট project-এ multi-module দরকার নেই, পরে ভাগ করা যাবে)।

```
app/src/main/java/com/multihost/manager/
  MainActivity.kt, MultiHostApp.kt (Hilt modules)
  core/database, core/security, core/ui
  data/repository, data/remote, ftp/client
  domain/model, domain/repository, domain/usecase
  feature/dashboard, hosting, filemanager, transfer, activity, settings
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

Free host-গুলোর FTP/FTPS/SFTP সুবিধা এক নয়, নিজের hosting control panel থেকে hostname, port ও username নিন। InfinityFree-তে website-এর ফাইল সাধারণত `htdocs` folder-এ থাকে। FTPS কাজ করে কি না Test button দিয়ে দেখুন।
