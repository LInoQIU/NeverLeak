from pathlib import Path
import struct,zipfile,hashlib,subprocess,re,json,argparse
p=Path(__file__).resolve().parents[1]
def H(b):return hashlib.sha256(b).hexdigest()
def digest(f):return H(f.read_bytes())
def run(r3_apk,r3_src,native,bt):
 assert digest(r3_apk)=='2616a1a03a92f02fabb44c00ab58eec5e62a0c1d3777826d441481f549e6b66c' and digest(r3_src)=='efb6ea56be3b43163b685453db7f08666f351567c7188a007dbacf18fa4ff445'
 a=p/'app/build/outputs/apk/debug/app-debug.apk';t=p/'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk'
 def cmd(tool,*args):
  exe=str(bt/tool);c=['cmd','/d','/c',exe,*map(str,args)] if exe.endswith('.bat') else [exe,*map(str,args)]
  return subprocess.check_output(c,stderr=subprocess.STDOUT).decode('utf8',errors='replace')
 def cert(f):return re.search(r'certificate SHA-256 digest: ([a-f0-9]+)',cmd('apksigner.bat','verify','--print-certs',f)).group(1)
 b=cmd('aapt.exe','dump','badging',a);old=cmd('aapt.exe','dump','badging',r3_apk)
 assert "name='app.neverleak.android.alpha' versionCode='54' versionName='2.0.0-beta.2'" in b and "sdkVersion:'26'" in b and "targetSdkVersion:'35'" in b
 assert set(re.findall(r'^uses-permission:.*',b,re.M))==set(re.findall(r'^uses-permission:.*',old,re.M));sign=cert(r3_apk)
 for f in (a,t):
  assert cert(f)==sign;cmd('zipalign.exe','-c','-P','16','4',f)
 print('APK',a.stat().st_size,digest(a),'R3 bytes',r3_apk.stat().st_size,'delta',a.stat().st_size-r3_apk.stat().st_size,'androidTest',digest(t))
 print('Same preview ID/signature/permission set. min26/target35, code54, beta.2. Cert',sign)
 with zipfile.ZipFile(a) as z,zipfile.ZipFile(r3_apk) as r,zipfile.ZipFile(r3_src) as old:
  prefix=old.namelist()[0].split('/',1)[0]+'/'
  resources=[n for n in old.namelist() if n.startswith(prefix+'app/src/main/res/')]
  assert {n[len(prefix):] for n in resources}=={f.relative_to(p).as_posix() for f in (p/'app/src/main/res').rglob('*') if f.is_file()}
  guard=['AccountIcons','AccountOrder','Icons','CardNetworks','CardNetworkUi','Ui','Theme53','Theme53Palette','ReceiptUi','LocalProfile','InstitutionPicker','DetailPane','Home53','Home53Rules']
  for g in guard:
   n='app/src/main/java/app/neverleak/android/'+g+'.java';assert old.read(prefix+n)==(p/n).read_bytes(),n
  for n in resources:assert old.read(n)==(p/n[len(prefix):]).read_bytes(),n
  # Verify semantic scope: wallet() and the original account form/detail renderer remain byte-equivalent.
  for f,terms in [('MainActivity.java',['void wallet()']),('Forms.java',['void account(', 'void details('])]:
   n='app/src/main/java/app/neverleak/android/'+f;o=old.read(prefix+n).decode('utf8');v=(p/n).read_text('utf8')
   for term in terms:
    def method(txt):
     k=txt.index(term);m=txt.index('{',k);lev=1
     for i in range(m+1,len(txt)):
      if txt[i]=='{':lev+=1
      if txt[i]=='}':lev-=1
      if lev==0:return txt[k:i+1]
     raise AssertionError(term)
    assert method(v).replace('\r\n','\n')==method(o).replace('\r\n','\n'),term
  print('Unchanged r3 wallet() + account form/details,',len(resources),'res files,',len(guard),'protected Java files (icons/colors/themes/list/home/receipt).')
  libs=[('arm64-v8a','aarch64-linux-android',183),('armeabi-v7a','armv7-linux-androideabi',40),('x86','i686-linux-android',3),('x86_64','x86_64-linux-android',62)]
  assert {n for n in z.namelist() if n.startswith('lib/') and n.endswith('.so')}=={'lib/'+abi+'/libtide.so' for abi,_,_ in libs}
  for abi,target,mach in libs:
   k='lib/'+abi+'/libtide.so';v=z.read(k);assert v==r3lib(p,abi)==(native/target/'release/libtide.so').read_bytes() and v!=r.read(k)
   wide=v[4]==2;assert struct.unpack_from('<H',v,18)[0]==mach;off=struct.unpack_from('<Q' if wide else '<I',v,32 if wide else 28)[0];sz,count=struct.unpack_from('<HH',v,54 if wide else 42);al=[]
   for i in range(count):
    k0=off+sz*i
    if struct.unpack_from('<I',v,k0)[0]==1:al.append(struct.unpack_from('<Q' if wide else '<I',v,k0+(48 if wide else 28))[0])
   assert al and min(al)>=16384;print(abi,len(v),H(v),'fresh release -> jniLibs -> APK identical, new vs R3, ELF PT_LOAD',al)
  for n in z.namelist():
   if re.fullmatch(r'classes(\d*)\.dex',n):assert all(k not in z.read(n) for k in (b'AccountCardUi',b'cardMode53',b'cardLook53/',b'home53Order',b'home53Hidden'))
  assert all('b44-synthetic' not in n and 'fixtures54' not in n for n in z.namelist()),'test fixtures in production'
 print('No old dashboard/card controls or synthetic data assets in production APK.')
def r3lib(p,abi):return (p/'app/src/main/jniLibs'/abi/'libtide.so').read_bytes()
if __name__=='__main__':
 ap=argparse.ArgumentParser()
 for key in ['r3-apk','r3-source','native-target','build-tools']:ap.add_argument('--'+key,type=Path,required=True)
 x=ap.parse_args();run(x.r3_apk,x.r3_source,x.native_target,x.build_tools)

