# Architecture

The Elm Architecture in Kotlin. One immutable `Model`, one `update` function that is the only place it changes, side
effects as plain data (`Cmd`), and a small runtime that carries them out.

```
            Msg (a tap, a scanned barcode, an answer from a catalogue, midnight)
             │
             ▼
   update(msg, model, env) ──────────────► Cmds ──► runtime and adapters ──► may send a Msg back
   app/elm, pure, no Android                         (file, catalogues, covers, notification, widget)
             │
             ▼
          Model ──► screens in feature/*/ui, each a function of the model and dispatch
             └──► subscriptions(model) ──► the session's clock, midnight
```

## Packages

Under `io.github.alexanderop.papier`:

```
core/                     Book, Reading, ISBN, days and texts: what every feature knows
core/ui/                  the shared Compose kit: theme, covers, sheets, steppers, bars
feature/<name>/           pure code: reading, library, find, stats, awards, journal, home, transfer
feature/<name>/ui/        its screens (and shell/ui, which holds them all; settings/ui)
feature/<name>/platform/  its Android side: find (network, scanner, photos), reading (notification), home (widget)
app/elm/                  Model, Msg, Cmd, Sub, update and selectors
app/state/                AppState, its JSON, migrations and repair
app/runtime/              Papier (the runtime), storage, backups, snackbars
```

`ArchitectureTest` checks on the compiled classes who may use whom. Pure code touches no Android, no file, no network;
features know each other only through the edges its tables list, each with a reason. `RulesTest` reads the sources: no
`!!`, no clock, no dice, no `throw` in pure code.

## A book, its edition and its readings

`Book` holds the work (title, authors), one `Edition` (binding, ISBN, length, cover) and a list of `Reading`s. Three
facts are derived and never saved, so they cannot disagree with what they come from:

| Fact | Read off |
| --- | --- |
| The shelf | The last reading: none, open, paused, finished or abandoned |
| The pages of an entry | Its position minus the position of the entry before it |
| Streaks, statistics, medals | The entries of all readings |

An ended reading keeps the length its edition had, so another edition later does not rewrite the past. A book finished
without logged entries credits its known pages to the selected finish date; without that date it counts only in all-time totals.
This fallback is derived, never saved as an entry, and never invents reading time. Detailed entries take precedence.

Book kind (Book, Manga or Comic) is independent from edition format. The optional saved kind overrides catalogue subjects; an unclassified book stays a Book. Open Library uses explicit subject classifications before cleanup, DNB uses comic classification and Japanese original language. A series can be recategorized together. Annual goals, their adaptive plan and goal bookshelf use only ordinary books; manga and comics have separate completion counts. Daily pages, time, streak and reading medals remain shared.

A series is a group of ordinary books. Each optional `Volume` stores its group ID, name, physical volume number and
ownership. Progress comes from finished readings, including earlier readings of a book being reread. The initial
lookup follows a German catalogue parent or searches Open Library for numbered English titles. Discovery is limited
to 100 results per request. A manual range can extend to 1,000. The five Seven Seas Homunculus pairs have a local
ISBN list because Open Library only indexes some of them. Unmatched slots never borrow the first book’s ISBN or pages.

## Finding a book

`feature/find/Search.kt` is a machine of its own: every search has an id, and only the answer with the id that is waited
for counts. A lookup first checks the small set of exact, publisher-verified missing editions in `PublisherEditions.kt`, then asks Open Library for the ISBN and its edition record for the exact length; an ISBN it does not
know goes to the German National Library. For 978-3 books without an exact print length or edition cover, the same library fills gaps
in the Open Library edition. Google Books is not used: without a key its shared quota is used up.

What an answer means is decided in pure code, tested with recorded real answers (`app/src/test/resources/catalog`). A
field that is missing or nonsense is left out, never the whole book. Until the exact length is known the usual one of the
work is shown as "about".

`Model.covers` lists the pictures on the phone. After every change `update` asks for those that are needed, missing and
not asked for yet. A 404 gives the cover up, no network keeps it for later.

## What is kept

`papier.json` in the app's files. A write goes to a second file and replaces the first in one step. A file that cannot be
read is never overwritten: the app says so and leaves it alone. `repaired` puts right what a hand-edited backup can get
wrong. A backup is a zip of that file and the reader's own cover photos.

A field that is null is left out of the file, so give a nullable field no default but null.

## Tests

| Layer | Where |
| --- | --- |
| Pure functions | `CoreTest`, `ReadingTest`, `FindTest`, `LibraryTest`, `StateTest` |
| Whole Msgs | `UpdateTest`, through `update` alone |
| Every order of taps | `WalkTest`: thousands of random Msgs, `assertRules` after each, a failure cut down to the few steps that matter |
| Files | `StorageTest` |
| Screens | `screens/`: the real activity on the JVM, at small, large-text and tablet sizes too |
| The signed APK | `bin/release-journey`, on the JVM in `bin/check` and on Android 16 and 17 emulators in CI |

`PAPIER_PICTURES=<folder> ./gradlew :app:testDebugUnitTest --tests '*PicturesTest'` draws the main screens.

## Adding something

1. A `Msg` named after what happened.
2. Its branch in `update`. Saving, covers, the widget and the notification follow by themselves.
3. A `Cmd` only if Android has to do something. The compiler points to `Papier.execute`.
4. The screen sends the Msg.
5. A test through `update`, and a kind of Msg for `WalkTest`, which fails until it sends every kind.
