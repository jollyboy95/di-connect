# DiConnect cockpit design

The goal is a single, modern interface across projected controls, Home, Settings and Themes. Keep what people know about the H7, not the visual inconsistencies between these screens.

## Visual language

- Use deep ink and blue-tinted neutrals in dark mode, with a clear light counterpart. One blue accent for the main action and selected state; respect the user's existing accent preference where supported. Keep warning colours distinct and pair colour with text or symbols.
- Use iOS-like layered depth and soft luminous edges on Home and Themes, and One UI-like large controls and clear headings throughout. Use simple solid surfaces for climate and projection; no blur behind text and no decorative motion around driving controls.
- Use at least 48 dp targets; favour 56 dp for primary climate and connection controls. Keep current values prominent and labels short. Use dimmer text only for secondary details, never for essential state or instructions.
- Make active, disabled, unavailable and pressed states unmistakably different. Preserve focus, readable contrast and compact landscape behaviour when text is enlarged.

## Order of work

1. **Android Auto climate:** keep quick +/− controls in their current locations. Create one Home-style slider panel per temperature zone or fan when parked. Show the current value, clear range and a deliberate Apply/Cancel flow; unavailable readings must not look like Off. No extra climate commands or projection changes.
2. **Home:** prioritise connection state and its next action. Make climate, media and shortcuts distinct, with the same typography and state styling. Retain every current action and the light/night preferences.
3. **Settings:** reuse the same section headers, buttons and status styling. Keep all categories, search results and current values reachable on a compact head unit.
4. **Themes:** unify selector, previews, Favourite states and the active theme marker. Keep categories, variants and per-projection compatibility.

## Release checks

Check compact landscape and wide screens, both appearances, large text, right-to-left layout, and key entry points. For controls, verify state styling and lifecycle with fake data before any parked car check. Ship only verified changes through the existing signed updater. Screens must not silently change connections, projection, saved setup or vehicle settings.
