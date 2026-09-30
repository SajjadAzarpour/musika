# گزارش اعتبارسنجی بسته

تاریخ: 2026-09-30

- `core_tests.txt`: خروجی اجرای واقعی ۴۹ assertion؛ همه موفق. آزمون با Kotlin CLI 1.9، JRE 21 و coroutines jar نصب‌شده اجرا شد. Android و تمام ماژول HTTP در این دستور compile نمی‌شوند.
- `core_compiler_warnings.txt`: خروجی stderr همان compile؛ فایل خالی به معنی نبود هشدار در اجرای ثبت‌شده است، نه تأیید کل برنامه.
- `ui_browser_checks.json`: ۲۷ صفحهٔ390×844 در مقیاس۳؛ بدون overflow افقی و بدون تصویر مفقود. یک fixture دکمهٔ ساده در Chromium بعد از click، URL موردانتظار را ساخت. این آزمون، WebView اندروید یا سایت واقعی نیست.
- `bundle_checks.txt`: JSON/XML، رجیستری منابع، ابعاد PNG و نبود فایل فونت بررسی شدند.
- دستور `node --check ui/prototype/main.js` موفق بود.

**انجام‌نشده:** Gradle sync، Android build/APK، lint، آزمون Room/Media3/WebView روی دستگاه، دانلود واقعی از ۲۰ سایت، خرید/بازگردانی/انقضای فروشگاه، تست نفوذ و آزمون دسترسی از شبکه‌های ایران. Windows helper نیز در PowerShell اجرا نشده است.

`MANIFEST.sha256` در ریشه hash فایل‌های بسته را دارد؛ تضمین امنیت محتوا یا امضای انتشار رسمی نیست.
