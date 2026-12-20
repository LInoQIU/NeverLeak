use super::*;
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
