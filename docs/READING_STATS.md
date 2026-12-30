# Reading stats

Android logs what was read in reader mode and shows it in **drawer → Reading stats**. Desktop and iOS don't use it.

- **Tracking** (`TrackReadingEffect`): polls the WebView position twice a second while the reader is resumed. One session runs from opening an article to leaving the reader or the app. The website fallback and external browsers aren't tracked.
- **Counting** (`ReadingTracker`): the article is cut into slices, and each slice earns at most the words that could be read at 600 words a minute in the time it was on screen. Time stops counting after three minutes without scrolling. Sessions under five seconds are dropped.
- **Finished articles** (`ReadingLog`): an article counts once, when its end was reached and at least half of its words were read over all sessions. The feed's read flag plays no part, because opening or scrolling past an article sets it.
- **Storage**: `reading_log.db`, separate from the main database. The main one can be cleared and rebuilt from feeds, while nothing can refill this one. Its migrations must never drop data. Android's system backup includes it, and it is not part of cloud sync.

The table and column names follow the reading log of [Joey](https://github.com/cameronj86/joey), so both histories can be combined later. `article_id` differs between the apps, so the article URL is the key they share.
