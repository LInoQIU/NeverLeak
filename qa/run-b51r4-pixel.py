"""Approved one-device visual QA. Never runs by default; never wipes/uninstalls the target or submits ledger edits.
Only isolated screenshot crops (amount, buttons, generic valuation confirmation) are written to disk.
Requires Android SDK/NDK + Java on Windows and the matching preview debug certificate."""
import argparse,base64,hashlib,os,re,subprocess,tempfile,zipfile
from pathlib import Path
ap=argparse.ArgumentParser();ap.add_argument('--approved-visual-test',action='store_true');ap.add_argument('--candidate-sha',required=True)
args=ap.parse_args();assert args.approved_visual_test and re.fullmatch('[a-f0-9]{64}',args.candidate_sha)
root=Path(__file__).resolve().parents[1];sdk=Path(os.environ['ANDROID_HOME']);b=sdk/'build-tools/35.0.0';android=sdk/'platforms/android-35/android.jar'
app=root/'app/build/intermediates/javac/debug/compileDebugJavaWithJavac/classes';candidate=root/'app/build/outputs/apk/debug/app-debug.apk';old=root/'dist/Build51-r3/NeverLeak-2.0.0-alpha.5-Build51-r3.apk'
package='app.neverleak.android.alpha';helper='app.neverleak.android.visual51r4test';cert='e422668eac48a8b9fef77d48ab6efe7bd5f0a69076a6eb3fbbd2a2e667a7722b'
def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest()
def cmd(*v):return subprocess.check_output([str(x) for x in v],stderr=subprocess.STDOUT)
def adb(*v):return cmd(sdk/'platform-tools/adb.exe','-s','emulator-5554',*v).decode('utf8','replace').strip()
def pkgsha(n):
    pm=adb('shell','pm','path',n);assert pm.startswith('package:') and pm.endswith('/base.apk');return adb('shell','sha256sum',pm[8:]).split()[0]
def book_digest():
    x=adb('shell','run-as',package,'sha256sum','files/book.tide').split()[0];assert re.fullmatch('[a-f0-9]{64}',x);return x
def idguard():
    assert adb('get-state')=='device' and adb('emu','avd','name').splitlines()[0].strip()=='pixel_9_pro_xl_-_api_36' and adb('shell','getprop','ro.product.model')=='sdk_gphone64_x86_64'
def cert_ok(apk):assert cert in cmd(b/'apksigner.bat','verify','--print-certs',apk).decode('utf8','replace')
assert sha(candidate)==args.candidate_sha and sha(old)=='2635e244ca890d0b6f5ac48a8c488d62072d61f71dbcfe7f64decf8aea0a6519';cert_ok(candidate)
# Build and sign QA helper first; it has no data-mutating action or copy of production code in its DEX.
with tempfile.TemporaryDirectory(dir=root/'build',prefix='r4-pixel-') as work:
    d=Path(work);(d/'classes').mkdir();(d/'dex').mkdir()
    (d/'AndroidManifest.xml').write_text('<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="'+helper+'"><uses-sdk android:minSdkVersion="26" android:targetSdkVersion="35"/><application android:label="NeverLeak read-only visual QA"/><instrumentation android:name="app.neverleak.android.Build51R4Visual" android:targetPackage="'+package+'"/></manifest>','utf8')
    cmd(b/'aapt2.exe','link','-I',android,'--manifest',d/'AndroidManifest.xml','-o',d/'qa.apk')
    cmd('javac','-J-Xmx192m','-encoding','UTF-8','-source','8','-target','8','-Xlint:-options','-bootclasspath',str(android)+';'+str(b/'core-lambda-stubs.jar'),'-cp',app,'-d',d/'classes',root/'qa/Build51R4Visual.java')
    cmd(b/'d8.bat','--min-api','26','--lib',android,'--classpath',app,'--output',d/'dex',*(d/'classes').rglob('*.class'))
    with zipfile.ZipFile(d/'qa.apk','a') as z:z.write(d/'dex/classes.dex','classes.dex')
    cmd(b/'zipalign.exe','-f','4',d/'qa.apk',d/'aligned.apk')
    cmd(b/'apksigner.bat','sign','--ks',Path(os.environ['ANDROID_USER_HOME'])/'debug.keystore','--ks-pass','pass:android','--out',d/'helper.apk',d/'aligned.apk');cert_ok(d/'helper.apk')
    idguard();before=book_digest();curr=pkgsha(package);assert curr in (sha(old),sha(candidate),"50abefe755e9849545490e9241a1cec1b4c02a5c7a72c0a37cea4f4ed4dcf4ab")  # Previous signed r4 visual candidate
    assert not adb('shell','pm','list','packages',helper)
    if curr!=sha(candidate):assert 'Success' in adb('install','-r',candidate).splitlines()
    assert pkgsha(package)==args.candidate_sha and before==book_digest()
    installed=False
    try:
        assert 'Success' in adb('install','-t',d/'helper.apk').splitlines();installed=True
        assert pkgsha(helper)==sha(d/'helper.apk')
        output=adb('shell','am','instrument','-w',helper+'/app.neverleak.android.Build51R4Visual')
        result=dict(re.findall(r'(?m)^INSTRUMENTATION_RESULT: ([a-zA-Z_]+)=([^\r\n]+)',output))
        if result.get('result')!='PASS':
            # Debug only: keep deliberately cropped generic UI regions, never a full screen.
            diag=root/'build/qa51r4-pixel-diagnostic';diag.mkdir(exist_ok=True)
            for k in ['amount_png','buttons_png']:
                if k in result:(diag/(k+'.png')).write_bytes(base64.b64decode(result[k],validate=True))
            raise RuntimeError('App test: '+str(result.get('result','No result'))[:150]+' '+result.get('geometry','')[:140])
        assert 'INSTRUMENTATION_CODE: -1' in output and result['rowCount']=='126' and before==book_digest()
        images=root/'UI/images';di=root/'build/qa51r4-pixel-results';di.mkdir(exist_ok=True)
        for key in ['amount','typed','expression','buttons','currency']:
            raw=base64.b64decode(result[key+'_png'],validate=True);assert raw.startswith(b'\x89PNG\r\n\x1a\n')and len(raw)<230000
            fn=images/('b51-r4-'+key+'.png');fn.write_bytes(raw)
        summary='Pixel 9 Pro XL / API 36; installed APK '+args.candidate_sha+'\n'+result['geometry']+'\n'+result['final']+'; 126 rows; encrypted ledger hash unchanged (not disclosed).\n'
        (di/'metrics.txt').write_text(summary,'utf8');print(summary)
    finally:
        if installed:
            idguard();assert pkgsha(helper)==sha(d/'helper.apk');assert 'Success' in adb('uninstall',helper).splitlines()
        idguard();assert pkgsha(package)==args.candidate_sha and before==book_digest()
        activity=adb('shell','am','start','-W','-n',package+'/app.neverleak.android.MainActivity');assert 'Status: ok' in activity
        assert not adb('shell','pm','list','packages',helper)
        print('Preview launched normally; temporary QA helper not installed; ledger ciphertext unchanged.')
