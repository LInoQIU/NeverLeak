use super::*;
mod plan_guards;
mod beta53_contract;
mod beta54_search_ui;
mod plan_business;
fn legacy() -> Book {
    Book::decode(r#"{"version":1,"hidden":false,"accounts":[{"id":"a","start":"2024-02-29","name":"微信 · 零钱","base":100000,"style":0},{"id":"b","start":"2024-03-01","name":"现金","base":1000,"style":2}],"rows":[{"id":"x","kind":"out","cat":"餐饮","a":"a","b":"","day":"2024-03-01","note":"饭","value":1250}],"budgets":{"2024-03":40000}}"#.as_bytes()).unwrap()
}
fn change(b: &mut Book, key: &str, amt: &str) -> Res<()> {
    b.edit(&json!({"op":"row","id":key,"kind":"out","cat":"餐饮","amount":amt,"day":"2024-03-01","today":"2024-03-05","a":"a","note":"饭"}))
}
fn preview(a: &Book, b: &Book) -> V {
    a.reconcile(b, &json!({}), true).unwrap().1
}
fn merge(a: &Book, b: &Book) -> Book {
    a.reconcile(b, &json!({}), false).unwrap().0
}
fn view(a: &Book) -> V {
    a.view(&json!({"month":"2024-03"})).unwrap()
}
#[test]
fn currency() {
    for bad in [
        "--3",
        "0",
        "1,000",
        "1.222",
        "3e1",
        "-0.1",
        "1 1",
        "",
        ".",
        "4.2.2",
        "10000000000",
    ] {
        assert!(cents(bad, false).is_err())
    }
    assert_eq!(cents("-.01", true).unwrap(), -1);
    assert_eq!(cents(".5", false).unwrap(), 50)
}
#[test]
fn dates() {
    assert!(valid_date("2000-02-29"));
    for d in [
        "1900-02-29",
        "2024-11-31",
        "2023-02-29",
        "01-02-03",
        "测试数据",
    ] {
        assert!(!valid_date(d))
    }
}
#[test]
fn old_roundtrip() {
    let b = legacy();
    let v = view(&b);
    assert_eq!(v["total"], 99750);
    assert_eq!(v["budget"], 40000);
    assert_eq!(v["curve"][0], 99750);
    let bytes = bytes(&b).unwrap();
    assert_eq!(view(&Book::decode(&bytes).unwrap()), v)
}
#[test]
fn transfer() {
    let mut b = legacy();
    let mut q = json!({"op":"row","kind":"move","cat":"转账","a":"b","b":"a","id":"y","amount":"30.18","today":"2024-03-02","day":"2024-03-01"});
    b.edit(&q).unwrap();
    let v = view(&b);
    assert_eq!(v["total"], 99750);
    assert_eq!(v["accounts"][1]["balance"], -2018);
    assert_eq!(v["exp"], 1250);
    q["amount"] = json!("0.01");
    b.edit(&q).unwrap();
    assert_eq!(view(&b)["accounts"][1]["balance"], 999);
    q["day"] = json!("2024-02-29");
    assert!(b.clone().edit(&q).is_err());
    q["day"] = json!("2024-03-01");
    q["b"] = json!("b");
    assert!(b.edit(&q).is_err())
}
#[test]
fn parallel_edits() {
    let mut a = legacy();
    let mut b = a.clone();
    change(&mut a, "x", "10").unwrap();
    change(&mut b, "x", "80").unwrap();
    assert_eq!(preview(&a, &b)["conflicts"].as_array().unwrap().len(), 1);
    assert!(a.reconcile(&b, &json!({}), false).is_err());
    let c = a
        .reconcile(&b, &json!({"choices":{"r/x":true}}), false)
        .unwrap()
        .0;
    assert_eq!(view(&c)["exp"], 8000);
    assert_eq!(view(&merge(&a, &c)), view(&c));
    assert_eq!(view(&merge(&c, &a)), view(&c));
    assert_eq!(view(&merge(&c, &b)), view(&c))
}
#[test]
fn independent_additions() {
    let mut a = legacy();
    let mut b = a.clone();
    change(&mut a, "u", "0.10").unwrap();
    change(&mut b, "v", "0.20").unwrap();
    let c = merge(&a, &b);
    assert_eq!(view(&c)["exp"], 1280);
    assert_eq!(view(&merge(&c, &c)), view(&c));
    assert_eq!(view(&c), view(&merge(&b, &a)))
}
#[test]
fn duplicate() {
    let mut a = legacy();
    let mut b = a.clone();
    change(&mut a, "u", "30").unwrap();
    change(&mut b, "v", "30").unwrap();
    assert_eq!(preview(&a, &b)["conflicts"][0]["type"], "疑似重复流水");
    let c = a
        .reconcile(&b, &json!({"choices":{"r/v":false}}), false)
        .unwrap()
        .0;
    assert_eq!(view(&merge(&c, &b))["exp"], 4250)
}
#[test]
fn tombstones() {
    let mut a = legacy();
    let mut b = a.clone();
    a.edit(&json!({"op":"delete","id":"r/x","today":"2024-04-01"}))
        .unwrap();
    assert_eq!(view(&merge(&b, &a))["rowCount"], 0);
    assert_eq!(view(&merge(&a, &b))["rowCount"], 0);
    change(&mut b, "x", "5").unwrap();
    assert!(a.reconcile(&b, &json!({}), false).is_err());
    assert_eq!(preview(&a, &b)["conflicts"][0]["mine"], "已删除")
}
#[test]
fn dependency() {
    let mut a = legacy();
    let mut b = a.clone();
    for key in ["r/x", "a/a"] {
        a.edit(&json!({"op":"delete","id":key,"today":"2024-04-01"}))
            .unwrap();
    }
    change(&mut b, "new", "1").unwrap();
    assert_eq!(preview(&a, &b)["conflicts"][0]["type"], "账户关联冲突");
    assert!(a
        .reconcile(&b, &json!({"choices":{"a/a":false}}), false)
        .is_err());
    let c = a
        .reconcile(&b, &json!({"choices":{"a/a":true}}), false)
        .unwrap()
        .0;
    assert_eq!(view(&c)["exp"], 100)
}
#[test]
fn reject_corrupt() {
    for f in [r#"{"version":3}"#, r#"{"version":1,"accounts":[]}"#, ""] {
        assert!(Book::decode(f.as_bytes()).is_err())
    }
    let mut b = legacy();
    b.entries.get_mut("a/a").unwrap().rev = "123".into();
    assert!(Book::decode(&bytes(&b).unwrap()).is_err())
}
#[test]
fn replace_then_sync() {
    let mut a = legacy();
    let b = a.clone();
    change(&mut a, "x", "10").unwrap();
    change(&mut a, "y", "0.10").unwrap();
    let c = a.reconcile(&b, &json!({"replace":true}), false).unwrap().0;
    assert_eq!(view(&merge(&c, &a)), view(&b))
}
#[test]
fn failed_save() {
    let mut e = Engine::default();
    e.exec(&json!({"op":"load"}), &bytes(&legacy()).unwrap())
        .unwrap();
    e.exec(&json!({"op":"delete","id":"r/x","today":"2024-05-01"}), &[])
        .unwrap();
    e.exec(&json!({"op":"abort"}), &[]).unwrap();
    assert_eq!(view(e.live.as_ref().unwrap())["exp"], 1250)
}
#[test]
fn volume() {
    let mut b = legacy();
    for i in 0..10000 {
        let k = format!("r/x{i}");
        let n = Node::new(&k, b.entries["r/x"].data.clone(), i, Set::new()).unwrap();
        b.entries.insert(k, n);
    }
    let v = view(&Book::decode(&bytes(&b).unwrap()).unwrap());
    assert_eq!(v["rowCount"], 10001);
    assert_eq!(v["exp"], 12501250);
    assert_eq!(v["rows"].as_array().unwrap().len(), 50)
}
#[test]
fn no_duplicate_keys() {
    let input = r#"{"version":1,"hidden":false,"accounts":[],"rows":[],"budgets":{"2025-01":123,"2025-01":456}}"#;
    assert!(Book::decode(input.as_bytes()).is_err());
    let input = r#"{"version":1,"hidden":false,"accounts":[{"id":"a","style":0,"name":"甲","start":"2025-01-01","base":0,"base":5}],"rows":[],"budgets":{}}"#;
    assert!(Book::decode(input.as_bytes()).is_err());
    let n = String::from_utf8(bytes(&legacy().entries["a/a"]).unwrap()).unwrap();
    assert!(Book::decode(
        format!(r#"{{"version":2,"hidden":false,"entries":{{"a/a":{n},"a/a":{n}}}}}"#).as_bytes()
    )
    .is_err());
}
#[test]
fn two_devices_resolve_the_same_duplicate() {
    let mut a = legacy();
    let mut b = a.clone();
    change(&mut a, "u", "18.10").unwrap();
    change(&mut b, "v", "18.10").unwrap();
    let (c, report) = a
        .reconcile(&b, &json!({"choices":{"r/v":false}}), false)
        .unwrap();
    assert_eq!(report["added"], 0);
    let d = b
        .reconcile(&a, &json!({"choices":{"r/u":false}}), false)
        .unwrap()
        .0;
    assert_eq!(view(&merge(&d, &c))["exp"], 3060);
    assert_eq!(view(&merge(&c, &d))["rowCount"], 2);
}
#[test]
fn possible_amount_mismatch() {
    let mut a = legacy();
    let mut b = a.clone();
    for (book, id, amt) in [(&mut a, "v", "35.60"), (&mut b, "u", "53.60")] {
        book.edit(&json!({"op":"row","id":id,"kind":"out","cat":"餐饮","amount":amt,"day":"2024-03-01","today":"2024-03-05","a":"a","note":"同事聚餐"})).unwrap();
    }
    assert_eq!(preview(&a, &b)["conflicts"][0]["type"], "金额待核对");
    assert!(a.reconcile(&b, &json!({}), false).is_err());
    for (choice, wanted) in [
        (json!(false), 4810),
        (json!(true), 6610),
        (json!("both"), 10170),
    ] {
        let (c, report) = a
            .reconcile(&b, &json!({"choices":{"r/u":choice}}), false)
            .unwrap();
        assert_eq!(view(&c)["exp"], wanted);
        assert_eq!(view(&merge(&c, &a)), view(&c));
        assert_eq!(view(&merge(&c, &b)), view(&c));
        assert_eq!(report["result"]["total"], 101000 - wanted);
    }
}
#[test]
fn empty_opening_and_paging() {
    let mut b = legacy();
    b.edit(&json!({"op":"account","id":"q","name":"现金2","day":"2024-03-01","today":"2024-03-05","style":2,"amount":""})).unwrap();
    assert_eq!(view(&b)["total"], 99750);
    for i in 0..52 {
        change(&mut b, &format!("z{i}"), "9").unwrap();
    }
    let v = b
        .view(&json!({"month":"2024-03","offset":40,"limit":10}))
        .unwrap();
    let all = b.view(&json!({"month":"2024-03","limit":100})).unwrap();
    assert_eq!(v["matches"], 53);
    assert_eq!(
        v["rows"].as_array().unwrap(),
        &all["rows"].as_array().unwrap()[40..50]
    );
}

#[test]
fn opposite_directions_need_distinct_labels() {
    let mut a=legacy(); let mut b=a.clone();
    for (book,kind) in [(&mut a,"in"),(&mut b,"out")] {
        book.edit(&json!({"op":"row","id":"x","kind":kind,"cat":"其他","amount":"30","day":"2024-03-01","today":"2024-03-02","a":"a","note":"调整"})).unwrap();
    }
    let report=preview(&a,&b); let c=&report["conflicts"][0];
    assert_ne!(c["mine"],c["theirs"]);
    assert!(s(c,"mine").contains("收入") && s(c,"theirs").contains("支出"));
}

#[test]
fn full_restore_respects_hide_flag() {
    let a=legacy(); let mut b=a.clone(); b.hidden=true;
    let (out,r)=a.reconcile(&b,&json!({"replace":true}),true).unwrap();
    assert!(out.hidden && r["identical"]==false);
    assert!(!merge(&a,&b).hidden);
}

#[test]
fn search_displayed_amount_and_mask() {
    let mut b=legacy();change(&mut b,"x","1234567.89").unwrap();
    for query in ["1,234,567.89","1234567.89","−1,234,567.89"] {
        let q=json!({"month":"2024-03","q":query});
        assert_eq!(b.view(&q).unwrap()["matches"],1);
        b.hidden=true;assert_eq!(b.view(&q).unwrap()["matches"],0); b.hidden=false;
    }
}

#[test]
fn boundary_and_no_partial_commit() {
    let mut e=Engine::default();
    e.exec(&json!({"op":"load"}),&bytes(&legacy()).unwrap()).unwrap();
    let q=json!({"op":"account","id":"cc","amount":"-9999999999.99","day":"2024-02-29","today":"2024-03-01","style":7,"name":"欠款"});
    e.exec(&q,&[]).unwrap();
    assert_eq!(view(e.live.as_ref().unwrap())["accounts"].as_array().unwrap().len(),2);
    e.exec(&json!({"op":"commit"}),&[]).unwrap();
    let before=bytes(e.live.as_ref().unwrap()).unwrap();
    for raw in ["10000000000","-10000000000","1.111","--1"] {
        let mut bad=q.clone();bad["amount"]=json!(raw);assert!(e.exec(&bad,&[]).is_err());
        assert_eq!(bytes(e.live.as_ref().unwrap()).unwrap(),before);
    }
}

#[test]
fn date_boundaries_and_future_restore() {
    assert!(valid_date("2000-02-29")&&valid_date("2199-12-31"));
    for bad in ["1899-12-31","1900-02-29","2100-02-29","2200-01-01","2024-13-01","2026-04-31"]{assert!(!valid_date(bad))}
    let mut e=Engine::default();e.exec(&json!({"op":"load","fresh":true}),&[]).unwrap();
    for op in ["preview","apply"] {
        assert!(e.exec(&json!({"op":op,"today":"2024-02-29"}),&bytes(&legacy()).unwrap()).is_err());
        assert_eq!(e.live.as_ref().unwrap().entries.len(),0);
    }
}

#[test]
fn differential_ledger_1000() {
    let mut b=legacy();
    let (mut cash,mut wallet,mut inc,mut exp)=(1000i64,98750i64,0i64,1250i64);
    let mut seed=20261220u64;
    for i in 0..1000{
        seed=seed.wrapping_mul(6364136223846793005).wrapping_add(1);
        let v=((seed>>24)%99999+1)as i64;
        let (a,to,kind,cat)=match seed%4{
           0=>{cash+=v;inc+=v;("b","","in","工资")},
           1=>{wallet-=v;exp+=v;("a","","out","交通")},
           2=>{cash-=v;wallet+=v;("b","a","move","转账")},
           _=>{wallet-=v;cash+=v;("a","b","move","转账")}
        };
        b.edit(&json!({"op":"row","id":format!("d{i}"),"a":a,"b":to,"kind":kind,"cat":cat,"amount":money(v),"day":format!("2024-03-{:02}",1+i%31),"today":"2024-04-01"})).unwrap();
    }
    let b=Book::decode(&bytes(&b).unwrap()).unwrap();let v=view(&b);
    assert_eq!(v["accounts"][0]["balance"],wallet);assert_eq!(v["accounts"][1]["balance"],cash);
    assert_eq!(v["inc"],inc);assert_eq!(v["exp"],exp);assert_eq!(v["total"],cash+wallet);
    assert_eq!(v["curve"][30],cash+wallet);assert_eq!(v["surplus"],inc-exp);
    for (id,n) in [("a",wallet-100000),("b",cash-1000)] {
        assert_eq!(b.view(&json!({"month":"2024-03","filter":id})).unwrap()["net"],n);
    }
    let mut ids=Set::new();
    for i in 0..26{
       let page=b.view(&json!({"month":"2024-03","offset":40*i,"limit":40})).unwrap();
       for r in page["rows"].as_array().unwrap(){assert!(ids.insert(s(r,"id").to_string()));}
    }
    assert_eq!(ids.len(),1001);
}

#[test]
fn tombstones_do_not_imply_shared_live_accounts() {
    let mut a=legacy();let mut b=a.clone();
    for (book,id) in [(&mut a,"a"),(&mut b,"b")] {
        book.edit(&json!({"op":"delete","id":"r/x","today":"2024-05-01"})).unwrap();
        book.edit(&json!({"op":"delete","id":format!("a/{id}"),"today":"2024-05-01"})).unwrap();
    }
    assert_eq!(preview(&a,&b)["shared"],0);
}

#[test]
fn signed_search_obeys_transfer_side() {
    let mut b=legacy();
    b.edit(&json!({"op":"row","kind":"move","cat":"转账","a":"a","b":"b","id":"y","amount":"1030.18","day":"2024-03-01","today":"2024-03-02"})).unwrap();
    for (id,q,matches) in [("a","−1,030.18",1),("b","-1030.18",0),("b","+1030.18",1),("","1030.18",1)]{
       assert_eq!(b.view(&json!({"month":"2024-03","filter":id,"q":q})).unwrap()["matches"],matches);
    }
}

fn batch_engine(book: &Book) -> Engine {
    Engine { live: Some(book.clone()), staged: None }
}
fn batch_prepare(engine: &mut Engine, q: &mut V) -> V {
    q["op"]=json!("batchPreview");
    let summary:V=serde_json::from_slice(&engine.exec(q,&[]).unwrap()).unwrap();
    q["op"]=json!("batchDelete");
    q["proof"]=summary["proof"].clone();
    summary
}
#[test]
fn batch_cross_page_and_sync() {
    let mut b=legacy();
    for i in 0..83 {
        change(&mut b,&format!("p{i}"),"1").unwrap();
    }
    b.edit(&json!({"op":"row","id":"elsewhere","kind":"in","cat":"工资","a":"b","amount":"20","day":"2024-03-03","today":"2024-03-05"})).unwrap();
    let mut e=batch_engine(&b);
    let mut q=json!({"month":"2024-04","all":true,"filter":"a","offset":40,"limit":40,"count":82,"ids":["p1","p81"],"inverse":true});
    batch_prepare(&mut e,&mut q);
    e.exec(&q,&[]).unwrap();
    assert_eq!(view(e.live.as_ref().unwrap())["rowCount"],85);
    e.exec(&json!({"op":"abort"}),&[]).unwrap();
    assert_eq!(view(e.live.as_ref().unwrap())["rowCount"],85);
    let encoded=e.exec(&q,&[]).unwrap();
    e.exec(&json!({"op":"commit"}),&[]).unwrap();
    let mut after=Book::decode(&encoded).unwrap();
    assert_eq!(view(&after)["rowCount"],3);
    assert_eq!(view(&after)["exp"],200);
    assert_eq!(view(&after)["inc"],2000);
    assert_eq!(view(&merge(&after,&b))["rowCount"],3);
    assert!(after.edit(&json!({"op":"delete","id":"a/a","today":"2024-03-05"})).is_err());
    assert!(e.exec(&q,&[]).is_err());
}
#[test]
fn batch_transfer_both_sides_and_delete_account() {
    let mut b=legacy();
    b.edit(&json!({"op":"row","kind":"move","cat":"转账","a":"b","b":"a","id":"y","amount":"30.18","today":"2024-03-02","day":"2024-03-01"})).unwrap();
    let mut e=batch_engine(&b);
    let mut q=json!({"month":"2024-03","filter":"a","ids":[],"inverse":true,"count":2});
    assert_eq!(batch_prepare(&mut e,&mut q)["moves"],1);
    let mut after=Book::decode(&e.exec(&q,&[]).unwrap()).unwrap();
    assert_eq!(view(&after)["accounts"][1]["balance"],1000);
    assert_eq!(view(&after)["total"],101000);
    assert_eq!(view(&after)["budget"],40000);
    after.edit(&json!({"op":"delete","id":"a/a","today":"2024-03-05"})).unwrap();
    assert_eq!(view(&after)["total"],1000);
}
#[test]
fn batch_reject_wrong_scope_and_stale_proof() {
    let mut e=batch_engine(&legacy());
    let mut q=json!({"month":"2024-03","kind":"out","q":"饭","ids":["x"],"count":1,"inverse":false});
    batch_prepare(&mut e,&mut q);
    for (k,v) in [("filter",json!("b")),("month",json!("2024-02")),("kind",json!("in")),("q",json!("咖啡")),("q",json!("吃饭")),("literal",json!(true)),("ids",json!(["x","x"])),("ids",json!(["a/a"])),("count",json!(0)),("proof",json!("bad"))] {
        let mut wrong=q.clone();
        wrong[k]=v;
        assert!(e.exec(&wrong,&[]).is_err());
        assert!(e.staged.is_none());
    }
    change(e.live.as_mut().unwrap(),"x","20").unwrap();
    assert!(e.exec(&q,&[]).is_err());
    assert_eq!(view(e.live.as_ref().unwrap())["exp"],2000);
}
#[test]
fn batch_only_filtered_month() {
    let mut b=legacy();
    b.edit(&json!({"op":"row","id":"other","kind":"out","cat":"餐饮","a":"a","amount":"8","day":"2024-04-01","today":"2024-04-05"})).unwrap();
    let mut e=batch_engine(&b);
    let mut q=json!({"month":"2024-03","category":"餐饮","q":"-12.50","ids":[],"count":1,"inverse":true});
    batch_prepare(&mut e,&mut q);
    let after=Book::decode(&e.exec(&q,&[]).unwrap()).unwrap();
    assert_eq!(view(&after)["exp"],0);
    assert_eq!(view(&after)["rowCount"],1);
}

fn categorized(b: &mut Book,id:&str,kind:&str,cat:&str,note:&str) {
    b.edit(&json!({"op":"row","id":id,"kind":kind,"cat":cat,"a":"a","note":note,
        "amount":"8.50","day":"2024-03-01","today":"2024-03-01"})).unwrap();
}
fn find_rows(b:&Book,term:&str)->V {b.view(&json!({"month":"2024-03","q":term})).unwrap()}
#[test]
fn catalog_every_term_and_roundtrip() {
    let mut b=legacy();
    let mut entries=0;
    let mut aliases=0;
    for (i,line) in include_str!("categories.txt").lines().enumerate(){
        let mut parts=line.split_whitespace();
        let kind=parts.next().unwrap();
        let group=parts.next().unwrap();
        let sub=parts.next().unwrap();
        assert!(if kind=="out"{OUT.contains(&group)}else{IN.contains(&group)});
        let cat=if sub=="-"{group.to_owned()}else{entries+=1;format!("{group}·{sub}")};
        let id=format!("k{i}");
        categorized(&mut b,&id,kind,&cat,"");
        let row=b.rows().find(|(k,_,_)|*k==id).unwrap().2;
        for term in parts.skip(3) {
            aliases+=1;
            assert!(search::Query::new(term,false,false).hit(&b,row,"").is_some(),"{cat} {term}");
        }
    }
    assert_eq!(entries,397);
    assert_eq!(aliases,2022);
    let restored=Book::decode(&bytes(&b).unwrap()).unwrap();
    assert_eq!(view(&b),view(&restored));
    assert_eq!(view(&b)["categories"].as_array().unwrap().len(),12);
    assert_eq!(view(&merge(&b,&legacy())),view(&b));
}
#[test]
fn related_search_is_explainable() {
    let mut b=legacy();
    categorized(&mut b,"take","out","餐饮·外卖","");
    categorized(&mut b,"coffee","out","餐饮·饮品","早晨");
    categorized(&mut b,"legacy","out","餐饮","咖啡");
    categorized(&mut b,"job","in","兼职·配送","");
    categorized(&mut b,"car","out","交通·打车","DiDi");
    for (w,n) in [("吃饭",4),("微信 外卖",2),("吃飯",4),("外卖",2),("外賣",2),("点餐",2),("外卖骑手工资",1),
        ("滴滴",1),("打车",1),("ＤＩＤＩ",1),("微信　打车",1),("微信 外卖 8.50",1),
        ("支付宝 外卖",0),("－８．５０",4),("－１２．５０",1),("普通未知词",0)]{
        assert_eq!(find_rows(&b,w)["matches"],n,"{w}");
    }
    assert_eq!(find_rows(&b,"外卖")["related"],1);
    assert_eq!(b.view(&json!({"month":"2024-03","q":"外卖","literal":true})).unwrap()["matches"],1);
    assert_eq!(b.view(&json!({"month":"2024-03","category":"餐饮"})).unwrap()["matches"],4);
    assert_eq!(b.view(&json!({"month":"2024-03","category":"餐饮·外卖"})).unwrap()["matches"],1);
    assert_eq!(b.view(&json!({"month":"2024-03","kind":"in","q":"吃饭"})).unwrap()["matches"],0);
    b.hidden=true;
    assert_eq!(find_rows(&b,"吃饭 8.50")["matches"],0);
}
#[test]
fn association_delete_uses_visible_scope() {
    let mut b=legacy();
    categorized(&mut b,"d","out","餐饮·外卖","");
    categorized(&mut b,"e","out","餐饮·早餐","");
    let mut e=batch_engine(&b);
    let mut q=json!({"month":"2024-03","q":"外卖","ids":[],"count":2,"inverse":true});
    assert_eq!(batch_prepare(&mut e,&mut q)["related"],1);
    let after=Book::decode(&e.exec(&q,&[]).unwrap()).unwrap();
    assert_eq!(view(&after)["rowCount"],1);
    assert_eq!(view(&after)["rows"][0]["cat"],"餐饮·早餐");
}
#[test]
fn invalid_child_rejected() {
    for cat in ["餐饮·","餐饮·工资","交通·外卖","餐饮·外卖·早餐","不存在"] {
        assert!(!search::valid("out",cat));
    }
    assert!(!search::valid("in","其他·保险"));
    assert!(!search::valid("out","其他·补贴"));
}

#[test]
fn search_account_style_and_raw_mode() {
    let mut b=legacy();
    b.edit(&json!({"op":"account","id":"a","name":"主账户","amount":"1000","style":0,"today":"2024-03-01","day":"2024-02-29"})).unwrap();
    assert_eq!(find_rows(&b,"微信 外卖")["related"],1);
    assert_eq!(find_rows(&b,"支付宝 外卖")["matches"],0);
    assert_eq!(b.view(&json!({"month":"2024-03","q":"微信","literal":true})).unwrap()["matches"],0);
}

#[test]
fn passbook_account_type_search_and_sync_preview() {
    let original = legacy();
    let mut updated = original.clone();
    updated.edit(&json!({
        "op": "account", "id": "a", "name": "主账户", "amount": "1000", "style": 3,
        "today": "2024-03-01", "day": "2024-02-29"
    })).unwrap();

    let restored = Book::decode(&bytes(&updated).unwrap()).unwrap();
    assert_eq!(restored.lookup("a").unwrap().style, 3);
    assert_eq!(find_rows(&restored, "存折")["related"], 1);
    assert_eq!(find_rows(&restored, "银行卡")["matches"], 0);
    let report = preview(&original, &restored);
    assert!(report["changes"][0].as_str().unwrap().contains("主账户 · 存折"));
}

#[test]
fn major_purchases_filters_and_round_trip() {
    let mut b = legacy();
    for (id, cat) in [("h","居家·买房"), ("c","交通·买车"), ("p","居家·购房首付")] {
        categorized(&mut b,id,"out",cat,"");
    }
    let restored=Book::decode(&bytes(&b).unwrap()).unwrap();
    for (q,expected) in [("买房",2),("买车",1),("购车",1),("首付",1)] {
        assert_eq!(find_rows(&restored,q)["matches"],expected,"{q}");
    }
    assert_eq!(restored.view(&json!({"month":"2024-03","category":"居家"})).unwrap()["matches"],2);
    assert_eq!(restored.view(&json!({"month":"2024-03","category":"居家·买房"})).unwrap()["matches"],1);
    assert!(!search::valid("out",""));
    assert!(!search::valid("in","居家·买房"));
}

#[test]
fn picker_does_not_expand_batch_delete_scope() {
    let mut book = legacy();
    categorized(&mut book, "car", "out", "交通·购车首付", "");
    categorized(&mut book, "home", "out", "居家·购房首付", "");
    let mut engine = batch_engine(&book);
    let mut request = json!({
        "month":"2024-03", "all":true, "kind":"out", "category":"居家·购房首付",
        "filter":"a", "ids":[], "count":1, "inverse":true
    });
    batch_prepare(&mut engine,&mut request);
    let hits: V = serde_json::from_slice(&engine.exec(
        &json!({"op":"pickCategory","kind":"out","q":"首付"}), &[]).unwrap()).unwrap();
    assert!(hits["items"].as_array().unwrap().len() >= 2);
    assert!(engine.staged.is_none());
    let mut wrong = request.clone();
    wrong["category"] = json!("交通·购车首付");
    assert!(engine.exec(&wrong, &[]).is_err());
    let after = Book::decode(&engine.exec(&request, &[]).unwrap()).unwrap();
    assert_eq!(find_rows(&after,"首付")["matches"],1);
    assert_eq!(find_rows(&after,"首付")["rows"][0]["cat"],"交通·购车首付");
    assert_eq!(find_rows(&after,"购车首负")["matches"],0);
}

#[test]
fn picker_names_and_romanization_round_trip() {
    for item in &search::dictionary().picker {
        for term in [item.name, item.keys[0], item.keys[1]] {
            let result = picker::choices(&json!({"kind":item.kind,"q":term}));
            assert!(result["items"].as_array().unwrap().iter().any(|r|
                r[0]==item.group && r[2]==item.name), "{} {}",item.name,term);
        }
    }
}

#[test]
fn multi_detail_filter_sync_and_delete() {
    let mut b=legacy();
    let multi="餐饮·早餐、零食、饮品";
    categorized(&mut b,"triple","out",multi,"");
    categorized(&mut b,"other","out","餐饮·晚餐","");
    categorized(&mut b,"salary","in","工资·底薪、提成","");
    let restored=Book::decode(&bytes(&b).unwrap()).unwrap();
    let b=merge(&restored,&legacy());
    assert_eq!(view(&b)["exp"],2950);
    assert_eq!(view(&b)["inc"],850);
    for cat in ["餐饮·零食","餐饮·饮品、零食","餐饮·早餐、饮品、零食","餐饮·外卖、零食"] {
        let v=b.view(&json!({"month":"2024-03","category":cat})).unwrap();
        assert_eq!(v["matches"],1);
        assert_eq!(v["expense"],850);
        assert_eq!(v["rows"][0]["cat"],multi);
    }
    assert_eq!(find_rows(&b,"小卖部")["matches"],1);
    assert_eq!(find_rows(&b,"小卖部 早饭")["matches"],1);
    assert_eq!(find_rows(&b,"小卖部")["related"],1);
    assert_eq!(b.view(&json!({"month":"2024-03","q":"小卖部","literal":true})).unwrap()["matches"],0);
    let mut e=batch_engine(&b);
    let mut q=json!({"month":"2024-03","category":"餐饮·早餐、零食","ids":[],"count":1,"inverse":true});
    batch_prepare(&mut e,&mut q);
    let after=Book::decode(&e.exec(&q,&[]).unwrap()).unwrap();
    assert_eq!(view(&after)["exp"],2100);
    assert_eq!(view(&after)["rowCount"],3);
}
#[test]
fn multi_reject_malformed() {
    for c in ["餐饮·零食、零食","餐饮·早餐、午餐、晚餐、外卖","餐饮·零食、","餐饮·零食、打车","餐饮·、午餐","餐饮·早餐、、午餐"] {
        assert!(!search::valid("out",c));
    }
    assert_eq!(picker::choices(&json!({"kind":"out","q":"小卖部"}))["items"][0][2],"零食");
}
mod quarter;
mod associations;
mod funding;

mod digital;

mod library;
mod card_networks;
mod fx;

mod data54;

mod rc55_stress;
