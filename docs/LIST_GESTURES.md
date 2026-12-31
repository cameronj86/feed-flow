# Article list gestures

The Android article list and search results have the row gestures of [Joey](https://github.com/cameronj86/joey) (`RowSwipeCallback`, `ListAdapter`). Desktop and iOS keep their own swipes and don't have the double tap.

- **Swipe**: marks an article as read or unread, in either direction. This is the `SwipeActions` setting that all platforms share, with another default: `Koin.kt` passes `TOGGLE_READ_STATUS` on Android and `NONE` elsewhere. An action someone has already chosen, `NONE` included, stays.
- **Distance**: a swipe counts after 30% of the row's width (`rowSwipeThreshold`). `SwipeableActionsBox` defaults to 40 dp, which on a tablet is a twitch. It also only starts on a mostly horizontal drag, and speed doesn't count, so a fling needs the same distance.
- **Grid**: cells swipe like rows, relative to the width of the cell.
- **Double tap**: adds or removes the bookmark. A single tap can only open the article once a second tap is ruled out. `ProvideQuickDoubleTap` cuts that wait from Android's 300 ms to 200 ms, and turning the setting off removes it.
- **Stray touches** (`Modifier.ignoreStrayTouches`): while one finger is down, others do nothing. For 200 ms after a scroll, a touch can scroll but not tap. It covers the home screen and search; the reader only uses the second part, because its WebView and `readerGestures` already ignore a second finger.
- **Sidebar**: a right swipe action takes precedence over opening the sidebar with a swipe. With the default, the sidebar opens from its button when it isn't docked.

The settings are in Settings → Feed list → Gestures. E2E seeds turn both gestures off, except for the `swipe-actions` profile.
