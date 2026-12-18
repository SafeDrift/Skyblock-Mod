import re
# Candidate chains are inferred from exact IDs and upgrade metadata, not verified recipes.
def candidates(items):
    groups={}
    for x in items:
        m=re.fullmatch(r'(.+)_(TALISMAN|RING|ARTIFACT|RELIC|HEIRLOOM)',x['id'])
        if m: groups.setdefault(m[1],[]).append(x)
    order=['TALISMAN','RING','ARTIFACT','RELIC','HEIRLOOM']
    return [tuple(x['id'] for x in sorted(g,key=lambda x:order.index(x['id'].rsplit('_',1)[1]))) for g in groups.values() if len(g)>1 and any('upgrade' in x.get('obtainment','').lower() for x in g)]
