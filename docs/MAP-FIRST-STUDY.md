# H7 map-first cluster study

This is a development-only rendering study. It uses the existing H7 cluster renderer
and a fictional map; no new selectable theme, vehicle commands, connection changes,
or package or release changes are included.

| Reference | Composition |
| --- | --- |
| Centre Stage | Two dials around a map window occupying half the display width. |
| Map Focus | Full-width video behind edge arcs, central turn card and larger music card. |
| Panoramic | Full-width video framed by bands at the top and bottom. |
| Study | Full-width video without frame bands or arcs. Speed and turn information are stacked on the left; music is a small strip at the upper right. |

Compare the 1920×720 and 960×360 examples. Pixel tests protect the uninterrupted
central route, Google card bounds, and the existing H7 telltale areas. A blank
navigation or media source must not paint a card. These automated fixture checks
are not on-car validation.

Before considering a selectable theme, visually compare against these references.
Then check route/marker legibility on bright and dark maps, long/localised road
names, navigation-card toggles and placement, text finishes, and lack of overlap
with real H7 warnings. Verify real projection and firmware behaviour separately.
Existing layouts, map-window settings and theme selections must remain unchanged.
