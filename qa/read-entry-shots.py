"""Read the disposable preview's UI-test screenshots from adb instrument output."""
import base64
import sys
from pathlib import Path

names = {"entry", "chosen", "meal", "house", "period", "history", "search"}
if "--library" in sys.argv:
    names = {"category-edit", "category-library", "category-entry", "category-merge"}
if "--wide" in sys.argv:
    names = {"controls","narrow","phone","home","ledger","threshold","landscape","hinge","tablet","stats"}
shots = {name: bytearray() for name in names}
ok = False
for line in sys.stdin:
    if line.startswith("INSTRUMENTATION_STATUS: chunk="):
        name, encoded = line.split("=", 1)[1].strip().split()
        shots[name].extend(base64.b64decode(encoded, validate=True))
    else:
        if line.strip() == "INSTRUMENTATION_RESULT: result=PASS":
            ok = True
        if "STATUS_CODE" not in line:
            print(line.rstrip())
if not ok:
    sys.exit("UI checks did not complete successfully")
out = Path("build/entry-shots")
out.mkdir(exist_ok=True, parents=True)
for name, data in shots.items():
    if not data.startswith(b"\x89PNG") or b"IEND" not in data[-12:]:
        sys.exit("Missing screenshot: " + name)
    (out / (name + ".png")).write_bytes(data)
