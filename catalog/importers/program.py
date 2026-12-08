"""Extract a reviewable Italian syllabus from a selected official course sheet."""
import argparse
import hashlib
import json
import re
import subprocess
from datetime import date
from urllib.request import urlopen


def extract(pdf: bytes):
    if not pdf.startswith(b"%PDF-"):
        raise ValueError("Il documento non è un PDF")
    result = subprocess.run(["pdftotext", "-layout", "-", "-"], input=pdf, capture_output=True, check=True, timeout=30)
    text = result.stdout.decode("utf-8")
    headings = list(re.finditer(r"(?im)^[ \t]*(?:PROGRAMMA LEZIONI|PROGRAMMA DEL CORSO|CONTENUTI DEL CORSO)[ \t]*$", text))
    if len(headings) != 1:
        raise ValueError("Intestazione del programma assente o ambigua")
    contents = text[headings[0].end():]
    end = re.search(r"(?im)^[ \t]*(?:CONTENTS|TUTOR|MATERIALE DIDATTICO|TESTI CONSIGLIATI)\s*:?[ \t]*$", contents)
    if not end:
        raise ValueError("Fine del programma da verificare")
    program = contents[:end.start()].strip()
    if not program or len(program) > 200000:
        raise ValueError("Programma vuoto o troppo lungo")
    return program


def preview(url, year):
    with urlopen(url, timeout=30) as response:
        pdf = response.read(16 * 1024 * 1024 + 1)
    if len(pdf) > 16 * 1024 * 1024:
        raise ValueError("Documento oltre il limite di 16 MiB")
    return dict(source=url, year=year, acquired=date.today().isoformat(),
                sha256=hashlib.sha256(pdf).hexdigest(), body=extract(pdf))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("url")
    parser.add_argument("--year", required=True)
    args = parser.parse_args()
    print(json.dumps(preview(args.url, args.year), ensure_ascii=False, indent=2))
