#!/usr/bin/env bash
set -euo pipefail
# Run from the extracted data-service directory. All changes are confined to this service.
[[ $EUID -eq 0 ]] || { echo "Run with sudo: sudo bash deploy/install.sh"; exit 1; }
here="$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)"
version=0.1.11
unit=safedrift-mod.service
base=/opt/safedrift-mod
release="$base/releases/$version"
cfg=/etc/safedrift-mod/service.env
state=/var/lib/safedrift-mod
command -v python3 >/dev/null
command -v systemctl >/dev/null
command -v ss >/dev/null
python3 -c 'import sys; assert sys.version_info >= (3,11), "Python 3.11+ required"'
for f in service.py attributes.py fusion.py nbt_reader.py pet_foundation.py development.py catalog_plan.py ownership.py upgrade.py recipes.py accessory_constants.py family_metadata.py pet_planner.py item_icons.py pet-icons.json shard-icons.json; do
    [[ -f "$here/$f" ]] || { echo "Missing $f; extract the complete backend ZIP."; exit 1; }
done
if ss -H -ltn 'sport = :8791' | grep -q . && ! systemctl is-active --quiet "$unit"; then
    echo "Port 8791 is occupied by another process. No changes made."; exit 1
fi
if ! id safedrift-mod >/dev/null 2>&1; then
    useradd --system --user-group --home-dir "$state" --shell /usr/sbin/nologin safedrift-mod
fi
install -d -m 0755 -o root -g root "$base" "$base/releases"
install -d -m 0700 -o safedrift-mod -g safedrift-mod "$state"
install -d -m 0700 -o root -g root /etc/safedrift-mod
if [[ ! -f "$cfg" ]]; then
    umask 077
    python3 - "$cfg" "$state/development.key" <<'PY'
import os,secrets,sys
path,keyfile=sys.argv[1:]
fd=os.open(path,os.O_WRONLY|os.O_CREAT|os.O_EXCL,0o600)
with os.fdopen(fd,'w') as f:
    f.write('SAFEDRIFT_MOD_OWNER_TOKEN='+secrets.token_urlsafe(32)+'\n')
    f.write('SAFEDRIFT_MOD_DEVELOPMENT_KEY_FILE='+keyfile+'\n')
    f.write('SAFEDRIFT_MOD_HYPIXEL_KEY=\n')
PY
fi
chown root:root "$cfg"; chmod 0600 "$cfg"
# Avoid modifying a live same-version directory: stage all Python files before replacing.
stage="$(mktemp -d "$base/releases/.$version.XXXXXX")"
trap 'rm -rf -- "$stage"' EXIT
for f in service.py attributes.py fusion.py nbt_reader.py pet_foundation.py development.py catalog_plan.py ownership.py upgrade.py recipes.py accessory_constants.py family_metadata.py pet_planner.py item_icons.py pet-icons.json shard-icons.json; do
    install -m 0644 -o root -g root "$here/$f" "$stage/$f"
done
python3 - "$stage" <<'PY'
import pathlib,sys
for path in pathlib.Path(sys.argv[1]).glob('*.py'):
    compile(path.read_bytes(),str(path),'exec')
PY
chmod 0755 "$stage"
# Preserve previous release link, for recovery if service startup fails. Copy version
# installs to a unique release directory so the running interpreter is never overwritten.
destination="$base/releases/$version-$(date -u +%Y%m%dT%H%M%S)-$$"
mv "$stage" "$destination"
prior="$(readlink "$base/current" || true)"
ln -s "$destination" "$base/.current-$$"; mv -Tf "$base/.current-$$" "$base/current"
install -m 0644 -o root -g root "$here/deploy/safedrift-mod.service" "/etc/systemd/system/$unit"
systemctl daemon-reload
systemctl enable "$unit"
systemctl restart "$unit" || true
if ! python3 - <<'PY'
import json,time,urllib.request
for _ in range(20):
    try:
        with urllib.request.urlopen('http://127.0.0.1:8791/healthz',timeout=2) as r:
            data=json.load(r)
            if data.get('schema')==1 and data.get('status')=='ready':
                print(json.dumps(data,indent=2));break
    except Exception:pass
    time.sleep(1)
else:raise SystemExit(1)
PY
then
    echo "Service health check failed. Inspect: sudo journalctl -u $unit -n 50 --no-pager"
    if [[ -n "$prior" && -d "$prior" ]]; then
        ln -s "$prior" "$base/.rollback-$$"; mv -Tf "$base/.rollback-$$" "$base/current"
        systemctl restart "$unit" || true
        echo "Previous release restored."
    else
        systemctl stop "$unit" || true
    fi
    exit 1
fi
echo "Installed $unit (127.0.0.1:8791). Existing services, Cloudflare tunnel and firewall were not modified."
echo "Next: add the mod-api.safedrift.net Cloudflare published application to http://localhost:8791."
echo "Private pairing token: sudo bash deploy/show-owner-token.sh (do not share it)."
