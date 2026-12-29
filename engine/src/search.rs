// Shared vocabulary for the editor, validation, filtering and batch preview.
use super::*;
mod funding;
use std::sync::OnceLock;
#[derive(Default)]
pub(super) struct Lexicon {
    pub picker: Vec<Choice>,
    children: Map<&'static str,Map<&'static str,Vec<&'static str>>>,
    aliases: Map<String,Vec<(&'static str,&'static str,&'static str)>>,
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
            let mut keys:Vec<_>=words.clone().collect();
            // Editor shortcuts only. A category is not evidence of a top-up.
            keys.extend_from_slice(match (kind,sub) {
                ("out","手机话费") => &["充话费","充手机费","手机充值","话费充值"][..],
                ("out","水费") => &["水表充值","水费充值"],
                ("out","电费") => &["电费充值","电表充值"],
                ("out","燃气费") => &["燃气充值"],
                ("out","游戏") => &["游戏充值","首充","手游充值"],
                _=>&[],
            });
            let name=if sub=="-"{group}else{sub};
            d.picker.push(Choice{kind,group,section,name,keys});
            let children=d.children.entry(kind).or_default().entry(group).or_default();
            if sub!="-" {children.push(sub);}
            for w in words.skip(2).chain(std::iter::once(if sub=="-"{group}else{sub})){
                d.aliases.entry(fold(w)).or_default().push((kind,group,sub));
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
        .is_some_and(|v|sub.is_none_or(|s| {
            let mut seen = [""; 3];
            for (i, name) in s.split('、').enumerate() {
                if i >= seen.len() || !v.contains(&name) || seen[..i].contains(&name) {
                    return false;
                }
                seen[i] = name;
            }
            true
        }))
}

// A selection is a union, never a join: one row contributes its value once.
pub(super) fn matches(filter: &str, cat: &str) -> bool {
    if filter.is_empty() || filter == cat || filter == parent(cat) { return true; }
    match (filter.split_once('·'), cat.split_once('·')) {
        (Some((a, wanted)), Some((b, tags))) if a == b =>
            wanted.split('、').any(|w| tags.split('、').any(|t| t == w)),
        _ => false,
    }
}
pub(super) fn fold(text:&str)->String {
    text.chars().map(|c|match c{
        '！'..='～'=>char::from_u32(c as u32-0xfee0).unwrap(),
        '−'=>'-', '　'=>' ', _=>c
    }).flat_map(char::to_lowercase).collect()
}
type Rule = (&'static str, &'static str, &'static str);

// A qualified or comma-separated expression constrains a single record.
// Only parse recognized category words. Don't split money or free-form notes.
struct CategoryExpr {
    group: String,
    terms: Vec<Vec<Rule>>,
}
impl CategoryExpr {
    fn parse(word: &str) -> Option<Self> {
        if !word.contains(['·', '、', ',']) { return None; }
        let (group, tail) = word.split_once('·').unwrap_or(("", word));
        if !group.is_empty() && !dictionary().children.values().any(|m| m.contains_key(group)) {
            return None;
        }
        if word.starts_with('·') || tail.contains('·') { return None; }
        let mut terms = Vec::new();
        for tag in tail.split(['、', ',']) {
            let rules = dictionary().aliases.get(tag)?;
            if terms.len() == 3 { return None; }
            let filtered: Vec<_> = rules.iter().copied().filter(|&(_, g, t)|
                group.is_empty() || (group == g && t != "-")).collect();
            if filtered.is_empty() { return None; }
            terms.push(filtered);
        }
        Some(Self { group: group.to_owned(), terms })
    }

    fn matches(&self, kind: &str, group: &str, details: &str) -> bool {
        (self.group.is_empty() || group == self.group) && self.terms.iter().all(|rules|
            rules.iter().any(|&(k, g, tag)| kind == k && group == g &&
                (tag == "-" || details.split('、').any(|t| t == tag))))
    }
}

struct Term {
    text:String,
    amount:String,
    sign:i64,
    account_styles: Vec<u8>,
    rules: Vec<Rule>,
    expr: Option<CategoryExpr>,
    topup: Option<funding::Intent>,
}
pub(super) struct Query(Vec<Term>,bool, Option<(&'static Vec<&'static str>,String)>);
impl Query {
    pub fn new(text:&str,literal:bool,hidden:bool)->Self {
        let text=fold(text.trim());
        // Preserve literal searches. In associated mode allow the displayed AI label.
        let text=if !literal && text.contains("ai ") {
            text.split_whitespace().collect::<Vec<_>>().join(" ").replace("ai 服务","ai服务")
        } else {text};
        let words:Vec<_>=if text.is_empty(){vec![]}else if literal {vec![text.as_str()]}else{text.split_whitespace().collect()};
        let mut queries = Vec::with_capacity(words.len());
        let mut parts = words.into_iter().peekable();
        while let Some(first) = parts.next() {
            let joined;
            let w = if !literal && parts.peek().is_some_and(|&next| funding::join(first, next)) {
                joined = format!("{}{}", first, parts.next().unwrap());
                joined.as_str()
            } else { first };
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
                "银行卡"=>vec![1,7],
                "借记卡"|"储蓄卡"=>vec![1],
                "现金"|"现钞"=>vec![2],
                "存折"=>vec![3],
                "钱包"=>vec![4],
                _=>vec![]
            }};
            let expr = if literal { None } else { CategoryExpr::parse(w) };
            let topup = if literal {None} else {funding::Intent::parse(w)};
            queries.push(Term{text:w.to_owned(),amount,sign,rules,account_styles,expr,topup});
        }
        // Exact displayed English category names supplement, but never replace, original text matches.
        // Independent of display language, so changing languages does not alter a batch selection.
        let translated=if literal || text.is_empty() || !text.is_ascii(){None}else{
            locale::exact_keys(&text).map(|keys|(keys,text.clone()))};
        Self(queries,literal,translated)
    }
    // None = excluded. Some(true) = at least one query term used an association.
    pub fn hit(&self,b:&Book,r:&Row,id:&str)->Option<bool>{
        if self.0.is_empty(){return Some(false)}
        let note=fold(&r.note);
        let account=|k:&str|b.lookup(k).map(|a|fold(&a.name)).unwrap_or_default();
        let a=account(&r.a);
        let other=if r.b.is_empty(){String::new()}else{account(&r.b)};
        let (group, detail) = r.cat.split_once('·').unwrap_or((&r.cat, ""));
        let shown=fold(&b.display(&r.kind,&r.cat));
        if let Some((keys,whole))=&self.2 {
            if b.english_hit(r,keys) {
                return Some(!(note.contains(whole) || a.contains(whole) || other.contains(whole) || shown.contains(whole)));
            }
        }
        let mut inferred=false;
        for term in &self.0 {
            let w=term.text.as_str();
            if let Some(intent) = term.topup {
                inferred |= intent.hit(r, &note, &other, w)?;
                continue;
            }
            // A known word must not match the middle of another tag. Free text
            // and explicit literal mode keep the original substring semantics.
            let raw_category = if term.expr.is_some() {
                shown==w
            } else if term.rules.is_empty() {
                shown.contains(w)
            } else {
                shown.split(['·','、']).any(|tag|tag==w)
            };
            let contains = |text:&str| {
                if matches!(w,"ai"|"api") && !term.rules.is_empty() {
                    text.match_indices(w).any(|(i,_)|
                        !text[..i].ends_with(|c:char| c.is_ascii_alphanumeric()) &&
                        !text[i+w.len()..].starts_with(|c:char| c.is_ascii_alphanumeric()))
                } else {text.contains(w)}
            };
            if raw_category||contains(&note)||r.day.contains(w)||contains(&a)||contains(&other)
                || (!term.amount.is_empty()&&(term.sign==0||r.net(id).signum()==term.sign)
                       &&(fx::fmt(r.value,r.src()).contains(&term.amount)||r.fx.is_some()&&r.kind=="move"&&(fx::fmt(r.received(),r.dst()).contains(&term.amount)||r.fee()>0&&fx::fmt(r.fee(),r.src()).contains(&term.amount)))){continue;}
            if !self.1 && b.alias_hit(&r.kind,&r.cat,w){ inferred=true;continue; }
            if !term.account_styles.is_empty() && [&r.a,&r.b].iter().any(|key|
                !key.is_empty() && b.lookup(key).is_some_and(|acc|term.account_styles.contains(&acc.style))) {
                inferred=true;
                continue;
            }
            if let Some(expr) = &term.expr {
                if !expr.matches(&r.kind, group, detail) { return None; }
                inferred = true;
                continue;
            }
            if !term.rules.iter().any(|&(kind,target,child)|{
                if kind!=r.kind||target!=group{return false;}
                if child=="-" || detail.split('、').any(|tag|tag==child) {return true;}
                if !detail.is_empty() {return false;}
                // For unclassified legacy rows prefer concrete clues in the note.
                // Bound work by the note length, never scan the full dictionary per row.
                if let Some(known)=dictionary().aliases.get(note.as_str()){
                    if known.iter().any(|&(k,g,c)| k==kind&&g==group&&c==child){return true;}
                    if known.iter().any(|&(k,g,c)| k==kind&&g==group&&c!="-"&&c!=child){return false;}
                }
                // General meal queries keep the older broad fallback. A shop name
                // must not pull in every uncategorized meal or unrelated purchase.
                // Only the documented legacy takeaway fallback remains.
                // A generic meal alone never proves a specific coffee or snack.
                child=="外卖" &&
                    matches!(w, "外卖"|"点餐"|"订餐"|"叫餐"|"送餐"|"订外卖"|"点外卖"|"叫外卖"|"外賣")
            }) {return None;}
            inferred=true;
        }
        Some(inferred)
    }
}
