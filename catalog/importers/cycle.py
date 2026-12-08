"""Preview written/oral or unspecified exam dates from the reviewed UniNA cycle-II layout."""
import argparse
import csv
import re
import sys
from datetime import date
from html.parser import HTMLParser
from urllib.request import urlopen


class CourseBlocks(HTMLParser):
    def __init__(self):
        super().__init__()
        self.article = False
        self.tag = None
        self.buffer = []
        self.blocks = []

    def handle_starttag(self, tag, attrs):
        if tag == "article":
            self.article = True
        if self.article and tag in ("p", "h3"):
            self.tag, self.buffer = tag, []

    def handle_data(self, text):
        if self.tag:
            self.buffer.append(text)

    def handle_endtag(self, tag):
        if tag == self.tag:
            self.blocks.append((tag, " ".join("".join(self.buffer).split())))
            self.tag = None
        if tag == "article":
            self.article = False


MONTHS = "gennaio febbraio marzo aprile maggio giugno luglio agosto settembre ottobre novembre dicembre".split()
EVENT = re.compile(r"(?:(Scritto|Orale):\s*)?(\d{1,2}) (" + "|".join(MONTHS) + r") (\d{4})", re.I)
COURSES = {"ISTOLOGIA ED EMBRIOLOGIA UMANA": "istologia", "BIOCHIMICA UMANA E BIOLOGIA MOLECOLARE": "biochimica-mol"}
FIELDS = ("plan", "course", "sitting", "session", "number", "kind", "date", "source")


def preview(html, source):
    parser = CourseBlocks()
    parser.feed(html)
    rows = []
    course = session = None
    for tag, text in parser.blocks:
        if tag == "h3":
            course, session = COURSES.get(text.upper()), None
        elif course and text.startswith("Sessione"):
            session = text
        elif course and text:
            dates = list(EVENT.finditer(text))
            if not session or not dates:
                raise ValueError(f"Riga da verificare: {text}")
            number = re.match(r"(\d+)[°º] appello", text)
            ordinal = int(number[1]) if number else 1
            key = "-".join(re.findall(r"[a-z0-9]+", session.lower()))
            sitting = f"2026-27/{course}/{key}/{ordinal}"
            for match in dates:
                kind, day, month, year = match.groups()
                iso = date(int(year), MONTHS.index(month.lower()) + 1, int(day))
                rows.append(("2025", course, sitting, session, ordinal, (kind or "non specificato").lower(), iso.isoformat(), source))
    if not rows or len({(r[2],r[5]) for r in rows}) != len(rows):
        raise ValueError("Prospetto vuoto o identità della prova ambigua")
    return rows


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("--url", default="https://m39.corsidistudio.unina.it/?p=6271")
    args = cli.parse_args()
    with urlopen(args.url, timeout=30) as response:
        rows = preview(response.read().decode(), args.url)
    writer = csv.writer(sys.stdout, delimiter="\t", lineterminator="\n")
    writer.writerow(FIELDS)
    writer.writerows(rows)
