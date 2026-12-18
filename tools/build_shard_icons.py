#!/usr/bin/env python3
"""Create data-only native skin references from a downloaded NEU metadata archive.
Requires exact catalog/definition identity, display name and shard code in lore.
No textures or third-party game artwork are bundled.
"""
import json, re, sys, tarfile
from pathlib import Path
sys.path.insert(0, str(Path(__file__).resolve().parents[1]/'data-service'))
import item_icons

def extract(archive):
    with tarfile.open(archive) as tar:
        root=tar.getmembers()[0].name.rstrip('/')
        def read(path):
            return json.load(tar.extractfile(root+'/'+path))
        rows=read('constants/attribute_shards.json')['attributes']
        out=[]; rejected=[]
        for r in rows:
            code,pid,name,internal=(r[k] for k in ('shardId','bazaarName','displayName','internalName'))
            try:
                if not re.fullmatch(r'[CUREL][0-9]{1,4}',code) or not re.fullmatch(r'SHARD_[A-Z0-9_]+',pid) or not re.fullmatch(r'ATTRIBUTE_SHARD_[A-Z0-9_]+;1',internal):raise ValueError('invalid identity')
                data=read('items/'+internal+'.json')
                if data['internalname']!=internal or re.sub('§.','',data['displayname'])!=name+' Shard':raise ValueError('name or item mismatch')
                lore=' '.join(re.sub('§.','',x) for x in data['lore'])
                if not re.search(r'\(ID '+re.escape(code)+r'\)',lore):raise ValueError('missing matching code in lore')
                nbt=data['nbttag']
                if not re.search(r'\bid\s*:\s*"'+re.escape(internal)+r'"',nbt):raise ValueError('missing exact NBT identity')
                values=re.findall(r'\bValue\s*:\s*"([A-Za-z0-9+/=]+)"',nbt)
                model=re.findall(r'\bItemModel\s*:\s*"([^"]+)"',nbt)
                if len(model)!=1 or not item_icons.MODEL.fullmatch(model[0]):raise ValueError('missing exact item model')
                if len(values)==1:
                    icon=item_icons.skin(values[0])
                    if not icon:raise ValueError('invalid texture')
                    icon.update(material='SKULL_ITEM',model=model[0])
                elif not values and model[0] in {'minecraft:sea_lantern','minecraft:diamond_block','minecraft:sunflower','minecraft:packed_ice','minecraft:wither_skeleton_skull','minecraft:obsidian','minecraft:zombie_head'}:
                    icon=dict(material=model[0].split(':')[1].upper(),model=model[0])
                else:raise ValueError('unsupported native model')
                out.append(dict(code=code,product_id=pid,name=name+' Shard',icon=icon))
            except (KeyError, ValueError, TypeError) as exc:rejected.append((code, pid, str(exc)))
        if len({r['code'] for r in out})!=len(out) or len({r['product_id'] for r in out})!=len(out):raise ValueError('duplicate shard identity')
        return out,rejected

if __name__=='__main__':
    records,rejected=extract(sys.argv[1])
    Path(sys.argv[2]).write_text(json.dumps(sorted(records,key=lambda r:r['code']),indent=2)+'\n')
    print(f'{len(records)} verified skin references, {len(rejected)} excluded:',rejected)
