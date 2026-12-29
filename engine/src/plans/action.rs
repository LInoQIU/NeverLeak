use super::*;
impl Book {
    pub(super) fn as_draft(&self, q: &V) -> Res<Plan> {
        let id = s(q, "id");
        ok(id_ok(id), "计划编号无效")?;
        let old = self.plan(id);
        let account = self.lookup(s(q, "a")).ok_or("请选择付款账户")?;
        let c = account.ccy();
        let kind = s(q, "kind");
        let first = s(q, "first");
        let today = s(q, "today");
        ok(valid_date(today) && valid_date(first), "计划日期无效")?;
        ok(!archived(q, s(q, "a")), "付款账户已归档，请选择其他账户")?;
        let mut p = Plan {
            name: s(q, "name").trim().into(),
            kind: kind.into(),
            a: s(q, "a").into(),
            cat: s(q, "cat").into(),
            currency: c.into(),
            first: first.into(),
            unit: s(q, "unit").into(),
            every: unsigned(q, "every")?,
            count: unsigned(q, "count")?,
            amount: fx::amount(s(q, "amount"), c, false)?,
            fee: nonnegative(q, "fee", c)?,
            interest: nonnegative(q, "interest", c)?,
            status: old.map_or("active", |x| x.status.as_str()).into(),
            auto: q["auto"].as_bool().unwrap_or(false),
            icon: q["icon"]
                .as_str()
                .or_else(|| old.map(|p| p.icon.as_str()))
                .unwrap_or("clock")
                .into(),
            floor: old.map_or(0, |p| p.floor),
            split_from: old.map_or(0, |p| p.split_from),
            charged: old.map_or([0; 3], |p| p.charged),
        };
        ok(self.valid_cat("out", &p.cat), "请选择有效支出分类")?;
        if let Some(o) = old {
            ok(
                matches!(o.status.as_str(), "active" | "paused"),
                "已结束的计划不可修改",
            )?;
            ok(o.kind == kind, "已有计划不能更改类型")?;
            let unspent = self.next_pending(id, o, 0)?;
            let economic = p.a != o.a
                || p.cat != o.cat
                || p.first != o.first
                || p.unit != o.unit
                || p.every != o.every
                || p.count != o.count
                || p.amount != o.amount
                || p.fee != o.fee
                || p.interest != o.interest;
            if economic
                && o.status == "active"
                && unspent.as_ref().is_some_and(|(_, d)| d.as_str() < today)
            {
                return Err("请先处理逾期期次或暂停计划，再调整未来条款".into());
            }
            let next = unspent.as_ref().map_or(o.count, |x| x.0);
            let used = o.floor > 0 || next > 0 || unspent.is_none();
            if used {
                ok(
                    p.first == o.first && p.unit == o.unit && p.every == o.every,
                    "已有处理记录，只能修改未来金额、账户或分类；更换周期请新建计划",
                )?;
                if p.is_inst() {
                    ok(p.currency == o.currency, "已处理的分期不能更改币种")?;
                }
            }
            if p.is_inst()
                && (p.count != o.count
                    || p.amount != o.amount
                    || p.fee != o.fee
                    || p.interest != o.interest)
            {
                ok(next < p.count, "新的总期数必须大于已处理的期数")?;
                p.split_from = next;
                p.charged = self.plan_totals(id, c);
            }
            if p.a != o.a {
                let next_day = if used {
                    unspent.as_ref().map(|(_, d)| d.as_str()).unwrap_or(today)
                } else {
                    first
                };
                ok(
                    next_day >= account.start.as_str(),
                    "待记期次早于新账户开始日",
                )?;
            } else if !used {
                ok(first >= account.start.as_str(), "首期不能早于账户开始日期")?;
            }
        } else {
            ok(first >= account.start.as_str(), "首期不能早于账户开始日期")?;
        }
        p.shape()?;
        Ok(p)
    }
    fn check_plan_rev(&self, id: &str, q: &V) -> Res<()> {
        if let Some(r) = q.get("expectedRev") {
            ok(
                r.as_str()
                    == Some(
                        self.entries
                            .get(&format!("p/{id}"))
                            .map_or("", |n| n.rev.as_str()),
                    ),
                "计划已变化，请重新打开",
            )?;
        }
        Ok(())
    }
    fn post_occurrence(
        &mut self,
        id: &str,
        p: &Plan,
        index: u32,
        day: &str,
        cost: [i64; 3],
        rate: &str,
        stamp: i64,
    ) -> Res<()> {
        let key = occ_key(id, index);
        ok(!self.entries.contains_key(&key), "该期次已处理")?;
        let value = sum3(cost)?;
        ok(value > 0, "期次金额必须大于零")?;
        let q =
            json!({"kind":"out","a":p.a,"amount":fx::fmt(value,&p.currency),"postingRate":rate});
        let (_, f) = fx::row_fields(self, &q)?;
        let origin = Origin {
            pid: id.into(),
            index,
            day: day.into(),
            principal: cost[0],
            fee: cost[1],
            interest: cost[2],
            settled: index == SETTLE,
        };
        let row = Row {
            a: p.a.clone(),
            b: String::new(),
            kind: "out".into(),
            cat: p.cat.clone(),
            value,
            day: day.into(),
            note: p.name.clone(),
            fx: f,
            plan: Some(origin),
        };
        self.put_plan_node(key, Item::R(row), stamp)
    }
    pub(crate) fn write_plan(&mut self, q: &V) -> Res<()> {
        let op = s(q, "op");
        let today = s(q, "today");
        ok(valid_date(today), "计划日期无效")?;
        let id = s(q, "id");
        let stamp = q["stamp"].as_i64().unwrap_or(0);
        if op == "planCatchUp" {
            let mut work = Vec::new();
            for (id, _, p) in self.plans() {
                if p.status != "active" || !p.auto || archived(q, &p.a) {
                    continue;
                }
                let mut from = 0;
                while work.len() < MAX_BATCH {
                    let Some((i, d)) = self.next_pending(id, p, from)? else {
                        break;
                    };
                    if d.as_str() > today {
                        break;
                    }
                    work.push((id.to_owned(), p.clone(), i, d, p.pieces(i)?));
                    from = i + 1;
                }
                if work.len() >= MAX_BATCH {
                    break;
                }
            }
            for (id, p, i, d, cost) in work {
                self.post_occurrence(&id, &p, i, &d, cost, "", stamp)?
            }
            return Ok(());
        }
        ok(id_ok(id), "计划编号无效")?;
        self.check_plan_rev(id, q)?;
        let key = format!("p/{id}");
        if op == "planSave" {
            ok(
                self.plan(id).is_some() || !self.entries.contains_key(&key),
                "不能重新使用已删除的计划编号",
            )?;
            let p = self.as_draft(q)?;
            self.version = self.version.max(5);
            return self.put_plan_node(key, Item::P(p), stamp);
        }
        let mut p = self.plan(id).ok_or("计划不存在")?.clone();
        let action = s(q, "action");
        match action {
            "pause" => {
                if p.status == "paused" {
                    return Ok(());
                }
                ok(p.status == "active", "已结束的计划不可暂停")?;
                p.status = "paused".into();
            }
            "resume" => {
                if p.status == "active" {
                    return Ok(());
                }
                ok(p.status == "paused", "已结束的计划不可恢复")?;
                ok(!archived(q, &p.a), "付款账户已归档，请先更换账户")?;
                let start = plan_math::first_on_or_after(&p.first, &p.unit, p.every, today)?
                    .unwrap_or(110000);
                p.floor = p.floor.max(if p.is_inst() {
                    start.min(p.count)
                } else {
                    start
                });
                p.status = "active".into();
            }
            "cancel" => {
                if p.status == "cancelled" {
                    return Ok(());
                }
                ok(p.status != "settled", "计划已经结清")?;
                p.status = "cancelled".into();
                p.auto = false;
            }
            "skip" | "post" => {
                let i = unsigned(q, "index")?;
                ok(i != SETTLE, "期次无效")?;
                if let Some(n) = self.entries.get(&occ_key(id, i)) {
                    match &n.data {
                        Some(Item::S(sk)) if sk.pid == id && sk.index == i && action == "skip" => {
                            return Ok(())
                        }
                        Some(Item::R(r))
                            if r.plan.as_ref().is_some_and(|o| o.pid == id && o.index == i)
                                && action == "post" =>
                        {
                            return Ok(())
                        }
                        _ => return Err("该期次已处理或删除".into()),
                    }
                }
                ok(
                    p.status == "active" && !archived(q, &p.a),
                    "计划已暂停、结束或账户已归档",
                )?;
                let (next, day) = self.next_pending(id, &p, 0)?.ok_or("没有待记期次")?;
                ok(
                    next == i && day.as_str() <= today,
                    "请先处理首个到期期次，未来期次不能入账",
                )?;
                if action == "post" {
                    return self.post_occurrence(id, &p, i, &day, p.pieces(i)?, s(q, "rate"), stamp);
                }
                return self.put_plan_node(
                    occ_key(id, i),
                    Item::S(Skipped {
                        pid: id.into(),
                        index: i,
                        day,
                    }),
                    stamp,
                );
            }
            "settle" => {
                if p.status == "settled" {
                    return Ok(());
                }
                ok(
                    p.is_inst()
                        && matches!(p.status.as_str(), "active" | "paused")
                        && !archived(q, &p.a),
                    "不能结清此计划",
                )?;
                let remaining = p.amount - self.plan_totals(id, &p.currency)[0];
                ok(remaining > 0, "没有剩余本金")?;
                let fee = nonnegative(q, "settlementFee", &p.currency)?;
                self.post_occurrence(
                    id,
                    &p,
                    SETTLE,
                    today,
                    [remaining, fee, 0],
                    s(q, "rate"),
                    stamp,
                )?;
                p.status = "settled".into();
                p.auto = false;
            }
            _ => return Err("未知计划操作".into()),
        }
        self.put_plan_node(key, Item::P(p), stamp)
    }
    // Removing an early settlement withdraws that booking, not the old schedule.
    pub(crate) fn note_deleted_settlement(&mut self, key: &str) -> Res<()> {
        let pid = match self.entries.get(key).and_then(|n| n.data.as_ref()) {
            Some(Item::R(r)) => r.plan.as_ref().filter(|o| o.settled).map(|o| o.pid.clone()),
            _ => None,
        };
        if let Some(id) = pid {
            if let Some(mut p) = self.plan(&id).cloned() {
                p.status = "cancelled".into();
                p.auto = false;
                self.put_plan_node(format!("p/{id}"), Item::P(p), 0)?;
            }
        }
        Ok(())
    }
}
