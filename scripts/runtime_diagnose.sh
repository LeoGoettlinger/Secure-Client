#!/usr/bin/env bash
#
# Collects the state of the running game for the CI.
#
# The log of the game is the only thing that says why a check did not do anything.
# The annotation of a step is limited, so the script puts the end of the log and a
# stack trace of the threads of the game into one file - that is enough to see where
# the client is waiting.
#
# Usage:
#   runtime_diagnose.sh <logfile> <outputfile>          # collect the state
#   runtime_diagnose.sh <logfile> <outputfile> annotate # publish it as annotation

set -uo pipefail

LOG="${1:-client.log}"
OUT="${2:-diagnosis.txt}"
MODE="${3:-collect}"

# How much of the log goes into the annotation. The end of the log is the interesting
# part: the last line says what the client did last.
TAIL_BYTES=20000
ANNOTATION_CHARS=8000

if [ "${MODE}" = "annotate" ]; then
	# The annotation of a step may not be bigger than 64 KB. The percent sign has to
	# be escaped, and it can make the text five times bigger - so the text is cut.
	MESSAGE="$(tr '%' '%25' < "$OUT" 2>/dev/null | tr '\r' ' ' | tr '\n' '|' | cut -c1-"$ANNOTATION_CHARS")"

	echo "::error title=Diagnose::${MESSAGE}"
	exit 0
fi

{
	echo "### The last lines of the log"
	echo
	echo '```'
	tail -c "$TAIL_BYTES" "$LOG" 2>/dev/null | tail -c "$ANNOTATION_CHARS"
	echo
	echo '```'
} > "$OUT" 2>&1

# The threads of the game say where it is waiting. The dump is only possible while
# the game is still running - that is why the script runs before the game is killed.
GAME_PID="$(pgrep -f KnotClient 2>/dev/null | head -1 || true)"

if [ -n "${GAME_PID}" ]; then
	JCMD="$(command -v jcmd 2>/dev/null || true)"

	if [ -z "${JCMD}" ] && [ -n "${JAVA_HOME:-}" ]; then
		JCMD="${JAVA_HOME}/bin/jcmd"
	fi

	if [ -n "${JCMD}" ] && [ -x "${JCMD}" ]; then
		{
			echo
			echo "### The threads of the game (pid ${GAME_PID})"
			echo
			echo '```'
			"${JCMD}" "${GAME_PID}" Thread.print 2>&1 \
				| grep -a -A 14 -E '"(secure-client|Render thread|main|Client thread)"' \
				| head -150
			echo '```'
		} >> "$OUT" 2>&1
	fi
fi
