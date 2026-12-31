#!/usr/bin/env bash
# Says whether the changes since BASE (default origin/main) need a job: prints "run" or "skip".
#   changed.sh [BASE] [check|nightly]
# scripts/check.sh and GitHub both ask this. When it cannot tell, it says "run".
set -uo pipefail
cd "$(dirname "$0")/.." || { echo run; exit 0; }
job=${2:-check}
from=$(git merge-base "${1:-origin/main}" HEAD 2>/dev/null) || { echo run; exit 0; }
# Uncommitted and new files count too. A renamed file counts under both names.
files=$(git diff --name-only --no-renames "$from" && git ls-files --others --exclude-standard) || { echo run; exit 0; }
# No changes at all: for the nightly tests there is nothing new to try.
if [[ -z "$files" ]]; then
  if [[ $job == nightly ]]; then echo skip; else echo run; fi
  exit 0
fi
# Words, pictures and licence texts do not change the program.
if grep -qvE '\.md$|^docs/|^licenses/|^LICENSE$' <<<"$files"; then echo run; else echo skip; fi
