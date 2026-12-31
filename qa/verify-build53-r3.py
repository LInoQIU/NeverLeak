from pathlib import Path
import hashlib,zipfile,struct,subprocess,re,argparse
P=Path(__file__).resolve().parents[1]
def sha(v):return hashlib.sha256(v).hexdigest()
def digest(p):return sha(p.read_bytes())
def verify(baseline,bt):
 a=P/'app/build/outputs/apk/debug/app-debug.apk';t=P/'app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk'
 assert digest(baseline)=='0863ea1f60b3154bd3200b5e7c05d71a22c2ff3ae59a381af98c9d2c0701c54a'
 def cli(tool,*args):
  exe=str(bt/tool);cmd=['cmd','/d','/c',exe,*map(str,args)] if exe.endswith('.bat') else [exe,*map(str,args)]
  return subprocess.check_output(cmd,stderr=subprocess.STDOUT).decode('utf8',errors='replace')
 def sig(path):return re.search(r'certificate SHA-256 digest: ([a-f0-9]+)',cli('apksigner.bat','verify','--print-certs',path)).group(1)
 info=cli('aapt.exe','dump','badging',a);old=cli('aapt.exe','dump','badging',baseline)
 assert "name='app.neverleak.android.alpha' versionCode='53' versionName='2.0.0-beta.1'" in info and "sdkVersion:'26'" in info and "targetSdkVersion:'35'" in info
 assert set(re.findall(r'^uses-permission:.*',info,re.M))==set(re.findall(r'^uses-permission:.*',old,re.M))
 signer=sig(baseline)
 for x in (a,t):assert sig(x)==signer;cli('zipalign.exe','-c','-P','16','4',x)
 print('APK',digest(a),'androidTest',digest(t),'signing certificate',signer);print('Verified R2/R3 signatures, app ID, version, permissions and 16 KiB ZIP alignment.')
 with zipfile.ZipFile(a) as z,zipfile.ZipFile(baseline) as r1:
  assert {n for n in z.namelist() if re.fullmatch('lib/.*/.*[.]so',n)}=={f'lib/{abi}/libtide.so' for abi in ['arm64-v8a','armeabi-v7a','x86','x86_64']}
  for abi in ['arm64-v8a','armeabi-v7a','x86','x86_64']:
   n='lib/'+abi+'/libtide.so';b=z.read(n)
   assert b==r1.read(n)==(P/'app/src/main/jniLibs'/abi/'libtide.so').read_bytes()
   wide=b[4]==2;off=struct.unpack_from('<Q' if wide else '<I',b,32 if wide else 28)[0];sz,count=struct.unpack_from('<HH',b,54 if wide else 42);al=[]
   for i in range(count):
    k=off+sz*i
    if struct.unpack_from('<I',b,k)[0]==1:al.append(struct.unpack_from('<Q' if wide else '<I',b,k+(48 if wide else 28))[0])
   assert al and all(v>=16384 for v in al);print(abi,sha(b),len(b),'R2 == R3 == jniLibs; all PT_LOAD >= 16384')
  for n in z.namelist():
   if re.fullmatch(r'classes(\d*)\.dex',n):
    b=z.read(n);assert all(x not in b for x in (b'AccountCardUi',b'cardMode53',b'cardLook53/',b'withCardMode',b'home53Order',b'home53Hidden',b'Customize home',b'Home modules and order',b'home53.module.'))
 print('Production DEX has no obsolete card or home-layout controls, renderer or preference keys.')
if __name__=='__main__':
 ap=argparse.ArgumentParser();ap.add_argument('--r2-apk',required=True,type=Path);ap.add_argument('--build-tools',required=True,type=Path);ar=ap.parse_args();verify(ar.r2_apk,ar.build_tools)

