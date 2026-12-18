#!/usr/bin/env bash
set -euo pipefail
[[ $EUID -eq 0 ]] || { echo "Run with sudo."; exit 1; }
echo "Use only the approved registered Hypixel application key, never a development key."
read -r -s -p "Registered application key: " key; echo
[[ "$key" =~ ^[A-Za-z0-9_-]{16,128}$ ]] || { echo "Invalid key format."; exit 1; }
# Pass the key via stdin, not command arguments or shell history.
printf '%s\n' "$key" | python3 -c '
import os,sys,tempfile
p="/etc/safedrift-mod/service.env"
value=sys.stdin.readline().strip()
data=open(p).read().splitlines()
data=[l for l in data if not l.startswith("SAFEDRIFT_MOD_HYPIXEL_KEY=")]
data.append("SAFEDRIFT_MOD_HYPIXEL_KEY="+value)
fd,tmp=tempfile.mkstemp(dir=os.path.dirname(p),prefix=".service-")
try:
    with os.fdopen(fd,"w") as out:out.write("\n".join(data)+"\n")
    os.chmod(tmp,0o600);os.replace(tmp,p)
finally:
    if os.path.exists(tmp):os.unlink(tmp)
'
unset key
systemctl restart safedrift-mod.service
echo "Registered application configuration updated. Verify the public profile route before sharing."
