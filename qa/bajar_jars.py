"""Baja de Modrinth (comprobando sha512) los jars del banco: server Fabric 1.21 con el Syncmatica ORIGINAL sakura.5."""
import hashlib, json, sys, urllib.request
from pathlib import Path
dest = Path(__file__).resolve().parent / "jars"; dest.mkdir(exist_ok=True)
UA = {"User-Agent": "wavematica-qa"}
def get(u): return urllib.request.urlopen(urllib.request.Request(u, headers=UA)).read()
want = {"syncmatica": "sakura.5", "servux": "0.3.17", "fabric-api": "0.102.0+1.21"}
for slug, ver in want.items():
    vs = json.loads(get(f"https://api.modrinth.com/v2/project/{slug}/version?game_versions=%5B%221.21%22%5D&loaders=%5B%22fabric%22%5D"))
    v = next(v for v in vs if ver in v["version_number"] or any(ver in f["filename"] for f in v["files"]))
    f = next((f for f in v["files"] if f["primary"]), v["files"][0])
    data = get(f["url"])
    if hashlib.sha512(data).hexdigest() != f["hashes"]["sha512"]: sys.exit(f"sha512 mal: {f['filename']}")
    (dest / f["filename"]).write_bytes(data); print("ok", f["filename"])
(dest / "fabric-server.jar").write_bytes(get("https://meta.fabricmc.net/v2/versions/loader/1.21/0.16.14/1.1.0/server/jar")); print("ok fabric-server.jar")
