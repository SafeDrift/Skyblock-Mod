# Changelog

## 0.1.11 — The Safehouse
- Original Server Manager emblem, native animated SVG navigation, refined header and borderless native item icons.
- Colorful progress cards, catalog max MP, eligible owned recombs/enrichments remaining, hidden zero cards.
- Persistent per-tracker sort/filter preferences, direct-only attribute plans and fusion toggle.
- Rich hover previews, local matching Bazaar quantity prefill, removed cursor key.
- Requires 0.1.11 isolated data-service update for full functionality; no changes to other services.
- More layout and data tests; live Minecraft QA remains required.

## 0.1.10 — Interactive shopping window
- Correct Minecraft 26.3 SDL left-click mapping and use actual native panel/button bounds, including chat, inventory and market menus.
- Always-visible ledger selection checkboxes, selection count and Add to checklist action.
- Original transparent HD shield and launcher icon; compact grouped purchase cards, cyan purchase actions, animated feedback and empty-window dismissal.
- Drag, minimize, close, adjustable scale, reset position, customizable cursor key and locally persisted window placement.
- Passive Bazaar receipt and corroborated Auction House inventory detection; partial quantities, automatic completion and manual fallback.
- SafeDrift notification system with history, preferences and reduced motion.
- Client-only update; compatible with deployed 0.1.9 backend. Live multiplayer visual and interaction testing remains required.

## 0.1.9 — Shopping workspace & purchase guide
- Multi-select upgrades, add verified purchase lines to a profile-scoped session checklist, and see quantity, rarity, icon, market and estimated cost.
- Native shopping guide with large item appearance and interactive side panel in compatible chest menus; manual check-off, remove, open next and clear completed. Read-only HUD outside menus.
- Eased entrance/exit, selected-row states, animated checkmarks and progress feedback, with a reduced-motion setting.
- Market navigation uses one user-initiated /viewauction, /ahs or /bz command only. Never clicks server menu slots or confirms purchases. Stale listings fall back to search.
- Structured purchase plans for direct purchases, recombination and verified material/fusion routes. Backend and client upgrade together; existing keys, account pairing, tunnel and website unchanged.
- Native compilation, layout and logic tests passed; actual in-game visual and market interaction testing is still required.

## 0.1.8 — Compact ledger and native attribute icons
- Shrink tracker rows and summary strip; remove pagination for continuous scroll. Separate item, upgrade, cumulative and price columns.
- 325 verified native shard appearances (318 skin hashes, 7 vanilla item models). Exact short-code/product/name match; passive in-game Attribute Menu appearance fallback.
- Backend and client updates required; existing pairing, endpoint and planner calculations unchanged.

## 0.1.7 — Item textures, tracker parity and ledger polish
- Native catalog and resource-pack icons; validated pet texture metadata and passive observed item fallback. New dedicated 128px launcher icon and 512px header mark.
- Port website highest-family accessory planning and verified craft/recombination rules; correct Fish Affinity and Wisp families; restore exact shard product mappings and Packmaster overlay.
- Compact list rows, rarity borders, action badges, cumulative cost column, pricing details, stale/partial states and periodic sync.
- Backend and client update required; pairing and tunnel remain unchanged. Exact Kat upgrades and all resource-pack-only icons remain outside this patch.

## 0.1.6 — Visual polish + isolated backend deployment
- Redrawn 512px SafeDrift shield mark, compact centered workspace, local player skin, level and progress cards, matching navigation icons, compact connection badge.
- Optional short page transitions and three saved UI size choices; no changes to Minecraft global GUI scale.
- Catalog-scoped completion metrics and independent upstream metadata workers, readiness flags, bounded HTTP worker capacity and isolated Ubuntu systemd installer.
- Owner-approved HTTPS endpoint mod-api.safedrift.net is built in; a separate Cloudflare Tunnel route and owner pairing are required before live tracking works. Public tracking remains disabled until the approved registered application key is configured.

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
