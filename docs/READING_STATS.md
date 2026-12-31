# Reading stats

Android logs what was read in reader mode and shows it in **drawer → Reading stats**. Desktop and iOS don't use it.

- **Tracking** (`TrackReadingEffect`): polls the WebView position twice a second while the reader is resumed. One session runs from the moment the text can be read, before its images are loaded, to leaving the article or the app. Reaching the end neither stops the time nor finishes the article. The website fallback and external browsers aren't tracked.
- **Counting** (`ReadingTracker`): the article is cut into slices, and each slice earns at most the words that could be read at 600 words a minute in the time it was on screen. Time stops counting after three minutes without scrolling. Sessions under five seconds are dropped.
- **Finished articles** (`ReadingLog`): an article counts once, when its end was reached and at least half of its words were read over all sessions. The feed's read flag plays no part, because opening or scrolling past an article sets it.
- **Links and saves**: opening a page elsewhere from the reader (a link in the text, the article's website, its comments or an archive) logs a `LINK` event, and saving an article to Wallabag a `SAVE` event (`ReadingLog.addSave`). Every link counts, also twice in one article and when the article isn't finished; an article only counts for its first save. Each rate divides by the articles finished in the apps that log that event, from the first `LINK` or `SAVE` of that app on, because earlier ones say nothing about it. So saves, which only FeedFlow logs, are never compared with Joey's articles.
- **Hacker News comments**: a link to `news.ycombinator.com`, from the text or a button, logs an `HN_COMMENTS` event instead of a `LINK`, so nothing counts twice. Its rate starts at its own first event. Only FeedFlow logs it, and Joey ignores it. Visits from before this event existed are among the `LINK`s, which don't store where they lead.
- **Feeds you never read**: feeds that have articles, but none that was read for five seconds, saved or followed a link from since the log started. They are matched by title and by the articles that are still in the database, so renaming a feed doesn't make it look unread. The list isn't tied to the selected period.
- **Reading speed**: the words read divided by the active time, with at least a minute of it. It can't go over 600 words a minute, because of how words are counted.
- **Storage**: `reading_log.db`, separate from the main database. The main one can be cleared and rebuilt from feeds, while nothing can refill this one. Its migrations must never drop data. Android's system backup includes it, and it is not part of cloud sync.

## Combining with Joey and other devices

The stats page can combine this history with that of [Joey](https://github.com/cameronj86/joey), and of either app on other devices, through a folder the user picks (`SharedReadingFolder`). Something like Syncthing can keep the folder in sync. The databases themselves are never shared.

- **Files**: each installation writes only its own file, `feedflow-<model>-<id>.json`, so there are no conflicts. The name is kept out of Android's backup, because a restored copy on a second device would write to the same file. A reinstalled app starts a new file and still counts the old one. It is written after every session and when the folder is chosen.
- **Format** (`ReadingHistory`): that of Joey's "Export reading history", with `app` and `device` added. The table and column names of `reading_log.db` follow it. A file without `app` is Joey's, so an export by hand works too. Raise the version only for changes that older apps would misread, since they skip the file.
- **Reading** (`SharedReadingLogs`): every other `.json` file whose name starts with `joey` or `feedflow`. The page names the ones it can't read.
- **Matching** (`articleKey`): `article_id` differs between the apps, so articles match by URL, without the scheme, `www.`, fragment, trailing slash and tracking parameters. Redirects are missed, which counts the article twice.
- **Counting** (`combine`): each app keeps its own minutes and words. A finished article counts once, for the app that finished it first, so Joey and FeedFlow add up to All. Joey's "mark as unread" takes its own finish back, and marking an article as read there needs a tenth of the words to be read in either app.
- **Toggle**: FeedFlow, Joey or All. The page opens on FeedFlow and this week every time. FeedFlow includes its other devices. The reader's footer doesn't follow it and always counts what was read in this app on this device (`ReadingLog.getFooterStat`), so it stays quick and works without the folder. Only the footer includes the visit that is still going on; the stats page and the shared file have finished sessions only.

The format and these rules are the same in Joey. Change them in both.
