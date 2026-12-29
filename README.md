# Papier

Your reading life on your phone: what you are reading, what you read, and the lines worth keeping. No account, no
server, no ads.

<p>
  <img src="docs/today.png" width="24%" alt="Today: the open book, goals and the week">
  <img src="docs/library.png" width="24%" alt="Library: every book as a cover">
  <img src="docs/book.png" width="24%" alt="A book with its reading log">
  <img src="docs/stats.png" width="24%" alt="Stats: a year in books">
</p>

Papier is an Android app (Android 16 or newer) and the sibling of [Eisen](https://github.com/alexanderop/eisen), a
workout tracker: iron and paper, the same architecture and the same look.

**[Download papier.apk](https://github.com/alexanderop/papier/releases/tag/android-latest)**, open it on your phone and
allow the install. A new version installs over the old one and keeps your library.

## What it does

- **Add books fast.** Scan the barcode, or a whole shelf book after book. Search by title, photograph the front, type the
  ISBN, or write a book down yourself. Covers come along.
- **Log in two seconds.** Page, percent or minutes. A timer for a reading session keeps counting while the phone is
  locked. Print, e-books and audiobooks.
- **Keep lines.** Photograph a passage and Papier types it out, on the phone. Daily Review resurfaces up to five saved quotes a day, at intervals you choose.
- **See your year.** Books, pages, hours, streaks, ratings, a calendar, and a picture to share. Fill your yearly
  bookshelf with the covers of finished books, or preview next year's goal in Stats.
- **Plan your reading.** Your editable yearly goal and recent books give you a weekly estimate in pages or minutes.
  Spread the remaining reading over the days left, and add the Reading mission widget to see today's share.
- **Make Today yours.** Nine cards in three sizes, in your order. A home-screen widget for the open book.
- **Read again, stop, correct.** Each reading keeps its own dates, stars and log. Nearly everything can be undone.
- **Take it with you.** Import from Goodreads. Back up to one file and restore it anywhere.

## Tracking a series

Choose **Track entire series** on a book or a scan preview. Check the edition and volume count, then set the last
volume you finished. Missing records get numbered entries you can edit. The unfiltered Library groups the books
together. Open the series to continue reading, track the copies you own or update progress as new volumes arrive.
Ungrouping keeps every book and its history.

## Your data

The library is a file on your phone. These requests leave it, and nothing else:

| When | What is sent | To |
| --- | --- | --- |
| You search | The words you typed | [Open Library](https://openlibrary.org) |
| You track a series | English series title, or German ISBN and series ID | Open Library for English titles, German National Library for German ISBNs |
| You scan or type an ISBN | The ISBN | Open Library, then the [German National Library](https://www.dnb.de) if it is unknown there or a German-group ISBN (978-3) lacks an exact print length or edition cover |
| A cover or description is missing | The number of the book or cover | Open Library, the German National Library for German covers, or Penguin Random House for missing Seven Seas covers |

Text on photos is read on the phone. The barcode and document cameras belong to Google Play services, which hand Papier
only the result, so the app has no camera permission.

## Build it

You need JDK 21 and the Android SDK.

```sh
./gradlew :app:assembleDebug     # app/build/outputs/apk/debug/app-debug.apk
bin/check                        # every test, lint and the debug build
```

[ARCHITECTURE.md](ARCHITECTURE.md) explains how it is put together, [DESIGN.md](DESIGN.md) how it looks and behaves.
Book data and covers belong to their publishers and to the catalogues they come from.
