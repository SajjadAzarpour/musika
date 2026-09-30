# ماتریس آزمون و پذیرش

## انجام‌شده

خروجی ۴۹ آزمون هسته در `validation/core_tests.txt` است. آزمون‌ها شامل نرمال‌سازی، نسخهٔ آهنگ، ادغام محتاطانه، سهمیه و انقضا، قیمت تومان/ریال، Range/ETag، تشخیص ابتدایی صوت، robots پایه، رتبهٔ منبع و race/cancellation/timeout با منابع ساختگی‌اند. موفقیت policy جای آزمون DB و اندروید را نمی‌گیرد.

۲۷ صفحه و fixture دکمه در Chromium render/test شدند؛ خروجی در `validation/ui_browser_checks.json` است.

## الزامی پیش از انتشار — انجام‌نشده

| شناسه | سناریو | نتیجهٔ لازم |
|---|---|---|
| BUILD-01 | sync، engine test، assembleDebug، lint | خروجی واقعی بدون خطا؛ نصب debug |
| SEARCH-01 | منبع سریع با آهنگ غلط، منبع کند با آهنگ درست | فقط نتیجهٔ درست آمادهٔ پخش شود |
| SEARCH-02 | اصل در برابر live/remix/coming soon | نسخه‌های متفاوت ادغام یا خودکار جایگزین نشوند |
| SEARCH-03 | تغییر عبارت هنگام درخواست | مصرف درخواست قبلی لغو؛ stale result نیاید |
| SEARCH-04 | یک منبع 403/timeout و دیگر منابع سالم | خطا isolated؛ بدون retry loop |
| SEARCH-05 | اتصال ضعیف، ۲۰ منبع فعال | بودجهٔ مجموع و concurrent رعایت؛ main thread روان |
| HTML-01 | HTML به‌جای mp3، MIME دروغین، فایل صفر | رد فایل بدون مصرف سهمیه |
| BUTTON-01 | لینک ثابت در HTML | بدون WebView استخراج شود |
| BUTTON-02 | POST فرم با token نشست عمومی | فقط فیلدهای مجاز؛ token همان نشست |
| BUTTON-03 | click ساده → href جدید | یک click، timeout محدود، URL مجاز |
| BUTTON-04 | captcha، تبلیغ، login، blob، دامنهٔ جدید | توقف/نیاز به کاربر؛ بدون دورزدن |
| SECURITY-01 | localhost/private IP/redirect خارجی | تمام مسیرهای HTTP/cover/browser بررسی و رد شوند |
| SECURITY-02 | افزونه با JS/dex/کوکی/فایل حجیم | import رد؛ نبود اجرای arbitrary code |
| SECURITY-03 | URL کاور غیرمجاز و token در log | درخواست رد؛ دادهٔ حساس redact شود |
| QUOTA-01 | ۴۹ مصرف + دو شروع هم‌زمان | یک رزرو تازه؛ دیگری پیام سقف |
| QUOTA-02 | دو درخواست همان آهنگ | یک job/acquisition |
| QUOTA-03 | قطع/لغو/خرابی فایل | سهمیه commit نشود؛ رزرو آزاد |
| QUOTA-04 | حذف، دانلود مجدد و کیفیت بالاتر همان نسخه | سهمیه دوباره مصرف نشود |
| QUOTA-05 | همان آهنگ از منبع دوم | canonical identity مانع شمارش دوباره |
| QUOTA-06 | expiry بین queue و start | کار جدید بررسی مجدد؛ شروع‌شده مجاز به اتمام |
| DL-01 | Range به‌جای206 پاسخ200 | restart، نه append |
| DL-02 | ETag عوض،416،لینک منقضی | resolve/restart؛ فایل خراب completed نشود |
| DL-03 | حافظه پر و مرگ process وسط transfer | وضعیت interrupted و retry روشن؛ cleanup امن |
| DL-04 | توقف سیستم/timeout سرویس | job گم یا completed کاذب نشود |
| PLAY-01 | صفحه قفل/هدفون/بلوتوث/تماس | audio focus و کنترل صحیح |
| PLAY-02 | منبع قطع و نسخهٔ جایگزین متفاوت | بدون seek/pخش خودکار آهنگ اشتباه |
| STORE-01 | success/cancel/pending/failure | فقط خرید verified entitlement بدهد |
| STORE-02 | انقضا/refund/restore و ساعت تغییرکرده | وضعیت صحیح و محدودیت‌های آفلاین مستند |
| FILE-01 | share به مقصدهای متفاوت | URI امن؛ فقط فایل انتخابی قابل‌خواندن |
| FILE-02 | فایل private و uninstall | هشدار درست؛ export عمومی اختیاری و آزموده |
| BACKUP-01 | backup دست‌کاری‌شده/قدیمی/path traversal | رد امن؛ premium و secrets وارد نشوند |
| UI-01 | RTL و نام انگلیسی/URL/زمان | bidi صحیح؛ کنترل پخش اشتباه mirror نشود |
| UI-02 | متن200٪، TalkBack، عرضکم | دکمه‌ها در دسترس؛ متن/صفحه قابل‌اسکرول |
| PRIVACY-01 | پاک‌کردن history/کتابخانه | حذف واقعی دادهٔ مربوط؛ ارسال telemetry نباشد |

دستگاه‌های پیشنهادی آزمون: API 26، 29، 33، 35 و 36؛ حداقل یک دستگاه کم‌حافظه و دو شبکهٔ متفاوت. این‌ها پیشنهاد آزمون‌اند، نه دستگاه‌هایی که این بسته روی آن‌ها آزمایش شده است.
