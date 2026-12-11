# Artwork-first rendering: Roadbook reference pass

The original approved Roadbook export is Roadbook.png, SHA-256
3371dca4ae8c605681f8fae6e546c008db3371dccc90516d367dc7e8042861db.
The visible artwork case is (0,66)–(1086,354), excluding the title. The app reference stage
places that crop at (11,4) on a 1109×304 artboard. Use that one coordinate space for the
theme and map it once to the full physical display. Never rearrange its pieces per aspect.

1. The existing Android Auto map surface negotiates a rectangular Roadbook-specific viewport
   (left .005, top .020, right .749, bottom .950); the artwork sits in front and hides its surplus.
   Existing inset hints communicate the clear area, not map styling. The app’s theme tint cannot
   recolour Google Maps tiles. The current in-tree UiConfig has a generic theme hint but no Roadbook
   route colour, map camera, renderer, or terrain API; don't claim an approved method to reproduce
   the artwork's landscape. Phone settings/debug modes may override inset hints. Preserve real
   marker, directions and attribution; confirm placement on the parked H7.
2. A static vector shell defines the surfaces/occlusion and fallback finish. The extracted
   transparent trim contains only hand-traced stationary edge strips from the approved art.
   Reproduce it with tools/theme-artwork/extract_roadbook_trim.py. The approved map, speed,
   ETA, road labels and album never enter the asset, including hidden RGB. Decode once, not
   per frame; ARGB at this source resolution is ~1.2 MiB per active Roadbook view.
3. Draw live speed, navigation, album/time and media controls in reference coordinates after
   decoration. Scale hit regions back onto display coordinates. These are independent of trim.
4. Factory safety/status instruments are owned by the H7. Keep their layer above ours, never
   extract/recreate them from art, and do not cover them. The physical photograph showed a
   speed/telltale clash. Prove the live reading and fixed indicators are separately legible
   on the parked H7; software footprints are not physical validation.

Before calling the reference baseline ready: build, capture matched-aspect and 1920×720 /
960×360 app screenshots with clearly marked simulated readings, overlay approved geometry and
inspect materials, then verify map position, genuine credits, indicators and frame rate on
hardware. Geometry tests alone are insufficient. Roadbook is the single reference now; no new
gallery concepts or rollout of unverified styling onto other themes.

## Supported styling, and what it cannot do

- [Google Maps Help: navigation colour scheme](https://support.google.com/maps/answer/10189433?hl=en-GB)
  documents separate navigation and exploration themes. A parked comparison of the
  provider's own Dark/Night and Automatic settings is useful only if the device actually
  applies them to this cluster projection. It is not evidence of custom cluster styling.
- [Android for Cars: drawing maps](https://developer.android.com/training/cars/apps/library/draw-maps)
  assigns map rendering and dark colours to the navigation app. The map styling of this
  existing Google Maps provider plane is not controlled by Roadbook assets. No filtering,
  route overlay, camera command, or replacement imagery is implemented as a workaround.

## Roadbook live typography and symbols

The artwork depicts a restrained, nearly geometric humanist sans with a two-level ETA
and aligned trip numerals. Inter Display Regular 4.1 is a close, licensed alternative,
not an identification of the font in the concept. Roadbook uses its own local typeface
and tabular figures on speed and time, with platform fallback for glyphs outside Inter.
Other approved themes should choose their own appropriate licensed faces and component
designs when their artwork passes the visual review, not inherit this one.

- Source: [Inter v4.1](https://github.com/rsms/inter/releases/tag/v4.1),
  extras/ttf/InterDisplay-Regular.ttf, unchanged. Original download archive digest
  9883fdd4a49d4fb66bd8177ba6625ef9a64aa45899767dde3d36aa425756b11e.
  SIL Open Font License 1.1 is packaged in assets/licenses/inter-display-ofl.txt.
- English journey labels reproduce the reference's whole distance at ordinary ranges,
  the shorter decimal distance when useful, and spaced time units; the numbers still come
  from phone-provided route data. Other languages retain their existing format. No estimated
  ETA, fixed readings or mock album are inserted. Missing fields remain absent; a neutral
  media icon stands in only for unavailable cover art when a real track is playing.
- Turn image uses the phone's symbol where present, otherwise the existing declared
  manoeuvre mapping is drawn in the theme. A navigation-only state remains useful when the
  phone has not provided trip totals. Media progress and timing appear only for available data.

- The cluster now carries through the provider's formatted arrival time when it sends
  no numeric duration. Unavailable duration, range or turn distance remain absent;
  available manoeuvre/road text use their fixed slots. The existing Android Auto
  mapper does not forward an incomplete or unknown manoeuvre. Roadbook does not
  bypass that safety filter or guess a direction from the road name.

The first exact artwork renderer reduced the isolated static RGB error materially, but the
native capture still showed blunt reflected edges and a bright repeated highlight in the
middle/lower divider. Fade source strips only at their endpoints; when the source is
available, put the divider reflection over a darker vector seat. Keep vector fallback
and the established live-map opening. This pass also places the speed reading lower in
the existing recess to reduce the clash seen with the fixed H7 indicator row. Both speed
and units are still live. The simulated three-digit glyph mask is not an OEM clearance
claim; the right-side trip stack, genuine provider credit and all signals still require
validation on a parked H7 before release.

The next preview checks both lower speed placement and the fixed right-indicator row.
The 7003ce4 synthetic three-digit delta had no intersection with padded photo-derived
footprints, not proof of live clearance. The right-side journey metrics move above that
row without changing their horizontal arrangement; turn distance/road text has its own
left-bounded width. Real route data remains unchanged, and very long street names
still use an ellipsis. The bright tonal band remaining in 7003ce4 was under the source
reflection, so this pass subdues the bevel underlay only when sourced art is decoded.
