use super::*;

fn transfer(b:&mut Book,id:&str,note:&str,from:&str,to:&str) {
    b.edit(&json!({"op":"row","id":id,"a":from,"b":to,"kind":"move","cat":"转账",
        "amount":"50","day":"2024-03-01","today":"2024-03-05","note":note})).unwrap()
}

fn fixture() -> Book {
    let mut b=legacy();
    b.edit(&json!({"op":"delete","id":"r/x","today":"2024-03-05"})).unwrap();
    b.edit(&json!({"op":"account","id":"b","day":"2024-03-01","today":"2024-03-05",
        "style":4,"name":"测试饭卡","amount":"10"})).unwrap();
    for (i,cat) in ["餐饮·午餐、食堂","餐饮·晚餐、食堂","餐饮·零食、饮品","餐饮·甜品、零食、饮品"].iter().enumerate() {
        b.edit(&json!({"op":"row","id":format!("meal{i}"),"a":"b","b":"","kind":"out",
            "cat":cat,"note":"","amount":"6.70","day":"2024-03-02","today":"2024-03-05"})).unwrap();
    }
    transfer(&mut b,"credit","饭卡充值","a","b");
    b
}

#[test]
fn card_credit_does_not_include_meals() {
    let b=fixture();
    for term in ["饭卡充值","餐卡充值","充值饭卡","饭堂充值","饭卡 充值","充值 饭卡","饭卡充钱","饭卡　充值","微信 饭卡充值 50"] {
        let v=find_rows(&b,term);
        assert_eq!(v["matches"],1,"{term}");
        assert_eq!(v["rows"][0]["id"],"credit");
        assert_eq!(v["expense"],0); assert_eq!(v["income"],0);assert_eq!(v["net"],0);
    }
    for (q,count) in [("食堂",2),("饭卡",5),("小卖部",2),("甜品 零食 饮品",1),("午餐 食堂",1),
        ("午餐 充值",0),("公交卡充值",0),("水表充值",0)] {
        assert_eq!(find_rows(&b,q)["matches"],count,"{q}");
    }
    for (filter,net) in [("a",-5000),("b",5000)] {
        let v=b.view(&json!({"month":"2024-03","filter":filter,"q":"饭卡充值"})).unwrap();
        assert_eq!(v["matches"],1);assert_eq!(v["net"],net);
    }
    let v=b.view(&json!({"month":"2024-03","kind":"out","q":"饭卡充值"})).unwrap();
    assert_eq!(v["matches"],0);
}

#[test]
fn reversal_and_destination_evidence() {
    let mut b=fixture();
    transfer(&mut b,"implicit","充值","a","b");
    transfer(&mut b,"blank","","a","b");
    transfer(&mut b,"reverse","充值","b","a");
    transfer(&mut b,"mismatch","公交卡充值","a","b");
    transfer(&mut b,"return","饭卡充值退款","b","a");
    transfer(&mut b,"cancel","饭卡充值失败","a","b");
    categorized(&mut b,"refund","in","退款·订单退款","饭卡充值退款");
    let v=find_rows(&b,"饭卡充值");
    assert_eq!(v["matches"],2);assert_eq!(v["related"],1);
    let ids:Set<_>=v["rows"].as_array().unwrap().iter().map(|x|s(x,"id")).collect();
    assert_eq!(ids,Set::from(["credit","implicit"]));
    let literal=b.view(&json!({"month":"2024-03","q":"饭卡充值","literal":true})).unwrap();
    assert_eq!(literal["matches"],4);
    assert_eq!(find_rows(&b,"公交卡充值")["matches"],1);
}

#[test]
fn service_credits_require_action() {
    for (term,cat,note) in [
        ("公交卡充值","交通·公交、交通卡","公交卡充值"),("地铁卡充值","交通·地铁、交通卡","地铁充值"),
        ("加油卡充值","交通·加油","油卡充值"),("游戏充值","娱乐·游戏、软件订阅","游戏首充"),
        ("手游充值","娱乐·游戏","手游充值"),("话费充值","居家·手机话费","充话费"),
        ("手机充值","居家·手机话费","充值"),("电费充值","居家·电费","电表充值"),
        ("燃气充值","居家·燃气费","燃气充值"),("水表充值","居家·水费","水费充值")
    ] {
        let mut b=fixture();
        categorized(&mut b,"plain","out",cat,"普通消费");
        categorized(&mut b,"positive","out",cat,note);
        categorized(&mut b,"cable","out","购物·数码配件","充电器和充电宝");
        let v=find_rows(&b,term);
        assert_eq!(v["matches"],1,"{term}");assert_eq!(v["rows"][0]["id"],"positive");
        assert_eq!(v["expense"],850);
    }
}

#[test]
fn only_target_rows_in_selection_and_delete() {
    let b=fixture();
    let mut engine=batch_engine(&b);
    let mut q=json!({"op":"batchTotals","q":"饭卡充值","month":"2024-03","ids":[],"inverse":true,"count":1,"byDay":true});
    let result:V=serde_json::from_slice(&engine.exec(&q,&[]).unwrap()).unwrap();
    assert_eq!(result["totals"]["expense"],0);assert_eq!(result["totals"]["transfer"],5000);
    assert_eq!(result["days"].as_array().unwrap().len(),1);
    let preview=batch_prepare(&mut engine,&mut q);
    assert_eq!(preview["moves"],1);assert_eq!(preview["totals"],result["totals"]);
    let dropped=Book::decode(&engine.exec(&q,&[]).unwrap()).unwrap();
    assert_eq!(dropped.rows().count(),4);assert_eq!(view(&dropped)["exp"],2680);
    assert_eq!(view(&dropped)["total"],view(&b)["total"]);
    assert_eq!(find_rows(&dropped,"饭卡充值")["matches"],0);
    assert_eq!(find_rows(&dropped,"食堂")["matches"],2);
}

#[test]
fn load_target_not_payment_method() {
    let mut b=fixture();
    transfer(&mut b,"pay1","用饭卡给公交卡充值","b","a");
    transfer(&mut b,"pay2","用饭卡充话费","b","a");
    transfer(&mut b,"pay3","用公交卡余额给饭卡储值","a","b");
    for (i,n) in ["没有给饭卡充值","饭卡充值已退","饭卡还没充值","准备给饭卡充值"].iter().enumerate(){
        transfer(&mut b,&format!("cancel{i}"),n,"a","b");
    }
    for (q,expected) in [("餐卡充值",vec!["credit","pay3"]),("公交卡充值",vec!["pay1"]),("话费充值",vec!["pay2"])] {
        let v=find_rows(&b,q);
        let ids:Set<_>=v["rows"].as_array().unwrap().iter().map(|x|s(x,"id")).collect();
        assert_eq!(ids,expected.into_iter().collect(),"{q}");
    }
}

#[test]
fn dense_card_search_selection_by_day() {
    let mut b=fixture();
    for n in 0..128 {
        let mut tx=json!({"op":"row","id":format!("move{n}"),"a":"a","b":"b","kind":"move","cat":"转账",
            "amount":"12.05","day":format!("2024-03-{:02}",n%28+1),"today":"2024-03-31","note":if n%2==0{"餐卡储值"}else{"充值"}});
        b.edit(&tx).unwrap();
        tx["id"]=json!(format!("spend{n}"));
        tx["kind"]=json!("out");tx["cat"]=json!("餐饮·午餐、食堂、饮品");
        tx["a"]=json!("b");tx["b"]=json!("");tx["note"]=json!("午间套餐");
        b.edit(&tx).unwrap();
    }
    let mut engine=batch_engine(&b);
    let mut q=json!({"op":"batchTotals","q":"饭卡充值","month":"2024-03","ids":["credit"],"inverse":true,
        "count":128,"byDay":true});
    let result:V=serde_json::from_slice(&engine.exec(&q,&[]).unwrap()).unwrap();
    assert_eq!(result["totals"]["expense"],0);
    assert_eq!(result["totals"]["transfer"],128*1205);
    assert_eq!(result["days"].as_array().unwrap().len(),28);
    let preview=batch_prepare(&mut engine,&mut q);
    assert_eq!(preview["moves"],128);assert_eq!(preview["totals"],result["totals"]);
    let dropped=Book::decode(&engine.exec(&q,&[]).unwrap()).unwrap();
    assert_eq!(dropped.rows().count(),133);assert_eq!(find_rows(&dropped,"食堂")["matches"],130);
    assert_eq!(find_rows(&dropped,"饭卡充值")["matches"],1);
}
