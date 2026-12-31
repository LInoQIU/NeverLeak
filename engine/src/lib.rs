//! Local-first book. Android owns disk transactions. A candidate stays private until
//! the authenticated file has been written and read back successfully.
#![cfg_attr(not(any(target_os = "android", test)), allow(dead_code))]
use serde::{Deserialize, Serialize};
use serde_json::{json, Value as V};
use sha2::{Digest, Sha256};
use std::collections::{BTreeMap as Map, BTreeSet as Set};
type Res<T> = Result<T, String>;
const LIMIT: i64 = 999_999_999_999;
const MAX_FILE: usize = 48 * 1024 * 1024;
const OUT: [&str; 12] = [
    "餐饮", "交通", "购物", "居家", "数字服务", "娱乐", "健康", "学习", "校园", "人情", "旅行", "其他",
];
const IN: [&str; 7] = ["工资", "奖金", "理财", "兼职", "红包", "退款", "其他"];
fn ok(cond: bool, msg: &str) -> Res<()> {
    if cond {
        Ok(())
    } else {
        Err(msg.to_owned())
    }
}
fn s<'a>(v: &'a V, key: &str) -> &'a str {
    v[key].as_str().unwrap_or("")
}
fn bytes<T: Serialize>(v: &T) -> Res<Vec<u8>> {
    serde_json::to_vec(v).map_err(|_| "账本编码失败".into())
}
fn id_ok(id: &str) -> bool {
    (1..=40).contains(&id.len())
        && id
            .bytes()
            .all(|b| b.is_ascii_lowercase() || b.is_ascii_digit())
}
fn valid_date(d: &str) -> bool {
    let p = d.as_bytes();
    if p.len() != 10
        || p[4] != 45
        || p[7] != 45
        || !p
            .iter()
            .enumerate()
            .all(|(i, b)| i == 4 || i == 7 || b.is_ascii_digit())
    {
        return false;
    }
    let y = d[..4].parse::<i32>().unwrap_or(0);
    let m = d[5..7].parse::<usize>().unwrap_or(0);
    let n = d[8..].parse::<u8>().unwrap_or(0);
    let leap = y % 4 == 0 && (y % 100 != 0 || y % 400 == 0);
    (1900..=2199).contains(&y)
        && m > 0
        && m <= 12
        && n > 0
        && n <= [
            0,
            31,
            if leap { 29 } else { 28 },
            31,
            30,
            31,
            30,
            31,
            31,
            30,
            31,
            30,
            31,
        ][m]
}
fn month_ok(m: &str) -> bool {
    m.len() == 7 && valid_date(&format!("{m}-01"))
}
fn cents(raw: &str, signed: bool) -> Res<i64> {
    let raw = raw.trim();
    let neg = raw.starts_with('-');
    let a = if neg { &raw[1..] } else { raw };
    let (w, f) = a.split_once('.').unwrap_or((a, ""));
    ok(
        (signed || !neg)
            && w.len() <= 10
            && f.len() <= 2
            && (!w.is_empty() || !f.is_empty())
            && w.bytes().chain(f.bytes()).all(|b| b.is_ascii_digit()),
        "金额最多 10 位整数、2 位小数",
    )?;
    let value = w.parse::<i64>().unwrap_or(0) * 100
        + f.parse::<i64>().unwrap_or(0) * if f.len() == 1 { 10 } else { 1 };
    ok(signed || value > 0, "金额必须大于 0")?;
    Ok(if neg { -value } else { value })
}
fn money(n: i64) -> String {
    format!(
        "{}{}.{:02}",
        if n < 0 { "-" } else { "" },
        n.unsigned_abs() / 100,
        n.unsigned_abs() % 100
    )
}
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(deny_unknown_fields)]
struct Account {
    name: String,
    base: i64,
    start: String,
    style: u8,
    #[serde(default, skip_serializing_if = "Vec::is_empty")]
    networks: Vec<String>,
    #[serde(default,skip_serializing_if="String::is_empty")] currency:String,
    #[serde(default,skip_serializing_if="fx::zero",rename="openingRate")] open_rate:i64,
}
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
#[serde(deny_unknown_fields)]
struct Row {
    a: String,
    b: String,
    kind: String,
    cat: String,
    value: i64,
    day: String,
    note: String,
    #[serde(default,skip_serializing_if="Option::is_none")] fx:Option<fx::Leg>,
    #[serde(default,skip_serializing_if="Option::is_none")] plan:Option<plans::Origin>,
}
#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize)]
enum Item {
    A(Account),
    R(Row),
    B(i64),
    C(library::Category),
    P(plans::Plan),
    S(plans::Skipped),
}
#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(deny_unknown_fields)]
struct Node {
    // Revision ancestry is local to a record. No wall clock or device ordering.
    rev: String,
    #[serde(default, skip_serializing_if = "Set::is_empty")]
    past: Set<String>,
    order: i64,
    data: Option<Item>,
}
impl Node {
    fn new(key: &str, data: Option<Item>, order: i64, past: Set<String>) -> Res<Self> {
        let rev = Self::digest(key, &data, &past)?;
        Ok(Self {
            rev,
            data,
            order,
            past,
        })
    }
    fn digest(key: &str, data: &Option<Item>, past: &Set<String>) -> Res<String> {
        let hash = Sha256::digest(bytes(&(key, data, past))?);
        let mut out = String::with_capacity(32);
        use std::fmt::Write;
        for x in &hash[..16] {
            let _ = write!(out, "{x:02x}");
        }
        Ok(out)
    }
    fn lineage(&self) -> Set<String> {
        let mut p = self.past.clone();
        p.insert(self.rev.clone());
        p
    }
    fn joint(&self, key: &str, remote: &Self, use_remote: bool) -> Res<Self> {
        let mut p = self.lineage();
        p.extend(remote.lineage());
        let winner = if use_remote { remote } else { self };
        Self::new(key, winner.data.clone(), winner.order, p)
    }
}
// Map deserializers normally keep only the last repeated key. That could
// silently discard a booking, or change a legacy amount before validation.
fn unique_map<'de, D, T>(deserializer: D) -> Result<Map<String, T>, D::Error>
where
    D: serde::Deserializer<'de>,
    T: Deserialize<'de>,
{
    struct Unique<T>(std::marker::PhantomData<T>);
    impl<'de, T: Deserialize<'de>> serde::de::Visitor<'de> for Unique<T> {
        type Value = Map<String, T>;
        fn expecting(&self, f: &mut std::fmt::Formatter<'_>) -> std::fmt::Result {
            f.write_str("object with unique fields")
        }
        fn visit_map<A: serde::de::MapAccess<'de>>(
            self,
            mut fields: A,
        ) -> Result<Self::Value, A::Error> {
            let mut out = Map::new();
            while let Some((key, val)) = fields.next_entry::<String, T>()? {
                if out.insert(key, val).is_some() {
                    return Err(serde::de::Error::custom("duplicate key"));
                }
            }
            Ok(out)
        }
    }
    deserializer.deserialize_map(Unique(std::marker::PhantomData))
}

#[derive(Deserialize)]
#[serde(transparent)]
struct LegacyRecord(#[serde(deserialize_with = "unique_map")] Map<String, V>);

#[derive(Debug, Clone, Serialize, Deserialize)]
#[serde(deny_unknown_fields)]
struct Book {
    version: u8,
    hidden: bool,
    #[serde(deserialize_with = "unique_map")]
    entries: Map<String, Node>,
}
#[derive(Deserialize)]
#[serde(deny_unknown_fields)]
struct Legacy {
    version: u8,
    hidden: bool,
    accounts: Vec<LegacyRecord>,
    rows: Vec<LegacyRecord>,
    #[serde(deserialize_with = "unique_map")]
    budgets: Map<String, i64>,
}
fn old<T: serde::de::DeserializeOwned>(record: LegacyRecord) -> Res<(String, T)> {
    let mut v = V::Object(record.0.into_iter().collect());
    let id = s(&v, "id").to_string();
    ok(id_ok(&id), "旧版记录编号无效")?;
    if let Some(m) = v.as_object_mut() {
        m.remove("id");
    }
    Ok((
        id,
        serde_json::from_value(v).map_err(|_| "旧版记录字段不完整")?,
    ))
}
impl Book {
    fn new() -> Self {
        Self {
            version: 2,
            hidden: false,
            entries: Map::new(),
        }
    }
    fn decode(raw: &[u8]) -> Res<Self> {
        ok(
            !raw.is_empty() && raw.len() <= MAX_FILE,
            "文件为空或超出 48 MiB",
        )?;
        let raw = raw.strip_prefix(&[239, 187, 191]).unwrap_or(raw);
        #[derive(Deserialize)]
        struct Header {
            version: u64,
        }
        let head: Header = serde_json::from_slice(raw).map_err(|_| "无法识别账本或文件已损坏")?;
        let book = match head.version {
            1 => {
                let old_book: Legacy = serde_json::from_slice(raw)
                    .map_err(|_| "旧版文件字段不匹配，请导出完整备份")?;
                ok(old_book.version == 1, "版本异常")?;
                let mut b = Self::new();
                b.hidden = old_book.hidden;
                let mut add = |key: String, item: Item| -> Res<()> {
                    let node = Node::new(&key, Some(item), b.entries.len() as i64, Set::new())?;
                    ok(b.entries.insert(key, node).is_none(), "备份含重复编号")
                };
                for entry in old_book.accounts {
                    let (id, a) = old::<Account>(entry)?;
                    add(format!("a/{id}"), Item::A(a))?
                }
                for entry in old_book.rows {
                    let (id, r) = old::<Row>(entry)?;
                    add(format!("r/{id}"), Item::R(r))?
                }
                for (m, v) in old_book.budgets {
                    add(format!("b/{m}"), Item::B(v))?
                }
                b
            }
            2 | 3 | 4 | 5 => serde_json::from_slice(raw).map_err(|_| "备份字段不匹配或数据不完整")?,
            v => {
                return Err(format!(
                    "暂不支持账本版本 {v}。请先升级应用，原账本未变动。"
                ))
            }
        };
        book.validate(true)?;
        Ok(book)
    }
    fn lookup(&self, id: &str) -> Option<&Account> {
        match self.entries.get(&format!("a/{id}"))?.data.as_ref()? {
            Item::A(a) => Some(a),
            _ => None,
        }
    }
    fn rows(&self) -> impl Iterator<Item = (&str, &Node, &Row)> {
        self.entries.iter().filter_map(|(k, n)| match &n.data {
            Some(Item::R(r)) => Some((&k[2..], n, r)),
            _ => None,
        })
    }
    fn accounts(&self) -> impl Iterator<Item = (&str, &Node, &Account)> {
        self.entries.iter().filter_map(|(k, n)| match &n.data {
            Some(Item::A(a)) => Some((&k[2..], n, a)),
            _ => None,
        })
    }
    fn validate(&self, digest: bool) -> Res<()> {
        ok(
            matches!(self.version, 2 | 3 | 4 | 5) && self.entries.len() <= 250000,
            "版本或记录数量超出支持范围",
        )?;
        self.validate_library()?;
        if self.version >= 5 {self.validate_plans()?;}
        let mut names = Set::new();
        let mut ids = Set::new();
        let mut amount = 0i128;
        for (k, n) in &self.entries {
            let (ty, id) = k.split_once('/').ok_or("缺少记录编号")?;
            ok(
                match ty {
                    "a" | "r" => id_ok(id) && ids.insert(id),
                    "p" => self.version>=5 && id_ok(id),
                    "b" => month_ok(id),
                    "c" => !id.is_empty(),
                    _ => false,
                },
                "记录编号重复或格式不合法",
            )?;
            if digest {
                ok(
                    n.past
                        .iter()
                        .all(|x| x.len() == 32 && x.bytes().all(|b| b.is_ascii_hexdigit()))
                        && !n.past.contains(&n.rev)
                        && Node::digest(k, &n.data, &n.past)? == n.rev,
                    "备份的版本记录损坏",
                )?;
            }
            match &n.data {
                Some(Item::A(a)) => {
                    ok(card_networks::valid(a.style,&a.networks) && (a.networks.is_empty() || self.version>=3),
                       "无效的卡组织设置")?;
                    ok(
                        ty == "a"
                            && a.style < 8
                            && valid_date(&a.start)
                            && (-LIMIT..=LIMIT).contains(&a.base),
                        "账户日期、余额或类型无效",
                    )?;
                    ok(
                        !a.name.trim().is_empty()
                            && a.name.trim() == a.name
                            && a.name.encode_utf16().count() <= 28
                            && !a.name.chars().any(char::is_control),
                        "账户名须为 1 至 28 个字符",
                    )?;
                    ok(
                        names.insert(a.name.to_lowercase()),
                        &format!(
                            "已有名为「{}」的不同账户。请先改名，避免重复计算余额。",
                            a.name
                        ),
                    )?;
                    ok(fx::known(a.ccy()) && a.currency!="CNY" && (a.currency.is_empty() && a.open_rate==0 || !a.currency.is_empty() && self.version>=4 && (0..=9_999_999_999_999_999).contains(&a.open_rate)),"账户币种或期初汇率无效")?;
                    amount += i128::from(a.base).abs();
                    if !a.currency.is_empty() && a.open_rate>0 {amount+=fx::convert(a.base,a.ccy(),"CNY",a.open_rate,fx::UNIT)?.abs()as i128;}
                }
                Some(Item::P(_)) => ok(self.version>=5 && ty=="p","计划编号无效")?,
                Some(Item::S(_)) => ok(self.version>=5 && ty=="r","计划期次无效")?,
                Some(Item::C(_)) => ok(ty=="c","分类编号无效")?,
                Some(Item::B(v)) => ok(ty == "b" && (1..=LIMIT).contains(v), "预算金额无效")?,
                Some(Item::R(r)) => {
                    ok(
                        ty == "r" && (r.plan.is_none() || self.version>=5)
                            && valid_date(&r.day)
                            && (1..=LIMIT).contains(&r.value)
                            && r.note.encode_utf16().count() <= 100,
                        "流水日期、金额或备注无效",
                    )?;
                    ok(
                        match r.kind.as_str() {
                            "out" => r.b.is_empty() && self.valid_cat("out",&r.cat),
                            "in" => r.b.is_empty() && self.valid_cat("in",&r.cat),
                            "move" => !r.b.is_empty() && r.a != r.b && r.cat == "转账",
                            _ => false,
                        },
                        "转账账户重复或流水分类不匹配",
                    )?;
                    for id in [&r.a, &r.b] {
                        if id.is_empty() {
                            ok(!r.a.is_empty(), "未选择账户")?;
                            continue;
                        }
                        let a = self
                            .lookup(id)
                            .ok_or("该账户仍有关联流水，不能删除。请保留账户或先移走关联流水。")?;
                        ok(
                            r.day >= a.start,
                            &format!(
                                "「{}」从 {} 起记，不能包含 {} 的流水",
                                a.name, a.start, r.day
                            ),
                        )?;
                    }
                    amount += fx::validate_row(self,r)?
                }
                None => {}
            }
        }
        ok(amount <= 8_000_000_000_000_000, "累计金额超出范围")
    }
    fn edit(&mut self, q: &V) -> Res<()> {
        let id = s(q, "id");
        let op = s(q, "op");
        let day = s(q, "day");
        let today = s(q, "today");
        ok(valid_date(today), "请检查系统日期")?;
        if op == "hide" {
            self.hidden = !self.hidden;
            return Ok(());
        }
        if matches!(op, "planSave"|"planAction"|"planCatchUp"){self.write_plan(q)?; return self.validate(false)}
        let (key, data) = match op {
            "category" => (format!("c/{}/{}",s(q,"kind"),id), Some(Item::C(serde_json::from_value(q["item"].clone()).map_err(|_|"分类设置无效")?))),
            "categoryDelete" => (self.unused_category(s(q,"kind"),id)?, None),
            "categoryMerge" => return self.migrate_category(q),
            "categoryOrder" => return self.category_order(q),
            "account" => {
                ok(day <= today, "开始日期不能晚于今天")?;
                let style=q["style"].as_u64().and_then(|x|u8::try_from(x).ok()).ok_or("请选择账户类型")?;
                let networks=card_networks::input(q, style, self.lookup(id))?;
                let (currency,base,open_rate)=fx::account_fields(self,id,q)?;
                (
                    format!("a/{id}"),
                    Some(Item::A(Account {
                        name: s(q, "name").trim().to_string(),
                        base,currency,open_rate,
                        start: day.into(),
                        style, networks,
                    })),
                )
            }
            "row" => {
                ok(day <= today, "不能记录未来的流水")?;
                let (value,fx)=fx::row_fields(self,q)?;
                let existing=self.entries.get(&format!("r/{id}")).and_then(|n|n.data.as_ref());
                let original=match existing{Some(Item::R(r))=>r.plan.as_ref().map(|p|(r,p)),_=>None};
                if self.version >= 5 && id.len()==35 && id.strip_prefix("p52").is_some_and(|tail|tail.bytes().all(|c|c.is_ascii_hexdigit())) && !matches!(existing,Some(Item::R(_))){return Err("该编号保留给计划期次".into())}
                if let Some((r,_))=original{ok(s(q,"a")==r.a && day==r.day && s(q,"kind")==r.kind && value==r.value,"已入账期次不能改账户、日期或金额，可调整备注、分类或历史汇率")?;}
                (
                    format!("r/{id}"),
                    Some(Item::R(Row {
                        a: s(q, "a").into(),
                        b: s(q, "b").into(),
                        kind: s(q, "kind").into(),
                        cat: s(q, "cat").into(),
                        value,fx,plan:original.map(|(_,p)|p.clone()),
                        day: day.into(),
                        note: s(q, "note").trim().into(),
                    })),
                )
            }
            "budget" => (
                format!("b/{id}"),
                Some(Item::B(cents(s(q, "amount"), false)?)),
            ),
            "delete" if !id.starts_with("c/") && !id.starts_with("p/") => (id.to_string(), None),
            _ => return Err("无法识别的操作".into()),
        };
        if data.is_none() { self.note_deleted_settlement(&key)?; }
        let prior = self.entries.get(&key);
        if data.is_none() {
            ok(
                prior.and_then(|x| x.data.as_ref()).is_some(),
                "该条记录已删除",
            )?
        }
        if let Some(n) = prior {
            if n.data == data {
                return Ok(());
            }
        }
        let stamp = prior
            .map(|n| n.order)
            .unwrap_or(q["stamp"].as_i64().unwrap_or_default());
        let n = Node::new(
            &key,
            data,
            stamp,
            prior.map(Node::lineage).unwrap_or_default(),
        )?;
        if matches!(&n.data,Some(Item::A(a)) if !a.networks.is_empty()) {self.version=self.version.max(3);}
        if matches!(&n.data,Some(Item::A(a)) if !a.currency.is_empty())||matches!(&n.data,Some(Item::R(r)) if r.fx.is_some()){self.version=self.version.max(4);}
        self.entries.insert(key, n);
        self.validate(false)
    }
}
mod sync;
mod view;
mod search;
mod picker;
mod library;
mod locale;
mod card_networks;
mod fx;
mod plans;
mod plan_math;
mod csv_export;
mod stats53;

#[derive(Default)]
struct Engine {
    live: Option<Book>,
    staged: Option<Book>,
}
impl Engine {
    fn exec(&mut self, q: &V, body: &[u8]) -> Res<Vec<u8>> {
        let op = s(q, "op");
        if op == "load" {
            let book = if body.is_empty() && q["fresh"] == true {
                Book::new()
            } else {
                Book::decode(body)?
            };
            let result = bytes(&book)?;
            ok(result.len() <= MAX_FILE, "迁移后的账本超过容量限制")?;
            self.live = Some(book);
            self.staged = None;
            return Ok(result);
        }
        if op == "commit" {
            self.live = Some(self.staged.take().ok_or("没有待提交的变动")?);
            return Ok(Vec::new());
        }
        if op == "abort" {
            self.staged = None;
            return Ok(Vec::new());
        }
        if op == "clear" {
            *self = Self::default();
            return Ok(Vec::new());
        }
        let book = self.live.as_ref().ok_or("请重新打开账本")?;
        if op=="formatTransition" {return bytes(&json!({"live":book.version,"next":self.staged.as_ref().map_or(book.version,|n|n.version)}));}
        let next = match op {
            "csvPage" => return bytes(&csv_export::page(book,q)?),
            "stats53" | "stats53Rows" => return bytes(&book.stats53(q)?),
            "planView" => return bytes(&book.plan_view(q)?),
            "planPreview" => return bytes(&book.plan_preview(q)?),
            "categoryPreview" => return bytes(&book.impact(q)?),
            "pickCategory" => return bytes(&book.pick(q)),
            "view" => return bytes(&book.view(q)?),
            "batchTotals" | "batchPreview" | "batchDelete" => {
                let mut keys = Vec::new();
                let report = book.filtered_view(q, Some(&mut keys))?;
                if op != "batchDelete" {
                    return bytes(&report);
                }
                ok(report["proof"] == q["proof"], "选中流水已变化，请重新核对")?;
                let mut out = book.clone();
                for key in keys {
                    out.note_deleted_settlement(&key)?;
                    let n = out.entries.get_mut(&key).ok_or("未找到选中流水")?;
                    *n = Node::new(&key, None, n.order, n.lineage())?;
                }
                out.validate(false)?;
                out
            }
            "check" => {
                Book::decode(body)?;
                return Ok(Vec::new());
            }
            "preview" | "apply" => {
                let remote = Book::decode(body)?;
                let today = s(q, "today");
                if valid_date(today) {
                    ok(
                        !remote.accounts().any(|(_, _, a)| a.start.as_str() > today)
                            && !remote.rows().any(|(_, _, r)| r.day.as_str() > today),
                        "备份含未来日期，请核对两台设备的日期后重试",
                    )?;
                }
                let (out, report) = book.reconcile(&remote, q, op == "preview")?;
                if op == "preview" {
                    return bytes(&report);
                }
                out
            }
            _ => {
                let mut out = book.clone();
                out.edit(q)?;
                out
            }
        };
        let result = bytes(&next)?;
        ok(result.len() <= MAX_FILE, "账本已达 48 MiB，请先导出备份")?;
        self.staged = Some(next);
        Ok(result)
    }
}
#[cfg(target_os = "android")]
mod android {
    use super::*;
    use jni::{
        objects::{JByteArray, JClass},
        sys::jbyteArray,
        JNIEnv,
    };
    use std::sync::Mutex;
    static ENGINE: Mutex<Engine> = Mutex::new(Engine {
        live: None,
        staged: None,
    });
    #[no_mangle]
    pub extern "system" fn Java_app_neverleak_android_Core_call(
        mut env: JNIEnv,
        _: JClass,
        request: JByteArray,
        body: JByteArray,
    ) -> jbyteArray {
        let run = || -> Res<Vec<u8>> {
            let raw = env.convert_byte_array(request).map_err(|_| "内存不足")?;
            let message: V = serde_json::from_slice(&raw).map_err(|_| "请求无效")?;
            if s(&message,"op")=="fxMath"{return bytes(&fx::math(&message)?);}
            let payload = env.convert_byte_array(body).map_err(|_| "文件读取失败")?;
            if s(&message,"op")=="fxFeed"{return bytes(&fx::feed(&payload,message["now"].as_i64().unwrap_or(0))?);}
            ENGINE
                .lock()
                .map_err(|_| "请重新启动")?
                .exec(&message, &payload)
        };
        match run() {
            Ok(out) => env
                .byte_array_from_slice(&out)
                .map(|a| a.into_raw())
                .unwrap_or(std::ptr::null_mut()),
            Err(msg) => {
                let _ = env.throw_new("java/lang/IllegalArgumentException", msg);
                std::ptr::null_mut()
            }
        }
    }
}
#[cfg(test)]
mod tests;
