# Automatic restricted-settings handling

Date: 2026-11-14.

## Behavior

- On foreground entry, the AutoJs6 host checks its own restricted-settings state through
  available Shizuku and Root identities. A confirmed restriction is cleared and
  read back before displaying success. The accessibility service is not enabled
  as a side effect of this operation.
- The manager checks on opening, on return to its activity and when the status
  refresh button is used. A confirmed restriction is shown in a contrasting
  warning color with bold action text, including when other status rows are
  collapsed. Unrestricted and unknown states have no restriction row.
- Tapping the row discovers the current permissions again. Success removes the
  row and displays a toast. If the operation cannot complete, a short manual guide
  offers App info, the system's Allow restricted settings menu and authorization
  alternatives. A manual guide already open is dismissed when a later check
  confirms that the restriction has been cleared.
- Installation/authorization state gates automatic foreground attempts so a denied
  Root request is not repeatedly issued on activity changes. The explicit manager
  controls always permit a new check. Late Shizuku initialization gets one delayed
  recheck; workers use the application context and lifecycle callbacks hold weak
  activity references.
- Packaged applications keep the existing opt-in guide when returning from system
  settings; they do not acquire the host's new automatic foreground behavior.

## Detection and permission boundaries

`RestrictedSettings` keeps parsing and decision logic independent of Android UI.
The current app package and user are explicit in each app-op command. A successful
shell command alone is insufficient; a fresh read must show the restriction gone.
An explicit UID mode takes precedence over a package mode, including UID allow.
After a failed write, only a restriction that can still be read is retained.

Shizuku authorization is queried directly from its service each time because
`Shizuku.checkSelfPermission()` caches successful grants. Commands then use the
host's existing Shizuku user service. Root uses the existing Root mode and command
implementation. The operation is serialized and checks interruption before writes.

On Android 15+, ECM checks system exemptions before interpreting the app-op. A
deny, ignore or default entry is not by itself proof that the app is restricted.
Shizuku queries the platform ECM service when available; Root
uses a kept, read-only app_process entry point from this app's own APK to query the
same service. Missing services, denied calls or unsupported signatures remain
unknown. Installation source metadata is never used
to declare the status confirmed. This follows the user's explicit choice to avoid
false positives. Android versions below 13 perform no restricted-settings writes.

Platform reference: [EnhancedConfirmationManager](https://android.googlesource.com/platform/packages/modules/Permission/+/b27b1901d/framework-s/java/android/app/ecm/EnhancedConfirmationManager.java).

The previous explicit-probe guide API remains compatible for its callers. The new
automatic path and manager click path use `checkAndUnlockAsync`, which only clears
the restriction; existing accessibility enable/disable preferences remain separate.

## Verification

Builds used an isolated checkout of the host, based on `48161c02aa`, with this
change applied. Mainline version.properties remains 6.8.1/build6640 as required
between releases. The separately packaged Debug test candidate uses build6642 so
it can be installed over the existing build6641 test host; this is not a release
version change or a remote publication.

| Check | Result |
| --- | --- |
| RestrictedSettingsTest, final compiled classes on JUnit 4 / JDK 21 | 24 passed, zero failures, 0.073 s |
| App Debug and Android test APK builds | Passed |
| Resource XML, sorted keys, locale parity, default English parity | 11 resource files passed |
| Changelog translations and Markdown reproduction | 10 languages, 22 generated artifacts passed |
| Static reference audit | 172 generated rows, 9 manual rows, zero new entries or TODOs |
| Final build6642 on Android 13: UI, automatic operation and bridge protocol | 7 passed, no skips, 11.925 s |
| Final build6642 on Android 16: real ECM query through the Root bridge | 1 passed, no skips, 8.032 s |

Task-owned Google APIs API33 and API36.1 x86_64 emulators ran the device checks.
The manager tests supply controlled outcomes while exercising the real views and
touch dispatch: warning appearance at the collapsed status level, a new check on
text tap, hiding after success, hidden unknown/unrestricted states, manual guidance
after permission loss and disposal on dialog dismissal. The automatic test uses
the real lifecycle callback and Shizuku service, sets the host's own app-op to deny,
then checks that it becomes allow and that ENABLED_ACCESSIBILITY_SERVICES is
unchanged. It restores the original operation mode and Root mode afterwards. The
bridge protocol tests also check ambiguous output, target validation and APK path
quoting. On API36, a real root-identity app_process queries ECM with allow, ignore
and default states and a missing package: allow is free, ignore is restricted,
default yields a system decision and the missing package stays unknown.

The final core JUnit source is still stored only under `src/test`. To avoid
recompiling unrelated JVM suites after the ECM refinement, that unchanged test
source was temporarily included in the isolated Android test build, then its final
Gradle-compiled JVM classes were run directly with JUnitCore on JDK 21. This ran
all 24 core tests; the earlier ordinary Gradle JVM run of 23 tests also passed.

The first automatic-test attempt failed its authorization precondition: the test
host's Android Shizuku permission had been granted after the disposable Shizuku
server had cached its earlier client state. Restarting only that task-owned server
made the authorization current; no production change or assertion relaxation was
used to pass the test. Both the initial failure and successful runs are retained.
The ECM check caught an incorrect permission-name selector: the service expects
`android:bind_accessibility_service`, and an unrecognized setting returns false.
The real allow/ignore matrix now guards this distinction. Its first instrumented
launch also exposed Runtime.exec tokenization in UiAutomation; the test now feeds
the production command to a shell through stdin instead of executing an environment
assignment as a program. No assertions were relaxed to accept either failure.

Root fallback, write refusal, interrupted work, current-user command scope and ECM
exemptions/unknown states are covered by unit tests. The Root ECM bridge was
exercised with root UID 0; the foreground automatic-operation test used Shizuku
shell UID 2000. Root grant-manager interactions and other OEM ROMs were not covered.
Full host lint
and unrelated unit suites were not rerun; the host instructions recommend focused
tests and Debug assembly for a localized source change.

The universal Debug test APK is `autojs6-v6.8.1-test6642-universal.apk`, signed with
the host key and verified with APK Signature Scheme v2. Its SHA-256 is
`8c45baee0f0adc712d928510756bfe5d4bb3ffd0ad3a836628b5ecea8a3a943c`.
The candidate APK and raw logs are retained under `.bak/a11y-restricted-20261114/`.
No user's phone host APK, accessibility service choice or restricted-settings
permission was changed by this task.
