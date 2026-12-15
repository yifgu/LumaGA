# Contributor guidance

## Fork releases

- Keep this fork's version sequence increasing independently of upstream.
  An upstream merge must not lower either `versionCode` or `versionName`.
- Compare a release candidate against all published APK history, not just
  GitHub's latest release or its tag. Android checks the APK's version code;
  the updater compares version names. Fail explicitly if history cannot be read.
- Keep the publisher, updater, and download documentation on the same release
  repository. Builds use `-PlumaReleaseRepository=owner/repo`; the local release
  script derives it from origin and CI passes its current repository. Never
  assume upstream and fork signing identities match.

## Navigation and lifecycle

- Preserve both production navigation paths: NavHost through Android 13 and
  one destination per Activity on Android 14+. A covered Activity stays
  composed, so `DisposableEffect.onDispose` is not a page-leave callback.
- Persist reading progress on lifecycle visibility loss using the latest
  topic and observed floors. Do not reset progress for an unread/loading page
  or suppress future retries after a failed asynchronous write.
- Route external VIEW links through `DeepLinkActivity`. Warm links must keep
  the previous screen below the destination; cold links need exactly one home.
  Do not fix duplicate roots by silently clearing the user's existing stack.
- Keep application/package IDs, JNI symbols, preference stores, and `mnga://`
  links compatible. Report invalid inputs and persistence failures explicitly.

## Regression checks

- Run `python3 -m unittest discover -s scripts/tests` for release-guard changes.
- Run `./gradlew testDebugUnitTest :app:compileDebugAndroidTestKotlin` for
  Android changes. Compilation does not replace device testing.
- Exercise real VIEW intents, warm/cold launches, recreation, back/pop-to-root,
  and progress saving while the old Activity remains alive. A Navigator
  without an Activity only tests NavHost, even on an Android 14+ device.
- State unavailable checks accurately; never count syntax checks or synthetic
  back events as a successful production navigation or system-preview test.
