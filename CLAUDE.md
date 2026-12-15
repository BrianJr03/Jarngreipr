# Jarngreipr (Home)

Global rules in `~/.claude/CLAUDE.md` apply. Release commands (`ship-it`, `hotfix-it`, `install-release`) are global skills driven by the `## Release` block below and `.claude/release.md`. Project skills in `.claude/skills/`: `ci-install`, `jetpack-xr`.

## Standing rules

- **Always check whether `JarngreiprConfig` needs updating.** It backs up and restores app settings, so every new or renamed setting must be in it. This is crucial.
- Duplicated strings go in `app/src/main/res/values/common_strings.xml`.
- Design: stick to the current design. Exception: `:jarnfe` and its design system in `:core-ui` follow the new Jarn FE design language.
- `dev` is the protected integration branch. Never ship from `main`.
- Leave the publishing workflows alone (`android-ci.yml`, `build-release.yml`, `build-hidden-release.yml`, `public-release.yml`). `build-apks.yml` is for dev sideloads only and never creates a release or tag.

## Release

- Ships from: a `feature/…` branch with a PR to `dev` (never from `main`; `dev` only with the on-dev override). Full procedure, including "rc this" and the "at <time>" variants: `.claude/release.md`.
- Cut: `build-release.yml` workflow dispatch (`create_release=true`, `release_tag=v<versionName>`, `build_hidden=true`).
- Version: footer of the release notes and `versionName` in `app/build.gradle.kts`; `versionCode` only if the user says so.
- Build check: `./gradlew :app:compileStandardDebugKotlin :app:testStandardDebugUnitTest`.
- Hotfix: workflow upload mode, `gh workflow run build-release.yml --ref <branch> -f create_release=false -f release_tag=v<versionName> -f build_hidden=true`. The release must equal `versionName`; notes are not edited.
- Install: app id `jr.brian.home` (debug `.debug`). Local release APK `app/hidden/release/app-hidden-release.apk` (hidden flavor); see `.claude/release.md`. CI builds: `ci-install` skill.

## Release notes

- File: `app/src/main/res/raw/patch_notes.md` (shown in the app and used as the GitHub release body; keep the file name).
- Format: sections under the existing headings (e.g. "New Jarngreipr Frontend Features", "Jarngreipr Frontend Fixes"); the version is the last line of the file.
- Version: `versionName` in `app/build.gradle.kts` must equal the footer version. Ask about `versionCode` separately.
- Written at release time (`ship-it`), not per commit. Squad tickets don't touch it.
- Notes for an unreleased version (footer ahead of the newest `v*` tag) may run ahead of `versionName`; `ship-it` brings `versionName` up to match.
- `-rc` and hidden builds: see `ship-it` (only the plain `-rc` form is ever written).

## Squad

- Board: **#2** "Jarngreipr" (owner `BrianJr03`), not the Command Panel board. New issues are not auto-added: always `gh project item-add 2 --owner BrianJr03 --url <issue url>`.
- Base branch: `dev`. Tickets go on `feature/…` / `fix/…` branches with a PR to `dev`. Jeff never touches `main`, `dev` or `release-queue`.
- Build + test: `./gradlew :app:compileStandardDebugKotlin :app:testStandardDebugUnitTest`.
- Verification: adb scripts (install, drive the UI, read settings/logcat/dumpsys, screenshots). Ask before installing on the device. The user checks only looks, feel, lid open/close and audio.
- Design: Peach (UI) covers the Jarn FE design system in `:core-ui` and focus styling; Talanah (UX) covers the dual-screen experience, navigation and onboarding.
- Angles: Aloy covers gamepad behavior (focus, D-pad, B/back, both screens). Franklin includes `JarngreiprConfig`. Luigi includes backup/restore and standard vs hidden flavor.
- Brief co-workers with: `JarngreiprConfig`, `common_strings.xml`, the Jarn FE design exception.
