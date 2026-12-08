"""Reviewable extraction of UniNA cycle headings, numbered sittings and dated proofs."""
import argparse
import csv
import re
import sys
from datetime import date
from html.parser import HTMLParser
from pathlib import Path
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
        if self.article and tag in ("p", "h2", "h3"):
            self.tag, self.buffer = tag, []
        elif tag == "br" and self.tag:
            self.buffer.append("\n")

    def handle_data(self, text):
        if self.tag:
            self.buffer.append(text)

    def handle_endtag(self, tag):
        if tag == self.tag:
            for line in "".join(self.buffer).splitlines():
                line = " ".join(line.split())
                if line:
                    self.blocks.append((tag, line))
            self.tag = None
        if tag == "article":
            self.article = False


MONTHS = "gennaio febbraio marzo aprile maggio giugno luglio agosto settembre ottobre novembre dicembre".split()
EVENT = re.compile(r"(?:(Scritto|Orale):\s*)?(\d{1,2})[°º]? (" + "|".join(MONTHS) + r") (\d{4})", re.I)
FIELDS = ("plan", "course", "sitting", "session", "number", "kind", "date", "source")


def extract_cycle(html, source, year, cycle):
    parser = CourseBlocks()
    parser.feed(html)
    if not parser.blocks or year[:4] + "/" + str(int(year[:4]) + 1) not in html:
        raise ValueError("Pagina vuota o anno di validità non corrispondente")
    mapping_file = Path(__file__).resolve().parents[1] / "data" / "calendar-mapping.tsv"
    with mapping_file.open(encoding="utf-8") as file:
        mapping = {r["heading"]: r for r in csv.DictReader(file, delimiter="\t")
                   if r["year"] == year and r["cycle"] == cycle}
    rows, issues, seen = [], [], set()
    heading, target, session = "", None, ""
    restriction = next((text for _,text in parser.blocks if re.search(r"riservat|immatricolat|coort",text,re.I)), "")
    if restriction:
        return [], [("ammissibilita", restriction + " · Verificare identità e ammissibilità delle prove.")]
    for tag, text in parser.blocks:
        if tag.startswith("h"):
            if text.startswith("CALENDARIO"):
                continue
            heading, target, session = text.upper(), mapping.get(text.upper()), ""
            if target is None:
                issues.append((heading,"Associazione da verificare: " + text))
        elif target and text.startswith("Sessione"):
            session = text
        elif target and not text.startswith("Nota di verifica"):
            label = re.match(r"[\\–—\-\s]*(\d+)[°º] appello", text)
            number = int(label[1]) if label else 1
            key = "-".join(re.findall(r"[a-z0-9]+", session.lower()))
            # Keep the identities already shipped for cycle II; other cycles include the
            # module's cycle to distinguish simultaneous sittings of the same annual course.
            course = target["course"]
            scope = course if cycle == "II" else cycle + "/" + course
            sitting = f"{year.replace('/','-')}/{scope}/{key}/{number}"
            events = list(EVENT.finditer(text))
            residue = EVENT.sub("",text[label.end():] if label else text).strip(" –—-:|\\")
            if not session or not events or residue or (not label and "recupero" not in session.lower()):
                issues.append((sitting + "/" + text, f"{heading} · {session} · {text}"))
                continue
            for event in events:
                kind, day, month, event_year = event.groups()
                iso = date(int(event_year), MONTHS.index(month.lower()) + 1, int(day))
                kind = (kind or "non specificato").lower()
                if (sitting,kind) in seen:
                    raise ValueError(f"Prova ambigua: {heading}, {session}, {number}")
                seen.add((sitting,kind))
                rows.append((target["plan"],course,sitting,session,number,kind,iso.isoformat(),source))
    if not rows and not issues:
        raise ValueError("Nessuna prova o intestazione riconoscibile")
    return rows, issues


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("--url", default="https://m39.corsidistudio.unina.it/?p=6271")
    cli.add_argument("--year", default="2026/27")
    cli.add_argument("--cycle", default="II")
    args = cli.parse_args()
    with urlopen(args.url, timeout=30) as response:
        rows, issues = extract_cycle(response.read().decode(), args.url, args.year, args.cycle)
    for _,issue in issues:
        print(issue,file=sys.stderr)
    writer = csv.writer(sys.stdout, delimiter="\t", lineterminator="\n")
    writer.writerow(FIELDS)
    writer.writerows(rows)
