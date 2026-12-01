import hashlib
import json
import pathlib
import sys

directory = pathlib.Path(sys.argv[1])
version = int(sys.argv[2])
tag = sys.argv[3]
files = {}
for name in ("server.apk", "client.apk"):
    data = (directory / name).read_bytes()
    if not 0 < len(data) <= 128 * 1024 * 1024:
        raise ValueError("Invalid APK size")
    files[name] = {"sha256": hashlib.sha256(data).hexdigest(), "size": len(data)}
(directory / "update.json").write_text(json.dumps({"schemaVersion": 1, "versionCode": version, "releaseTag": tag, "files": files}, indent=2) + "\n", encoding="utf-8")
