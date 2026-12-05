# Haval development progress

Baseline: `a165a58029b2ee6b328091d67ea6597845bda8cd`, `development/haval-adb-integration`. Compare Phase 1 with `git diff a165a58029b2ee6b328091d67ea6597845bda8cd HEAD`. No modifications to VehiclePlatform, GWM adapter, reconnect policy, control paths, app package, signing keystore, or update/distribution code.

| State | Item |
|---|---|
| Completed in source | Bounded typed connection/boot/service timeline, categorized read-only capability report, existing redaction/save/share, unit fixtures, safe push-only CI definition, competitor audit and roadmap. |
| In progress | PR #7 is closed without merge. The first branch-only CI run passed compilation and verification; tests and lint need a workflow invocation fix and rerun. |
| Pending approval | Test APK publishing, any reconnect behavior change, any new vehicle-control operation. No deployment authorized by Phase 1. |
| Hardware validation required | Cold/warm/wake chronology, naturally observed authorized local link failures/returns, both projection paths, actual climate/HUD behavior, report sharing on the H7. See checklist. |
| Next user-facing priority | Right-hand-drive Home-style climate panel preview within full-screen Android Auto. Verified control path required before wiring any new actions. |
| Pending future | Read-only companion and telemetry, adaptive gallery and HUD preview, app-only routines; no full-HUD work, remote actuator/camera work or unconfirmed airflow. |

Timeline is process-local and bounded, not a fleet history or proof that an unrecorded action did not happen. A cached vehicle field is confirmed only as a fresh observed reading; historical survey results and unknowns are separate. No hardware was accessed during implementation.

## Phase 1 change inventory

| File (relative to repository root) | Purpose |
|---|---|
| `.github/workflows/haval-branch-checks.yml` | Branch-push-only, read-only workflow compiles debug source-only apps, checks package/signer and absence of identity assets, runs tests/lint, and uploads or publishes no APK. |
| `shared/src/main/java/com/shilapi/xcertplay/diagnostics/ConnectionTimeline.kt` | Typed 120-event, process-local ring buffer and UTC export; no arbitrary log strings or data values. |
| `shared/src/main/java/com/shilapi/xcertplay/adb/LocalAdb.kt` | Observe existing local connection outcomes and transport loss; no new timers, attempts or commands. Reconnect is reported only for the same observed client after loss. |
| `shared/src/test/java/com/shilapi/xcertplay/diagnostics/ConnectionTimelineTest.kt` | Bounds, UTC and observation order even when wall time changes; deduplicated sampled state. |
| `shared/src/test/java/com/shilapi/xcertplay/adb/LocalAdbTimelineTest.kt` | Fake local transport covers existing reconnect and sensitive data exclusion. |
| `android-auto/build.gradle.kts` | Makes the existing shared diagnostic type available to Android Auto without introducing a vehicle adapter. |
| `android-auto/src/main/java/com/andrerinas/openheadunit/DiConnectAndroidAuto.kt` | Exposes which cached Android Auto readings are present, without polling or returning values. |
| `android-auto/src/main/java/com/andrerinas/openheadunit/aap/AapService.kt` | Records startup and foreground-service outcomes. |
| `android-auto/src/main/java/com/andrerinas/openheadunit/gwm/GwmVehicleData.kt` | Observes status of existing sampled read path only. |
| `common/src/main/java/com/shilapi/xcertplay/BootReceiver.kt` | Records received boot and autolaunch choice/request/outcome. |
| `common/src/main/java/com/shilapi/xcertplay/DiPlaySessionService.kt` | Records existing CarPlay foreground startup and stop request. |
| `common/src/main/java/com/shilapi/xcertplay/GwmVehicleData.kt` | Observes status of existing Home/CarPlay sampled read path only. |
| `common/src/main/java/com/shilapi/xcertplay/DiPlayActivity.kt` | Adds the safe Diagnostics preview and routes save/share through existing redactor and export storage. |
| `common/src/main/java/com/shilapi/xcertplay/HavalCapabilityReport.kt` | Formats evidence classes, per-reading provenance and historical H7 limits. |
| `common/src/main/res/values/strings.xml` | Labels the new English diagnostic developer report. |
| `common/src/test/java/com/shilapi/xcertplay/HavalCapabilityReportTest.kt` | Guards confirmed/partial/unknown/unsupported distinctions and source labels. |
| `docs/haval-h7/COMPETITOR-AUDIT.md` | Archives the complete delivered audit and research links. |
| `docs/haval-h7/DIAGNOSTICS-ROADMAP.md` | Records later batch ordering, additional DeepGWT analysis and practical H7 validation. |
| `docs/haval-h7/DEVELOPMENT-PROGRESS.md` | Records baseline, scope, changes, remaining work and safety gates. |

## Validation at this checkpoint

- Focused standalone Kotlin/JUnit compile and run: **27 passed**, including the new timeline/reconnect/capability tests and existing ADB/redaction tests. An initial standalone invocation lacked project helper files and a recent Android compile stub; after correcting the local harness, the same intended set compiled and passed. This is not Android Gradle CI.
- Git whitespace, resource XML and branch-only workflow structure passed. Full Android compilation/lint/CI and the APK package/signer gate remain unrun. No full Android SDK was attached for local app build; no test APK was published.

### Branch verification and first CI result

The original reviewed commit `251aae76ca35c5f4055f980950f548f5113684c9` and uploaded commit `12181a1258fc34039677d7dd01c493259dc3c128` have the identical Git tree `fdab15822c84189e4f29a44edcc55cead6348d92`. The original Git bundle is retained. PR #7 was closed without merging; only the no-publish development check ran. `main` was not changed.

[Initial GitHub CI run](https://github.com/jollyboy95/di-connect/actions/runs/47457946548): debug compilation passed for mobile, Home and map host. Existing package and signer matched; the APK asset check found no bundled identity. Gradle rejected the tests and lint invocation before either ran (`--keep-going` is not a Gradle flag). This follow-up changes both calls to the runner-supported `--continue`; task lists and gates are unchanged. No APK was published, and no hardware test has been performed.
