"""Catalog-first accessory planner. Prices never determine whether a target exists."""
import math, re, time
import accessory_constants as market
import family_metadata as external
import ownership, upgrade, recipes
POWER=market.POWER
NEXT=market.NEXT
PROGRESS={'PANDORAS_BOX':('MYTHIC','Complete Pandora challenges'), 'BOOK_OF_PROGRESSION':('MYTHIC','Increase SkyBlock level'), 'BEASTSLAYERS_CODEX':('MYTHIC','Reach Bestiary milestones'), 'RUNEBOOK':('LEGENDARY','Kill runic mobs while equipped (1, 10, 100, 1000)'), 'PULSE_RING':('LEGENDARY','Charge with filled thunder bottles')}
# 0.27.3 allows recombs on Safety Badge and Rift Prism.
NO_RECOMB=set(PROGRESS)-{'PULSE_RING'}
NO_RECOMB.update('VOTER_BADGE'+s for s in ('','_VIP','_ELITE','_SUPREME'))
MANUAL=[('FISH_AFFINITY_TALISMAN','FISH_AFFINITY_RING','FISH_AFFINITY_ARTIFACT','FISH_AFFINITY_RELIC','FISH_AFFINITY_HEIRLOOM'),('IQ_POINT','TWO_IQ_POINT'),('DANTE_TALISMAN','DANTE_RING'),('BROKEN_PIGGY_BANK','CRACKED_PIGGY_BANK','PIGGY_BANK'),('HUNTER_TALISMAN','HUNTER_RING'),('POTATO_TALISMAN','POTATO_RING'),('BURSTSTOPPER_TALISMAN','BURSTSTOPPER_ARTIFACT'),('BINGO_TALISMAN','BINGO_RING','BINGO_ARTIFACT','BINGO_RELIC'),('POWER_TALISMAN','POWER_RING','POWER_ARTIFACT','POWER_RELIC')]
DRAFT={'MASTER_SKULL_TIER_8','MASTER_SKULL_TIER_9','MASTER_SKULL_TIER_10','BINGO_HEIRLOOM','ETERNAL_CRYSTAL'}
# These are catalog records, not obtainable live progression targets in the reference version.
COMMON_FALLBACK={'MASTER_SKULL_TIER_1','MASTER_SKULL_TIER_2','BEASTMASTER_CREST_COMMON','POTATO_TALISMAN','COIN_TALISMAN','SCAVENGER_TALISMAN','POWER_TALISMAN','RUNEBOOK'}

def tier(x, own=None):
    if x.get('tier') in POWER:return x['tier']
    if x.get('tier'):return None
    if own and own['ap'] in POWER.values() and not own['recomb']:
        return next(k for k,v in POWER.items() if v==own['ap'])
    if x['id'] in COMMON_FALLBACK or (not x.get('tier') and x.get('obtainment')):return 'COMMON'
    return None

def ap_for(i,t):
    p=POWER.get(t)
    return p*2 if p is not None and i=='HEGEMONY_ARTIFACT' else p

def allowed(x):return x['id'] not in NO_RECOMB and x.get('can_recombobulate') is not False

def tradeable(x):return not x.get('soulbound') and x.get('can_auction') is not False and x.get('can_trade') is not False

def group_catalog(items, parents=None):
    ids={x['id'] for x in items}; sets=[]
    # NEU provides membership; the explicit local chains cover known missing relationships.
    for seq in external.families(items, parents)+ownership.CHAINS+ownership.EQUIVALENT+MANUAL+upgrade.candidates(items):
        s={i for i in set(seq)&ids if not re.fullmatch(r'PERSONAL_COMPACTOR_(COMBAT|FARMING|FISHING|FORAGING|HUSBANDRY|MINING)_\d+',i)}
        if len(s)<2:continue
        for g in list(sets):
            if g&s:s|=g;sets.remove(g)
        sets.append(s)
    used=set().union(*sets) if sets else set()
    return sorted([tuple(sorted(s)) for s in sets]+[(i,) for i in ids-used])

def order(g,meta,own,parents=None):
    for chain in MANUAL+ownership.CHAINS:
        if set(g)<=set(chain):return sorted(g,key=chain.index)
    if all(re.fullmatch(r'(SOUL_)?CAMPFIRE_TALISMAN_\d+|WEDDING_RING_\d+',i) for i in g):return sorted(g,key=lambda i:int(i.rsplit('_',1)[1]))
    parent=[k for k,v in (external.PARENTS if parents is None else parents).items() if k in g and set(g)-{k}<=set(v)]
    # Rarity orders most genuine upgrade lines; parent breaks equal-rarity ties.
    return sorted(g,key=lambda i:(ap_for(i,tier(meta[i],own.get(i))) or 0,i in parent,i))

def valid_price(p):return isinstance(p,(int,float)) and not isinstance(p,bool) and math.isfinite(p) and p>0

def market_age(m, now=None):
    if not m or not valid_price(m.get('stamp')):return None
    age=(time.time() if now is None else now)-m['stamp']/1000
    # Reject timestamps substantially in the future; tolerate minor clock skew.
    return max(0,age) if age>=-60 else None

def fresh(m):
    age=market_age(m)
    return age is not None and age<=1200


def material_cost(m,parts):
    if not m:return None
    total=0
    for i,n in parts.items():
        # Bazaar depth is consumed across offers; AH unit estimates are marked separately.
        depth=m.get('bazaar',{}).get(i,[]); remain=n; subtotal=0
        for price,qty in depth:
            q=min(remain,qty);subtotal+=q*price;remain-=q
            if not remain:break
        if remain:
            if depth:return None
            p=m.get('materials',{}).get(i)
            if not valid_price(p):return None
            subtotal+=remain*p
        total+=subtotal
    return total

GEMS=['JADE','AMBER','TOPAZ','SAPPHIRE','AMETHYST','JASPER','RUBY','OPAL','ONYX','PERIDOT','CITRINE','AQUAMARINE']
MATERIAL_IDS={'THUNDER_IN_A_BOTTLE','GEMSTONE_MIXTURE','PERFECT_PLATE','GLACITE_AMALGAMATION','ENCHANTED_RED_SAND','ENCHANTED_MYCELIUM','SCYTHE_BLADE'}|{f'PERFECT_{g}_GEM' for g in GEMS}|recipes.MATERIAL_IDS|recipes.NPC_MATERIAL_IDS

def status(x,m):
    if x['id'] in ('KUUDRA_FOLLOWER_ARTIFACT','KUUDRA_FOLLOWER_RELIC'):return 'Soulbound · NPC acquisition'
    if x.get('soulbound'):return 'Soulbound'
    if x.get('can_trade') is False or x.get('can_auction') is False:return 'Untradeable · craft / upgrade'
    return 'No active BIN' if m else 'Price not loaded'

def skull_craft_routes(m,meta):
    """Build disjoint cheapest ingredient bundles bottom-up from verified BINs.
    Each lower-tier bundle is consumed once; direct and crafted copies compete
    at each tier. Returns cheapest craft (not direct purchase) per target.
    No assumed additional listings or owned ingredient credit.
    """
    pool=[]; routes={}
    offers=(m or {}).get('skull_offers',{})
    for n in range(1,8):
        i=f'MASTER_SKULL_TIER_{n}'
        if i not in meta:break
        ap=ap_for(i,tier(meta[i]))
        crafted=[]
        for j in range(0,len(pool)-3,4):
            batch=pool[j:j+4]; counts={}
            for _,parts in batch:
                for k,v in parts.items():counts[k]=counts.get(k,0)+v
            crafted.append((sum(a[0] for a in batch),counts))
        if crafted:routes[i]=crafted[0]
        direct=[(p,{n:1}) for p in offers.get((i,ap),[]) if ap is not None and valid_price(p)]
        pool=sorted(direct+crafted,key=lambda a:a[0])[:4**(7-n)]
    return routes

def calculate(rows,items,market_snapshot,mode="gross",parents=None):
    if mode not in ("gross","net"):raise ValueError("Invalid cost mode")
    def sort_key(a):return (a["net"] / a["gain"] if mode=="net" else a["ratio"],a["cost"],a["id"],a["action"])
    age=market_age(market_snapshot)
    m=market_snapshot if age is not None and age<=1200 else None
    meta={x['id']:x for x in items if x.get('category','ACCESSORY')=='ACCESSORY'}
    own={x['id']:x for x in rows}; prices=m.get('prices',{}) if m else {}; byid={}
    for (i,r,ap),p in prices.items():
        if valid_price(p):byid.setdefault(i,[]).append((bool(r),ap,p))
    recomb=m.get('recomb') if m else None
    main=[]; bottom=[]; review=[]; done=[]
    skull_routes=skull_craft_routes(m,meta)
    for raw in group_catalog(list(meta.values()),parents):
        present=[own[i] for i in raw if i in own]; current=max((x['ap'] or 0 for x in present),default=0)
        # Unreleased/legacy records remain visible in diagnostics, not purchase totals.
        active=[i for i in raw if i in own or (i not in DRAFT and (meta[i].get('obtainment') or meta[i].get('rift_obtainment')) and not (meta[i].get('origin')=='RIFT' and not meta[i].get('rift_transferrable') and i!='RIFT_PRISM'))]
        for i in set(raw)-set(active):
            x=meta[i]
            reason='Excluded: known draft/legacy record' if i in DRAFT else 'Excluded: Rift-only, not transferable' if x.get('origin')=='RIFT' and not x.get('rift_transferrable') and i!='RIFT_PRISM' else 'Excluded: acquisition undocumented'
            review.append((i,reason))
        if not active:continue
        chain=order(active,meta,own,parents); top=chain[-1]; owned_rank=max((chain.index(i) for i in chain if i in own),default=-1)
        # Use the best owned family member as the baseline, not sum of duplicates.
        selected=max(present,key=lambda x:(x['ap'] or 0,chain.index(x['id']))) if present else None
        group=dict(group=tuple(chain),owned=present,current=current,target=top,options=[],path=[],progress=[])
        def option(i,target_ap,cost,action,t,source,credit=0,shopping=None):
            if target_ap is None or target_ap<=current or not valid_price(cost):return
            group['options'].append(dict(id=i,gain=target_ap-current,cost=cost,net=max(0,cost-credit),credit=credit,ratio=cost/(target_ap-current),action=action,tier=t,evidence=source,shopping=shopping))
        # Exact comparable owned variant BIN is only an indicative resale value.
        credit=0
        if selected and tradeable(meta[selected['id']]):
            credit=min((p for rr,ap,p in byid.get(selected['id'],[]) if rr==bool(selected['recomb']) and ap==selected['ap']),default=0)
        for idx,i in enumerate(chain):
            x=meta[i]; t=tier(x,own.get(i)); base=ap_for(i,t); nt=NEXT.get(t); upgraded=ap_for(i,nt)
            if i=='PULSE_RING': base=POWER['UNCOMMON']
            normal=min((p for rr,ap,p in byid.get(i,[]) if not rr and ap==base),default=None)
            rec=min((p for rr,ap,p in byid.get(i,[]) if rr and ap==upgraded),default=None)
            entry=dict(id=i,tier=t,ap=base,gain=max(0,base-current) if base is not None else None,normal=normal,recomb=rec,status='Owned' if i in own else ('Covered' if idx<=owned_rank else 'BIN available' if normal or rec else 'Listings without matching AP' if byid.get(i) and tradeable(x) else status(x,m)),obtainment=x.get('obtainment') or x.get('rift_obtainment') or '')
            npc_notes={'COPPER_TALISMAN':'SkyMart: 5,000 Copper.', 'COPPER_RING':'SkyMart: Copper Talisman + 20,000 Copper.', 'COPPER_ARTIFACT':'SkyMart: Copper Ring + 50,000 Copper.', 'CANDY_RELIC':'Fear Mongerer during Spooky Festival: Candy Artifact + 1,024 Purple Candy. Modifier transfer not verified.'}
            if i in npc_notes:entry['obtainment']+=' '+npc_notes[i]
            group['path'].append(entry)
            if idx<owned_rank or (selected and i in own and i!=selected['id']):continue
            if present and i not in own and any(set(raw)<=set(g) for g in ownership.EQUIVALENT):continue
            if i in own:
                if allowed(x) and not own[i]['recomb'] and valid_price(recomb):
                    if i=='PULSE_RING' and current in (5,8,12,16):
                        rt=next(k for k,v in POWER.items() if v==current); nxt=NEXT.get(rt);option(i,POWER.get(nxt),recomb,'Recombobulate',nxt,'Bazaar recomb estimate')
                    elif base==current and i not in PROGRESS:option(i,upgraded,recomb,'Recombobulate',nt,'Bazaar recomb estimate')
                continue
            if tradeable(x):
                # Exact AP only: reject inconsistent or enhanced variants except explicit progression items.
                if normal:option(i,base,normal,'Buy normal',t,'Observed BIN',credit)
                if allowed(x) and rec:option(i,upgraded,rec,'Buy recomb',nt,'Observed BIN',credit)
                if allowed(x) and normal and valid_price(recomb) and i not in PROGRESS:option(i,upgraded,normal+recomb,'Buy + recomb',nt,'BIN + Bazaar estimate',credit)
                if i in PROGRESS:
                    for rr,ap,p in byid.get(i,[]):
                        if ap in POWER.values() and ap>current and (i not in NO_RECOMB or not rr):
                            at=next(k for k,v in POWER.items() if v==ap);option(i,ap,p,'Buy progressed',at,'Observed BIN',credit)
        # Validated special internal progression. Costs are incremental in the path, cumulative for a target.
        if top in PROGRESS:
            max_t,how=PROGRESS[top]; r=bool(selected and selected['recomb']) if top=='PULSE_RING' else False
            max_ap=POWER[NEXT.get(max_t,max_t)] if r else POWER[max_t]
            milestones=[(t,POWER[NEXT.get(t,t)] if r else p) for t,p in POWER.items() if p<=POWER[max_t] and (top!='PULSE_RING' or p>=5)]
            previous=current if selected else (POWER['UNCOMMON'] if top=='PULSE_RING' else POWER['COMMON']); cum=0; bottles=0; priced=True
            for t,p in milestones:
                if p<=previous:continue
                cost=None; note=how
                if top=='PULSE_RING' and selected:
                    n={'RARE':3,'EPIC':17,'LEGENDARY':80}.get(t)
                    if n:
                        bottles+=n
                        full=material_cost(m,{'THUNDER_IN_A_BOTTLE':bottles})
                        cost=full-cum if full is not None and priced else None
                        note=f'{n} filled thunder bottles'
                        if full is None:priced=False
                        elif priced:
                            cum=full
                            option(top,p,cum,'Charge to '+t.title(),NEXT.get(t,t) if r else t,'Estimated bottles (from tier start; cumulative supply)',shopping={'materials':{'THUNDER_IN_A_BOTTLE':bottles}})
                group['progress'].append(dict(tier=NEXT.get(t,t) if r else t,gain=p-previous,cost=cost,note=note));previous=p
        # Craft / forge costs for the Power family, assuming no ingredients already held.
        if top=='POWER_RELIC' and selected and not selected['recomb'] and current<16 and selected['id'] in ('POWER_RING','POWER_ARTIFACT','POWER_RELIC'):
            parts={}
            if selected['id']=='POWER_RING':parts['GEMSTONE_MIXTURE']=32
            if selected['id']!='POWER_RELIC':parts.update(PERFECT_PLATE=1,GLACITE_AMALGAMATION=32)
            cost=material_cost(m,parts) if parts else 0
            if parts and valid_price(cost):option(top,12,cost,'Craft / forge','EPIC','Material estimate; prerequisites apply',shopping={'materials':dict(parts)})
            gemcost=material_cost(m,{f'PERFECT_{g}_GEM':1 for g in GEMS})
            if gemcost and cost is not None:option(top,16,cost+gemcost,'Forge + fill gems','LEGENDARY','Full gemstone estimate; no credit for existing gems',shopping={'materials':dict(parts,**{f'PERFECT_{g}_GEM':1 for g in GEMS})})
            group['progress'].append(dict(tier='LEGENDARY',gain=4,cost=gemcost,note='Fill all 12 slots with perfect gemstones; 4 AP above epic base'))
        if top=='REAPER_ORB' and top not in own:
            cost=material_cost(m,{'SCYTHE_BLADE':8})
            if cost:
                option(top,16,cost,'Craft','LEGENDARY','8 Scythe Blades; Zombie Slayer VIII required',shopping={'materials':{'SCYTHE_BLADE':8}})
                if valid_price(recomb):option(top,22,cost+recomb,'Craft + recomb','MYTHIC','8 Scythe Blades + Bazaar recomb estimate; Zombie Slayer VIII required',shopping={'materials':{'SCYTHE_BLADE':8,'RECOMBOBULATOR_3000':1}})
        # Verified recipes: compare owned-input upgrades and purchased precursor routes.
        for i,cost,consumes,source,parts,precursor in recipes.routes(chain,meta,selected,byid,m,ap_for,tier,tradeable):
            t=tier(meta[i]); base=ap_for(i,t); nt=NEXT.get(t)
            resale=0 if consumes else credit
            action='Craft upgrade' if consumes else 'Craft from materials' if source.startswith('Craft from materials;') else 'Buy precursor + craft'
            option(i,base,cost,action,t,source,resale,shopping={'materials':parts,'auction':{precursor:1} if precursor else {}})
            if allowed(meta[i]) and valid_price(recomb):
                option(i,ap_for(i,nt),cost+recomb,action+' + recomb',nt,source+'; add recombobulator',resale,shopping={'materials':dict(parts,RECOMBOBULATOR_3000=1),'auction':{precursor:1} if precursor else {}})
        # Mix direct purchases with lower-tier crafting when verified depth permits.
        for i in chain:
            if i not in skull_routes or i in own or chain.index(i)<=owned_rank:continue
            cost,parts=skull_routes[i]; t=tier(meta[i]); base=ap_for(i,t)
            source='Distinct normal BIN ingredients: '+', '.join(f'{n} × Tier {k}' for k,n in sorted(parts.items()))+'; no existing ingredient credit'
            option(i,base,cost,'Craft',t,source,shopping={'auction':{f'MASTER_SKULL_TIER_{k}':n for k,n in parts.items()}})
            if allowed(meta[i]) and valid_price(recomb):option(i,ap_for(i,NEXT.get(t)),cost+recomb,'Craft + recomb',NEXT.get(t),source+' + Bazaar recomb estimate',shopping={'auction':{f'MASTER_SKULL_TIER_{k}':n for k,n in parts.items()},'materials':{'RECOMBOBULATOR_3000':1}})
        if top=='KUUDRA_FOLLOWER_RELIC' and top not in own:
            # Known NPC route: the artifact needs 100m + materials; relic has additional requirements.
            npc_materials=recipes.depth_cost(m,{'ENCHANTED_RED_SAND':1024,'ENCHANTED_MYCELIUM':1024})
            partial=100_000_000+npc_materials if npc_materials is not None else 100_000_000
            note='NPC quest route: artifact costs 100m + 64 Kuudra Teeth, 1024 enchanted red sand and 1024 enchanted mycelium. Relic requires full Follower Armor and Teeth Plaque; full cost not priced.'
            if 'KUUDRA_FOLLOWER_ARTIFACT' not in own:note+=f' Known coin/material subtotal: {partial:,.0f} coins (excludes teeth, quest gear'+(' and unpriced sand/mycelium' if npc_materials is None else '')+').'
            group['progress'].append(dict(tier='LEGENDARY',gain=max(0,16-current),cost=None,note=note))
        group['options'].sort(key=sort_key)
        top_options=[a for a in group['options'] if a['id']==top]
        # Highest-tier target takes priority; predecessor alternatives do not enter cumulative total.
        if top_options and (not present or all(x['ap'] is not None for x in present)):
            group['best']=top_options[0];main.append(group)
        else:
            target_ap=ap_for(top,tier(meta[top],own.get(top)))
            progress=any(p['gain']>0 for p in group['progress'])
            missing=top not in own and owned_rank<len(chain)-1 and (target_ap is None or target_ap>current or (allowed(meta[top]) and (ap_for(top,NEXT.get(tier(meta[top]))) or 0)>current)) and not (present and any(set(raw)<=set(g) for g in ownership.EQUIVALENT))
            recomb_pending=bool(top in own and allowed(meta[top]) and not own[top]['recomb'] and target_ap==current and NEXT.get(tier(meta[top],own.get(top))))
            if missing or progress or recomb_pending:
                group['status']=('Soulbound · NPC acquisition' if top=='KUUDRA_FOLLOWER_RELIC' else 'Untradeable · craft / upgrade' if top=='POWER_RELIC' else 'Progression' if progress and top in own else 'Recombobulate · price unavailable' if recomb_pending else 'Listings without matching AP' if byid.get(top) and tradeable(meta[top]) else status(meta[top],m));bottom.append(group)
            else:done.append(group)
    # Unknown/duplicate AP cannot support reliable aggregate purchase gains.
    complete=len(own)==len(rows) and all(x['ap'] is not None and x['id'] in meta for x in rows) and all(len(g['owned'])<=1 for g in main+bottom+done)
    main.sort(key=lambda g:sort_key(g['best']))
    bottom.sort(key=lambda g:(g['status'],meta[g['target']].get('name',g['target'])))
    return dict(main=main,bottom=bottom,review=sorted(review),done=done,fresh=age is not None and age<=1200,market_age_seconds=round(age) if age is not None else None,price_state="fresh" if age is not None and age<=1200 else "stale" if m else "unavailable",complete=complete)
