"""Offline bounded two-stage acquisition planner. No network or credentials.
All quotes consume actual captured instant-buy depth; no random output bonuses.
"""
from bisect import bisect_left
from collections import Counter
from dataclasses import dataclass
from decimal import Decimal
from functools import lru_cache
import json
from pathlib import Path
from attributes import partial_plan

@dataclass(frozen=True)
class Step:
    target: str
    inputs: tuple  # ((code, count per operation), ...), original slot order
    output: int
    times: int

@dataclass(frozen=True)
class Route:
    purchases: tuple  # sorted (code, total quantity)
    steps: tuple = ()  # topological execution order

class Book:
    def __init__(self, rows):
        self.q=[0];self.c=[Decimal(0)];self.p=[]
        for price,amount in sorted((Decimal(str(r['pricePerUnit'])),r['amount']) for r in rows):
            if not price.is_finite() or price<=0 or type(amount) is not int or amount<0:raise ValueError('invalid order')
            if amount:
                self.q.append(self.q[-1]+amount);self.c.append(self.c[-1]+price*amount);self.p.append(price)
    def prefix(self,n):
        if n<0 or n>self.q[-1]:return None
        i=bisect_left(self.q,n)
        if self.q[i]==n:return self.c[i]
        return self.c[i-1]+(n-self.q[i-1])*self.p[i-1]
    def cost(self,n,offset=0):
        a=self.prefix(offset+n);b=self.prefix(offset)
        return None if a is None or b is None else a-b

def route_for(step):
    counts=Counter()
    for code,q in step.inputs:counts[code]+=q*step.times
    return Route(tuple(sorted(counts.items())),(step,))

def buy(code,n):return Route(((code,n),)) if n else Route(())

def merge(routes,step):
    counts=Counter();steps=[]
    for r in routes:counts.update(dict(r.purchases));steps.extend(r.steps)
    return Route(tuple(sorted(counts.items())),tuple(steps)+(step,))

class Planner:
    def __init__(self,report,meta,props,desc):
        self.shards=meta['shards'];self.recipes={};self.books={};self.rows=[]
        codes=set(self.shards)
        if codes!=set(props) or codes!=set(desc) or codes!={r['code'] for r in report['catalog']}:raise ValueError('catalog sets differ')
        ids=[v['internal_id'] for v in self.shards.values()]
        if len(ids)!=len(set(ids)):raise ValueError('duplicate product IDs')
        for r in report['catalog']:
            c=r['code'];s=self.shards[c];p=props[c];d=desc[c]
            if (s['name']!=p['name'] or s['fuse_amount']!=p['fuse_amount'] or (s['fuse_amount'] not in (1,2,5) and not (s.get('direct_only') is True and s['fuse_amount'] is None)) or s['rarity'].upper()!=r['rarity'] or d['id']!=r['attribute_id'] or s['name']+' Shard'!=r['name']):raise ValueError('catalog mismatch '+c)
            self.rows.append(dict(r,product_id=s['internal_id']))
            raw=report['bazaar']['products'].get(s['internal_id'],{}).get('buy_summary')
            if raw is not None:
                try:self.books[c]=Book(raw)
                except (TypeError,KeyError,ValueError,ArithmeticError):pass
        self.raw_recipe_count=0
        for target,groups in meta['recipes'].items():
            if target not in codes:raise ValueError('unknown target')
            seen=set();rs=[]
            for yield_,pairs in groups.items():
                output=int(yield_)
                if output not in (1,2):raise ValueError('unknown output amount')
                for pair in pairs:
                    self.raw_recipe_count+=1
                    if len(pair)!=2 or self.shards[target].get('direct_only') or any(c not in codes or c==target or self.shards[c].get('direct_only') for c in pair):raise ValueError('invalid ingredients')
                    # Preserve original slot order; do not invent reversed recipes.
                    key=(output,tuple(pair))
                    if key in seen:continue
                    seen.add(key);rs.append((output,tuple((c,self.shards[c]['fuse_amount']) for c in pair)))
            self.recipes[target]=rs
        self.report=report
        self.unit={c:float(b.p[0]) if b.p else float('inf') for c,b in self.books.items()}
        self.short={};self.relaxed={}
        for c in codes:
            ranked=sorted(self.recipes.get(c,()),key=lambda r: (sum(self.unit.get(i,float('inf'))*q for i,q in r[1])/r[0],r))
            self.short[c]=ranked[:8]
            self.relaxed[c]=min(self.unit.get(c,float('inf')),sum(self.unit.get(i,float('inf'))*q for i,q in ranked[0][1])/ranked[0][0] if ranked else float('inf'))
        self.roots={c:sorted(self.recipes.get(c,()),key=lambda r:(sum(self.relaxed[i]*q for i,q in r[1])/r[0],r))[:24] for c in codes}
    def quote(self,route,used=None):
        used=used or {};total=Decimal(0)
        for c,n in route.purchases:
            b=self.books.get(c);v=b.cost(n,used.get(c,0)) if b else None
            if v is None:return None
            total+=v
        return total
    @staticmethod
    def step(c,n,r):
        output,inputs=r;return Step(c,inputs,output,(n+output-1)//output)
    def candidates(self,c,n):
        yield buy(c,n)
        for r in self.recipes.get(c,()):yield route_for(self.step(c,n,r))
        # Bounded two-stage search: all single-stage routes, plus 24 promising roots,
        # up to 8 candidate recipes for each intermediate. No ancestor consumption.
        for r in self.roots[c]:
            s=self.step(c,n,r);req=Counter()
            for i,q in s.inputs:req[i]+=q*s.times
            options=[]
            for i,q in sorted(req.items()):
                opts=[buy(i,q)]
                for child in self.short[i]:
                    if any(k==c or k==i for k,_ in child[1]):continue
                    opts.append(route_for(self.step(i,q,child)))
                options.append(opts)
            if len(options)==1:
                for a in options[0][1:]:yield merge((a,),s)
            else:
                for a in options[0]:
                    for b in options[1]:
                        if a.steps or b.steps:yield merge((a,b),s)
    def best(self,c,n,used=None):
        winner=None;cost=None
        for r in self.candidates(c,n):
            v=self.quote(r,used)
            if v is not None and (cost is None or (v,len(r.steps),sum(s.times for s in r.steps),r.purchases)<(cost,len(winner.steps),sum(s.times for s in winner.steps),winner.purchases)):
                winner,cost=r,v
        return winner,cost
    def solve(self):
        # Chameleon is a fusion-only material, not a syphonable attribute.
        p=partial_plan([r for r in self.rows if r['code']!='L4'],self.report['profile']['stacks'],self.report['profile']['held'])
        result=[]
        for r in p['rows']:
            n=r['to_max']
            if n is None:raise ValueError('unknown stack count')
            # Gross estimates: do not consume Hunting Box stock, even if available.
            direct=self.quote(buy(r['code'],n));route,cost=self.best(r['code'],n) if n else (buy(r['code'],0),Decimal(0))
            result.append(dict(r,quantity=n,direct=direct,standalone=cost,route=route,cost=cost))
        result.sort(key=lambda r:(r['level']==10,r['cost'] is None,r['cost'] or 0,r['code']))
        used=Counter();total=Decimal(0)
        for r in result:
            if r['level']==10:r.update(cumulative=None);continue
            # Reprice every target against remaining shared order-book depth, ensuring
            # the cumulative estimate never purchases the same quoted units twice.
            route,cost=self.best(r['code'],r['quantity'],used)
            r.update(route=route,cost=cost,cumulative=None,purchase_quotes={})
            if cost is not None:
                r['purchase_quotes']={c:self.books[c].cost(n,used.get(c,0)) for c,n in route.purchases}
                used.update(dict(route.purchases));total+=cost;r['cumulative']=total
        return result,total,p['summary'],used

def load_metadata(folder):
    return [json.loads((Path(folder)/n).read_text()) for n in ('fusion-data.json','fusion-properties.json','desc.json')]
