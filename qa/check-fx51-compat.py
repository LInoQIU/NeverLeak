"""Compile real r3 and Alpha 5 Rust code with synthetic probes; no private ledger or live rates included in source."""
import argparse,hashlib,os,pathlib,shutil,subprocess,tempfile,zipfile
from datetime import datetime,timezone
P=pathlib.Path;root=P(__file__).resolve().parents[1]
ap=argparse.ArgumentParser();ap.add_argument("--r3-source",required=True);ap.add_argument("--cargo",default="cargo");ap.add_argument("--public-fixture",help="Optional device-local public provider response to check without packaging its table");args=ap.parse_args()
zpath=P(args.r3_source);assert hashlib.sha256(zpath.read_bytes()).hexdigest()=="7b58c79e522d2fd74a0159e18c5e8c32718c6611bb792482b41e943f87e077a9"
(root/'build').mkdir(exist_ok=True);base=P(tempfile.mkdtemp(prefix="fx51-compat-",dir=root/'build'));old=base/'old';new=base/'new';new.mkdir()
with zipfile.ZipFile(zpath) as z:
 for i in z.infolist():
  parts=pathlib.PurePosixPath(i.filename).parts[1:]
  if len(parts)<2 or parts[0]!='engine' or parts[1] not in ('src','Cargo.toml','Cargo.lock'):continue
  assert '..' not in parts
  f=old.joinpath(*parts[1:]);f.parent.mkdir(exist_ok=True,parents=True);f.write_bytes(z.read(i))
for f in ['Cargo.toml','Cargo.lock']:shutil.copyfile(root/'engine'/f,new/f)
shutil.copytree(root/'engine/src',new/'src')
common='\nfn fx_probe_path(s:&str)->std::path::PathBuf{std::path::PathBuf::from(std::env::var("FX51_PROBE").unwrap()).join(s)}\n'
older=r'''
#[test]fn prior_write_v3(){
 let mut b=legacy();b.edit(&json!({"op":"account","id":"a","name":"微信 · 零钱","style":1,"amount":"1000","day":"2024-02-29","today":"2024-03-05","networks":["unionpay","visa"]})).unwrap();
 assert_eq!(b.version,3);std::fs::write(fx_probe_path("v3.json"),bytes(&b).unwrap()).unwrap();
}
#[test]fn prior_refuses_v4(){
 let v3=std::fs::read(fx_probe_path("v3.json")).unwrap();let v4=std::fs::read(fx_probe_path("v4.json")).unwrap();let mut e=Engine{live:Some(Book::decode(&v3).unwrap()),..Default::default()};
 for op in ["load","preview","apply"]{let why=e.exec(&json!({"op":op}),&v4).unwrap_err();assert!(why.contains("暂不支持账本版本 4"));assert_eq!(bytes(e.live.as_ref().unwrap()).unwrap(),v3);assert!(e.staged.is_none());}
}
'''
newer=r'''
#[test]fn next_reads_v3_and_writes_v4(){
 let raw=std::fs::read(fx_probe_path("v3.json")).unwrap();let mut b=Book::decode(&raw).unwrap();assert_eq!(bytes(&b).unwrap(),raw);
 assert_eq!(b.lookup("a").unwrap().networks,["unionpay","visa"]);let prior=b.entries["r/x"].rev.clone();
 b.edit(&json!({"op":"account","id":"foreign","name":"Synthetic JPY","style":2,"amount":"1000","currency":"JPY","openingRate":"0.05","day":"2024-02-29","today":"2024-03-05"})).unwrap();
 let p=bytes(&b).unwrap();assert_eq!(b.version,4);assert_eq!(b.entries["r/x"].rev,prior);assert_eq!(bytes(&Book::decode(&p).unwrap()).unwrap(),p);
 std::fs::write(fx_probe_path("v4.json"),p).unwrap();
}
#[test]fn check_real_public_response(){
 let data=std::fs::read(std::env::var("FX51_PUBLIC_FIXTURE").unwrap()).unwrap();
 let now=std::time::SystemTime::now().duration_since(std::time::UNIX_EPOCH).unwrap().as_millis() as i64;
 let parsed=crate::fx::feed(&data,now).unwrap();assert_eq!(parsed["quotes"].as_object().unwrap().len(),22);
 println!("Public endpoint: 22 valid currencies; published={} next={} (milliseconds UTC)",parsed["published"],parsed["next"]);
}
'''
for crate,probe in [(old,older),(new,newer)]:
 with (crate/'src/tests.rs').open('a',encoding='utf8') as f:f.write(common+probe)
env=dict(os.environ,FX51_PROBE=str(base),CARGO_BUILD_JOBS='1');cases=[(old,'prior_write_v3'),(new,'next_reads_v3_and_writes_v4'),(old,'prior_refuses_v4')]
if args.public_fixture:
 env['FX51_PUBLIC_FIXTURE']=str(P(args.public_fixture).resolve());cases.append((new,'check_real_public_response'))
for crate,test in cases:
 subprocess.run([args.cargo,'+1.88.0','test','--offline','--release','--locked','--quiet','--manifest-path',str(crate/'Cargo.toml'),test,'--','--nocapture'],env=env,check=True)
print("PASS: real Build 50 r3 v3 -> Build 51 byte-identical old ledger, preserved card networks/revisions; v4 round-trip; genuine r3 refused new v4 load, preview and apply without modifying data.")
