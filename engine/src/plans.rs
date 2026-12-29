//! Local scheduled expenses. Occurrences share the normal row revision key.
use super::*;
mod action;
mod projection;
const SETTLE: u32 = u32::MAX;
const MAX_PLANS: usize = 2048;
const MAX_BATCH: usize = 32;
const MAX_DUE: usize = 64;

#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(deny_unknown_fields)]
pub(super) struct Plan {
    pub(super) name: String,
    pub(super) kind: String,
    pub(super) a: String,
    pub(super) cat: String,
    pub(super) currency: String,
    pub(super) first: String,
    pub(super) unit: String,
    pub(super) every: u32,
    pub(super) count: u32,
    pub(super) amount: i64,
    pub(super) fee: i64,
    pub(super) interest: i64,
    pub(super) status: String,
    pub(super) auto: bool,
    pub(super) icon: String,
    // After resume, missed slots before floor stay suppressed on every device.
    pub(super) floor: u32,
    // Scheduled amendments only change future undisbursed installments.
    pub(super) split_from: u32,
    pub(super) charged: [i64; 3],
}
#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(deny_unknown_fields)]
pub(super) struct Origin {
    pub(super) pid: String,
    pub(super) index: u32,
    pub(super) day: String,
    pub(super) principal: i64,
    pub(super) fee: i64,
    pub(super) interest: i64,
    pub(super) settled: bool,
}
#[derive(Clone, Debug, PartialEq, Eq, Serialize, Deserialize)]
#[serde(deny_unknown_fields)]
pub(super) struct Skipped {
    pub(super) pid: String,
    pub(super) index: u32,
    pub(super) day: String,
}

pub(super) fn occ_id(pid: &str, index: u32) -> String {
    use std::fmt::Write;
    let mut hash = Sha256::new();
    hash.update(b"neverleak/plan/occurrence/v1\0");
    hash.update(pid.as_bytes());
    hash.update([0]);
    hash.update(index.to_be_bytes());
    let mut out = String::from("p52");
    for x in &hash.finalize()[..16] {
        write!(out, "{x:02x}").unwrap()
    }
    out
}
fn occ_key(id: &str, i: u32) -> String {
    format!("r/{}", occ_id(id, i))
}
fn unsigned(q: &V, n: &str) -> Res<u32> {
    q[n].as_u64()
        .and_then(|x| u32::try_from(x).ok())
        .ok_or_else(|| "计划期数或间隔无效".into())
}
fn nonnegative(q: &V, key: &str, ccy: &str) -> Res<i64> {
    let raw = s(q, key).trim();
    if raw.is_empty() {
        return Ok(0);
    }
    let n = fx::amount(raw, ccy, true)?;
    ok((0..=LIMIT).contains(&n), "费用不能为负或超出上限")?;
    Ok(n)
}
fn archived(q: &V, id: &str) -> bool {
    q["archived"]
        .as_array()
        .is_some_and(|arr| arr.iter().any(|v| v.as_str() == Some(id)))
}
fn sum3(a: [i64; 3]) -> Res<i64> {
    let n = a.into_iter().map(i128::from).sum::<i128>();
    ok(n >= 0 && n <= i128::from(LIMIT), "计划金额超出上限")?;
    Ok(n as i64)
}
impl Plan {
    fn is_inst(&self) -> bool {
        self.kind == "installment"
    }
    fn term(&self, i: u32) -> Res<Option<String>> {
        if i == SETTLE || self.is_inst() && i >= self.count {
            return Ok(None);
        }
        plan_math::due(&self.first, &self.unit, self.every, i)
    }
    fn pieces(&self, i: u32) -> Res<[i64; 3]> {
        if !self.is_inst() {
            return Ok([self.amount, 0, 0]);
        }
        ok(i >= self.split_from && i < self.count, "期次不在可调整范围")?;
        let t = [self.amount, self.fee, self.interest];
        let mut r = [0; 3];
        for k in 0..3 {
            r[k] = plan_math::part(
                t[k] - self.charged[k],
                self.count - self.split_from,
                i - self.split_from,
            )?
        }
        Ok(r)
    }
    fn shape(&self) -> Res<()> {
        ok(
            matches!(self.kind.as_str(), "subscription" | "installment")
                && matches!(
                    self.status.as_str(),
                    "active" | "paused" | "cancelled" | "settled"
                ),
            "计划类型或状态无效",
        )?;
        ok(
            matches!(
                self.icon.as_str(),
                "clock" | "list" | "wallet" | "music" | "film" | "digital" | "star"
            ),
            "计划图标无效",
        )?;
        ok(
            !self.name.trim().is_empty()
                && self.name.trim() == self.name
                && self.name.encode_utf16().count() <= 60
                && !self.name.chars().any(char::is_control),
            "计划名称须为 1 至 60 个字符",
        )?;
        ok(
            id_ok(&self.a)
                && fx::known(&self.currency)
                && valid_date(&self.first)
                && self.floor <= 110000,
            "计划账户、币种或日期无效",
        )?;
        plan_math::due(&self.first, &self.unit, self.every, 0)?;
        let all = [self.amount, self.fee, self.interest];
        ok(
            self.amount > 0 && all.iter().all(|n| (0..=LIMIT).contains(n)),
            "计划金额无效",
        )?;
        sum3(all)?;
        if self.is_inst() {
            ok(
                (1..=600).contains(&self.count)
                    && self.split_from < self.count
                    && self.floor <= self.count,
                "分期期数无效",
            )?;
            ok(
                self.charged
                    .iter()
                    .zip(all.iter())
                    .all(|(used, total)| *used >= 0 && used <= total)
                    && self.amount - self.charged[0] >= i64::from(self.count - self.split_from),
                "分期本金不足以分配至每一期",
            )?;
            ok(self.term(self.count - 1)?.is_some(), "末期超出日期范围")?;
        } else {
            ok(
                self.count == 0
                    && self.fee == 0
                    && self.interest == 0
                    && self.split_from == 0
                    && self.charged == [0; 3]
                    && self.status != "settled",
                "订阅计划字段无效",
            )?;
        }
        Ok(())
    }
}
impl Book {
    pub(super) fn plan(&self, id: &str) -> Option<&Plan> {
        match self.entries.get(&format!("p/{id}"))?.data.as_ref()? {
            Item::P(p) => Some(p),
            _ => None,
        }
    }
    pub(super) fn plans(&self) -> impl Iterator<Item = (&str, &Node, &Plan)> {
        self.entries
            .range("p/".to_string().."p0".to_string())
            .filter_map(|(k, n)| {
                if let Some(Item::P(p)) = &n.data {
                    Some((&k[2..], n, p))
                } else {
                    None
                }
            })
    }
    pub(super) fn validate_plans(&self) -> Res<()> {
        ok(self.plans().count() <= MAX_PLANS, "计划数量超出上限")?;
        let mut paid: Map<&str, i128> = Map::new();
        for (key, n) in &self.entries {
            match &n.data {
                Some(Item::P(p)) => {
                    let pid = key
                        .strip_prefix("p/")
                        .filter(|x| id_ok(x))
                        .ok_or("计划编号无效")?;
                    p.shape()?;
                    if p.status == "settled" {
                        ok(self.entries.get(&occ_key(pid,SETTLE)).and_then(|x|x.data.as_ref()).is_some_and(|x|matches!(x,Item::R(r) if r.plan.as_ref().is_some_and(|o|o.settled))),"结清流水缺失，请核对同步选择")?;
                    }
                    ok(
                        key.starts_with("p/") && self.valid_cat("out", &p.cat),
                        "计划分类无效",
                    )?;
                    let a = self.lookup(&p.a).ok_or("该账户仍有关联计划，不能删除")?;
                    ok(a.ccy() == p.currency, "计划账户币种不匹配")?;
                    if matches!(p.status.as_str(), "active" | "paused") {
                        if let Some((_, day)) = self.next_pending(pid, p, 0)? {
                            ok(day >= a.start, "未处理期次早于账户开始日，请先处理计划")?;
                        }
                    }
                }
                Some(Item::S(sk)) => {
                    let p = self.plan(&sk.pid).ok_or("跳过记录缺少所属计划")?;
                    ok(
                        sk.index != SETTLE
                            && p.term(sk.index)?.as_ref() == Some(&sk.day)
                            && key == &occ_key(&sk.pid, sk.index),
                        "跳过期次无效",
                    )?;
                }
                Some(Item::R(r)) if r.plan.is_some() => {
                    let o = r.plan.as_ref().unwrap();
                    let p = self.plan(&o.pid).ok_or("流水缺少所属计划")?;
                    ok(
                        key == &occ_key(&o.pid, o.index)
                            && o.settled == (o.index == SETTLE)
                            && o.day == r.day
                            && r.kind == "out"
                            && r.b.is_empty()
                            && o.principal > 0
                            && o.fee >= 0
                            && o.interest >= 0
                            && sum3([o.principal, o.fee, o.interest])? == r.value,
                        "计划流水与期次不一致",
                    )?;
                    if o.settled {
                        ok(
                            p.is_inst() && p.status == "settled" && o.interest == 0,
                            "结清流水或计划状态无效",
                        )?;
                    } else {
                        ok(
                            p.term(o.index)?.as_ref() == Some(&o.day),
                            "计划流水日期与期次不符",
                        )?;
                    }
                    if p.is_inst() {
                        ok(r.src() == p.currency, "已入账的分期不能切换币种")?;
                        *paid.entry(&o.pid).or_default() += i128::from(o.principal);
                    }
                }
                _ => {}
            }
        }
        for (id, n) in paid {
            ok(
                n <= i128::from(self.plan(id).unwrap().amount),
                "已入账本金超过计划总额，请核对结清和同步选择",
            )?
        }
        Ok(())
    }
    fn put_plan_node(&mut self, key: String, item: Item, stamp: i64) -> Res<()> {
        let prior = self.entries.get(&key);
        if prior.is_some_and(|n| n.data.as_ref() == Some(&item)) {
            return Ok(());
        }
        let n = Node::new(
            &key,
            Some(item),
            prior.map_or(stamp, |x| x.order),
            prior.map(Node::lineage).unwrap_or_default(),
        )?;
        self.entries.insert(key, n);
        Ok(())
    }
    fn next_pending(&self, id: &str, p: &Plan, from: u32) -> Res<Option<(u32, String)>> {
        let mut i = from.max(p.floor).max(p.split_from);
        while let Some(day) = p.term(i)? {
            let key = occ_key(id, i);
            match self.entries.get(&key).and_then(|n| n.data.as_ref()) {
                Some(Item::R(r))
                    if !r.plan.as_ref().is_some_and(|o| o.pid == id && o.index == i) =>
                {
                    return Err("期次编号与已有流水冲突".into())
                }
                Some(Item::S(k)) if k.pid != id || k.index != i => {
                    return Err("期次编号冲突".into())
                }
                _ => {}
            }
            if !self.entries.contains_key(&key) {
                return Ok(Some((i, day)));
            }
            i = i.checked_add(1).ok_or("计划期数超出范围")?;
        }
        Ok(None)
    }
    fn plan_totals(&self, id: &str, ccy: &str) -> [i64; 3] {
        let mut sum = [0; 3];
        for (_, _, r) in self.rows() {
            if let Some(o) = &r.plan {
                if o.pid == id && r.src() == ccy {
                    sum[0] += o.principal;
                    sum[1] += o.fee;
                    sum[2] += o.interest
                }
            }
        }
        sum
    }
}
