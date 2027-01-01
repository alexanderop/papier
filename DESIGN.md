# Papier's design

Papier is the sibling of [Eisen](https://github.com/alexanderop/eisen): the same dark surfaces, type, cards and
controls, with paper as the accent instead of lime. The covers bring the colour.

## Where things live

| Destination | What belongs there |
| --- | --- |
| Today | The open book, the goals, the week. Cards the reader chooses, resizes and orders. The gear opens Settings. |
| Library | Every book as a cover. Search, shelves, collections and order. Add book. |
| Journal | Quotes and notes, Daily Review, and the reading log day by day. |
| Stats | A year or all of them: books, pages, days, ratings, authors. Medals and sharing. |

Quick actions, the round button between them, holds what a reader does with a book in the other hand: log, start a
session, scan, keep a quote. A page over the tabs has a named Back. The system's Back closes the sheet, then the page,
then goes to Today.

## Building a screen

- `ScreenTitle` names a tab, `DetailHeader` a page, `SectionTitle` a part of it.
- One `PrimaryButton` a page: the next step. `HeroCard` is the one card that says what to do next.
- `ScreenInset` at the sides, 8 dp between related controls, 16 dp between groups.
- 48 dp for a finger, also at the largest text. Let rows wrap; do not shrink words. `LayoutScreenTest` walks every page
  at 320 dp, at 2x text and on a tablet.
- Colour never stands alone: a state has a word or a shape beside it.

## Covers

`BookCover` draws every book. Without a picture it is a cloth binding with the title set on it, the same colour each
time, so a library without a network still looks like one. The title always stands beside the cover as text.

## Sheets

`AppSheet` for everything that asks for a few values. Its title says what is asked, Close and a swipe change nothing,
and one button at the end saves. What is typed stays in the sheet until then.

## Text and numbers

`TextInput` for words, `IntStepper` for numbers, always with a maximum. The stepper takes a typed number, repeats while
it is held and moves with a sideways drag.

## Dates

`HistoricalDay` (Today, Yesterday, Pick date) for something that happened, `DayPickerDialog` for any other day. A day in
the future is not offered. "Not sure" is an answer for a book read long ago.

## Interaction catalogue

| Task | How |
| --- | --- |
| Log progress | Page, or percent. Supply a missing or estimated page count here to see the percentage. "I finished it" jumps to the end, and the last page opens Finish. |
| Correct an entry | Tap it on the book's page. The pages of the entry after it follow. |
| Time a session | Start session. Back leaves it running. Done reading opens the log with its minutes; closing that keeps the session paused. |
| Filter the library | Choose a reading status and type independently, then open Filters for edition format and genre/subject; clear a filter without losing the others. Edit a book to correct its type, with an explicit option for all volumes in a series. |
| Add one book | Search, scan, photograph the front, type the ISBN or write it down. Each way ends in the same preview. |
| Track a series | Open a book or scan preview, choose Track entire series, check the volume count and set Read through volume. Update series extends a run. Ownership is separate from reading. |
| Add a shelf | Scan on and on. The camera opens again by itself, nothing is on a shelf until the button says so. |
| Delete | At once, with Undo for eight seconds. Inside a sheet the button asks for a second tap. Undo is refused once the book has changed again. |
| Replace everything | Restoring a backup asks first, and can be undone. |
| Rate | Tap a star. Tap it again for the half, again for none. |

### Daily Review

The Today card (full, medium or simple) shows progress, or an invitation to save a quote; the Journal always has a Daily Review button. Open it for up to five due saved quotes a day, one at a time, with the original book and optional position. Again tomorrow schedules one day, Later three, Remembered at least seven and then doubles the interval up to 90 days. Feedback saves immediately with Undo, and Back or leaving the app retains the saved progress. Notes are not reviewed; edited quote text resets its review interval. The review requires no connection or account.
