use super::*;

// Each negative is a plausible literal substring or an over-broad synonym.
#[test]
fn search_neighbours() {
    let mut b=legacy();
    let pairs=[
        ("动车","交通·打车、长途","交通·打车、买电动车"),
        ("音乐会","娱乐·音乐、演出","娱乐·音乐会员、视频会员"),
        ("班费","学习·学费、学杂费","工资·加班费、底薪"),
        ("续费","娱乐·订阅、视频会员","退款·手续费退回、订单退款"),
        ("咖啡","餐饮·早餐、咖啡","餐饮·饮品、奶茶"),
        ("瑞幸","餐饮·早餐、咖啡","餐饮·饮品、奶茶"),
        ("小卖部","餐饮·午餐、零食、外卖","餐饮·午餐、外卖"),
        ("甜品","餐饮·午餐、零食、甜品","餐饮·早餐、零食"),
        ("零食","餐饮·午餐、零食、甜品","餐饮"),
        ("咖啡 奶茶","餐饮·早餐、奶茶、咖啡","餐饮·早餐、饮品"),
        ("餐饮·零食","餐饮·早餐、零食","餐饮·午餐、咖啡"),
        ("餐饮·小卖部","餐饮·早餐、零食","餐饮·午餐、咖啡"),
        ("早餐、零食","餐饮·零食、咖啡、早餐","餐饮·早餐、咖啡"),
        ("小卖部，早饭","餐饮·早餐、零食","餐饮·午餐、零食"),
        ("餐饮·零食、早餐","餐饮·早餐、咖啡、零食","餐饮·零食、午餐"),
        ("外卖","餐饮·早餐、外卖","餐饮·午餐、零食"),
        ("交通","交通·公交、打车","工资·交通补贴、底薪"),
        ("利息","理财·分红、存款利息","理财·收益、分红"),
    ];
    let mut failures=vec![];
    for (w,yes,no) in pairs {
        for (cat,expected) in [(yes,true),(no,false)] {
            let kind=if cat.starts_with("工资") || cat.starts_with("退款") || cat.starts_with("理财") {"in"}else{"out"};
            categorized(&mut b,"probe",kind,cat,"");
            let row=b.rows().find(|(id,_,_)|*id=="probe").unwrap().2;
            if search::Query::new(w,false,false).hit(&b,row,"").is_some()!=expected {
                failures.push((w,cat,expected));
            }
        }
    }
    assert!(failures.is_empty(),"{failures:?}");
}

#[test]
fn direct_text_and_amount_are_preserved() {
    let mut b=legacy();
    categorized(&mut b,"m","out","交通·打车、买电动车","动车票代买");
    categorized(&mut b,"f","out","餐饮·午餐、外卖、咖啡","芝麻，汤圆");
    categorized(&mut b,"n","out","餐饮·早餐、咖啡","早餐、零食");
    for (w,n) in [("动车",1),("芝麻，汤圆",1),("早餐、零食",1),("微信 早饭 瑞幸",1),("咖啡 外卖",1)] {
        assert_eq!(find_rows(&b,w)["matches"],n,"{w}");
    }
    b.edit(&json!({"op":"row","id":"big","kind":"in","cat":"工资·底薪、提成","amount":"3000000","day":"2024-03-01","today":"2024-03-05","a":"a","note":""})).unwrap();
    assert_eq!(find_rows(&b,"+3,000,000.00")["matches"],1);
    assert_eq!(b.view(&json!({"month":"2024-03","q":"餐饮·咖啡","literal":true})).unwrap()["matches"],0);
    assert_eq!(find_rows(&b,"餐饮·咖啡")["matches"],2);
    assert_eq!(find_rows(&b,"餐饮·早餐、咖啡")["matches"],1);
    assert_eq!(find_rows(&b,"餐饮·提成")["matches"],0);
    assert_eq!(find_rows(&b,"小卖部，早饭")["matches"],0);
}

// Independent matrix derived only from literal dictionary columns, never
// calling the production index to determine what an association should mean.
#[test]
fn every_word_every_position() {
    let b = legacy();
    let mut groups: Map<(&str,&str),Vec<&str>> = Map::new();
    let mut rules: Map<&str,Set<(&str,&str,&str)>> = Map::new();
    for line in include_str!("../categories.txt").lines() {
        let f:Vec<_> = line.split_whitespace().collect();
        let (kind,g,c) = (f[0],f[1],f[2]);
        if c != "-" { groups.entry((kind,g)).or_default().push(c); }
        for w in f[6..].iter().copied().chain(std::iter::once(if c=="-" {g} else {c})) {
            rules.entry(w).or_default().insert((kind,g,c));
        }
    }
    let mut examples = Vec::new();
    for ((kind,group),children) in groups {
        for (i,child) in children.iter().enumerate() {
            let next = children[(i+1)%children.len()];
            let third = children[(i+2)%children.len()];
            for tags in [vec![*child,next],vec![next,*child],vec![*child,next,third],
                         vec![third,*child,next],vec![next,third,*child]] {
                let cat = format!("{}·{}",group,tags.join("、"));
                let row = Row { plan:None,fx:None,a:"b".into(),b:String::new(),kind:kind.into(),cat,value:1973,
                    day:"2024-03-03".into(),note:String::new() };
                assert!(search::valid(kind,&row.cat));
                for word in [format!("{group}·{child}"),format!("{group}·{next}、{child}")] {
                    assert!(search::Query::new(&word,false,false).hit(&b,&row,"").is_some(),"{word} {}",row.cat);
                }
                examples.push((kind,group,tags,row));
            }
        }
    }
    let mut checks=0;
    let mut mismatches=vec![];
    for (word,targets) in &rules {
        let q = search::Query::new(word,false,false);
        for (kind,group,tags,row) in &examples {
            let expected=targets.iter().any(|(k,g,c)| k==kind && g==group && (*c=="-" || tags.contains(c)));
            let actual=q.hit(&b,row,"").is_some();
            if expected!=actual && mismatches.len()<12 {
                mismatches.push((*word,row.cat.clone(),expected));
            }
            checks+=1;
        }
    }
    println!("vocabulary={} variants={} pair_checks={} qualified_checks={}",rules.len(),examples.len(),checks,examples.len()*2);
    assert!(mismatches.is_empty(),"{mismatches:?}");
}

#[test]
fn dense_search_scopes() {
    let patterns = [
        ("out","餐饮·早餐、零食、咖啡"),
        ("out","餐饮·午餐、外卖"),
        ("out","餐饮·零食、午餐、奶茶"),
        ("out","餐饮·早餐、饮品、奶茶"),
        ("out","交通·打车、买电动车"),
        ("out","交通·公交、长途、打车"),
        ("out","娱乐·音乐会员、视频会员"),
        ("out","娱乐·音乐、演出、电影"),
        ("out","学习·教材、学杂费"),
        ("in","工资·加班费、底薪、提成"),
        ("in","理财·收益、分红"),
        ("in","退款·手续费退回、订单退款"),
        ("out","餐饮·午餐、早餐、零食"),
        ("out","餐饮·零食、外卖"),
        ("out","餐饮·早餐、午餐、外卖"),
    ];
    let n=30000usize;
    let accounts=json!([{"id":"a","name":"账户甲","style":0,"base":5000,"start":"2024-01-01"},
                        {"id":"b","name":"账户乙","style":6,"base":0,"start":"2024-01-01"}]);
    let mut rows=Vec::new();
    for i in 0..n {
        let (kind,cat)=patterns[i%15];
        let d=i%91;
        let (m,d)=if d<31 {(1,d+1)}else if d<60 {(2,d-30)}else{(3,d-59)};
        rows.push(json!({"id":format!("s{i}"),"kind":kind,"cat":cat,"note":"","day":format!("2024-{m:02}-{d:02}"),
            "a":if i%2==0 {"a"}else{"b"},"b":"","value":i*101+1}));
    }
    let raw=bytes(&json!({"version":1,"accounts":accounts,"hidden":false,"rows":rows,"budgets":{}})).unwrap();
    if let Some(path)=std::env::var_os("NEVERLEAK_QA_SEARCH") {
        std::fs::write(path,bytes(&json!({"version":1,"accounts":accounts,"hidden":false,
            "rows":&rows[..3000],"budgets":{}})).unwrap()).unwrap();
    }
    let b=Book::decode(&raw).unwrap();
    let b=Book::decode(&bytes(&b).unwrap()).unwrap();
    let mut engine=batch_engine(&b);
    let cases:&[(&str,&[usize])]=&[
        ("小卖部",&[0,2,12,13]),("餐饮·零食",&[0,2,12,13]),
        ("小卖部 早饭",&[0,12]),("零食、早餐",&[0,12]),("小卖部，早饭",&[0,12]),
        ("餐饮·午餐、早餐、零食",&[12]),("早饭 小卖部 瑞幸",&[0]),
        ("瑞幸 奶茶",&[]),("买电动车",&[4]),("动车",&[5]),
        ("音乐会",&[7]),("班费",&[8]),("加班",&[9]),("手续费退回",&[11]),
        ("外卖",&[1,13,14]),("吃饭",&[0,1,2,3,12,13,14]),("续费",&[6]),
    ];
    for &(term,slots) in cases {
        let expected:Vec<_>=(0..n).filter(|i|slots.contains(&(i%15))).collect();
        let sum=|incoming:bool|expected.iter().filter(|&&i|(patterns[i%15].0=="in")==incoming)
            .map(|&i|i*101+1).sum::<usize>();
        let mut q=json!({"month":"2024-02","all":true,"q":term,"groups":true,"offset":80,"limit":40});
        let v=b.view(&q).unwrap();
        assert_eq!(v["matches"],expected.len(),"{term}");
        assert_eq!(v["income"],sum(true),"{term}");
        assert_eq!(v["expense"],sum(false),"{term}");
        if expected.is_empty() { continue; }
        q["op"]=json!("batchTotals");q["count"]=json!(expected.len());q["inverse"]=json!(true);q["ids"]=json!([]);
        let totals:V=serde_json::from_slice(&engine.exec(&q,&[]).unwrap()).unwrap();
        let preview=batch_prepare(&mut engine,&mut q);
        assert_eq!(totals,preview["totals"]);
        assert_eq!(totals["expense"],v["expense"]); assert_eq!(totals["income"],v["income"]);
        assert_eq!(totals["count"],v["matches"]);assert_eq!(preview["related"],v["related"]);
    }
    // Exact ID equality across 100 pages, then a real staged delete with exceptions.
    let mut ids=Set::new();
    let mut q=json!({"month":"2024-03","all":true,"q":"小卖部 早饭","limit":40});
    for i in 0..100 {
        q["offset"]=json!(40*i);
        let page=b.view(&q).unwrap();
        for row in page["rows"].as_array().unwrap() { assert!(ids.insert(s(row,"id").to_owned())); }
    }
    assert_eq!(ids,(0..n).filter(|i|matches!(i%15,0|12)).map(|i|format!("s{i}")).collect());
    q["inverse"]=json!(true);q["ids"]=json!(["s0","s12"]);q["count"]=json!(3998);
    batch_prepare(&mut engine,&mut q);
    let mut stale=q.clone();stale["q"]=json!("早饭 小卖部");
    assert!(engine.exec(&stale,&[]).is_err());
    let after=Book::decode(&engine.exec(&q,&[]).unwrap()).unwrap();
    assert_eq!(after.rows().count(),26002);
    for (key,_,_) in after.rows() { assert!(!ids.contains(key)||key=="s0"||key=="s12"); }
    assert_eq!(after.view(&q).unwrap()["matches"],2);
    let mut both=json!({"month":"2024-01","all":true,"q":"微信 小卖部","kind":"out","category":"餐饮·外卖、早餐"});
    assert_eq!(b.view(&both).unwrap()["matches"],3000);
    both["literal"]=json!(true);
    assert_eq!(b.view(&both).unwrap()["matches"],0);
    println!("stress rows={n} dual={} triple={} queries={} pages=100",patterns.iter().filter(|p|p.1.matches('、').count()==1).count()*2000,patterns.iter().filter(|p|p.1.matches('、').count()==2).count()*2000,cases.len());
}

#[test]
fn picker_exact_words_outrank_fuzzy_suggestions() {
    let mut vocabulary:Map<(&str,&str),Set<(&str,&str)>>=Map::new();
    for line in include_str!("../categories.txt").lines() {
        let t:Vec<_>=line.split_whitespace().collect();
        let name=if t[2]=="-"{t[1]}else{t[2]};
        for w in t[6..].iter().copied().chain(std::iter::once(name)) {
            vocabulary.entry((t[0],w)).or_default().insert((t[1],name));
        }
    }
    for (&(kind,w),expected) in &vocabulary {
        let result=picker::choices(&json!({"kind":kind,"q":w}));
        let first=&result["items"][0];
        let pair=(first[0].as_str().unwrap(),first[2].as_str().unwrap());
        assert!(expected.contains(&pair),"{} {} {:?}",kind,w,pair);
    }
    println!("picker word-direction checks: {}",vocabulary.len());
}

#[test]
fn selected_vs_free_text_and_duplicate_filters() {
    let mut b=legacy();
    categorized(&mut b,"positive","out","餐饮·午餐、零食、早餐","");
    categorized(&mut b,"negative","out","餐饮·早餐、午餐、咖啡","");
    categorized(&mut b,"literal","in","退款·订单退款、手续费退回","小卖部退款");
    for (q,ids) in [("小卖部",vec!["positive","literal"]),
                    ("小卖部 早饭",vec!["positive"]),
                    ("早饭 小卖部",vec!["positive"]),
                    ("小卖部 小卖部",vec!["positive","literal"]),
                    ("小卖部 早饭 午饭",vec!["positive"]),
                    ("早饭 早饭",vec!["positive","negative"])] {
        let r=find_rows(&b,q);
        assert_eq!(r["matches"],ids.len());
        for row in r["rows"].as_array().unwrap() { assert!(ids.contains(&s(row,"id"))); }
    }
    let q=json!({"month":"2024-03","q":"小卖部","kind":"out","category":"餐饮·早餐、午餐、零食"});
    let v=b.view(&q).unwrap();
    assert_eq!(v["matches"],1);assert_eq!(v["expense"],850);
    assert_eq!(v["rows"][0]["id"],"positive");
    let raw=b.view(&json!({"month":"2024-03","q":"小卖部","literal":true})).unwrap();
    assert_eq!(raw["matches"],1);
    assert_eq!(raw["rows"][0]["id"],"literal");
    assert_eq!(raw["related"],0);
}
