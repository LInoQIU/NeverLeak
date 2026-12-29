"""Package a validated r5 into a new directory only, leaving previous release files intact."""
from pathlib import Path,PurePosixPath
from zipfile import ZipFile,ZipInfo,ZIP_DEFLATED
import hashlib,shutil,re,stat
root=Path(__file__).resolve().parents[1];base=root/'dist/Build51-r4'
prev='NeverLeak-2.0.0-alpha.5-Build51-r4';name='NeverLeak-2.0.0-alpha.5-Build51-r5'
def sha(b):return hashlib.sha256(b).hexdigest()
def filehash(p):return sha(p.read_bytes())
def main():
    baseline=base/(prev+'-source.zip');oldapk=base/(prev+'.apk')
    assert filehash(baseline)=='af54fc078be5ac81003e152253553b830dc55ad14b8a94ff47d46853dc810835'
    assert filehash(oldapk)=='8a96fc9a884e6afb7578593b0c21026e1c72f470ffa62987b3e73d95d37f2741'
    live=root/'app/build/outputs/apk/debug/app-debug.apk';digest=filehash(live)
    assert digest in (root/'qa/Build51-r5.md').read_text('utf8') and digest in (root/'RELEASE_NOTES.md').read_text('utf8')
    with ZipFile(live) as a,ZipFile(oldapk) as b:
        libs={s for s in a.namelist() if s.startswith('lib/') and s.endswith('.so')}
        assert len(libs)==4 and libs=={s for s in b.namelist() if s.startswith('lib/') and s.endswith('.so')}
        for s in libs:assert a.read(s)==b.read(s)==(root/'app/src/main/jniLibs'/s[4:]).read_bytes()
        for n in b.namelist():
            if n in ['AndroidManifest.xml','resources.arsc'] or n.startswith('res/'):assert a.read(n)==b.read(n),n
    with ZipFile(baseline) as z:
        names={s.split('/',1)[1] for s in z.namelist()};assert len(names)==455
        for n in names:
            if n.startswith(('engine/','app/src/main/','app/libs/')) or n=='app/build.gradle':
                old=z.read(prev+'/'+n);now=(root/n).read_bytes()
                if n.endswith('/FxUi.java'):
                    before=old.decode('utf8').splitlines();after=now.decode('utf8').splitlines();assert len(before)==len(after)
                    edits=[(a,b) for a,b in zip(before,after) if a!=b]
                    assert len(edits)==1 and 'a.confirm(' in edits[0][0] and '账户原币余额、历史收支和预算均不受影响。' in edits[0][1]
                else:assert old==now,n
    names.update(['qa/Build51-r5.md','qa/package-build51-r5.py'])
    out=root/'dist/Build51-r5';out.mkdir(exist_ok=False)
    apk=out/(name+'.apk');shutil.copyfile(live,apk);notes=out/'RELEASE_NOTES.md';shutil.copyfile(root/notes.name,notes)
    qa=out/'QA-Build51-r5.md';shutil.copyfile(root/'qa/Build51-r5.md',qa)
    for small in [False,True]:
        suffix='dev' if small else 'source';dest=out/(name+'-'+suffix+'.zip');check={}
        def add(z,n,b):
            path=name+'/'+n;i=ZipInfo(path,(2026,12,24,0,0,0));i.create_system=3
            i.external_attr=(stat.S_IFREG|(0o755 if n=="gradlew" or n.endswith('.sh') else 0o644))<<16;i.compress_type=ZIP_DEFLATED
            z.writestr(i,b,compresslevel=9);check[path]=sha(b)
        with ZipFile(dest,'w') as z:
            for n in sorted(names):
                p=PurePosixPath(n);f=root/n
                assert not p.is_absolute() and '..' not in p.parts and f.is_file() and f.resolve().is_relative_to(root)
                assert not re.search(r'(?i)(^|/)(\.git|\.gradle|build|target|dist)(/|$)|local\.properties|\.(apk|keystore|jks|pem|key|tide|island)$',n)
                if small and n.startswith('UI/images/') and not n.startswith(('UI/images/b50-','UI/images/b51-')):continue
                add(z,n,f.read_bytes())
            if small:add(z,'ARCHIVE-NOTE.txt',b'All Build 51 r5 code, 4 ABI libraries, tests and notes. Only historical UI/images from before Build 50 are omitted. No real ledger, private key or live rate table.\n')
        with ZipFile(dest) as z:
            assert z.testzip() is None and set(z.namelist())==set(check)
            for p,d in check.items():assert sha(z.read(p))==d
        print(len(check),dest.stat().st_size,filehash(dest),dest.name)
    files=[apk,out/(name+'-source.zip'),out/(name+'-dev.zip'),notes,qa]
    checks=out/'SHA256SUMS.txt';checks.write_text(''.join(filehash(f)+'  '+f.name+'\n' for f in files),'utf8',newline='\n')
    for f in (apk,notes,qa,checks):print(f.stat().st_size,filehash(f),f.name)
if __name__=='__main__':main()
