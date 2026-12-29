//! Two in-memory devices with synthetic data; no real profile, clock, or device.
use super::super::*;

const TODAY:&str="2024-04-08";

fn write_on(book:&Book,mut event:V,stamp:i64,today:&str)->Book {
    event["today"]=json!(today);event["stamp"]=json!(stamp);
    let mut e=Engine{live:Some(book.clone()),staged:None};
    e.exec(&event,&[]).unwrap_or_else(|err|panic!("write {event}: {err}"));
    e.exec(&json!({"op":"commit"}),&[]).unwrap();
    e.live.unwrap()
}
fn write_at(b:&Book,q:V,stamp:i64)->Book {write_on(b,q,stamp,TODAY)}
fn write(b:&Book,q:V)->Book {write_at(b,q,1)}
fn base()->Book {write(&Book::new(),json!({"op":"account","id":"cash","name":"QA cash","amount":"1000","style":1,"day":"2024-01-01"}))}
fn config(id:&str)->V {
    json!({"op":"planSave","id":id,"kind":"subscription","name":"Monthly QA",
        "a":"cash","cat":OUT[0],"first":"2024-01-31","unit":"month","every":1,
        "count":0,"currency":"CNY","amount":"12.34","fee":"","interest":"","auto":false,"icon":"clock"})
}
fn action(id:&str,act:&str,index:u32)->V {json!({"op":"planAction","id":id,"index":index,"action":act,"rate":"","settlementFee":""})}
fn preview(a:&Book,b:&Book)->V {a.reconcile(b,&json!({"displayLang":"en"}),true).unwrap().1}
fn merge(a:&Book,b:&Book)->Book {a.reconcile(b,&json!({}),false).unwrap().0}
fn key(id:&str,n:u32)->String {format!("r/{}",plans::occ_id(id,n))}
fn conflicts(r:&V)->usize {r["conflicts"].as_array().unwrap().len()}
fn choose(a:&Book,b:&Book,k:&str,take_remote:bool)->Res<Book>{
    let mut q=json!({"choices":{}});q["choices"][k]=json!(take_remote);
    a.reconcile(b,&q,false).map(|x|x.0)
}
fn set_cat(b:&Book,id:&str,title:&str)->Book {write(b,json!({"op":"category","kind":"out","id":id,
    "item":{"name":title,"alias":"","hidden":false,"rank":0,"icon":"wallet","color":0}}))}

#[test]
fn b52_concurrent_occurrence_has_one_financial_effect_and_converges() {
    let shared=write(&base(),config("one"));
    let a=write_at(&shared,action("one","post",0),12345);
    let b=write_at(&shared,action("one","post",0),88888);
    let k=key("one",0);
    assert_eq!(a.entries[&k].rev,b.entries[&k].rev);assert_eq!(conflicts(&preview(&a,&b)),0);
    let ab=merge(&a,&b);let ba=merge(&b,&a);assert_eq!(bytes(&ab).unwrap(),bytes(&ba).unwrap());
    assert_eq!(ab.rows().count(),1);assert_eq!(ab.rows().next().unwrap().2.value,1234);
    assert_eq!(bytes(&merge(&ab,&a)).unwrap(),bytes(&ab).unwrap());
    assert_eq!(bytes(&Book::decode(&bytes(&ab).unwrap()).unwrap()).unwrap(),bytes(&ab).unwrap());
}

#[test]
fn b52_distinct_plans_and_manual_copies_are_never_duplicate_candidates() {
    let empty=base();
    let a=write(&write(&empty,config("one")),action("one","post",0));
    let b=write(&write(&empty,config("two")),action("two","post",0));
    assert_eq!(conflicts(&preview(&a,&b)),0);let both=merge(&a,&b);
    assert_eq!(both.rows().count(),2);assert_eq!(both.plans().count(),2);
    let (_,_,r)=a.rows().next().unwrap();
    let mut manual=r.clone();manual.plan=None;
    let mut c=empty;let k="r/manual";let node=Node::new(k,Some(Item::R(manual)),1,Set::new()).unwrap();c.entries.insert(k.into(),node);
    for (l,r) in [(&a,&c),(&c,&a)]{assert_eq!(conflicts(&preview(l,r)),0);assert_eq!(merge(l,r).rows().count(),2);}
}

#[test]
fn b52_post_vs_skip_needs_explicit_choice_and_losing_branch_stays_suppressed() {
    let seed=write(&base(),config("one"));let a=write(&seed,action("one","post",0));let b=write(&seed,action("one","skip",0));let k=key("one",0);
    let r=preview(&a,&b);assert_eq!(conflicts(&r),1);assert_eq!(r["conflicts"][0]["key"],k);
    assert!(r["conflicts"][0]["mine"].as_str().unwrap().contains("Occurrence 1"));
    assert!(r["conflicts"][0]["theirs"].as_str().unwrap().contains("Skipped"));
    assert!(a.reconcile(&b,&json!({}),false).is_err());
    let posted=choose(&a,&b,&k,false).unwrap();let skipped=choose(&a,&b,&k,true).unwrap();
    assert_eq!(posted.rows().count(),1);assert_eq!(skipped.rows().count(),0);
    assert_eq!(merge(&skipped,&a).rows().count(),0);assert_eq!(merge(&posted,&b).rows().count(),1);
    assert!(skipped.entries[&k].past.contains(&a.entries[&k].rev));
}

#[test]
fn b52_deleted_booking_and_explicit_old_restore_dont_resurrect() {
    let old=base();let seed=write(&old,config("one"));let posted=write(&seed,action("one","post",0));let k=key("one",0);
    let removed=write(&posted,json!({"op":"delete","id":k}));assert!(removed.entries[&k].data.is_none());
    assert_eq!(merge(&removed,&posted).rows().count(),0);assert_eq!(merge(&posted,&removed).rows().count(),0);
    let (restore,_) = posted.reconcile(&old,&json!({"replace":true}),false).unwrap();
    assert_eq!(restore.version,5);assert!(restore.entries["p/one"].data.is_none());assert!(restore.entries[&k].data.is_none());
    let result=merge(&restore,&posted);assert_eq!(result.plans().count(),0);assert_eq!(result.rows().count(),0);
}

#[test]
fn b52_plan_account_dependency_is_actionable_before_any_write() {
    let old=base();let local=write(&old,config("one"));let remote=write(&old,json!({"op":"delete","id":"a/cash"}));
    let p=preview(&local,&remote);assert_eq!(conflicts(&p),1);assert_eq!(p["conflicts"][0]["key"],"a/cash");
    assert!(local.reconcile(&remote,&json!({}),false).is_err());
    assert!(choose(&local,&remote,"a/cash",true).is_err());
    let good=choose(&local,&remote,"a/cash",false).unwrap();
    assert!(good.lookup("cash").is_some());assert!(good.plan("one").is_some());
}

#[test]
fn b52_category_merge_separates_previewed_posted_money_from_future_plans() {
    let mut b=set_cat(&set_cat(&base(),"@origin","QA old"),"@dest","QA new");
    for (id,act) in [("one","post"),("two","pause"),("three","cancel")] {
        let mut q=config(id);q["cat"]=json!("@origin");b=write(&write(&b,q),action(id,act,0));
    }
    let mut q=json!({"op":"categoryMerge","kind":"out","id":"@origin","to":"@dest","today":TODAY});
    let impact=b.impact(&q).unwrap();
    assert_eq!(impact["count"],1);assert_eq!(impact["amount"],1234);assert_eq!(impact["planCount"],2);
    assert!(b.unused_category("out","@origin").is_err());
    q["proof"]=impact["proof"].clone();
    let changed=write(&b,action("two","cancel",0));assert!(changed.clone().migrate_category(&q).is_err());
    let done=write(&b,q);
    assert_eq!(done.plan("one").unwrap().cat,"@dest");assert_eq!(done.plan("two").unwrap().cat,"@dest");
    assert_eq!(done.plan("three").unwrap().cat,"@origin");
    let (_,_,r)=done.rows().next().unwrap();assert_eq!((r.value,r.cat.as_str()),(1234,"@dest"));assert!(r.plan.is_some());
    assert!(done.unused_category("out","@origin").is_err());
}

#[test]
fn b52_offline_settlement_vs_other_installment_fails_closed() {
    let mut p=config("inst");p["kind"]=json!("installment");p["amount"]=json!("100");p["count"]=json!(3);
    let posted=write(&write(&base(),p),action("inst","post",0));
    let a=write(&posted,action("inst","settle",0));let b=write(&posted,action("inst","post",1));
    let before=bytes(&a).unwrap();let mut e=Engine{live:Some(a),staged:None};let remote=bytes(&b).unwrap();
    assert!(e.exec(&json!({"op":"preview","today":TODAY}),&remote).is_err());assert!(e.exec(&json!({"op":"apply","today":TODAY}),&remote).is_err());
    assert_eq!(bytes(e.live.as_ref().unwrap()).unwrap(),before);assert!(e.staged.is_none());
}

#[test]
fn b52_retime_vs_offline_post_prompts_for_compatible_schedule_without_rewriting_history() {
    let shared=write_on(&base(),config("one"),1,"2024-01-15");
    let mut q=config("one");q["first"]=json!("2024-02-02");
    let amended=write_on(&shared,q,2,"2024-01-18");let posted=write(&shared,action("one","post",0));
    for (left,right,take_right) in [(&amended,&posted,true),(&posted,&amended,false)]{
        let r=preview(left,right);assert_eq!(conflicts(&r),1);assert_eq!(r["conflicts"][0]["key"],"p/one");
        assert!(choose(left,right,"p/one",!take_right).is_err());
        let out=choose(left,right,"p/one",take_right).unwrap();
        assert_eq!(out.plan("one").unwrap().first,"2024-01-31");assert_eq!(out.rows().next().unwrap().2.day,"2024-01-31");
    }
}
