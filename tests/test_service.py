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
        self.assertEqual(r['id'],'B');self.assertEqual(r['efficiency'],120);self.assertEqual(r['cost'],600);self.assertTrue(r['auction_id']);self.assertEqual(r['cumulative'],600);self.assertEqual(s.accessory_plan(own,state)['completion'],{'completed':1,'total':1,'basis':'Catalog families owned'})
        state['market_stamp']=0;self.assertFalse(any(r['cost'] is not None for r in s.accessory_plan(own,state)['rows']))
    def test_pet(self):
        state=dict(s.STATE,pets={'MONKEY':['COMMON','LEGENDARY']},pet_offers={('MONKEY','LEGENDARY'):(300,'abcdefabcdefabcdefabcdefabcdefab')},market_stamp=time.time())
        r=s.pet_plan({'pets_data':{'pets':[{'type':'MONKEY','tier':'COMMON','exp':0}]}},'normal',state)['rows'][0]
        self.assertEqual(r['rarity'],'LEGENDARY');self.assertEqual(r['cost'],300);self.assertFalse(r['complete']);self.assertEqual(r['id'],'PET:MONKEY');self.assertEqual(s.pet_plan({'pets_data':{'pets':[{'type':'MONKEY','tier':'COMMON','exp':0}]}},'normal',state)['completion']['completed'],0)
    def test_profile_output(self):
        d=s.profile_result('Tester',{'cute_name':'Apple'},{'leveling':{'experience':1300},'private':'secret'},dict(s.STATE))
        self.assertEqual(d['schema'],1);self.assertEqual(d['profile'],'Apple');self.assertEqual(d['player'],'Tester');self.assertNotIn('secret',json.dumps(d));self.assertEqual(set(d['sections']),{'overview','accessories','attributes','pets'})
    def test_completion_and_partial_data(self):
        self.assertIsNone(s.completion(0,0,'missing'))
        self.assertIsNone(s.completion(3,2,'bad'))
        self.assertNotIn('completion',s.accessory_plan(None,dict(s.STATE)))
        self.assertNotIn('completion',s.pet_plan({'pets_data':{'pets':[]}},'normal',dict(s.STATE)))
    def test_health_and_route_bounds(self):
        import http.client, threading
        from unittest.mock import patch
        from collections import OrderedDict,deque
        server=s.LimitedServer(('127.0.0.1',0),s.Handler)
        thread=threading.Thread(target=server.serve_forever,daemon=True);thread.start()
        def request(path):
            conn=http.client.HTTPConnection('127.0.0.1',server.server_port,timeout=4)
            try:
                conn.request('GET',path);r=conn.getresponse();return r.status,json.loads(r.read())
            finally:conn.close()
        try:
            with patch.object(s,'KEY',''),patch.object(s,'STATE',dict(s.STATE,catalog_stamp=time.time(),market_stamp=0)):
                code,data=request('/healthz')
                self.assertEqual(code,200);self.assertEqual(data['status'],'ready');self.assertTrue(data['catalog_ready']);self.assertFalse(data['market_ready']);self.assertFalse(data['public_profiles_enabled'])
                self.assertEqual(request('/api/mod/v1/profile?player=Friend')[0],503)
                self.assertEqual(request('/api/mod/v1/profile?player=A%20B')[0],400)
                self.assertEqual(request('/etc/passwd')[0],404)
            with patch.object(s,'KEY','fake-approved-test-key'),patch.object(s,'CACHE',OrderedDict()),patch.object(s,'ATTEMPTS',deque()),patch.object(s,'INFLIGHT',set()),patch.object(s,'BACKOFF',0):
                def upstream(url,key=None,maxsize=None):
                    if 'mojang.com' in url:return {'id':'a'*32}
                    self.assertEqual(key,'fake-approved-test-key')
                    return {'profiles':[{'selected':True,'cute_name':'Apple','members':{'a'*32:{'leveling':{'experience':700}}}}]}
                with patch.object(s,'get',side_effect=upstream) as mock:
                    code,data=request('/api/mod/v1/profile?player=Friend')
                    self.assertEqual(code,200);self.assertEqual(data['profile'],'Apple')
                    self.assertEqual(request('/api/mod/v1/profile?player=Friend')[0],200)
                    self.assertEqual(mock.call_count,2)
        finally:server.shutdown();server.server_close()
if __name__=='__main__':unittest.main()
