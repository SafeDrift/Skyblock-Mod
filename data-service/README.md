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

## Deployment

Use the isolated Ubuntu installer in [deploy/INSTALL.md](deploy/INSTALL.md). v0.1.6 publishes readiness flags for individual catalogs/markets and sends explicitly scoped completion metrics. A new Cloudflare Tunnel route will forward the owner-approved hostname to loopback. It must be configured by the server operator; no DNS or tunnel mutation is performed. Independent metadata workers retry failures with bounded backoff.

## Owner development key rotation (separate from public tracking)

Developer keys are intended for development only. For a non-monetized personal
project or small friend group, register the separate application and use its
approved application key for the public profile route. Never use development
keys to supplement production or bypass limits.

The private development routes are disabled unless the server operator configures:
- `SAFEDRIFT_MOD_OWNER_TOKEN`: a unique randomly generated URL-safe secret of 32–128 characters; generate locally with Python's `secrets.token_urlsafe(32)`. Keep it in a protected service environment file. Enter it in the owner's Development tab once over the publisher's HTTPS service. Never include the real token in a distribution JAR, repository, logs or screenshots.
- `SAFEDRIFT_MOD_DEVELOPMENT_KEY_FILE`: an absolute path to a file outside the repository, in a directory owned by the service user with mode 0700. Existing credential files must be regular, service-user-owned and mode 0600. The service creates/replaces this file atomically with mode 0600 after a key is validated. Do not share it.

The service may start in isolated development mode without a registered public
app key; the public profile route then returns unavailable to everyone. It
never falls back to the owner development credential. Through a distinct
publisher-controlled HTTPS reverse proxy, publish only the following private
routes in addition to the existing public routes:
- GET /api/mod/v1/development/status
- POST /api/mod/v1/development/key (small JSON body)
- GET /api/mod/v1/development/profile (always the configured owner SafeDrift)

Require TLS, preserve the Authorization bearer header, enforce request size and
rate limits, and ensure neither request bodies nor authorization headers are
logged. The backend itself rejects all unauthenticated owner requests;
the Minecraft username alone is not authentication. Keep the service bound to
loopback and never expose its port directly. Pairing authenticates the owner using
the secret, not the display name. Do not expose these routes through Server
Manager. Verify all routes in an owner-only rehearsal before enabling them in a
shared build.

The server only validates a new key on submission and uses it on owner-requested
profile access (subject to local cache/cooldown). There is no continuous
upstream status polling. Confirmed 401/403 invalidates the key and prompts the
owner on the next failed owner profile request; rate limits and upstream outages
do not invalidate it. Validation always addresses the hard-coded owner, not a
caller-supplied profile or URL. Key material is never returned in any response.

### v0.1.7
The service returns icon metadata only (validated component model IDs/materials and public Minecraft texture hashes); no arbitrary remote image URLs. The pet seed is refreshed independently, and the official item catalog provides accessory model/skin metadata. The website's accessory calculator, recipes and family rules are brought into this service as data-only modules. Actual website and client snapshots are independent; identical data and gross modes are required to compare prices. The backend now identifies its version in health and profile responses. Upgrade via the existing installer; owner credentials and tunnel remain unchanged.

### v0.1.8
The exact shard code/product/name tuple selects a verified native icon (325 entries). This is appearance-only metadata; planner and market calculations are unchanged. Health includes shard_texture_count. To regenerate the seed for new Minecraft/SkyBlock versions, download the NEU repository archive and run tools/build_shard_icons.py from the repository with archive and output arguments. Review rejected or changed mappings before deploying. No image files are served.

### v0.1.9
Rows optionally carry a validated `shopping` array containing product ID, market, name, quantity, rarity, exact auction ID when available, gross estimated cost and appearance. Unverified routes have no purchase plan. Fusion plans use exact ingredient quantities and shared executable depth quotes. This is read-only data; no buying or inventory operations exist on the backend. Compatible with previous clients (optional fields). Install with the same isolated deployment script.

### v0.1.11
Adds optional direct_rows for attributes and catalog progression cards under the unchanged schema 1 API. Client requests do not introduce new upstream polling. Enrichments/recombs count currently owned strongest family members, not unowned future targets. Unknown maximum or ownership is withheld. Reinstall using the existing service checkout's deploy/install.sh; configuration, tokens, port and systemd unit remain unchanged.
