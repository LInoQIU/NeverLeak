"""Exercise unmodified r2 and current r3 Rust interpreters against shared, synthetic fixtures."""
import argparse,hashlib,os,pathlib,shutil,subprocess,tempfile,zipfile
P=pathlib.Path
root=P(__file__).resolve().parents[1]
ap=argparse.ArgumentParser();ap.add_argument("--r2-source",required=True);ap.add_argument("--cargo",default="cargo");args=ap.parse_args()
zpath=P(args.r2_source);assert hashlib.sha256(zpath.read_bytes()).hexdigest()=="c8529d588d86bca044cb52319fcfad8426d04dd8a5d6bf26b8516232f61fbb6e"
(root/'build').mkdir(exist_ok=True)
base=P(tempfile.mkdtemp(prefix='card-compat-',dir=root/'build'))
r2=base/'r2';r3=base/'r3';r3.mkdir()
with zipfile.ZipFile(zpath) as z:
    for i in z.infolist():
        rel=pathlib.PurePosixPath(i.filename).parts[1:]
        if not rel or rel[0]!='engine' or (rel[1] not in ('src','Cargo.toml','Cargo.lock')):continue
        assert '..' not in rel
        f=r2.joinpath(*rel[1:]);f.parent.mkdir(exist_ok=True,parents=True);f.write_bytes(z.read(i))
for f in ['Cargo.toml','Cargo.lock']:shutil.copyfile(root/'engine'/f,r3/f)
shutil.copytree(root/'engine/src',r3/'src')
helper='\nfn compat_path(s:&str)->std::path::PathBuf{std::path::PathBuf::from(std::env::var("NETWORK_COMPAT_PATH").unwrap()).join(s)}\n'
old=r'''
#[test]
fn probe_write_authentic_r2(){std::fs::write(compat_path("r2.json"),bytes(&legacy()).unwrap()).unwrap();}
#[test]
fn probe_r2_rejects_v3_without_writing(){
 let old=std::fs::read(compat_path("r2.json")).unwrap();let upgraded=std::fs::read(compat_path("r3.json")).unwrap();
 let mut e=Engine{live:Some(Book::decode(&old).unwrap()),..Default::default()};
 for op in ["load","preview","apply"]{
   let failure=e.exec(&json!({"op":op}),&upgraded).unwrap_err();
   assert!(failure.contains("暂不支持账本版本 3"),"{failure}");assert_eq!(bytes(e.live.as_ref().unwrap()).unwrap(),old);assert!(e.staged.is_none());
 }
}
'''
new=r'''
#[test]
fn probe_read_r2_and_write_r3(){
 let prior=std::fs::read(compat_path("r2.json")).unwrap();let mut b=Book::decode(&prior).unwrap();
 assert_eq!(bytes(&b).unwrap(),prior);let old=view(&b);
 b.edit(&json!({"op":"account","id":"a","style":7,"name":"微信 · 零钱","amount":"1000","day":"2024-02-29","today":"2024-03-05","networks":["visa","unionpay"]})).unwrap();
 assert_eq!(b.version,3);assert_eq!(view(&b)["total"],old["total"]);assert_eq!(b.lookup("a").unwrap().networks,["unionpay","visa"]);
 std::fs::write(compat_path("r3.json"),bytes(&b).unwrap()).unwrap();
}
'''
for path,suite in [(r2,old),(r3,new)]:
 with (path/'src/tests.rs').open('a',encoding='utf8') as f:f.write(helper+suite)
env=dict(os.environ,NETWORK_COMPAT_PATH=str(base),CARGO_BUILD_JOBS='1')
for crate,test in [(r2,'probe_write_authentic_r2'),(r3,'probe_read_r2_and_write_r3'),(r2,'probe_r2_rejects_v3_without_writing')]:
 subprocess.run([args.cargo,'+1.88.0','test','--offline','--release','--locked','--quiet','--manifest-path',str(crate/'Cargo.toml'),test],env=env,check=True)
print("PASS: exact r2 -> r3 bytes; r3 enriched fixture; authentic r2 rejects v3 load, preview and apply without modifying live state or staging.")
