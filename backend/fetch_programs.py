"""Poll the configured UniNA syllabus PDFs independently of the calendar poll."""
from datetime import datetime, timezone, timedelta
from subprocess import SubprocessError
from fetch_calendar import rpc
from program import preview


def poll():
    for source in rpc("program_previews", {}):
        last = source["fetched_at"]
        if not source["requested"] and last and datetime.fromisoformat(last) + timedelta(hours=source["hours"]) > datetime.now(timezone.utc):
            continue
        values = {f"p_{key}":source[key] for key in ("plan","course","module","url")}
        values["p_year"] = source["academic_year"]
        try:
            item = preview(source["url"],source["academic_year"])
            values.update(p_body=item["body"],p_sha=item["sha256"],p_error=None)
        except (ValueError,OSError,SubprocessError) as exc:
            values.update(p_body=None,p_sha=None,p_error=str(exc))
        rpc("receive_program",values)


if __name__ == "__main__":
    poll()
