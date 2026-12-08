"""One scheduled poll. Only the server process receives the Supabase service key."""
import argparse
import json
import os
import re
import sys
from datetime import datetime, timedelta, timezone
from html.parser import HTMLParser
from pathlib import Path
from urllib.parse import urljoin, urlsplit
from urllib.request import Request, urlopen

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / "catalog" / "importers"))
from cycle import preview


class CycleIndex(HTMLParser):
    def __init__(self):
        super().__init__()
        self.article = False
        self.href = None
        self.text = []
        self.links = {}

    def handle_starttag(self, tag, attrs):
        if tag == "article":
            self.article = True
        elif tag == "a" and self.article:
            self.href = dict(attrs).get("href")
            self.text = []

    def handle_data(self, data):
        if self.href:
            self.text.append(data)

    def handle_endtag(self, tag):
        if tag == "article":
            self.article = False
        elif tag == "a" and self.href:
            title = " ".join("".join(self.text).split())
            match = re.fullmatch(r"Calendario Esami ([IVX]+) Ciclo", title, re.I)
            if match:
                self.links[match[1].upper()] = self.href
            self.href = None


def page(url):
    address = urlsplit(url)
    if address.scheme != "https" or address.hostname != "m39.corsidistudio.unina.it":
        raise ValueError("Origine UniNA da verificare")
    with urlopen(url, timeout=30) as response:
        return response.read().decode("utf-8")


def collect(index_url, year):
    parser = CycleIndex()
    parser.feed(page(index_url))
    if not parser.links:
        raise ValueError("Indice senza cicli riconoscibili")
    rows, issues = [], []
    for cycle, link in parser.links.items():
        url = urljoin(index_url, link)
        issue = dict(identity=f"{year}/ciclo-{cycle}", source=url)
        try:
            html = page(url)
            if cycle != "II":
                issues.append(dict(issue, reason="Ciclo da riconciliare prima della pubblicazione"))
                continue
            full_year = year[:4] + "/" + str(int(year[:4]) + 1)
            if full_year not in html:
                raise ValueError("Anno di validità non corrispondente")
            for plan,course,sitting,session,number,kind,day,source in preview(html,url):
                key = year.replace("/", "-") + "/" + sitting.split("/",1)[1]
                rows.append(dict(plan=plan, course=course, proof=f"{key}/{kind}", session=session,
                                 number=number, kind=kind, date=day, source=source, restriction=""))
            issues.append(dict(issue, reason="Basi della medicina ed etica medica: verificare la denominazione"))
        except (ValueError, OSError) as exc:
            issues.append(dict(issue, reason=str(exc)))
    return rows, issues


def rpc(name, data):
    key = os.environ["SUPABASE_SERVICE_ROLE_KEY"]
    url = os.environ["SUPABASE_URL"].rstrip("/") + "/rest/v1/rpc/" + name
    request = Request(url, data=json.dumps(data).encode(), headers={
        "apikey":key, "Authorization":"Bearer " + key, "Content-Type":"application/json"})
    with urlopen(request, timeout=45) as response:
        body = response.read()
        return json.loads(body) if body else None


if __name__ == "__main__":
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("--preview", action="store_true")
    cli.add_argument("--index", default="https://m39.corsidistudio.unina.it/?p=4396")
    cli.add_argument("--year", default="2026/27")
    args = cli.parse_args()
    if args.preview:
        rows, issues = collect(args.index,args.year)
        print(json.dumps({"dates":rows,"review":issues}, ensure_ascii=False))
    else:
        config = rpc("calendar_dashboard",{})["config"]
        fetched = config["fetched_at"]
        if not config["requested"] and fetched and datetime.fromisoformat(fetched) + timedelta(hours=config["interval_hours"]) > datetime.now(timezone.utc):
            sys.exit(0)
        url, year = config["index_url"], config["academic_year"]
        try:
            rows, issues = collect(url, year)
        except (ValueError,OSError) as exc:
            rows, issues = [], [dict(identity=year+"/indice",reason=str(exc),source=url)]
        rpc("receive_calendar",dict(p_url=url,p_year=year,p_rows=rows,p_issues=issues))
