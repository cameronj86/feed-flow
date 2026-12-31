# Reader gestures

The Android reader has the tap zones and swipes of [Joey](https://github.com/cameronj86/joey) (`ReaderControls`, `ReaderFrame`). Desktop and iOS don't use them.

- **Tap zones** (`readerTapZone`): the top 30% shows the buttons, the bottom 30% opens the text settings except for the last 5%, which is the footer's, and between them the left half turns a page back and the right half a page on. While the buttons are visible, any tap or scroll puts them away.
- **Page turns** (`ReaderPage.turnPage`): 95% of the part of the page that isn't under the status bar, navigation bar, footer or audio player. Taps in quick succession count from where the last turn ends. Reduce motion turns the animation off.
- **Footer** (`ReaderFooterBar`): how much of the article is read, the minutes left, and up to two stats, with the same choices as in Joey (`ReaderFooterStat`). One tap hides it and the next one brings it back. The stats come from the [reading log](READING_STATS.md): a finished article is added when it is left, not when its end is reached, while minutes and words include the open article. It is hidden when tap zones are off.
- **Buttons** (`ReaderModeFloatingToolbar`): previous, browser, bookmark, menu, reading stats, Save to Joey, next. Everything else is in the menu, and so are the stats, Joey and the browser when there is no room. The stats cover the reader (`ReaderStatsOverlay`) instead of being a page of their own, because leaving the reader loses the place in the article. The text settings are only in the menu when tap zones are off, because a tap opens them otherwise. The button at the top right opens the reader settings (`ReaderSettingsSheet`) over the article.
- **Swipes** (`ReaderGestureLayout`): left opens the next article, right the previous one, once the finger covers half of the reader's width. A preview slides in and covers the reader until the text of the new article is there.
- **Settings**: `ReaderGestureSettings`, in Settings → Reading behavior and in the reader itself. With a screen reader on, tap zones are off, because hidden buttons can't be found.

How it fits around the WebView:

- `Modifier.readerGestures` listens on the initial pointer pass and leaves taps unconsumed, so links and images keep working. Consuming a swipe cancels the touch for the WebView.
- Only the page knows what was touched. `ReaderPage.SCRIPT` reports each touch through a JavaScript interface, a little after the touch itself. A tap without a report, such as one on a button above the article or on an embedded video, is ignored. So is a swipe on something that scrolls sideways.
- The script is part of the article's HTML. Injecting it when the page finishes loading would leave the zones dead until all images are there.
- `ReaderPage.progress` is null until the new text is laid out. Before that, the page has no height and would look read to the end.
- Reading stats poll the WebView's position, so page turns count like any other scrolling.

The website shown when an article has no reader content keeps all touches. E2E seeds turn tap zones off, because most flows press the reader's buttons.
