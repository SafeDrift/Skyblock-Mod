# SafeDrift Mod v0.1.11 — The Safehouse

## What this is
The first standalone SafeDrift Fabric client, not an embedded website. It uses the same dark-gray/cyan visual language as the existing Server Manager, while its own dedicated data service runs independently. The existing SkyBlock website and Server Manager were not changed. The service is designed around a versioned read-only JSON contract so a website can later share its data instead of duplicating expensive market scans. The owner deployed the isolated v0.1.6 backend; install the v0.1.9 backend update to use structured purchase plans.

## Client review installation in Prism Launcher
- Target: Minecraft Java 26.3, Java 25, Fabric Loader 0.20.1, Fabric API 0.169.0+26.3 or later, Fabric Language Kotlin 1.14.2+kotlin.2.4.21 or later. GuiLib 0.12.18 is bundled (no separate installation).
- Edit the Prism instance > Mods > Add File > choose the supplied review JAR.
- Launch, join a multiplayer server, and type /safehouse (or /safedriftqol) in chat. This is a local Fabric client command; it does not send anything to the server. The previous Right Shift binding was removed. The workspace now opens as a centered frame over the game and uses a separate responsive GUI scale and modern typography without changing global Minecraft settings.
- Overview, Accessories, Attributes, Pets, Settings and owner Development use Kotlin GuiLib components with the original SafeDrift stylesheet. Search, missing/completed filtering, plan/name sort, row details, and optional local HUD are available. Owned native item stacks seen in inventory can be rendered with their actual resource-pack appearance; category icons are used when an exact stack is unavailable.
- Before deployment, the review JAR opens normally but shows connection/unavailable status rather than invented profile data.
- The service address is packaged by the publisher. Once a configured update is installed, joining Hypixel or opening the workspace automatically uses the signed-in Minecraft username and loads the selected SkyBlock profile. Settings displays the detected identity and status; there is no endpoint, username entry, or profile picker. Automatic sync is enabled by default; an optional privacy pause is available.
- Local inventory observations are only an icon source, not complete ownership. Data comes from the Hypixel API. If Hypixel has not reported a selected profile or API settings hide data, treat it as unavailable. Profile switches can take a few minutes to propagate.
- Clicking a priced row opens route details. Where a verified listing UUID or a Bazaar search is present, click Open item. It sends only the user-requested market navigation command, with strict argument validation. It never buys/bids/clicks inventory or executes arbitrary commands. Auction listings may sell or change before opening; Bazaar access depends on game rules.

## Owner-only development workspace
The Development tab is visible when the Minecraft session name is SafeDrift. The name is a UI visibility check only, not an authentication mechanism. Before key management works, the publisher must deploy the server-side development routes and pair the owner client using a private random bearer token generated on the server. The token is retained in the owner's local config file (not the API key); rotate it if exposed.
- The key field is masked and cleared after submitting. The development key is validated against Hypixel and saved in the owner's protected server-side file, not in the client JAR, preferences, or Git.
- The owner development profile route uses only the SafeDrift account. The public profile route continues to require its own registered application key and never uses the development key, even if that key is valid.
- A confirmed Hypixel 401/403 on an owner development profile request triggers a one-time in-game alert and a Development status message; 429/temporary service failures do not remove the key. No background polling of player stats is introduced.
- A rejected replacement does not overwrite the previously stored key. Unpairing removes the locally stored bearer token, not the server key. See data-service/README.md for setup.
- A review JAR without a bundled service address shows the Development tab to SafeDrift but does not accept any credentials. Do not publish a development-only service as a friend-facing API.

## Independent owner data service
See data-service/README.md and data-service/deploy/INSTALL.md. The service uses a separately registered Hypixel API application, public item and market data, and bounded community metadata. It uses no existing tracker installation, private Server Manager API, or website endpoint. No credentials are included in any deliverable. The old website continues running as it did before.

## Share with friends
The v0.1.11 JAR includes the owner-approved endpoint https://mod-api.safedrift.net/api/mod/v1/profile. The service must be installed and the Cloudflare Tunnel route verified before it can provide live data. The owner can override the built-in endpoint with the repository Actions variable SAFEDRIFT_TRACKER_ENDPOINT. Alternatively, the owner can configure a friend-ready JAR locally:

    python configure_share.py The-Safehouse-26.3-0.1.11.jar https://YOUR-PUBLIC-MOD-SERVICE/api/mod/v1/profile The-Safehouse-0.1.11-friends.jar

Replace the placeholder with the actual approved HTTPS endpoint. Distribute only the resulting JAR and version requirements. Fresh and upgraded installs automatically sync on joining Hypixel unless deliberately paused using the new privacy preference. Legacy endpoint and enabled fields are ignored, while local HUD preferences are preserved. No API keys, endpoint entry, username or profile selection. Only the Minecraft username is transmitted to the bundled service while connected to Hypixel. Public data is not authentication; do not introduce private account/administrator features into the public API. Hypixel API rules prohibit sharing or embedding API keys, require app registration, and prohibit continuous profile stats polling. The client loads on join or UI open subject to cache and manual refresh, not periodic polling.

## Build details
Gradle wrapper (pinned Gradle 9.8.2 distribution) and pinned Fabric build source included. Windows: gradlew.bat build; Linux: ./gradlew build. Java 25 required. The publisher may pass -PtrackerEndpoint=<public HTTPS URL> to Gradle or use configure_share.py after compilation. Do not bundle any Hypixel API key.
The original 0.1.1 review JAR was also built directly against official Minecraft/Fabric libraries. GitHub Actions now compiles the project with the pinned Gradle distribution. The Java smoke tests and Python unit tests run before a review JAR is uploaded. The owner confirmed v0.1.6 live in-game data; v0.1.7 rendering and personal profile comparison remain to be tested.

## v0.1 scope and honest limitations
- Accessory plan uses observed exact accessory power lore, community family metadata, clean BIN data and conservative recombobulator estimates. New/ambiguous progression families, crafting routes, enrichments, max MP and exact family completeness need more work. The portfolio's previous tracker is mature and remains the reference, not a dependency.
- Attributes reuse the previously developed verified progression thresholds and bounded fusion calculation modules as independent pure code. A failed metadata validation falls back to direct-buy matched shards, or explicit unavailable.
- Pets use current community target-rarity metadata and exact plain BINs, with lower rarity owned displayed; Kat route planning, full special pet coverage and unowned custom heads are deferred until after live checks.
- Native item icons are exact observed stacks only; not every missing accessory/pet can be rendered from local inventory. Other rows use native category placeholders rather than fabricated exact assets.
- No full HUD drag editor, private management access or niche gameplay utilities yet. HUD position/toggle controls exist; hover transitions and animated switches are present. Actual in-game rendering and interoperability with other GuiLib mods need testing.
- Dedicated service uses initial in-memory caches; full catalog/market production hardening, independent live metadata verification, load testing, monotonic catalog change guards and website integration are next. No service deployment, reverse proxy change or website migration was performed.

## GitHub development
This repository is the version-controlled source for the standalone SafeDrift Mod. The pinned Minecraft, Loader, Fabric API and mod versions live in `gradle.properties`. Update these deliberately when porting to a new Minecraft release; build and test before sharing.
- Clone with `git clone https://github.com/SafeDrift/Skyblock-Mod.git`.
- Build with the included Gradle wrapper and Java 25. Output JARs are placed in `build/libs/`; use the mod JAR, not the sources JAR.
- Run backend unit tests with `python -m unittest discover -s tests -v`.
- The Build and test GitHub Actions workflow produces a review JAR artifact for pushes and pull requests. A passing CI build is not a substitute for launching the mod in Prism and testing live SkyBlock data.
- Keep credentials and local service configuration out of Git; share a release JAR only after in-game and service verification.

## UI architecture
The Java profile, inventory and secure owner-service code is unchanged in design. The workspace is implemented in `src/main/kotlin/net/safedrift/mod/WorkspaceUi.kt` with reusable GuiLib components and design tokens in `src/main/resources/assets/safedrift/ui/workspace.css`. The local 400 ms UI state refresh reads existing memory only; it does not poll Hypixel. Tracker tables use a compact continuous scroll surface with all matching rows. The former native workspace is retained only as a recovery fallback if GuiLib screen initialization throws. The CSS parser runs during verification.

## Third-party UI library
See `THIRD_PARTY_NOTICES.md`. GuiLib is included unmodified as a separately replaceable nested Fabric mod; linked using the public API, not copied into the SafeDrift source. A compatible unmodified or modified build of GuiLib may replace the nested JAR (or be installed independently as described in the notice). No restriction on modifying or reverse-engineering the library for debugging those modifications is imposed by SafeDrift.

## v0.1.6 design and deployment
The primary workspace uses an original 512px antialiased SafeDrift shield mark, smaller default frame, three locally saved size presets, short optional entry animations, compact status chip, local player skin head, and progression cards. Verified completion uses explicit catalog-scoped counts from the backend, never counts missing price rows as completion. No stats are simulated when the service is offline. The standalone server installer uses a dedicated user and systemd unit; deployment requires the operator to add a Cloudflare Tunnel route and pair their owner account. It does not change other applications.

## v0.1.7 review update
Both client and data service must be updated. Existing owner pairing and credentials persist.

- Standalone service now uses the existing SafeDrift tracker catalog-first accessory planner, manual chains, verified recipe paths, exact comparable BINs, highest family target and known recombination rules. Fish Affinity includes the live Heirloom. The selected profile is still retrieved directly, independent of the website.
- Pet purchase view matches highest permanent rarity per family, including Wisp grouping. This is purchase-only; Kat route and resale features remain deferred. The pet metadata seed stores verified texture hashes from public NEU item definitions (88 target variants at packaging time), not image files. Independent updates fill new targets and listing textures where available.
- Attributes use exact SkyShards internal product IDs joined to Bazaar order depth, and the verified Packmaster direct-only overlay. Fusion search and cumulative buy depth follow the website planner. Unknown stacks are not guessed.
- Native item model/skin rendering uses public catalog metadata, the installed server pack, and passively observed menu/inventory items. Resource-pack-only models are not downloaded by this mod. Unresolved icons use a neutral fallback; a missing resource is not a real item texture. Only validated Minecraft texture hashes can be sent to the built-in skin renderer.
- Compact ledger, rarity-framed item icons, action labels, separate cumulative prices and coins/MP, normal mode warnings, and automatic periodic refresh. New launcher icon uses a high-contrast SafeDrift tile.
- Same-schema compatibility: old services are visibly flagged for upgrade.

Test your actual profile against the website using the same snapshot and gross purchase settings; different market refresh times can change live prices.

## v0.1.8 review update
Update both the client and service. A denser ledger, aligned upgrade/price columns, compact summary strip and continuous scrolling replace the paginated card rows. Search, pricing, cumulative costs, rarity colors and item detail navigation remain intact. The backend now includes 325 data-verified native shard appearances (318 custom skin references and 7 native item models), extracted using exact short ID, Bazaar ID, display name, and NBT/lore identity from the NEU repository. The one NEU entry without a Bazaar ID is not guessed. Unknown or unmapped appearances still use the game resource pack or a neutral fallback. The mod passively learns exact matching Source/name/code appearances from manually opened Attribute Menu pages. No clicks, automatic menu navigation, or image files are shipped. Native item rendering is not verified until in-game review.

## v0.1.10 shopping window
- Open /safedriftqol; Accessories, Attributes and Pets have independent, always-visible selection checkboxes. Select verified routes and press **Add to checklist**. Search, sorting and scrolling preserve selections within the current tracker page. Click the row itself for detail.
- The checklist groups repeated identical purchase materials into quantities, with the exact target rarity or listing preserved where needed. Partial confirmed purchases reduce the remaining quantity; completed products animate out and the overlay closes when empty. Unknown prices remain unknown.
- Click **Purchase ↗** on a card or in the purchase guide to open the market; **Done** is a manual fallback and **×** removes a product. The title-bar close hides the window without deleting unfinished items. Use the sidebar Checklist to reopen it.
- The native overlay remains visible in the world, chat, inventory and market screens; use chat/inventory to interact. Drag its title bar; saved anchor, scale and minimized state survive a restart. It temporarily avoids container slots (may compact or hide if no safe space fits); no clicks are forwarded from the overlay to the underlying menu. While carrying a stack, overlay actions are disabled.
- Market navigation is one standard user-requested command: exact fresh listing /viewauction, stale/general /ahs, or /bz. Never automates server slot clicks, confirmation, bidding or purchase.
- Automatic detection is passive: exact successful Bazaar system receipt or matching Auction House receipt plus local inventory identity/rarity gain. Partial quantities are tracked. Unknown or ambiguous receipts are intentionally not guessed; manually mark Done. Checklist contents stay session/profile scoped; only window preferences persist.
- Notifications can be configured in Settings, including sound, duration, corner and reduced motion; Notifications records recent alerts in the current session.
- **Client-only patch**: replace the existing JAR. Keep the v0.1.9 backend installed; no server restart, tunnel update or key re-entry needed.
- Headless native compilation and layout checks do not replace live Minecraft QA. Third-party mods are used at the player's risk; see https://support.hypixel.net/hc/en-us/articles/6472550754962-Hypixel-Allowed-Modifications.

## v0.1.11 — The Safehouse
- Rebrand without changing Fabric mod ID, owner identity, config key, or endpoint. Original Server Manager angular S artwork replaces the custom shield. Native navigation SVGs and restrained hover/selection motion; see design/MOTION.md.
- New progress cards: maximum MP is the catalog target estimate (not a claim of universal maximum), recalculated independently of market prices; recombs/enrichments left count eligible strongest currently owned family members. Zero-value optional cards are omitted; incomplete data stays unavailable. Enrichment is advisory, not automatically purchased.
- Attributes return a separately verified direct-only buy plan in the same response; switch instantly and persist the preference. Previously queued alternate routes must be removed before adding a conflicting route. Sort and filter preferences per tracker persist. Cumulative displayed values after sorting are sums of quoted routes, not a new shared-depth market scan.
- Rich item hover cards use existing known metadata only; unavailable pet abilities and attribute level effects are not invented.
- No custom cursor key; interact with overlay via chat/inventory/market screens. Prefill quantity only after a real left-click on a matching custom-amount Bazaar menu with a matching blank sign, no automation of submission or confirmation. Can disable the feature in settings. Hypixel does not explicitly guarantee such prefilling is allowed; use at own risk. Unsupported/ambiguous menus are left untouched.
- **Backend upgrade required for full functionality:** existing checkout: git pull --ff-only; cd data-service; sudo bash deploy/install.sh. Existing credentials, port, service name, tunnel and website unchanged.
- The web Server Manager is not deployed by this patch. Shared original icons and motion guidelines are versioned in this repository for reuse.
