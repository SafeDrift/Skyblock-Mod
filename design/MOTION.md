# Safehouse / SafeDrift motion design
The native client uses GuiLib transitions and original SVG path icons, rasterized at actual GUI resolution. Reusable SVGs are in src/main/resources/assets/safedrift/nav. Use these assets in the web Manager when its current source is available; no JS engine is bundled in the mod.
- Interaction: 120–180 ms; page/panel entrances: 180–260 ms; progress: 330 ms.
- Accent cyan #65daf5, success #75e0b0, attribute violet #b99bf8, amber #eac777; dark surfaces #151d27.
- Spring-inspired easing cubic-bezier(.16,1,.3,1), restrained scale and movement. Hover tooltips use native portal placement and 300 ms delay.
- Reduced motion disables animated entrances, icon transforms, and spinning states.
- The original Manager emblem is sourced from the owner's saved SafeDrift Server Manager Logo(1).png, cropped to the angular S and dark backdrop removed. No shield or substitute mark.
- For the web Manager consider Motion/Anime.js, Lottie for exported animations and Ola for numeric interpolation; these JS packages are not dependencies of the native Minecraft mod, and the Manager is not deployed by this patch.
