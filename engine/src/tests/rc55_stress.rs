use super::*;
use std::time::Instant;
fn read55(e:&mut Engine,q:V)->V { serde_json::from_slice(&e.exec(&q,&[]).unwrap()).unwrap() }
fn open55(raw:&[u8])->(Engine,Vec<u8>) { let mut e=Engine::default(); let canonical=e.exec(&json!({"op":"load"}),raw).unwrap(); (e,canonical) }
fn check55(e:&mut Engine,n:usize,inc:i64,exp:i64) {
 let v=read55(e,json!({"op":"view","month":"2024-03","today":"2024-03-31","limit":40}));
 assert_eq!(v["rowCount"],n); assert_eq!(v["inc"],inc); assert_eq!(v["exp"],exp); assert_eq!(v["total"],200_000_000+inc-exp);
}
fn load55(n:usize)->(Engine,Vec<u8>,i64,i64) {
 let mut inc=0i64; let mut exp=0i64;
 let rows:Vec<V>=(0..n).map(|i|{
 let value=100+(i%971) as i64;
 let (kind,cat,b)=match i%5{0=>{inc+=value;("in",IN[0],"")},1=>("move","\u{8f6c}\u{8d26}","b"),_=>{exp+=value;("out",OUT[i%OUT.len()],"")}};
 json!({"id":format!("r{i:06}"),"day":"2024-03-01","kind":kind,"a":"a","b":b,"cat":cat,"note":if i%100==0{format!("qa needle55 {i}")}else{format!("qa ordinary {i}")},"value":value})
 }).collect();
 let data=json!({"version":1,"hidden":false,"accounts":[{"id":"a","name":"QA A","start":"2024-03-01","base":100_000_000,"style":2},{"id":"b","name":"QA B","start":"2024-03-01","base":100_000_000,"style":2}],"rows":rows,"budgets":{}});
 let now=Instant::now();let (e,c)=open55(&bytes(&data).unwrap());eprintln!("RC55 n={n}: decoded/canonicalized {} bytes in {} ms",c.len(),now.elapsed().as_millis());(e,c,inc,exp)
}
fn pressure55(n:usize) {
 let (mut e,start,inc,exp)=load55(n);
 check55(&mut e,n,inc,exp);
 let t=Instant::now();let q=json!({"op":"view","month":"2024-03","today":"2024-03-31","q":"needle55","compareLiteral":true,"limit":40});
 for _ in 0..5{let v=read55(&mut e,q.clone());assert_eq!(v["matches"],(n+99)/100);assert_eq!(v["rows"].as_array().unwrap().len(),40.min((n+99)/100));}
 eprintln!("RC55 n={n}: 5 searches {} ms",t.elapsed().as_millis());
 let t=Instant::now();let mut q=json!({"op":"csvPage","displayLang":"en","after":""}); let(mut pages,mut count)=(0,0);
 loop {let p=read55(&mut e,q.clone());count+=p["count"].as_u64().unwrap() as usize;pages+=1;
 let next=p["next"].as_str().unwrap();if next.is_empty(){break;}assert_ne!(q["after"],next);assert!(pages<=n/128+2);q["after"]=json!(next);}
 assert_eq!(count,n);eprintln!("RC55 n={n}: CSV {pages} pages / {count} rows {} ms",t.elapsed().as_millis());
 let totals=read55(&mut e,json!({"op":"stats53","mode":"year","metric":"all","month":"2024-03","today":"2024-03-31"}));
 assert_eq!(totals["totals"]["incomeKnown"],inc);assert_eq!(totals["totals"]["expenseKnown"],exp);
 assert_eq!(bytes(e.live.as_ref().unwrap()).unwrap(),start);
 let t=Instant::now();
 for i in 0..6 {
 let q=json!({"op":"row","id":format!("qaextra{i}"),"kind":"out","cat":OUT[0],"a":"a","amount":"1.25","day":"2024-03-02","today":"2024-03-31","note":format!("extra unique {i}")});
 let staged=e.exec(&q,&[]).unwrap();check55(&mut e,n+i/2,inc,exp+125*(i/2) as i64);
 if i%2==0{e.exec(&json!({"op":"abort"}),&[]).unwrap();assert!(e.staged.is_none());}
 else{e.exec(&json!({"op":"commit"}),&[]).unwrap();let (reopened,canonical)=open55(&staged);assert_eq!(canonical,staged);e=reopened;}
 }
 check55(&mut e,n+3,inc,exp+375);
 let end=bytes(e.live.as_ref().unwrap()).unwrap();for c in [0,1,end.len()/2,end.len()-1]{assert!(e.exec(&json!({"op":"load"}),&end[..c]).is_err());assert_eq!(bytes(e.live.as_ref().unwrap()).unwrap(),end);}
 eprintln!("RC55 n={n}: 6 stage/abort/commit cycles + 4 invalid reloads {} ms",t.elapsed().as_millis());
}
#[test] fn rc55_pressure_10000(){pressure55(10_000)}
#[test] fn rc55_pressure_30000(){pressure55(30_000)}
#[test] fn rc55_pressure_60000(){pressure55(60_000)}

