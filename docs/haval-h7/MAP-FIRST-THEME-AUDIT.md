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

## Next native preview: a flat navigation rail

Use the Audi reference for information hierarchy, not brand assets or a duplicate map. Start with Deck's proven protected regions, but replace its raised centre silhouette with a quiet, flat instrument rail and use compact guidance away from the map's route corridor. Keep the middle unobstructed, and use one small optional track label rather than an album panel. Compare first in the existing renderer, with the same underlying map, side by side against Deck and Panoramic. Keep adjustability, current selections and favourites; no stock readout, map feed, projection geometry or vehicle-command changes. Do not promise live 3D. Test 1920x720 and 960x360, light and dark map backgrounds, music disabled, no-route and unavailable-reading states, and protected regions before any release.
