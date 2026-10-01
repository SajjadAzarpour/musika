# سیستم رابط موزیکا

## اصل مشترک

تمام صفحات از یک پوسته، هدر، کارت، آیکون خطی، دکمه، فاصله و mini-player استفاده می‌کنند. نام نهایی موزیکا/MUSIKA و پالت سرمه‌ای–فیروزه‌ای است. برد معرفی از همان صفحات ساخته شده؛ این سند و توکن‌های طراحی مرجع پیاده‌سازی‌اند.

۴ تب خانه/جستجو/کتابخانه/تنظیمات ثابت‌اند. ردیف آهنگ: کاور، نام، هنرمند/نسخه، عمل بیشتر. دکمهٔ اصلی برای مهم‌ترین عمل همان صفحه. دکمهٔ destructive از فیروزه‌ای اصلی تقلید نکند. هشدار شبکه، source و سهمیه از خطای عمومی جدا باشند.

ابعاد منطقی نمونه390×844 و PNGها1170×2532؛ در native، ابعاد dp با insets و screen size واقعی تطبیق داده شوند. margin افقی20dp، دکمهٔ اصلی50dp، radius کارت24dp، دکمه18dp، ورودی18dp، فاصله‌ها4/8/12/16/20/24/32dp. هدف لمس حداقل48dp؛ بعضی کنترل‌های تزئینی کوچک پروتوتایپ در native باید hit area بزرگ‌تری داشته باشند.

حرکت‌ها فقط هنگام تغییر وضعیت اجرا شوند: تغییر صفحه و بازشدن player حدود150–190ms، واکنش آیکون‌ها حدود130–180ms. از حرکت دائمی، shimmer، ذرات و محوشدگی‌های سنگین پرهیز شود.

فارسی RTL، URL و زمان LTR ایزوله. Back جهت RTL دارد ولی محور زمانی player LTR می‌ماند. TalkBack، متن بزرگ و contrast الزامی. فونت سیستم با پشتیبانی فارسی استفاده شود؛ فایل فونت توزیع نشده است.

## قرارداد صفحه‌ها

- خانه/جستجو/نتایج: واقعی‌بودن متن داده، نتیجهٔ دقیق، cancellation و دسترسی به منابع بیشتر؛ حالت جستجوی عمومی از پخش سریع جدا.
- پخش/صف: mini-player همواره به یک session وصل؛ صفحهٔ کامل از همان وضعیت استفاده کند؛ دکمهٔ pause واقعاً حالت player را نشان دهد.
- کتابخانه/آلبوم: Collection مشترک؛ افزودن آهنگ به آلبوم با کپی فایل اشتباه نشود؛ حذف با scope روشن.
- دانلود/سهمیه: شمارش موفق و رزروشده جدا؛ خطای دانلود توضیح‌پذیر؛ فایل ناموجود پیام «نیاز به دریافت دوباره» بدهد.
- منابع/افزونه/مرورگر: فعال‌بودن واقعی، تاریخ آخرین تست، host و نیاز به اقدام کاربر؛ صفر آمار را موفقیت۱۰۰٪ نشان ندهید.
- اشتراک: قیمت۹۰٬۰۰۰تومان/ماه، مشخص‌بودن تمدید، بازیابی و انقضا؛ unconfigured خرید انجام ندهد.
- آفلاین/بدون نتیجه: تفاوت نبود اینترنت و نبود آهنگ مشخص؛ پخش فایل موجود همیشه در دسترس.
- اشتراک/backup: فایل در برابر لینک صفحه جدا؛ هیچ token/کوکی وارد فایل خروجی نشود.

## فهرست خروجی تصویری

| # | شناسه | تصویر |
|---:|---|---|
| 1 | `welcome` | `../ui/screens/01_welcome.png` |
| 2 | `home` | `../ui/screens/02_home.png` |
| 3 | `search` | `../ui/screens/03_search.png` |
| 4 | `results` | `../ui/screens/04_results.png` |
| 5 | `track` | `../ui/screens/05_track.png` |
| 6 | `player` | `../ui/screens/06_player.png` |
| 7 | `queue` | `../ui/screens/07_queue.png` |
| 8 | `library` | `../ui/screens/08_library.png` |
| 9 | `favorites` | `../ui/screens/09_favorites.png` |
| 10 | `albums` | `../ui/screens/10_albums.png` |
| 11 | `album` | `../ui/screens/11_album.png` |
| 12 | `create-album` | `../ui/screens/12_create-album.png` |
| 13 | `downloads` | `../ui/screens/13_downloads.png` |
| 14 | `download-queue` | `../ui/screens/14_download-queue.png` |
| 15 | `sources` | `../ui/screens/15_sources.png` |
| 16 | `source-detail` | `../ui/screens/16_source-detail.png` |
| 17 | `plugin` | `../ui/screens/17_plugin.png` |
| 18 | `web-resolver` | `../ui/screens/18_web-resolver.png` |
| 19 | `premium` | `../ui/screens/19_premium.png` |
| 20 | `premium-active` | `../ui/screens/20_premium-active.png` |
| 21 | `settings` | `../ui/screens/21_settings.png` |
| 22 | `backup` | `../ui/screens/22_backup.png` |
| 23 | `insights` | `../ui/screens/23_insights.png` |
| 24 | `offline` | `../ui/screens/24_offline.png` |
| 25 | `share` | `../ui/screens/25_share.png` |
| 26 | `free-limit` | `../ui/screens/26_free-limit.png` |
| 27 | `no-results` | `../ui/screens/27_no-results.png` |


## حدود پروتوتایپ

HTML مسیرهای کلی navigation و چند تعامل نمایشی دارد؛ inputها، پرداخت، دانلود، انتخاب فایل و آمار، جایگزین منطق Android نیستند. آهنگ‌ها و اعداد نمایشی ساختگی‌اند. محتوای بلند در ناحیهٔ میانی scroll می‌شود؛ PNG نمای viewport اولیه است. «بدون overflow افقی» آزمون layout است، نه تأیید کامل دسترسی‌پذیری.
