# Changelog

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
