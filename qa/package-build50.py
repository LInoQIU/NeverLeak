"""Package the isolated Build 50 working copy. No private profiles, APKs, signing keys or build caches."""
from pathlib import Path, PurePosixPath
import argparse, hashlib, zipfile, shutil, re, stat
root=Path(__file__).resolve().parents[1]
name="NeverLeak-2.0.0-alpha.4-Build50-r3"
def digest(data): return hashlib.sha256(data).hexdigest()
def main():
    ap=argparse.ArgumentParser();ap.add_argument("--baseline",required=True,help="Verified Build 49 transport zip")
    args=ap.parse_args()
    baseline=Path(args.baseline)
    assert digest(baseline.read_bytes())=="2c5c68866528f75fd4ba02b0d8dc80f9bf08875d70c8e5d51bc7cc31f50e309c"
    with zipfile.ZipFile(baseline) as f: names=set(f.namelist())
    assert len(names)==298
    java="app/src/main/java/app/neverleak/android/"
    names.update([java+x for x in ["AccountIcons.java","InstitutionPicker.java","Lang.java"]])
    names.update(["app/src/androidTest/java/app/neverleak/android/Build50Smoke.java","engine/src/category-en.tsv","engine/src/locale.rs","RELEASE_NOTES.md","qa/Build50.md","qa/Build50Test.java","qa/generate-account-icons.py","qa/package-build50.py"])
    names.update([java+"CardNetworks.java",java+"CardNetworkUi.java","engine/src/card_networks.rs","engine/src/tests/card_networks.rs","qa/CardNetworksTest.java","qa/check-card-network-compat.py","qa/Build50-r3.md"])
    names.update(x.relative_to(root).as_posix() for x in (root/"app/src/main/res/drawable").glob("inst_*.xml"))
    names.update(x.relative_to(root).as_posix() for x in (root/"UI/images").glob("b50-*.png"))
    assert len([n for n in names if '/inst_' in n and n.endswith('.xml')])==102
    assert len([n for n in names if n.startswith('UI/images/b50-')])==8
    out=root/'dist'/'Build50-r3';out.mkdir(exist_ok=True,parents=True)
    apk=out/(name+".apk");shutil.copyfile(root/'app/build/outputs/apk/debug/app-debug.apk',apk)
    expected=digest(apk.read_bytes());assert expected in (root/'qa/Build50-r3.md').read_text('utf8')
    shutil.copyfile(root/'RELEASE_NOTES.md',out/'RELEASE_NOTES.md')
    def archive(path,compact):
        manifest={}
        def put(z,n,data):
            info=zipfile.ZipInfo(name+'/'+n,(2026,12,24,0,0,0));info.create_system=3
            info.external_attr=(stat.S_IFREG|(0o755 if n=='gradlew' or n.endswith('.sh') else 0o644))<<16
            info.compress_type=zipfile.ZIP_DEFLATED;z.writestr(info,data,compresslevel=9)
            manifest[info.filename]=digest(data)
        with zipfile.ZipFile(path,'w') as z:
            for n in sorted(names):
                rel=PurePosixPath(n)
                assert not rel.is_absolute() and '..' not in rel.parts and not re.search(r'(?i)(^|/)(\.git|\.gradle|build|target|dist)(/|$)|local\.properties|\.(apk|keystore|jks|pem|key|tide|island)$',n)
                if compact and n.startswith("UI/images/") and not n.startswith("UI/images/b50-"):continue
                f=(root/n);assert f.is_file() and f.resolve().is_relative_to(root)
                put(z,n,f.read_bytes())
            if compact:
                put(z,'ARCHIVE-NOTE.txt',b'Build 50 developer archive: all source, native libraries, build files, tests, release notes and Build 50 screenshots are included. Only historical UI/images screenshots before Build 50 are omitted. Older gallery links may require the full source archive.\n')
        with zipfile.ZipFile(path) as z:
            assert z.testzip() is None and set(z.namelist())==set(manifest)
            for n,v in manifest.items():assert digest(z.read(n))==v
        return len(manifest)
    for suffix,compact in [('source',False),('dev',True)]:
        f=out/(name+'-'+suffix+'.zip');count=archive(f,compact);print(count,f.stat().st_size,digest(f.read_bytes()),f.name)
    files=[apk,out/(name+'-source.zip'),out/(name+'-dev.zip'),out/'RELEASE_NOTES.md']
    (out/'SHA256SUMS.txt').write_text(''.join(digest(f.read_bytes())+'  '+f.name+'\n' for f in files),'utf8')
    print(apk.stat().st_size,expected,apk.name)
if __name__=='__main__':main()
