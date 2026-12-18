#!/usr/bin/env bash
set -euo pipefail
[[ $EUID -eq 0 ]] || { echo "Run with sudo."; exit 1; }
# Prints only the pairing token to the operator's own local terminal.
awk -F= '$1=="SAFEDRIFT_MOD_OWNER_TOKEN"{print substr($0,index($0,"=")+1);found=1} END{if(!found)exit 1}' /etc/safedrift-mod/service.env
