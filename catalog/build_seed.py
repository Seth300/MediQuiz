"""Rebuild the editorial SQLite snapshot from reviewed UniNA transcriptions."""
import csv
import sqlite3
from pathlib import Path

from quiz_seed import populate

ROOT = Path(__file__).resolve().parent
DEST = ROOT / "bundle" / "catalog-v1.sqlite"


def read(name):
    with (ROOT / "data" / (name + ".tsv")).open(encoding="utf-8") as file:
        return list(csv.reader(file, delimiter="\t"))[1:]


def build(path):
    with sqlite3.connect(path) as db:
        db.execute("PRAGMA foreign_keys=ON")
        db.executescript("""
            CREATE TABLE plans(id TEXT PRIMARY KEY, title TEXT NOT NULL, source TEXT NOT NULL);
            CREATE TABLE courses(id TEXT PRIMARY KEY, title TEXT NOT NULL);
            CREATE TABLE placements(plan TEXT REFERENCES plans, year INT CHECK(year BETWEEN 1 AND 6),
                semester INT CHECK(semester IN (1,2)), course TEXT REFERENCES courses, module TEXT NOT NULL,
                PRIMARY KEY(plan,course,module));
            CREATE TABLE sheets(plan TEXT, course TEXT, module TEXT, source TEXT NOT NULL,
                PRIMARY KEY(plan,course,module),
                FOREIGN KEY(plan,course,module) REFERENCES placements(plan,course,module));
            CREATE TABLE dates(plan TEXT REFERENCES plans, course TEXT REFERENCES courses, sitting TEXT, session TEXT,
                number INTEGER, kind TEXT, date TEXT NOT NULL, source TEXT NOT NULL, PRIMARY KEY(sitting,kind));
            CREATE TABLE materials(id TEXT PRIMARY KEY,plan TEXT REFERENCES plans,course TEXT REFERENCES courses,
                title TEXT, version TEXT, url TEXT, sha256 TEXT, size INTEGER);
            CREATE TABLE activities(plan TEXT REFERENCES plans, year INT, semester TEXT, title TEXT, cfu INTEGER,
                PRIMARY KEY(plan,year,semester,title));
            CREATE TABLE programs(plan TEXT, course TEXT, module TEXT, academic_year TEXT, acquired TEXT, body TEXT,
                PRIMARY KEY(plan,course,module), FOREIGN KEY(plan,course,module) REFERENCES sheets(plan,course,module));
            CREATE TABLE quiz(id INTEGER PRIMARY KEY, revision INTEGER, course TEXT REFERENCES courses,
                subject TEXT, prompt TEXT, correct INTEGER);
            CREATE TABLE options(question INTEGER REFERENCES quiz, id INTEGER, label TEXT, PRIMARY KEY(question,id));
            CREATE TABLE aliases(alias TEXT PRIMARY KEY, course TEXT REFERENCES courses);
        """)
        for table in ("plans", "courses", "placements", "sheets", "programs", "activities", "materials", "dates", "aliases"):
            rows = read(table)
            params = ",".join("?" for _ in rows[0])
            db.executemany(f"INSERT INTO {table} VALUES ({params})", rows)
        populate(db, ROOT.parent / "questions")
        db.execute("PRAGMA user_version=1")


if __name__ == "__main__":
    DEST.parent.mkdir(exist_ok=True)
    temp = DEST.with_suffix(".tmp")
    temp.unlink(missing_ok=True)
    build(temp)
    temp.replace(DEST)
