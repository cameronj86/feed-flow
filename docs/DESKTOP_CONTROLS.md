# Desktop controls

Touch gestures and letter keys come from `controls.conf`, in `$XDG_CONFIG_HOME/feedflow/` (`~/.config/feedflow/` when that is unset; a Flatpak uses its own folder under `~/.var/app/`). `ControlsRepository` writes the file with every default on first launch and reads it again whenever the main window gains focus. `DEFAULT_CONTROLS_FILE` in `controls/Controls.kt` is both that template and the only definition of the defaults. A line FeedFlow can't read keeps its default and is named in a message.

- **Touchscreen scrolling:** on Linux, JetBrains Runtime sends a finger drag as `MouseWheelEvent`s with its own scroll types (2 begin, 3 update, 4 end), whose rotation is a distance in pixels. Compose multiplies wheel rotation, so `Modifier.touchScroll` takes these events first and scrolls by the exact distance. Add it to any new scrollable main-window pane. There is no fling: the content stops with the finger.
- **Tap zones:** `Modifier.readerTaps` splits the article into left, middle and right thirds plus four corners. Selectable text consumes clicks, so a control inside the article must call `claimsReaderTaps()` to keep its tap from also turning the page. Links claim theirs in `onOpenInBrowser`.
- **Actions:** each pane handles its own movement; `DesktopMenuCommands.run` handles the actions that mean the same everywhere.
- **Alternative browser:** with `browser.alternative` empty, Linux asks the desktop portal (`org.freedesktop.portal.OpenURI` with `ask`) to show its app chooser. That works inside the Flatpak sandbox, which can't start a host browser by name.
- **Deleting an article** leaves a tombstone in `deleted_feed_items`, as clearing old articles does, so a refresh doesn't add it again.
