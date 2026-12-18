# Changelog

## 0.1.5 — Component-based UI
- Introduce Kotlin and the upstream GuiLib 0.12.18 (Minecraft 26.3), bundled without modification.
- Build an original dark/cyan SafeDrift workspace with Inter typography, rounded cards, flexible layout, animated hover states, native items and scrollable pages.
- Preserve automatic profile detection, tracker data, market links, owner-only Development credentials and HUD controls.
- Add paginated tracker rows, searchable filters and a CSS parser regression check. The former native screen remains an initialization-recovery fallback.
- Fabric Language Kotlin is now required. Live data and in-game visual checks are still pending.

## 0.1.4 — Owner Development
- Add a Development tab visible to the SafeDrift Minecraft account only.
- Require independent owner bearer authentication for the development service; a claimed IGN is not authorization.
- Add masked credential entry, owner pairing, server-side validated development key rotation, and private status/expiry alerts.
- Keep development keys isolated from the public registered application key. No client key persistence or automatic key generation.
- Add owner credential regression tests and protected key-store tests. The review JAR remains unconfigured until the owner service is deployed and paired.

## 0.1.3 — Automatic profile detection
- Remove the endpoint entry, manual enable workflow and connection setup button from the player-facing UI.
- Read the signed-in Minecraft session automatically and display the selected SkyBlock profile when available.
- Accept only the publisher-bundled HTTPS service address; ignore obsolete per-player endpoint and enabled fields while preserving HUD preferences.
- Default automatic sync on, with an optional explicit privacy pause.
- Clear cached data when the active account changes; load on Hypixel join, workspace open, or user refresh.
- Let GitHub Actions embed the public service URL from the owner-configured repository variable.
- Add connection, migration and privacy regression tests. Live data still requires a deployed service and configured build.

## 0.1.2 — Workspace layout review
- Correct the native widget coordinate/size constructor and click hitboxes.
- Center the workspace on a dimmed game view, with an original SafeDrift dark/cyan sidebar and compact tracker cards.
- Automatically increase workspace-only UI scale when Minecraft is at GUI scale 1 and the window is large enough; leave Minecraft's global GUI scale alone.
- Map mouse click, drag, release and scrolling to the centered/scaled workspace.
- Cap tracker connection field width, clear stale list rows during tab changes, and rebuild overview controls as profile data arrives.
- Add headless bounds, hitbox, scale and centering checks; run both Java smoke tests as part of Gradle check.
- Minecraft, Fabric Loader, Fabric API and backend protocol unchanged. Live profile data still requires owner service deployment.

## 0.1.1
- Local `/safedriftqol` UI command, baseline native dashboard and accessory, attribute, pet sections.
- Standalone data-service foundation.
