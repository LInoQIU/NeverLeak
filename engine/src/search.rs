// Shared vocabulary for the editor, validation, filtering and batch preview.
use super::*;
use std::sync::OnceLock;
#[derive(Default)]
pub(super) struct Lexicon {
    pub picker: Vec<Choice>,
    children: Map<&'static str,Map<&'static str,Vec<&'static str>>>,
    aliases: Map<&'static str,Vec<(&'static str,&'static str,&'static str)>>,
}
pub(super) struct Choice {
    pub kind: &'static str,
    pub group: &'static str,
    pub section: &'static str,
    pub name: &'static str,
    pub keys: Vec<&'static str>,
}
pub(super) fn dictionary() -> &'static Lexicon {
    static LEX: OnceLock<Lexicon> = OnceLock::new();
    LEX.get_or_init(||{
        let mut d=Lexicon::default();
        for line in include_str!("categories.txt").lines().filter(|l| !l.trim().is_empty()) {
            let mut words=line.split_whitespace();
            let kind=words.next().unwrap();
            let group=words.next().unwrap();
            let sub=words.next().unwrap();
            let section=words.next().unwrap();
            let keys=words.clone().collect();
            let name=if sub=="-"{group}else{sub};
            d.picker.push(Choice{kind,group,section,name,keys});
            let children=d.children.entry(kind).or_default().entry(group).or_default();
            if sub!="-" {children.push(sub);}
            for w in words.skip(2).chain(std::iter::once(if sub=="-"{group}else{sub})){
                d.aliases.entry(w).or_default().push((kind,group,sub));
            }
        }
        d
    })
}
pub(super) fn catalog()->V {json!(dictionary().children)}
pub(super) fn parent(cat:&str)->&str {cat.split_once('·').map_or(cat,|x|x.0)}
pub(super) fn valid(kind:&str,cat:&str)->bool {
    let (group,sub)=cat.split_once('·').map_or((cat,None),|(a,b)|(a,Some(b)));
    dictionary().children.get(kind).and_then(|g|g.get(group))
        .is_some_and(|v|sub.is_none_or(|s|v.contains(&s)))
}
pub(super) fn fold(text:&str)->String {
    text.chars().map(|c|match c{
        '！'..='～'=>char::from_u32(c as u32-0xfee0).unwrap(),
        '−'=>'-', '　'=>' ', _=>c
    }).flat_map(char::to_lowercase).collect()
}
struct Term {
    text:String,
    amount:String,
    sign:i64,
    account_styles: Vec<u8>,
    rules:Vec<(&'static str,&'static str,&'static str)>,
}
pub(super) struct Query(Vec<Term>);
impl Query {
    pub fn new(text:&str,literal:bool,hidden:bool)->Self {
        let text=fold(text.trim());
        let words:Vec<_>=if text.is_empty(){vec![]}else if literal {vec![text.as_str()]}else{text.split_whitespace().collect()};
        Self(words.into_iter().map(|w|{
            let digits=w.trim_start_matches(['¥','￥']);
            let (sign,digits)=match digits.as_bytes().first(){
                Some(b'-')=>(-1,&digits[1..]),Some(b'+')=>(1,&digits[1..]),_=>(0,digits)
            };
            let mut amount=digits.trim_start_matches(['¥','￥']).replace(',',"");
            if hidden || !amount.bytes().any(|b|b.is_ascii_digit()) ||
                 !amount.bytes().all(|b|b.is_ascii_digit()||b==b'.'){amount.clear();}
            let rules=if literal {vec![]} else {dictionary().aliases.get(w).cloned().unwrap_or_default()};
            let account_styles = if literal {vec![]} else { match w {
                "微信"|"微信支付"|"wechat"|"wx" =>vec![0],
                "支付宝"|"支付寶"|"alipay"|"zfb"=>vec![6],
                "信用卡"|"贷记卡"=>vec![7],
                "银行卡"=>vec![1,3,7],
                "借记卡"|"储蓄卡"=>vec![1],
                "现金"|"现钞"=>vec![2],
                "钱包"=>vec![4],
                _=>vec![]
            }};
            Term{text:w.to_owned(),amount,sign,rules,account_styles}
        }).collect())
    }
    // None = excluded. Some(true) = at least one query term used an association.
    pub fn hit(&self,b:&Book,r:&Row,id:&str)->Option<bool>{
        if self.0.is_empty(){return Some(false)}
        let note=fold(&r.note);
        let account=|k:&str|b.lookup(k).map(|a|fold(&a.name)).unwrap_or_default();
        let a=account(&r.a);
        let other=if r.b.is_empty(){String::new()}else{account(&r.b)};
        let mut inferred=false;
        for term in &self.0 {
            let w=term.text.as_str();
            if r.cat.contains(w)||note.contains(w)||r.day.contains(w)||a.contains(w)||other.contains(w)
                || (!term.amount.is_empty()&&(term.sign==0||r.net(id).signum()==term.sign)
                       &&money(r.value).contains(&term.amount)){continue;}
            if !term.account_styles.is_empty() && [&r.a,&r.b].iter().any(|key|
                !key.is_empty() && b.lookup(key).is_some_and(|acc|term.account_styles.contains(&acc.style))) {
                inferred=true;
                continue;
            }
            let (group,detail)=r.cat.split_once('·').unwrap_or((&r.cat,""));
            if !term.rules.iter().any(|&(kind,target,child)|{
                if kind!=r.kind||target!=group{return false;}
                if child=="-"||child==detail{return true;}
                if !detail.is_empty() {return false;}
                // For unclassified legacy rows prefer concrete clues in the note.
                // Bound work by the note length, never scan the full dictionary per row.
                if let Some(known)=dictionary().aliases.get(note.as_str()){
                    if known.iter().any(|&(k,g,c)| k==kind&&g==group&&c==child){return true;}
                    if known.iter().any(|&(k,g,c)| k==kind&&g==group&&c!="-"&&c!=child){return false;}
                }
                group!="其他"
            }) {return None;}
            inferred=true;
        }
        Some(inferred)
    }
}
