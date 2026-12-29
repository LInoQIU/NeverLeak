//! Build44 origin: Git 603247a12d536d963a60ce6a3bd2e174d30ca5d0 (1.1.1/44).
//! Fixture is produced through that revision's real engine from synthetic commands.
use super::super::*;
const OLD:&[u8]=include_bytes!("fixtures54/b44-v2-synthetic.json");
fn live(e:&Engine)->Vec<u8>{bytes(e.live.as_ref().unwrap()).unwrap()}
fn open(raw:&[u8])->Engine{let mut e=Engine::default();assert_eq!(e.exec(&json!({"op":"load"}),raw).unwrap(),raw);e}
fn read(e:&mut Engine,q:V)->V{serde_json::from_slice(&e.exec(&q,&[]).unwrap()).unwrap()}
fn write(e:&mut Engine,mut q:V){q["today"]=json!("2024-03-31");q["stamp"]=json!(9912);let raw=e.exec(&q,&[]).unwrap();Book::decode(&raw).unwrap();e.exec(&json!({"op":"commit"}),&[]).unwrap();assert_eq!(raw,live(e));}
fn v(e:&mut Engine,rate:&str)->V{read(e,json!({"op":"view","month":"2024-03","today":"2024-03-31","valuationBase":"CNY","quotes":{"USD":rate}}))}
fn fmt(e:&mut Engine)->V{read(e,json!({"op":"formatTransition"}))}
fn sub()->V{json!({"op":"planSave","id":"p54","name":"synthetic","kind":"subscription","a":"bank","cat":OUT[0],"first":"2024-03-06","unit":"month","every":1,"count":0,"amount":"2.00","fee":"","interest":"","auto":false,"today":"2024-03-31"})}
fn row(key:&str,amt:&str)->V{json!({"op":"row","id":key,"a":"wallet","kind":"out","cat":OUT[0],"amount":amt,"day":"2024-03-03","note":"synthetic lunch"})}
fn syncq(op:&str)->V{json!({"op":op,"today":"2024-03-31"})}
fn csv()->V{json!({"op":"csvPage","displayLang":"en","from":"2024-03-01","to":"2024-03-31","after":"","account":""})}
#[test]fn genuine_44_readonly_and_commit_abort_boundary(){
 let mut e=open(OLD);let old=v(&mut e,"7");for(k,n)in [("total",135811),("rowCount",3),("exp",1234),("inc",25045),("budget",50000)]{assert_eq!(old[k],n);}
 assert_eq!(read(&mut e,csv())["count"],3);assert_eq!(fmt(&mut e),json!({"live":2,"next":2}));
 let staged=e.exec(&sub(),&[]).unwrap();assert_eq!(fmt(&mut e),json!({"live":2,"next":5}));assert_eq!(live(&e),OLD);
 // Persisted old image is what a process restart sees before a successful write.
 let mut restarted=open(OLD);assert_eq!(v(&mut restarted,"7"),old);
 e.exec(&json!({"op":"abort"}),&[]).unwrap();assert_eq!(fmt(&mut e)["next"],2);assert_eq!(live(&e),OLD);
 assert_eq!(e.exec(&sub(),&[]).unwrap(),staged);e.exec(&json!({"op":"commit"}),&[]).unwrap();
 let before:V=serde_json::from_slice(OLD).unwrap();let after:V=serde_json::from_slice(&staged).unwrap();assert_eq!(after["version"],5);
 for (key,entry)in before["entries"].as_object().unwrap(){assert_eq!(&after["entries"][key],entry,"old history changed: {key}");}
 let mut upgraded=open(&staged);let vv=v(&mut upgraded,"8");for k in ["total","rowCount","exp","inc","budget"]{assert_eq!(vv[k],old[k]);}
}
#[test]fn genuine44_sync_plan_mobile_offline_replay_and_conflict(){
 let mut old=open(OLD);write(&mut old,row("food","13.45"));let edit44=live(&old);
 let mut e=open(OLD);write(&mut e,sub());let mut e5=live(&e);let rp=e.exec(&syncq("preview"),&edit44).unwrap();assert_eq!(live(&e),e5);assert!(e.staged.is_none());assert!(!rp.is_empty());
 e.exec(&syncq("apply"),&edit44).unwrap();e.exec(&json!({"op":"abort"}),&[]).unwrap();assert_eq!(live(&e),e5);
 e5=e.exec(&syncq("apply"),&edit44).unwrap();e.exec(&json!({"op":"commit"}),&[]).unwrap();
 let mut upgraded=open(&e5);assert_eq!(v(&mut upgraded,"7")["exp"],1345);
 assert_eq!(upgraded.exec(&syncq("apply"),&edit44).unwrap(),e5);upgraded.exec(&json!({"op":"commit"}),&[]).unwrap();
 let mut peer=open(&e5);write(&mut peer,row("food","20.01"));write(&mut upgraded,row("food","30.01"));let local=live(&upgraded);let remote=live(&peer);
 let conflicts:V=serde_json::from_slice(&upgraded.exec(&syncq("preview"),&remote).unwrap()).unwrap();assert_eq!(conflicts["conflicts"].as_array().unwrap().len(),1);
 assert!(upgraded.exec(&syncq("apply"),&remote).is_err());assert!(upgraded.staged.is_none());assert_eq!(live(&upgraded),local);
 let q=json!({"op":"apply","today":"2024-03-31","choices":{"r/food":true}});let finalraw=upgraded.exec(&q,&remote).unwrap();upgraded.exec(&json!({"op":"commit"}),&[]).unwrap();assert_eq!(v(&mut upgraded,"7")["exp"],2001);
 for original in [&edit44,&local,&remote]{assert_eq!(upgraded.exec(&syncq("apply"),original).unwrap(),finalraw);upgraded.exec(&json!({"op":"commit"}),&[]).unwrap();}
}
#[test]fn rejects_incomplete_legacy_input_without_mutating_valid_live(){
 let mut e=open(OLD);write(&mut e,sub());let original=live(&e);
 for cut in [0usize,1,32,OLD.len()/2,OLD.len()-1]{for op in ["load","apply","preview","check"]{assert!(e.exec(&syncq(op),&OLD[..cut]).is_err(),"{op} accepted cut {cut}");assert_eq!(live(&e),original);assert!(e.staged.is_none());}}
}
#[test]fn privacy_and_csv_after_legacy_upgrade(){
 let mut e=open(OLD);write(&mut e,sub());let csv0=read(&mut e,csv());
 assert_eq!(csv0["count"],3);let content=csv0["csv"].as_str().unwrap();assert!(content.contains("synthetic transfer"));assert!(!content.contains("removed"));assert_eq!(content.matches("\"xfer\"").count(),1);
 write(&mut e,json!({"op":"hide"}));let hid=live(&e);assert!(e.exec(&csv(),&[]).is_err());let mut r=open(&hid);
 for op in ["stats53","stats53Rows"]{let o=read(&mut r,json!({"op":op,"month":"2024-03","today":"2024-03-31","mode":"year","metric":"all","limit":90}));assert_eq!(o["hidden"],true);for k in ["rows","totals","buckets"]{assert!(o.get(k).is_none());}}
 assert!(r.exec(&csv(),&[]).is_err());assert_eq!(hid,live(&r));write(&mut r,json!({"op":"hide"}));assert_eq!(csv0,read(&mut r,csv()));
}
#[test]fn true_44_to_foreign_installment_frozen_fx_and_rounding(){
 let mut e=open(OLD);write(&mut e,json!({"op":"account","id":"usd54","style":1,"name":"USD","amount":"10.00","currency":"USD","openingRate":"7","day":"2024-03-01"}));assert_eq!(fmt(&mut e)["next"],4);
 let mut p=sub();p["kind"]=json!("installment");p["a"]=json!("usd54");p["count"]=json!(3);p["amount"]=json!("1.01");p["fee"]=json!("0.02");p["first"]=json!("2024-03-06");p["unit"]=json!("day");
 write(&mut e,p);assert_eq!(fmt(&mut e)["next"],5);let before=v(&mut e,"7");assert_eq!(before["exp"],1234);
 for i in 0..3{write(&mut e,json!({"op":"planAction","id":"p54","action":"post","index":i,"rate":"7","settlementFee":""}));let raw=live(&e);e=open(&raw);}
 let view7=v(&mut e,"7");let view8=v(&mut e,"8");assert_eq!(view7["exp"],1955);assert_eq!(view8["exp"],1955);assert_eq!(view8["total"].as_i64().unwrap()-view7["total"].as_i64().unwrap(),897);assert_eq!(view7["rowCount"],6);
 let rows=read(&mut e,csv());assert_eq!(rows["count"],6);let stats=read(&mut e,json!({"op":"stats53","mode":"year","metric":"all","month":"2024-03","today":"2024-03-31"}));assert_eq!(stats["totals"]["expenseKnown"],1955);
}
