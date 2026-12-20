# SafeDrift Mod v0.1.11 — Ubuntu deployment

This standalone backend is separate from the existing Server Manager and SkyBlock website. It listens only on 127.0.0.1:8791. No firewall rule, existing reverse proxy, or tunnel configuration is changed by installation.

## 1. Install on your Ubuntu home server

Extract the backend bundle, enter its directory, and run:

    sudo bash deploy/install.sh

This creates a dedicated unprivileged system service called safedrift-mod.service, an isolated release directory under /opt/safedrift-mod, and private credential storage under /etc/safedrift-mod and /var/lib/safedrift-mod. The service starts automatically after boot. The installer checks port availability and preserves existing credentials during upgrades. A health check proves the HTTP listener is functioning, not that all upstream market catalogs have refreshed.

Inspect readiness:

    systemctl status safedrift-mod --no-pager
    curl -fsS http://127.0.0.1:8791/healthz
    sudo journalctl -u safedrift-mod -n 50 --no-pager

Catalogs refresh independently; Auction House data may remain unready until a coherent full scan succeeds. No API key is needed for public market data. The service is initially owner-only. Public profile lookups intentionally return 503 until an approved registered application key is configured.

## 2. Publish the Cloudflare Tunnel hostname

In the Cloudflare dashboard, go to Networking > Tunnels, select the existing tunnel on this same Ubuntu machine, choose Routes > Add route > Published application. (The dashboard may call this Public Hostname.)

- Hostname: mod-api.safedrift.net
- Service type: HTTP
- Origin: http://127.0.0.1:8791

Save this as a new route, without changing the existing websites. Cloudflare terminates public HTTPS. Do not open port 8791 on the firewall. If cloudflared runs in a separate container or another host, localhost in that container is not the backend; arrange a private route instead of exposing the port publicly. The installer intentionally does not change Cloudflare configuration or DNS.

Verify from your PC:

    curl -fsS https://mod-api.safedrift.net/healthz

A successful JSON response should show schema 1 and status ready. Confirm invalid routes return 404 and unauthenticated owner routes return 401. Set reasonable Cloudflare rate limits if available, and avoid request/Authorization-header/body logging on owner routes. Do not put this API behind an interactive Cloudflare Access login; owner routes require their own bearer token. Do not publish until you control the hostname and HTTPS serves this exact service.

## 3. Pair the owner client

On your home server, privately display the generated pairing token:

    sudo bash deploy/show-owner-token.sh

Copy it into the SafeDrift account's in-game Development tab (Pair owner service), not into chat or GitHub. Then enter a fresh Hypixel development key in Development and press Validate & save key. The server validates before replacing the previous key; both owner routes and the key store are private. You can refresh the selected profile once paired. On a confirmed expired or rejected development key, the mod prompts for a replacement. The token is not the Hypixel API key.

The mod has https://mod-api.safedrift.net/api/mod/v1/profile built in and contacts only that service when appropriate. Friends cannot use your development key.

## 4. Public tracking (later)

After obtaining an approved registered application key, set it privately:

    sudo bash deploy/set-public-app-key.sh

Use only the registered application key, never the temporary development key. This restarts the backend; test public profile lookups before sharing. No application credentials or owner tokens are stored in the downloadable mod or GitHub.

## 5. Upgrade / repair

Extract future backend bundles and rerun their install script. Existing owner pairing and keys persist. A replacement installation is staged and health-checked; the installer restores the previous release link if the new process fails health. If a fault only occurs after startup, inspect logs and manually select the prior release from /opt/safedrift-mod/releases before restarting. No player profiles are stored on disk.

References:
https://developers.cloudflare.com/tunnel/get-started/
https://developer.hypixel.net/policies/
