"""Freeze a checked Alpha 5 APK and reproducible source archives; explicitly allowlist the validated r3 source plus new files."""
from pathlib import Path,PurePosixPath
import argparse,hashlib,shutil,stat,zipfile,re
root=Path(__file__).resolve().parents[1];name="NeverLeak-2.0.0-alpha.5-Build51"
def h(x):return hashlib.sha256(x).hexdigest()
def main():
 ap=argparse.ArgumentParser();ap.add_argument("--r3-source",required=True);args=ap.parse_args();base=Path(args.r3_source)
 assert h(base.read_bytes())=="7b58c79e522d2fd74a0159e18c5e8c32718c6611bb792482b41e943f87e077a9"
 with zipfile.ZipFile(base) as z:names={"/".join(PurePosixPath(n).parts[1:])for n in z.namelist()}
 assert len(names)==426
 j="app/src/main/java/app/neverleak/android/"
 names.update(j+f for f in ["FxCurrency.java","FxPolicy.java","FxRates.java","FxUi.java","FxEntryFields.java"])
 names.update(["engine/src/fx.rs","engine/src/tests/fx.rs","app/src/androidTest/java/app/neverleak/android/Build51Cases.java","qa/Fx51Test.java","qa/check-fx51-compat.py","qa/package-build51.py","qa/Build51.md","docs/FX-SOURCES.md"])
 out=root/'dist'/'Build51';out.mkdir(exist_ok=True,parents=True)
 apk=out/(name+'.apk');shutil.copyfile(root/'app/build/outputs/apk/debug/app-debug.apk',apk);hashapk=h(apk.read_bytes())
 assert hashapk in (root/'qa/Build51.md').read_text('utf8') and hashapk in (root/'RELEASE_NOTES.md').read_text('utf8')
 shutil.copyfile(root/'RELEASE_NOTES.md',out/'RELEASE_NOTES.md')
 for suffix,small in [('source',False),('dev',True)]:
  dest=out/(name+'-'+suffix+'.zip');check={}
  def add(z,n,b):
   i=zipfile.ZipInfo(name+'/'+n,(2026,12,24,0,0,0));i.create_system=3;i.external_attr=(stat.S_IFREG|(0o755 if n=="gradlew" or n.endswith('.sh') else 0o644))<<16
   i.compress_type=zipfile.ZIP_DEFLATED;z.writestr(i,b,compresslevel=9);check[i.filename]=h(b)
  with zipfile.ZipFile(dest,'w') as z:
   for n in sorted(names):
    rel=PurePosixPath(n);assert not rel.is_absolute() and '..' not in rel.parts and not re.search(r'(?i)(^|/)(\.git|\.gradle|build|target|dist)(/|$)|local\.properties|\.(apk|keystore|jks|pem|key|tide|island)$',n)
    if small and n.startswith("UI/images/") and not n.startswith("UI/images/b50-") and not n.startswith("UI/images/b51-"):continue
    f=root/n;assert f.is_file() and f.resolve().is_relative_to(root);add(z,n,f.read_bytes())
   if small:add(z,'ARCHIVE-NOTE.txt',b'All Build 51 source, 4 ABI libraries, build files, tests and release notes included. Only historical UI/images pictures from before Build 50 are omitted. No live exchange-rate table or real ledger is distributed.\n')
  with zipfile.ZipFile(dest) as z:
   assert z.testzip() is None and set(z.namelist())==set(check)
   for n,digest in check.items():assert h(z.read(n))==digest
  print(len(check),dest.stat().st_size,h(dest.read_bytes()),dest.name)
 files=[apk,out/(name+'-source.zip'),out/(name+'-dev.zip'),out/'RELEASE_NOTES.md']
 (out/'SHA256SUMS.txt').write_text(''.join(h(f.read_bytes())+'  '+f.name+'\n' for f in files),'utf8')
 print(apk.stat().st_size,hashapk,apk.name)
if __name__=="__main__":main()
