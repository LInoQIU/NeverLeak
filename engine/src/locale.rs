//! Presentation helpers only. Nothing here is serialized into a ledger, revision, or sync file.
use super::*;
use std::sync::OnceLock;
struct Words { english: Map<&'static str,&'static str>, keys: Map<String,Vec<&'static str>> }
fn words()->&'static Words {
    static WORDS:OnceLock<Words>=OnceLock::new();
    WORDS.get_or_init(||{
        let mut english=Map::new();let mut keys:Map<String,Vec<&'static str>>=Map::new();
        for (k,v) in include_str!("category-en.tsv").lines().filter_map(|s|s.split_once('\t')){
            english.insert(k,v);keys.entry(v.to_ascii_lowercase()).or_default().push(k);
        } Words{english,keys}
    })
}
pub(super) fn exact_keys(s:&str)->Option<&'static Vec<&'static str>>{words().keys.get(s)}
pub(super) fn english(s:&str)->&str{words().english.get(s).copied().unwrap_or(s)}
impl Book {
    fn display_piece<'a>(&'a self,kind:&str,path:&'a str)->&'a str {
        let leaf=path.split_once('·').map_or(path,|(_,v)|v);
        let shown=self.label(kind,path);
        if !leaf.starts_with('@') && shown==leaf {english(leaf)}else{shown}
    }
    pub(super) fn label_en(&self,kind:&str,path:&str)->String {
        let group=search::parent(path);
        let mut out=self.display_piece(kind,group).to_owned();
        if let Some((_,detail))=path.split_once('·'){
            let tags=detail.split('、').map(|t|self.display_piece(kind,&format!("{group}·{t}")).to_owned()).collect::<Vec<_>>();
            out.push_str(" · ");out.push_str(&tags.join(", "));
        } out
    }
    pub(super) fn english_hit(&self,r:&Row,keys:&[&str])->bool {
        let group=search::parent(&r.cat);
        let is=|path:&str|{let leaf=path.split_once('·').map_or(path,|(_,v)|v);
            !leaf.starts_with('@') && keys.contains(&leaf) && self.label(&r.kind,path)==leaf};
        is(group) || r.cat.split_once('·').is_some_and(|(_,detail)|detail.split('、').any(|t|is(&format!("{group}·{t}"))))
    }
    pub(super) fn category_details(&self,kind:&str,path:&str,c:&library::Category,en:bool)->String {
        let tr=|zh:&'static str,eng:&'static str|if en{eng}else{zh};
        let title=if en{self.label_en(kind,path)}else{self.display(kind,path)};
        let name=if kind=="in"{tr("收入分类","Income category")}else{tr("支出分类","Expense category")};
        let hidden=if c.hidden{tr("（已隐藏）"," (hidden)")}else{""};
        let default=tr("默认","Default");let none=tr("未设置","Not set");
        let alias=if c.alias.trim().is_empty(){none}else{&c.alias};
        let rank=if c.rank==0 || c.rank==i32::MAX as u32 || c.rank==u32::MAX{tr("默认顺序","Default order").to_owned()}else{c.rank.to_string()};
        let icon=match c.icon.as_str(){""=>default,"wallet"=>tr("钱包","Wallet"),"star"=>tr("星星","Star"),"target"=>tr("靶心","Target"),"clock"=>tr("时钟","Clock"),name=>if en{english(name)}else{name}};
        let color=if c.color==0{default.to_owned()}else{format!("#{:06X}",c.color&0xffffff)};
        format!("{name}: {title}{hidden}\n{}: {alias}\n{}: {rank}\n{}: {icon}\n{}: {color}",tr("搜索别名","Search aliases"),tr("排列顺序","Order"),tr("图标","Icon"),tr("颜色","Color"))
    }
    pub(super) fn describe_en(&self,k:&str)->String {self.sync_origin_caption(k,self.describe_en_base(k),true)}
    fn describe_en_base(&self,k:&str)->String {
        if let Some(s)=self.fx_description(k,true){return s}
        let account=|id:&str|self.lookup(id).map_or("Unknown account",|a|a.name.as_str());
        match self.entries.get(k).and_then(|e|e.data.as_ref()){
            Some(Item::A(a))=>format!("{} · {}{}\nFrom {} · Opening CNY {}",a.name,
                ["WeChat","Debit card","Cash","Passbook","Wallet","Other","Alipay","Credit card"][a.style as usize],card_networks::description(&a.networks,true),a.start,money(a.base)),
            Some(Item::R(r))=>{
                let kind=match r.kind.as_str(){"in"=>"Income","out"=>"Expense",_=>"Transfer"};
                let category=if r.kind=="move"{String::new()}else{format!(" · {}",self.label_en(&r.kind,&r.cat))};
                let to=if r.b.is_empty(){String::new()}else{format!(" → {}",account(&r.b))};
                let memo=if r.note.is_empty(){String::new()}else{format!(" · {}",r.note)};
                format!("{} · {kind}{category} · {}CNY {}\n{}{to}{memo}",r.day,match r.kind.as_str(){"in"=>"+","out"=>"−",_=>""},money(r.value),account(&r.a))
            }
            Some(Item::P(p))=>self.sync_plan_caption(p,true),
            Some(Item::S(x))=>self.sync_skip_caption(x,true),
            Some(Item::C(c))=>{let (kind,path)=k[2..].split_once('/').unwrap();
                self.category_details(kind,path,c,true)}
            Some(Item::B(v))=>format!("{} budget · CNY {}",&k[2..],money(*v)),
            None=>"Deleted".to_owned(),
        }
    }
}
