# Haval development progress

Baseline: `a165a58029b2ee6b328091d67ea6597845bda8cd`, `development/haval-adb-integration`. Compare Phase 1 with `git diff a165a58029b2ee6b328091d67ea6597845bda8cd HEAD`. No modifications to VehiclePlatform, GWM adapter, reconnect policy, control paths, app package, signing keystore, or update/distribution code.

| State | Item |
|---|---|
| Completed in source | Bounded typed connection/boot/service timeline, categorized read-only capability report, existing redaction/save/share, unit fixtures, safe push-only CI definition, competitor audit and roadmap. |
| Passed in CI | Branch-only Android compilation, package/signing and absence-of-identity checks, automated tests and lint. PR #7 remains closed without merge. |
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
| `common/src/main/res/values/strings.xml` | Labels the new diagnostic report. Australian English is the default; follow-up resource-only commits give the same label to all eight existing translated locales. |
| `common/src/test/java/com/shilapi/xcertplay/HavalCapabilityReportTest.kt` | Guards confirmed/partial/unknown/unsupported distinctions and source labels. |
| `docs/haval-h7/COMPETITOR-AUDIT.md` | Archives the complete delivered audit and research links. |
| `docs/haval-h7/DIAGNOSTICS-ROADMAP.md` | Records later batch ordering, additional DeepGWT analysis and practical H7 validation. |
| `docs/haval-h7/DEVELOPMENT-PROGRESS.md` | Records baseline, scope, changes, remaining work and safety gates. |

## Validation at this checkpoint

- Focused standalone Kotlin/JUnit compile and run: **27 passed**, including the new timeline/reconnect/capability tests and existing ADB/redaction tests. An initial standalone invocation lacked project helper files and a recent Android compile stub; after correcting the local harness, the same intended set compiled and passed. This is not Android Gradle CI.
- Git whitespace, resource XML and branch-only workflow structure passed. The full Android checks were pending at that local checkpoint; see the final CI result below. No full Android SDK was attached for local app build; no test APK was published.

### Branch verification and first CI result

The original reviewed commit `251aae76ca35c5f4055f980950f548f5113684c9` and uploaded commit `12181a1258fc34039677d7dd01c493259dc3c128` have the identical Git tree `fdab15822c84189e4f29a44edcc55cead6348d92`. The original Git bundle is retained. PR #7 was closed without merging; only the no-publish development check ran. `main` was not changed.

[Initial GitHub CI run](https://github.com/jollyboy95/di-connect/actions/runs/47457946548): debug compilation passed for mobile, Home and map host. Existing package and signer matched; the APK asset check found no bundled identity. Gradle rejected the tests and lint invocation before either ran (`--keep-going` is not a Gradle flag). This follow-up changes both calls to the runner-supported `--continue`; task lists and gates are unchanged. No APK was published, and no hardware test has been performed.

### Final Phase 1 CI result

- Workflow-only follow-up: `1a87bc7a75593f01fa867328f7603e01b2d024ed` fixed the two Gradle flags; the rerun exposed the missing Japanese resource.
- Resource-only follow-ups: `274c7e2efe6803f20be0effc47636ea78ec5255b` (Japanese), `8c2835b232fcf46a1ea187fab0046059d50d2671` (Traditional Chinese), and `fd4e51835420b73ae5c8c90e5228b9e26253bc45` (Arabic, Spanish, Italian, Russian, Ukrainian and Simplified Chinese together). Each touched only the new label's relevant `common/src/main/res/values*/strings.xml` entries. No new languages, test changes or lint suppressions.
- [Final GitHub run 47464830371](https://github.com/jollyboy95/di-connect/actions/runs/47464830371) passed on 5 December 2026 on `fd4e51835420b73ae5c8c90e5228b9e26253bc45` (tree `551c1f0d8a86b2b27e4d5a1a48f639fbaddf22ea`). Mobile, Home and map-host debug compilation passed; package `com.jollyboy95.diconnect.debug` and the existing signing certificate matched, no CarPlay identity assets were bundled or provisioned, and all configured automated test and Android lint tasks passed. The original reviewed/uploaded trees match as recorded above; the final tree includes the separately authorised fixes.
- No APK was published. H7 hardware validation is still pending using the checklist in [DIAGNOSTICS-ROADMAP.md](DIAGNOSTICS-ROADMAP.md). Phase 2 is design-only until the right-hand-drive climate mockups receive explicit approval. Persistent diagnostic history remains a future design note.

### Phase 2: Home-style Android Auto aircon (Option A)

- Approved variant: Australian right-hand drive, driver on the right, Home-inspired light/dark colours, distinct warm/cool and labelled on/off states, native focusable controls and minimum 48 dp tap targets. Tap a temperature or fan reading for its slider and step buttons; use **Seats** or **More** for seat ventilation, A/C, Auto, demist and existing media volume. Collapse releases the map inset and keeps a small right-side restore control.
- Opening and closing a panel changes only the overlay. Return to Home is a separate affordance. Entering Android Auto from Home now checks whether Home is actually showing; both entry paths use the visible strip to calculate reserved map space. Home, background and PiP clear the reservation. No restart or reconnect was added.
- UI uses the current adapter, temperature/fan/seat ranges and known Home A/C, Auto and demist controls only. Unavailable or unrecognised readings disable the corresponding write. No unconfirmed airflow or recirculation mappings were added. CarPlay retains its legacy strip and inset. No new adapter, authentication, permissions, signing or distribution changes.
- Automated checks: lifecycle and inset rules, typed limits, simulated Home-style presentation, right-hand placement, unavailable controls, slider release/cancellation and collapse. The branch CI screenshot artifact is PNG only, contains a fictional map and simulated readings, and is not an installable build.
- Hardware validation still required: on the H7, confirm visibility from Home and the connection screen, return to Home and re-enter, collapse/restore during navigation, verify a playing track and route continue when the panel opens/closes, check each presented control against vehicle read-back, and check day/night, the right-edge controls and large text on the real head unit. No test APK publication until explicitly approved.
- Future optional layouts: Option B (responsive driver-side panel) and Option C (minimalist drawer) remain in the backlog as possible selectable layouts. Diagnostic persistence remains outside this batch.

#### Phase 2 branch test results

- [CI run 47475168479](https://github.com/jollyboy95/di-connect/actions/runs/47475168479) passed all configured Android compilation, package/signing/no-identity, automated test and lint steps on `8f488784a4ab782a9c7dab1a0a1099641d31e43d`. This includes the Home-to-projection layout/inset regressions, climate control validation, four simulated UI tests and a PNG-only [screenshot artifact](https://github.com/jollyboy95/di-connect/actions/runs/47475168479/artifacts/15914322999).
- The implementation is `509b4c083aac203b5c762611fd773f8347584823`. Follow-ups fixed the Back callback's Activity reference (`c6110ff`), kept the exact test runtime available during Maven rate limiting via a checksum-verified fallback (`5d45940`), and aligned the native screenshot fixture with the existing Home screenshot API (`8f48878`). Tests and lint gates were not removed or weakened.
- CI rendered simulated light/dark screens only; the vehicle hardware checklist remains open. No APK has been published or approved for publication.

- Visual review of the first green CI captures found a wrapped Aircon restore label and an overlay that could cover guidance on short displays. The follow-up widens the restore chip and keeps top clearance for guidance in compact mode; the panel remains scrollable. The source and CI screenshots are refreshed before hardware approval.


### Phase 2 test-only integration

- The approved aircon branch passed [CI 47478529541](https://github.com/jollyboy95/di-connect/actions/runs/47478529541) at `97226a0`; simulated screenshots were reviewed. It predates the installed release `r29148396` (`bf0bd7b`), so distributing the isolated branch would regress shipped Themes and HUD features.
- This combined branch retains the shipped app features and updater source, keeps the Haval diagnostics and Home-style aircon, and does not adopt the stable release branch's workflows. Locale conflicts retain both diagnostic and HUD strings. The climate conflict retains the shipped legacy-strip readouts while leaving the new Android Auto panel and its existing control path intact.
- The combined development branch remains source-only. After its checks pass, the owner has approved offering the tested build via the existing in-car updater. Use the existing publisher, keep main unchanged, and verify the release and its checksum before reporting availability. The H7 hardware checklist is still pending.

### Quick-access aircon follow-up

- `r29295431` is live through the existing in-car updater. [Development CI](https://github.com/jollyboy95/di-connect/actions/runs/47591342524) and [publishing CI](https://github.com/jollyboy95/di-connect/actions/runs/47593939374) passed; the release feed and APK checksum were verified. Physical vehicle validation remains open.
- Restore separate passenger and driver seat-ventilation buttons. Wide layouts also have one-touch fan and both temperature adjustments on the strip. Narrower layouts keep the slider step buttons; at the smallest widths, More shows the two separate seat buttons without a second menu. Collapse behaviour, CarPlay and existing vehicle commands and mappings are unchanged.
- Simulated tests cover independent seat targeting, no write when a reading is unavailable, bounded steps, RHD ordering, compact access and the existing slider/collapse behaviour. Branch CI and real H7 checks remain separate milestones.
- [First branch CI](https://github.com/jollyboy95/di-connect/actions/runs/47697514469): compilation, package/signing/no bundled identity, and lint passed. A seat touch-target test and compact screenshots exposed a stale wide layout after remeasurement. The fix selects controls from the current measured width and adds a wide–compact–wide regression test. No release until the recheck and screenshot review pass.
- Released **r29366187** through the existing in-car updater. [Development CI](https://github.com/jollyboy95/di-connect/actions/runs/47699735658) passed compilation, tests, lint and package/signer/credential checks. The five checksum-verified simulated screenshots confirmed the compact layout fix and wide light/dark controls.
- [Publishing CI](https://github.com/jollyboy95/di-connect/actions/runs/47702764415) passed for `f2bc1593c62aae9252ce6356b89fef229117d378` (tree `28b7d47d458cbd40c64e0588f45d3fd604ad2592`). The published APK matched SHA-256 `282b111baeb9feeae35d4e33f9d24535b67cb2c54e52fc1b80469ff37bddc737`; `r29295431` remains available for rollback and `main` was unchanged. On-vehicle H7 validation remains open.

### H7 HUD roundabout legibility

- Candidate changes only the Android Auto HUD’s own fallback artwork: a segmented ring with a larger, centred exit number and no stem or implied exit direction. Keep provider artwork, standard turn cues, arrival “A” and optional kilometres. No changes to negotiation, display boundaries or CarPlay. Actual directional geometry remains evidence-gated.
- Simulated render checks cover first, second and tenth exits, unknown exit, no invented direction, provider artwork cleared after a reroute, normal left/right turns and the measured H7 navigation window. Branch CI and screenshot review are required before publishing; no live H7 validation is claimed.
- Released **r29371654** through the existing updater. [Development CI](https://github.com/jollyboy95/di-connect/actions/runs/47708962641) passed compilation, tests, lint, same package/signer and no bundled identity. Reviewed checksum-verified H7 navigation-window simulations for first, second, tenth and unknown exits; none drew outside the navigation area.
- [Publisher CI](https://github.com/jollyboy95/di-connect/actions/runs/47712164009) passed on `f8d3ab90aed0f8ba035e1abd54b7ca3ec92b380d` (tree `6a1b4d7d4b9816c71ae96e04835ce34ac157fb21`). The live updater APK matched SHA-256 `b18794fc564933a2b49bed258e862162c877836efa332ad635ff27f45e565700`; previous `r29366187` retained and `main` unchanged. Actual H7 validation remains open.

### Browse-first Themes gallery

- Candidate places categories and previews directly below the Navigation Card / In Use / Search toolbar. Text colours, projection links, Directions Preview, Get More and Import are unchanged and remain together below the gallery.
- Candidate uses three previews per row on wide displays and falls back to two or one based on available width and font scale; previews retain their proportions and favourites and swatches their 48 dp targets. Theme files, exact-variant browsing, selections, favourites and both projection tabs are unchanged. Check wide, midsize and compact large-text RTL simulations before publishing.
- Released **r29384248**. [Development CI](https://github.com/jollyboy95/di-connect/actions/runs/47728467567) passed full source checks; reviewed checksum-verified wide, midsize and compact 1.5× RTL previews. [Publishing CI](https://github.com/jollyboy95/di-connect/actions/runs/47731258981) passed on an unchanged second attempt after a transient Gradle plugin-repository failure.
- Publisher commit `0b681f83bcaf45a1be0581f66eb9734d425f0a7b`, tree `676c109831b90b196cf6e4ec6e0c3abf669cb786`. Verified the in-app release feed and APK SHA-256 `741381ad10f77504725c13d6c7b2cdbd799998296df003d0127e02acc7028daa`. Prior `r29371654` retained, main unchanged; H7 hardware not independently tested.

## Start-screen connection actions

- **Before comparison:** `26cca2abe493d8ba5105a5539b90c11e5c850a27`. On the wide start screen, the decorative vehicle panel preceded the connection buttons; setup was reached separately through Settings. The launch destination, fresh-install guide and the full-screen Android Auto display are separate paths.
- **Source candidate:** places Android Auto, CarPlay and Connection setup ahead of the artwork. Setup reuses the existing screen and returns to Start when opened there. The wide layout keeps quick access to vehicle settings in the side column. USB, iPhone choice, disconnect, hotspot guidance, Settings, Themes, Restart and update notices keep their existing actions.
- **Verification pending:** branch-only compilation, lint, tests and comparison of six simulated start-screen captures (wide light/dark, midsize, and larger-text layouts including RTL). Tests check action retention, accessible sizes, ordering, label fit and Setup/Back; they do not attempt pairing or invoke vehicle controls.
- **Hardware validation pending:** check Start and Setup on the H7, including an already-connected phone. No changes to projection, pairing, authentication, vehicle commands, home climate or the updater.
- **First CI run:** `47930137603` passed compilation, package/signer/no-identity and lint. Three wide-screen touch-target assertions failed. Tiles now measure from their contents rather than inheriting a forced uniform height; the button minimum is 56 dp. All existing assertions still run, with dimensions added to failure output. A fresh complete CI pass and screenshots are required.
- **Second CI run:** `47937358220` passed full branch checks, and six simulated screenshots were reviewed. Visual review caught a dark icon/caption in light mode and clipped secondary labels at large font sizes. The icon now uses the primary-button foreground, the caption sits on the page rather than on the photo, and secondary actions grow or stack at larger text sizes. The touch and clipping assertions now include those shortcuts. A fresh full pass and screenshot review are required before updating the feed.
- **Third CI run:** `47942626691` passed. All six simulated captures confirmed Start actions and wide/light contrast. Visual review found the second line of the Arabic Restart label still tight at 320 dp/1.5×; compact Themes/Restart now stack at large text, tested in both English and right-to-left. No release until a fresh pass and review.
- **Released:** [v0.1.0-preview.r29463370](https://github.com/jollyboy95/di-connect-releases/releases/tag/v0.1.0-preview.r29463370) via the existing in-app updater. Development candidate `df15da11ba27e722fc8857550ffd618044eb25a3` (tree `04d8af8a842f7e803edfc929773e406c192f305d`) passed compile, signing/package, no bundled identity, lint and automated tests in [47947678398](https://github.com/jollyboy95/di-connect/actions/runs/47947678398). Archive `16117718022`, `sha256:e236a08ba95ff4f6e58c62c7ed7e60b6986b290f9a9cffcd6799381effd44aa4`: six simulated screenshots verified and reviewed (wide light/dark, midsize, and enlarged text including compact RTL). Main and PR #7 were unchanged; no in-vehicle verification claimed.
- **Release verification:** publisher `4ecbbc58f8e1e6cdb6c5c5a468a0d3dff30812c1` (tree `ea606e34df46abff48a61b102db10a001e647ad9`), [47952049774](https://github.com/jollyboy95/di-connect/actions/runs/47952049774) passed compilation, tests, lint, package `com.jollyboy95.diconnect.debug`, versionCode `29464370`, existing signer (`d4b0e8b04cf569c62d02f56ea114490690b612b7bda75b28b890f4cc047149ab`), no bundled identity and publication. Verified against the live feed and downloaded OTA APK: 51,619,106 bytes, SHA-256 `8fa8e56b9e6e53c1b694bbba57938e7958fa193843e2a4b0fb76103dfb7598fd` matches the manifest and asset listing. Previous r29384248 retained.

## Start hotspot shortcut and Android Auto aircon parity

- H7 Start (the connection screen): direct stock hotspot settings below Connection setup in both layouts, independent of wireless ADB, band-check state or hotspot-off detection. Reuses the existing Settings route and fallback. No automatic configuration changes. Existing warnings and reset/permission behaviour are untouched. Wide and compact source-only fixtures cover one readable shortcut.
- **Source-only extraction:** move the actual Home climate shelf drawing, fan vector, and touch geometry into a shared renderer. Keep the current Home vehicle callbacks and Android Auto projection unchanged in this step. Added simulations for RHD order, light/dark hit geometry, and absent readings. Baseline: `a430d9c32c6eb42635d8b5adebb15be5a7b4122a`. Branch CI pending; local Gradle bootstrap could not connect.
- **Next:** mount the same shelf in full-screen Android Auto, keeping the large icon-led fan and its seven level ticks, seat buttons, temperature values and button order. Keep the existing verified Android Auto controls and native accessibility. Do not port unverified writes or airflow mappings. Collapse is not a release blocker. Compare actual Home and the full-screen projection with simulated readings; verify Home and direct entry, access to the existing controls, projection insets, and that opening controls does not reconnect projection. No APK is published until the paired batch passes the full gate.

### Exact Home aircon in full-screen Android Auto (development candidate, not released)

- The existing Home view now supplies its actual climate shelf, sliders and button handlers to the full-screen Android Auto overlay. The Home entry and CarPlay are unchanged. The shared shelf uses Home's theme selection and right-hand-drive geometry; the overlay reserves its actual bottom inset and passes map touches through when no climate panel is open.
- Added native branch tests that compare Home with the overlay installed by the production mount, with the same simulated readings (light, dark and compact). Tests exercise the shelf's action targets against a recorded fixture, not the car. The paired screenshot files are in the development run's start-screen screenshots artifact.
- **Release hold:** there is no heating button in the approved Home shelf; its two seat buttons show ventilation only. The Home fan popover can show airflow position controls based on the first responding candidate key, which is not sufficient verification that this key is safe to write from full-screen Android Auto. This candidate does not broaden that write route or add new controls. Confirm the actual H7 airflow key and position evidence, or agree the missing popover controls with Steve before release. Complete test/lint and visual review, then validate real H7 readings and both projection entry paths; do not treat fixtures as hardware validation.

- **Verified on the development candidate:** [CI 48159558807](https://github.com/jollyboy95/di-connect/actions/runs/48159558807) passed source compilation, unchanged package/signing/no bundled identity, automated tests and lint for `f5451fd2`. Reviewed all three [parity captures](https://github.com/jollyboy95/di-connect/actions/runs/48159558807/artifacts/16216627600): 1280 × 720 light/dark and 960 × 540 compact (per side). The test compared identical shelf pixels inside the rounded corners, with the driver on the right and identical fan ticks/seat marks/indicators. Taps and insets passed with simulated data; the projection half has a blank test background, not a live Android Auto session. No release or H7 drive test.
- **H7 reference received:** Home shows Face, Face + feet, Feet and Feet + screen below the fan slider, with AUTO and ECO. The passenger and driver temperature panels each show the gradient slider and Sync; both read LO in the photos. That confirms the intended layout, not live direction changes or the answering key. Additional coverage recreates these three panels with simulated replies. Existing source records an earlier vehicle observation for Face + feet but does not pin the reported key. Keep release on hold while confirming real direction behaviour; do not add speculative writes. Test actual projection entry, touch, data and music separately from screenshots.

### H7 HUD arrival-time fallback (development only)

- Centre the existing arrival time and retain its larger type when no trip-km text is displayed, even if the trip-distance setting is on. Keep the existing layout when a valid distance is displayed, the arrival prefix, turn cue, stock HUD readouts and all preferences. Native render regression compares disabled, missing, zero, negative and valid-distance cases. CI pending; do not publish the combined branch while exact climate parity is unresolved.

- **Combined branch verification:** [run 48167566837](https://github.com/jollyboy95/di-connect/actions/runs/48167566837) passed compilation, package/signer/no bundled identity, tests and lint. The two extra temperature views and the AUTO/ECO/four-direction fan view match the actual Home renderer in both modes; all six [simulated captures](https://github.com/jollyboy95/di-connect/actions/runs/48167566837/artifacts/16221007751) were inspected. The HUD fallback render regression passed in the same run. No live airflow writes or release were made during the simulation.

### H7 Start read-only hotspot check (development only)

- Both Start widths now reuse the existing Settings button and its read-only band check; display progress and result inline without mixing them with the cluster scan. Keep the stock car-settings shortcut next to the check, including when it cannot confirm the band. No new commands, automatic setting changes, permissions or projection behaviour changes. Wide simulated success and compact in-progress view tests are included. Candidate verification pending.

### 9 December — reuse the existing Home airflow behaviour
- Steve confirmed his Home aircon buttons work on the H7. DiConnect’s H7/GWM additions, including both aircon bars and the custom Home dashboard, were built in-house by Steve with Chatty and Claude; full-screen aircon came first. This does not change the upstream attribution.
- Full-screen Android Auto now uses the same existing Home airflow read, mode values, allow-list and writes. It still shows the four controls only when the car replies for an existing key. No new keys, commands or mappings. No new report is required from Steve. The injected-input/output fixture tests all four taps without contacting a car; candidate integration still requires branch CI, visual review and appropriate vehicle checks before treating it as verified.

### 10 December — continuity and map-first audit
- [Autonomous operating loop](AUTONOMOUS-DEVELOPMENT.md) records the standing project instructions. Use recurring checkpoints, independent fallback work and the verified updater gate.
- [Map-first audit](MAP-FIRST-THEME-AUDIT.md) compares compact native renders and identifies Deck as the nearest existing design. Next, prototype a flat navigation rail and compare it with Deck and Panoramic; no theme has been released from this audit.

#### Flat navigation rail preview
- Implemented an Android Auto design study in the native renderer, enabled only by the test preview flag. It keeps the map centre blank of overlays, relocates guidance to a compact upper-left panel and draws a quiet lower strip clipped away from stock READY and drive-mode regions. No selectable theme, map change, vehicle changes or APK release.
- Added full/compact simulated comparisons against Horizon (Deck) and Panoramic on the same light and dark map, with no-route/unavailable readings and protected-region pixel checks. Review the actual native outputs before enabling the option in any build.
- [Prototype CI 48411191118](https://github.com/jollyboy95/di-connect/actions/runs/48411191118) passed compile, signer/package/no bundled identity, tests and lint. All eight checksum-verified screenshots reviewed. Flat Rail leaves more map open than Deck or Panoramic, but review found the speed too understated and the stock cutouts looked like breaks in the strip, especially in daylight.
- Refined preview only: stronger speed type, three aligned pods with wider untouched stock regions and a clearer simulated route fixture. The inactive fixture now has no route line. No selectable theme or update until the new native comparison is checked.
- [Refined preview CI 48416798064](https://github.com/jollyboy95/di-connect/actions/runs/48416798064) passed all branch gates. Reviewed eight verified captures: speed is clearer at both widths, the three dark pods read as intentional in daylight, guidance stays out of the route and stock gaps remain open. Shared the simulated light/dark preview with Steve; no updater change.
- Opt-in development candidate: add Flat Rail to Android Auto Concepts only, using the same renderer in the gallery and cluster. No automatic selection or different map size. Retain the existing navigation and music switches, hide unused pods, keep CarPlay's previous selection even if themes are linked. Check full CI, actual gallery selection and restoration, and the protected regions before considering the release gate.
- **Withdrawn before release (10 December):** Steve found Flat Rail too similar to existing themes and too far from the Audi reference. A narrow track label was not a proper music box. The development tree returns to the pre-prototype source and CI; this record and the audit stay for reference. Do not publish the withdrawn candidate. The existing in-car update stays unchanged.
- Next: re-read the original image at full size; compare the actual map framing and separate media-card size/placement with the current catalogue. Sketch a genuinely different composition with a dedicated box for album art, track and artist, rather than a title or another full-width strip. Keep all vehicle functions and stock display areas unchanged. Preview only while exploring this direction.
