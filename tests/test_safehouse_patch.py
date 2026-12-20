import sys, unittest, time
from pathlib import Path
sys.path.insert(0,str(Path(__file__).resolve().parents[1]/'data-service'))
import service as s

class SafehousePatch(unittest.TestCase):
    def test_catalog_progress_independent_of_price(self):
        cat={'A':dict(id='A',name='A',category='ACCESSORY',tier='LEGENDARY',obtainment='yes')}
        state=dict(s.STATE,items=cat,parents={'A':[]},market_stamp=0,bazaar_stamp=0)
        own={'A':dict(name='A',mp=16,rarity='LEGENDARY',recomb=False,enrichment=None)}
        metrics=lambda own:{r['label']:r['value'] for r in s.accessory_plan(own,state)['metrics']}
        self.assertEqual(metrics(own)['Magical Power'],'16 / 22')
        self.assertEqual(metrics(own)['Recombs left'],'1')
        self.assertEqual(metrics(own)['Enrichments left'],'1')
        own['A'].update(mp=22,rarity='MYTHIC',recomb=True,enrichment='CRITICAL_CHANCE')
        self.assertNotIn('Recombs left',metrics(own))
        self.assertNotIn('Enrichments left',metrics(own))
        self.assertEqual(metrics(own)['Magical Power'],'22 / 22')

    def test_direct_depth_and_material(self):
        r=dict(code='C1',product_id='SHARD_TEST',name='Test Shard',rarity='COMMON',to_max=4,level=9)
        report=dict(rows=[r],unknown_stack_ids=[])
        baz={'SHARD_TEST':dict(buy_summary=[dict(pricePerUnit=10,amount=2),dict(pricePerUnit=20,amount=2)])}
        row=s.direct_attribute_rows(report,baz,dict(s.STATE),{'C1':dict(title='Test Bonus')})[0]
        self.assertEqual(row['cost'],60)
        self.assertEqual(row['cumulative'],60)
        self.assertEqual(row['shopping'][0]['quantity'],4)
        self.assertEqual(row['shopping'][0]['id'],'SHARD_TEST')
        self.assertEqual(row['details'],['Test Bonus'])
        self.assertIsNone(s.direct_attribute_rows(report,{},dict(s.STATE),{})[0]['cost'])
