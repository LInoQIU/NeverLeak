use super::*;

// Compare membership against independent complete views, including rows outside the first displayed page.
fn ids(v: &V) -> Set<String> {
    v["rows"].as_array().unwrap().iter().map(|row| s(row,"id").to_owned()).collect()
}
#[test]
fn match_toggle_uses_real_differences_not_association_count() {
    let b = legacy();
    let mut q=json!({"month":"2024-03","q":"微信 饭","compareLiteral":true});
    let v=b.view(&q).unwrap();
    assert_eq!(v["related"],0); assert_eq!(v["matches"],1); assert_eq!(v["literalDiff"],true);
    q["literal"]=json!(true); let lit=b.view(&q).unwrap();
    assert_eq!(lit["matches"],0); assert!(lit.get("literalDiff").is_none());
    q["literal"]=json!(false); q["offset"]=json!(100); q["limit"]=json!(0);
    let p=b.view(&q).unwrap(); assert!(p["rows"].as_array().unwrap().is_empty()); assert_eq!(p["literalDiff"],true);
    q["filter"]=json!("b"); assert_eq!(b.view(&q).unwrap()["literalDiff"],false);
    q["filter"]=json!("");q["month"]=json!("2024-04"); assert_eq!(b.view(&q).unwrap()["literalDiff"],false);
}
#[test]
fn exact_toggle_oracle_results_privacy_filters_and_no_write() {
    let mut b=legacy();
    categorized(&mut b,"brk","out","餐饮·早餐","north");
    categorized(&mut b,"cup","out","餐饮·饮品","lunch");
    categorized(&mut b,"third","out","交通·打车","rapid");
    categorized(&mut b,"inline","in","工资","微信 饭");
    for hide in [false,true] {
        b.hidden=hide;let before=bytes(&b).unwrap();
        for word in ["饭","unknown entry","微信 饭","微信 12.50","外卖","Breakfast","早点","API","cash","转账手续费","xx","north","  ",""] {
            for filter in ["","a","b"] {
                let mut q=json!({"month":"2024-03","q":word,"filter":filter,"limit":100});
                let original=b.view(&q).unwrap();q["literal"]=json!(true);
                let literal=b.view(&q).unwrap();q["literal"]=json!(false);q["compareLiteral"]=json!(true);
                let mut result=b.view(&q).unwrap();
                if word.trim().is_empty() {
                    assert!(result.get("literalDiff").is_none());
                } else {
                    let diff=ids(&original)!=ids(&literal);
                    assert_eq!(result.as_object_mut().unwrap().remove("literalDiff"),Some(json!(diff)),"{word} {filter} {hide}");
                }
                assert_eq!(result,original);
            }
        }
        let amt=b.view(&json!({"month":"2024-03","q":"微信 12.50","compareLiteral":true})).unwrap();
        assert_eq!(amt["literalDiff"],json!(!hide));
        assert_eq!(before,bytes(&b).unwrap());
    }
}

#[test]
#[ignore = "Explicit synthetic release-mode timing, not a correctness gate"]
fn profile_compare_on_large_ledger() {
    use std::time::Instant;
    let rows:Vec<V>=(0..12000).map(|i| json!({
        "id":format!("t{i}"),"day":"2024-03-01","kind":"out","a":"a","b":"",
        "cat":if i%7==0{"餐饮·早餐"}else{"交通"},"note":format!("qa note {}",i%73),"value":135
    })).collect();
    let data=json!({"version":1,"hidden":false,
        "accounts":[{"id":"a","start":"2024-03-01","name":"QA wallet","base":0,"style":2}],
        "rows":rows,"budgets":{}});
    let b=Book::decode(&bytes(&data).unwrap()).unwrap();let before=bytes(&b).unwrap();
    for query in ["note","missingxyz","Breakfast","wallet qa",""] {
        let mut times=[Vec::new(),Vec::new()];
        let mut q=json!({"month":"2024-03","q":query,"groups":true,"limit":40});
        for round in 0..7 {
            for idx in [round%2,1-round%2] {
                q["compareLiteral"]=json!(idx!=0);
                let start=Instant::now();
                std::hint::black_box(b.view(&q).unwrap());
                if round>0 {times[idx].push(start.elapsed().as_micros());}
            }
        }
        for samples in &mut times {samples.sort_unstable();}
        eprintln!("ui54-search 12000 rows, q={query:?}: baseline={}us, toggle={}us median",
                  times[0][3],times[1][3]);
    }
    assert_eq!(before,bytes(&b).unwrap());
}
