# گزارش پیاده‌سازی Borzux OS v0.2.1 Alpha

**Beyond the Kernel — Madshei — ۱۱ دسامبر ۲۰۲۶**

## مبنای توسعه و محدودیت‌ها

از ZIP سورس 0.2.0 و دو پچ Build Fix و Local Kernel Fix موجود در گفتگو استفاده شد. دو اصلاح دستی موفق `KW_KERNEL_RELEASE="$ref"` و `includeSubdomains="false"` نیز مجدداً اعمال شدند. سورس زنده شاخه GitHub در دسترس نبود؛ بنابراین این بسته بازسازی نسخه شناخته‌شده است و باید پیش از Push با آخرین شاخه `v0.2-alpha` مقایسه شود. Android SDK و Gradle در محیط اجرا موجود نیستند، GitHub از محیط محلی resolve نمی‌شود و گوشی در دسترس نیست؛ در نتیجه APK واقعی، Lint اندروید و Boot نسخه جدید تست نشده‌اند.

شناسه اپ `dev.madshei.unkernel`، origin `http://127.0.0.1:18765/`، پروفایل WebView پیش‌فرض، نسخه پین‌شده upstream `v0.3.0-261208-e33fa0c`، لوگوی Mountain B و متن یادبود حفظ شده‌اند. `versionCode=3` و `versionName=0.2.1-alpha`. حفظ origin و شناسه برای ماندگاری ضروری است، اما برای نصب روی نسخه قبل به امضای یکسان هم نیاز است. عدم حذف فایل داده در کد به معنی تأیید ماندگاری روی گوشی نیست.

## وضعیت قبلی که روی گوشی گزارش شد

- APK نسخه 0.2.0 با پچ‌های قبلی ساخته و نصب شد. Debian 13 ARM64 با کرنل 7.3.8+ (`#3c60c9d1b216`) بوت شد.
- تنظیم 512 MiB RAM، یک CPU، دیسک EXT4 چهار GiB. EROFS تصویر Debian حدود 74 MiB و OverlayFS mount شدند. Guest RAM قابل‌استفاده 493 MiB، مصرف بیکار 19 MiB، بدون Swap.
- هشدار allocator در `mm/page_alloc.c:5423`، `Out of memory` و `kw-zram: cannot swap on /dev/zram0 (kw.zram=50%)` با خاموش کردن Swap ناپدید شدند. رفع ریشه‌ای ZRAM اثبات نشده است.
- فایل `borzux-test.txt` پس از Reboot خوانده شد؛ `dmesg` فیلترشده خطایی نشان نداد. Force-stop و Android reboot و نخستین Boot بدون شبکه هنوز گزارش نشده‌اند.
- APT ابتدا HTTP 503 با IP مجازی `198.51.100.1` داشت. کاربر فایل `sources.list` را ایجاد کرد و nano را نصب و اجرا کرد. محتوای دقیق فایل و علت قطعی خطای اولیه ثبت نشده‌اند.
- دستگاه Android 12، WebView Chrome 158.0.8127.92، JSPI و BigInt و WASM تأیید شده‌اند. گزارش اولیه `crossOriginIsolated: no` و یک CPU بود. SMP هنوز اثبات نشده است.

## ده اولویت و تغییرات دقیق

### ۱. ZRAM — کاهش اثر خطا، نه رفع ریشه‌ای

`BootConfig.java` گزینه `requestNoZram` و پارامتر `append=kw.zram%3D0` را اضافه می‌کند؛ پیش‌فرض روشن است ولی در تنظیمات Native می‌توان درخواست را خاموش کرد. مستندات فعلی upstream گزینه append را تأیید می‌کنند، اما سورس tag دقیق در این محیط قابل دریافت نبود و تفسیر `kw.zram=0` در نسخه پین‌شده هنوز آزمایش نشده است. گزینه Swap OFF در Desktop Settings همان راه‌حل مشاهده‌شده و معتبر قبلی است. `prepare-runtime.sh` خطوط مربوط به ZRAM را در CI گزارش می‌کند. معیار قبول: `/proc/cmdline`، `/proc/swaps`، `free -m`، `dmesg` تمیز با Swap OFF. بررسی الگوریتم، اندازه و allocator هنگام Swap ON هنوز باز است.

### ۲. SMP — مسیر آزمایشی با fallback

`IsolationController.java`، AndroidX WebKit 1.18.0، انتخاب 1/2/4/8 vCPU و یک صفحه و Worker محلی پیش‌پرواز اضافه شده‌اند. پیش‌پرواز وجود فایل `unkernel-smp.wasm.gz.bin`، Cross-Origin Isolation و اشتراک واقعی WebAssembly.Memory بین Worker و صفحه با Atomics را بررسی می‌کند. در صورت شکست، `cpus=1` ارسال می‌شود. در صورت موفقیت `cpus=N&worker=1` ارسال می‌شود. این fallback پیش از Boot است، نه بازیابی خودکار از crash حین اجرای SMP. API رسمی AndroidX امکان فعال کردن APIهای Cross-Origin Isolated برای origin مورداعتماد را فراهم می‌کند، با کاهش تضمین ایزوله‌سازی renderer؛ بنابراین فقط با رضایت صریح، روی origin ثابت محلی و بدون wildcard، در همان پروفایل ذخیره‌سازی استفاده می‌شود. پیش‌فرض خاموش است و بین اجرای مجدد اپ ذخیره نمی‌شود. COOP/COEP/CORP قبلی حفظ شده‌اند؛ DIP فقط هنگام opt-in فعال است. این کار تضمین نمی‌کند که WebView 158 یا tag پین‌شده SMP را قبول می‌کند. معیار نهایی `nproc=2` یا بالاتر به همراه Shell قابل استفاده روی گوشی است.

مراجع عمومی برای بررسی API (نسخه فعلی، نه اثبات رفتار نسخه پین‌شده):
- https://developer.android.com/jetpack/androidx/releases/webkit
- https://developer.android.com/reference/androidx/webkit/Profile
- https://developer.android.com/reference/androidx/webkit/WebViewCompat
- https://developer.chrome.com/blog/document-isolation-policy
- https://github.com/pithings/unkernel

### ۳. مدیریت RAM

`MemoryPolicy.java`: بودجه برابر حداقل 4096 MiB، یک‌سوم totalMem و availMem منهای reserve است. reserve برابر حداکثر 384 MiB، یک‌هشتم totalMem و threshold+128 MiB است. این یک سیاست محافظه‌کارانه پیشنهادی است، نه اندازه‌گیری سربار واقعی. Auto RAM مقدار حداکثر 512 MiB سازگار با بودجه را انتخاب می‌کند؛ انتخاب دستی و presetهای 256/512/2048 محدود به بودجه‌اند. اگر lowMemory یا بودجه ناکافی باشد Boot متوقف می‌شود. اندازه‌های توان دو از 64 تا 4096. هیچ resize زنده یا دستکاری LMK انجام نمی‌شود. تست pure Java موفق.

### ۴. ماندگاری — حیاتی

Home > Diagnostics دارای ایجاد marker، خواندن marker پس از Reboot و فرمان `sync && poweroff` است. اسکریپت `guest-tools.sh` فایل `~/.borzux-persistence-v021` را تنها یک بار می‌سازد و مقدار دقیق را حفظ می‌کند. تست fixture با HOME موقت موفق، ولی OPFS/EXT4 واقعی v0.2.1 تست نشده‌اند. برای پذیرش: ابتدا روی دستگاه قدیمی بکاپ، نصب با امضای سازگار، Boot، ایجاد marker و مقایسه دقیق پس از shutdown/reopen، force-stop پس از shutdown، و Android reboot. فایل قبلی `borzux-test.txt` و nano در صورت ارتقای درجا باید باقی بمانند.

### ۵. بوت آفلاین — حیاتی

`BootConfig` حالت `net=0` دارد. WebView و ServiceWorkerClient درخواست‌های HTTP(S) خارجی قابل مشاهده را هنگام خاموش بودن شبکه مهمان مسدود می‌کنند؛ در حالت آنلاین هم فایل‌های kernel WASM و `.erofs` و `distros.json` خارجی رد می‌شوند. این کنترل یک sandbox شبکه کامل نیست و WebSocket/تمام مسیرهای شبکه را تضمین نمی‌کند. تست واقعی با Airplane mode و Wi-Fi OFF از قبل از باز کردن برنامه ضروری است. بسته‌بندی هنوز در CI انجام می‌شود، نه گوشی. `package-runtime.py` gzip sidecarهای تکراری را حذف، gzip مستقل را با نام `.gz.bin` نگه می‌دارد؛ سرور با URL اصلی raw gzip را می‌دهد. نسخه‌های UP/SMP موجود و rendererهای اختیاری موجود محلی می‌شوند. `verify-apk.py` فایل‌های ضروری و همه ورودی‌های index را با SHA-256 کنترل می‌کند. تست fixture موفق، APK واقعی و اولین Boot آفلاین هنوز نیازمند تست.

### ۶. پنل خطاها

`RuntimeLog.java`: حداکثر 300 خط، هر پیام حداکثر 700 کاراکتر؛ لاگ WebView console، HTTP، renderer، memory و preflight در حافظه فرایند ثبت می‌شود. نمایش، Copy و Clear در Native Home. ارسال خودکار یا ذخیره خارجی وجود ندارد. ممکن است console حاوی داده شخصی باشد، قبل از اشتراک مرور شود. خروجی کامل dmesg الزاماً در console نیست؛ دکمه Guest diagnostics یک فرمان واقعی Shell برای dmesg، cpuinfo مختصر، RAM، Swap و دیسک کپی می‌کند. اتصال مستقیم stream کرنل به پنل هنوز پیاده‌سازی نشده است.

### ۷. بهینه‌سازی زمان بوت

سرور HTTP، ETag بر اساس SHA-256 و پاسخ 304 برای assetهای تغییرنکرده اضافه می‌کند؛ حالت DIP نیز در ETag لحاظ می‌شود تا header قبلی با تغییر حالت اشتباه reuse نشود. HTTP Range و HEAD حفظ شده‌اند. فایل index دارای size/path/hash است. زمان بارگذاری document و شمارنده HTTP ثبت می‌شوند، نه زمان واقعی آماده شدن Shell. آزمون revalidation/Range در JVM موفق است، بهبود سرعت روی گوشی هنوز اندازه‌گیری نشده است.

### ۸. Liquid Glass

بازطراحی رابط Native با کارت‌های Memory، CPU، Storage/Network، Applications، Diagnostics و Appearance؛ تم بنفش/آبی و آیکون قبلی. `glass.css` فقط سطوح semantic dialog/menu را بهبود می‌دهد، toggle خاموش کردن و احترام به reduced-motion/transparency دارد؛ upstream desktop و کنترل‌ها حفظ شده‌اند. بازطراحی کامل desktop/settings upstream و Blur Native واقعی هنوز انجام نشده است. تست تصویری روی گوشی لازم است.

### ۹. README

`guest-tools.sh` فایل `README.borzux.md` را بدون بازنویسی فایل موجود ایجاد می‌کند؛ متن branding و متن بازیابی یکسان‌اند. گزینه Set up README on shell login فرمان نصب hook در `~/.local/share/borzux/readme-login.sh` و افزودن marker یک‌باره به `~/.profile` را کپی می‌کند؛ نسخه پشتیبان profile ایجاد می‌شود. Hook تنها اگر README جدید وجود نداشته باشد آن را می‌سازد و به login shell وابسته است. کاربر باید یک بار فرمان را در Guest اجرا کند. خودکارسازی کاملاً بدون دخالت در اولین Boot و جایگزینی مستقیم README اصلی هنوز انجام نشده؛ سورس و fingerprint دقیق README بالادستی و مسیر SDK لازم‌اند. تست fixture عدم overwrite، idempotency و بازیابی متن موفق.

### ۱۰. مدیریت نصب برنامه‌ها

App Catalog اصلی حفظ شده و برنامه‌ها از پیش نصب نشده‌اند. پنل Manage Debian packages شامل انتخاب nano، htop، curl، git، python3، tmux، کپی فرمان install/remove/update و dpkg-query است. فرمان‌ها پس از Paste توسط کاربر در Guest اجرا می‌شوند، نه خودکار از Native؛ progress زنده و state واقعی App Launcher هنوز به SDK integration نیاز دارد. APT repair فقط با تأیید کاربر، در Debian trixie و با root در Guest، اگر هیچ فایل `.list`/`.sources` موجود نباشد، فایل رسمی deb822 با Signed-By می‌سازد؛ فایل موجود تغییر نمی‌کند، بررسی امضا غیرفعال نمی‌شود. اجرا روی APT واقعی انجام نشده است؛ فقط syntax اسکریپت تست شد. تست شبکه/نصب واقعی روی گوشی لازم است.

## تست‌های انجام‌شده در محیط توسعه

```text
bash scripts/test-config.sh
BootConfig and MemoryPolicy tests passed
Local HTTP runtime fixture: range, HEAD, isolation and path checks passed

python3 tests/test-package.py
Removed 2 redundant gzip sidecars; preserved 1 standalone gzip assets
Localized boot URLs: 3
APK includes indexed, hash-verified pinned kernel, both root images, web entry, CPU probe and icon resources.
SMP asset bundled: True [fixture only]
Packager fixture and missing-file checks passed

bash tests/test-guest-tools.sh
Guest tools fixture passed (temporary home; no actual guest boot or APT changes).
```

تست Java شامل fallback، RAM budget، Range/HEAD، DIP و ETag/304 و raw gzip است. تست Python شامل URLهای UP/SMP، gzip، missing file، index hash، ZIP ساختگی با پسوند APK و تشخیص خرابی عمدی است؛ این ZIP یک APK نصب‌پذیر نیست. Shell syntax، JavaScript worker و inline JS با Node، و XML/YAML نیز بررسی شدند. MainActivity و IsolationController با Android SDK کامپایل نشده‌اند. تست‌های دستگاه به‌صورت مرحله‌ای در `TEST-ON-DEVICE.md` آمده‌اند.

## نحوه ادامه

در نسخه جدید از شاخه‌ای جدا مانند `v0.2.1-alpha` استفاده کنید. ZIP update را در clone تمیز آخرین `v0.2-alpha` استخراج کنید، `git diff` را مرور کنید و سپس Commit/Push کنید. GitHub Actions فایل `Borzux-OS-v0.2.1-alpha.apk` را در Artifact هم‌نام تولید می‌کند، اگر Build موفق باشد. ابتدا Gate 0، سپس دو تست حیاتی Gate 1، بعد ZRAM/RAM، SMP، diagnostics/performance و UI/README/packages. تا قبول تست‌ها main را تغییر ندهید. کلید امضا یا توکن GitHub را در چت یا Repository منتشر نکنید.
