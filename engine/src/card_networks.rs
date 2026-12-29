//! Optional card-network IDs, independent of account style and of the device-only institution icon.
use super::*;

// Stable order avoids distinct revisions for two equivalent selections made in a different order.
pub(super) const IDS:[&str;8]=["unionpay","visa","mastercard","jcb","amex","discover","diners","maestro"];
const EN:[&str;8]=["UnionPay","Visa","Mastercard","JCB","American Express","Discover","Diners Club","Maestro"];
const ZH:[&str;8]=["银联","Visa","万事达","JCB","美国运通","发现卡","大来","Maestro"];
fn rank(s:&str)->Option<usize>{IDS.iter().position(|id|*id==s)}
fn card(style:u8)->bool{matches!(style,1|7)}
pub(super) fn valid(style:u8,ids:&[String])->bool{
    ids.is_empty() || (card(style) && ids.len()<=2 && ids.iter().all(|id|rank(id).is_some())
        && (ids.len()<2 || ids[0]!=ids[1]))
}
pub(super) fn input(q:&V,style:u8,old:Option<&Account>)->Res<Vec<String>>{
    let mut ids:Vec<String> =match q.get("networks") {
        Some(v)=>serde_json::from_value(v.clone()).map_err(|_|"无效的卡组织设置")?,
        None if card(style)=>old.map_or_else(Vec::new,|a|a.networks.clone()),
        None=>Vec::new(),
    };
    ok(valid(style,&ids),"无效的卡组织设置")?;
    ids.sort_by_key(|s|rank(s).unwrap());
    Ok(ids)
}
pub(super) fn description(ids:&[String],en:bool)->String{
    if ids.is_empty(){return String::new()}
    let names=if en{&EN}else{&ZH};
    let labels:Vec<_>=ids.iter().filter_map(|id|rank(id).map(|i|names[i])).collect();
    format!(" · {}",labels.join(" / "))
}
