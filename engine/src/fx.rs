//! Alpha 5. Native monetary values are integer minor units. Rates are positive, fixed at 8 decimals.
//! CNY is the immutable historical posting unit; selectable display bases affect current valuation only.
use super::*;
pub(super) const UNIT:i64=100_000_000;
const MAX_RATE:i64=9_999_999_999_999_999;
const MAX_SUM:i64=8_000_000_000_000_000;
pub(super) const CODES:[&str;22]=["CNY","USD","HKD","MOP","TWD","JPY","KRW","EUR","GBP","SGD","CAD","AUD","NZD","CHF","THB","MYR","INR","IDR","VND","PHP","RUB","AED"];
pub(super) fn known(c:&str)->bool{CODES.contains(&c)}
pub(super) fn scale(c:&str)->i64{if matches!(c,"JPY"|"KRW"|"VND"){1}else{100}}
pub(super) fn zero(v:&i64)->bool{*v==0}
pub(super) fn amount(raw:&str,code:&str,signed:bool)->Res<i64>{
    ok(known(code),"未知币种")?;
    if scale(code)==100{return cents(raw,signed)}
    let raw=raw.trim();let neg=raw.starts_with('-');let val=raw.strip_prefix('-').unwrap_or(raw);
    let(w,f)=val.split_once('.').unwrap_or((val,""));
    ok(!w.is_empty()&&w.len()<=12&&w.bytes().all(|b|b.is_ascii_digit())&&f.len()<=2&&f.bytes().all(|b|b==b'0')&&(signed||!neg),"此币种不接受小数金额")?;
    let num=w.parse::<i64>().map_err(|_|"金额超过上限")?;ok(num<=LIMIT&&(signed||num>0),"金额超过上限或必须大于零")?;Ok(if neg{-num}else{num})
}
pub(super) fn fmt(v:i64,c:&str)->String{if scale(c)==1{v.to_string()}else{money(v)}}
pub(super) fn rate(s:&str)->Res<i64>{
    let s=s.trim();let(w,f)=s.split_once('.').unwrap_or((s,""));
    ok(w.len()<=8 && f.len()<=8 && (!w.is_empty()||!f.is_empty()) && w.bytes().chain(f.bytes()).all(|v|v.is_ascii_digit()),"汇率必须为正数，最多八位小数")?;
    let v=w.parse::<i64>().unwrap_or(0)*UNIT + f.parse::<i64>().unwrap_or(0)*10i64.pow(8-f.len() as u32);
    ok((1..=MAX_RATE).contains(&v),"汇率必须为正数，最多八位小数")?;Ok(v)
}
pub(super) fn rfmt(v:i64)->String{let s=format!("{}.{:08}",v/UNIT,v%UNIT);s.trim_end_matches('0').trim_end_matches('.').to_string()}
fn rounded(n:i128,d:i128,limit:i64)->Res<i64>{
    ok(d>0,"汇率无效")?;let v=(n.abs().checked_add(d/2).ok_or("折算金额超出范围")?)/d;
    ok(v<=limit as i128,"折算金额超出范围")?;Ok(if n<0{-(v as i64)}else{v as i64})
}
pub(super) fn convert(n:i64,from:&str,to:&str,from_cny:i64,to_cny:i64)->Res<i64>{
    ok(known(from)&&known(to),"未知币种")?;if from==to{return Ok(n)}
    ok((1..=MAX_RATE).contains(&from_cny)&&(1..=MAX_RATE).contains(&to_cny),"缺少换算汇率")?;
    let v=i128::from(n).checked_mul(i128::from(from_cny)).and_then(|v|v.checked_mul(scale(to) as i128)).ok_or("折算金额超出范围")?;
    rounded(v,i128::from(to_cny)*scale(from) as i128,MAX_SUM)
}
fn inferred(qty:i64,from:&str,recv:i64,to:&str)->Res<i64>{
    let n=(recv as i128)*(scale(from)as i128)*(UNIT as i128);
    let v=rounded(n,(qty as i128)*(scale(to)as i128),MAX_RATE)?;ok(v>0,"成交汇率精度不足")?;Ok(v)
}
pub(super) fn lookup(q:&V,c:&str)->Option<i64>{if c=="CNY"{Some(UNIT)}else{q.get(c)?.as_str().and_then(|v|rate(v).ok())}}
fn optional_rate(s:&str)->Res<i64>{if s.trim().is_empty(){Ok(0)}else{rate(s)}}
#[derive(Debug,Clone,PartialEq,Eq,Serialize,Deserialize)]
#[serde(deny_unknown_fields)]
pub(super) struct Leg{
    pub(super) src:String, pub(super) dst:String, pub(super) cny:i64,
    pub(super) received:i64, pub(super) deal:i64, pub(super) fee:i64,
}
impl Account {
    pub(super) fn ccy(&self)->&str{if self.currency.is_empty(){"CNY"}else{&self.currency}}
    pub(super) fn opening_booked(&self)->Option<i64>{
        if self.base==0{Some(0)}else{convert(self.base,self.ccy(),"CNY",self.open_rate,UNIT).ok()}
    }
}
impl Row {
    pub(super) fn src(&self)->&str{self.fx.as_ref().map_or("CNY",|f|&f.src)}
    pub(super) fn dst(&self)->&str{self.fx.as_ref().map_or("CNY",|f|&f.dst)}
    pub(super) fn fee(&self)->i64{self.fx.as_ref().map_or(0,|f|f.fee)}
    pub(super) fn received(&self)->i64{self.fx.as_ref().map_or(self.value,|f|f.received)}
    pub(super) fn quote(&self)->i64{self.fx.as_ref().map_or(UNIT,|f|f.cny)}
    pub(super) fn booked(&self)->Option<i64>{convert(self.value,self.src(),"CNY",self.quote(),UNIT).ok()}
    pub(super) fn fee_booked(&self)->Option<i64>{if self.fee()==0{Some(0)}else{convert(self.fee(),self.src(),"CNY",self.quote(),UNIT).ok()}}
    pub(super) fn expense(&self)->i64{if self.kind=="out"{self.booked().unwrap_or(0)}else{self.fee_booked().unwrap_or(0)}}
    pub(super) fn income(&self)->i64{if self.kind=="in"{self.booked().unwrap_or(0)}else{0}}
    pub(super) fn missing_flow(&self)->bool{if self.kind=="move"{self.fee_booked().is_none()}else{self.booked().is_none()}}
    pub(super) fn native_net(&self,id:&str)->i64{
        match self.kind.as_str(){"in"=>self.value,"out"=>-self.value,_ if id==self.a=>-self.value-self.fee(),_ if id==self.b=>self.received(),_=>0}
    }
}
pub(super) fn account_fields(book:&Book,id:&str,q:&V)->Res<(String,i64,i64)>{
    let old=book.lookup(id);let code=q.get("currency").map_or_else(||old.map_or("CNY",Account::ccy),|v|v.as_str().unwrap_or("?"));
    ok(known(code),"未知币种")?;ok(old.map_or(true,|a|a.ccy()==code),"已有账户不能更改币种，请新建账户")?;
    let raw=s(q,"amount");let base=if raw.trim().is_empty(){0}else{amount(raw,code,true)?};
    let open_rate=if code=="CNY"{0}else if q.get("openingRate").is_some(){optional_rate(s(q,"openingRate"))?}else{old.map_or(0,|a|a.open_rate)};
    if open_rate>0{convert(base,code,"CNY",open_rate,UNIT)?;}
    Ok((if code=="CNY"{String::new()}else{code.to_owned()},base,open_rate))
}
pub(super) fn row_fields(book:&Book,q:&V)->Res<(i64,Option<Leg>)>{
    let src=book.lookup(s(q,"a")).ok_or("未选择账户")?.ccy();
    let moving=s(q,"kind")=="move";let dst=if moving{book.lookup(s(q,"b")).ok_or("请选择转入账户")?.ccy()}else{""};
    let value=amount(s(q,"amount"),src,false)?;
    let old=book.entries.get(&format!("r/{}",s(q,"id"))).and_then(|n|n.data.as_ref()).and_then(|i|match i{Item::R(r)=>Some(r),_=>None});
    let same_move=old.filter(|r|moving&&r.kind=="move"&&r.a==s(q,"a")&&r.b==s(q,"b"));
    let fee=if q.get("fee").is_none(){same_move.map_or(0,Row::fee)}else if s(q,"fee").trim().is_empty(){0}else{amount(s(q,"fee"),src,true)?};
    ok(fee>=0 && (moving||fee==0),"手续费无效")?;
    let cny=if src=="CNY"{UNIT}else if q.get("postingRate").is_some(){optional_rate(s(q,"postingRate"))?}else{
        old.filter(|r|r.src()==src).map_or(0,Row::quote)};
    if cny>0{convert(value,src,"CNY",cny,UNIT)?;convert(fee,src,"CNY",cny,UNIT)?;}
    let recv_text=s(q,"received").trim();let deal_text=s(q,"dealRate").trim();
    let (received,deal)=if !moving{(0,0)}else if src==dst{
        ok(recv_text.is_empty()||amount(recv_text,dst,false)?==value,"同币种转账两端金额应相同")?;
        ok(deal_text.is_empty()||rate(deal_text)?==UNIT,"同币种成交汇率必须为一")?;(value,UNIT)
    }else if q.get("received").is_none()&&q.get("dealRate").is_none()&&same_move.is_some_and(|r|r.value==value&&r.fx.is_some()){
        let r=same_move.unwrap();(r.received(),r.fx.as_ref().unwrap().deal)
    }else{
        let supplied=optional_rate(deal_text)?;
        let rv=if !recv_text.is_empty(){amount(recv_text,dst,false)?}else if supplied>0{convert(value,src,dst,supplied,UNIT)?}else{return Err("请输入实际到账金额或成交汇率".into())};
        ok(rv>0&&rv<=LIMIT,"到账金额无效")?;
        if !recv_text.is_empty()&&supplied>0{ok(supplied==inferred(value,src,rv,dst)? || convert(value,src,dst,supplied,UNIT)?==rv,"到账金额与所填成交汇率不一致")?;}
        (rv,if supplied>0{supplied}else{inferred(value,src,rv,dst)?})
    };
    if src=="CNY" && (!moving||dst=="CNY") && fee==0{return Ok((value,None))}
    Ok((value,Some(Leg{src:src.into(),dst:dst.into(),cny,received,deal,fee})))
}
pub(super) fn validate_row(book:&Book,r:&Row)->Res<i128>{
    let a=book.lookup(&r.a).ok_or("该账户仍有关联流水，不能删除。请保留账户或先移走关联流水。")?;
    let b=if r.kind=="move"{Some(book.lookup(&r.b).ok_or("请选择转入账户")?)}else{None};
    ok(a.ccy()==r.src() && b.map_or(true,|b|b.ccy()==r.dst()),"流水币种与账户不匹配")?;
    let mut guard=r.value as i128;
    if let Some(f)=&r.fx{
        ok(book.version>=4 && (0..=MAX_RATE).contains(&f.cny) && (f.src!="CNY"||f.cny==UNIT) && (0..=LIMIT).contains(&f.fee),"外币流水格式无效")?;
        if let Some(b)=b{
            ok((1..=LIMIT).contains(&f.received)&&(1..=MAX_RATE).contains(&f.deal),"到账金额无效")?;
            if a.ccy()==b.ccy(){ok(f.received==r.value&&f.deal==UNIT,"同币种转账两端金额应相同")?;}
            else{ok(f.deal==inferred(r.value,a.ccy(),f.received,b.ccy())?||convert(r.value,a.ccy(),b.ccy(),f.deal,UNIT)?==f.received,"到账金额与所填成交汇率不一致")?;}
        }else{ok(f.fee==0&&f.received==0&&f.deal==0&&f.dst.is_empty(),"外币流水格式无效")?;}
        if f.cny>0{guard+=convert(r.value,a.ccy(),"CNY",f.cny,UNIT)?.abs()as i128;guard+=convert(f.fee,a.ccy(),"CNY",f.cny,UNIT)?.abs()as i128;}
        guard+=f.fee as i128+f.received as i128;
    }
    Ok(guard)
}
impl Book {
    pub(super) fn fx_description(&self,k:&str,en:bool)->Option<String>{
        let label=|zh:&str,eng:&str| if en{eng.to_owned()}else{zh.to_owned()};
        let name=|id:&str|self.lookup(id).map_or("?",|a|a.name.as_str());
        match self.entries.get(k)?.data.as_ref()?{
          Item::A(a) if !a.currency.is_empty()=>Some(format!("{} · {} · {}{}\n{} · {} {} {}\n{}: {}",a.name,if en{["WeChat","Debit card","Cash","Passbook","Wallet","Other","Alipay","Credit card"][a.style as usize]}else{["微信","储蓄卡","现金","存折","钱包","其他","支付宝","信用卡"][a.style as usize]},a.ccy(),card_networks::description(&a.networks,en),a.start,
             label("期初","Opening"),a.ccy(),fmt(a.base,a.ccy()),label("期初折合人民币","Opening balance in CNY"),a.opening_booked().map(money).unwrap_or_else(||label("未填写期初汇率","Opening rate not entered")))),
          Item::R(r) if r.fx.is_some()=>{let f=r.fx.as_ref()?;let mut v=format!("{} · {} · {} {}\n{}",r.day,
             match r.kind.as_str(){"in"=>label("收入","Income"),"out"=>label("支出","Expense"),_=>label("转账","Transfer")},r.src(),fmt(r.value,r.src()),name(&r.a));
             if r.kind=="move"{v.push_str(&format!(" → {} · {} {}\n{}: 1 {} = {} {}",name(&r.b),r.dst(),fmt(r.received(),r.dst()),label("成交汇率","Exchange rate"),r.src(),rfmt(f.deal),r.dst()));}
             else{v.push_str(&format!(" · {}",if en{self.label_en(&r.kind,&r.cat)}else{self.display(&r.kind,&r.cat)}));}
             if r.fee()>0{v.push_str(&format!("\n{}: {} {}",label("手续费（支出）","Fee (expense)"),r.src(),fmt(r.fee(),r.src())));}
             v.push_str(&format!("\n{}: {}",label("记账时汇率","Recorded rate"),if f.cny>0{format!("1 {} = {} CNY",r.src(),rfmt(f.cny))}else{label("未填写","Not entered")}));
             if !r.note.is_empty(){v.push_str(" · ");v.push_str(&r.note);}Some(v)}
          _=>None
        }
    }
}
/// Validate a public quote snapshot, preserving exact decimal tokens rather than parsing f64.
pub(super) fn feed(raw:&[u8],now_ms:i64)->Res<V>{
    use serde_json::value::RawValue;
    #[derive(Deserialize)]
    struct Feed{result:String,base_code:String,time_last_update_unix:i64,time_next_update_unix:i64,#[serde(default)]time_eol_unix:i64,
      #[serde(deserialize_with="unique_map")] rates:Map<String,Box<RawValue>>}
    ok(raw.len()<=131072,"行情响应过大")?;
    let f:Feed=serde_json::from_slice(raw).map_err(|_|"行情格式无效")?;
    let t=f.time_last_update_unix;let n=f.time_next_update_unix;
    ok(f.result=="success"&&f.base_code=="CNY"&&(f.time_eol_unix==0||f.time_eol_unix>now_ms/1000)&&t>=946684800&&t<=now_ms/1000+3600&&n>t&&n-t<=7*86400,"行情不完整或时间无效")?;
    let mut quotes=Map::new();
    for code in CODES {let token=f.rates.get(code).ok_or("行情不完整或时间无效")?.get();
      let v=rate(token)?;if code=="CNY"{ok(v==UNIT,"行情基准不匹配")?;}
      let inv=rounded(UNIT as i128*UNIT as i128,v as i128,MAX_RATE)?;ok(inv>0,"汇率精度不足")?;
      quotes.insert(code,rfmt(inv));
    }
    Ok(json!({"quotes":quotes,"published":t*1000,"next":n*1000}))
}
// Pure, bounded JNI operation; does not access the ledger, disk, or network.
pub(super) fn math(q:&V)->Res<V>{
    match s(q,"fn"){
        "inverse"=>{let v=rate(s(q,"rate"))?;let out=rounded(UNIT as i128*UNIT as i128,v as i128,MAX_RATE)?;ok(out>0,"汇率精度不足")?;Ok(json!({"rate":rfmt(out)}))}
        "normalize"=>Ok(json!({"rate":rfmt(rate(s(q,"rate"))?)})),
        "convert"=>{let a=s(q,"from");let b=s(q,"to");let qty=amount(s(q,"amount"),a,true)?;
            let v=convert(qty,a,b,rate(s(q,"fromRate"))?,rate(s(q,"toRate"))?)?;Ok(json!({"minor":v,"amount":fmt(v,b)}))}
        _=>Err("无法识别的操作".into())
    }
}
