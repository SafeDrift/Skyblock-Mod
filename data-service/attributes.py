"""Attribute progression foundation; no network or service dependencies."""
from bisect import bisect_right
import re

THRESHOLDS = {
    'COMMON': (0,1,4,9,15,22,30,40,54,72,96),
    'UNCOMMON': (0,1,3,6,10,15,21,28,36,48,64),
    'RARE': (0,1,3,6,9,13,17,22,28,36,48),
    'EPIC': (0,1,2,4,6,9,12,16,20,25,32),
    'LEGENDARY': (0,1,2,3,5,7,9,12,15,19,24),
}
ID = re.compile(r'[A-Za-z0-9_:-]{1,100}\Z')
CODE = re.compile(r'[CUREL][0-9]{1,4}\Z')

def count(v):
    return type(v) is int and 0 <= v <= 10**9

def valid_id(v):
    return isinstance(v,str) and bool(ID.fullmatch(v))

def progression(rarity, syphoned, held):
    t = THRESHOLDS[rarity.upper()]
    if syphoned is not None and not count(syphoned): raise ValueError('Invalid syphon count')
    if held is not None and not count(held): raise ValueError('Invalid held count')
    level = bisect_right(t,syphoned)-1 if syphoned is not None else None
    missing = max(0,t[-1]-syphoned) if syphoned is not None else None
    return dict(level=level, syphoned=syphoned, held=held, target=t[-1],
                to_next=(t[level+1]-syphoned if level<10 else 0) if level is not None else None,
                to_max=missing, additional=max(0,missing-held) if missing is not None and held is not None else None)

def catalog(properties, descriptions, items):
    """Join by short code; exact, unique official product match only."""
    if not isinstance(properties,dict) or not isinstance(descriptions,dict): raise ValueError('Invalid metadata')
    by_name={}
    official={i['id']:i for i in items if isinstance(i,dict) and valid_id(i.get('id'))}
    for i in official.values():
        name=i.get('name')
        if isinstance(name,str): by_name.setdefault(name.casefold(),[]).append(i['id'])
    rows=[]; issues=[]
    for code,p in sorted(properties.items()):
        d=descriptions.get(code)
        if not CODE.fullmatch(code) or not isinstance(p,dict) or not isinstance(d,dict):
            issues.append(str(code)); continue
        aid=d.get('id'); name=p.get('name'); title=d.get('title'); rarity=str(p.get('rarity','')).upper()
        if not valid_id(aid) or not isinstance(name,str) or not isinstance(title,str) or rarity not in THRESHOLDS:
            issues.append(code);continue
        name=name if name.lower().endswith(' shard') else name+' Shard'
        candidates=by_name.get(name.casefold(),[])
        explicit=p.get('internal_id')
        pid=explicit if isinstance(explicit,str) and explicit in official else candidates[0] if len(candidates)==1 else None
        # Do not infer product IDs from spelling alone.
        rows.append(dict(code=code,attribute_id=aid,name=name,title=title,rarity=rarity,product_id=pid))
    return rows,issues

def normalize(raw, rows, kind):
    """Missing/invalid source is unknown. Unknown IDs are retained for review."""
    if raw is None:return None,[]
    if kind=='stacks':
        if not isinstance(raw,dict) or any(not valid_id(k) or not count(v) for k,v in raw.items()):return None,['invalid stacks schema']
        pairs=list(raw.items())
    elif kind=='held':
        if not isinstance(raw,list):return None,['invalid Hunting Box schema']
        pairs=[]
        for entry in raw:
            if not isinstance(entry,dict) or not valid_id(entry.get('type')) or not count(entry.get('amount_owned')):
                return None,['invalid Hunting Box entry']
            pairs.append((entry['type'],entry['amount_owned']))
    else:raise ValueError('Unknown source')
    aliases={}
    for r in rows:
        # Attribute IDs are used for stacks; held storage may use code or official item ID.
        keys=[r['attribute_id']] if kind=='stacks' else [r['code'],r['attribute_id'],r['product_id']]
        for k in keys:
            if k:aliases.setdefault(k.casefold(),set()).add(r['code'])
    result={}; unknown=[]; duplicates=set()
    for k,v in pairs:
        codes=aliases.get(k.casefold(),set())
        if len(codes)!=1:unknown.append(k);continue
        code=next(iter(codes))
        if code in result:duplicates.add(code)
        result[code]=v
    if duplicates:return None,unknown+['duplicate mapping: '+x for x in sorted(duplicates)]
    return result,unknown

def plan(rows, stacks, held):
    sy,unknown_sy=normalize(stacks,rows,'stacks'); ho,unknown_ho=normalize(held,rows,'held')
    # If any IDs are unrecognized, absent entries cannot safely be interpreted as zero.
    def lookup(values,unknown,code):
        return None if values is None else values.get(code,None if unknown else 0)
    out=[dict(r,**progression(r['rarity'],lookup(sy,unknown_sy,r['code']),lookup(ho,unknown_ho,r['code']))) for r in rows]
    known=all(r['level'] is not None for r in out) and bool(out)
    return dict(rows=out,unknown_stack_ids=unknown_sy,unknown_held_ids=unknown_ho,
                summary=dict(catalog=len(out),unlocked=sum(r['level']>0 for r in out) if known else None,
                    maxed=sum(r['level']==10 for r in out) if known else None,
                    total_levels=sum(r['level'] for r in out) if known else None,
                    syphoned=sum(min(r['syphoned'],r['target']) for r in out) if known else None,
                    target=sum(r['target'] for r in out),additional=sum(r['additional'] for r in out) if out and all(r['additional'] is not None for r in out) else None))


def partial_plan(rows,stacks,held):
    full=plan(rows,stacks,held)
    if not full['unknown_stack_ids']:return full
    sy,unknown=normalize(stacks,rows,'stacks')
    if sy is None:raise ValueError('Ambiguous attribute mappings')
    subset=[r for r in rows if r['code'] in sy]
    clean={r['attribute_id']:sy[r['code']] for r in subset}
    result=plan(subset,clean,None)
    result['unknown_stack_ids']=unknown
    result['summary']['partial']=True
    result['summary']['full_catalog']=len(rows)
    if not subset:raise ValueError('No verified attribute stacks')
    return result
