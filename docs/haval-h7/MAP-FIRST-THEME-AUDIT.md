# Map-first cluster audit

Baseline: verified native simulated renders from release r29549195 ([artifact](https://github.com/jollyboy95/di-connect/actions/runs/48192829337/artifacts/16232288515)), checked against ThemedClusterView, ClusterThemes and the theme catalogue. Renders demonstrate the app's layout, not live map geometry.

| Existing layout | What takes up the map area |
| --- | --- |
| Map Focus, Panoramic, Aurora Evolution | Same left speed readout, upper turn panel and right music card; the illuminated edges are the major visual difference. |
| Glass Sweep, Triple Dial, Cockpit Edge | A glass panel, round dials or a polygon surround the left speed readout; music still has a substantial card. |
| Centre Stage | Map sits between two dials; only the middle half of the cluster is allocated to it. |
| Deck (including Horizon family) | Already gives most of the map the top area and puts speed in a raised centre band. This is the closest starting point, not another variant to create unchanged. |
| Wide Horizon | Wide framed map, a large left speed panel and two right-hand panels. |

The nearest catalogue match for Aura was Aurora+. It uses a round speed gauge, lower-centre turn card and tall album card; Float II Violet uses bare speed and stacks both cards on the right. They share a map backdrop but are not interchangeable. Do not rename or regroup a possibly different locally held Aura theme without identifying it.

## Audi reference, second design pass

Flat Rail was withdrawn before release. Moving numbers into a lower strip kept too much of the existing catalogue's composition. A track label did not answer the request for a music box.

The original image shows one wide, framed perspective map above a compact black instrument area, a large tile on the map's lower left, and the speed centred underneath. The lower-left tile's function is not established by the screenshot; use its visual weight and location for a new, clearly identified Now Playing card rather than claiming the Audi tile itself is music. The centre infotainment display is separate.

| Preview | Composition and feasibility |
| --- | --- |
| A — Wide map with a floating music box (preferred) | Near-edge-to-edge framed map, left-side turn cue and lower-left Now Playing box, with centred speed outside the route. Distinct from Deck's raised speed hump and right turn placement, and from Panoramic's large side readouts and right-hand music. Native study uses the existing full-width map; no change to negotiated map dimensions. |
| B — Separate media wing | Left instrument/media column and a separate right-biased map. This shows the alternative with no media drawn over the map, but it is closer to the existing split family. Keep it a sketch; no projection geometry change. |

Android Auto's existing cluster layer provides track, artist, artwork and the available playback duration/position to `ClusterMusicState`. Use those existing data only: known artwork or a neutral placeholder, ellipsised track/artist, progress only with valid timing, respect music/guidance switches, do not add playback commands. Sketch perspective is illustrative; production must use the projection map it receives. An overlay frame may be drawn only where stock indicators and provider information stay clear; do not mask the underlying map or simulate product claims.

Next native work is preview-only: make A read as A using the existing full-width feed, compare to the real current Deck/Horizon and Panoramic renderer on the same backdrop, and test wide/compact light/dark, missing media/artwork/timing, directions disabled, no route and protected stock areas. If the wide-window effect cannot be achieved safely without touching projection, keep the design separate. No selectable theme or publishing until the revised direction is accepted and the normal gate is met.
