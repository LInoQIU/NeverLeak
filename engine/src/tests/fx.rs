use super::*;

#[test]fn fx_feed_validates_raw_decimal_tokens_and_stamps(){
    let stamp=1_798_000_000i64;let mut codes=serde_json::Map::new();for c in super::super::fx::CODES{codes.insert(c.to_string(),json!(2));}
    codes.insert("CNY".into(),json!(1));let valid=json!({"result":"success","base_code":"CNY","time_last_update_unix":stamp,"time_next_update_unix":stamp+86400,"rates":codes});
    let p=super::super::fx::feed(&bytes(&valid).unwrap(),stamp*1000).unwrap();assert_eq!(p["quotes"]["USD"],"0.5");assert_eq!(p["published"],stamp*1000);assert_eq!(p["next"],(stamp+86400)*1000);
    let mut bad=valid.clone();bad["rates"].as_object_mut().unwrap().remove("MOP");assert!(super::super::fx::feed(&bytes(&bad).unwrap(),stamp*1000).is_err());
    for (k,v) in [("result",json!("error")),("base_code",json!("USD")),("time_last_update_unix",json!(stamp+100000)),("time_next_update_unix",json!(stamp-1))] {
      let mut b=valid.clone();b[k]=v;assert!(super::super::fx::feed(&bytes(&b).unwrap(),stamp*1000).is_err());
    }
    for v in [json!(0),json!(-1),json!("bad"),json!(100000000)] {let mut b=valid.clone();b["rates"]["TWD"]=v;assert!(super::super::fx::feed(&bytes(&b).unwrap(),stamp*1000).is_err());}
    assert!(super::super::fx::feed(&vec![b' ';131073],stamp*1000).is_err());
}
#[test]fn fx_fee_batch_and_missing_postings_match_views(){
 let mut b=Book::new();acc(&mut b,"h","HKD","50","").unwrap();acc(&mut b,"j","JPY","0","").unwrap();
 let mut x=event("t","h","j","move","5");x["received"]=json!("90");x["fee"]=json!("0.25");b.edit(&x).unwrap();
 let q=json!({"op":"batchTotals","month":"2024-03","ids":["t"],"inverse":false,"count":1,"kind":"out","category":"~fxfee"});
 let mut e=Engine{live:Some(b.clone()),..Default::default()};let t:V=serde_json::from_slice(&e.exec(&q,&[]).unwrap()).unwrap();
 assert_eq!(t["count"],1);assert_eq!(t["unpriced"],1);assert_eq!(t["expense"],0);
 let old=b.entries["r/t"].rev.clone();x["postingRate"]=json!("0.91");b.edit(&x).unwrap();assert_ne!(b.entries["r/t"].rev,old);
 let v=view_fx(&b,"CNY",json!({"HKD":"0.8","JPY":"0.04"}));assert_eq!(v["exp"],23);assert_eq!(v["budget"],0);
 let mut note=event("t","h","j","move","5");note["note"]=json!("preserve legs");
 b.edit(&note).unwrap();let r=b.rows().next().unwrap().2;assert_eq!((r.received(),r.fee(),r.quote()),(90,25,91_000_000));
 let vt=b.view(&json!({"month":"2024-03","q":"transfer fees"})).unwrap();assert_eq!(vt["matches"],1);
}
#[test]fn fx_rules_all_pairs_and_leg_limits(){
 for c in super::super::fx::CODES {for t in super::super::fx::CODES {
    let units=super::super::fx::scale(c)*7;let conv=super::super::fx::convert(units,c,t,super::super::fx::UNIT,super::super::fx::UNIT).unwrap();
    assert_eq!(conv,super::super::fx::scale(t)*7);
 }}
 let mut b=Book::new();acc(&mut b,"u","USD","0","").unwrap();acc(&mut b,"v","VND","0","").unwrap();
 let mut e=Engine{live:Some(b.clone()),..Default::default()};let original=bytes(&b).unwrap();
 let mut q=event("t","u","v","move","10");q["received"]=json!("12.5");assert!(e.exec(&q,&[]).is_err());
 q["received"]=json!("12");q["fee"]=json!("-0.02");assert!(e.exec(&q,&[]).is_err());
 assert_eq!(bytes(e.live.as_ref().unwrap()).unwrap(),original);assert!(e.staged.is_none());
}

fn acc(b:&mut Book,id:&str,ccy:&str,base:&str,open:&str)->Res<()>{
 b.edit(&json!({"op":"account","id":id,"name":id,"style":1,"currency":ccy,"amount":base,"openingRate":open,"day":"2024-03-01","today":"2024-03-10"}))
}
fn event(id:&str,a:&str,b:&str,kind:&str,amount:&str)->V{
 json!({"op":"row","id":id,"a":a,"b":b,"kind":kind,"cat":match kind{"in"=>"工资","out"=>"餐饮",_=>"转账"},"note":"fixture","day":"2024-03-02","today":"2024-03-10","amount":amount})
}
fn view_fx(b:&Book,base:&str,rates:V)->V{b.view(&json!({"month":"2024-03","today":"2024-03-10","valuationBase":base,"quotes":rates,"daily":true,"groups":true,"metric":"out"})).unwrap()}
#[test]fn fx_exact_scaling_and_half_away_from_zero(){
 assert_eq!(super::super::fx::CODES.len(),22);
 for c in super::super::fx::CODES{let s=super::super::fx::amount("100",c,true).unwrap();assert_eq!(s,100*super::super::fx::scale(c));}
 let f=&super::super::fx::convert;
 assert_eq!(f(1,"USD","JPY",150_5000_0000,100_000_000).unwrap(),2);
 assert_eq!(f(-1,"USD","JPY",150_5000_0000,100_000_000).unwrap(),-2);
 assert_eq!(f(1,"JPY","CNY",500_000,100_000_000).unwrap(),1);
 assert_eq!(f(-1,"JPY","CNY",500_000,100_000_000).unwrap(),-1);
 for c in ["JPY","KRW","VND"]{assert!(super::super::fx::amount("1.01",c,true).is_err());assert_eq!(super::super::fx::amount("1.00",c,true).unwrap(),1);}
 assert!(super::super::fx::rate("0").is_err());assert!(super::super::fx::rate("1.000000001").is_err());
 assert!(f(i64::MAX,"JPY","USD",9_999_999_999_999_999,1).is_err());
 assert_eq!(super::super::fx::math(&json!({"fn":"inverse","rate":"4"})).unwrap()["rate"],"0.25");
}
#[test]fn fx_positions_fees_frozen_history_and_live_valuation(){
 let mut b=Book::new();acc(&mut b,"usd","USD","100","7").unwrap();acc(&mut b,"yen","JPY","0","").unwrap(); assert_eq!(b.version,4);
 let mut q=event("x","usd","yen","move","10");q["received"]=json!("1500");q["fee"]=json!("0.50");q["postingRate"]=json!("7");b.edit(&q).unwrap();
 let mut out=event("y","yen","","out","80");out["postingRate"]=json!("0.05");b.edit(&out).unwrap();
 let snap=bytes(&b).unwrap();
 let v=view_fx(&b,"CNY",json!({"USD":"7.1","JPY":"0.048"}));let aa=&v["accounts"];
 let amount=|id:&str|aa.as_array().unwrap().iter().find(|a|a["id"]==id).unwrap()["balance"].as_i64().unwrap();
 assert_eq!(amount("usd"),8950);assert_eq!(amount("yen"),1420);assert_eq!(v["exp"],750);assert_eq!(v["inc"],0);assert_eq!(v["total"],70361);
 assert_eq!(v["daily"][1]["fees"],350);assert_eq!(v["rowCount"],2);assert_eq!(v["categories"][0][0],"餐饮");
 let v2=view_fx(&b,"USD",json!({"USD":"8","JPY":"0.04"}));assert_eq!(v2["total"],9660);assert_eq!(v2["exp"],750);assert_eq!(snap,bytes(&b).unwrap());
 assert_eq!(Book::decode(&snap).unwrap().lookup("usd").unwrap().ccy(),"USD");
 let filter=b.view(&json!({"month":"2024-03","kind":"out","category":"其他·银行费用"})).unwrap();
 assert_eq!(filter["matches"],1);assert_eq!(filter["rows"][0]["feeOnly"],true);assert_eq!(filter["expense"],350);
 let mut ed=q.clone();ed["received"]=json!("1530");b.edit(&ed).unwrap();assert_eq!(b.rows().find(|(id,_,_)|*id=="x").unwrap().2.fee(),50);
 b.edit(&json!({"op":"delete","id":"r/x","today":"2024-03-10"})).unwrap();let undo=view_fx(&b,"CNY",json!({}));
 assert_eq!(undo["exp"],400);assert_eq!(undo["rowCount"],1);assert!(undo["total"].is_null());
}
#[test]fn fx_missing_is_not_zero_rates_do_not_fill_old_rows(){
 let mut b=Book::new();acc(&mut b,"mop","MOP","5","").unwrap();let q=event("p","mop","","out","2.50");b.edit(&q).unwrap();
 let v=view_fx(&b,"CNY",json!({}));assert!(v["total"].is_null());assert_eq!(v["valuation"]["missing"][0],"mop");assert_eq!(v["missingMonth"],1);assert!(v["rows"][0]["postedCny"].is_null());
 let p=view_fx(&b,"CNY",json!({"MOP":"0.88"}));assert_eq!(p["total"],220);assert_eq!(p["missingMonth"],1);assert_eq!(p["missingCurve"],2);
 let v=view_fx(&b,"MOP",json!({}));assert_eq!(v["total"],250);
 let before=bytes(&b).unwrap();assert!(acc(&mut b,"mop","USD","5","").is_err());assert_eq!(bytes(&b).unwrap(),before);
}
#[test]fn fx_transfer_requires_real_receipt_or_rate_and_preserves_both_legs(){
 let mut b=Book::new();acc(&mut b,"one","CNY","100","").unwrap();acc(&mut b,"two","KRW","0","").unwrap();
 let mut q=event("t","one","two","move","7.5");assert!(b.clone().edit(&q).is_err());
 q["dealRate"]=json!("198.6");b.edit(&q).unwrap();let r=b.rows().next().unwrap().2;assert_eq!(r.received(),1490);
 let mut err=q.clone();err["received"]=json!("1400");assert!(b.clone().edit(&err).is_err());
 let bytes_before=bytes(&b).unwrap();let copy=Book::decode(&bytes_before).unwrap();
 assert_eq!(view_fx(&b,"CNY",json!({"KRW":"0.005"})),view_fx(&copy,"CNY",json!({"KRW":"0.005"})));
 let mut other=b.clone();let mut input=q.clone();input["dealRate"]=json!("");input["received"]=json!("1488");other.edit(&input).unwrap();
 input["received"]=json!("1489");b.edit(&input).unwrap();
 let p=b.reconcile(&other,&json!({"displayLang":"en"}),true).unwrap().1;assert!(p["conflicts"][0]["mine"].as_str().unwrap().contains("KRW"));
 let m=b.reconcile(&other,&json!({"choices":{"r/t":true}}),false).unwrap().0;assert_eq!(m.rows().next().unwrap().2.received(),1488);
}
#[test]fn fx_legacy_unchanged_and_v4_fence(){
 let old=legacy();let raw=bytes(&old).unwrap();assert_eq!(bytes(&Book::decode(&raw).unwrap()).unwrap(),raw);assert_eq!(old.version,2);
 let mut b=old.clone();acc(&mut b,"hkd","HKD","0","").unwrap();assert_eq!(b.version,4);
 assert_eq!(old.reconcile(&b,&json!({}),false).unwrap().0.version,4);
 b.version=3;assert!(Book::decode(&bytes(&b).unwrap()).is_err());
}

#[test] fn r4_sync_descriptions_preserve_values_and_show_rate_direction(){
 let mut b=Book::new();acc(&mut b,"u","USD","100","6.71").unwrap();acc(&mut b,"j","JPY","0","").unwrap();
 let mut swap=event("t","u","j","move","10");swap["received"]=json!("1500");swap["postingRate"]=json!("6.71");swap["note"]=json!("自定义 · Memo");b.edit(&swap).unwrap();
 let before=bytes(&b).unwrap();
 for en in [true,false]{
  let v=b.fx_description("r/t",en).unwrap();assert!(v.contains("1 USD = 150 JPY") && v.contains("1 USD = 6.71 CNY")&&v.contains("自定义 · Memo"));
  assert!(b.fx_description("a/u",en).unwrap().contains(if en{"Opening balance in CNY"}else{"期初折合人民币"}));
 }
 let c=crate::library::Category{name:"名称".into(),alias:"用户 / alias".into(),rank:0,icon:"wallet".into(),color:0,..Default::default()};
 let en=b.category_details("out","餐饮",&c,true);let zh=b.category_details("out","餐饮",&c,false);
 assert!(en.contains("Default order")&&en.contains("Icon: Wallet")&&en.contains("Color: Default"));assert!(zh.contains("默认顺序")&&zh.contains("图标: 钱包"));
 assert!(en.contains("用户 / alias")&&zh.contains("用户 / alias"));assert_eq!(bytes(&b).unwrap(),before);
}

#[test]
fn unpriced_income_and_future_costs_do_not_taint_today_spending() {
    let mut b = Book::new();
    acc(&mut b, "mop", "MOP", "5", "").unwrap();
    acc(&mut b, "wallet", "CNY", "10", "").unwrap();
    b.edit(&event("i", "mop", "", "in", "2.50")).unwrap();
    b.edit(&event("cost", "wallet", "", "out", "3")).unwrap();
    let v = view_fx(&b, "CNY", json!({}));
    assert_eq!(v["missingIncome"], 1);
    assert_eq!(v["missingExpense"], 0);
    assert_eq!(v["exp"], 300);
    assert_eq!(v["dailyAverage"], 30);
    let mut later = event("later", "mop", "", "out", "1");
    // A book reopened with an earlier local date must still respect the report cutoff.
    later["today"] = json!("2024-03-12");
    later["day"] = json!("2024-03-12");
    b.edit(&later).unwrap();
    let v = view_fx(&b, "CNY", json!({}));
    assert_eq!(v["missingExpense"], 1);
    assert_eq!(v["missingDaily"], 0);
    let mut transfer = event("fee", "mop", "wallet", "move", "1");
    transfer["received"] = json!("0.9");
    transfer["fee"] = json!("0.1");
    b.edit(&transfer).unwrap();
    let v = view_fx(&b, "CNY", json!({}));
    assert_eq!(v["missingExpense"], 2);
    assert_eq!(v["missingDaily"], 1);
    assert_eq!(v["missingMonth"], 3);
    assert_eq!(v["missingIncome"], 1);
}
