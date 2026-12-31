"""Package private NeverLeak Beta 2 from its verified r3 source inventory. Never publish externally."""
from pathlib import Path,PurePosixPath
import argparse,hashlib,zipfile,stat,tempfile,shutil,os,re
P=Path(__file__).resolve().parents[1];NAME='NeverLeak-2.0.0-beta.2-Build54';ROOT_SHA='efb6ea56be3b43163b685453db7f08666f351567c7188a007dbacf18fa4ff445'
def H(b):return hashlib.sha256(b).hexdigest()
def digest(p):return H(p.read_bytes())
def run(r3,out):
 assert digest(r3)==ROOT_SHA and not out.exists() and out.parent.is_dir()
 with zipfile.ZipFile(r3) as z: names={n.split('/',1)[1] for n in z.namelist()};assert len(names)==544
 adds=['app/src/main/java/app/neverleak/android/EntryUi54.java','docs/BUILD54-CHANGES.md','docs/BUILD54-BUILD.md','engine/src/tests/beta54_search_ui.rs','engine/src/tests/data54.rs','qa/Build54-PHYSICAL.md','qa/Build54-data.md','qa/Build54-data/Portable54.java','qa/Build54-data/VECTORS.sha256','qa/Build54-data/generator44.rs','qa/Build54.md','qa/EntryUi54Test.java','qa/verify-build54.py','qa/package-build54.py','qa/Build54-performance.json','qa/Build54-verification.txt']
 for cls in ['Build54AccessCases','Build54DataCases','Build54PerfCases','Build54UiCases']:adds+=['app/src/androidTest/java/app/neverleak/android/'+cls+'.java']
 vectors={'app/src/androidTest/assets/build54/b44-synthetic.island':'87a8f7c00c11dda50c53c2ca5c966efa477ec5aa4a79662795bf4786f117f9b9','app/src/androidTest/assets/build54/b44-v2-synthetic.json':'e0931c3c876d5330623fd608bf4fb66b9c42aa6d2eaaaa8fb44adf7a0a8778f0','engine/src/tests/fixtures54/b44-v2-synthetic.json':'e0931c3c876d5330623fd608bf4fb66b9c42aa6d2eaaaa8fb44adf7a0a8778f0'}
 for n,v in vectors.items():assert digest(P/n)==v
 names.update(adds);names.update(vectors)
 shots=sorted(f.relative_to(P).as_posix() for f in (P/'UI/images').glob('b54-final-*.png'));assert len(shots)>=15
 assert all(re.fullmatch('UI/images/b54-final-[a-z0-9_-]+[.]png',n) for n in shots);names.update(shots)
 assert all((P/n).is_file() and (P/n).resolve().is_relative_to(P) and not PurePosixPath(n).is_absolute() and '..' not in PurePosixPath(n).parts for n in names)
 assert not any(re.search('(?i)(\\.jks$|\\.keystore$|\\.pem$|\\.tide$|/local\\.properties$|/\\.git/|/node_modules/)',n) for n in names)
 a=P/'app/build/outputs/apk/debug/app-debug.apk';qa=P/'qa/Build54.md';notes=P/'RELEASE_NOTES.md'
 assert digest(a) in qa.read_text('utf8') and digest(a) in notes.read_text('utf8')
 d=Path(tempfile.mkdtemp(prefix='Build54-stage-',dir=out.parent));shutil.copyfile(a,d/(NAME+'.apk'));shutil.copyfile(qa,d/'QA-Build54.md');shutil.copyfile(notes,d/'RELEASE_NOTES.md');shutil.copyfile(P/'qa/Build54-PHYSICAL.md',d/'PHYSICAL-QA.md')
 for small in (False,True):
  f=d/(NAME+('-dev.zip' if small else '-source.zip'));exp={}
  with zipfile.ZipFile(f,'w',compression=zipfile.ZIP_DEFLATED,compresslevel=7) as z:
   for n in sorted(names):
    if small and n.startswith('UI/images/') and not n.startswith(('UI/images/b52-final-','UI/images/b54-final-')):continue
    b=(P/n).read_bytes();key=NAME+'/'+n;i=zipfile.ZipInfo(key,(2026,12,28,0,0,0));i.create_system=3;i.external_attr=(stat.S_IFREG|(0o755 if n=='gradlew' or n.endswith('.sh') else 0o644))<<16;i.compress_type=zipfile.ZIP_DEFLATED;z.writestr(i,b);exp[key]=H(b)
  with zipfile.ZipFile(f) as z:assert z.testzip() is None and set(z.namelist())==set(exp) and all(H(z.read(n))==v for n,v in exp.items())
  print('Verified archive',f.name,len(exp),'files',digest(f),flush=True)
 gal=d/(NAME+'-UI-checks.zip')
 with zipfile.ZipFile(gal,'w',compression=zipfile.ZIP_DEFLATED) as z:
  for n in shots:z.writestr(PurePosixPath(n).name,(P/n).read_bytes())
 with zipfile.ZipFile(gal) as z:assert z.testzip() is None and all(z.read(PurePosixPath(n).name)==(P/n).read_bytes() for n in shots)
 (d/'SHA256SUMS.txt').write_text(''.join(digest(f)+'  '+f.name+'\n' for f in sorted(d.iterdir())),'utf8',newline='\n');assert not out.exists();os.rename(d,out)
 for f in sorted(out.iterdir()):print(f.name,f.stat().st_size,digest(f),flush=True)
if __name__=='__main__':
 a=argparse.ArgumentParser();a.add_argument('--r3-source',type=Path,required=True);a.add_argument('--new-destination',type=Path,required=True);args=a.parse_args();run(args.r3_source,args.new_destination.resolve())

