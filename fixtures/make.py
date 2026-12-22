#!/usr/bin/env python3
"""Writes a sample library as Papier saves it: fixtures/make.py [today] > papier.json   (default: the day of the tests).

The books and covers are real records of Open Library. The reader, their dates, ratings, notes and quotes are made up.
"""
import datetime
import json
import sys

today = datetime.date.fromisoformat(sys.argv[1]) if len(sys.argv) > 1 else datetime.date(2026, 11, 25)
day = lambda ago: (today - datetime.timedelta(days=ago)).isoformat()
at = lambda ago, hour=21: int(datetime.datetime.combine(today - datetime.timedelta(days=ago), datetime.time(hour), datetime.timezone.utc).timestamp() * 1000)

BOOKS = [
    # id, title, author, cover, pages, work, isbn, first published, subjects
    ("hail", "Project Hail Mary", "Andy Weir", 15208263, 496, "OL21745884W", "9780593395561", 2021, ["Science fiction", "Space"]),
    ("darkness", "The Left Hand of Darkness", "Ursula K. Le Guin", 14920821, 304, "OL59800W", None, 1969, ["Science fiction", "Classics"]),
    ("piranesi", "Piranesi", "Susanna Clarke", 15155469, 272, "OL20893680W", "9781526622419", 2020, ["Fantasy"]),
    ("tomorrow", "Tomorrow, and Tomorrow, and Tomorrow", "Gabrielle Zevin", 15154388, 418, "OL26004554W", None, 2022, ["Fiction", "Friendship"]),
    ("pragmatic", "The Pragmatic Programmer", "Andrew Hunt", 15277449, 352, "OL5748544W", "9780201616224", 1999, ["Computer programming"]),
    ("klara", "Klara and the Sun", "Kazuo Ishiguro", 14689820, 330, "OL20883297W", "9780735281264", 2019, ["Science fiction", "Friendship"]),
    ("stoner", "Stoner", "John Williams", 11335249, 293, "OL3511459W", "9788379990719", 1965, ["Fiction", "Classics"]),
    ("empire", "A Memory Called Empire", "Arkady Martine", 11210607, 464, "OL20157046W", "9781529019704", 2019, ["Science fiction", "Space"]),
    ("verwandlung", "Die Verwandlung", "Franz Kafka", 15113292, 91, "OL498556W", None, 1915, ["Classics"]),
    ("never", "Never Let Me Go", "Kazuo Ishiguro", 13160732, 319, "OL59038W", "9781400078776", 2005, ["Science fiction", "Friendship"]),
    ("dispossessed", "The Dispossessed", "Ursula K. Le Guin", 15360828, 358, "OL59863W", None, 1974, ["Science fiction", "Classics"]),
    ("exhalation", "Exhalation", "Ted Chiang", 8793546, 338, "OL20149336W", "9781101947883", 2014, ["Science fiction", "Short stories"]),
    ("circe", "Circe", "Madeline Miller", 15176841, 404, "OL18012166W", "9781526612519", 2018, ["Fantasy", "Mythology"]),
    ("remains", "The Remains of the Day", "Kazuo Ishiguro", 95742, 253, "OL59048W", "9780571154913", 1989, ["Fiction"]),
    ("systems", "Thinking in Systems", "Donella H. Meadows", 15208489, 240, "OL3737036W", "9781603580557", 2008, ["System theory"]),
]


def reading(name, pages, started, ended=None, rating=None, review="", upto=None, outcome="finished", paused=False, step=2, last=0):
    """Even steps from the first day to the last; [upto]: where an open reading stands, [last]: days since its newest entry."""
    last = ended if ended is not None else last
    days = list(range(started, last - 1, -step))
    if days[-1] != last:
        days.append(last)
    goal = upto or pages
    entries = [{"id": f"{name}-{i}", "day": day(ago), "at": at(ago), "position": goal * (i + 1) // len(days), **({"seconds": 1500 + (ago * 37) % 1500} if ago % 3 else {})}
               for i, ago in enumerate(days)]
    out = {"id": f"r-{name}", "started": day(started), "entries": entries}
    if ended is not None:
        out |= {"ended": day(ended), "outcome": outcome, "length": pages}
    if rating:
        out["rating"] = rating
    if review:
        out["review"] = review
    if paused:
        out["paused"] = True
    return out


READINGS = {
    "hail": [reading("hail", 496, 12, upto=306, step=1, last=1)],
    "pragmatic": [reading("pragmatic", 352, 20, upto=96, step=7, last=6)],
    "empire": [reading("empire", 464, 90, upto=140, paused=True, step=10, last=50)],
    "piranesi": [reading("piranesi", 272, 31, 22, 10, "The House is the kindest place I have been this year.")],
    "tomorrow": [reading("tomorrow", 418, 60, 40, 8)],
    "klara": [reading("klara", 330, 95, 78, 9)],
    "never": [reading("never", 319, 150, 131, 9)],
    "remains": [reading("remains", 253, 190, 176, 10, "Everything important is what he does not say.")],
    "exhalation": [reading("exhalation", 338, 260, 230, 8)],
    "stoner": [reading("stoner", 293, 420, 402, 10), reading("stoner-2", 293, 300, 290, 9)],
    "verwandlung": [{"id": "r-verwandlung", "outcome": "finished", "length": 91, "rating": 7}],
    "circe": [reading("circe", 404, 210, 200, None, outcome="abandoned", upto=120)],
}
# Twelve pages this morning: Today is on its way and not done.
READINGS["hail"][0]["entries"].append({"id": "hail-today", "day": day(0), "at": at(0, 7), "position": 318, "seconds": 1320})
NOTES = {
    "piranesi": [("quote", "The Beauty of the House is immeasurable; its Kindness infinite.", 5, 30), ("note", "Read it again in winter. The tides need a cold evening.", 180, 24)],
    "darkness": [("quote", "It is good to have an end to journey toward; but it is the journey that matters, in the end.", 220, 15)],
    "remains": [("note", "Stevens says the word dignity whenever he is about to lose something.", 115, 180)],
}

books = [{
    "id": id, "title": title, "authors": [author], "work": f"/works/{work}", "firstPublished": first, "subjects": subjects, "added": at(430 - 20 * i),
    "edition": {"length": pages, "cover": f"https://covers.openlibrary.org/b/id/{cover}-L.jpg", **({"isbn": isbn} if isbn else {})},
    "readings": READINGS.get(id, []),
    "notes": [{"id": f"n-{id}-{n}", "kind": kind, "text": text, "position": page, "at": at(ago)} for n, (kind, text, page, ago) in enumerate(NOTES.get(id, []))],
    "collections": ["c-space"] if "Space" in subjects else [],
} for i, (id, title, author, cover, pages, work, isbn, first, subjects) in enumerate(BOOKS)]
json.dump({"app": "papier", "version": 1, "books": books, "collections": [{"id": "c-space", "name": "Far from Earth"}], "goals": {"unit": "pages", "daily": 25, "yearly": 12}},
          sys.stdout, ensure_ascii=False, indent=1)
