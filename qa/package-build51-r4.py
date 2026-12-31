"""Package a validated r4 into a new directory only, leaving previous release files intact."""
from pathlib import Path,PurePosixPath
from zipfile import ZipFile,ZipInfo,ZIP_DEFLATED
import hashlib,shutil,re,stat
root=Path(__file__).resolve().parents[1];base=root/'dist/Build51-r3'
prev='NeverLeak-2.0.0-alpha.5-Build51-r3';name='NeverLeak-2.0.0-alpha.5-Build51-r4'
def sha(b):return hashlib.sha256(b).hexdigest()
def filehash(p):return sha(p.read_bytes())
def main():
    baseline=base/(prev+'-source.zip');oldapk=base/(prev+'.apk')
    assert filehash(baseline)=='5189d6a671c405f2057ab999bf903da536d5cc19d22e76f480e873c4a6419908'
    assert filehash(oldapk)=='2635e244ca890d0b6f5ac48a8c488d62072d61f71dbcfe7f64decf8aea0a6519'
    live=root/'app/build/outputs/apk/debug/app-debug.apk';digest=filehash(live)
    assert digest in (root/'qa/Build51-r4.md').read_text('utf8') and digest in (root/'RELEASE_NOTES.md').read_text('utf8')
    with ZipFile(live) as a,ZipFile(oldapk) as b:
        libs={s for s in a.namelist() if s.startswith('lib/') and s.endswith('.so')}
        assert len(libs)==4 and libs=={s for s in b.namelist() if s.startswith('lib/') and s.endswith('.so')}
        targets={'arm64-v8a':'aarch64-linux-android','armeabi-v7a':'armv7-linux-androideabi','x86':'i686-linux-android','x86_64':'x86_64-linux-android'}
        for s in libs:
            assert a.read(s)!=b.read(s) and a.read(s)==(root/'app/src/main/jniLibs'/s[4:]).read_bytes()==(root/'engine/target'/targets[s.split('/')[1]]/'release/libtide.so').read_bytes()
        metric=(root/'build/qa51r4-pixel-results/metrics.txt').read_text('utf8');assert digest in metric and '126 rows' in metric and 'unchanged' in metric
    allowed={'Forms','FxUi','FxEntryFields','MainActivity','Tools','CashFlow','DetailPane','Lang','InstitutionPicker','CategoryLibrary','EntryAmountRule'}
    native={'engine/src/'+n for n in ['fx.rs','sync.rs','locale.rs','tests/fx.rs']}
    with ZipFile(baseline) as z:
        names={s.split('/',1)[1] for s in z.namelist()};assert len(names)==446
        for n in names:
            if n.startswith(('engine/','app/src/main/','app/libs/')) or n=='app/build.gradle':
                if n not in native and not n.startswith('app/src/main/jniLibs/') and n not in {'app/src/main/java/app/neverleak/android/'+s+'.java' for s in allowed}:
                    assert z.read(prev+'/'+n)==(root/n).read_bytes(),n
    names.update(['qa/Build51R4Visual.java','qa/run-b51r4-pixel.py','qa/Build51-r4.md','qa/package-build51-r4.py'])
    names.update('UI/images/b51-r4-'+k+'.png' for k in ['amount','typed','expression','buttons','currency'])
    out=root/'dist/Build51-r4';out.mkdir(exist_ok=False)
    apk=out/(name+'.apk');shutil.copyfile(live,apk);notes=out/'RELEASE_NOTES.md';shutil.copyfile(root/notes.name,notes)
    qa=out/'QA-Build51-r4.md';shutil.copyfile(root/'qa/Build51-r4.md',qa)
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
            if small:add(z,'ARCHIVE-NOTE.txt',b'All Build 51 r4 code, 4 ABI libraries, tests and notes. Only historical UI/images from before Build 50 are omitted. No real ledger, private key or live rate table.\n')
        with ZipFile(dest) as z:
            assert z.testzip() is None and set(z.namelist())==set(check)
            for p,d in check.items():assert sha(z.read(p))==d
        print(len(check),dest.stat().st_size,filehash(dest),dest.name)
    proof=out/(name+'-screens.zip')
    with ZipFile(proof,'w') as z:
        for key in ['amount','typed','expression','buttons','currency']:
            f=root/'UI/images'/('b51-r4-'+key+'.png');z.writestr(ZipInfo(f.name,(2026,12,24,0,0,0)),f.read_bytes())
    with ZipFile(proof) as z:assert len(z.namelist())==5 and all(z.read(n)==(root/'UI/images'/n).read_bytes() for n in z.namelist())
    files=[apk,out/(name+'-source.zip'),out/(name+'-dev.zip'),notes,qa,proof]
    checks=out/'SHA256SUMS.txt';checks.write_text(''.join(filehash(f)+'  '+f.name+'\n' for f in files),'utf8',newline='\n')
    for f in (apk,notes,qa,proof,checks):print(f.stat().st_size,filehash(f),f.name)
if __name__=='__main__':main()
