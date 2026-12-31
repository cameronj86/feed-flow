# Timeline pagination

Why `selectFeeds` (`FeedItem.sq`) and the cursor handling in `FeedStateRepository`
look the way they do.

## Keyset cursor, never LIMIT/OFFSET

`OFFSET` addresses rows by position: "skip the first N of whatever this query
returns right now". The timeline filters `is_read = 0` while mark-as-read-on-scroll
flips rows to read *as the user scrolls*, so the result set shrinks underneath and
position N stops meaning the same row — each page then skips about a page worth of
unread articles. That was issue #1319.

A cursor addresses rows by identity instead ("the rows sorting strictly after *this*
row"), so it survives the set changing.

When mark-as-read-on-scroll is enabled, newly read articles stay in the current
in-memory list so its rows do not shift during scrolling, even if auto-hide is
saved as enabled. A fresh timeline query still applies the normal unread filter
when showing read articles is off. Auto-hide ("Hide right away") becomes
effective again when mark-as-read-on-scroll is disabled and showing read
articles is off; showing read articles always keeps them in the list.

Editing a feed (settings, name, category) doesn't reload either:
`FeedStateRepository.onFeedSourceEdited` updates the loaded articles where they are.
Rows are placed by index, so a reload would drop the articles already read above the
scroll position and move the list by that many rows. When the edit changes whether the
feed belongs in the current list (hidden from the timeline, moved to another category),
a scrolled list takes that change on the return to the top, like a refresh.

## The cursor is a pair

`pub_date` is not unique, so it can't identify a row alone. The `ORDER BY` breaks ties
on `url_hash`, and the cursor has to be that same `(pub_date, url_hash)` pair or paging
lands mid-way through same-timestamped articles and repeats or skips them.

## Why four branches

`pub_date` is nullable, and two things collide: SQLite sorts NULLs **first with ASC,
last with DESC**, and comparing a NULL date yields NULL rather than false — which
`WHERE` discards just like false. A plain comparison would therefore drop every undated
article permanently. Hence one branch per sort order, times whether the cursor itself
is dated:

| Sort | Cursor | Rows after it |
|---|---|---|
| DESC | dated | older dated rows, **plus all undated** (they're at the tail) |
| DESC | undated | only undated rows further along the tiebreak |
| ASC | dated | only later dated rows (undated already passed at the head) |
| ASC | undated | remaining undated rows, **plus all dated** |

## The Read list

It sorts by `read_at`, the date an article was read, and has its own order setting, so it has its own query (`selectReadFeeds`)
with the cursor `(read_at, pub_date, url_hash)`. `pub_date` is in it because everything marked as read at once shares a
`read_at`. Missing dates count as 0 in both the predicate and the `ORDER BY`, so it needs no null branches.

The `set_read_at_on_read` trigger sets `read_at` whenever `is_read` turns to 1. Articles read before that column existed,
or that were already read when they arrived, have none and sort as the oldest. A cloud sync clears and sets all flags
again, so `updateFeedItemReadAndBookmarked` puts the old dates back.

## Easy to break

- The first-page gate tests `:lastUrlHash IS NULL`, not `:lastPubDate` — a real cursor
  can legitimately hold a NULL date, so only the `NOT NULL` hash can mean "no cursor".
- Invalidate the cursor only *after* a query succeeds: a failed refresh leaves the list
  on screen, so a nulled cursor re-appends page one as duplicates.
- Selecting another feed is the exception: it clears the list and the cursor together,
  before the query, so there is nothing on screen for a stale cursor to continue.
- A page belongs to the feed it was queried for. Results that arrive after another feed was
  selected (`switchId` changed) are dropped, list and cursor alike.
- End of list is "last page shorter than page size", not `size % pageSize` —
  hide-read-items removes rows from the list, so its size proves nothing.
- The predicate must mirror the `ORDER BY` exactly. Change one, change the other.
