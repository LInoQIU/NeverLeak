use super::super::*;
fn base()->Book{
    let mut b=Book::new();
    b.edit(&json!({"op":"account","id":"cash","name":"Example","style":2,"day":"2024-01-01","today":"2024-01-01","amount":"100"})).unwrap();b
}
fn plan(id:&str)->V{json!({"op":"planSave","id":id,"name":"Example","kind":"subscription","a":"cash","cat":OUT[0],"first":"2024-01-01","unit":"day","every":1,"count":0,"amount":"1.00","fee":"","interest":"","auto":true,"today":"2024-01-01"})}
#[test]
fn old_amount_survives_until_overdue_is_resolved_and_preview_is_read_only(){
    let mut b=base();b.edit(&plan("example")).unwrap();let before=bytes(&b).unwrap();
    let mut edit=plan("example");edit["amount"]=json!("3");edit["today"]=json!("2024-01-04");
    assert!(b.plan_preview(&edit).is_err());assert_eq!(bytes(&b).unwrap(),before);
    let mut e=Engine{live:Some(b.clone()),staged:None};
    assert!(e.exec(&edit,&[]).is_err());assert!(e.staged.is_none());assert_eq!(bytes(e.live.as_ref().unwrap()).unwrap(),before);
    e.exec(&json!({"op":"planCatchUp","archived":["cash"],"today":"2024-01-04"}),&[]).unwrap();
    e.exec(&json!({"op":"commit"}),&[]).unwrap();assert_eq!(bytes(e.live.as_ref().unwrap()).unwrap(),before);
}
#[test]
fn collision_with_manual_row_rejected_without_mutating_live(){
    let mut b=base();let rid=plans::occ_id("a",0);
    // A historic v2 account can contain arbitrary legal lowercase IDs, including a future reserved prefix.
    let key=format!("r/{rid}");let manual=Row{a:"cash".into(),b:"".into(),kind:"out".into(),cat:OUT[0].into(),value:100,day:"2024-01-01".into(),note:"manual".into(),fx:None,plan:None};
    b.entries.insert(key.clone(), Node::new(&key,Some(Item::R(manual)),0,Set::new()).unwrap());b.validate(true).unwrap();
    let before=bytes(&b).unwrap();let mut e=Engine{live:Some(b),staged:None};
    assert!(e.exec(&plan("a"),&[]).is_err());assert_eq!(bytes(e.live.as_ref().unwrap()).unwrap(),before);assert!(e.staged.is_none());
}
#[test]
fn plan_account_start_cannot_outpace_unprocessed_slot(){
    let mut b=base();b.edit(&plan("p")).unwrap();let event=json!({"op":"account","id":"cash","name":"Example","style":2,"day":"2024-01-05","today":"2024-01-05","amount":"100"});
    let before=bytes(&b).unwrap();let mut e=Engine{live:Some(b),staged:None};
    assert!(e.exec(&event,&[]).is_err());assert_eq!(bytes(e.live.as_ref().unwrap()).unwrap(),before);
}
#[test]
fn posted_source_cannot_be_detached_by_normal_row_form(){
    let mut b=base();b.edit(&plan("p")).unwrap();b.edit(&json!({"op":"planAction","action":"post","id":"p","index":0,"today":"2024-01-01"})).unwrap();
    let rid=plans::occ_id("p",0);
    let mut q=json!({"op":"row","kind":"out","a":"cash","id":rid,"day":"2024-01-01","cat":OUT[1],"amount":"2.00","note":"edited","today":"2024-01-01"});
    let mut e=Engine{live:Some(b),staged:None};assert!(e.exec(&q,&[]).is_err());q["amount"]=json!("1.00");e.exec(&q,&[]).unwrap();
    let (_,_,r)=e.staged.as_ref().unwrap().rows().next().unwrap();assert_eq!(r.plan.as_ref().unwrap().pid,"p");assert_eq!(r.cat,OUT[1]);
}
