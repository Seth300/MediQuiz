#!/usr/bin/env bash
# Run only on a fresh CI emulator with no existing MediQuiz installation.
set -euo pipefail
app=com.example.mediquiz
if adb shell pm path "$app" | grep -q '^package:'; then
  echo 'Serve un emulatore di test pulito.' >&2
  exit 1
fi
root=$(pwd)
checkout=$(mktemp -d)
git worktree add --detach "$checkout" bc4546aa4d4c2b1c6f241226e1dc113637b88a47
trap 'git worktree remove --force "$checkout"' EXIT
(cd "$checkout" && bash gradlew :app:assembleDebug)
adb install "$checkout/app/build/outputs/apk/debug/app-debug.apk"
adb shell am start -n "$app/.MainActivity"
# Let Room initialize its real baseline schema before inserting the fixture.
for attempt in $(seq 1 60); do
  if adb shell run-as "$app" ls databases/quiz_database >/dev/null 2>&1; then break; fi
  sleep 1
done
adb shell am force-stop "$app"
adb exec-out run-as "$app" cat databases/quiz_database > "$checkout/fixture.db"
for suffix in -wal -shm; do
  if adb shell run-as "$app" test -f "databases/quiz_database$suffix"; then
    adb exec-out run-as "$app" cat "databases/quiz_database$suffix" > "$checkout/fixture.db$suffix"
  fi
done
python3 - "$checkout/fixture.db" <<'PY'
import sqlite3,sys
db=sqlite3.connect(sys.argv[1])
assert db.execute('pragma user_version').fetchone()==(7,)
db.execute('pragma journal_mode=delete')
db.execute("insert or replace into quiz_statistics(examId,totalQuizzesCompleted,subjectStats) values('au2',7,'{}')")
db.execute("""insert into questions(id,examId,questionText,listOfAnswers,correctAnswer,subject)
              values(90001,'au2','Fixture aggiornamento','fixture A","fixture B','fixture A','SNC')""")
db.execute("insert into incorrect_answer_log(questionId,userAnswer,timestamp) values(90001,'fixture B',1)")
db.commit();db.close()
PY
adb shell run-as "$app" rm -f databases/quiz_database-wal databases/quiz_database-shm
adb shell -T "run-as $app sh -c 'cat > databases/quiz_database'" < "$checkout/fixture.db"
adb install -r "$root/app/build/outputs/apk/debug/app-debug.apk"
adb install -r "$root/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk"
adb shell am instrument -w -e installedUpgrade true -e class "$app.InstalledUpgradeTest" "$app.test/androidx.test.runner.AndroidJUnitRunner" | tee "$checkout/result"
grep -q 'OK (1 test)' "$checkout/result"
