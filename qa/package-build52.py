"""Build 52 private preview artifact publisher. New destination only; no external service."""
import argparse, hashlib, json, os, re, shutil, stat, tempfile, zipfile
from pathlib import Path, PurePosixPath
ROOT=Path(__file__).resolve().parents[1]
NAME="NeverLeak-2.0.0-alpha.6-Build52"
FROZEN="44845ad2f8498fecd82dfca852f7e7c439ea61abb1789aad329902e16edd64f9"
def sha(b):return hashlib.sha256(b).hexdigest()
def digest(p):return sha(p.read_bytes())
def main():
    pa=argparse.ArgumentParser();pa.add_argument("--baseline",type=Path,required=True);pa.add_argument("--new-destination",type=Path,required=True);args=pa.parse_args()
    assert digest(args.baseline)==FROZEN,"Not frozen r5 full source"
    out=args.new_destination.resolve()
    if out.exists():raise FileExistsError(out)
    assert out.parent.is_dir(),"Missing parent"
    with zipfile.ZipFile(args.baseline) as z: names={s.split("/",1)[1] for s in z.namelist()};assert len(names)==457
    # New source only from project code/documentation areas; no credentials, user data, local logs or build caches.
    for sub in ["app/src","engine/src","qa","docs"]:
        for f in (ROOT/sub).rglob("*"):
            if not f.is_file():continue
            n=f.relative_to(ROOT).as_posix()
            if any(x in n.split("/") for x in ("target","build","dist",".git",".gradle","__pycache__","build52-logs")):continue
            if f.suffix.lower() in (".java",".rs",".xml",".py",".md",".sh",".ps1"):names.add(n)
    names.update(['qa/Build52-ui-index.json','qa/Build52-math-result.json','tools/build52/Rebuild-Native.ps1','tools/build52/Set-LocalEnv.ps1'])
    for p in (ROOT/"UI/images").glob("b52-final-*.png"):
        assert re.fullmatch(r"b52-[a-z0-9_-]+\.png",p.name) and p.stat().st_size<8*1024*1024
        names.add(p.relative_to(ROOT).as_posix())
    app=ROOT/"app/build/outputs/apk/debug/app-debug.apk";qadoc=ROOT/"qa/Build52.md";notes=ROOT/"RELEASE_NOTES.md"
    assert app.is_file() and digest(app) in qadoc.read_text("utf8") and digest(app) in notes.read_text("utf8")
    with zipfile.ZipFile(app) as z:
        abi=sorted(n for n in z.namelist() if n.startswith("lib/") and n.endswith(".so"));assert len(abi)==4
        for n in abi:assert z.read(n)==(ROOT/"app/src/main/jniLibs"/n[4:]).read_bytes()
    required={"engine/src/plans.rs","engine/src/plans/action.rs","engine/src/plans/projection.rs","engine/src/plan_math.rs","app/src/main/java/app/neverleak/android/PlanUi.java","qa/Build52.md","qa/package-build52.py","docs/BUILD52-PLAN-RFC.md"}
    assert required<=names,required-names
    tmp=Path(tempfile.mkdtemp(prefix="Build52-stage-",dir=out.parent))
    shutil.copyfile(app,tmp/(NAME+".apk"));shutil.copyfile(notes,tmp/"RELEASE_NOTES.md");shutil.copyfile(qadoc,tmp/"QA-Build52.md")
    for small in [False,True]:
        dest=tmp/(NAME+("-dev.zip" if small else "-source.zip"));records={}
        with zipfile.ZipFile(dest,"w",compression=zipfile.ZIP_DEFLATED,compresslevel=7) as z:
            for n in sorted(names):
                f=(ROOT/n).resolve();p=PurePosixPath(n)
                assert not p.is_absolute() and ".." not in p.parts and f.is_file() and f.is_relative_to(ROOT)
                assert not re.search(r"(?i)(^|/)(\.git|\.gradle|build|target|dist|build52-logs)(/|$)|local\.properties|\.(apk|keystore|jks|pem|key|tide|island)$",n)
                if small and n.startswith("UI/images/") and not n.startswith(("UI/images/b50-","UI/images/b51-","UI/images/b52-")):continue
                data=f.read_bytes();name=NAME+"/"+n;item=zipfile.ZipInfo(name,(2026,12,28,0,0,0));item.create_system=3;item.external_attr=(stat.S_IFREG|(0o755 if n=="gradlew" or n.endswith(".sh") else 0o644))<<16;item.compress_type=zipfile.ZIP_DEFLATED
                z.writestr(item,data);records[name]=sha(data)
        with zipfile.ZipFile(dest) as z:
            assert z.testzip() is None and set(z.namelist())==set(records) and all(sha(z.read(n))==h for n,h in records.items())
        print(dest.name,len(records),digest(dest))
    shots=sorted(n for n in names if n.startswith('UI/images/b52-') and n.endswith('.png'))
    if shots:
        gallery=tmp/(NAME+'-UI-checks.zip')
        with zipfile.ZipFile(gallery,'w',zipfile.ZIP_DEFLATED) as z:
            for n in shots:z.writestr(PurePosixPath(n).name,(ROOT/n).read_bytes())
        with zipfile.ZipFile(gallery) as z:
            assert z.testzip() is None and all(z.read(PurePosixPath(n).name)==(ROOT/n).read_bytes() for n in shots)
    files=sorted(f for f in tmp.iterdir() if f.is_file())
    (tmp/"SHA256SUMS.txt").write_text("".join(digest(f)+"  "+f.name+"\n" for f in files),encoding="utf8",newline="\n")
    if out.exists():raise FileExistsError(out)
    os.rename(tmp,out)
    for f in sorted(out.iterdir()):print(f.name,f.stat().st_size,digest(f))
if __name__=="__main__":main()
