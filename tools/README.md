# ابزارهای بررسی

- `run_core_tests.sh`: آزمون مستقل Kotlin در Linux/WSL؛ در محیط تهیهٔ بسته اجرا شده است.
- `run_core_tests.ps1`: معادل پیشنهادی Windows/PowerShell؛ در این محیط Windows اجرا نشده است.
- `CoreSmoke.kt`: بدنهٔ ۴۹ assertion بدون Android.
- `render_ui.py`: ابزار اختیاری خروجی PNG؛ نیازمند Python، Pillow، Playwright و Chromium است. مسیر Chromium در صورت نیاز اصلاح شود. هیچ فونت از بسته بارگذاری نمی‌شود؛ سیستم باید فونت فارسی داشته باشد.
- `validate_bundle.py`: بررسی ساختار و فایل‌های بسته؛ آزمون برنامهٔ اندروید نیست.

این ابزارها backend اپ نیستند. برای ساخت Android راهنمای `android/BUILD.md` را بخوانید.
