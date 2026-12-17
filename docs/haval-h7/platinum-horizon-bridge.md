# Platinum Horizon native materials handoff
This neutral source base contains no badge, provider imagery, decorative brand
pattern, supplied artwork, demo text, or playback controls. Android Canvas draws
only opaque housings, an anodised highlight and leather inlay. The map remains
transparent underneath; the real provider view must supply the route and credit.

Registry bridge: add one new stable layout and ID for the quiet aluminium
finish under Luxury Inspired; associate its designer-family metadata through the
existing explicit designer-picker bridge. Do not modify the default theme or
existing IDs. Fit the existing Android Auto window to the left rectangular map
region (candidate window left=0, right=.553, top=0, bottom=1); verify attribution
after map sizing before release. No provider or protocol change.

Render the material after the provider is attached to the matching window and
before overlaying the actual speed, signed/nullable fuel and range, clock and
outside temperature, next-turn arrow and distance, ETA, and current artwork/media.
Use the supplied actual data helpers and do not interpret absent data as zero or
introduce visual playback buttons. Do not draw a badge as a vehicle indicator.
The boxes in PlatinumHorizonLayout use half-size artwork coordinates and are
glance anchors, not confirmation of physical telltale placement.

Before release, compare exact neutral/live mock renders at 1920×720 and 960×360
with the approved concept, idle/turn/media and day/night, then verify provider
credit, live feed and factory indicators on the H7. The present increment does
not expose a gallery entry or implement live binding and is not a release.
