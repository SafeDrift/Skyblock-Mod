"""Family relationships are supplied by the independent service snapshot."""
PARENTS={}
def families(items,parents=None):
    ids={x['id'] for x in items}
    return [tuple([k]+[v for v in vs if v in ids]) for k,vs in (PARENTS if parents is None else parents).items() if k in ids and isinstance(vs,list) and any(v in ids for v in vs)]
