"""Data-only item appearance metadata. No image URLs except validated Minecraft skin payloads."""
import json,base64,re
from urllib.parse import urlsplit
from pet_foundation import TIERS,ident
MODEL=re.compile(r'(?:minecraft|hypixel_skyblock):[a-z0-9_./-]{1,160}\Z')
MATERIAL=re.compile(r'[A-Z0-9_]{1,100}\Z')
B64=re.compile(r'[A-Za-z0-9+/=]{1,8192}\Z')
def skin(value,signature=None):
    if not isinstance(value,str) or not B64.fullmatch(value):return {}
    try:
        d=json.loads(base64.b64decode(value,validate=True))
        u=urlsplit(d['textures']['SKIN']['url'])
        if u.scheme not in ('http','https') or u.netloc!='textures.minecraft.net' or u.query or u.fragment or not re.fullmatch(r'/texture/[a-f0-9]{32,64}',u.path):return {}
        return {'texture':u.path.rsplit('/',1)[1]}
    except (ValueError,KeyError,TypeError,AttributeError):return {}
def item(meta):
    if not isinstance(meta,dict):return {}
    out={}
    m=meta.get('material');model=meta.get('item_model')
    if isinstance(m,str) and MATERIAL.fullmatch(m):out['material']=m
    if isinstance(model,str) and MODEL.fullmatch(model) and '..' not in model:out['model']=model
    sk=meta.get('skin')
    if isinstance(sk,dict):out.update(skin(sk.get('value'),sk.get('signature')))
    return out
def pet_definition(raw,t,tier):
    if not ident(t) or tier not in TIERS or raw.get('internalname')!=f'{t};{TIERS.index(tier)}':return {}
    nbt=raw.get('nbttag','')
    if not isinstance(nbt,str) or len(nbt)>100000:return {}
    try:
        matches=re.findall(r'\bpetInfo\s*:\s*("(?:[^"\\]|\\.)*")',nbt)
        if len(matches)!=1:return {}
        p=json.loads(json.loads(matches[0]))
        if p.get('type')!=t or p.get('tier')!=tier:return {}
        value=re.findall(r'\bValue\s*:\s*"([A-Za-z0-9+/=]+)"',nbt)
        sig=re.findall(r'\bSignature\s*:\s*"([A-Za-z0-9+/=]+)"',nbt)
        m=re.search(r'\bItemModel\s*:\s*"([^"]+)"',nbt)
        out=item({'material':'SKULL_ITEM','item_model':m[1] if m else '', 'skin':{'value':value[0] if len(value)==1 else None,'signature':sig[0] if len(sig)==1 else None}})
        return out if out.get('texture') or out.get('model') not in (None,'minecraft:player_head') else {}
    except (ValueError,TypeError,AttributeError):return {}
def auction(raw):
    tag=raw.get('tag',{})
    sk=tag.get('SkullOwner',{})
    if not isinstance(sk,dict):return {}
    ts=sk.get('Properties',{}).get('textures',[])
    if isinstance(ts,list) and len(ts)==1 and isinstance(ts[0],dict):
        return item({'material':'SKULL_ITEM','skin':{'value':ts[0].get('Value'),'signature':ts[0].get('Signature')}})
    return {}
