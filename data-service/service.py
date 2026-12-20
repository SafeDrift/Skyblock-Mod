"""Independent SafeDrift Mod data service — public progression only, no existing tracker dependency."""
import os, time, re, json, threading, urllib.request, urllib.error, math
from collections import OrderedDict,deque
from concurrent.futures import ThreadPoolExecutor
from http.server import BaseHTTPRequestHandler,ThreadingHTTPServer
from urllib.parse import urlsplit,parse_qs
from decimal import Decimal
from pathlib import Path
from nbt_reader import decode
import attributes,fusion,pet_foundation,catalog_plan,item_icons
from accessory_constants import POWER,NEXT
from pet_planner import family
from development import DevelopmentStore, DevelopmentError, KeyRejected, OWNER_NAME

API='https://api.hypixel.net/v2'
NEU='https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/constants/'
SHARDS='https://raw.githubusercontent.com/Campionnn/SkyShards/master/'
TIERS=pet_foundation.TIERS
KEY=os.environ.get('SAFEDRIFT_MOD_HYPIXEL_KEY','').strip()
DEV=DevelopmentStore(os.environ.get('SAFEDRIFT_MOD_OWNER_TOKEN','').strip(),os.environ.get('SAFEDRIFT_MOD_DEVELOPMENT_KEY_FILE','').strip())
LOCK=threading.RLock();CACHE=OrderedDict();ATTEMPTS=deque();INFLIGHT=set();BACKOFF=0
def seed_pet_icons():
    try:
        records=json.loads(Path(__file__).with_name('pet-icons.json').read_text())
        if not isinstance(records,list) or len(records)>500:return {}
        out={}
        for r in records:
            t=r['type'];tier=r['tier'];i=r['icon']
            if pet_foundation.ident(t) and tier in TIERS and re.fullmatch(r'[a-f0-9]{32,64}',i.get('texture','')):
                out[(t,tier)]={'material':'SKULL_ITEM','model':'minecraft:player_head','texture':i['texture']}
        return out
    except (OSError,ValueError,TypeError,KeyError,AttributeError):return {}
def seed_shard_icons():
    """Only data-verified native item models/skin hashes; require all three identities."""
    try:
        records=json.loads(Path(__file__).with_name('shard-icons.json').read_text())
        if not isinstance(records,list) or len(records)>500:return {}
        out={}
        for r in records:
            code,pid,name,icon=r['code'],r['product_id'],r['name'],r['icon']
            if not attributes.CODE.fullmatch(code) or not re.fullmatch(r'SHARD_[A-Z0-9_]+',pid) or not isinstance(name,str) or not name.endswith(' Shard'):continue
            model=icon.get('model','');mat=icon.get('material','');skin=icon.get('texture','')
            if not item_icons.MODEL.fullmatch(model) or not item_icons.MATERIAL.fullmatch(mat):continue
            if skin and not re.fullmatch(r'[a-f0-9]{32,64}',skin):continue
            if (not skin) and model!='minecraft:'+mat.lower():continue
            key=(code,pid,name)
            if key in out:return {}
            out[key]=dict(icon)
        return out
    except (OSError,ValueError,TypeError,KeyError,AttributeError):return {}
SHARD_ICONS=seed_shard_icons()
def shard_appearance(r,s):
    # Official appearance overrides the snapshot only if it actually contains usable art.
    official=item_icons.item(s['items'].get(r['product_id'],{}))
    if official.get('texture') or official.get('model') not in (None,'minecraft:player_head'):return official
    return SHARD_ICONS.get((r['code'],r['product_id'],r['name']),official)
STATE={'items':{},'parents':{},'pets':{},'xp':{},'shards':None,'offers':{},'pet_offers':{},'pet_icons':seed_pet_icons(),'pet_auction_icons':{},'materials':{},'skull_offers':{},'bazaar':{},'market_stamp':0,'bazaar_stamp':0,'catalog_stamp':0,'shards_stamp':0,'parents_stamp':0,'pets_stamp':0}
WAKE=threading.Event()
class NoRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self,*args,**kwargs):return None
HTTP=urllib.request.build_opener(NoRedirect())
def get(url,key=None,maxsize=32_000_000):
    # URLs are internal constants or validated identifiers only; no arbitrary proxy.
    r=urllib.request.Request(url,headers={'User-Agent':'SafeDrift-Mod/0.1','Accept':'application/json',**({'API-Key':key} if key else {})})
    with HTTP.open(r,timeout=25) as f:raw=f.read(maxsize+1)
    if len(raw)>maxsize:raise ValueError('oversized response')
    d=json.loads(raw)
    if not isinstance(d,dict):raise ValueError('unexpected response')
    if d.get('success') is False:raise ValueError('upstream unavailable')
    return d
def number(x):
    if isinstance(x,bool) or not isinstance(x,(int,float,Decimal)):return None
    try:
        v=float(x);return v if math.isfinite(v) and 0<=v<1e18 else None
    except (ValueError,OverflowError):return None
def text(x):return 'Unavailable' if x is None else f'{x:,.0f}' if isinstance(x,(int,float,Decimal)) else str(x)[:180]
def metric(k,v):return dict(label=k,value=text(v))
def completion(done,total,basis):
    if not isinstance(done,int) or not isinstance(total,int) or not 0<=done<=total<=10000 or not total:return None
    return dict(completed=done,total=total,basis=basis)
def section(note,metrics=(),rows=(),progress=None):
    result=dict(note=note[:240],metrics=list(metrics),rows=list(rows)[:1500])
    if progress is not None:result['completion']=progress
    return result
def purchase(i,name,market,quantity,rarity='',cost=None,auction=None,icon=None,code=None):
    if market not in ('auction','bazaar') or not isinstance(name,str) or not name.strip() or type(quantity) is not int or not 1<=quantity<=100000:return None
    return dict(id=i,name=name,market=market,quantity=quantity,rarity=rarity or '',cost=number(cost),auction_id=auction,icon=icon or {},attribute_code=code)
def row(i,name,rarity,action,progress='',cost=None,eff=None,cum=None,done=False,details=(),auction=None,bazaar=None,icon=None,attribute_code=None,shopping=()):
    return dict(id=i,name=name,rarity=rarity or '',action=action,progress=progress,cost=number(cost),efficiency=number(eff),cumulative=number(cum),complete=bool(done),details=[str(x)[:240] for x in details][:100],auction_id=auction,bazaar_search=bazaar,icon=icon or {},attribute_code=attribute_code,shopping=list(shopping) if len(shopping)<=100 else [])
def selected(response,uid):
    p=[x for x in response.get('profiles') or [] if x.get('selected') is True and uid in x.get('members',{})]
    if len(p)!=1:raise ValueError('selected profile unconfirmed')
    return p[0],p[0]['members'][uid]
def itemdata(raw):
    tag=raw.get('tag',{});a=tag.get('ExtraAttributes',{});disp=tag.get('display',{})
    lore=re.sub(r'§.','','\n'.join(disp.get('Lore',[])));m=re.search(r'Accessory Power:\s*\+?([\d,]+)',lore,re.I)
    rarity=re.search(r'(?m)^\s*(COMMON|UNCOMMON|RARE|EPIC|LEGENDARY|MYTHIC|DIVINE|SPECIAL|VERY SPECIAL)\s+(?:DUNGEON )?ACCESSORY\s*$',lore)
    return a, re.sub(r'§.','',disp.get('Name',a.get('id','Unknown'))),int(m[1].replace(',','')) if m else None,rarity[1] if rarity else None
def owned(member):
    bag=member.get('inventory',{}).get('bag_contents',{}).get('talisman_bag')
    if not isinstance(bag,dict) or not bag.get('data'):return None
    out={}
    for raw in decode(bag)['i']:
        a,name,mp,r=itemdata(raw);i=a.get('id')
        if not i:continue
        if i not in out or (mp or 0)>(out[i]['mp'] or 0):out[i]=dict(name=name,mp=mp,rarity=r,recomb=bool(a.get('rarity_upgrades')),enrichment=a.get('talisman_enrichment'))
    return out
def families(ids,parents):
    groups={i:{i} for i in ids}
    for k,vs in parents.items():
        if not isinstance(vs,list) or k not in ids:continue
        linked={k,*[v for v in vs if isinstance(v,str) and v in ids]}
        full=set().union(*(groups[v] for v in linked))
        for v in full:groups[v]=full
    return {tuple(sorted(g)) for g in groups.values()}
def accessory_progress(groups,cat,own,complete):
    """Catalog maximum follows the website goals; remaining actions count currently
    owned strongest family members only, independently of live prices."""
    maximum=0; unknown=False; ownership_unknown=False; recombs=0; enrichments=0; tags={}
    for g in groups:
        i=g['target']; x=cat[i]; t=catalog_plan.PROGRESS.get(i,(catalog_plan.tier(x),))[0]
        final=catalog_plan.NEXT.get(t,t) if catalog_plan.allowed(x) else t
        ap=catalog_plan.ap_for(i,final)
        if ap is None:unknown=True
        maximum+=max(g['current'],ap or 0)
        members=[k for k in g['group'] if k in own]
        if not members:continue
        key=max(members,key=lambda k:(own[k]['mp'] or 0,k==i))
        r=own[key]; actual=(r.get('rarity') or '').replace(' ','_')
        flags=[]
        if actual not in (*catalog_plan.POWER,'DIVINE','SPECIAL','VERY_SPECIAL'):ownership_unknown=True
        if not r['recomb'] and actual in catalog_plan.NEXT and catalog_plan.allowed(cat[key]):
            recombs+=1;flags.append('Needs recombobulation')
        if actual in ('LEGENDARY','MYTHIC','DIVINE') and not r.get('enrichment'):
            enrichments+=1;flags.append('Needs enrichment')
        if r.get('enrichment'):flags.append('Enriched')
        if r['recomb']:flags.append('Recombined')
        tags[key]=flags
    return (maximum if complete and not unknown else None,recombs if complete and not ownership_unknown else None,enrichments if complete and not ownership_unknown else None,tags)

def accessory_plan(own,s):
    if own is None:return section('Accessory bag unavailable. Enable Inventory API in SkyBlock.')
    cat={k:v for k,v in s['items'].items() if v.get('category')=='ACCESSORY'}
    if not cat or not s['parents']:return section('Accessory catalog/family data unavailable.')
    market=s['offers'] if 0<=time.time()-s['market_stamp']<=1200 else {}
    baz=s['bazaar'] if 0<=time.time()-s['bazaar_stamp']<=600 else {}
    books={}
    for k in catalog_plan.MATERIAL_IDS|{'RECOMBOBULATOR_3000'}:
        try:books[k]=[(v['pricePerUnit'],v['amount']) for v in baz[k]['buy_summary']]
        except (KeyError,TypeError):pass
    recomb=None
    try:recomb=number(fusion.Book(baz['RECOMBOBULATOR_3000']['buy_summary']).cost(1))
    except Exception:pass
    # The website planner only accepts known ordinary/recombined variants and picks the
    # highest family target, comparing verified craft and progress paths.
    snapshot=dict(stamp=(s['market_stamp'] if market else s['bazaar_stamp'] if baz else 0)*1000,
        prices={k:v[0] for k,v in market.items()},recomb=recomb,bazaar=books,
        materials=s.get('materials',{}) if market else {},skull_offers=s.get('skull_offers',{}) if market else {})
    owned_rows=[dict(id=i,ap=r['mp'],recomb=r['recomb']) for i,r in own.items()]
    plan=catalog_plan.calculate(owned_rows,list(cat.values()),snapshot,parents=s['parents'])
    candidates=[];unpriced=[];total=0
    for g in plan['main']:
        best=g['best'];i=best['id'];cost=best['cost'];gain=best['gain'];action=best['action'];target=best['tier']
        auction=None;search=None
        if action in ('Buy normal','Buy recomb','Buy progressed'):
            matching=[v for (iid,rec,ap),v in market.items() if iid==i and ap==g['current']+gain and v[0]==cost and (action=='Buy progressed' or rec==(action=='Buy recomb'))]
            if matching:auction=matching[0][1]
        if action=='Recombobulate':search='Recombobulator 3000'
        shopping=[]
        def add_item(id_,market_,qty=1,rarity_='',cost_=None,auction_=None):
            meta_=s['items'].get(id_,{})
            name_=meta_.get('name') or ('Recombobulator 3000' if id_=='RECOMBOBULATOR_3000' else None)
            p_=purchase(id_,name_,market_,qty,rarity_,cost_,auction_,item_icons.item(meta_))
            if p_:shopping.append(p_)
            return p_ is not None
        if auction: add_item(i,'auction',rarity_=target,cost_=cost,auction_=auction)
        elif action=='Recombobulate':add_item('RECOMBOBULATOR_3000','bazaar',cost_=cost)
        elif action=='Buy + recomb':
            base=catalog_plan.ap_for(i,catalog_plan.tier(cat[i]))
            match=next((v for (iid,rec,ap),v in market.items() if iid==i and not rec and ap==base and abs(v[0]+recomb-cost)<.001),None) if recomb is not None else None
            if match:
                if not (add_item(i,'auction',rarity_=catalog_plan.tier(cat[i]),cost_=match[0],auction_=match[1]) and add_item('RECOMBOBULATOR_3000','bazaar',cost_=recomb)):shopping=[]
        elif best.get('shopping'):
            verified=True
            for item_id,qty in best['shopping'].get('materials',{}).items():
                market_type='bazaar' if item_id in baz else 'auction' if item_id in snapshot['materials'] else None
                if market_type is None or not add_item(item_id,market_type,qty):verified=False
            for item_id,qty in best['shopping'].get('auction',{}).items():
                if not add_item(item_id,'auction',qty,catalog_plan.tier(cat[item_id]) if item_id in cat else ''):verified=False
            if not verified:shopping=[]
        if action=='Buy normal':action='Base Owned' if g['owned'] else 'Not Owned'
        elif action=='Buy recomb':action='Recombined BIN'
        total+=cost
        details=[best['evidence'],f"{g['current']} → {g['current']+gain} MP",'Family: '+', '.join(cat[k]['name'] for k in g['group'])]
        candidates.append(row(i,cat[i]['name'],target,action,f'+{gain} MP',cost,best['ratio'],total if plan['complete'] else None,details=details,auction=auction,bazaar=search,icon=item_icons.item(cat[i]),shopping=shopping))
    for g in plan['bottom']:
        i=g['target'];v=cat[i]
        details=[g['status'],v.get('obtainment') or v.get('rift_obtainment') or 'Acquisition unverified.']
        unpriced.append(row(i,v['name'],v.get('tier'),g['status'],details=details,icon=item_icons.item(v)))
    groups=plan['main']+plan['bottom']+plan['done']
    maximum,recombs,enrichments,tags=accessory_progress(groups,cat,own,plan['complete'])
    complete=[]
    for i,r in sorted(own.items(),key=lambda p:p[1]['name']):
        complete.append(row(i,r['name'],r['rarity'],'Needs enrichment' if 'Needs enrichment' in tags.get(i,[]) else 'Needs recombobulation' if 'Needs recombobulation' in tags.get(i,[]) else 'Owned',f"{text(r['mp'])} MP",done=True,details=tags.get(i,[]),icon=item_icons.item(cat.get(i,{}))))
    owned_families=sum(bool(g['owned']) for g in groups)
    mp=bag_mp(own,s)
    note='Highest family targets · gross coins/MP · verified BIN, craft and recombination estimates.'
    if not market:note='Auction pricing unavailable or stale. Only verified available routes priced.'
    if not plan['complete']:note+=' Some ownership data needs review; cumulative costs withheld.'
    metrics=[metric('Magical Power',f"{mp:,} / {maximum:,}" if mp is not None and maximum is not None else mp),metric('Families owned',f"{owned_families} / {len(groups)}")]
    for label,value in [('Recombs left',recombs),('Enrichments left',enrichments)]:
        if value is None or value>0:metrics.append(metric(label,value))
    return section(note,metrics,candidates+unpriced+complete,completion(owned_families,len(groups),"Catalog families owned") if plan['complete'] else None)
def bag_mp(own,s):
    if own is None or not s['parents'] or not all(v['mp'] is not None for v in own.values()):return None
    cat=[x for x in s['items'].values() if x.get('category')=='ACCESSORY']
    if not cat or not set(own)<={x['id'] for x in cat}:return None
    return sum(max(own[i]['mp'] for i in g if i in own) for g in catalog_plan.group_catalog(cat,s['parents']) if any(i in own for i in g))
def attribute_details(r,desc):
    d=desc.get(r['code'],{})
    lines=[str(d.get('title') or r.get('title') or r['name'])]
    for k in ('description','desc','effect'):
        v=d.get(k)
        if isinstance(v,str) and v and v not in lines:lines.append(v)
    return lines

def direct_attribute_rows(report,baz,s,desc):
    result=[]
    for r in report['rows']:
        qty=r.get('to_max');lvl=r.get('level')
        if lvl is None:continue
        price=None
        if qty and r['product_id'] in baz:
            try:price=fusion.Book(baz[r['product_id']]['buy_summary']).cost(qty)
            except Exception:pass
        pp=purchase(r['product_id'],r['name'],'bazaar',qty,r['rarity'],price,icon=shard_appearance(r,s),code=r['code']) if price is not None else None
        result.append(row(r['product_id'],r['name'],r['rarity'],'Maxed' if lvl==10 else 'Purchase' if price is not None else 'Unpriced',f"{lvl}/10 · {qty} needed",price,done=lvl==10,details=attribute_details(r,desc),bazaar=r['name'] if price is not None else None,icon=shard_appearance(r,s),attribute_code=r['code'],shopping=[pp] if pp else []))
    result.sort(key=lambda r:(r['complete'],r['cost'] is None,r['cost'] or 0))
    total=0
    for r in result:
        if r['cost'] is not None and not report['unknown_stack_ids']:total+=r['cost'];r['cumulative']=total
    return result

def attr_plan(member,s):
    profile=member.get('attributes',{});stacks=profile.get('stacks')
    if not isinstance(stacks,dict):return section('Attribute stacks API unavailable.')
    if not s['shards']:return section('Shard metadata unavailable.')
    meta,props,desc=s['shards']
    # SkyShards contains explicit internal IDs; many shards are not in the official item catalog.
    # The website's verified Packmaster direct-buy overlay independently preserves known progression; prices require current Bazaar evidence.
    baz=s['bazaar'] if 0<=time.time()-s['bazaar_stamp']<=600 else {}
    if not any(c=='L51' or v.get('internal_id')=='SHARD_PACKMASTER' or desc.get(c,{}).get('id')=='fragment_extract' for c,v in meta['shards'].items()):
        if 'L51' not in props and 'L51' not in desc and 'L51' not in meta['recipes'] and all('L51' not in pair for groups in meta['recipes'].values() for pairs in groups.values() for pair in pairs):
            shard=dict(name='Packmaster',rarity='legendary',internal_id='SHARD_PACKMASTER',fuse_amount=None,direct_only=True)
            meta=dict(meta,shards=dict(meta['shards'],L51=shard))
            props=dict(props,L51=dict(shard,category='Combat',family=[]))
            desc=dict(desc,L51=dict(id='fragment_extract',title='Fragment Extract'))
    full=[];issues=[]
    for c,v in meta['shards'].items():
        try:
            p=props[c];d=desc[c];pid=v['internal_id'];rarity=v['rarity'].upper()
            if not attributes.CODE.fullmatch(c) or not re.fullmatch(r'SHARD_[A-Z0-9_]+',pid) or not attributes.valid_id(d['id']) or rarity not in attributes.THRESHOLDS or p['name']!=v['name'] or p['rarity'].upper()!=rarity or p['fuse_amount']!=v['fuse_amount']:raise ValueError()
            full.append(dict(code=c,attribute_id=d['id'],name=v['name']+' Shard',title=d['title'],rarity=rarity,product_id=pid))
        except (KeyError,TypeError,ValueError,AttributeError):issues.append(c)
    matched=[r for r in full if r['code']!='L4']
    # Price only exact, verified Bazaar IDs; missing depth is unpriced.
    report=attributes.partial_plan(matched,stacks,None);stat=report['summary'];direct=direct_attribute_rows(report,baz,s,desc);result=[]
    if baz and not issues and meta.get('shards'):
        try:
            books={k:{'buy_summary':v.get('buy_summary',[])} for k,v in baz.items()}
            engine=fusion.Planner({'catalog':full,'profile':{'stacks':stacks,'held':None},'bazaar':{'products':books}},meta,props,desc)
            plan,total,stats,_=engine.solve()
            for r in plan:
                route=r['route'];cost=r['cost'];qty=r['quantity']
                act='Maxed' if not qty else 'Unpriced' if cost is None else 'Fuse' if route and route.steps else 'Purchase'
                details=attribute_details(r,desc)+[f"{r['syphoned']} / {r['target']} syphoned · {qty} needed"]
                shopping=[]
                if qty and cost is not None and route:
                    if route.steps:
                        for c,q in route.purchases:
                            rr=next((x for x in full if x['code']==c),None)
                            if rr:
                                pp=purchase(rr['product_id'],rr['name'],'bazaar',q,rr['rarity'],r.get('purchase_quotes',{}).get(c),icon=shard_appearance(rr,s),code=c)
                                if pp:shopping.append(pp)
                        if len(shopping)!=len(route.purchases):shopping=[]
                    else:
                        pp=purchase(r['product_id'],r['name'],'bazaar',qty,r['rarity'],cost,icon=shard_appearance(r,s),code=r['code'])
                        if pp:shopping.append(pp)
                if route and route.steps:
                    for c,q in route.purchases:details.append(f"Buy {q} × {meta['shards'][c]['name']}")
                    for step in route.steps:details.append(f"{step.times} fusion(s): "+' + '.join(f"{q} × {meta['shards'][c]['name']}" for c,q in step.inputs)+f" → {step.output} × {meta['shards'][step.target]['name']}")
                result.append(row(r['product_id'],r['name'],r['rarity'],act,f"{r['level']}/10 · {qty} needed",cost if qty else None,cum=r.get('cumulative') if not report['unknown_stack_ids'] else None,done=not qty,details=details,bazaar=r['name'] if act=='Purchase' else None,icon=shard_appearance(r,s),attribute_code=r['code'],shopping=shopping))
            result_section=section('Verified shard IDs · gross fusion or direct buy · shared Bazaar depth; Hunting Box not deducted.'+(' Unknown IDs; incomplete totals.' if report['unknown_stack_ids'] or issues else ''),[metric('Maxed',f"{stats['maxed']} / {stats['catalog']}"),metric('Combined levels',f"{stats['total_levels']:,} / {stats['catalog']*10:,}"),metric('Attributes left',stats['catalog']-stats['maxed'])],result,completion(stats['maxed'],stats['catalog'],'Mapped shards maxed') if not report['unknown_stack_ids'] and not issues else None)
            result_section['direct_rows']=direct
            return result_section
        except Exception:pass
    fallback=section('Direct-buy fallback · exact Bazaar order depth.'+(' Unknown shard IDs; incomplete totals.' if report['unknown_stack_ids'] or issues else ''),[metric('Maxed',f"{stat['maxed']} / {stat['catalog']}"),metric('Combined levels',f"{stat['total_levels']:,} / {stat['catalog']*10:,}" if stat['total_levels'] is not None else None),metric('Attributes left',stat['catalog']-stat['maxed'] if stat['maxed'] is not None else None)],direct,completion(stat['maxed'],stat['catalog'],'Mapped shards maxed') if not report['unknown_stack_ids'] and not issues else None)
    fallback['direct_rows']=direct
    return fallback
def pet_plan(member,mode,s):
    data=pet_foundation.extract(member)
    if data['pets'] is None:return section('Pet API data unavailable.')
    targets={};groups={}
    for t,tiers in sorted(s['pets'].items()):
        if not tiers or (t=='BINGO' and mode!='bingo'):continue
        f=family(t);tier=max(tiers,key=TIERS.index)
        if f not in targets or TIERS.index(tier)>TIERS.index(targets[f][1]):targets[f]=(t,tier)
    if s['pets']:targets['PHOENIX']=('PHOENIX','VERY_SPECIAL')
    for p in data['pets']:
        f=family(p['type'])
        if f=='BINGO' and mode!='bingo':continue
        groups.setdefault(f,[]).append(p)
    result=[];market=s['pet_offers'] if 0<=time.time()-s['market_stamp']<=1200 else {}
    pending={family(t) for t,rarity in market if t!='PHOENIX' and (t not in s['pets'] or rarity not in s['pets'][t])}
    pending.update(family(p['type']) for p in data['pets'] if p['type']!='PHOENIX' and p['tier'] not in s['pets'].get(p['type'],[]))
    if mode!='bingo':pending.discard('BINGO')
    for f in sorted(set(targets)|set(groups)|pending):
        ps=groups.get(f,[]);p=max(ps,key=lambda p:(TIERS.index(p['tier']),p['exp']),default=None)
        t,target=targets.get(f,(p['type'] if p else f,None))
        if f in pending:target=None
        reached=bool(p and target and TIERS.index(p['tier'])>=TIERS.index(target))
        offer=market.get((t,target));prog=pet_foundation.xp_progress(p,s['xp']) if p else None
        progress=(p['tier'].replace('_',' ') if p else 'Not owned')+(' → '+target.replace('_',' ') if target and not reached else '')+(f" · {prog['level']}/{prog['max_level']}" if prog else '')
        icon_key=(t,target) if target else (p['type'],p['tier']) if p else (t,None)
        icon=s.get('pet_icons',{}).get(icon_key) or s.get('pet_auction_icons',{}).get(icon_key) or {}
        if reached and p and p.get('skin'):
            icon=item_icons.item(s['items'].get(p['skin']) or s['items'].get('PET_SKIN_'+p['skin'],{})) or icon
        pp=purchase('PET:'+t,t.replace('_',' ').title(),'auction',1,target,offer[0],offer[1],icon) if target and offer and not reached else None
        result.append(row('PET:'+f,f.replace('_',' ').title(),target or (p or {}).get('tier'),'Owned' if reached else 'Purchase' if offer else 'Target unverified' if not target else 'Unpriced',progress,offer[0] if offer and not reached else None,done=reached,auction=offer[1] if offer and not reached else None,details=['Highest permanent rarity per pet family. Exact-rarity plain BIN; skins and Tier Boost listings excluded.'],icon=icon,shopping=[pp] if pp else []))
    result.sort(key=lambda r:(r['complete'],r['cost'] is None,r['cost'] or 0,r['name']))
    verified=set(targets)-pending
    note='Highest pet tier per family · lowest exact-rarity BIN · purchase-only.'
    if pending or data['invalid_records']:note+=' Some targets need metadata review.'
    return section(note,[metric('Unique pets',f"{len(set(groups)&verified)} / {len(verified)}"),metric('Target rarity',f"{sum(r['complete'] for r in result)} / {len(verified)}"),metric('Tiers remaining',len(verified)-sum(r['complete'] for r in result))],result,completion(sum(r['complete'] for r in result),len(verified),'Catalog top tiers owned') if not pending and not data['invalid_records'] else None)
def profile_result(name,p,m,s):
    try:o=owned(m)
    except Exception:o=None
    stats=m.get('leveling',{}).get('experience')
    mp=bag_mp(o,s)
    sections={'overview':section('Hypixel-selected profile. Bag MP estimate uses the website family rules; unavailable means data was not verified.',[metric('Magical Power',mp),metric('SkyBlock Level',int(stats)//100 if number(stats) is not None else None),metric('Observed bag items',len(o) if o is not None else None)])}
    for name2,fn in [('accessories',lambda:accessory_plan(o,s)),('attributes',lambda:attr_plan(m,s)),('pets',lambda:pet_plan(m,p.get('game_mode','normal'),s))]:
        try:sections[name2]=fn()
        except Exception as e:print(name2,'unavailable:',type(e).__name__,flush=True);sections[name2]=section('Planner temporarily unavailable. No estimate shown.')
    if p.get('game_mode','normal')!='normal':
        for section_name in ('accessories','attributes','pets'):
            sections[section_name]['note']=(sections[section_name]['note']+' Coin routes may not apply to this profile.')[:240]
    return dict(schema=1,service_version='0.1.11',player=name,profile=p['cute_name'],mode=p.get('game_mode','normal'),refreshed_at=int(time.time()),sections=sections)
def update_items():
    items=get(API+'/resources/skyblock/items')['items']
    cat={x['id']:x for x in items if isinstance(x,dict) and isinstance(x.get('id'),str)}
    if len(cat)<1000:raise ValueError('incomplete item catalog')
    with LOCK:STATE.update(items=cat,catalog_stamp=time.time())
def update_parents():
    parents=get(NEU+'parents.json')
    if not parents:raise ValueError('incomplete family catalog')
    with LOCK:STATE.update(parents=parents,parents_stamp=time.time())
def update_pets():
    nums=get(NEU+'petnums.json');xp=get(NEU+'pets.json')
    pets={k:list(v) for k,v in nums.items() if isinstance(v,dict) and v and set(v)<=set(TIERS)}
    if not pets or not xp:raise ValueError('incomplete pet catalog')
    with LOCK:STATE.update(pets=pets,xp=xp,pets_stamp=time.time())
def update_pet_icons():
    with LOCK:catalog=dict(STATE['pets']);prior=dict(STATE['pet_icons'])
    if not catalog:raise ValueError('pet catalog pending')
    keys={(t,max(tiers,key=TIERS.index)) for t,tiers in catalog.items() if tiers}
    # Only public item metadata; no profile key or player data. Existing validated icons survive intermittent failures.
    def fetch(key):
        t,tier=key
        if not pet_foundation.ident(t):return key,{}
        try:return key,item_icons.pet_definition(get(NEU.replace('constants/','items/')+t+'%3B'+str(TIERS.index(tier))+'.json',maxsize=200000),t,tier)
        except (OSError,ValueError,KeyError,TypeError):return key,{}
    with ThreadPoolExecutor(max_workers=4) as pool:
        for key,icon in pool.map(fetch,sorted(keys)):
            if icon:prior[key]=icon
            # Publish incrementally, no wait for the slowest HTTP request.
            with LOCK:STATE['pet_icons']=dict(prior)
    if not prior:raise ValueError('pet textures unavailable')
def update_shards():
    shards=tuple(get(SHARDS+p) for p in ('public/fusion-data.json','public/fusion-properties.json','src/desc.json'))
    if not all(shards):raise ValueError('incomplete shard catalog')
    with LOCK:STATE.update(shards=shards,shards_stamp=time.time())
def update_bazaar():
    d=get(API+'/skyblock/bazaar');products=d['products']
    if not isinstance(products,dict) or len(products)<100:raise ValueError('incomplete Bazaar snapshot')
    with LOCK:STATE.update(bazaar=products,bazaar_stamp=d['lastUpdated']/1000)
def update_auctions():
    first=get(API+'/skyblock/auctions?page=0');count=first['totalPages'];stamp=first['lastUpdated']
    if not 1<=count<=300:raise ValueError('invalid page count')
    offers={};pets={};pet_icons={};materials={};skulls={};seen_skulls=set();failed=0
    def consume(page):
        nonlocal failed
        if page['lastUpdated']!=stamp or page['totalPages']!=count:raise ValueError('snapshot rollover')
        for a in page['auctions']:
            if not a.get('bin') or a.get('end',0)<=time.time()*1000 or (a.get('category') not in ('accessories','misc','pets') and not any(n in a.get('item_name','').lower() for n in ('thunder in a bottle','perfect plate','glacite amalgamation','gemstone mixture','scythe blade'))):continue
            price=number(a.get('starting_bid'));uuid=a.get('uuid','')
            if not price or not re.fullmatch(r'[a-fA-F0-9-]{32,36}',uuid):continue
            try:
                raw=decode(a['item_bytes'])['i'][0];attrs,name,mp,rarity=itemdata(raw);iid=attrs.get('id')
                count_raw=raw.get('Count',1)
                if iid in catalog_plan.MATERIAL_IDS and type(count_raw) is int and count_raw>0:materials[iid]=min(price/count_raw,materials.get(iid,price/count_raw))
                if count_raw!=1:continue
                if iid=='PET':
                    pet=pet_foundation.clean_pet(json.loads(attrs['petInfo']))
                    if not pet or pet.get('skin') or pet.get('heldItem')=='PET_ITEM_TIER_BOOST':continue
                    k=(pet['type'],pet['tier'])
                    if k not in pets or price<pets[k][0]:pets[k]=(price,uuid)
                    icon=item_icons.auction(raw)
                    if icon:pet_icons.setdefault(k,icon)
                elif a.get('category')=='accessories' and iid and mp is not None:
                    k=(iid,bool(attrs.get('rarity_upgrades')),mp)
                    if k not in offers or price<offers[k][0]:offers[k]=(price,uuid,rarity)
                    if re.fullmatch(r'MASTER_SKULL_TIER_[1-7]',iid) and not k[1] and uuid not in seen_skulls:
                        seen_skulls.add(uuid);skulls.setdefault((iid,mp),[]).append(price)
            except Exception:
                if a.get('category')=='accessories':failed+=1
    consume(first)
    with ThreadPoolExecutor(max_workers=4) as pool:
        for page in pool.map(lambda i:get(API+'/skyblock/auctions?page='+str(i)),range(1,count)):consume(page)
    if failed or not offers:raise ValueError('incomplete accessory snapshot')
    with LOCK:STATE.update(offers=offers,pet_offers=pets,pet_auction_icons=pet_icons,materials=materials,skull_offers={k:sorted(v)[:4**(7-int(k[0].rsplit('_',1)[1]))] for k,v in skulls.items()},market_stamp=stamp/1000)
def refresh_loop(name,interval,func):
    # Independent workers keep fast Bazaar/catalog refreshes from waiting for a large AH scan.
    # Retry failures with bounded exponential backoff instead of waiting an entire normal interval.
    delay=30
    while True:
        try:
            func()
            print(name,'refresh ready',flush=True)
            delay=30
            WAKE.wait(interval)
        except Exception as e:
            print(name,'refresh unavailable:',type(e).__name__,flush=True)
            WAKE.wait(delay)
            delay=min(delay*2,interval)
def worker():
    jobs=[('items',3600,update_items),('families',3600,update_parents),('pets',3600,update_pets),
          ('pet-icons',86400,update_pet_icons),('shards',3600,update_shards),('bazaar',300,update_bazaar),('auctions',900,update_auctions)]
    for name,interval,func in jobs:
        threading.Thread(target=refresh_loop,args=(name,interval,func),name='refresh-'+name,daemon=True).start()
def health():
    with LOCK:s=dict(STATE)
    now=time.time()
    def fresh(key,max_age):return 0<=now-s[key]<=max_age
    return {'schema':1,'status':'ready','service_version':'0.1.11','pet_textures_ready':bool(s['pet_icons']),'shard_textures_ready':bool(SHARD_ICONS),'shard_texture_count':len(SHARD_ICONS),'catalog_ready':fresh('catalog_stamp',7200),
        'families_ready':fresh('parents_stamp',7200),'pets_ready':fresh('pets_stamp',7200),'shards_ready':fresh('shards_stamp',7200),
        'market_ready':fresh('market_stamp',1200),'bazaar_ready':fresh('bazaar_stamp',600),
        'public_profiles_enabled':bool(KEY)}
def development_profile(key):
    try:
        uid=get('https://api.mojang.com/users/profiles/minecraft/'+OWNER_NAME,maxsize=16384)['id']
        if not re.fullmatch(r'[a-f0-9]{32}',uid):raise ValueError('invalid owner ID')
    except Exception:
        raise DevelopmentError('owner_profile_unavailable',503)
    try:
        raw=get(API+'/skyblock/profiles?uuid='+uid,key)
    except urllib.error.HTTPError as e:
        if e.code in (401,403):raise KeyRejected()
        raise DevelopmentError('upstream_rate_limited' if e.code==429 else 'upstream_unavailable',429 if e.code==429 else 503)
    except Exception:
        raise DevelopmentError('upstream_unavailable',503)
    try:p,m=selected(raw,uid)
    except ValueError:return None
    with LOCK:s=dict(STATE)
    return profile_result(OWNER_NAME,p,m,s)

class Handler(BaseHTTPRequestHandler):
    def log_message(self,*args):pass
    def reply(self,status,data):
        b=json.dumps(data,allow_nan=False,separators=(',',':')).encode()
        if len(b)>2_000_000:status,b=503,b'{"error":"response too large"}'
        self.send_response(status);self.send_header('Content-Type','application/json; charset=utf-8');self.send_header('Content-Length',str(len(b)));self.send_header('Cache-Control','no-store');self.send_header('X-Content-Type-Options','nosniff');self.end_headers();self.wfile.write(b)
    def development_auth(self):
        if not DEV.enabled:
            self.reply(404,{'code':'development_disabled'});return False
        if not DEV.authorized(self.headers.get('Authorization')):
            self.reply(401,{'code':'owner_auth_required'});return False
        return True
    def development_get(self,path):
        if not self.development_auth():return
        try:
            d=DEV.status() if path.endswith('/status') else DEV.profile(development_profile)
            return self.reply(200,d)
        except DevelopmentError as e:return self.reply(e.status,{'code':e.code})
        except Exception:return self.reply(503,{'code':'development_unavailable'})
    def do_POST(self):
        if self.path!='/api/mod/v1/development/key':return self.reply(404,{'code':'not_found'})
        if not self.development_auth():return
        try:
            n=int(self.headers.get('Content-Length','0'))
            if not 1<=n<=512 or self.headers.get('Content-Type','').split(';')[0].strip()!='application/json':
                return self.reply(400,{'code':'invalid_request'})
            self.connection.settimeout(10)
            payload=json.loads(self.rfile.read(n))
            if not isinstance(payload,dict) or set(payload)!={'key'}:return self.reply(400,{'code':'invalid_request'})
            return self.reply(200,DEV.submit(payload['key'],development_profile))
        except DevelopmentError as e:return self.reply(e.status,{'code':e.code})
        except (ValueError,TypeError,UnicodeError):return self.reply(400,{'code':'invalid_request'})
        except Exception:return self.reply(503,{'code':'development_unavailable'})
    def do_GET(self):
        global BACKOFF
        if len(self.path)>512:return self.reply(414,{'error':'URL too long'})
        u=urlsplit(self.path)
        if u.path in ('/api/mod/v1/development/status','/api/mod/v1/development/profile') and not u.query:return self.development_get(u.path)
        if u.path=='/healthz' and not u.query:return self.reply(200,health())
        if u.path!='/api/mod/v1/profile':return self.reply(404,{'error':'not found'})
        try:q=parse_qs(u.query,max_num_fields=2,keep_blank_values=True)
        except ValueError:return self.reply(400,{'error':'invalid query'})
        if set(q)!={'player'} or len(q['player'])!=1 or not re.fullmatch(r'[A-Za-z0-9_]{1,16}',q['player'][0]):return self.reply(400,{'error':'invalid player'})
        name=q['player'][0];k=name.lower();now=time.monotonic()
        if not KEY:return self.reply(503,{'error':'registered application required'})
        with LOCK:
            cached=CACHE[k][1] if k in CACHE and now-CACHE[k][0]<180 else None
            if cached is not None:CACHE.move_to_end(k)
            while ATTEMPTS and now-ATTEMPTS[0]>=60:ATTEMPTS.popleft()
            limited=(now<BACKOFF or len(ATTEMPTS)>=6 or k in INFLIGHT)
            if cached is None and not limited:ATTEMPTS.append(now);INFLIGHT.add(k)
        if cached is not None:return self.reply(200,cached)
        if limited:return self.reply(429,{'error':'wait for cache'})
        try:
            uid=get('https://api.mojang.com/users/profiles/minecraft/'+name,maxsize=16384)['id']
            if not re.fullmatch(r'[a-f0-9]{32}',uid):raise ValueError('invalid player ID')
            p,m=selected(get(API+'/skyblock/profiles?uuid='+uid,KEY),uid)
            with LOCK:s=dict(STATE)
            d=profile_result(name,p,m,s)
            with LOCK:
                CACHE[k]=(time.monotonic(),d);CACHE.move_to_end(k)
                while len(CACHE)>32:CACHE.popitem(last=False)
            return self.reply(200,d)
        except urllib.error.HTTPError as e:
            if e.code in (401,403,429):
                with LOCK:BACKOFF=time.monotonic()+300
            return self.reply(429 if e.code==429 else 503,{'error':'upstream unavailable'})
        except Exception as e:print('profile unavailable:',type(e).__name__,flush=True);return self.reply(503,{'error':'selected profile unavailable'})
        finally:
            with LOCK:INFLIGHT.discard(k)
class LimitedServer(ThreadingHTTPServer):
    daemon_threads=True
    request_queue_size=32
    def __init__(self,*args):
        self.slots=threading.BoundedSemaphore(16)
        super().__init__(*args)
    def get_request(self):
        sock,addr=super().get_request();sock.settimeout(12);return sock,addr
    def process_request(self,request,client_address):
        if not self.slots.acquire(blocking=False):
            try:
                request.settimeout(1)
                request.sendall(b'HTTP/1.1 503 Service Unavailable\r\nContent-Length: 0\r\nConnection: close\r\n\r\n')
            except OSError:pass
            self.shutdown_request(request);return
        try:super().process_request(request,client_address)
        except BaseException:self.slots.release();raise
    def process_request_thread(self,*args):
        try:super().process_request_thread(*args)
        finally:self.slots.release()
def main():
    if not KEY and not DEV.enabled:raise SystemExit('Configure a registered app key or the isolated owner development service.')
    worker()
    server=LimitedServer(('127.0.0.1',8791),Handler);print('SafeDrift Mod data service on 127.0.0.1:8791',flush=True);server.serve_forever()
if __name__=='__main__':main()
