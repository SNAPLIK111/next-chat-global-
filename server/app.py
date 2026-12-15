"""Liniya messenger API. Python 3.11+, no third-party dependencies."""
import base64, hashlib, hmac, json, os, re, secrets, sqlite3, time
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from urllib.parse import urlparse, parse_qs

DB = os.environ.get("DATABASE_PATH", "liniya.sqlite3")
MAX_FILE = 8*1024*1024
def db():
    c = sqlite3.connect(DB, timeout=15)
    c.row_factory = sqlite3.Row
    c.execute("PRAGMA foreign_keys=ON")
    return c

def init():
    with db() as c:
        c.executescript("""
        PRAGMA journal_mode=WAL;
        CREATE TABLE IF NOT EXISTS users(id INTEGER PRIMARY KEY, login TEXT UNIQUE NOT NULL, name TEXT NOT NULL, password TEXT NOT NULL, avatar TEXT NOT NULL DEFAULT '', bio TEXT NOT NULL DEFAULT '', seen INTEGER DEFAULT 0);
        CREATE TABLE IF NOT EXISTS sessions(token TEXT PRIMARY KEY, user INTEGER NOT NULL REFERENCES users(id), expires INTEGER NOT NULL);
        CREATE TABLE IF NOT EXISTS chats(id INTEGER PRIMARY KEY, kind TEXT NOT NULL, name TEXT NOT NULL DEFAULT '', dm_key TEXT UNIQUE, owner INTEGER REFERENCES users(id));
        CREATE TABLE IF NOT EXISTS members(chat INTEGER REFERENCES chats(id), user INTEGER REFERENCES users(id), read_id INTEGER DEFAULT 0, PRIMARY KEY(chat,user));
        CREATE TABLE IF NOT EXISTS messages(id INTEGER PRIMARY KEY AUTOINCREMENT, chat INTEGER REFERENCES chats(id), sender INTEGER REFERENCES users(id), text TEXT NOT NULL, kind TEXT NOT NULL, file_name TEXT NOT NULL DEFAULT '', data TEXT NOT NULL DEFAULT '', created INTEGER NOT NULL, edited INTEGER NOT NULL DEFAULT 0);
        CREATE INDEX IF NOT EXISTS message_chat ON messages(chat,id);
        CREATE TABLE IF NOT EXISTS calls(id INTEGER PRIMARY KEY AUTOINCREMENT, caller INTEGER REFERENCES users(id), callee INTEGER REFERENCES users(id), video INTEGER NOT NULL, status TEXT NOT NULL, created INTEGER NOT NULL, updated INTEGER NOT NULL);
        CREATE TABLE IF NOT EXISTS signals(id INTEGER PRIMARY KEY AUTOINCREMENT, call INTEGER REFERENCES calls(id), sender INTEGER REFERENCES users(id), kind TEXT NOT NULL, payload TEXT NOT NULL);
        """)
def now(): return int(time.time())
def rows(c, q, args=()): return [dict(x) for x in c.execute(q,args)]
def one(c,q,args=()): return c.execute(q,args).fetchone()
def pw_hash(password, salt=None):
    salt=salt or secrets.token_hex(16)
    return salt + "$" + hashlib.pbkdf2_hmac("sha256",password.encode(),bytes.fromhex(salt),310000).hex()
def public(c, uid):
    row=one(c,"SELECT id,login,name,avatar,bio,seen FROM users WHERE id=?",(uid,))
    if row is None: raise Error(404,"Пользователь не найден")
    return dict(row)
class Error(Exception):
    def __init__(self,status,detail): self.status,self.detail=status,detail
def require(ok,detail="Недопустимый запрос",status=400):
    if not ok: raise Error(status,detail)
def member(c,chat,uid):
    require(one(c,"SELECT 1 FROM members WHERE chat=? AND user=?",(chat,uid)),"Чат не найден",404)
def b64(value,limit):
    require(isinstance(value,str) and len(value)<=((limit+2)//3)*4,"Файл слишком большой",413)
    try: raw=base64.b64decode(value,validate=True)
    except Exception: raise Error(400,"Некорректный файл")
    require(len(raw)<=limit,"Файл слишком большой",413)
    return value
def message_rows(c,chat,uid,after=0):
    # Attachment bytes are requested separately to keep refresh responses light.
    q="""SELECT m.id,m.chat,m.sender,u.name AS sender_name,m.text,m.kind,m.file_name,m.created,m.edited,
          CASE WHEN EXISTS(SELECT 1 FROM members WHERE chat=m.chat AND user<>? AND read_id>=m.id) THEN 1 ELSE 0 END AS read
          FROM messages m JOIN users u ON u.id=m.sender WHERE m.chat=?"""
    if after: return rows(c,q+" AND m.id>? ORDER BY m.id LIMIT 200",(uid,chat,after))
    return list(reversed(rows(c,q+" ORDER BY m.id DESC LIMIT 100",(uid,chat))))
def call_public(c,r):
    a=dict(r); a["caller_name"]=public(c,a["caller"])["name"]; a["callee_name"]=public(c,a["callee"])["name"]; return a
def route(c, method, path, query, body, auth):
    if path=="/health": return {"ok":True,"version":"1.0"}
    if path in ("/register","/login") and method=="POST":
        login=str(body.get("login","")).strip().lower(); password=str(body.get("password",""))
        require(re.fullmatch(r"[a-z0-9_]{3,30}",login),"Логин: 3–30 латинских букв, цифр или _")
        require(8<=len(password)<=128,"Пароль: от 8 до 128 символов")
        if path=="/register":
            name=str(body.get("name","")).strip(); require(1<=len(name)<=60,"Укажите имя")
            try: uid=c.execute("INSERT INTO users(login,name,password,seen) VALUES(?,?,?,?)",(login,name,pw_hash(password),now())).lastrowid
            except sqlite3.IntegrityError: raise Error(409,"Этот логин занят")
        else:
            u=one(c,"SELECT * FROM users WHERE login=?",(login,))
            if not u or not hmac.compare_digest(u["password"],pw_hash(password,u["password"].split("$")[0])): raise Error(401,"Неверный логин или пароль")
            uid=u["id"]
        token=secrets.token_urlsafe(40); c.execute("INSERT INTO sessions VALUES(?,?,?)",(hashlib.sha256(token.encode()).hexdigest(),uid,now()+30*86400))
        return {"token":token,"user":public(c,uid)}
    require(auth.startswith("Bearer "),"Необходим вход",401)
    key=hashlib.sha256(auth[7:].encode()).hexdigest()
    s=one(c,"SELECT user FROM sessions WHERE token=? AND expires>?",(key,now()))
    require(s is not None,"Сессия истекла",401); uid=s["user"]
    c.execute("UPDATE users SET seen=? WHERE id=? AND seen<?",(now(),uid,now()-15))
    if path=="/logout" and method=="POST":
        c.execute("DELETE FROM sessions WHERE token=?",(key,)); return {"ok":True}
    if path=="/me":
        if method=="POST":
            p=public(c,uid); name=str(body.get("name",p["name"])).strip(); bio=str(body.get("bio",p["bio"]))[:160]
            require(1<=len(name)<=60,"Укажите имя")
            avatar=b64(body.get("avatar",p["avatar"]),300000)
            c.execute("UPDATE users SET name=?,bio=?,avatar=? WHERE id=?",(name,bio,avatar,uid))
        return public(c,uid)
    if path=="/people":
        q=query.get("q",[""])[0].casefold()[:60]
        people=rows(c,"SELECT id,login,name,avatar,bio,seen FROM users WHERE id<>? ORDER BY name LIMIT 500",(uid,))
        return [p for p in people if q in p["name"].casefold() or q in p["login"].casefold()][:60]
    if path=="/chats":
        if method=="POST":
            kind=body.get("kind","dm")
            if kind=="dm":
                peer=int(body["peer"]); require(peer!=uid); public(c,peer)
                k=":".join(map(str,sorted((uid,peer))))
                c.execute("INSERT OR IGNORE INTO chats(kind,dm_key,owner) VALUES('dm',?,?)",(k,uid))
                chat=one(c,"SELECT id FROM chats WHERE dm_key=?",(k,))["id"]; peers=[uid,peer]
            else:
                require(kind=="group","Неверный тип чата"); name=str(body.get("name","")).strip(); require(1<=len(name)<=80,"Введите название группы")
                peers=list(set([uid]+[int(x) for x in body.get("members",[])])); require(2<=len(peers)<=50,"Добавьте участников")
                for p in peers: public(c,p)
                chat=c.execute("INSERT INTO chats(kind,name,owner) VALUES('group',?,?)",(name,uid)).lastrowid
            c.executemany("INSERT OR IGNORE INTO members(chat,user) VALUES(?,?)",[(chat,p) for p in peers]); return {"id":chat}
        out=[]
        for r in rows(c,"SELECT ch.*,m.read_id FROM chats ch JOIN members m ON m.chat=ch.id WHERE m.user=?",(uid,)):
            peer=one(c,"SELECT user FROM members WHERE chat=? AND user<>?",(r["id"],uid))
            last=one(c,"SELECT id,text,kind,created FROM messages WHERE chat=? ORDER BY id DESC LIMIT 1",(r["id"],))
            r["peer"]=peer["user"] if r["kind"]=="dm" and peer else 0
            u=public(c,r["peer"]) if r["peer"] else None
            r["name"]=u["name"] if u else r["name"]; r["avatar"]=u["avatar"] if u else ""; r["seen"]=u["seen"] if u else 0
            r["last"]=dict(last) if last else None
            r["unread"]=one(c,"SELECT count(*) n FROM messages WHERE chat=? AND id>? AND sender<>?",(r["id"],r["read_id"],uid))["n"]
            out.append(r)
        return sorted(out,key=lambda r:r["last"]["id"] if r["last"] else 0,reverse=True)
    m=re.fullmatch(r"/chats/(\d+)/messages",path)
    if m:
        chat=int(m[1]); member(c,chat,uid)
        if method=="POST":
            kind=body.get("kind","text"); require(kind in ("text","image","audio","file"))
            txt=str(body.get("text","")).strip(); require(len(txt)<=8000,"Слишком длинное сообщение")
            data=""; filename=""
            if kind=="text": require(bool(txt),"Пустое сообщение")
            else:
                data=b64(body.get("data",""),MAX_FILE); require(bool(data),"Пустой файл"); filename=str(body.get("file_name","file"))[:120]
            mid=c.execute("INSERT INTO messages(chat,sender,text,kind,file_name,data,created) VALUES(?,?,?,?,?,?,?)",(chat,uid,txt,kind,filename,data,now())).lastrowid
            return {"id":mid}
        return message_rows(c,chat,uid,int(query.get("after",["0"])[0]))
    m=re.fullmatch(r"/chats/(\d+)/read",path)
    if m and method=="POST":
        chat=int(m[1]); member(c,chat,uid); last=one(c,"SELECT max(id) n FROM messages WHERE chat=?",(chat,))["n"] or 0
        c.execute("UPDATE members SET read_id=max(read_id,?) WHERE chat=? AND user=?",(last,chat,uid)); return {"ok":True}
    m=re.fullmatch(r"/messages/(\d+)/(attachment|edit|delete)",path)
    if m:
        r=one(c,"SELECT * FROM messages WHERE id=?",(int(m[1]),)); require(r is not None,"Сообщение не найдено",404); member(c,r["chat"],uid)
        if m[2]=="attachment" and method=="GET": return {"data":r["data"],"file_name":r["file_name"],"kind":r["kind"]}
        require(method=="POST" and uid==r["sender"],"Нет доступа",403)
        if m[2]=="delete": c.execute("DELETE FROM messages WHERE id=?",(r["id"],))
        elif m[2]=="edit":
            txt=str(body.get("text","")).strip(); require(r["kind"]=="text" and 1<=len(txt)<=8000); c.execute("UPDATE messages SET text=?,edited=1 WHERE id=?",(txt,r["id"]))
        else: raise Error(404,"Не найдено")
        return {"ok":True}
    if path=="/ice":
        # TURN configuration belongs to the deployer. Never use public demo TURN credentials.
        return {"servers":json.loads(os.environ.get("ICE_SERVERS",'[{"urls":["stun:stun.l.google.com:19302"]}]'))}
    if path=="/calls":
        c.execute("UPDATE calls SET status='ended',updated=? WHERE status IN ('ringing','accepted') AND updated<?",(now(),now()-120 if method=="GET" else now()-120))
        if method=="POST":
            peer=int(body["peer"]); public(c,peer); require(peer!=uid)
            require(not one(c,"SELECT 1 FROM calls WHERE status IN ('ringing','accepted') AND (caller IN (?,?) OR callee IN (?,?))",(uid,peer,uid,peer)),"Абонент занят",409)
            cid=c.execute("INSERT INTO calls(caller,callee,video,status,created,updated) VALUES(?,?,?,'ringing',?,?)",(uid,peer,int(bool(body.get("video"))),now(),now())).lastrowid
            return call_public(c,one(c,"SELECT * FROM calls WHERE id=?",(cid,)))
        return [call_public(c,r) for r in rows(c,"SELECT * FROM calls WHERE caller=? OR callee=? ORDER BY id DESC LIMIT 40",(uid,uid))]
    m=re.fullmatch(r"/calls/(\d+)(?:/(signals|accept|end|heartbeat))?",path)
    if m:
        cid=int(m[1]); action=m[2]; r=one(c,"SELECT * FROM calls WHERE id=?",(cid,)); require(r and uid in (r["caller"],r["callee"]),"Звонок не найден",404)
        if action=="accept" and method=="POST":
            require(uid==r["callee"] and r["status"]=="ringing","Звонок уже завершён",409); c.execute("UPDATE calls SET status='accepted',updated=? WHERE id=?",(now(),cid))
        elif action=="end" and method=="POST": c.execute("UPDATE calls SET status='ended',updated=? WHERE id=?",(now(),cid))
        elif action=="heartbeat" and method=="POST":
            if r["status"]=="accepted": c.execute("UPDATE calls SET updated=? WHERE id=?",(now(),cid))
        elif action=="signals":
            if method=="POST":
                require(r["status"]=="accepted","Звонок не принят",409); kind=body.get("kind"); payload=body.get("payload")
                require(kind in ("offer","answer","ice") and isinstance(payload,dict) and len(json.dumps(payload))<=65536)
                c.execute("INSERT INTO signals(call,sender,kind,payload) VALUES(?,?,?,?)",(cid,uid,kind,json.dumps(payload))); return {"ok":True}
            result=rows(c,"SELECT id,kind,payload FROM signals WHERE call=? AND sender<>? AND id>? ORDER BY id LIMIT 200",(cid,uid,int(query.get("after",["0"])[0])))
            for item in result: item["payload"]=json.loads(item["payload"])
            return result
        return call_public(c,one(c,"SELECT * FROM calls WHERE id=?",(cid,)))
    raise Error(404,"Маршрут не найден")

class Handler(BaseHTTPRequestHandler):
    def answer(self):
        try:
            u=urlparse(self.path); body={}
            if self.command=="POST":
                size=int(self.headers.get("Content-Length","0")); require(0<=size<=12*1024*1024,"Файл слишком большой",413)
                body=json.loads(self.rfile.read(size) or b"{}"); require(isinstance(body,dict))
            with db() as c:
                result=route(c,self.command,u.path,parse_qs(u.query),body,self.headers.get("Authorization",""))
            status=200
        except Error as e: status,result=e.status,{"detail":e.detail}
        except (ValueError,TypeError,KeyError,OverflowError): status,result=400,{"detail":"Некорректный запрос"}
        except Exception as e:
            print("API error:",type(e).__name__,flush=True); status,result=500,{"detail":"Ошибка сервера"}
        payload=json.dumps(result,ensure_ascii=False,separators=(",",":")).encode()
        self.send_response(status); self.send_header("Content-Type","application/json; charset=utf-8"); self.send_header("Content-Length",str(len(payload))); self.send_header("Cache-Control","no-store"); self.end_headers(); self.wfile.write(payload)
    do_GET=do_POST=answer
    def log_message(self,fmt,*args): pass
if __name__=="__main__":
    os.makedirs(os.path.dirname(os.path.abspath(DB)),exist_ok=True); init()
    ThreadingHTTPServer(("0.0.0.0",int(os.environ.get("PORT","8000"))),Handler).serve_forever()
