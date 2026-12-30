# BudsMate

<p align="center"><img src="docs/icon.png" width="140" alt="BudsMate icon"></p>

BudsMate is a small Android app for controlling Huawei FreeBuds earbuds. I
built it because the official Huawei AI Life app needs an account, doesn't
work everywhere, and is heavier than it needs to be for checking a battery
level. BudsMate talks to the earbuds directly over Bluetooth, shows the
charge of both buds and the case, and lets you change the equalizer, touch
gestures, ANC and low-latency mode, depending on what your model supports.

It's written in plain Java with no dependencies, so the APK is around
320 KB. It runs on Android 5.0 and newer, on phones and tablets, and
doesn't need Google Play Services, which means it also works on Huawei
phones without Google apps. There's no account, no ads and no tracking.
The only time it touches the internet is when you tap the update check,
which asks GitHub whether a newer release exists.

The interface is in English by default. If your phone language is Persian,
the app switches to Persian automatically, right-to-left with the Vazirmatn
font. Dark theme follows the system setting.

<p align="center">
  <img src="docs/screenshot-home.png" width="250" alt="Home screen">
  <img src="docs/screenshot-settings.png" width="250" alt="Settings screen">
  <img src="docs/screenshot-about.png" width="250" alt="About screen">
</p>

## Installing

Download `budsmate.apk` from the
[latest release](https://github.com/Realsaleh/budsmate/releases/latest) and
install it. You don't need a GitHub account for that. If you want the very
latest build instead, every push is built by GitHub Actions and the APK is
attached to the run as an artifact (GitHub asks you to log in to download
artifacts).

On first launch the app asks for Bluetooth permission. On Android 12 and
newer that's the "Nearby devices" permission; on Android 6 to 11 Android
calls it Location, because that's how older Android versions gate Bluetooth
scanning. The app doesn't use your location for anything.

Pair the earbuds in the phone's Bluetooth settings first, then open the
app. From there it connects on its own, detects which model you have, and
only shows the settings that model actually supports. Battery levels
refresh when you open the app, when the earbuds connect, and every
20 seconds while connected. There's also a home-screen widget, a
low-battery alert below 20%, and a small history chart if you like watching
the charge drain.

One thing to know about the SE 2: it connects to one device at a time,
there's no multipoint. To move it to another phone, disconnect it from the
current one first, or hold both touch areas for about three seconds until
the case LED flashes white to put it back in pairing mode.

## Supported models

I only own a FreeBuds SE 2, so that's the one model verified on real
hardware. Support for the other models follows the per-model profiles
documented by the [OpenFreebuds](https://github.com/melianmiko/OpenFreebuds)
project. The app marks those models as untested, and if a command isn't
supported the earbuds simply ignore it, so nothing breaks. If you try it
with another model, I'd appreciate a report, ideally with the diagnostic
log from the Report tab attached. MAC addresses are masked in that log.

| Model | ANC | EQ | Gestures | Wear detection | Dual-device | Low latency |
|---|---|---|---|---|---|---|
| SE 2 (tested) | | presets | double / triple / long | | | yes |
| SE | | presets | double / long | yes | | |
| SE 3 | | presets | double / triple / long | | | yes |
| SE 4 ANC | yes, with levels | presets + custom | double / triple / long | | | yes |
| Pro | yes, with levels | | double / long / pinch | yes | yes | |
| Pro 2 | yes, with levels | presets | double / triple / long / swipe / pinch | yes | yes | |
| Pro 3 / 4 / 5 | yes, with levels | presets + custom | double / triple / long / swipe / pinch | yes | yes | yes |
| 4i / HONOR Earbuds 2 | yes | | double / long | yes | | |
| 5i | yes, with levels | presets | double / triple / long / swipe | yes | yes | yes |
| 6i / 7i | yes, with levels | presets + custom | double / triple / long / swipe | yes | yes | yes |
| FreeBuds 3 / 4 / 5 / 6 / 7 | yes | presets | double / long / swipe | yes | yes | yes |
| Studio | yes, with levels | presets | | yes | | |
| FreeClip / FreeClip 2 | | presets | double / swipe / pinch | yes | yes | yes |
| FreeLace Pro / 2 | yes | custom (2 only) | long | 2 only | 2 only | |

A few notes on top of the table. Models with a custom equalizer get a
10-band EQ and can save several named presets on the phone. "Find my
earbuds", which rings both buds, is offered on every model; it's only
documented for the 6i and 7i, so on other models it may do nothing, and
the app says so. The firmware version reported by the earbuds is shown on
the home screen and in the About tab. While the earbuds are disconnected,
the Settings tab is blurred out with a connect prompt, so you don't end up
tapping settings that can't apply yet.

## What it can't do

Firmware updates still need Huawei's own app; that part depends on their
servers. The same goes for things like Smart Charging, Celia voice
features and cloud location. For everyday control, battery, EQ, gestures,
ANC and low latency, BudsMate covers it without an account or region
limits.

## Building from source

There's no Gradle here. The build is a shell script that calls the Android
SDK tools directly (aapt2, javac, d8, apksigner), which keeps the whole
thing easy to follow. You need JDK 17 and the Android SDK with build-tools
34.0.0 and the android-34 platform.

```bash
export ANDROID_HOME=/path/to/android-sdk
./build.sh
```

That produces `budsmate.apk` in the repo root, signed with a debug key the
script generates on first run (`debug.keystore`, git-ignored). The unit
tests for the protocol code run with:

```bash
./test.sh
```

GitHub Actions builds the APK on every push to `main` and on pull
requests, running the tests first. Those builds use a throwaway debug key
and have no access to any signing secrets. Pushing a version tag
(`v2.5.0`, say) runs a separate release job that signs the APK with the
release key from repository secrets and attaches it to a GitHub Release.
If you're forking this and want your own signed releases, add
`KEYSTORE_BASE64`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD` as
repository secrets. Keep in mind that Android won't install an update
signed with a different key over an existing install; you'd uninstall
first in that case.

## Privacy and security

The app collects nothing. It only opens its Bluetooth control channel to
earbuds that are already paired with the phone, tries the secure
(authenticated and encrypted) socket first, and auto-connects only to a
paired FreeBuds device it finds when the app opens (or right after a
pairing you started inside the app). The diagnostic log masks MAC
addresses and never records the names of nearby devices; it stays on the
phone unless you share it yourself. Strings that come from the device,
like the model name and firmware version, are cleaned up before being
shown. Backups and cleartext traffic are disabled.

## How it works

Huawei earbuds accept control commands over Bluetooth SPP (RFCOMM channel
1, or 16 on the 4i and 5i). Frames start with a `0x5A` magic byte, carry
TLV parameters, and end with a CRC16-XMODEM checksum. Battery queries,
equalizer reads and writes, gesture settings and the rest are implemented
in [`Protocol.java`](src/com/pixelspark/freebuds/Protocol.java).

The protocol itself was documented by the OpenFreebuds project, and
LibreBuds' basic SE 2 support was a useful cross-check. This app is my own
implementation written from those documented facts; no GPL code is
included.

## FAQ

**How do I check the battery of my FreeBuds SE 2 on Android?**
Pair the earbuds in Bluetooth settings, install BudsMate, and open it. The
charge of both buds and the case is on the home screen, and it refreshes
every 20 seconds while connected. There's a widget and a low-battery alert
too.

**Can this replace Huawei AI Life?**
For daily use, yes: battery, equalizer, gestures, ANC and low-latency mode
all work, on any Android phone, with no account. Firmware updates are the
one thing you still need Huawei's app for.

**My model isn't the SE 2. Will it work?**
Probably, at least for battery and connection. The other models follow the
documented OpenFreebuds profiles but haven't been tested on real hardware
yet, and the app labels them that way. Reports from other models are very
welcome.

**Is it really free?**
Yes. MIT licensed, no ads, no tracking, no account. The only network call
is the optional update check against GitHub Releases.

## About

BudsMate is developed by Salehn. Questions, bug reports and model test
results are welcome at [contact@salehn.ir](mailto:contact@salehn.ir), or
open an issue here.

This is an unofficial, community-made app. It is not affiliated with or
endorsed by Huawei. HUAWEI and FreeBuds are trademarks of Huawei
Technologies Co., Ltd. Use at your own risk.

## License

MIT, see [LICENSE](LICENSE). The bundled Vazirmatn font is under the SIL
Open Font License 1.1; see
[`assets/fonts/Vazirmatn-OFL.txt`](assets/fonts/Vazirmatn-OFL.txt).

---

<div dir="rtl">

## فارسی

این اپ کوچک اندرویدی برای کنترل هندزفری‌های هواوی ساخته شده و اسمش <bdi>BudsMate</bdi> است. دلیل ساختنش ساده بود: اپ رسمی هواوی حساب کاربری می‌خواهد، همه‌جا کار نمی‌کند و برای دیدن درصد شارژ بیش از حد سنگین است. این اپ مستقیم با بلوتوث به هندزفری وصل می‌شود، شارژ هر دو گوشی و کیس را نشان می‌دهد و بسته به مدل دستگاه، اکولایزر، حرکت‌های لمسی، حذف نویز و حالت تأخیر کم را هم کنترل می‌کند.

اپ با جاوای خالص و بدون هیچ کتابخانه اضافه‌ای نوشته شده و حجمش حدود ۳۲۰ کیلوبایت است. روی اندروید ۵ به بالا، گوشی و تبلت، کار می‌کند و به سرویس‌های گوگل نیاز ندارد؛ یعنی روی گوشی‌های هواوی بدون سرویس گوگل هم اجرا می‌شود. حساب کاربری، تبلیغ و ردیابی ندارد و تنها استفاده‌اش از اینترنت، بررسی اختیاری نسخه جدید از گیت‌هاب است.

زبان اصلی اپ انگلیسی است، اما اگر زبان گوشی فارسی باشد، خودش فارسی و راست‌چین می‌شود و از فونت وزیرمتن استفاده می‌کند. تم تاریک هم از تنظیمات سیستم پیروی می‌کند.

### نصب و استفاده

فایل `budsmate.apk` را از بخش
[Releases](https://github.com/Realsaleh/budsmate/releases/latest) بگیرید و
نصب کنید؛ برای دانلود نیازی به حساب گیت‌هاب نیست. اول هندزفری را در
تنظیمات بلوتوث گوشی Pair کنید، بعد اپ را باز کنید. خودش وصل می‌شود، مدل
دستگاه را تشخیص می‌دهد و فقط تنظیمات همان مدل را نشان می‌دهد. درصد شارژ
با باز شدن اپ، هنگام اتصال و هر ۲۰ ثانیه در حالت اتصال به‌روز می‌شود.
ویجت شارژ روی صفحه اصلی، هشدار شارژ کم زیر ۲۰ درصد و نمودار تاریخچه
شارژ هم هست. تا وقتی هندزفری وصل نشده، صفحه تنظیمات تار است و دکمه اتصال
نشان داده می‌شود.

مدل SE 2 فقط به یک دستگاه وصل می‌شود و اتصال هم‌زمان به دو گوشی ندارد.
برای جابه‌جایی بین دو گوشی، اول از گوشی فعلی قطعش کنید یا هر دو قسمت
لمسی را حدود سه ثانیه نگه دارید تا چراغ کیس سفید چشمک بزند و دوباره در
حالت Pair قرار بگیرد.

### مدل‌های پشتیبانی‌شده

خودم فقط FreeBuds SE 2 دارم و همین مدل روی سخت‌افزار واقعی تست شده است.
پشتیبانی بقیه مدل‌ها (SE 3، SE 4 ANC، Pro و Pro 2 و Pro 3، مدل‌های 4i و
5i و 6i و 7i، FreeBuds 3 تا 7، Studio، FreeClip و FreeLace Pro) بر اساس
مستندات پروژه OpenFreebuds نوشته شده و داخل اپ هم «تست‌نشده» مشخص شده‌اند.
اگر مدل دیگری دارید و اپ را امتحان کردید، گزارش شما کمک بزرگی است؛
به‌خصوص اگر فایل گزارش از تب «گزارش» را هم بفرستید. آدرس MAC در آن فایل
پوشانده می‌شود.

به‌روزرسانی فریم‌ور هندزفری هنوز به اپ رسمی هواوی نیاز دارد، چون به
سرورهای خود هواوی وابسته است.

### ساخت از سورس

Gradle در کار نیست؛ بیلد با یک اسکریپت ساده و ابزارهای Android SDK انجام
می‌شود. JDK 17 و Android SDK با build-tools نسخه 34 لازم است:

```bash
export ANDROID_HOME=/path/to/android-sdk
./build.sh
```

تست‌ها هم با `./test.sh` اجرا می‌شوند.

### توسعه‌دهنده

توسعه‌دهنده: Salehn. برای سؤال، گزارش خطا یا نتیجه تست روی مدل‌های دیگر:
[contact@salehn.ir](mailto:contact@salehn.ir)

این اپ رسمی نیست و هیچ ارتباطی با هواوی ندارد. مشخصات پروتکل از پروژه
متن‌باز OpenFreebuds مستند شده و کد این اپ پیاده‌سازی مستقلی بر اساس همان
مستندات است؛ هیچ کد GPL در آن نیست. لایسنس اپ MIT است و فونت وزیرمتن تحت
OFL 1.1 قرار دارد.

</div>
