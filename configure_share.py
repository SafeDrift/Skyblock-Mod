#!/usr/bin/env python3
"""Embed only the approved public mod-service URL into a new shareable JAR."""
import argparse, zipfile,json
from pathlib import Path
from urllib.parse import urlsplit
def main():
    p=argparse.ArgumentParser();p.add_argument('jar',type=Path);p.add_argument('endpoint');p.add_argument('output',type=Path);a=p.parse_args()
    u=urlsplit(a.endpoint)
    if (u.scheme!='https' or not u.hostname or u.username or u.password or u.fragment or u.query or not u.path.endswith('/api/mod/v1/profile') or any(ord(c)<33 for c in a.endpoint)):
        p.error('Use public HTTPS URL ending in /api/mod/v1/profile (no credentials, query or fragment).')
    if a.output.exists():p.error('Choose a new output JAR filename.')
    with zipfile.ZipFile(a.jar) as src:
        if json.loads(src.read('fabric.mod.json')).get('id')!='safedrift':p.error('Input is not SafeDrift mod.')
        with zipfile.ZipFile(a.output,'x',compression=zipfile.ZIP_DEFLATED) as dst:
            for info in src.infolist():
                if info.filename!='safedrift-default-endpoint.txt':dst.writestr(info,src.read(info))
            dst.writestr('safedrift-default-endpoint.txt',a.endpoint+'\n')
    print('Created',a.output,'— installations sync automatically on joining Hypixel unless intentionally paused. No API keys included.')
if __name__=='__main__':main()
