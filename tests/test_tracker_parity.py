import sys,unittest,time,json,base64
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'data-service'))
import service as s
import item_icons
class TrackerParity(unittest.TestCase):
    def test_fish_family_top_and_owned_baseline(self):
        ids=['FISH_AFFINITY_'+x for x in ('TALISMAN','RING','ARTIFACT','RELIC','HEIRLOOM')]
        names=['COMMON','UNCOMMON','RARE','EPIC','LEGENDARY']
        items={i:dict(id=i,name=i,category='ACCESSORY',tier=t,obtainment='Verified upgrade') for i,t in zip(ids,names)}
        offers={(i,False,s.POWER[t]):(p,'a'*32,t) for i,t,p in zip(ids,names,(100,200,300,400,1600))}
        state=dict(s.STATE,items=items,parents={'OTHER':['ANOTHER']},offers=offers,market_stamp=time.time())
        r=s.accessory_plan({},state)
        self.assertEqual(len(r['rows']),1)
        self.assertEqual(r['rows'][0]['id'],ids[-1])
        self.assertEqual(r['rows'][0]['efficiency'],100)
        owned={ids[0]:dict(name=ids[0],mp=3,rarity='COMMON',recomb=False),ids[2]:dict(name=ids[2],mp=8,rarity='RARE',recomb=False)}
        self.assertEqual(s.bag_mp(owned,state),8)
        r=s.accessory_plan(owned,state)['rows'][0]
        self.assertEqual(r['progress'],'+8 MP')
        self.assertEqual(r['efficiency'],200)
        self.assertIsNone(r['cumulative']) # duplicate family ownership requires conservative totals
    def test_missing_top_does_not_recommend_lower_tier_as_final(self):
        ids=['FISH_AFFINITY_TALISMAN','FISH_AFFINITY_RING']
        state=dict(s.STATE,items={i:dict(id=i,name=i,category='ACCESSORY',tier=t,obtainment='upgrade') for i,t in zip(ids,['COMMON','UNCOMMON'])},parents={'Z':['Y']},offers={(ids[0],False,3):(100,'a'*32,'COMMON')},market_stamp=time.time())
        r=s.accessory_plan({},state)['rows']
        self.assertEqual(len(r),1);self.assertEqual(r[0]['id'],ids[1]);self.assertIsNone(r[0]['cost'])
    def test_incorrect_listing_mp_rejected(self):
        i='FAKE_TALISMAN'
        state=dict(s.STATE,items={i:dict(id=i,name=i,category='ACCESSORY',tier='COMMON',obtainment='yes')},parents={'Z':['Y']},offers={(i,False,8):(100,'a'*32,'RARE')},market_stamp=time.time())
        self.assertIsNone(s.accessory_plan({},state)['rows'][0]['cost'])
    def test_wisp_family_highest_only(self):
        pets={'DROPLET_WISP':['UNCOMMON'],'FROST_WISP':['RARE'],'GLACIAL_WISP':['EPIC'],'SUBZERO_WISP':['LEGENDARY']}
        state=dict(s.STATE,pets=pets,pet_offers={('DROPLET_WISP','UNCOMMON'):(50,'b'*32),('SUBZERO_WISP','LEGENDARY'):(500,'a'*32)},market_stamp=time.time())
        r=s.pet_plan({'pets_data':{'pets':[{'type':'FROST_WISP','tier':'RARE','exp':0}]}},'normal',state)
        wisps=[x for x in r['rows'] if x['id']=='PET:WISP']
        self.assertEqual(len(wisps),1);self.assertEqual(wisps[0]['rarity'],'LEGENDARY');self.assertEqual(wisps[0]['cost'],500)
        self.assertFalse(any(x['id']=='PET:DROPLET_WISP' for x in r['rows']))
    def test_packmaster_direct_buy_overlay(self):
        state=dict(s.STATE,shards=({'shards':{},'recipes':{}},{},{}),bazaar={'SHARD_PACKMASTER':{'buy_summary':[{'pricePerUnit':100,'amount':100}]}},bazaar_stamp=time.time())
        r=s.attr_plan({'attributes':{'stacks':{'fragment_extract':1}}},state)
        pack=next(x for x in r['rows'] if x['id']=='SHARD_PACKMASTER')
        self.assertEqual(pack['cost'],2300);self.assertEqual(pack['progress'],'1/10 · 23 needed')
    def test_icon_allowlist_and_api_row(self):
        h='a'*64
        payload=lambda url:base64.b64encode(json.dumps({'textures':{'SKIN':{'url':url}}}).encode()).decode()
        m=dict(material='SKULL_ITEM',item_model='minecraft:player_head',skin={'value':payload('http://textures.minecraft.net/texture/'+h)})
        self.assertEqual(item_icons.item(m),dict(material='SKULL_ITEM',model='minecraft:player_head',texture=h))
        m['skin']['value']=payload('https://evil.invalid/texture/'+h)
        self.assertNotIn('texture',item_icons.item(m))
        m['item_model']='evil:thing';self.assertNotIn('model',item_icons.item(m))
        self.assertEqual(s.row('A','Gem','COMMON','Owned',icon={'texture':h})['icon']['texture'],h)
    def test_pet_definition_requires_exact_identity(self):
        raw={'internalname':'ROCK;4','nbttag':'{ExtraAttributes:{petInfo:'+json.dumps(json.dumps({'type':'ROCK','tier':'LEGENDARY'}))+'},SkullOwner:{Properties:{textures:[{Value:'+json.dumps(base64.b64encode(json.dumps({'textures':{'SKIN':{'url':'https://textures.minecraft.net/texture/'+'b'*64}}}).encode()).decode())+'}]}}}'}
        self.assertEqual(item_icons.pet_definition(raw,'ROCK','LEGENDARY')['texture'],'b'*64)
        self.assertFalse(item_icons.pet_definition(raw,'DOLPHIN','LEGENDARY'))
if __name__=='__main__':unittest.main()

class ShardAppearanceTests(unittest.TestCase):
    def test_exact_native_seed(self):
        from service import SHARD_ICONS, shard_appearance
        self.assertEqual(len(SHARD_ICONS),325)
        bogged={'code':'C14','product_id':'SHARD_SEA_ARCHER','name':'Bogged Shard'}
        state={'items':{}}
        icon=shard_appearance(bogged,state)
        self.assertEqual(icon['texture'],'a3b9003ba2d05562c75119b8a62185c67130e9282f7acbac4bc2824c21eb95d9')
        self.assertEqual(shard_appearance(dict(bogged,code='C15'),state),{})
        self.assertEqual(shard_appearance(dict(bogged,name='Other Shard'),state),{})
        self.assertEqual(shard_appearance({'code':'C9','product_id':'SHARD_LAPIS_ZOMBIE','name':'Lapis Zombie Shard'},state)['model'],'minecraft:sea_lantern')
        self.assertIn(('L51','SHARD_PACKMASTER','Packmaster Shard'), SHARD_ICONS)

class ShoppingTests(unittest.TestCase):
    def test_pet_recommendation_keeps_exact_variant(self):
        state=dict(s.STATE,pets={'MITHRIL_GOLEM':['LEGENDARY','MYTHIC']},pet_offers={('MITHRIL_GOLEM','MYTHIC'):(250,'b'*32)},market_stamp=time.time())
        row=next(x for x in s.pet_plan({'pets_data':{'pets':[{'type':'MITHRIL_GOLEM','tier':'LEGENDARY','exp':0}]}},'normal',state)['rows'] if x['id']=='PET:MITHRIL_GOLEM')
        line=row['shopping'][0]
        self.assertEqual((line['name'],line['rarity'],line['quantity'],line['market'],line['auction_id']),('Mithril Golem','MYTHIC',1,'auction','b'*32))
    def test_shard_plan_exact_quantity(self):
        state=dict(s.STATE,shards=({'shards':{},'recipes':{}},{},{}),bazaar={'SHARD_PACKMASTER':{'buy_summary':[{'pricePerUnit':100,'amount':100}]}},bazaar_stamp=time.time())
        row=next(x for x in s.attr_plan({'attributes':{'stacks':{'fragment_extract':1}}},state)['rows'] if x['id']=='SHARD_PACKMASTER')
        self.assertEqual(row['shopping'][0]['quantity'],23)
        self.assertEqual(row['shopping'][0]['market'],'bazaar')
        self.assertEqual(row['shopping'][0]['cost'],2300)
    def test_fusion_shopping_uses_real_inputs_not_finished_shard(self):
        shards={c:dict(name=n,rarity='common',internal_id='SHARD_'+n.upper(),fuse_amount=1) for c,n in [('C1','Grove'),('C2','Mist'),('C3','Flash')]}
        props={c:dict(v,category='Combat',family=[]) for c,v in shards.items()}
        desc={c:dict(id='test_'+c,title='Test '+c) for c in shards}
        baz={v['internal_id']:{'buy_summary':[{'pricePerUnit':100 if c=='C3' else 2,'amount':1000}]} for c,v in shards.items()}
        state=dict(s.STATE,shards=({'shards':shards,'recipes':{'C3':{'1':[['C1','C2']]}}},props,desc),bazaar=baz,bazaar_stamp=time.time())
        out=s.attr_plan({'attributes':{'stacks':{'test_C1':96,'test_C2':96,'test_C3':72}}},state)
        target=next(x for x in out['rows'] if x['id']=='SHARD_FLASH')
        self.assertEqual(target['action'],'Fuse')
        self.assertEqual({(p['id'],p['quantity']) for p in target['shopping']},{('SHARD_GROVE',24),('SHARD_MIST',24)})
        self.assertEqual(sum(p['cost'] for p in target['shopping']),target['cost'])
