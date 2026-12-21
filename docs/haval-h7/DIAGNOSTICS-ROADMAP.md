# H7 diagnostics validation and roadmap

See the full [competitor and branch audit](COMPETITOR-AUDIT.md) and [progress register](DEVELOPMENT-PROGRESS.md). Phase 1 is read-only instrumentation and branch-only CI. No live command, new vehicle access, reconnect policy, updater, airflow or package/signing changes.

## Parked checklist, only after separate approval of a test APK

1. Note the approved candidate and head-unit firmware, without serials/keys. Leave all existing settings and authorization intact. Install only a separately approved same-package, same-signer build; do not uninstall, reset data or downgrade.
2. Compare cold boot, warm restart and sleep/wake. In **Settings > Diagnostics > Connection and vehicle report**, verify timestamps and service start/availability labels. Disabled auto-start should behave as before. The timeline is limited to the current app process.
3. Follow your normal already-authorized local connection workflow. Check any naturally observed attempt, refusal, disconnect or return. Do not enable new debugging or force a failure. Missing events mean coverage is incomplete, not that the event never occurred.
4. Test existing Android Auto/CarPlay paths one at a time, including audio, map projection, HUD and normal climate display. Compare capability provenance and confirm stale readings aren't labelled confirmed. Do not try experimental writes or unverified airflow.
5. Preview the new report, save, then share only the redacted report. Check that names, addresses, identifiers, credentials and raw responses are absent. Note pass, fail, or not observed separately for each step. Stop on any regression.

## Adapt patterns, not vendor interfaces

- [DiCar2 HardwareModel](https://github.com/tsix2019/dicar2/blob/ae547c1d95c97b23cebbb2a2d5cd6ded28b56b60/app/src/main/java/com/dicar/vehicle/data/hardware/HardwareModel.kt) and neighbouring HardwareInspector/HardwareMonitor separate inventory and health. [VehicleRepository](https://github.com/tsix2019/dicar2/blob/ae547c1d95c97b23cebbb2a2d5cd6ded28b56b60/app/src/main/java/com/dicar/vehicle/data/VehicleRepository.kt) owns one subscriber-scoped poll and distinguishes pending requests. Adapt typed state, bounded reasons and separation of observations from commands in our existing adapter; no BYD bridge, extra export poll or imported code.
- [SharkHub ClimateScreen](https://github.com/Peacemaker105/SharkHub/blob/28cd068b9d6e8c879bebca0f6a86cc8d22ba1389/app/src/main/java/com/chris/sharkhub/ui/ClimateScreen.kt) has RHD zone order and orientation-dependent layout; combine that presentation idea with lifecycle-aware observation, explicit driver/passenger labels and reachable compact controls. That is not a property-ID or transport change.
- DeepGWT [HudThemeEditor.tsx](https://github.com/herrbimmer/deepgwt/blob/7a4f5a765a3900d53f37c67ea7ca2c3161267f16/instalador/src/screens/HudThemeEditor.tsx) has choice of preview target/scenario and bounded undo history. [HudPreview.tsx](https://github.com/herrbimmer/deepgwt/blob/7a4f5a765a3900d53f37c67ea7ca2c3161267f16/instalador/src/hud-editor/HudPreview.tsx) shares rendering for thumbnails and full previews, with HUD-only and windscreen backgrounds. [render.ts](https://github.com/herrbimmer/deepgwt/blob/7a4f5a765a3900d53f37c67ea7ca2c3161267f16/instalador/src/hud-editor/render.ts) uses synthetic scenarios and ports its on-car renderer. Instead, use DiConnect's existing renderer directly with fake readings, bounded edits and Cancel/Save. Add turn/roundabout, missing data, contrast and H7 safe-aperture fixtures. H6 geometry is not H7 evidence; [VASL 1.0](https://github.com/herrbimmer/deepgwt/blob/7a4f5a765a3900d53f37c67ea7ca2c3161267f16/LICENSE) is restrictive. No source/assets/link code imported, no stock telltale changes or full-HUD work.

## Priorities after Phase 1

1. Highest user-facing priority: Home-style full-screen Android Auto climate presentation, including RHD and compact previews, using simulated reports first. Triage the strip disappearing on the Home entry route independently. Functional write parity needs verified authority/feedback and separate approval when risky. No airflow guesses.
2. H7 evidence and stability: interpret the timeline, improve coverage, then propose a bounded recovery policy for existing authorized sessions **only after approval**. Review Android lifecycle and offline/permission/error paths. Preserve current updater behaviour. Keep the Start hotspot result separate from cluster scans and distinguish confirmed, inconclusive and unavailable output from the existing read-only check; the stock car-settings shortcut remains the fallback.
3. HUD and dashboard: separate left HUD turn/metres from A + ETA; test a numbered neutral roundabout fallback. Preview themes from the real renderer; keep existing IDs and test adaptive three-across gallery before expanding the catalogue.
4. Local trip summaries, read-only typed offline voice, and app-only routines after data validation, consent/retention and audio performance checks.
5. Investigate [DashArc-inspired phone UX](https://dasharc.app/en/features/byd-app-on-your-phone) and [automation design](https://dasharc.app/en/features/byd-automations). Read-only, explicit consent, separate threat model, scoped/revocable identity. No public ADB or remote shell. Cameras, sentry, valet and remote vehicle actions remain deferred without separately verified OEM support and authorization.

## Current visual priority: Roadbook Grand Tour

1. Prove the [artwork-first reference](ARTWORK-FIRST-THEMES.md) with actual native and matching-aspect app captures; compare stationary shapes and typography separately from sample route and vehicle data.
2. Review existing H7 evidence for indicative factory overlay regions, then validate legibility, map marker, route and genuine attribution on the parked H7 when a suitable compatible candidate is ready. Emulator output cannot establish physical factory overlay clearance.
3. Apply the verified approach to other approved artwork only after Roadbook. Preserve the existing H7 integration, projector, controls, authentication, theme selections and warnings; do not add new concepts.

### Older theme readout checks

- Confirm Isar Drive's new odometer line clears its power scale and optional media. Confirm both Woodland palettes keep their odometer on the left and leave the live map, lower-right provider area and factory zones unchanged.
- No new vehicle signals are needed. A missing odometer remains absent; take the value from the validated display snapshot. Protect the existing fuel, range, music and factory guidance displays.
- Android Auto HUD compact arrival layout is already covered by the existing no-kilometres regression on the signed baseline. No additional HUD implementation is needed for that issue.

## Wireless CarPlay milestone semantics

In the development timeline, `CARPLAY_WIRELESS TCP_ACCEPTED` identifies accepted transport and `SESSION_ACTIVE` identifies an active CarPlay protocol session. They are not proof of hotspot association, operating band, or an on-screen frame. Without a positive observation, leave the stage unknown. When a safe test build is available, compare Auto and manual 5 GHz while parked, without saving identifiers or collecting credentials.

### Connection comparison checkpoint

For a parked comparison on the same H7 and phone, distinguish the saved Auto band, the radio frequency reported independently by the existing read-only path, any phone join the phone itself confirms, projection startup, and actual display. A successful transport or session marker alone does not establish hotspot association or that a map appeared. Use a naturally encountered Auto failure and the existing manual 5 GHz workaround; do not automate a radio, pairing or vehicle-setting change. Avoid including network names, credentials, device identifiers or routes in notes.

### One cached report for the H7 comparison

When the existing band check has completed, the report can include its completion time in UTC alongside the bounded projection timeline. This is a snapshot, not a live measurement on report open, a phone-to-hotspot association witness, or proof that the car displayed a frame. Local ADB unavailability, missing frequency and absent stage observations are reported as unknown. No new polling or radio changes are added. The parked Auto/manual comparison still requires direct observations; do not share network names, credentials or device identifiers.

### 21 Dec: hotspot observation accuracy

The signed updater r30620169 includes the last cached band observation beside bounded startup milestones. Repeated target fields in a filtered AP dump are ambiguous: no single-radio frequency, configured band or direct interface should be inferred from them. The report is read-only and limited to the current process. Both branch-local focused tests (29 each) and development/signed CI passed. This does not identify the cause of the H7's 5 GHz workaround, change connection settings or prove a phone joined or a video frame displayed. Preserve the parked comparison and stop on regression.
