"""Verified single-predecessor recipes, reviewed 2026-12-01.
Only full Bazaar depth is accepted. Owned recombobulated ingredients are not
consumed until modifier transfer is verified for the specific recipe.
"""
from collections import Counter
import math
# target: predecessor, materials, unlock, wiki page
RECIPES={
 'GRATITUDE_RING':('GRATITUDE_TALISMAN',{'VISITORS_GRATITUDE':8},'','Gratitude_Ring'),
 'GRATITUDE_ARTIFACT':('GRATITUDE_RING',{'VISITORS_GRATITUDE':16},'','Gratitude_Artifact'),
 'BURSTSTOPPER_ARTIFACT':('BURSTSTOPPER_TALISMAN',{'WHIPPED_MAGMA_CREAM':80,'MOLTEN_POWDER':128},'Blaze Slayer VII','Burststopper_Artifact'),
 'POTATO_RING':('POTATO_TALISMAN',{'ENCHANTED_BAKED_POTATO':64},'','Potato_Ring'),
 'HOTSPOT_RING':('HOTSPOT_TALISMAN',{'BUSTED_BELT_BUCKLE':4,'ENCHANTED_CLAY_BALL':32},'Clay Ball VII','Hotspot_Ring'),
 'HOTSPOT_ARTIFACT':('HOTSPOT_RING',{'HOTSPOT_WATER_ORB':1},'Clay Ball IX','Hotspot_Artifact'),
 'SOULFLOW_SUPERCELL':('SOULFLOW_BATTERY',{'NULL_ATOM':2,'NULL_OVOID':192},'Enderman Slayer VII','Soulflow_Supercell'),
 'HELIANTHUS_RELIC':('FERMENTO_ARTIFACT',{'CONDENSED_HELIANTHUS':8},'','Helianthus_Relic'),
 'KUUDRAS_LUNG':('KUUDRAS_KIDNEY',{'KUUDRA_TENTACLE':16},'',"Kuudra's_Lung"),
 'KUUDRAS_HEART':('KUUDRAS_LUNG',{'KUUDRA_TENTACLE':32},'',"Kuudra's_Heart"),
 'SPEED_RELIC':('SPEED_ARTIFACT',{'CANE_KNOT':64,'ENCHANTED_SUGAR_CANE':256},'','Speed_Relic'),
}
BASE_RECIPES={
 'GRATITUDE_TALISMAN':({'VISITORS_GRATITUDE':5},'','Gratitude_Talisman'),
 'BURSTSTOPPER_TALISMAN':({'WHIPPED_MAGMA_CREAM':4,'REFINED_TITANIUM':6,'MOLTEN_POWDER':128},'Blaze Slayer III','Burststopper_Talisman'),
}
MATERIAL_IDS={i for _,parts,_,_ in RECIPES.values() for i in parts}|{i for parts,_,_ in BASE_RECIPES.values() for i in parts}
# NPC materials are tracked separately; Kuudra Teeth and quest gear are not priced.
NPC_MATERIAL_IDS={'ENCHANTED_RED_SAND','ENCHANTED_MYCELIUM'}

def depth_cost(m,parts):
    if not m:return None
    total=0
    for i,n in parts.items():
        remain=n
        for p,q in sorted(m.get('bazaar',{}).get(i,[])):
            if not isinstance(p,(float,int)) or not math.isfinite(p) or p<=0 or type(q) is not int or q<=0:continue
            amount=min(q,remain);total+=amount*p;remain-=amount
            if not remain:break
        if remain:return None
    return total

def routes(chain,meta,selected,byid,m,ap_for,tier,tradeable):
    """Generate independent alternatives from an owned normal or purchased normal base.
    Aggregate repeated materials before pricing, never credit a consumed item.
    No extrapolated Bazaar prices or unverified rarity carry-over.
    """
    if not m:return
    for end,target in enumerate(chain):
        if target not in RECIPES and target not in BASE_RECIPES:continue
        if (selected and chain.index(selected['id'])>=end):continue
        parts=Counter(); unlocks=[]; steps=[]; node=target; visited={target}
        while node in RECIPES:
            prev,ingredients,unlock,_=RECIPES[node]
            if prev not in chain or prev in visited or chain.index(prev)>=chain.index(node):break
            visited.add(prev);parts.update(ingredients);steps.append(node)
            if unlock:unlocks.append(unlock)
            cost=depth_cost(m,parts)
            if cost is not None:
                desc=', '.join(f'{n} × {i}' for i,n in sorted(parts.items()))
                req='; unlocks: '+', '.join(sorted(set(unlocks))) if unlocks else ''
                if selected and selected['id']==prev and not selected['recomb']:
                    yield target,cost,True,f'Consume owned {prev}; {desc}{req}',dict(parts),None
                elif tradeable(meta[prev]):
                    base=ap_for(prev,tier(meta[prev])); price=min((p for r,a,p in byid.get(prev,[]) if not r and a==base),default=None)
                    if price is not None:
                        yield target,cost+price,False,f'Buy normal {prev}; {desc}{req}',dict(parts),prev
            node=prev
        # A complete base recipe avoids assuming a precursor is on auction.
        if node in BASE_RECIPES and chain.index(node)<=end:
            ingredients,unlock,_=BASE_RECIPES[node]
            parts.update(ingredients)
            if unlock:unlocks.append(unlock)
            cost=depth_cost(m,parts)
            if cost is not None:
                desc=', '.join(f'{n} × {i}' for i,n in sorted(parts.items()))
                req='; unlocks: '+', '.join(sorted(set(unlocks))) if unlocks else ''
                yield target,cost,False,f'Craft from materials; {desc}{req}',dict(parts),None 
