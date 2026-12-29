// Deterministic, independent cent-based oracle. No network or user book required.
use super::*;

#[test]
fn dense_quarter() {
    let mut accounts = Vec::new();
    let mut balances = [0i64; 6];
    for (i, b) in balances.iter_mut().enumerate() {
        *b = (i as i64 - 2) * 117_401;
        accounts.push(json!({"id":format!("ac{i}"),"name": (["微信","支付宝","日常卡","信用卡","现金","备用卡"][i]),
            "base":*b,"start":"2024-01-01","style":i}));
    }
    let mut names = [vec![], vec![]];
    for line in include_str!("../categories.txt").lines() {
        let t: Vec<_> = line.split_whitespace().collect();
        if t[2] != "-" { names[usize::from(t[0]=="in")].push(format!("{}·{}", t[1], t[2])); }
    }
    let mut rows = vec![];
    let mut expected = vec![];
    let mut closing: i64 = balances.iter().sum();
    let mut idx = [0,0];
    let mut selected_ids = vec![];
    let mut chosen = [0i64;4];
    let mut global = [0i64;4];
    for (m, days) in [(1,31), (2,29), (3,31)] {
        for d in 1..=days {
            let date = format!("2024-{m:02}-{d:02}");
            let count = if date=="2024-02-29" {104} else {24};
            let mut sums = [0i64;4]; // expense, income, transfers, turnover of transfers
            for j in 0..count {
                let n = rows.len();
                let from = (n*5 + d + m)%6;
                let to = (from+1+n%5)%6;
                let t = match j%24 { 5|19 => 2, 0|3|6|9|12|15|18|21 => 1, _ => 0 };
                let value = match n%137 {0=>1, 1=>999_999_999_999, 2=>300_000_000,
                    3=>99, _=> 1+((n as i64*48271+173)%[1000,10000,100000,10000000][n%4])};
                let mut cat = if t==2 {"转账".to_owned()} else {
                    let list=&names[t]; let c=list[idx[t]%list.len()].clone(); idx[t]+=1;c
                };
                if t==0 && j==1 {cat = "餐饮·午餐、外卖、零食".into();}
                let id = format!("q{n}");
                let change = match t {0=>-value,1=>value,_=>0};
                balances[from]+=change;
                closing+=change;
                if t==2 {balances[from]-=value;balances[to]+=value;}
                let part = if t==2 {[0,0,1,value]} else if t==1 {[0,value,0,0]} else {[value,0,0,0]};
                for k in 0..4 {sums[k]+=part[k];global[k]+=part[k];}
                if n%7==0 {
                    for k in 0..4 {chosen[k]+=part[k];}
                    selected_ids.push(id.clone());
                }
                rows.push(json!({"id":id,"day":date,"kind":(["out","in","move"][t]),"cat":cat,
                    "a":format!("ac{from}"), "b":if t==2 {format!("ac{to}")} else {String::new()},
                    "value":value,"note":""}));
            }
            expected.push((date, count, sums, closing));
        }
    }
    let raw = bytes(&json!({"version":1,"accounts":accounts,"rows":rows,"hidden":false,"budgets":{}})).unwrap();
    let book = Book::decode(&raw).unwrap();
    let book = Book::decode(&bytes(&book).unwrap()).unwrap();
    let mut engine = batch_engine(&book);
    for month in ["2024-01","2024-02","2024-03"] {
        let v=book.view(&json!({"month":month,"daily":true})).unwrap();
        let mut total=[0i64;4];
        for (i,(date,count,sums,end)) in expected.iter().filter(|x|x.0.starts_with(month)).enumerate() {
            let day=&v["daily"][i];
            assert_eq!(day["expense"],sums[0]);assert_eq!(day["income"],sums[1]);
            assert_eq!(day["moves"],sums[2]);assert_eq!(day["transfer"],sums[3]);
            assert_eq!(day["net"],sums[1]-sums[0]);assert_eq!(day["count"],*count);
            assert_eq!(v["curve"][i],*end);
            let sub=book.view(&json!({"month":month,"onDay":date,"limit":40})).unwrap();
            assert_eq!(sub["matches"],*count);
            assert_eq!(sub["expense"],sums[0]);assert_eq!(sub["income"],sums[1]);
            assert!(sub["rows"].as_array().unwrap().iter().all(|r|r["day"]==*date));
            let mut q=json!({"month":month,"onDay":date,"ids":[],"inverse":true,"count":count});
            let preview=batch_prepare(&mut engine,&mut q);
            assert_eq!(&preview["totals"],day);
            for k in 0..4 {total[k]+=sums[k];}
        }
        assert_eq!(v["exp"],total[0]);assert_eq!(v["inc"],total[1]);
        assert_eq!(v["total"],closing);
        for (i,b) in balances.iter().enumerate(){
            assert_eq!(v["accounts"][i]["balance"],*b);
        }
        println!("{month} expense={} income={} moves={} transfer={} cents",total[0],total[1],total[2],total[3]);
    }
    for inverse in [false,true] {
        let count = if inverse {rows.len()-selected_ids.len()} else {selected_ids.len()};
        let mut q=json!({"month":"2024-01","all":true,"inverse":inverse,"count":count,"ids":selected_ids,"offset":80,"limit":40});
        q["op"]=json!("batchTotals");
        let totals: V=serde_json::from_slice(&engine.exec(&q,&[]).unwrap()).unwrap();
        q["byDay"]=json!(true);
        let grouped: V=serde_json::from_slice(&engine.exec(&q,&[]).unwrap()).unwrap();
        assert_eq!(grouped["totals"],totals);
        let days = grouped["days"].as_array().unwrap();
        assert_eq!(days.len(),91);
        assert_eq!(days[0][0],"2024-03-31");
        for field in ["income","expense","net","count","moves","transfer"] {
            let sum: i64 = days.iter().map(|v|v[1][field].as_i64().unwrap()).sum();
            assert_eq!(totals[field],sum);
        }
        assert!(engine.staged.is_none());
        let r=batch_prepare(&mut engine,&mut q);
        assert_eq!(r["totals"],totals);
        let fields=["expense","income","moves","transfer"];
        for k in 0..4 {
            assert_eq!(r["totals"][fields[k]],if inverse {global[k]-chosen[k]} else {chosen[k]});
        }
        assert_eq!(r["totals"]["count"],count);
    }
    for offset in [0,40,80] {
        let view=book.view(&json!({"month":"2024-02","offset":offset,"limit":40,"groups":true,"daily":true})).unwrap();
        assert_eq!(view["groups"]["2024-02-29"],view["daily"][28]);
    }
    let filtered=book.view(&json!({"month":"2024-02","onDay":"2024-02-29","groups":true,"kind":"out","category":"餐饮·外卖、零食"})).unwrap();
    assert_eq!(filtered["groups"]["2024-02-29"]["expense"],filtered["expense"]);
    assert_eq!(filtered["groups"]["2024-02-29"]["income"],0);
    let mut leap=json!({"month":"2024-02","onDay":"2024-02-29","inverse":true,"count":104,"ids":[]});
    batch_prepare(&mut engine,&mut leap);
    engine.exec(&leap,&[]).unwrap();
    engine.exec(&json!({"op":"commit"}),&[]).unwrap();
    let after=engine.live.unwrap();
    assert_eq!(after.rows().count(),rows.len()-104);
    assert_eq!(after.view(&json!({"month":"2024-02","onDay":"2024-02-29"})).unwrap()["matches"],0);
    assert_eq!(after.view(&json!({"month":"2024-03"})).unwrap()["matches"],744);
    assert_eq!(book.rows().count(),2264);
    println!("records={} income={} expense={} transfer={} closing={}",rows.len(),idx[1],idx[0],global[2],closing);
    // Optional emulator fixture, written only when explicitly requested by the developer.
    if let Some(path)=std::env::var_os("NEVERLEAK_QA_QUARTER") {
        std::fs::write(path,raw).unwrap();
    }
}

#[test]
fn daily_edges_and_scope() {
    let mut b=legacy();
    b.edit(&json!({"op":"row","kind":"move","cat":"转账","a":"a","b":"b","id":"z","amount":"10.00","day":"2024-03-02","today":"2024-03-02"})).unwrap();
    for (id,delta) in [("",0),("a",-1000),("b",1000)] {
        let mut q=json!({"month":"2024-03","onDay":"2024-03-02","filter":id,"ids":[],"inverse":true,"count":1});
        let mut e=batch_engine(&b);
        let r=batch_prepare(&mut e,&mut q);
        assert_eq!(r["totals"],json!({"income":0,"expense":0,"moves":1,"count":1,"net":0,"transfer":1000,"change":delta}));
        q["onDay"]=json!("");
        q["kind"]=json!("move");
        assert!(e.exec(&q,&[]).is_err());
    }
    for bad in ["2024-03-32","2024-02-29","2024-3-2"] {
        assert!(b.view(&json!({"month":"2024-03","onDay":bad})).is_err());
    }
    assert!(b.view(&json!({"month":"2024-03","onDay":"2024-03-02","all":true})).is_err());
    let v=b.view(&json!({"month":"2024-03","daily":true})).unwrap();
    assert_eq!(v["daily"][2]["count"],0);
    assert_eq!(v["daily"][0]["net"],-1250);
    assert_eq!(v["curve"][0],99750);
}

#[test]
fn daily_average_counts_elapsed_calendar_days_and_rounds_cents() {
    let b = legacy();
    let stats = |month: &str, today: &str| {
        b.view(&json!({"month":month,"today":today,"daily":true})).unwrap()
    };
    let march = stats("2024-03", "2024-03-03");
    assert_eq!(march["elapsedDays"], 3);
    assert_eq!(march["dailyAverage"], 417);
    assert_eq!(stats("2024-03", "2024-03-04")["dailyAverage"], 313);
    assert_eq!(stats("2024-03", "2024-04-01")["dailyAverage"], 40);
    let feb = stats("2024-02", "2024-03-03");
    assert_eq!(feb["elapsedDays"], 29);
    assert_eq!(feb["dailyAverage"], 0);
    assert!(stats("2024-03", "2024-02-29")["dailyAverage"].is_null());
}
