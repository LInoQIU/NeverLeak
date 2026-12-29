//! Read-only period statistics. Accumulates only actual R rows; no conversion using current quotes.
use super::*;

#[derive(Default, Clone, Serialize)]
#[serde(rename_all = "camelCase")]
struct Sum {
    rows: usize,
    income_rows: usize,
    expense_rows: usize,
    income_known: i64,
    expense_known: i64,
    income_missing: usize,
    expense_missing: usize,
}
impl Sum {
    fn add(&mut self, kind: &str, value: Option<i64>) {
        self.rows+=1;
        match (kind,value) {
            ("in",v) => { self.income_rows+=1; if let Some(n)=v {self.income_known+=n;}else{self.income_missing+=1;} },
            (_,v) => { self.expense_rows+=1; if let Some(n)=v {self.expense_known+=n;}else{self.expense_missing+=1;} },
        }
    }
    fn json(&self)->V {
        let mut v=json!(self);
        v["netKnown"]=json!(self.income_known-self.expense_known);
        v["income"]=json!((self.income_missing==0).then_some(self.income_known));
        v["expense"]=json!((self.expense_missing==0).then_some(self.expense_known));
        v["net"]=json!((self.expense_missing+self.income_missing==0).then_some(self.income_known-self.expense_known));
        v
    }
}

struct Range { first:String, last:String, days:u32, elapsed:u32, buckets:Vec<String>, annual:bool }
fn month_days(year:u32,month:u32)->u32 {
    match month {2 if year%4==0&&(year%100!=0||year%400==0)=>29,2=>28,4|6|9|11=>30,_=>31}
}
impl Range {
    fn read(q:&V)->Res<Self>{
        let mo=s(q,"month"); let today=s(q,"today");
        ok(month_ok(mo) && valid_date(today) && matches!(s(q,"mode"),"year"|"month"),"统计日期范围无效")?;
        let annual=s(q,"mode")=="year";
        let y=mo[..4].parse::<u32>().unwrap(); let m=mo[5..7].parse::<u32>().unwrap();
        let (start,end)=if annual{(1,12)}else{(m,m)};
        let first=format!("{y:04}-{start:02}-01"); let last=format!("{y:04}-{end:02}-{:02}",month_days(y,end));
        let days=(start..=end).map(|v|month_days(y,v)).sum();
        let elapsed=if today < first.as_str(){0}else if today >= last.as_str(){days}else{
            let n=today[5..7].parse::<u32>().unwrap(); (start..n).map(|v|month_days(y,v)).sum::<u32>() + today[8..10].parse::<u32>().unwrap()
        };
        let buckets=if annual{(1..=12).map(|n|format!("{y:04}-{n:02}")).collect()}else{(1..=days).map(|d|format!("{mo}-{d:02}")).collect()};
        Ok(Self{first,last,days,elapsed,buckets,annual})
    }
    fn slot(&self,day:&str)->usize{if self.annual{day[5..7].parse::<usize>().unwrap()-1}else{day[8..10].parse::<usize>().unwrap()-1}}
}

impl Book {
    pub(super) fn stats53(&self,q:&V)->Res<V>{
        let span=Range::read(q)?; let drill=s(q,"op")=="stats53Rows";
        let metric=s(q,"metric"); let cat=s(q,"category"); let bucket=s(q,"bucket");
        ok(matches!(metric,""|"all"|"in"|"out") && (bucket.is_empty()||span.buckets.iter().any(|s|s==bucket)), "统计筛选无效")?;
        if self.hidden { return Ok(json!({"hidden":true,"from":span.first,"through":span.last})); }
        let mut sum=Sum::default(); let mut avg=Sum::default(); let mut slots=vec![Sum::default();span.buckets.len()];
        let mut cats=Map::<(&str,&str),Sum>::new();
        let offset=q["offset"].as_u64().unwrap_or(0).min(250000) as usize;
        let limit=q["limit"].as_u64().unwrap_or(40).clamp(1,100) as usize;
        let mut match_rows=Vec::new();
        for (id,node,r) in self.rows() {
            if r.day<span.first||r.day>span.last {continue;}
            let (kind,category,value)=match r.kind.as_str() {
                "in"|"out"=>(r.kind.as_str(),search::parent(&r.cat),r.booked()),
                "move" if r.fee()>0 =>("out","~fxfee",r.fee_booked()),
                _=>continue,
            };
            let index=span.slot(&r.day);
            if !(metric==""||metric=="all"||metric==kind) || !cat.is_empty()&&cat!=category || !bucket.is_empty()&&bucket!=span.buckets[index] {continue;}
            sum.add(kind,value);
            if drill { match_rows.push((id,node.order,r,kind,category,value)); }
            else {
                slots[index].add(kind,value);
                cats.entry((kind,category)).or_default().add(kind,value);
                if r.day.as_str()<=s(q,"today") {avg.add(kind,value);}
            }
        }
        let mut response=json!({"hidden":false,"from":span.first,"through":span.last,"calendarDays":span.days,"elapsedDays":span.elapsed,
            "currency":"CNY","totals":sum.json()});
        if drill {
            let end=(offset+limit).min(match_rows.len());
            let cmp=|a:&(&str,i64,&Row,&str,&str,Option<i64>),b:&(&str,i64,&Row,&str,&str,Option<i64>)|(
                &b.2.day,b.1,b.0).cmp(&(&a.2.day,a.1,a.0));
            if end<match_rows.len(){match_rows.select_nth_unstable_by(end,cmp);}
            match_rows[..end].sort_unstable_by(cmp);
            let page:Vec<_>=match_rows.into_iter().take(end).skip(offset).map(|(id,_,r,kind,category,value)|{
                let mut item=json!(r);
                item["id"]=json!(id);item["metric"]=json!(kind);item["groupKey"]=json!(category);
                item["historicalCny"]=json!(value);
                item["sourceCcy"]=json!(r.src());
                item["sourceAmount"]=json!(fx::fmt(if r.kind=="move"{r.fee()}else{r.value},r.src()));
                item["feeOnly"]=json!(r.kind=="move");
                item["net"]=json!(r.net(""));
                if r.fx.is_some() {item["postedCny"]=json!(r.booked());item["feeCny"]=json!(r.fee_booked());item["displayCcy"]=json!(r.src());item["nativeNet"]=json!(r.native_net(&r.a));}
                item
            }).collect();
            response["rows"]=json!(page);
            response["offset"]=json!(offset);
            return Ok(response)
        }
        let daily=(span.elapsed>0 && (avg.expense_rows==0||avg.expense_rows>avg.expense_missing))
            .then(||(avg.expense_known + i64::from(span.elapsed)/2)/i64::from(span.elapsed));
        response["dailyKnownAverage"]=json!(daily);
        response["dailyMissing"]=json!(avg.expense_missing);
        response["buckets"]=json!(span.buckets.into_iter().zip(slots).map(|(key,v)|json!({"key":key,"totals":v.json()})).collect::<Vec<_>>());
        let mut groups:Vec<_>=cats.into_iter().collect();
        groups.sort_by(|(a,v),(b,w)|a.0.cmp(b.0).then_with(||(w.income_known+w.expense_known).cmp(&(v.income_known+v.expense_known))).then_with(||a.1.cmp(b.1)));
        response["categories"]=json!(groups.into_iter().map(|((kind,key),v)|json!({"kind":kind,"key":key,"totals":v.json()})).collect::<Vec<_>>());
        Ok(response)
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    fn save(e:&mut Engine,q:V){
        let r=e.exec(&q,&[]).unwrap_or_else(|err|panic!("{q}: {err}")); Book::decode(&r).unwrap();
        e.exec(&json!({"op":"commit"}),&[]).unwrap();
    }
    fn seed()->Engine{
        let mut e=Engine::default();e.exec(&json!({"op":"load","fresh":true}),&[]).unwrap();
        for (id,ccy) in [("a","CNY"),("b","USD"),("c","JPY")] {
            save(&mut e,json!({"op":"account","id":id,"name":format!("Synthetic {ccy}"),"style":2,"amount":"0","currency":ccy,"day":"2020-01-01","today":"2026-06-30"}));
        }
        for (id,account,kind,value,day,rate) in [
            ("old","a","out","9.99","2023-12-31",""),("d1","a","out","1.25","2024-01-01",""),
            ("d2","b","out","10","2024-02-29","7"),("d3","c","out","500","2024-03-01",""),
            ("salary","a","in","90.00","2024-12-31",""),("later","a","out","12","2025-01-01","")
        ] {
            save(&mut e,json!({"op":"row","id":id,"a":account,"kind":kind,"cat":if kind=="in"{IN[0]}else{OUT[0]},"amount":value,"day":day,"today":"2026-06-30","postingRate":rate}));
        }
        save(&mut e,json!({"op":"row","id":"transfer","kind":"move","cat":"转账","a":"b","b":"c","amount":"10","received":"1500","fee":"0.50","postingRate":"7","day":"2024-02-29","today":"2026-06-30"}));
        save(&mut e,json!({"op":"row","id":"plainmove","kind":"move","cat":"转账","a":"a","b":"b","amount":"7","received":"1","day":"2024-02-28","today":"2026-06-30"}));
        save(&mut e,json!({"op":"planSave","kind":"subscription","id":"dueonly","a":"a","cat":OUT[0],"amount":"129.00","name":"Synthetic plan not posted","first":"2024-02-01","unit":"month","every":1,"count":0,"fee":"","interest":"","auto":false,"today":"2026-06-30"}));
        e
    }
    fn query(e:&mut Engine,mut q:V)->V{
        assert!(e.staged.is_none());let before=bytes(e.live.as_ref().unwrap()).unwrap();
        if !q["op"].is_string(){q["op"]=json!("stats53");}
        let out=serde_json::from_slice(&e.exec(&q,&[]).unwrap()).unwrap();
        assert_eq!(before,bytes(e.live.as_ref().unwrap()).unwrap());assert!(e.staged.is_none());out
    }
    fn yr()->V{json!({"mode":"year","month":"2024-04","today":"2025-01-01"})}
    #[test]fn b53_calendar_inclusive_and_archive_semantics(){
        let mut e=seed();
        let mut args=yr();args["archived"]=json!(["a","b","c"]);args["quotes"]=json!({"USD":"9999","JPY":"100"});args["valuationBase"]=json!("USD");
        let year=query(&mut e,args);
        assert_eq!(year["from"],"2024-01-01");assert_eq!(year["through"],"2024-12-31");assert_eq!(year["elapsedDays"],366);
        let s=&year["totals"];assert_eq!(s["rows"],5);assert_eq!(s["income"],9000);assert_eq!(s["expenseKnown"],7475);
        assert_eq!(s["expenseMissing"],1);assert!(s["net"].is_null());assert_eq!(s["netKnown"],1525);
        assert_eq!(year["dailyKnownAverage"],20);assert_eq!(year["dailyMissing"],1);assert_eq!(year["buckets"].as_array().unwrap().len(),12);
        // Calendar elapsed count includes Jan1 and leap day; no forecast-only plan or transfer principal posted.
        let early=query(&mut e,json!({"mode":"year","month":"2024-02","today":"2024-02-29"}));
        assert_eq!(early["elapsedDays"],60);assert_eq!(early["dailyKnownAverage"],125);assert_eq!(early["dailyMissing"],0);
        let future=query(&mut e,json!({"mode":"year","month":"2026-12","today":"2025-12-31"}));
        assert_eq!(future["elapsedDays"],0);assert!(future["dailyKnownAverage"].is_null());
        let jan=query(&mut e,json!({"mode":"year","month":"2025-06","today":"2025-01-01"}));
        assert_eq!(jan["elapsedDays"],1);assert_eq!(jan["calendarDays"],365);assert_eq!(jan["totals"]["rows"],1);
    }
    #[test]fn b53_month_matches_legacy_report_and_daily_buckets(){
        let mut e=seed();
        for m in 1..=12 {
            let month=format!("2024-{m:02}");
            let r=query(&mut e,json!({"mode":"month","month":month,"today":"2024-12-31"}));
            let legacy=query(&mut e,json!({"op":"view","month":month,"today":"2024-12-31","metric":"out"}));
            assert_eq!(r["totals"]["expenseKnown"],legacy["exp"]);assert_eq!(r["totals"]["incomeKnown"],legacy["inc"]);
            assert_eq!(r["totals"]["expenseMissing"],legacy["missingMonth"]);assert_eq!(r["elapsedDays"],legacy["elapsedDays"]);
            if m==2{assert_eq!(r["buckets"].as_array().unwrap().len(),29);assert_eq!(r["buckets"][28]["totals"]["expense"],7350);}
        }
        for (month,days) in [("1900-02",28),("2000-02",29),("2100-02",28),("2199-12",31)] {
            let r=query(&mut e,json!({"mode":"month","month":month,"today":"2199-12-31"}));assert_eq!(r["calendarDays"],days);
        }
    }
    #[test]fn b53_drilldown_is_same_predicate_and_sort_across_pages(){
        let mut e=seed();let year=query(&mut e,yr());
        for cat in year["categories"].as_array().unwrap(){
            let mut req=yr();req["op"]=json!("stats53Rows");req["metric"]=cat["kind"].clone();req["category"]=cat["key"].clone();
            let d=query(&mut e,req);assert_eq!(cat["totals"],d["totals"]);
            if cat["key"]=="~fxfee"{let f=&d["rows"][0];assert_eq!(f["id"],"transfer");assert!(f["feeOnly"].as_bool().unwrap());assert_eq!(f["historicalCny"],350);assert_eq!(f["sourceCcy"],"USD");assert_eq!(f["sourceAmount"],"0.50");}
        }
        let mut req=yr();req["op"]=json!("stats53Rows");req["metric"]=json!("out");req["bucket"]=json!("2024-02");req["limit"]=json!(1);
        let a=query(&mut e,req.clone());req["offset"]=json!(1);let b=query(&mut e,req);
        assert_eq!(a["totals"]["rows"],2);assert_eq!(a["totals"]["expense"],7350);assert_eq!(a["rows"].as_array().unwrap().len(),1);assert_ne!(a["rows"][0]["id"],b["rows"][0]["id"]);
        let mut q=yr();q["op"]=json!("stats53Rows");q["bucket"]=json!("2024-03");let u=query(&mut e,q);
        assert!(u["rows"][0]["historicalCny"].is_null());assert_eq!(u["rows"][0]["sourceAmount"],"500");
    }
    #[test]fn b53_cancellation_unknown_and_privacy_no_mutation(){
        let mut e=seed();let empty=query(&mut e,json!({"mode":"month","month":"2024-04","today":"2024-04-15"}));assert_eq!(empty["dailyKnownAverage"],0);
        let none=query(&mut e,json!({"mode":"month","month":"2024-03","today":"2024-03-15"}));assert!(none["dailyKnownAverage"].is_null());
        for (mo,td,mode,bucket) in [("2024-00","2024-02-01","month",""),("2024-02","2024-02-30","year",""),("2024-03","2024-02-01","unsupported",""),("2024-02","2024-02-29","year","2025-02")] {
            assert!(e.exec(&json!({"op":"stats53Rows","mode":mode,"month":mo,"today":td,"bucket":bucket}),&[]).is_err());assert!(e.staged.is_none());
        }
        save(&mut e,json!({"op":"hide","today":"2026-06-30"}));for op in ["stats53","stats53Rows"] {let mut q=yr();q["op"]=json!(op);let r=query(&mut e,q);
            assert_eq!(r["hidden"],true);assert!(r.get("rows").is_none());assert!(r.get("buckets").is_none());assert!(r.get("totals").is_none());}
    }
}

