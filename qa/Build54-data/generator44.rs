use super::*;
use std::fs;
fn act(e:&mut Engine,mut q:V){q["today"]=json!("2024-03-31");q["stamp"]=json!(8832);e.exec(&q,&[]).unwrap();e.exec(&json!({"op":"commit"}),&[]).unwrap();}
#[test] fn genuine44_writes_synthetic_book(){
 let p=std::path::PathBuf::from(std::env::var("FIX54").unwrap());let mut e=Engine::default();
 e.exec(&json!({"op":"load","fresh":true}),&[]).unwrap();
 for (id,v) in [("wallet","120.00"),("bank","1000.00")] {act(&mut e,json!({"op":"account","id":id,"style":1,"name":id,"amount":v,"day":"2024-03-01"}));}
 act(&mut e,json!({"op":"budget","id":"2024-03","amount":"500"}));
 let out=json!({"op":"row","id":"food","a":"wallet","kind":"out","cat":OUT[0],"amount":"12.00","day":"2024-03-03","note":"synthetic lunch"});
 act(&mut e,out.clone());let mut changed=out.clone();changed["amount"]=json!("12.34");act(&mut e,changed);
 act(&mut e,json!({"op":"row","id":"salary","a":"bank","kind":"in","cat":IN[0],"amount":"250.45","day":"2024-03-04","note":"synthetic income"}));
 act(&mut e,json!({"op":"row","id":"xfer","a":"bank","b":"wallet","kind":"move","cat":"转账","amount":"45.67","day":"2024-03-05","note":"synthetic transfer"}));
 let mut gone=out;gone["id"]=json!("removed");act(&mut e,gone);act(&mut e,json!({"op":"delete","id":"r/removed"}));
 let bb=bytes(e.live.as_ref().unwrap()).unwrap();
 let v:V=serde_json::from_slice(&e.exec(&json!({"op":"view","month":"2024-03","today":"2024-03-31"}),&[]).unwrap()).unwrap();
 assert_eq!(v["exp"],1234);assert_eq!(v["inc"],25045);assert_eq!(v["budget"],50000);assert_eq!(v["total"],135811);assert_eq!(v["rowCount"],3);
 fs::write(p.join("b44-v2-synthetic.json"),&bb).unwrap();
 fs::write(p.join("b44-synthetic-view.json"),bytes(&v).unwrap()).unwrap();
 println!("Actual Build44 synthetic fixture: {} bytes, schema {}, 2 accounts, 3 transactions and one retained tombstone",bb.len(),e.live.as_ref().unwrap().version);
}
