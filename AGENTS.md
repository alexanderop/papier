# Papier: notes for coding agents

- Kotlin, Compose, no DI, no database. Read [ARCHITECTURE.md](ARCHITECTURE.md) before changing code and the
  [interaction catalogue](DESIGN.md#interaction-catalogue) before changing a screen.
- Look in `core/ui` for a control before writing one. `UiConsistencyTest` refuses raw Material ones.
- `bin/check` runs every test, lint and the debug build. A Stop hook runs it when the sources changed.
- A bug gets a test that fails first, at the cheapest layer that sees it. Then ask what kind of bug it was: a rule in
  `StateRules.kt` or `RulesTest` catches the next one of that kind.
- A flaky test is a bug. Do not retry or skip it.
- A button of the release journey that gets another name changes in `bin/release-journey` too.
- A change to what `papier.json` means raises `STATE_VERSION` and adds a migration with a test on an old file.
- After three failed fixes, stop and say what you tried.
- `bin/task start <name>` makes a worktree for independent work. `bin/release-status <commit>` says whether a commit is
  published.

`.githooks` (on through the SessionStart hook, or `git config core.hooksPath .githooks`) adds `Verified: tests` or
`Verified: none` to each commit that changes the app. A `none` says why: `Unverified: <reason>`.

The release is signed with `PAPIER_KEYSTORE_BASE64` and `PAPIER_KEYSTORE_PASSWORD` from the repository's secrets. Phones
refuse an update signed with another key, so `bin/verify-apk` pins the certificate.
