# Home release procedures

Read by the global `ship-it`, `hotfix-it` and `install-release` skills. Each section is this project's full procedure for that command; the skills' "Never" rules still apply.

## Ship it

Four variants, one flow:

| Phrase | RC? | Step 7 |
|---|---|---|
| ship it | no | dispatch now |
| ship it at <time> | no | queue |
| rc this | yes | dispatch now |
| rc this at <time> | yes | queue |

Don't pause to confirm beyond the questions below. `dev` is protected; ship normally runs on a feature branch with a PR into `dev`.

### 1. Branch

**Ship:**
- On a feature branch: use it.
- On `main`: always create a new feature branch (never ship from `main`).
- On `dev`: ask (`AskUserQuestion`) **feature branch** (default) or **override and ship from `dev`**.
  - Feature branch: `feature/<slug from git diff --stat and recent commits>`, fallback `feature/ship-<versionName>-<git rev-parse --short HEAD>`.
  - Override: stay on `dev`, skip step 5, run step 7 against `dev`, and say in the report it was an on-dev override.

**RC:** always a new RC branch. Ask: **append `-rc` to the current branch name** (default; don't double-suffix if it already ends in `-rc`) or **a different name** (use verbatim, append `-rc` if missing, prefix `feature/` if it has no slash). From `main`, ask for a name. Create it from `HEAD` and switch before touching patch notes.

### 2. Release notes and version (mandatory, before committing)

Follow the `release-notes` skill and the `## Release notes` block in CLAUDE.md. In short:
- Ask: **append/update existing sections** (default) or **clear and start fresh**. Skip this question when the footer version is ahead of the latest released `v*` tag (future-release notes: always append).
- Draft from the diff: one line per entry, user framing, no paths/class names/PR numbers/jargon, **no em dashes**, under existing headings.
- Ask: **bump version? If so, what?** (default no). Any answer other than "no" is the new footer version, verbatim.
- `versionName` in `app/build.gradle.kts` must match the footer in this same run. Ask whether to bump `versionCode` (only if yes).
- **Ship strips `-rc`:** if the current version ends in `-rc`, remove it from both, bumped or not (`3.1.2-rc` → `3.1.2`).
- **RC adds `-rc`:** footer and `versionName` must end in `-rc` (`3.1.1` → `3.1.1-rc`), bumped or not, never doubled.
- **Hidden build naming:** the hidden flavor's `h` goes before `-rc` (`3.1.2h-rc`, APK `jarngreipr-3.1.2h-rc.apk`, never `3.1.2-rch`). This comes from the `hidden` flavor in `app/build.gradle.kts`, the "Rename APK" step of `build-hidden-release.yml`, and `UpdateChecker` (strips `-rc`, then checks for a trailing `h`). Keep all three in sync; only ever write the plain `-rc` form.

### 3. Commit

Stage every changed file **by explicit path** (from `git status --porcelain`), excluding anything that looks like a secret (`.env`, `credentials*`, keystores). Release notes and the version bump are part of this commit. Short message saying why. Nothing to commit → skip, no empty commit.

### 4. Push

`git push -u origin <branch>`.

### 5. PR to `dev`

No PR yet: `gh pr create --base dev --head <branch> --title "<under 70 chars>" --body "## Summary\n…\n\n## Test plan\n…"` from the branch's commits. PR exists: the push already updated it. Never merge here.

### 7. Build Release

Inputs: `create_release=true`, `release_tag=v<versionName>`, `release_name=v<versionName>` (must match the footer), `build_hidden=true`, `prerelease=false` for ship / `true` for RC.

**Now:**
```sh
gh workflow run build-release.yml --ref <branch> \
  -f create_release=true -f release_tag=v<versionName> -f release_name=v<versionName> \
  -f prerelease=<false|true> -f build_hidden=true
```

**At <time>** (queued via the `release-queue` branch, read every 15 minutes by `.github/workflows/scheduled-build-release.yml`; only works once that workflow is on `dev`, otherwise say so and offer a normal ship):
1. Confirm the exact date and time with `AskUserQuestion` even if it looks clear: "Today at <time> ET" / "Tomorrow at <time> ET" / "Other". Eastern time unless the user names another zone. If today's slot passed, offer tomorrow first.
2. `scripts/schedule-release.sh <branch> v<versionName> "<YYYY-MM-DD HH:MM>"`, plus `--prerelease` for RC. `--dry-run` checks the time math.

### 8. Report

- Now: the PR URL (`gh pr view --json url -q .url`) and the run URL (`gh run list --workflow=build-release.yml --branch <branch> --limit 1 --json url -q '.[0].url'`).
- Queued: the PR URL, the time in ET and UTC, that GitHub may start it 15 to 30 minutes late, and how to cancel (`scripts/schedule-release.sh --cancel v<versionName>`; `--list` shows the queue). Don't delete or rename the branch before then.

### 9. Merge?

Ask: **leave it open for review** (default) or **merge into `dev` now**. Merge: `gh pr merge <n> --merge --delete-branch=false` (keep the branch; the run may still be attaching artifacts). Skip on the on-dev override.

### Never

Ship from `main`; merge into `dev` without the step 9 "merge"; delete the feature branch; force-push; skip hooks; em dashes in release notes; run CI against `dev` without the on-dev override.

## Install release

APK: `app/hidden/release/app-hidden-release.apk`.

1. Check it's signed (`apksigner verify --print-certs <apk>` from the Android SDK `build-tools`).
2. Not signed:
   - If you can sign it yourself (the release keystore listed in `CLAUDE.local.md` exists, `zipalign` and `apksigner` are available, and you have the alias and passwords), zipalign, sign, verify, then install. No need to ask.
   - Otherwise ask "Did you already sign the APK on your side?" If no, stop and let the user sign it.
3. `adb install -r app/hidden/release/app-hidden-release.apk`. On a signature mismatch, stop and ask. Never uninstall.
