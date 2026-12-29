"""NeverLeak Build 53 r3: package the permitted r2 source inventory with verified r3 replacements. Local only."""
import argparse,hashlib,os,shutil,stat,tempfile,zipfile,re
from pathlib import Path,PurePosixPath
R=Path(__file__).resolve().parents[1];SIGN='ae8275528661288907ce2a11a01d4390486462d99782ccae8b4d2e864c7cc1aa';NAME='NeverLeak-2.0.0-beta.1-Build53-r3'
def h(b):return hashlib.sha256(b).hexdigest()
def dig(p):return h(p.read_bytes())
def run(r1,out):
 assert dig(r1)==SIGN and not out.exists() and out.parent.is_dir()
 with zipfile.ZipFile(r1) as z:names={n.split('/',1)[1] for n in z.namelist()};assert len(names)==541
 remove={'qa/package-build53-r2.py','qa/verify-build53-r2.py'}
 names={n for n in names if not n.startswith('UI/images/b53r2-')};assert remove<=names;names-=remove
 names.update({'qa/Build53-r3.md','qa/verify-build53-r3.py','qa/package-build53-r3.py'})
 shots=sorted(p.relative_to(R).as_posix() for p in (R/'UI/images').glob('b53r3-*.png'))
 assert any(p.endswith('account-list.png') for p in shots) and any('account-list-wide' in p for p in shots) and len(shots)>=10
 names.update(shots)
 assert all((R/n).is_file() and (R/n).resolve().is_relative_to(R) and not PurePosixPath(n).is_absolute() and '..' not in PurePosixPath(n).parts for n in names)
 apk=R/'app/build/outputs/apk/debug/app-debug.apk';q=R/'qa/Build53-r3.md'
 assert dig(apk) in q.read_text('utf8') and dig(apk) in (R/'RELEASE_NOTES.md').read_text('utf8')
 tmp=Path(tempfile.mkdtemp(prefix='Build53-r3-stage-',dir=out.parent));shutil.copyfile(apk,tmp/(NAME+'.apk'));shutil.copyfile(q,tmp/'QA-Build53-r3.md');shutil.copyfile(R/'RELEASE_NOTES.md',tmp/'RELEASE_NOTES.md')
 for small in (False,True):
  zp=tmp/(NAME+('-dev.zip' if small else '-source.zip'));exp={}
  with zipfile.ZipFile(zp,'w',compression=zipfile.ZIP_DEFLATED,compresslevel=7) as z:
   for n in sorted(names):
    if small and n.startswith('UI/images/') and not n.startswith(('UI/images/b50-','UI/images/b51-','UI/images/b52-','UI/images/b53r3-')):continue
    b=(R/n).read_bytes();k=NAME+'/'+n
    i=zipfile.ZipInfo(k,(2026,12,28,0,0,0));i.create_system=3;i.external_attr=(stat.S_IFREG|(0o755 if n=='gradlew' or n.endswith('.sh') else 0o644))<<16;i.compress_type=zipfile.ZIP_DEFLATED
    z.writestr(i,b);exp[k]=h(b)
  with zipfile.ZipFile(zp) as z:assert z.testzip() is None and set(z.namelist())==set(exp) and all(h(z.read(s))==v for s,v in exp.items())
  print('ZIP',zp.name,len(exp),'files',dig(zp),flush=True)
 gallery=tmp/(NAME+'-UI-checks.zip')
 with zipfile.ZipFile(gallery,'w',compression=zipfile.ZIP_DEFLATED) as z:
  for n in shots:z.writestr(PurePosixPath(n).name,(R/n).read_bytes())
 with zipfile.ZipFile(gallery) as z:assert z.testzip() is None and all(z.read(PurePosixPath(n).name)==(R/n).read_bytes() for n in shots)
 index=''.join(dig(f)+'  '+f.name+'\n' for f in sorted(tmp.iterdir()));(tmp/'SHA256SUMS.txt').write_text(index,'utf8',newline='\n')
 assert not out.exists();os.rename(tmp,out)
 for f in sorted(out.iterdir()):print(f.name,f.stat().st_size,dig(f),flush=True)
if __name__=='__main__':
 ap=argparse.ArgumentParser();ap.add_argument('--r2-source',required=True,type=Path);ap.add_argument('--new-destination',required=True,type=Path);args=ap.parse_args();run(args.r2_source,args.new_destination.resolve())

