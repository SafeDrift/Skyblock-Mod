# SafeDrift Mod v0.1.1 — Native Workspace

## What this is
The first standalone SafeDrift Fabric client, not an embedded website. It uses the same dark-gray/cyan visual language as the existing Server Manager, while its own dedicated data service runs independently. The existing SkyBlock website and Server Manager were not changed. The service is designed around a versioned read-only JSON contract so a website can later share its data instead of duplicating expensive market scans. The new service is not yet deployed.

## Client review installation in Prism Launcher
- Target: Minecraft Java 26.3, Java 25, Fabric Loader 0.20.1, Fabric API 0.169.0+26.3.
- Edit the Prism instance > Mods > Add File > choose the supplied review JAR.
- Launch, join a multiplayer server, and type /safedriftqol in chat. This is a local Fabric client command; it does not send anything to the server. The previous Right Shift binding was removed.
- Overview, Accessories, Attributes, Pets and Settings are native screens. Search, missing/completed filtering, plan/name sort, row details, and optional local HUD are available. Owned native item stacks seen in inventory can be rendered with their actual resource-pack appearance; category icons are used when an exact stack is unavailable.
- Before deployment, the review JAR opens normally but shows connection/unavailable status rather than invented profile data.
- Once a public HTTPS mod data service is configured, Settings > paste the endpoint ending in /api/mod/v1/profile > Save & enable. On joining Hypixel or opening the workspace, the client uses the Minecraft session username and automatically shows the selected SkyBlock profile. No username search or profile picker.
- Local inventory observations are only an icon source and observed-item count, not complete ownership. Data comes from the Hypixel API. If Hypixel has not reported a selected profile or API settings hide data, treat it as unavailable. Profile switches can take a few minutes to propagate.
- Clicking a priced row opens route details. Where a verified listing UUID or a Bazaar search is present, click Open item. It sends only the user-requested market navigation command, with strict argument validation. It never buys/bids/clicks inventory or executes arbitrary commands. Auction listings may sell or change before opening; Bazaar access depends on game rules.

## Independent owner data service
See data-service/README.md. The service uses a separately registered Hypixel API application, public item and market data, and bounded community metadata. It uses no existing tracker installation, private Server Manager API, or website endpoint. No credentials are included in any deliverable. The old website continues running as it did before.

## Share with friends
The supplied review JAR lacks a service endpoint because a new service has not yet been deployed. Once published, the owner configures a single friend-ready JAR:

    python configure_share.py SafeDrift-Mod-0.1.1-mc26.3.jar https://YOUR-PUBLIC-MOD-SERVICE/api/mod/v1/profile SafeDrift-Mod-0.1.1-friends.jar

Replace the placeholder with the actual approved HTTPS endpoint. Distribute only the resulting JAR and version requirements. Fresh installs automatically sync on joining Hypixel; no API keys, endpoint entry, username or profile selection. Existing local safedrift.json settings take priority. Settings can disable sync; only the Minecraft username is transmitted to the configured service. Public data is not authentication; do not introduce private account/administrator features into the public API. Hypixel API rules prohibit sharing or embedding API keys, require app registration, and prohibit continuous profile stats polling. The client loads on join or UI open subject to cache and manual refresh, not periodic polling.

## Build details
Gradle wrapper (pinned Gradle 9.8.2 distribution) and pinned Fabric build source included. Windows: gradlew.bat build; Linux: ./gradlew build. Java 25 required. Optional resource preconfiguration can use the configure_share.py helper after compilation.
The review JAR was compiled directly with Java 25 against the SHA-1-verified official 26.3 client and official dependency JARs, Fabric Loader 0.20.1 and Fabric API 0.169.0+26.3. Gradle's Java proxy failed to resolve the Loom plugin here, so direct compilation and packaging were used (26.3 is unobfuscated). No original Minecraft/Fabric code or artwork is distributed inside the JAR. Compile and metadata checks passed; actual game launch and live end-to-end API are still pending.

## v0.1 scope and honest limitations
- Accessory plan uses observed exact accessory power lore, community family metadata, clean BIN data and conservative recombobulator estimates. New/ambiguous progression families, crafting routes, enrichments, max MP and exact family completeness need more work. The portfolio's previous tracker is mature and remains the reference, not a dependency.
- Attributes reuse the previously developed verified progression thresholds and bounded fusion calculation modules as independent pure code. A failed metadata validation falls back to direct-buy matched shards, or explicit unavailable.
- Pets use current community target-rarity metadata and exact plain BINs, with lower rarity owned displayed; Kat route planning, full special pet coverage and unowned custom heads are deferred until after live checks.
- Native item icons are exact observed stacks only; not every missing accessory/pet can be rendered from local inventory. Other rows use native category placeholders rather than fabricated exact assets.
- No full HUD drag editor, animation system, private management access or niche gameplay utilities yet. HUD position/toggle controls exist. Native screen needs user testing at different GUI scales and with other installed mods.
- Dedicated service uses initial in-memory caches; full catalog/market production hardening, independent live metadata verification, load testing, monotonic catalog change guards and website integration are next. No service deployment, reverse proxy change or website migration was performed.

## GitHub development
This repository is the version-controlled source for the standalone SafeDrift Mod. The pinned Minecraft, Loader, Fabric API and mod versions live in `gradle.properties`. Update these deliberately when porting to a new Minecraft release; build and test before sharing.
- Clone with `git clone https://github.com/SafeDrift/Skyblock-Mod.git`.
- Build with the included Gradle wrapper and Java 25. Output JARs are placed in `build/libs/`; use the mod JAR, not the sources JAR.
- Run backend unit tests with `python -m unittest discover -s tests -v`.
- The Build and test GitHub Actions workflow is intended to produce a review JAR artifact for pushes and pull requests. A passing CI build is not a substitute for launching the mod in Prism and testing live SkyBlock data.
- Keep credentials and local service configuration out of Git; share a release JAR only after in-game and service verification.
