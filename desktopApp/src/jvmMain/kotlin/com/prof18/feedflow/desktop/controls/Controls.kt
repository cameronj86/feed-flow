package com.prof18.feedflow.desktop.controls

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isAltPressed
import androidx.compose.ui.input.key.isCtrlPressed
import androidx.compose.ui.input.key.isMetaPressed
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyCode
import androidx.compose.ui.input.key.type
import java.io.StringReader
import java.util.Properties

/** The bindings of `controls.conf`: letter keys per pane, reader taps, and touchscreen swipes. */
@Immutable
internal data class Controls(
    val sidebarKeys: Map<Char, ControlAction>,
    val listKeys: Map<Char, ControlAction>,
    val readerKeys: Map<Char, ControlAction>,
    val readerTaps: Map<TapZone, ControlAction>,
    val readerSwipes: Map<SwipeDirection, ControlAction>,
    val listSwipes: Map<SwipeDirection, ControlAction>,
    val alternativeBrowser: List<String>,
    // Entries of the file that could not be read; their defaults stay in place.
    val problems: List<String> = emptyList(),
) {
    companion object {
        val Default: Controls = parseControls("")
    }
}

/** What a key, tap or swipe does. [id] is its name in `controls.conf`. */
internal enum class ControlAction(val id: String) {
    None("none"),
    Down("down"),
    Up("up"),
    Open("open"),
    Back("back"),
    PageDown("page_down"),
    PageUp("page_up"),
    NextArticle("next_article"),
    PreviousArticle("previous_article"),
    RefreshAll("refresh_all"),
    RefreshFeed("refresh_feed"),
    ToggleBookmark("bookmark"),
    ToggleRead("toggle_read"),
    DeleteArticle("delete"),
    OpenInBrowser("open_in_browser"),
    OpenInAlternativeBrowser("open_in_alternative_browser"),
}

internal enum class TapZone(val id: String) {
    Left("left"),
    Right("right"),
    TopLeft("top_left"),
    TopRight("top_right"),
    BottomLeft("bottom_left"),
    BottomRight("bottom_right"),
}

internal enum class SwipeDirection(val id: String) {
    Left("left"),
    Right("right"),
}

@Suppress("CompositionLocalAllowlist")
internal val LocalControls = staticCompositionLocalOf { Controls.Default }

/** The action bound to a plain letter key press, or null. An upper-case binding needs Shift. */
internal fun Map<Char, ControlAction>.actionFor(event: KeyEvent): ControlAction? {
    if (event.type != KeyEventType.KeyDown) return null
    return boundTo(event)
}

/** Like [actionFor], for any event type, so a key release finds the action its press ran. */
internal fun Map<Char, ControlAction>.boundTo(event: KeyEvent): ControlAction? {
    if (event.isCtrlPressed || event.isAltPressed || event.isMetaPressed) return null
    val letter = event.key.letter() ?: return null
    return this[if (event.isShiftPressed) letter.uppercaseChar() else letter]
}

/** The lower-case letter of a letter key, or null. AWT letter key codes are the ASCII capitals. */
internal fun Key.letter(): Char? = nativeKeyCode.takeIf { it in 'A'.code..'Z'.code }?.toChar()?.lowercaseChar()

internal fun Map<Char, ControlAction>.keysFor(vararg actions: ControlAction): List<String> =
    actions.flatMap { action -> filterValues { it == action }.keys.sorted().map(Char::toString) }

/** Reads [text] over the defaults, so an entry missing from the file keeps its default. */
internal fun parseControls(text: String): Controls {
    val entries = readEntries(DEFAULT_CONTROLS_FILE).toMutableMap()
    val problems = mutableListOf<String>()
    val custom = try {
        readEntries(text)
    } catch (e: IllegalArgumentException) {
        problems += e.message.orEmpty()
        emptyMap()
    }
    custom.toSortedMap().forEach { (name, value) ->
        val valid = name == BROWSER_ENTRY || (isKnownEntry(name) && actionOf(value) != null)
        if (valid) entries[name] = value else problems += "$name = $value"
    }

    fun <T> bindings(prefix: String, target: (String) -> T?): Map<T, ControlAction> =
        entries.filterKeys { it.startsWith(prefix) }.mapNotNull { (name, value) ->
            val key = target(name.removePrefix(prefix))
            val action = actionOf(value)
            if (key != null && action != null) key to action else null
        }.toMap()

    return Controls(
        sidebarKeys = bindings(SIDEBAR_KEY, ::letterOf),
        listKeys = bindings(LIST_KEY, ::letterOf),
        readerKeys = bindings(READER_KEY, ::letterOf),
        readerTaps = bindings(READER_TAP, ::tapZoneOf),
        readerSwipes = bindings(READER_SWIPE, ::swipeOf),
        listSwipes = bindings(LIST_SWIPE, ::swipeOf),
        alternativeBrowser = entries[BROWSER_ENTRY].orEmpty().split(' ').filter(String::isNotBlank),
        problems = problems,
    )
}

private fun readEntries(text: String): Map<String, String> {
    val properties = Properties().apply { load(StringReader(text)) }
    return properties.stringPropertyNames().associateWith { properties.getProperty(it).trim() }
}

private fun isKnownEntry(name: String): Boolean = when {
    name.startsWith(READER_TAP) -> tapZoneOf(name.removePrefix(READER_TAP)) != null
    name.startsWith(READER_SWIPE) -> swipeOf(name.removePrefix(READER_SWIPE)) != null
    name.startsWith(LIST_SWIPE) -> swipeOf(name.removePrefix(LIST_SWIPE)) != null
    else -> listOf(SIDEBAR_KEY, LIST_KEY, READER_KEY).any { prefix ->
        name.startsWith(prefix) && letterOf(name.removePrefix(prefix)) != null
    }
}

private fun letterOf(name: String): Char? = name.singleOrNull()?.takeIf { it in 'a'..'z' || it in 'A'..'Z' }

private fun tapZoneOf(id: String): TapZone? = TapZone.entries.firstOrNull { it.id == id }

private fun swipeOf(id: String): SwipeDirection? = SwipeDirection.entries.firstOrNull { it.id == id }

private fun actionOf(id: String): ControlAction? = ControlAction.entries.firstOrNull { it.id == id }

private const val SIDEBAR_KEY = "sidebar.key."
private const val LIST_KEY = "list.key."
private const val READER_KEY = "reader.key."
private const val READER_TAP = "reader.tap."
private const val READER_SWIPE = "reader.swipe."
private const val LIST_SWIPE = "list.swipe."
private const val BROWSER_ENTRY = "browser.alternative"

/** Written to disk on first launch, and the only place the defaults are defined. */
internal val DEFAULT_CONTROLS_FILE = """
    # FeedFlow controls. Save this file and switch back to FeedFlow to apply it.
    # Delete a line to go back to its default. Use "none" to turn one off.
    #
    # Actions:
    #   none, back, next_article, previous_article, refresh_all, refresh_feed, bookmark,
    #   toggle_read, delete, open_in_browser, open_in_alternative_browser
    #   down, up, open        sidebar and article list only
    #   page_down, page_up    article list and reader only
    #
    # refresh_feed refreshes what is selected in the sidebar. bookmark, toggle_read, delete and the
    # browser actions work on the article open in the reader. delete asks first.
    #
    # Keys are single letters. An upper-case letter means Shift plus that letter.

    # Sidebar: "open" shows the feed and moves to its articles, or expands a category.
    sidebar.key.j = down
    sidebar.key.k = up
    sidebar.key.l = open
    sidebar.key.h = back

    # Article list: "back" moves to the sidebar.
    list.key.j = down
    list.key.k = up
    list.key.l = open
    list.key.h = back

    # Reader: "back" moves to the article list.
    reader.key.j = page_down
    reader.key.k = page_up
    reader.key.l = none
    reader.key.h = back
    reader.key.o = open_in_browser
    reader.key.B = open_in_alternative_browser

    # Taps and clicks in the open article. The middle does nothing, so text can be selected there.
    # A corner set to "none" acts like the side it belongs to.
    reader.tap.left = page_up
    reader.tap.right = page_down
    reader.tap.top_left = refresh_feed
    reader.tap.top_right = bookmark
    reader.tap.bottom_left = delete
    reader.tap.bottom_right = none

    # Sideways swipes on a touchscreen. "right" is a finger moving from left to right.
    reader.swipe.right = next_article
    reader.swipe.left = previous_article
    list.swipe.left = refresh_feed
    list.swipe.right = refresh_all

    # Command for open_in_alternative_browser. The link is added at the end, for example:
    #   browser.alternative = firefox --private-window
    # Left empty on Linux, the desktop asks which app to use. Leave it empty in the Flatpak version:
    # its sandbox can't start another browser by name.
    browser.alternative =
""".trimIndent() + "\n"
