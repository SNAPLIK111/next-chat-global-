import os,re
from pathlib import Path
url=os.environ.get("LINIYA_API_URL","https://render-next-chat.onrender.com").rstrip("/")
assert re.fullmatch(r"https://[a-zA-Z0-9.-]+(?::\d+)?",url), "Invalid HTTPS server"
p=Path("ios/Sources/API.swift")
s=p.read_text()
p.write_text(re.sub(r'static let base = "[^"]+"',f'static let base = "{url}"',s))
