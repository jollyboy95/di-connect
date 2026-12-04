# Full-screen Android Auto climate parity

Development-only. No Home or projection UI, vehicle access, preferences, permissions
or update workflow are changed by this branch.

| Piece | Status |
| --- | --- |
| From Home or Connection Setup | The placement test requires a reserved strip on either path. |
| Temperature and fan sliders | Existing disconnected Android view fixtures; no vehicle dispatch. |
| Stale or missing climate values | Neither path draws the readout fixture. |
| Working controls and A/C submenus | Not integrated. Need a supported authorized control interface. |

There is no verified vendor-supported climate command route for this work. The
existing Home control path is not evidence of a separate supported integration.
Do not broaden its access, add permissions, copy its implementation into projection
or present a disconnected control as live. A future readout or handoff fix can be
validated separately, without changing the working climate UI or its controls.
