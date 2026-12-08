"""Structural validation only. The historical bank is a clearly marked pilot fixture."""
import json
from pathlib import Path


def populate(db, questions_dir: Path):
    exams = json.loads((questions_dir / "exams.json").read_text())
    topics = {e["id"]: {s["id"] for g in e["subjectGroups"] for s in g["subjects"]} for e in exams}
    historical = {row[0] for row in db.execute("SELECT course FROM placements WHERE plan='2019'")}
    aliases = dict(db.execute("SELECT alias,course FROM aliases"))
    rows = json.loads((questions_dir / "question.json").read_text())
    if not rows or len({q["id"] for q in rows}) != len(rows):
        raise ValueError("ID mancanti o duplicati")
    for q in rows:
        course = aliases.get(q["examId"], q["examId"])
        if course not in historical:
            raise ValueError(f"Esame assente dal piano storico: {course}")
        options = q["questionAnswers"]
        if q["examId"] not in topics or q["subject"] not in topics[q["examId"]]:
            raise ValueError(f"Associazione sconosciuta: {q['id']}")
        if options.count(q["correctAnswer"]) != 1 or not q["questionText"].strip() or len(options) < 2:
            raise ValueError(f"Quesito non valido: {q['id']}")
        if len(set(options)) != len(options):
            # Two indistinguishable labels in the original item 131.
            continue
        db.execute("INSERT INTO quiz VALUES (?,?,?,?,?,?)",
                   (q["id"], 1, course, q["subject"], q["questionText"], options.index(q["correctAnswer"])))
        db.executemany("INSERT INTO options VALUES (?,?,?)",
                       ((q["id"], i, text) for i, text in enumerate(options)))
