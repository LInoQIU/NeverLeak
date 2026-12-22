// Only associated search interprets actions. Literal queries stay untouched.
use super::Row;
#[derive(Clone,Copy,Debug,Eq,PartialEq)]
enum Target { Any,Meal,Campus,Bus,Metro,Transit,Fuel,Phone,Game,Water,Power,Gas }
use Target::*;
const ACTIONS:&[&str]=&["充值","儲值","储值","充钱","充錢","续充","首充","充款","充余额"];
const SUBJECTS:&[(Target,&[&str])]=&[
 (Meal,&["饭卡","餐卡","饭堂","食堂","飯卡","飯堂","膳食卡"]),
 (Campus,&["校园卡","校园一卡通","校園卡"]),
 (Bus,&["公交卡","公交","巴士卡"]),
 (Metro,&["地铁卡","地铁","地鐵卡","地鐵"]),
 (Transit,&["交通卡","交通一卡通"]),
 (Fuel,&["加油卡","油卡","加油"]),
 (Phone,&["手机话费","话费","手机费","話費","電話費","电话费"]),
 (Game,&["手游","游戏","网游","游戏点券","遊戲"]),
 (Water,&["水费","水表","水卡"]),
 (Power,&["电费","电表","电卡"]),
 (Gas,&["燃气","燃气费","燃气卡","煤气卡"]),
];
fn target(s:&str)->Option<Target>{
 if s=="手机"{return Some(Phone)}
 SUBJECTS.iter().find(|(_,names)|names.contains(&s)).map(|x|x.0)
}
pub(super) fn join(a:&str,b:&str)->bool{
 (ACTIONS.contains(&a)&&target(b).is_some())||(ACTIONS.contains(&b)&&target(a).is_some())
}
#[derive(Clone,Copy)]
pub(super) struct Intent { wanted:Target, first:bool }
impl Intent {
 pub(super) fn parse(word:&str)->Option<Self>{
  for &action in ACTIONS {
    if let Some(s)=word.strip_suffix(action).or_else(||word.strip_prefix(action)){
     return Some(Self{wanted:if s.is_empty(){Any}else{target(s)?},first:action=="首充"})
    }
  }
  let s=word.strip_prefix('充')?;
  if s=="手机"{return None}
  Some(Self{wanted:target(s)?,first:false})
 }
 // Identify an explicit action first. Keep an incidental payment method from
 // overriding an adjacent target, e.g. 用饭卡给公交卡充值.
 pub(super) fn hit(self,row:&Row,note:&str,destination:&str,word:&str)->Option<bool>{
  if row.kind=="in"||note.is_empty(){return None}
  let compact=note.split_whitespace().collect::<String>();
  let s=compact.as_str();
  if self.first&&!s.contains("首充"){return None}
  if !s.contains('充')&&!s.contains("储值")&&!s.contains("儲值"){return None}
  if ["退款","退回","冲正","撤销","失败","未成功","取消","退费","未充值","充值前","待充值","已退","没有","还没","准备","未到账","未完成","没充","待支付","预充计划","不充值","未能","未储值"].iter().any(|w|s.contains(w)){return None}
  let mut action=ACTIONS.iter().any(|w|s.contains(w));
  let mut direct=false;
  let mut matched=false;
  let mut mentioned=false;
  let mut other=false;
  for &(kind,names) in SUBJECTS{
   for &name in names {
    for (i,_) in s.match_indices(name){
     let before=&s[..i];let after=&s[i+name.len()..];
     let shorthand=before.ends_with('充');
     action|=shorthand;
     if shorthand||ACTIONS.iter().any(|w|before.ends_with(w)||after.starts_with(w)){
      direct=true;
      matched|=kind==self.wanted;
     }
     mentioned|=kind==self.wanted;
     other|=kind!=self.wanted;
    }
   }
  }
  if !action{return None}
  let inferred=!note.contains(word);
  if self.wanted==Any{return Some(inferred)}
  if direct{return matched.then_some(inferred)}
  if s.contains("手机充值")||s.contains("充值手机"){return (self.wanted==Phone).then_some(inferred)}
  if mentioned||other{return (mentioned&&!other).then_some(inferred)}
  // A generic note like "充值" can use the receiving account, never the payer.
  if row.kind=="move" {
    return SUBJECTS.iter().any(|(kind,names)|*kind==self.wanted&&names.iter().any(|n|destination.contains(n))).then_some(true)
  }
  let tags=row.cat.split_once('·')?.1;
  let service=match self.wanted{
    Phone=>"手机话费",Game=>"游戏",Water=>"水费",Power=>"电费",Gas=>"燃气费",Transit=>"交通卡",Fuel=>"加油",_=>return None,
  };
  tags.split('、').any(|c|c==service).then_some(true)
 }
}
