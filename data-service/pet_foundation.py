"""Data-only pet progression. Catalog and score results are provisional."""
import math,re,bisect
TIERS=('COMMON','UNCOMMON','RARE','EPIC','LEGENDARY','MYTHIC','SPECIAL','VERY_SPECIAL')
ID=re.compile(r'[A-Z0-9_]{1,100}\Z')
def ident(v):return isinstance(v,str) and bool(ID.fullmatch(v))
def number(v):return type(v) in (int,float) and math.isfinite(v) and 0<=v<=1e18

def clean_pet(p):
    if not isinstance(p,dict) or not ident(p.get('type')) or p.get('tier') not in TIERS or not number(p.get('exp')):return None
    out={k:p[k] for k in ('type','tier','exp')}
    for k in ('heldItem','skin'):
        if k in p:out[k]=p[k] if ident(p[k]) else None
    if type(p.get('active')) is bool:out['active']=p['active']
    if type(p.get('candyUsed')) is int and 0<=p['candyUsed']<=100:out['candyUsed']=p['candyUsed']
    return out

def extract(member):
    pd=member.get('pets_data');pd=pd if isinstance(pd,dict) else {}
    source='pets_data.pets' if 'pets' in pd else 'pets' if 'pets' in member else None
    raw=pd.get('pets') if source=='pets_data.pets' else member.get('pets')
    pets=None; invalid=0
    if isinstance(raw,list) and len(raw)<=2000:
        cleaned=[clean_pet(p) for p in raw];invalid=sum(p is None for p in cleaned);pets=[p for p in cleaned if p is not None]
    def fields(obj):return {k:type(v).__name__ for k,v in obj.items() if isinstance(k,str) and re.fullmatch(r'[A-Za-z_][A-Za-z0-9_]{0,60}',k)} if isinstance(obj,dict) else {}
    return {'source':source,'pets':pets,'invalid_records':invalid,'pets_data_fields':fields(pd),'related_fields':{k: type(v).__name__ for k,v in member.items() if isinstance(k,str) and re.fullmatch(r'[a-zA-Z_]{1,60}',k) and any(x in k.lower() for x in ('pet','kat','taming','rift'))},'reported_score':next((v for v in (pd.get('pet_score'),member.get('pet_score')) if type(v) is int and 0<=v<=10000),None)}

def xp_progress(p,meta):
    """Use cumulative pet XP, not skill XP or XP gain multipliers."""
    try:
        levels=meta['pet_levels'];offset=meta['pet_rarity_offset'][p['tier']];custom=meta.get('custom_pet_leveling',{}).get(p['type'],{})
        if not isinstance(custom,dict):return None
        if set(custom)-{'type','pet_levels','max_level','pet_rarity_offset','rarity_offset','xp_multiplier'}:return None
        mode=custom.get('type',0)
        if mode==1:levels=levels+custom['pet_levels']
        elif mode==2:levels=custom['pet_levels']
        elif mode!=0 or 'pet_levels' in custom:return None
        if 'rarity_offset' in custom:offset=custom['rarity_offset'][p['tier']]
        if 'pet_rarity_offset' in custom:
            off=custom['pet_rarity_offset'];offset=off[p['tier']] if isinstance(off,dict) else off
        cap=custom.get('max_level',100)
        if p['type'] in {'GOLDEN_DRAGON','JADE_DRAGON','ROSE_DRAGON'} and cap!=200:return None
        if type(offset) is not int or offset<0 or type(cap) is not int or not 1<=cap<=200:return None
        req=levels[offset:offset+cap-1]
        if len(req)!=cap-1 or any(not number(x) or x<=0 for x in req):return None
        total=[0]
        for n in req:total.append(total[-1]+n)
        xp=p['exp'];level=bisect.bisect_right(total,xp)
        return {'level':level,'max_level':cap,'max_xp':total[-1],'xp_to_max':max(0,total[-1]-xp),'xp_to_next':0 if level==cap else total[level]-xp}
    except (KeyError,TypeError,ValueError,IndexError):return None

def catalog_from_items(items):
    out={}
    for row in items:
        if ident(row.get('type')) and row.get('tier') in TIERS:
            out.setdefault(row['type'],set()).add(row['tier'])
    return {k:sorted(v,key=TIERS.index) for k,v in sorted(out.items())}

def summarize(profile,meta,catalog):
    pets=profile.get('pets')
    if pets is None:return {'available':False}
    groups={}
    for p in pets:groups.setdefault(p['type'],[]).append(p)
    rows=[];score=0;unknown=[];boosted=0
    for k,ps in sorted(groups.items()):
        best=max(ps,key=lambda p:(TIERS.index(p['tier']),p['exp']))
        prog=xp_progress(best,meta);tiers=catalog.get(k,[]);target=tiers[-1] if tiers else None
        boost=any(p.get('heldItem')=='PET_ITEM_TIER_BOOST' for p in ps);boosted+=sum(p.get('heldItem')=='PET_ITEM_TIER_BOOST' for p in ps)
        if not tiers:unknown.append(k)
        if best['tier'] in TIERS[:6]:score+=TIERS.index(best['tier'])+1+int(bool(prog and prog['level']==prog['max_level']))
        rows.append({'type':k,'reported_tier':best['tier'],'catalog_target_candidate':target,'xp':best['exp'],'progress':prog,'copies':len(ps),'tier_boost_present':boost,'target_met_candidate':None if boost or not target else TIERS.index(best['tier'])>=TIERS.index(target)})
    return {'available':True,'pet_records':len(pets),'unique_api_types':len(groups),'invalid_records':profile['invalid_records'],'tier_boost_records':boosted,'catalog_types':len(catalog),'unmapped_types':unknown,'score_estimate_unadjusted':score,'score_caveat':'Reported rarity only; special species, Tier Boost and missing records require validation. Not authoritative in-game score.','rows':rows}
