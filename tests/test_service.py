import sys,unittest,time,json,gzip,base64,struct
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'data-service'))
import service as s
from nbt_reader import decode
class ServiceTests(unittest.TestCase):
    def test_nbt(self):
        payload=b'\x0a\x00\x00\x08\x00\x02id\x00\x03GEM\x00'
        self.assertEqual(decode(base64.b64encode(gzip.compress(payload)).decode()),{'id':'GEM'})
        with self.assertRaises(Exception):decode('bad')
    def test_selected_only(self):
        profiles={'profiles':[{'selected':False,'members':{'uid':{}}},{'selected':True,'cute_name':'Apple','members':{'uid':{'test':1}}}]}
        self.assertEqual(s.selected(profiles,'uid')[0]['cute_name'],'Apple')
        self.assertEqual(s.selected(profiles,'uid')[1],{'test':1})
        with self.assertRaises(ValueError):s.selected({'profiles':[profiles['profiles'][0]]},'uid')
    def test_families(self):
        self.assertEqual(s.families({'A','B','C'},{'B':['A'],'C':['B']}),{('A','B','C')})
    def test_accessories(self):
        state=dict(s.STATE,items={'A':{'id':'A','name':'Gem','category':'ACCESSORY','tier':'COMMON','obtainment':'yes'},'B':{'id':'B','name':'Ring','category':'ACCESSORY','tier':'RARE','obtainment':'yes'}},parents={'B':['A']},
         offers={('B',False,8):(600,'123456781234123412341234567890ab','RARE')},market_stamp=time.time())
        own={'A':{'name':'Gem','mp':3,'rarity':'COMMON','recomb':False}}
        r=s.accessory_plan(own,state)['rows'][0]
        self.assertEqual(r['id'],'B');self.assertEqual(r['efficiency'],120);self.assertEqual(r['cost'],600);self.assertTrue(r['auction_id']);self.assertEqual(r['cumulative'],600)
        state['market_stamp']=0;self.assertFalse(any(r['cost'] is not None for r in s.accessory_plan(own,state)['rows']))
    def test_pet(self):
        state=dict(s.STATE,pets={'MONKEY':['COMMON','LEGENDARY']},pet_offers={('MONKEY','LEGENDARY'):(300,'abcdefabcdefabcdefabcdefabcdefab')},market_stamp=time.time())
        r=s.pet_plan({'pets_data':{'pets':[{'type':'MONKEY','tier':'COMMON','exp':0}]}},'normal',state)['rows'][0]
        self.assertEqual(r['rarity'],'LEGENDARY');self.assertEqual(r['cost'],300);self.assertFalse(r['complete']);self.assertEqual(r['id'],'PET:MONKEY')
    def test_profile_output(self):
        d=s.profile_result('Tester',{'cute_name':'Apple'},{'leveling':{'experience':1300},'private':'secret'},dict(s.STATE))
        self.assertEqual(d['schema'],1);self.assertEqual(d['profile'],'Apple');self.assertEqual(d['player'],'Tester');self.assertNotIn('secret',json.dumps(d));self.assertEqual(set(d['sections']),{'overview','accessories','attributes','pets'})
if __name__=='__main__':unittest.main()
