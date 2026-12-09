# DiConnect autonomous development

Standing project agreement: continue whenever there is safe, useful work, including while the owner is absent. Silence, lack of a check-in or no reply to a progress update is not a stop condition. This remains in effect until the owner explicitly changes it.

## Operating loop

1. Resume from [Development progress](DEVELOPMENT-PROGRESS.md) and [the roadmap](DIAGNOSTICS-ROADMAP.md). Confirm branch heads, active builds and the current updater version before changing anything. Avoid overlapping changes or cancelling a still-useful build.
2. Pick the next low-risk item: UI and themes, Android Auto and CarPlay, connection stability and performance, H7 integration, climate, HUD and hotspot, upstream review, fixes, clean-up or test coverage. Finish a verifiable slice and move straight to the next independent item rather than waiting for approval already granted.
3. Test through the path people use. For visual work, capture real renderer output before and after at normal and compact sizes, with representative day/night or high/low contrast scenes. Keep simulated, source and vehicle evidence separate.
4. Stop only the individual action that needs a decision: significant security or vehicle-safety implications, an irreversible change, unexpected costs or conflict with project restrictions. Record the exact blocker and keep working on an independent safe item. No guessed vehicle commands or feature removal.
5. Before a session ends, record the exact branch/commit, run and status, outstanding evidence, next action and any approval needed. Recurring development sessions resume from this record; an active build can have a shorter, finite follow-up. Use one owner for an active check and avoid duplicate notices. Scheduled sessions bridge gaps but are not an uninterrupted background process.
6. For meaningful verified outcomes, report what changed, what passed, whether an update is available and what's next. Routine test and queue status goes in the tracker. Do not wait for acknowledgement before continuing.

## Release guardrails

Use development-only CI for changes first. Keep main and the closed, unmerged PR #7 untouched. Keep package ID, signing and update feed, saved settings and authentication, fresh-install setup, existing features, and VehiclePlatform/GWM integration. Do not provision third-party CarPlay identity or publish an unverified APK. Promote only a reviewed, compatible build through the established signing and updater workflow. Verify the official build, exact feed entry, signed file and prior version retention before saying it is ready to install.
