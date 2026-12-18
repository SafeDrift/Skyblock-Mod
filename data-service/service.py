"""Independent SafeDrift Mod data service — public progression only, no existing tracker dependency."""
import os, time, re, json, threading, urllib.request, urllib.error, math
from collections import OrderedDict,deque
from concurrent.futures import ThreadPoolExecutor
from http.server import BaseHTTPRequestHandler,ThreadingHTTPServer
from urllib.parse import urlsplit,parse_qs
from decimal import Decimal
from nbt_reader import decode
import attributes,fusion,pet_foundation
from development import DevelopmentStore, DevelopmentError, KeyRejected, OWNER_NAME

API='https://api.hypixel.net/v2'
NEU='https://raw.githubusercontent.com/NotEnoughUpdates/NotEnoughUpdates-REPO/master/constants/'
SHARDS='https://raw.githubusercontent.com/Campionnn/SkyShards/master/'
TIERS=pet_foundation.TIERS
POWER={'COMMON':3,'UNCOMMON':5,'RARE':8,'EPIC':12,'LEGENDARY':16,'MYTHIC':22,'DIVINE':25}
NEXT=dict(zip(list(POWER)[:5],list(POWER)[1:6]))
NO_RECOMB={'PANDORAS_BOX','BOOK_OF_PROGRESSION','BEASTSLAYERS_CODEX','RUNEBOOK','PULSE_RING','HEGEMONY_ARTIFACT','VOTER_BADGE','VOTER_BADGE_VIP','VOTER_BADGE_ELITE','VOTER_BADGE_SUPREME'}
KEY=os.environ.get('SAFEDRIFT_MOD_HYPIXEL_KEY','').strip()
DEV=DevelopmentStore(os.environ.get('SAFEDRIFT_MOD_OWNER_TOKEN','').strip(),os.environ.get('SAFEDRIFT_MOD_DEVELOPMENT_KEY_FILE','').strip())
LOCK=threading.RLock();CACHE=OrderedDict();ATTEMPTS=deque();INFLIGHT=set();BACKOFF=0
STATE={'items':{},'parents':{},'pets':{},'xp':{},'shards':None,'offers':{},'pet_offers':{},'bazaar':{},'market_stamp':0,'bazaar_stamp':0,'catalog_stamp':0,'shards_stamp':0,'parents_stamp':0,'pets_stamp':0}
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
def row(i,name,rarity,action,progress='',cost=None,eff=None,cum=None,done=False,details=(),auction=None,bazaar=None):
    return dict(id=i,name=name,rarity=rarity or '',action=action,progress=progress,cost=number(cost),efficiency=number(eff),cumulative=number(cum),complete=bool(done),details=[str(x)[:240] for x in details][:100],auction_id=auction,bazaar_search=bazaar)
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
        if i not in out or (mp or 0)>(out[i]['mp'] or 0):out[i]=dict(name=name,mp=mp,rarity=r,recomb=bool(a.get('rarity_upgrades')))
    return out
def families(ids,parents):
    groups={i:{i} for i in ids}
    for k,vs in parents.items():
        if not isinstance(vs,list) or k not in ids:continue
        linked={k,*[v for v in vs if isinstance(v,str) and v in ids]}
        full=set().union(*(groups[v] for v in linked))
        for v in full:groups[v]=full
    return {tuple(sorted(g)) for g in groups.values()}
def accessory_plan(own,s):
    if own is None:return section('Accessory bag unavailable. Enable Inventory API in SkyBlock.')
    cat={k:v for k,v in s['items'].items() if v.get('category')=='ACCESSORY' and (k in own or (v.get('obtainment') or v.get('rift_obtainment')) and not (v.get('origin')=='RIFT' and not v.get('rift_transferrable') and k!='RIFT_PRISM'))}
    if not cat or not s['parents']:return section('Accessory catalog/family data unavailable.')
    market=s['offers'] if 0<=time.time()-s['market_stamp']<=1200 else {}
    candidates=[];unpriced=[];done=[];coverage=True
    byid={}
    for (i,recomb,ap),offer in market.items():byid.setdefault(i,[]).append((recomb,ap,offer))
    recomb_price=None
    if 0<=time.time()-s['bazaar_stamp']<=600:
        try:recomb_price=fusion.Book(s['bazaar']['RECOMBOBULATOR_3000']['buy_summary']).cost(1)
        except Exception:pass
    catalog_families=families(set(cat),s['parents'])
    owned_families=sum(any(i in own for i in f) for f in catalog_families)
    for family in catalog_families:
        existing=[own[i] for i in family if i in own]
        if any(r['mp'] is None for r in existing):coverage=False;continue
        current=max([r['mp'] for r in existing],default=0)
        options=[]
        for i in family:
            v=cat[i];tier=v.get('tier');name=v.get('name',i)
            # Exact listing lore is the MP authority. Never infer progression or special recomb values.
            for recomb,ap,offer in byid.get(i,[]):
                if ap is None or ap<=current:continue
                if v.get('soulbound') or v.get('can_auction') is False:continue
                price,listing,rarity=offer;gain=ap-current
                options.append((price/gain,price,i,listing,rarity or '',gain,'Recombined BIN' if recomb else 'Base Owned' if existing else 'Not Owned',None))
            base=own.get(i)
            if base and not base['recomb'] and i not in NO_RECOMB and v.get('can_recombobulate') is not False and tier in NEXT and base['mp']==current==POWER[tier] and recomb_price is not None:
                gain=POWER[NEXT[tier]]-current
                price=float(recomb_price)
                if gain>0 and price>0:options.append((price/gain,price,i,'',NEXT[tier],gain,'Recombobulate','Recombobulator 3000'))
        if options:
            ratio,price,i,listing,rarity,gain,action,bazaar=min(options,key=lambda x:(x[0],x[1],x[2],x[3]))
            candidates.append((ratio,row(i,cat[i].get('name',i),rarity,action,f'+{gain} MP',price,ratio,details=['Exact listing lore compared with highest observed family MP.','One recommended next step per family; not a complete upgrade tree.'],auction=listing or None,bazaar=bazaar)))
        elif not existing:
            # No price isn't proof a target is purchasable. Present candidate family, not a recommendation.
            name=' / '.join(cat[i].get('name',i) for i in family)
            i=family[0];unpriced.append(row(i,name[:180],cat[i].get('tier'),'Missing family · unpriced',details=['Family membership follows current community catalog; upgrade order not inferred.']))
    total=0
    for _,r in sorted(candidates,key=lambda p:(p[0],p[1]['name'])):
        total+=r['cost'];r['cumulative']=total if coverage else None;done.append(r)
    for i,r in sorted(own.items(),key=lambda p:p[1]['name']):
        done.append(row(i,r['name'],r['rarity'],'Owned',f"{text(r['mp'])} MP",done=True))
    note='Priced next steps by coins/MP · exact BIN lore · community family coverage; unknown/progression/recomb routes not guessed.'
    if not market:note='Auction snapshot unavailable or stale; missing families only, costs withheld.'
    return section(note,[metric('Observed bag items',len(own)),metric('Priced next steps',len(candidates))], [r for _,r in sorted(candidates,key=lambda p:(p[0],p[1]['name']))]+unpriced+[r for r in done if r['complete']],completion(owned_families,len(catalog_families),"Catalog families owned"))
def attr_plan(member,s):
    profile=member.get('attributes',{});stacks=profile.get('stacks')
    if not isinstance(stacks,dict):return section('Attribute stacks API unavailable.')
    if not s['shards']:return section('Shard metadata unavailable.')
    meta,props,desc=s['shards']
    rows,issues=attributes.catalog(props,desc,list(s['items'].values()))
    full=[r for r in rows if r['product_id']]
    matched=[r for r in full if r['code']!='L4']
    # Only product IDs independently matched to official catalog can be priced.
    report=attributes.partial_plan(matched,stacks,None);stat=report['summary'];result=[]
    baz=s['bazaar'] if 0<=time.time()-s['bazaar_stamp']<=600 else {}
    if baz and not issues and meta.get('shards'):
        try:
            books={k:{'buy_summary':v.get('buy_summary',[])} for k,v in baz.items()}
            engine=fusion.Planner({'catalog':full,'profile':{'stacks':stacks,'held':None},'bazaar':{'products':books}},meta,props,desc)
            plan,total,stats,_=engine.solve()
            for r in plan:
                route=r['route'];cost=r['cost'];qty=r['quantity']
                act='Maxed' if not qty else 'Unpriced' if cost is None else 'Fuse' if route and route.steps else 'Purchase'
                details=[f"{r['syphoned']} / {r['target']} syphoned · {qty} needed"]
                if route and route.steps:
                    for c,q in route.purchases:details.append(f"Buy {q} × {meta['shards'][c]['name']}")
                    for step in route.steps:details.append(f"{step.times} fusion(s): "+' + '.join(f"{q} × {meta['shards'][c]['name']}" for c,q in step.inputs)+f" → {step.output} × {meta['shards'][step.target]['name']}")
                result.append(row(r['product_id'],r['name'],r['rarity'],act,f"{r['level']}/10 · {qty} needed",cost,cum=r.get('cumulative') if not report['unknown_stack_ids'] else None,done=not qty,details=details,bazaar=r['name'] if act=='Purchase' else None))
            return section('Verified matched shards · gross fusion or buy estimate · Hunting Box not deducted; partial if metadata changed.',[metric('Maxed',stats['maxed']),metric('Mapped targets',stats['catalog'])],result,completion(stats['maxed'],stats['catalog'],'Mapped shards maxed') if not report['unknown_stack_ids'] and not issues else None)
        except Exception:pass
    for r in report['rows']:
        qty=r.get('to_max');lvl=r.get('level')
        if lvl is None:continue
        price=None
        if qty and r['product_id'] in baz:
            try:
                depth=fusion.Book(baz[r['product_id']]['buy_summary']);price=depth.cost(qty)
            except Exception:pass
        result.append(row(r['product_id'],r['name'],r['rarity'],'Maxed' if lvl==10 else 'Purchase' if price is not None else 'Unpriced',f"{lvl}/10 · {qty} needed",price,done=lvl==10,bazaar=r['name'] if price is not None else None))
    result.sort(key=lambda r:(r['complete'],r['cost'] is None,r['cost'] or 0))
    return section('Verified direct-buy fallback · prices from order-book depth. Missing or new metadata is not guessed.',[metric('Maxed',stat['maxed']),metric('Mapped targets',stat['catalog'])],result,completion(stat['maxed'],stat['catalog'],'Mapped shards maxed') if not report['unknown_stack_ids'] and not issues else None)
def pet_plan(member,mode,s):
    data=pet_foundation.extract(member)
    if data['pets'] is None:return section('Pet API data unavailable.')
    targets={t:max(v,key=TIERS.index) for t,v in s['pets'].items() if v and (t!='BINGO' or mode=='bingo')}
    groups={}
    for p in data['pets']:
        t=p['type']
        if t not in groups or (TIERS.index(p['tier']),p['exp'])>(TIERS.index(groups[t]['tier']),groups[t]['exp']):groups[t]=p
    result=[];market=s['pet_offers'] if 0<=time.time()-s['market_stamp']<=1200 else {}
    for t in sorted(set(targets)|set(groups)):
        p=groups.get(t);target=targets.get(t);reached=bool(p and target and TIERS.index(p['tier'])>=TIERS.index(target));offer=market.get((t,target))
        prog=pet_foundation.xp_progress(p,s['xp']) if p else None
        progress=(p['tier'] if p else 'Not owned')+(' → '+target if target and not reached else '')+(f" · {prog['level']}/{prog['max_level']}" if prog else '')
        result.append(row('PET:'+t,t.replace('_',' ').title(),target or (p or {}).get('tier'),'Owned' if reached else 'Purchase' if offer else 'Target unverified' if not target else 'Unpriced',progress,offer[0] if offer and not reached else None,done=reached,auction=offer[1] if offer and not reached else None,details=['Community target rarity estimate. Plain exact-rarity BIN, no skins or tier boost.']))
    result.sort(key=lambda r:(r['complete'],r['cost'] is None,r['cost'] or 0,r['name']))
    return section('Missing highest catalog rarity · exact BIN ascending · no Kat, unverified pet variants or resale assumed.',[metric('Observed types',len(groups)),metric('Catalog candidates',len(targets))],result,completion(sum(r['complete'] for r in result),len(targets),'Catalog top tiers owned'))
def profile_result(name,p,m,s):
    try:o=owned(m)
    except Exception:o=None
    stats=m.get('leveling',{}).get('experience')
    # Highest is historical, not necessarily current bag MP. Compute only if all observed lore has MP.
    mp=None
    if o is not None and s['parents'] and all(v['mp'] is not None for v in o.values()):
        mp=sum(max(o[i]['mp'] for i in group if i in o) for group in families(set(s['items'])|set(o),s['parents']) if any(i in o for i in group))
    sections={'overview':section('Hypixel-selected profile. Bag MP estimate; unavailable means data was not verified.',[metric('Magical Power',mp),metric('SkyBlock Level',int(stats)//100 if number(stats) is not None else None),metric('Observed bag items',len(o) if o is not None else None)])}
    for name2,fn in [('accessories',lambda:accessory_plan(o,s)),('attributes',lambda:attr_plan(m,s)),('pets',lambda:pet_plan(m,p.get('game_mode','normal'),s))]:
        try:sections[name2]=fn()
        except Exception as e:print(name2,'unavailable:',type(e).__name__,flush=True);sections[name2]=section('Planner temporarily unavailable. No estimate shown.')
    return dict(schema=1,player=name,profile=p['cute_name'],mode=p.get('game_mode','normal'),refreshed_at=int(time.time()),sections=sections)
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
    offers={};pets={};failed=0
    def consume(page):
        nonlocal failed
        if page['lastUpdated']!=stamp or page['totalPages']!=count:raise ValueError('snapshot rollover')
        for a in page['auctions']:
            if not a.get('bin') or a.get('end',0)<=time.time()*1000 or a.get('category') not in ('accessories','misc','pets'):continue
            price=number(a.get('starting_bid'));uuid=a.get('uuid','')
            if not price or not re.fullmatch(r'[a-fA-F0-9-]{32,36}',uuid):continue
            try:
                raw=decode(a['item_bytes'])['i'][0];attrs,name,mp,rarity=itemdata(raw);iid=attrs.get('id')
                if raw.get('Count',1)!=1:continue
                if iid=='PET':
                    pet=pet_foundation.clean_pet(json.loads(attrs['petInfo']))
                    if not pet or pet.get('skin') or pet.get('heldItem')=='PET_ITEM_TIER_BOOST':continue
                    k=(pet['type'],pet['tier'])
                    if k not in pets or price<pets[k][0]:pets[k]=(price,uuid)
                elif a.get('category')=='accessories' and iid and mp is not None:
                    k=(iid,bool(attrs.get('rarity_upgrades')),mp)
                    if k not in offers or price<offers[k][0]:offers[k]=(price,uuid,rarity)
            except Exception:
                if a.get('category')=='accessories':failed+=1
    consume(first)
    with ThreadPoolExecutor(max_workers=4) as pool:
        for page in pool.map(lambda i:get(API+'/skyblock/auctions?page='+str(i)),range(1,count)):consume(page)
    if failed or not offers:raise ValueError('incomplete accessory snapshot')
    with LOCK:STATE.update(offers=offers,pet_offers=pets,market_stamp=stamp/1000)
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
          ('shards',3600,update_shards),('bazaar',300,update_bazaar),('auctions',900,update_auctions)]
    for name,interval,func in jobs:
        threading.Thread(target=refresh_loop,args=(name,interval,func),name='refresh-'+name,daemon=True).start()
def health():
    with LOCK:s=dict(STATE)
    now=time.time()
    def fresh(key,max_age):return 0<=now-s[key]<=max_age
    return {'schema':1,'status':'ready','catalog_ready':fresh('catalog_stamp',7200),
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
