use super::*;
fn set(b: &mut Book, id: &str, name: &str, hidden: bool) -> Res<()> {
    b.edit(
        &json!({"op":"category","kind":"out","today":"2024-03-05","id":id,
 "item":{"name":name,"alias":"星球 pet","hidden":hidden,"rank":0,"icon":"健康","color":0}}),
    )
}
#[test]
fn library_preserves_history() {
    let mut b = legacy();
    let old = b.entries["r/x"].rev.clone();
    set(&mut b, "餐饮", "吃饭", true).unwrap();
    assert_eq!(old, b.entries["r/x"].rev);
    assert_eq!(view(&b)["library"]["out"]["餐饮"]["name"], "吃饭");
    assert_eq!(view(&b)["exp"], 1250);
    assert!(set(&mut b.clone(), "@dup", "交通", false).is_err());
    assert!(set(&mut b.clone(), "@bad·@a", "坏", false).is_err());
    assert!(set(&mut b.clone(), "@bad", "分·隔", false).is_err());
    let mut other = legacy();
    set(&mut other, "餐饮", "饮食", false).unwrap();
    assert_eq!(preview(&b, &other)["conflicts"][0]["type"], "分类冲突");
}
#[test]
fn library_alias_merge() {
    let mut b = legacy();
    for (key, label) in [("@p", "宠物"), ("@p·@a", "猫粮"), ("@p·@b", "狗粮")] {
        set(&mut b, key, label, false).unwrap();
    }
    b.edit(&json!({"op":"row","id":"y","kind":"out","cat":"@p·@a、@b","amount":"2.01","day":"2024-03-01","today":"2024-03-05","a":"a"})).unwrap();
    let mut b = merge(&legacy(), &Book::decode(&bytes(&b).unwrap()).unwrap());
    for (word, literal, n) in [
        ("宠物", true, 1),
        ("星球", true, 0),
        ("星球", false, 1),
        ("狗粮", true, 1),
    ] {
        assert_eq!(
            b.view(&json!({"month":"2024-03","q":word,"literal":literal}))
                .unwrap()["matches"],
            n
        );
    }
    let mut engine = Engine {
        live: Some(b.clone()),
        ..Default::default()
    };
    let mut q =
        json!({"op":"categoryPreview","kind":"out","id":"@p·@a","to":"@p·@b","today":"2024-03-05"});
    let report: V = serde_json::from_slice(&engine.exec(&q, &[]).unwrap()).unwrap();
    assert_eq!(report["amount"], 201);
    q["op"] = json!("categoryMerge");
    assert!(b.clone().edit(&q).is_err());
    q["proof"] = report["proof"].clone();
    b.edit(&q).unwrap();
    assert_eq!(b.rows().find(|r| r.0 == "y").unwrap().2.cat, "@p·@b");
    assert_eq!(view(&b)["exp"], 1451);
}

#[test]
fn library_root_migration_and_order() {
    let mut b = legacy();
    set(&mut b, "@r", "外出", false).unwrap();
    b.edit(&json!({"today":"2024-03-05","op":"categoryOrder","kind":"out","ids":["@r","餐饮"]}))
        .unwrap();
    assert_eq!(view(&b)["library"]["out"]["@r"]["rank"], 1);
    b.edit(&json!({"op":"row","id":"y","kind":"out","cat":"餐饮·早餐、午餐","amount":"2.01","day":"2024-03-01","today":"2024-03-05","a":"a"})).unwrap();
    let mut q =
        json!({"op":"categoryMerge","kind":"out","id":"餐饮","to":"@r","today":"2024-03-05"});
    q["proof"] = b.impact(&q).unwrap()["proof"].clone();
    b.edit(&q).unwrap();
    assert_eq!(view(&b)["exp"], 1451);
    assert_eq!(
        b.display("out", &b.rows().find(|r| r.0 == "y").unwrap().2.cat),
        "外出·早餐、午餐"
    );
    assert_eq!(
        b.pick(&json!({"kind":"out","group":"餐饮"}))["items"],
        json!([])
    );
    assert_eq!(
        b.pick(&json!({"kind":"out","group":"@r"}))["items"]
            .as_array()
            .unwrap()
            .len(),
        3
    );
    assert_eq!(
        b.pick(&json!({"kind":"out","q":"星球"}))["items"][0][0],
        "@r"
    );
    assert!(Book::decode(&bytes(&b).unwrap()).is_ok());
}

#[test]
fn library_duplicate_devices_and_remove() {
    let mut a = legacy();
    let mut b = legacy();
    set(&mut a, "@x", "自建", false).unwrap();
    set(&mut b, "@y", "自建", false).unwrap();
    let report = preview(&a, &b);
    assert_eq!(report["conflicts"][0]["type"], "分类同名");
    let q = json!({"choices":{report["conflicts"][0]["key"].as_str().unwrap():false}});
    let mut result = a.reconcile(&b, &q, false).unwrap().0;
    assert_eq!(result.display("out", "@x"), "自建");
    assert_eq!(result.display("out", "@y"), "自建 (2)");
    let mut del = json!({"op":"categoryDelete","kind":"out","id":"@y","today":"2024-03-05"});
    result.edit(&del).unwrap();
    assert!(!result.valid_cat("out", "@y"));
    del["id"] = json!("餐饮");
    assert!(result.edit(&del).is_err());
    set(&mut result, "@x·@z", "分类", false).unwrap();
    del["id"] = json!("@x");
    assert!(result.edit(&del).is_err());
}
#[test]
fn library_four_meals() {
    let mut b = legacy();
    set(&mut b, "餐饮·@snail", "螺蛳粉", false).unwrap();
    b.edit(
        &json!({"op":"category","kind":"out","today":"2024-03-05","id":"餐饮·@snail",
 "item":{"name":"螺蛳粉","alias":"好欢螺","hidden":false,"rank":0,"icon":"","color":0}}),
    )
    .unwrap();
    for (id, cat, value) in [
        ("x", "餐饮", "20"),
        ("b1", "餐饮·早餐", "8"),
        ("c1", "餐饮·咖啡", "15"),
        ("d1", "餐饮·@snail", "18"),
    ] {
        b.edit(&json!({"op":"row","kind":"out","today":"2024-03-05","day":"2024-03-01","a":"a","id":id,"cat":cat,"amount":value})).unwrap();
    }
    for (word, literal, n, amount) in [
        ("", false, 4, 6100),
        ("早餐", false, 1, 800),
        ("好欢螺", false, 1, 1800),
        ("好欢螺", true, 0, 0),
    ] {
        let v=b.view(&json!({"month":"2024-03","category":"餐饮","kind":"out","q":word,"literal":literal})).unwrap();
        assert_eq!(v["matches"], n);
        assert_eq!(v["expense"], amount);
    }
    assert!(b
        .edit(&json!({"op":"categoryDelete","kind":"out","id":"餐饮·@snail","today":"2024-03-05"}))
        .is_err());
}

#[test]
fn alpha50_localized_search_and_preview_never_rewrite_records(){
    let mut b=legacy();
    b.edit(&json!({"op":"row","id":"fifty","kind":"out","cat":"餐饮·早餐、午餐","amount":"1.50","day":"2024-03-01","today":"2024-03-05","a":"a","note":"餐饮 original"})).unwrap();
    assert_eq!(b.label_en("out","餐饮·早餐、午餐"),"Dining · Breakfast, Lunch");
    let bytes_before=bytes(&b).unwrap();
    for (q,n) in [("Breakfast",1),("BREAKFAST",1),("unmatched_class",0)] {
        assert_eq!(b.view(&json!({"month":"2024-03","q":q})) .unwrap()["matches"],n);
    }
    assert_eq!(b.view(&json!({"month":"2024-03","q":"Breakfast","literal":true})).unwrap()["matches"],0);
    let old=legacy();
    let (zh,raw)=old.reconcile(&b,&json!({}),true).unwrap();
    let (en,tr)=old.reconcile(&b,&json!({"displayLang":"en"}),true).unwrap();
    assert_eq!(bytes(&zh).unwrap(),bytes(&en).unwrap());
    assert!(tr["changes"][0].as_str().unwrap().contains("Added: "));
    assert!(tr["changes"][0].as_str().unwrap().contains("Breakfast, Lunch"));
    assert!(tr["changes"][0].as_str().unwrap().contains("餐饮 original"));
    assert_eq!(raw["added"],tr["added"]);assert_eq!(bytes_before,bytes(&b).unwrap());
    set(&mut b,"@custom","早餐",false).unwrap();assert_eq!(b.label_en("out","@custom"),"早餐");
    set(&mut b,"餐饮","我的餐饮",false).unwrap();assert_eq!(b.label_en("out","餐饮·早餐"),"我的餐饮 · Breakfast");
}
