# HeadlineFlow

An Android news aggregator with a plugin-based source architecture. Hacker News is the default source; RSS feeds can be added in Settings.

## Features

- Clean, modern UI built with native Android Views
- Hacker News front-page stories and search through the Algolia HN API
- RSS item parsing through a shared RSS adapter for any number of feeds
- RSS feed discovery from website URLs with selectable results and Feedsearch attribution
- Source-neutral news items and pages consumed by the UI
- Multi-source aggregation with source-qualified read state and per-source error reporting
- Progressive loading across pages with ListAdapter + DiffUtil
- Filter by minimum points and sort by newest or points
- Persistent search query, feed configuration, and user preferences via SharedPreferences
- Crash logging with a crash log viewer in Settings for debugging
- Offline crash log inspection without ADB

## News plugin architecture

The UI does not depend on Hacker News or RSS implementations. It consumes the contracts in
`app/src/main/java/dev/schrammel/hackernews/news/`:

- `NewsItem` is the internal, source-neutral item format. `NewsItem.key` uses tagged,
  percent-encoded source/id components for app-wide read state. The Hacker News adapter explicitly
  sets `legacyReadKey` for raw-ID migration; other adapters do not inherit that fallback.
- `NewsRequest` and `NewsPage` carry queries, pagination, items, per-source errors, and an
  optional total item count. Null points mean unknown (not zero) and remain visible when the
  Hacker News minimum-points threshold is nonzero.
- `NewsSource` describes a configured input and its delivery `type`.
- `NewsAdapter` converts one delivery type into `NewsPage` values.
- `NewsPlugin` exposes one or more adapters; `NewsPluginRegistry` resolves an adapter from a
  source type.
- `NewsAggregator` exposes source-ordered global pages of at most `pageSize` items and isolates
  source failures. Adapters must return unique item keys within a source; built-in adapters
  provide item totals so only the pages needed for the requested window are fetched. Adapters
  with partial pages must provide `totalItems`; ambiguous sources report an error instead of
  silently dropping items.

Hacker News lives in `plugin/hackernews/`; the shared RSS implementation lives in `plugin/rss/`. `NewsModule` is the composition root that registers both plugins.

### Adding RSS feeds

Open Settings and select **Discover RSS feeds**, enter a website URL, and tap a result to add its feed URL. The discovery dialog uses the Feedsearch API by default (`FeedDiscoveryClient.DEFAULT_ENDPOINT`, configurable in code) and shows the required Feedsearch attribution. You can also enter RSS feed URLs manually, one per line, then save. `NewsModule.defaultSources` creates the Hacker News source plus one RSS source per configured URL. The same RSS plugin adapter services all of those sources. RSS parsing uses bounded SAX input (1 MiB, 100 nesting levels, and 10,000 items) with external entities disabled.

For programmatic configuration, pass a list of `NewsSource` values to `NewsModule.createAggregator`. Use `HackerNewsPlugin.source()` for Hacker News and `RssPlugin.source(id, name, feedUrl)` for each feed.

## Tech Stack

- Language: Kotlin
- Build: Gradle with the Android Gradle Plugin
- Minimum SDK: 26
- Target SDK: 37
- Dependencies: androidx.recyclerview, org.json (tests)
- Testing: JUnit 4, Robolectric-free unit tests

## Getting Started

### Prerequisites

- JDK 21
- Android SDK with `android-37` platform and build-tools `36.0.0`
- `local.properties` pointing `sdk.dir` at your Android SDK installation

### Build

```bash
./gradlew :app:assembleDebug
```

### Run tests

```bash
./gradlew :app:testDebugUnitTest
```

### Build a signed release APK

A release keystore and signing secrets are required:

```bash
RELEASE_KEYSTORE_PASSWORD=<password> \
RELEASE_KEY_ALIAS=<alias> \
RELEASE_KEY_PASSWORD=<key-password> \
./gradlew :app:assembleRelease
```

The signed APK is output to `app/build/outputs/apk/release/`.

## Releases

Releases are created from Git tags. Push a tag (e.g. `v1.0.0`) to trigger the release workflow, which builds, signs, and publishes a GitHub Release with the APK attached.
