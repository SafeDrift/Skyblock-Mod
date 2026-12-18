# Dedicated SafeDrift Mod data service (owner only)

Python 3.11+ standard library; no dependency on Server Manager or original SkyBlock tracker. The data contract /api/mod/v1/profile?player=USERNAME serves sanitized progression and recommendation rows for the one selected profile. It is not a raw Hypixel proxy or identity-authentication service. A separate registered Hypixel API application is required for this independent project; use developer dashboard policy and register/obtain approval before public sharing. Never embed the key in the mod or ask friends to enter keys.

Run for a local owner-only rehearsal:
1. Copy this directory to a new project location, isolated from existing tracker files.
2. Set SAFEDRIFT_MOD_HYPIXEL_KEY in a protected environment file readable only by the service account. Do not paste it into source, binaries, issue logs or chat.
3. python3 service.py
4. The service listens on 127.0.0.1:8791 only. Test GET /healthz and GET /api/mod/v1/profile?player=YOUR_USERNAME with your own public profile. First lookup can return profile data before market data is available; background metadata/public market snapshots are separate.
5. Verify selected profile, API settings, catalog counts, exact BIN and price freshness, all planner sections and manual item links against the game before sharing. Test disabled API settings, unavailable catalog, expired/empty listings, rate limits and profile switches.
6. Only after rehearsal, configure a distinct public HTTPS hostname/path reverse-proxying the two exact GET routes to the local service. Do not expose port 8791 directly or route to the private Manager. Enforce connection/rate limits, max response size, sensible timeouts, and appropriate query-log retention. No daemon install or reverse proxy change is included.
7. Set SAFEDRIFT_TRACKER_ENDPOINT as the public GitHub Actions repository variable or make the configured distribution JAR per the top-level README. Players do not configure an endpoint. If the website later consumes this API, keep both clients independent and avoid duplicate data collection.

The service caches bounded public profile summaries for three minutes, limits six uncached lookups per minute globally, prevents duplicate concurrent lookups for a username and backs off after upstream auth/rate errors. No player data persistence or profile history, raw NBT, UUIDs, wallet, API key or game token is returned. Profile fetch is triggered by a user joining/opening the mod; no periodic stats polling. Public unauthenticated item/market metadata refresh uses background intervals (catalog hourly, Bazaar five minutes, Auction House 15 minutes), with stale prices withheld. Auction pages must match a coherent timestamp/page count. The initial implementation is conservative and may withhold a snapshot or section instead of presenting incomplete numbers.

Metadata sources: official Hypixel public API resources/skyblock/items, skyblock/bazaar, skyblock/auctions, skyblock/profiles; official Mojang username service; NEU community parents/pets/petnums and SkyShards data files. Remote data are parsed as data only, never executed. Directly copied pure progression/fusion/pet XP modules come from the owner's prior tracker project. Data snapshots and credentials are intentionally not bundled. New metadata must be checked against game behavior; this version does not promise complete catalog coverage. The service is not production hardened yet; measure profile planner latency and fair access before a wider release.

Policy and reference:
https://developer.hypixel.net/policies/
https://api.hypixel.net/
https://github.com/NotEnoughUpdates/NotEnoughUpdates-REPO
https://github.com/Campionnn/SkyShards
