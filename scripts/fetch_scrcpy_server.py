#!/usr/bin/env python3
"""Fetch the pinned, unmodified Scrcpy Android server and license for the client APK."""
from hashlib import sha256
from pathlib import Path
from urllib.request import Request, urlopen
import os
import tempfile

VERSION = "5.0.1"
URL = f"https://github.com/Genymobile/scrcpy/releases/download/v{VERSION}/scrcpy-server-v{VERSION}"
SHA256 = "764eb6f79811d5211fe9df341120882ba9994c7a61b897d7bf3fb662e53bc536"
ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "client" / "src" / "main" / "assets"
LICENSE = ROOT / "third_party" / "scrcpy" / "LICENSE"


def main() -> None:
    if not LICENSE.is_file():
        raise SystemExit(f"Missing upstream license: {LICENSE}")
    ASSETS.mkdir(parents=True, exist_ok=True)
    fd, temp_name = tempfile.mkstemp(prefix="scrcpy-server-", dir=ASSETS)
    try:
        digest = sha256()
        size = 0
        request = Request(URL, headers={"User-Agent": "CarTerminal-build/0.4.3"})
        with os.fdopen(fd, "wb") as output, urlopen(request, timeout=60) as response:
            while chunk := response.read(64 * 1024):
                size += len(chunk)
                if size > 2 * 1024 * 1024:
                    raise SystemExit("Scrcpy server exceeds expected size limit")
                digest.update(chunk)
                output.write(chunk)
        actual = digest.hexdigest()
        if actual != SHA256:
            raise SystemExit(f"Scrcpy server checksum mismatch: {actual}")
        if size != 733930:
            raise SystemExit(f"Unexpected Scrcpy server size: {size}")
        os.replace(temp_name, ASSETS / f"scrcpy-server-v{VERSION}.jar")
        (ASSETS / "scrcpy-LICENSE.txt").write_bytes(LICENSE.read_bytes())
        (ASSETS / "scrcpy-NOTICE.txt").write_text(
            f"Scrcpy Android server v{VERSION}, unmodified upstream release.\n"
            "Copyright Genymobile and scrcpy contributors. Licensed under Apache-2.0.\n"
            "Source: https://github.com/Genymobile/scrcpy/tree/v5.0.1\n"
            f"SHA-256: {SHA256}\n",
            encoding="utf-8",
        )
        print(f"Verified Scrcpy server v{VERSION}: {size} bytes, SHA-256 {actual}")
    finally:
        if os.path.exists(temp_name):
            os.unlink(temp_name)


if __name__ == "__main__":
    main()
