import os, pathlib, tempfile, unittest, sys
sys.path.insert(0,str(pathlib.Path(__file__).resolve().parents[1]/'data-service'))
from development import DevelopmentStore, DevelopmentError, KeyRejected
TOKEN='T'*43
KEY='k'*36
class DevelopmentTests(unittest.TestCase):
    def test_private_store_and_replacement(self):
        with tempfile.TemporaryDirectory() as directory:
            path=pathlib.Path(directory)/'development.key'
            store=DevelopmentStore(TOKEN,str(path))
            self.assertTrue(store.authorized('Bearer '+TOKEN))
            self.assertFalse(store.authorized('Bearer SafeDrift'))
            self.assertFalse(store.authorized(None))
            self.assertEqual(store.status(),{'code':'key_required'})
            self.assertEqual(store.submit(KEY,lambda _: {'player':'SafeDrift'}),{'code':'key_valid'})
            self.assertEqual(path.stat().st_mode&0o777,0o600)
            self.assertEqual(store.profile(lambda _: self.fail('cached result should be used')),{'player':'SafeDrift'})
            self.assertNotIn(KEY,str(store.status()))
            reopened=DevelopmentStore(TOKEN,str(path))
            self.assertEqual(reopened.status(),{'code':'key_saved'})
            def rejected(_):raise KeyRejected()
            with self.assertRaises(DevelopmentError):reopened.submit('x'*36,rejected)
            self.assertEqual(path.read_text().strip(),KEY)
            reopened.due=0
            with self.assertRaises(DevelopmentError) as error:reopened.profile(rejected)
            self.assertEqual(error.exception.code,'key_rejected')
            self.assertFalse(path.exists())
            self.assertEqual(reopened.status(),{'code':'key_rejected'})
    def test_unavailable_is_not_expiration(self):
        with tempfile.TemporaryDirectory() as directory:
            path=pathlib.Path(directory)/'development.key'
            s=DevelopmentStore(TOKEN,str(path))
            s.submit(KEY,lambda _:None)
            s.due=0
            def limited(_):raise DevelopmentError('upstream_rate_limited',429)
            with self.assertRaises(DevelopmentError):s.profile(limited)
            self.assertTrue(path.exists())
            self.assertEqual(s.status(),{'code':'key_valid'})
    def test_shared_secret_directory_rejected(self):
        with tempfile.TemporaryDirectory() as directory:
            os.chmod(directory,0o755)
            s=DevelopmentStore(TOKEN,str(pathlib.Path(directory)/'development.key'))
            self.assertFalse(s.enabled)
            self.assertFalse(s.authorized('Bearer '+TOKEN))
if __name__=='__main__':unittest.main()

class OwnerRouteTests(unittest.TestCase):
    def test_authenticated_routes_do_not_enable_public_tracking(self):
        import service, threading, http.client, json
        from http.server import ThreadingHTTPServer
        from unittest.mock import patch
        with tempfile.TemporaryDirectory() as directory:
            store=DevelopmentStore(TOKEN,str(pathlib.Path(directory)/'development.key'))
            server=ThreadingHTTPServer(('127.0.0.1',0),service.Handler)
            thread=threading.Thread(target=server.serve_forever,daemon=True)
            def req(method,path,token=None,body=None):
                headers={}
                if token:headers['Authorization']='Bearer '+token
                if body is not None:headers['Content-Type']='application/json'
                conn=http.client.HTTPConnection('127.0.0.1',server.server_port,timeout=4)
                try:
                    conn.request(method,path,body,headers)
                    r=conn.getresponse()
                    return r.status,json.loads(r.read())
                finally:conn.close()
            try:
                with patch.object(service,'DEV',store),patch.object(service,'KEY',''),patch.object(service,'development_profile',lambda _: {'player':'SafeDrift'}):
                    thread.start()
                    base='/api/mod/v1/development/'
                    self.assertEqual(req('GET',base+'status')[0],401)
                    self.assertEqual(req('POST',base+'key','SafeDrift',json.dumps({'key':KEY}))[0],401)
                    self.assertEqual(req('GET',base+'status',TOKEN),(200,{'code':'key_required'}))
                    self.assertEqual(req('POST',base+'key',TOKEN,json.dumps({'key':KEY})),(200,{'code':'key_valid'}))
                    self.assertEqual(req('GET',base+'profile',TOKEN),(200,{'player':'SafeDrift'}))
                    self.assertEqual(req('GET',base+'profile?player=Friend123',TOKEN)[0],404)
                    self.assertEqual(req('GET','/api/mod/v1/profile?player=Friend123')[0],503)
                    self.assertEqual(req('GET','/api/mod/v1/profile?player=SafeDrift',TOKEN)[0],503)
            finally:
                server.shutdown();server.server_close()
