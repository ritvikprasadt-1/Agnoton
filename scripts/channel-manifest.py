"""Emit the public manifest for a signed Power update candidate."""

import hashlib
import json
import os
import re
import sys
from pathlib import Path

directory = Path(sys.argv[1])
package_line = (directory / "package.txt").read_text().splitlines()[0]
attributes = dict(re.findall(r"(\w+)='([^']+)'", package_line))
assert attributes["name"] == "com.agnoton.app.power"
signature = (directory / "signature.txt").read_text()
signer = re.search(r"certificate SHA-256 digest: ([0-9a-f]{64})", signature)
assert signer, "Verified signer digest missing"
apk = directory / "agnoton-power.apk"
with apk.open("rb") as stream:
    checksum = hashlib.file_digest(stream, "sha256").hexdigest()
channel = os.environ["RELEASE_CHANNEL"]
assert channel in {"stable", "beta"}
version = attributes["versionName"]
tag = f"power-{channel}-v{version}"
metadata = {
    "schema": 1,
    "channel": channel,
    "package": attributes["name"],
    "version": version,
    "versionCode": int(attributes["versionCode"]),
    "apk": f"https://github.com/{os.environ['GITHUB_REPOSITORY']}/releases/download/{tag}/{apk.name}",
    "bytes": apk.stat().st_size,
    "sha256": checksum,
    "signerSha256": signer.group(1),
}
(directory / f"{channel}.json").write_text(json.dumps(metadata, indent=2) + "\n")
