use super::*;
fn cmd(style:u8)->V{json!({"op":"account","id":"a","name":"微信 · 零钱","day":"2024-02-29","today":"2024-03-05","amount":"1000.00","style":style})}

#[test]
fn old_books_keep_version_bytes_and_history_until_opt_in(){
    let mut b=legacy();let before=bytes(&b).unwrap();let rev=b.entries["a/a"].rev.clone();
    assert_eq!(b.version,2);assert!(b.lookup("a").unwrap().networks.is_empty());
    assert!(!std::str::from_utf8(&before).unwrap().contains("networks"));
    b.edit(&cmd(0)).unwrap();assert_eq!(b.entries["a/a"].rev,rev);assert_eq!(bytes(&b).unwrap(),before);
    b.edit(&cmd(1)).unwrap();assert_eq!(b.version,2);
    let mut q=cmd(1);q["networks"]=json!(["visa","unionpay"]);b.edit(&q).unwrap();
    assert_eq!(b.version,3);assert_eq!(b.lookup("a").unwrap().networks,["unionpay","visa"]);
    let v=view(&b);assert_eq!(v["total"],99750);assert_eq!(v["exp"],1250);assert_eq!(v["rowCount"],1);assert_eq!(v["budget"],40000);
    let import=Book::decode(&bytes(&b).unwrap()).unwrap();assert_eq!(bytes(&b).unwrap(),bytes(&import).unwrap());
    let prior=b.entries["a/a"].rev.clone();q["networks"]=json!(["unionpay","visa"]);b.edit(&q).unwrap();
    assert_eq!(b.entries["a/a"].rev,prior);
    let mut omitted=cmd(7);omitted["name"]=json!("Changed name");b.edit(&omitted).unwrap();assert_eq!(b.lookup("a").unwrap().networks,["unionpay","visa"]);
    b.edit(&cmd(2)).unwrap();assert!(b.lookup("a").unwrap().networks.is_empty());assert_eq!(b.version,3);
    assert!(b.entries["a/a"].past.contains(&prior));assert_eq!(view(&b)["total"],99750);
    assert!(Book::decode(&bytes(&b).unwrap()).is_ok());
}
#[test]
fn reject_invalid_networks_before_any_live_change(){
    let original=legacy();let base=bytes(&original).unwrap();
    for (style,n) in [(1,json!(["visa","visa"])),(7,json!(["visa","unionpay","jcb"])),(3,json!(["visa"])),
        (1,json!(["made-up"])),(7,json!("visa")),(1,json!(null)),(7,json!([123]))]{
        let mut e=Engine{live:Some(original.clone()),..Default::default()};let mut q=cmd(style);q["networks"]=n;
        assert!(e.exec(&q,&[]).is_err());assert_eq!(bytes(e.live.as_ref().unwrap()).unwrap(),base);assert!(e.staged.is_none());
    }
    let mut b=original;let mut q=cmd(7);q["networks"]=json!(["jcb"]);b.edit(&q).unwrap();
    b.version=2;assert!(Book::decode(&bytes(&b).unwrap()).is_err());
}
#[test]
fn network_conflict_preview_apply_and_older_restore_do_not_drop_data(){
    let mut a=legacy();a.edit(&cmd(1)).unwrap();let old=a.clone();let mut b=a.clone();
    let mut q=cmd(1);q["networks"]=json!(["amex"]);a.edit(&q).unwrap();
    q["networks"]=json!(["mastercard"]);b.edit(&q).unwrap();
    let zh=a.reconcile(&b,&json!({}),true).unwrap().1;
    let en=a.reconcile(&b,&json!({"displayLang":"en"}),true).unwrap().1;
    assert!(zh["conflicts"][0]["mine"].as_str().unwrap().contains("美国运通"));
    assert!(en["conflicts"][0]["theirs"].as_str().unwrap().contains("Mastercard"));
    assert!(a.reconcile(&b,&json!({}),false).is_err());
    let merged=a.reconcile(&b,&json!({"choices":{"a/a":true}}),false).unwrap().0;
    assert_eq!(merged.lookup("a").unwrap().networks,["mastercard"]);
    assert_eq!(view(&merged)["total"],99750);assert_eq!(view(&merged)["rowCount"],1);
    let repeated=merge(&b,&merged);assert_eq!(repeated.lookup("a").unwrap().networks,["mastercard"]);
    let retained=merged.reconcile(&old,&json!({"replace":true}),false).unwrap().0;
    assert_eq!(retained.version,3);assert!(Book::decode(&bytes(&retained).unwrap()).is_ok());
}
#[test]
fn staging_exposes_transition_and_abort_retains_v2(){
    let mut e=Engine{live:Some(legacy()), ..Default::default()};let mut q=cmd(7);q["networks"]=json!(["discover","diners"]);
    let candidate=e.exec(&q,&[]).unwrap();assert_eq!(Book::decode(&candidate).unwrap().version,3);
    let state:V=serde_json::from_slice(&e.exec(&json!({"op":"formatTransition"}),&[]).unwrap()).unwrap();
    assert_eq!(state,json!({"live":2,"next":3}));e.exec(&json!({"op":"abort"}),&[]).unwrap();
    assert_eq!(e.live.as_ref().unwrap().version,2);assert!(e.live.as_ref().unwrap().lookup("a").unwrap().networks.is_empty());
}
