# DiConnect: H7 projection compatibility review

Date: 2026-12-04. Scope: development branch only, based on
`af0c00ab2da54481749c8ac8fe7855f98a70d7b0`. Nothing in this branch publishes an APK or changes the running app.

## Protocol baseline

- [GwmMapExperiments.kt:31–42](../android-auto/src/main/java/com/andrerinas/openheadunit/gwm/GwmMapExperiments.kt#L31)
  defines `NEWEST("6.2", 6, 2)`, alongside 1.2, 1.6 and 4.3. 1.2 is the default when the preference is absent or invalid.
- [AapTransport.kt:649–657](../android-auto/src/main/java/com/andrerinas/openheadunit/aap/AapTransport.kt#L649)
  selects the saved request for GWM; [the response handler](../android-auto/src/main/java/com/andrerinas/openheadunit/aap/AapTransport.kt#L698)
  records the version the phone returned. This is Android Auto projection, not the phone app or Bluetooth Wi-Fi setup protocol.
- On Steve's H7 on r29135846 the settings readout showed **requested 6.2, phone answered 6.2**. This is a verified session on his setup, not evidence for every phone.
- [AARE's phone-side implementation](https://github.com/prototux/AARE/pull/224) independently documents a 6.2 response. [Open Android Auto](https://github.com/mrmees/open-android-auto) documents features from its Android Auto 17.3 audit, and [OpenAuto Prodigy](https://github.com/mrmees/openauto-prodigy/blob/main/docs/aa-protocol/android-auto-protocol-cross-reference.md) records hardware acceptance of GAL 6.0/H.265 on its platform. [Google's Desktop Head Unit documentation](https://developer.android.com/training/cars/testing/dhu) does not give a maximum GAL version. No credible public evidence of a compatible version above 6.2 was found. This is not a claim about Google's internal maximum.

## Candidates and disposition

| Area | Upstream evidence | DiConnect comparison and decision |
| --- | --- | --- |
| Wireless and automatic reconnect | [DiAuto 0.3.12](https://github.com/shihabal3amri/DiAuto/releases/tag/v0.3.12) reports in-route reconnect and hotspot-loop fixes on BYD. Its [README](https://github.com/shihabal3amri/DiAuto/blob/main/README.md) describes preferring an existing non-DFS 5 GHz channel. | `NativeAaHandshakeManager` already has listener re-arm, retry suppression and a handoff settle path; `LocalHotspotCredentialsProvider` and `WifiDirectManager` already distinguish radio/frequency observations. Steve reported the **car hotspot setting** returns to Auto and manually selecting 5 GHz helps. That is not the same as the Android Auto peer refusing the protocol, nor proof of a particular radio channel. Do not import BYD lifecycle or change the hotspot automatically. |
| Pairing speed and resume | [Open Headunit changelog](https://github.com/andreknieriem/open-headunit/blob/main/CHANGELOG.md) has serialized session replacement, stale-timer fixes and warnings for wireless launch triggers on newer phone apps. [DiPlay changelog](https://github.com/shihabal3amri/DiPlay/blob/main/CHANGELOG.md) describes resolver and startup improvements specific to CarPlay. | Compare cold connect versus automatic reconnect, and Bluetooth discovery versus Wi-Fi association versus successful projection, before shortening any timeout. DiConnect already handles Bluetooth retries and the Wi-Fi handoff in `NativeAaHandshakeManager`. Do not cycle radios or change CarPlay resolver/connection behavior based on another head unit. |
| Latency and picture | Open Headunit documents stall recovery and decoder pacing; OpenAuto Prodigy reports hardware-verified HEVC on a different platform. | `AapProjectionActivity`, `VideoKeyframeScanner` and `WarmRelaunchKeyframePolicy` already implement recovery; `GwmClusterProfile` owns H7 stream geometry and H7 has its own opt-in cluster HEVC setting. Do not change codec, frame rate, buffers or resolution without first-frame, stalled-frame and recovery evidence from the H7. |
| Audio | DiPlay [0.2.21 notes](https://github.com/shihabal3amri/DiPlay/blob/main/docs/RELEASE-NOTES-0.2.21.md) describe fixing a prior music lag regression; Open Headunit documents per-channel stream routing. | Android Auto uses `AapAudio` and already prepares audio tracks; CarPlay has distinct routing and existing counters. Preserve focus, buffers, voice and routing. Port DiPlay's [diagnostic privacy idea](https://github.com/shihabal3amri/DiPlay/commit/fdc9d925a9cc5ff8e201a30a0875dbe522f19012) only: report Bluetooth profile device counts, not names, and mask legacy lists on export. |
| H7 cluster and HUD | [DiAuto PR #28](https://github.com/shihabal3amri/DiAuto/pull/28) is an open BYD 1.7 proposal, with one tested car/phone and untested fallback; its modern navigation data does not establish a benefit over Steve's 6.2. | `BydNavigationMapper`, `GwmOutputs` and the existing H7 renderers are already in use. Keep phone-supplied icons when fresh and matching, preserve the neutral numbered fallback and don't guess exit direction. Existing `GwmNavigationEvidence` can show which fields were present without exporting locations or image contents. Review next-turn readability, ETA and map-first layout independently of transport. No BYD geometry or factory display control is imported. |
| Enthusiast evidence | [4PDA GWM discussion](https://4pda.to/forum/index.php?showtopic=1110681&st=3780), [4PDA Android Auto discussion](https://4pda.to/forum/index.php?showtopic=975247&st=36560), [Whirlpool dropouts](https://forums.whirlpool.net.au/thread/9z8v10k9?p=2). | Useful symptom reports across different cars, radios and firmware, not H7 verification. No forum binaries, firmware recipes or vehicle configuration changes used. |

## Changes and validation

The GWM Diagnostics page now shows selectable **Last connection** text directly below the protocol picker.
Neither preset selection, connection logic, vehicle controls nor navigation rendering changes. CarPlay diagnostic
logging no longer reads Bluetooth device names for this probe; previously recorded lists are masked at export.
No package, signer, updater, authentication setup, climate, vehicle integration or theme behavior was changed.

The branch-only CI runs focused Android Auto protocol/navigation/recovery tests, privacy tests and native H7
cluster/HUD render tests, assembles arm64 debug, and checks package and signer. It does not attach the APK or publish it.
An accepted CI build validates source and fixtures, not the on-car behavior that would justify tuning transport.

### Physical H7 checks before proposing a behavior change

1. Record phone/app and head-unit firmware, saved/returned projection version, and hotspot mode or known band. Compare ordinary cold starts, automatic reconnect and a wired control where supported. Count repeat attempts and stalls; compare start-to-first-picture over several runs, with no secrets or device identifiers in notes.
2. Compare map responsiveness, black frames after return to full screen, audio interruptions, nav prompts over music, calls and recovery. If reproducible, isolate one path rather than changing protocol, codec and timing together.
3. Verify actual cluster/HUD visibility, OEM warning clearance, phone-supplied versus fallback roundabout guidance, and correct restoration after disconnect on both Android Auto and CarPlay. Check existing climate behavior and selected themes separately. None of those physical checks were performed by this branch.
