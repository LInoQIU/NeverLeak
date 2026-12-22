use super::*;

#[test]
fn digital_tags_and_legacy() {
    let mut b=legacy();
    categorized(&mut b,"old","out","娱乐·软件订阅","旧应用");
    categorized(&mut b,"sub","out","数字服务·软件订阅","办公订阅");
    categorized(&mut b,"ai","out","数字服务·AI服务、软件订阅","月付");
    categorized(&mut b,"campus","out","校园·宿舍用电、宿舍用水","宿舍");
    let b=Book::decode(&bytes(&b).unwrap()).unwrap();
    for (q,n) in [("软件订阅",3),("ChatGPT",1),("ＡＩ 服务",1),("数字服务·AI服务",1),
        ("数字服务·软件订阅",2),("AI服务 软件订阅",1),("娱乐·软件订阅",1),("宿舍电费",1)] {
        let v=find_rows(&b,q);
        assert_eq!(v["matches"],n,"{q}");assert_eq!(v["expense"],850*n);
    }
    assert!(!search::valid("out","数字服务·软件订阅、食堂"));
    assert!(search::valid("out","数字服务·模型接口、AI服务、云服务器"));
    assert!(!search::valid("out","数字服务·模型接口、AI服务、云服务器、软件订阅"));
    assert_eq!(view(&b),view(&merge(&b,&legacy())));
}
#[test]
fn future_budget_without_future_postings() {
    let mut b=legacy();
    b.edit(&json!({"op":"budget","id":"2099-12","today":"2026-12-22","amount":"100"})).unwrap();
    let v=b.view(&json!({"month":"2099-12"})).unwrap();
    assert_eq!(v["budget"],10000);assert_eq!(v["matches"],0);assert_eq!(v["total"],view(&b)["total"]);
    assert!(b.edit(&json!({"op":"row","kind":"out","id":"f","day":"2099-12-31","today":"2026-12-22","a":"a","amount":"10","cat":"餐饮"})).is_err());
}

#[test]
fn entire_month_picker_range() {
    let b=legacy();
    let total=view(&b)["total"].clone();
    for y in 1900..=2099 {
        for m in 1..=12 {
            let month=format!("{y:04}-{m:02}");
            let v=b.view(&json!({"month":month,"daily":true})).unwrap();
            assert_eq!(v["total"],total,"{month}");
            let n=match m { 4|6|9|11=>30,2 if y%4==0 && (y%100!=0 || y%400==0)=>29,2=>28,_=>31 };
            assert!(valid_date(&format!("{month}-{n:02}")));
            assert!(!valid_date(&format!("{month}-{:02}",n+1)));
            assert_eq!(v["curve"][n-1],if month.as_str()<"2024-02"{0}else if month=="2024-02"{100000}else{99750},"{month}");
            assert_eq!(v["daily"][n-1]["count"],0);
            assert_eq!(v["matches"],if month=="2024-03"{1}else{0});
        }
    }
}

#[test]
fn aliases_do_not_match_english_fragments() {
    let mut b=legacy();
    categorized(&mut b,"msg","out","其他·服务费","email capital");
    categorized(&mut b,"model","out","数字服务·AI服务、模型接口","模型用量");
    for q in ["ai","api","数字服务·AI 服务、模型接口","AI 服务 api","GPT"] {
        let v=find_rows(&b,q);
        assert_eq!(v["matches"],1,"{q}");assert_eq!(v["rows"][0]["id"],"model");
    }
    assert_eq!(find_rows(&b,"chatgpt")["expense"],850);
    let t=b.view(&json!({"month":"2024-03","q":"GPT","literal":true})).unwrap();
    assert_eq!(t["matches"],0);
}
