# Working on Wearable Freedom

## Before every push

1. Once per copy of the project: `git config core.hooksPath .githooks`. It switches on the push guard.
2. Run `bash scripts/check.sh`. It is the same command GitHub runs. It needs the Android SDK. It also lints the workflows and shell scripts when `shellcheck` and `actionlint` are installed, with or without the SDK. Without the SDK it says so and lets the push through, so GitHub is the first to check it: read the result on the pull request before you merge, and say that you have not tried it.
3. Push a branch and open a pull request. `main` is locked and takes nothing else.

Never use `git push --no-verify`.

## When GitHub fails

- Reproduce it here first, then push the fix. Do not push to find out whether something works.
- After two failed rounds on the same pull request, stop and tell Mehul what fails and why.

## Tests

- No test may depend on a live website, or fail because a machine is slow. Leave a wide margin on any time limit.
- Do not raise a limit, skip a test or add a retry to get a pass, unless you say so in the pull request.

## The pipeline

- A pull request that changes only documentation or licence texts skips the build. `scripts/changed.sh` decides, here
  and on GitHub, also for whether there is something new to test at night.
- Actions are pinned to a commit. Dependabot proposes new versions once a month.

## The emulator tests

They run on GitHub every night when something changed, not on every push. When you change how calls move, permissions,
the background service or anything Android treats differently per version, start them on your branch before merging and
read the result: `gh workflow run emulators.yml --ref <branch>`.
