import os,tempfile,unittest,base64,json
import app
class API(unittest.TestCase):
 def setUp(self):
  self.tmp=tempfile.TemporaryDirectory(); app.DB=self.tmp.name+"/test.db"; app.init()
 def tearDown(self): self.tmp.cleanup()
 def request(self,path,token='',body=None,query=None):
  with app.db() as c: return app.route(c,"GET" if body is None else "POST",path,query or {},body or {},'Bearer '+token if token else '')
 def user(self,name): return self.request('/register',body={'login':name,'password':'password123','name':name})
 def test_chat_calls_and_access(self):
  a,b,x=[self.user(i) for i in ('artem','boris','outsider')]; at,bt,xt=[i['token'] for i in (a,b,x)]; aid,bid=[i['user']['id'] for i in (a,b)]
  chat=self.request('/chats',at,{'peer':bid})['id']; self.assertEqual(self.request('/chats',bt,{'peer':aid})['id'],chat)
  path=f'/chats/{chat}/messages'; mid=self.request(path,at,{'text':'Привет!'})['id']; self.assertEqual(self.request(path,bt)[0]['text'],'Привет!')
  self.assertEqual(self.request('/chats',bt)[0]['unread'],1); self.request(f'/chats/{chat}/read',bt,{})
  self.assertEqual(self.request(path,at)[0]['read'],1)
  self.request(f'/messages/{mid}/edit',at,{'text':'Новое'}); self.assertEqual(self.request(path,bt)[0]['text'],'Новое')
  with self.assertRaises(app.Error): self.request(path,xt)
  attachment=self.request(path,bt,{'kind':'file','data':base64.b64encode(b'hello').decode(),'file_name':'x.txt'})['id']; self.assertEqual(self.request(f'/messages/{attachment}/attachment',at)['data'],'aGVsbG8=')
  with self.assertRaises(app.Error): self.request(f'/messages/{attachment}/attachment',xt)
  group=self.request('/chats',at,{'kind':'group','name':'Друзья','members':[bid,x['user']['id']]})['id']; self.assertTrue(any(c['id']==group for c in self.request('/chats',xt)))
  call=self.request('/calls',at,{'peer':bid,'video':True})['id']; self.assertEqual(self.request(f'/calls/{call}/accept',bt,{})['status'],'accepted')
  self.request(f'/calls/{call}/signals',at,{'kind':'offer','payload':{'sdp':'test'}})
  self.assertEqual(self.request(f'/calls/{call}/signals',bt)[0]['kind'],'offer')
  with self.assertRaises(app.Error): self.request(f'/calls/{call}/signals',xt)
  self.request(f'/calls/{call}/end',bt,{}); self.assertEqual(self.request(f'/calls/{call}',at)['status'],'ended')
  self.request('/logout',at,{})
  with self.assertRaises(app.Error): self.request('/me',at)
if __name__=='__main__': unittest.main()
