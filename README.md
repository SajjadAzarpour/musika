<img src="docs/portfolio/cover.png" width="100%" alt="Musika | موزیکا • Kotlin, Jetpack Compose and Media3">

**Musika** finds Persian songs from a title, an artist or a few remembered words. Search, playback and personal albums live in one Android app, with no separate account or dedicated backend.

<p dir="rtl" align="right"><strong>موزیکا</strong> برای وقتیه که فقط چند کلمه از یک آهنگ یادت مونده. با همون چند کلمه جست‌وجو کن، نسخهٔ دلخواهت رو پخش کن و به آلبوم شخصی‌ات اضافه کن.</p>

<p align="center">
  <a href="marketing/cafebazaar/2026-10-02/v2-screen-focused/compressed/02-lyrics-search.jpg"><img src="marketing/cafebazaar/2026-10-02/v2-screen-focused/compressed/02-lyrics-search.jpg" width="31%" alt="Search by a remembered lyric"></a>
  <a href="marketing/cafebazaar/2026-10-02/v2-screen-focused/compressed/04-player.jpg"><img src="marketing/cafebazaar/2026-10-02/v2-screen-focused/compressed/04-player.jpg" width="31%" alt="Full-screen player and audio visualizer"></a>
  <a href="marketing/cafebazaar/2026-10-02/v2-screen-focused/compressed/05-offline.jpg"><img src="marketing/cafebazaar/2026-10-02/v2-screen-focused/compressed/05-offline.jpg" width="31%" alt="Downloaded tracks in the offline library"></a>
</p>

<p align="center"><a href="marketing/cafebazaar/2026-10-02/v2-screen-focused/compressed">View all screenshots</a></p>

## From a phrase to a playable track

A search can return the same recording under several spellings. It can also return a live performance and a studio version with nearly identical names. Musika handles those cases separately.

| Step | Implementation |
| --- | --- |
| Match Persian text | [PersianText](android/engine/src/main/kotlin/ir/musika/engine/PersianText.kt) folds Arabic and Persian letter forms, digits, diacritics and half-spaces. [Result grouping](android/engine/src/main/kotlin/ir/musika/engine/SearchResultGrouping.kt) keeps version labels such as live and remix meaningful. |
| Find a playable source | [SearchCoordinator](android/engine/src/main/kotlin/ir/musika/engine/SearchCoordinator.kt) staggers parallel requests and applies time limits. [AudioValidator](android/engine/src/main/kotlin/ir/musika/engine/AudioValidator.kt) checks a small sample of the response before playback. |
| Keep listening | [PlaybackService](android/app/src/main/java/ir/musika/app/playback/PlaybackService.kt) handles background playback. [ResumePolicy](android/engine/src/main/kotlin/ir/musika/engine/ResumePolicy.kt) checks the byte range and file identity before appending to a partial download. |

## Explore the project

The [Kotlin engine](android/engine) can be tested independently of the [Compose interface](android/app/src/main/java/ir/musika/app/ui). The [lyrics tests](android/engine/src/test/kotlin/ir/musika/engine/LyricsSearchTest.kt) use a local mock server. Live results depend on external providers.

With JDK 17 and Android SDK 36 installed, run from the repository root.

```sh
cd android
./gradlew :engine:test
```

[Android setup](android/BUILD.md) · [Implementation notes](docs/IMPLEMENTATION_STATUS.md) · [Design references](ui/README.md) · [راهنمای فارسی](START_HERE_FA.md)

---

Native Android · Persian RTL · [Sajjad Azarpour](https://github.com/SajjadAzarpour)
