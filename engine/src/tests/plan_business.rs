//! All money and calendar data are synthetic. Exercise the production engine's JSON
//! command, stage/commit, persisted-image decode, reporting and financial-row paths.
use super::super::*;

fn wallet(ccy: &str, balance: &str) -> Engine {
    let mut e = Engine::default();
    e.exec(&json!({"op":"load","fresh":true}), &[]).unwrap();
    save(
        &mut e,
        json!({"op":"account","id":"wallet52","name":"Synthetic QA","style":2,"currency":ccy,"amount":balance,"day":"2023-01-01","today":"2024-01-01"}),
    );
    e
}
fn save(e: &mut Engine, q: V) {
    let next = e
        .exec(&q, &[])
        .unwrap_or_else(|err| panic!("stage {q}: {err}"));
    Book::decode(&next).expect("a staged book must survive normal persisted-image validation");
    e.exec(&json!({"op":"commit"}), &[]).unwrap();
    assert_eq!(next, bytes(e.live.as_ref().unwrap()).unwrap());
}
fn read(e: &mut Engine, q: V) -> V {
    let old = bytes(e.live.as_ref().unwrap()).unwrap();
    let ans = serde_json::from_slice(
        &e.exec(&q, &[])
            .unwrap_or_else(|err| panic!("query {q}: {err}")),
    )
    .unwrap();
    assert_eq!(old, bytes(e.live.as_ref().unwrap()).unwrap());
    assert!(e.staged.is_none());
    ans
}
fn reject(e: &mut Engine, q: V) {
    let before = bytes(e.live.as_ref().unwrap()).unwrap();
    assert!(e.exec(&q, &[]).is_err(), "unexpectedly accepted: {q}");
    assert!(e.staged.is_none());
    assert_eq!(before, bytes(e.live.as_ref().unwrap()).unwrap());
}
fn reload(e: &mut Engine) {
    let raw = bytes(e.live.as_ref().unwrap()).unwrap();
    let mut n = Engine::default();
    n.exec(&json!({"op":"load"}), &raw).unwrap();
    assert_eq!(raw, bytes(n.live.as_ref().unwrap()).unwrap());
    *e = n;
}
fn count(e: &Engine) -> usize {
    e.live.as_ref().unwrap().rows().count()
}
fn sub(id: &str, first: &str, amount: &str) -> V {
    json!({"op":"planSave","id":id,"name":"Synthetic schedule","kind":"subscription","a":"wallet52","cat":OUT[0],"first":first,"unit":"month","every":1,"count":0,"amount":amount,"fee":"","interest":"","auto":false,"today":first})
}
fn inst(id: &str, first: &str, amount: &str) -> V {
    let mut q = sub(id, first, amount);
    q["kind"] = json!("installment");
    q["count"] = json!(3);
    q
}
fn act(id: &str, a: &str, i: u32, today: &str) -> V {
    json!({"op":"planAction","id":id,"action":a,"index":i,"rate":"","settlementFee":"","today":today})
}
fn catch(today: &str, archive: bool) -> V {
    json!({"op":"planCatchUp","today":today,"archived":if archive {vec!["wallet52"]}else{vec![]}})
}
fn plan(e: &mut Engine, id: &str, today: &str) -> V {
    let v = read(e, json!({"op":"planView","today":today,"id":id}));
    v["plans"][0].clone()
}
fn row(e: &Engine, id: &str, i: u32) -> Row {
    let key = format!("r/{}", plans::occ_id(id, i));
    match &e.live.as_ref().unwrap().entries[&key].data {
        Some(Item::R(r)) => r.clone(),
        _ => panic!("no row for {id}:{i}"),
    }
}
fn forecast(e: &mut Engine, day: &str, n: i64) -> V {
    let v = read(e, json!({"op":"planView","today":day}));
    v["forecast"]
        .as_array()
        .unwrap()
        .iter()
        .find(|f| f["a"] == "wallet52" && f["days"] == n)
        .unwrap()
        .clone()
}

#[test]
fn b52_business_component_preview_tail_and_settlement() {
    let mut e = wallet("CNY", "150.00");
    let mut q = inst("debt", "2024-01-31", "100.00");
    q["fee"] = json!("1.01");
    q["interest"] = json!("0.02");
    let mut pre = q.clone();
    pre["op"] = json!("planPreview");
    let pv = read(&mut e, pre);
    for (i, (day, pr, fe, interest, sum)) in [
        ("2024-01-31", "33.33", "0.33", "0.00", "33.66"),
        ("2024-02-29", "33.33", "0.33", "0.00", "33.66"),
        ("2024-03-31", "33.34", "0.35", "0.02", "33.71"),
    ]
    .iter()
    .enumerate()
    {
        let s = &pv["periods"][i];
        assert_eq!(s["day"], *day);
        assert_eq!(s["principal"], *pr);
        assert_eq!(s["fee"], *fe);
        assert_eq!(s["interest"], *interest);
        assert_eq!(s["amount"], *sum);
    }
    assert_eq!(pv["last"]["amount"], "33.71");
    assert_eq!(count(&e), 0);
    save(&mut e, q);
    save(&mut e, act("debt", "post", 0, "2024-01-31"));
    let original = row(&e, "debt", 0);
    assert_eq!(original.value, 3366);
    let p = plan(&mut e, "debt", "2024-02-01");
    assert_eq!(p["paid"], "33.33");
    assert_eq!(p["remaining"], "66.67");
    assert_eq!(p["nextAmount"], "33.66");
    let mut sett = act("debt", "settle", 0, "2024-02-01");
    sett["settlementFee"] = json!("0.20");
    save(&mut e, sett.clone());
    reload(&mut e);
    assert_eq!(count(&e), 2);
    assert_eq!(row(&e, "debt", 0), original);
    let settle = row(&e, "debt", u32::MAX);
    assert_eq!((settle.value, settle.day.as_str()), (6687, "2024-02-01"));
    let o = settle.plan.unwrap();
    assert_eq!(
        (o.principal, o.fee, o.interest, o.settled),
        (6667, 20, 0, true)
    );
    assert_eq!(plan(&mut e, "debt", "2024-02-01")["remaining"], "0.00");
    assert_eq!(plan(&mut e, "debt", "2024-02-01")["actualYear"], "100.53");
    save(&mut e, sett);
    save(&mut e, catch("2025-01-01", false));
    assert_eq!(count(&e), 2);
}

#[test]
fn b52_business_zero_decimal_and_future_reallocation_never_rewrite_posted() {
    let mut yen = wallet("JPY", "200");
    let mut j = inst("yen", "2024-01-31", "100");
    j["auto"] = json!(true);
    save(&mut yen, j);
    save(&mut yen, catch("2024-04-01", false));
    let y: Vec<i64> = (0..3).map(|i| row(&yen, "yen", i).value).collect();
    assert_eq!(y, vec![33, 33, 34]);
    assert!(row(&yen, "yen", 0).booked().is_none());
    let mut e = wallet("CNY", "200");
    let mut q = inst("debt", "2024-01-31", "100");
    save(&mut e, q.clone());
    save(&mut e, act("debt", "post", 0, "2024-01-31"));
    let first = row(&e, "debt", 0);
    q["today"] = json!("2024-02-01");
    q["amount"] = json!("120");
    save(&mut e, q);
    assert_eq!(plan(&mut e, "debt", "2024-02-01")["remaining"], "86.67");
    assert_eq!(row(&e, "debt", 0), first);
    save(&mut e, act("debt", "post", 1, "2024-02-29"));
    save(&mut e, act("debt", "post", 2, "2024-03-31"));
    assert_eq!(
        [
            row(&e, "debt", 0).value,
            row(&e, "debt", 1).value,
            row(&e, "debt", 2).value
        ],
        [3333, 4333, 4334]
    );
}

#[test]
fn b52_business_forecast_boundary_and_first_gap_without_double_debit() {
    let mut e = wallet("USD", "69.05");
    let day = "2024-01-01";
    for (id, first, amt) in [
        ("day1", "2024-01-01", "10.00"),
        ("day7", "2024-01-07", "114.99"),
        ("day8", "2024-01-08", "1.00"),
        ("day30", "2024-01-30", "2.00"),
        ("day31", "2024-01-31", "50.00"),
    ] {
        let mut q = sub(id, first, amt);
        q["unit"] = json!("year");
        q["today"] = json!(day);
        save(&mut e, q);
    }
    for (days, planned, gap) in [(7, "124.99", "55.94"), (30, "127.99", "58.94")] {
        let f = forecast(&mut e, day, days);
        assert_eq!(f["balance"], "69.05");
        assert_eq!(f["currency"], "USD");
        assert_eq!(f["firstShortfall"], "2024-01-07");
        assert_eq!(f["planned"], planned);
        assert_eq!(f["shortfall"], gap);
    }
    assert_eq!(count(&e), 0);
    save(&mut e, act("day1", "post", 0, day));
    let f = forecast(&mut e, day, 7);
    assert_eq!(f["balance"], "59.05");
    assert_eq!(f["planned"], "114.99");
    assert_eq!(f["shortfall"], "55.94");
    assert_eq!(f["firstShortfall"], "2024-01-07");
    let f = read(
        &mut e,
        json!({"op":"planView","today":day,"archived":["wallet52"]}),
    );
    assert!(f["forecast"].as_array().unwrap().is_empty());
    assert!(f["due"].as_array().unwrap().is_empty());
}

#[test]
fn b52_business_fx_manual_freeze_auto_missing_and_revaluation() {
    let mut e = wallet("USD", "125");
    let mut q = sub("fx", "2024-01-31", "10");
    q["auto"] = json!(true);
    save(&mut e, q);
    let mut post = act("fx", "post", 0, "2024-01-31");
    post["rate"] = json!("7");
    save(&mut e, post);
    let mut c = catch("2024-02-29", false);
    c["quotes"] = json!({"USD":"8"});
    save(&mut e, c);
    reload(&mut e);
    let (a, b) = (row(&e, "fx", 0), row(&e, "fx", 1));
    assert_eq!(
        (a.value, a.booked(), b.value, b.booked()),
        (1000, Some(7000), 1000, None)
    );
    assert!(b.missing_flow());
    for latest in ["6", "8"] {
        let jan = read(
            &mut e,
            json!({"op":"view","month":"2024-01","today":"2024-03-01","valuationBase":"CNY","quotes":{"USD":latest}}),
        );
        assert_eq!(jan["exp"], 7000);
        assert_eq!(row(&e, "fx", 0), a);
        assert_eq!(row(&e, "fx", 1), b);
    }
    let mut j = wallet("JPY", "100");
    save(&mut j, sub("yen", "2024-01-01", "1"));
    let mut tiny = act("yen", "post", 0, "2024-01-01");
    tiny["rate"] = json!("0.005");
    save(&mut j, tiny);
    assert_eq!(row(&j, "yen", 0).booked(), Some(1));
}

#[test]
fn b52_business_foreground_batch_replays_archived_and_original_dates() {
    let mut e = wallet("CNY", "100");
    let mut q = sub("daily", "2024-01-01", "0.01");
    q["unit"] = json!("day");
    q["auto"] = json!(true);
    save(&mut e, q);
    let today = "2024-02-09";
    save(&mut e, catch(today, true));
    assert_eq!(count(&e), 0);
    save(&mut e, catch(today, false));
    assert_eq!(count(&e), 32);
    reload(&mut e);
    save(&mut e, catch(today, false));
    assert_eq!(count(&e), 40);
    assert_eq!(row(&e, "daily", 0).day, "2024-01-01");
    assert_eq!(row(&e, "daily", 31).day, "2024-02-01");
    assert_eq!(row(&e, "daily", 39).day, today);
    let before = bytes(e.live.as_ref().unwrap()).unwrap();
    save(&mut e, catch(today, false));
    assert_eq!(bytes(e.live.as_ref().unwrap()).unwrap(), before);
    assert_eq!(plan(&mut e, "daily", today)["nextDue"], "2024-02-10");
}

#[test]
fn b52_business_manual_pause_resume_skip_cancel_and_yearly_projection() {
    let mut e = wallet("CNY", "1000");
    save(&mut e, sub("vip", "2024-01-01", "10"));
    let p = plan(&mut e, "vip", "2024-01-01");
    assert_eq!(p["annual"], "120.00");
    assert_eq!(p["actualYear"], "0.00");
    save(&mut e, catch("2024-01-01", false));
    assert_eq!(count(&e), 0);
    save(&mut e, act("vip", "post", 0, "2024-01-01"));
    let p = plan(&mut e, "vip", "2024-01-01");
    assert_eq!(p["annual"], "110.00");
    assert_eq!(p["actualYear"], "10.00");
    save(&mut e, act("vip", "pause", 0, "2024-01-15"));
    let p = plan(&mut e, "vip", "2024-01-15");
    assert_eq!(p["annual"], "0.00");
    assert_eq!(p["actualYear"], "10.00");
    save(&mut e, act("vip", "resume", 0, "2024-04-01"));
    let p = plan(&mut e, "vip", "2024-04-01");
    assert_eq!(p["nextIndex"], 3);
    assert_eq!(p["nextDue"], "2024-04-01");
    assert_eq!(count(&e), 1);
    save(&mut e, act("vip", "skip", 3, "2024-04-01"));
    reload(&mut e);
    save(&mut e, act("vip", "skip", 3, "2024-04-01"));
    assert_eq!(plan(&mut e, "vip", "2024-04-01")["nextDue"], "2024-05-01");
    save(&mut e, act("vip", "cancel", 0, "2024-04-02"));
    save(&mut e, catch("2025-01-01", false));
    let p = plan(&mut e, "vip", "2025-01-01");
    assert_eq!(p["status"], "cancelled");
    assert_eq!(p["actualYear"], "0.00");
    assert_eq!(count(&e), 1);
}

#[test]
fn b52_business_before_first_and_invalid_inputs_preserve_bytes() {
    let mut e = wallet("CNY", "100");
    for (first, total, count) in [
        ("2024-01-01", "0.02", 3),
        ("2024-01-01", "1.00", 0),
        ("2199-12-31", "100.00", 2),
    ] {
        let mut q = inst("invalid", first, total);
        q["count"] = json!(count);
        reject(&mut e, q);
    }
    let mut q = sub("future", "2024-03-31", "10");
    q["today"] = json!("2024-01-01");
    q["auto"] = json!(true);
    save(&mut e, q.clone());
    reject(&mut e, act("future", "post", 0, "2024-03-30"));
    save(&mut e, catch("2024-03-30", false));
    assert_eq!(count(&e), 0);
    q["amount"] = json!("12.01");
    q["today"] = json!("2024-03-30");
    save(&mut e, q);
    save(&mut e, catch("2024-03-31", false));
    assert_eq!(row(&e, "future", 0).value, 1201);
}

#[test]
fn b52_business_abort_restart_fold_and_deleted_slot() {
    let mut e = wallet("CNY", "100");
    let mut q = sub("daily", "2024-11-03", "1");
    q["auto"] = json!(true);
    q["unit"] = json!("day");
    save(&mut e, q);
    let date = "2024-11-03";
    let old = bytes(e.live.as_ref().unwrap()).unwrap();
    let staged = e.exec(&catch(date, false), &[]).unwrap();
    assert_eq!(count(&e), 0);
    e.exec(&json!({"op":"abort"}), &[]).unwrap();
    assert_eq!(old, bytes(e.live.as_ref().unwrap()).unwrap());
    // After disk committed but UI acknowledgement lost, reopen the staged image.
    e.exec(&json!({"op":"load"}), &staged).unwrap();
    save(&mut e, catch(date, false));
    assert_eq!(count(&e), 1);
    let key = format!("r/{}", plans::occ_id("daily", 0));
    save(&mut e, json!({"op":"delete","id":key,"today":date}));
    reload(&mut e);
    save(&mut e, catch(date, false));
    assert_eq!(count(&e), 0);
    assert_eq!(plan(&mut e, "daily", date)["nextDue"], "2024-11-04");
}
