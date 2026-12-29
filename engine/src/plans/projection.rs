use super::*;
impl Book {
    fn annual_estimate(&self, id: &str, p: &Plan, today: &str) -> Res<i64> {
        if p.status != "active" {
            return Ok(0);
        }
        let end = plan_math::after(today, 364)?.unwrap_or_else(|| "2199-12-31".into());
        let Some(mut i) = plan_math::first_on_or_after(&p.first, &p.unit, p.every, today)? else {
            return Ok(0);
        };
        i = i.max(p.floor).max(p.split_from);
        let mut total = 0;
        while let Some(d) = p.term(i)? {
            if d > end {
                break;
            }
            if !self.entries.contains_key(&occ_key(id, i)) {
                total += sum3(p.pieces(i)?)?;
            }
            i += 1;
        }
        Ok(total)
    }
    pub(crate) fn plan_preview(&self, q: &V) -> Res<V> {
        let p = self.as_draft(q)?;
        let id = s(q, "id");
        let today = s(q, "today");
        let mut slots = Vec::new();
        let mut from = p.floor.max(p.split_from);
        for _ in 0..24 {
            let Some((i, day)) = self.next_pending(id, &p, from)? else {
                break;
            };
            let parts = p.pieces(i)?;
            slots.push(json!({"index":i,"day":day,"principal":fx::fmt(parts[0],&p.currency),"fee":fx::fmt(parts[1],&p.currency),"interest":fx::fmt(parts[2],&p.currency),"amount":fx::fmt(sum3(parts)?,&p.currency)}));
            from = i + 1;
        }
        let last = if p.is_inst() {
            let i = p.count - 1;
            let a = p.pieces(i)?;
            json!({"index":i,"day":p.term(i)?,"amount":fx::fmt(sum3(a)?,&p.currency)})
        } else {
            V::Null
        };
        Ok(
            json!({"periods":slots,"last":last,"count":p.count,"annual":fx::fmt(self.annual_estimate(id,&p,today)?,&p.currency),"amount":fx::fmt(p.amount,&p.currency),"currency":p.currency,"icon":p.icon}),
        )
    }
    pub(crate) fn plan_view(&self, q: &V) -> Res<V> {
        let today = s(q, "today");
        ok(valid_date(today), "计划日期无效")?;
        let filter = s(q, "id");
        let end7 = plan_math::after(today, 6)?.unwrap_or_else(|| "2199-12-31".into());
        let end30 = plan_math::after(today, 29)?.unwrap_or_else(|| "2199-12-31".into());
        let mut accounts: Map<&str, i64> = self.accounts().map(|(id, _, a)| (id, a.base)).collect();
        let mut paid: Map<(&str, &str), i64> = Map::new();
        let year = &today[..4];
        let mut year_actual: Map<(&str, &str), i64> = Map::new();
        for (_, _, r) in self.rows() {
            if let Some(n) = accounts.get_mut(r.a.as_str()) {
                *n += r.native_net(&r.a);
            }
            if !r.b.is_empty() {
                if let Some(n) = accounts.get_mut(r.b.as_str()) {
                    *n += r.native_net(&r.b);
                }
            }
            if let Some(o) = &r.plan {
                *paid.entry((&o.pid, r.src())).or_default() += o.principal;
                if r.day.starts_with(year) {
                    *year_actual.entry((&o.pid, r.src())).or_default() += r.value;
                }
            }
        }
        let mut buckets: Map<&str, Map<String, i64>> = Map::new();
        let mut all = Vec::new();
        let mut due = Vec::new();
        let mut more = false;
        let mut auto_due = false;
        for (id, node, p) in self.plans() {
            if !filter.is_empty() && filter != id {
                continue;
            }
            let c = p.currency.as_str();
            let blocked = archived(q, &p.a);
            let active = p.status == "active";
            let next = if active {
                self.next_pending(id, p, 0)?
            } else {
                None
            };
            let next_cost = match next.as_ref() {
                Some((i, _)) => sum3(p.pieces(*i)?)?,
                None => 0,
            };
            let is_due = next.as_ref().is_some_and(|(_, day)| day.as_str() <= today);
            auto_due |= is_due && p.auto && !blocked;
            if is_due && !blocked {
                let mut at = next.clone();
                while let Some((i, day)) = at {
                    if day.as_str() > today {
                        break;
                    }
                    if due.len() >= MAX_DUE {
                        more = true;
                        break;
                    }
                    due.push(json!({"id":id,"name":p.name,"index":i,"day":day,"amount":fx::fmt(sum3(p.pieces(i)?)?,c),"currency":c,"auto":p.auto}));
                    at = self.next_pending(id, p, i + 1)?;
                }
            }
            if active && !blocked {
                let charges = buckets.entry(&p.a).or_default();
                if let Some(start) =
                    plan_math::first_on_or_after(&p.first, &p.unit, p.every, today)?
                {
                    let mut i = start.max(p.floor).max(p.split_from);
                    while let Some(day) = p.term(i)? {
                        if day > end30 {
                            break;
                        }
                        if !self.entries.contains_key(&occ_key(id, i)) {
                            *charges.entry(day).or_default() += sum3(p.pieces(i)?)?;
                        }
                        i += 1;
                    }
                }
            }
            let past = *paid.get(&(id, c)).unwrap_or(&0);
            let remaining = if p.is_inst() { p.amount - past } else { 0 };
            let n = next.as_ref().map_or(-1, |(i, _)| i64::from(*i));
            let mut v = json!({"id":id,"rev":node.rev,"name":p.name,"icon":p.icon,"kind":p.kind,"a":p.a,"accountName":self.lookup(&p.a).map_or("?",|a|a.name.as_str()),"currency":c,"cat":p.cat,"first":p.first,"unit":p.unit,"every":p.every,"count":p.count,"total":fx::fmt(p.amount,c),"amount":fx::fmt(p.amount,c),"fee":fx::fmt(p.fee,c),"interest":fx::fmt(p.interest,c),"auto":p.auto,"status":p.status,"archived":blocked,"nextIndex":n,"nextDue":next.as_ref().map_or("",|(_,d)|d.as_str()),"nextAmount":fx::fmt(next_cost,c),"paid":fx::fmt(past,c),"remaining":fx::fmt(remaining,c),"annual":fx::fmt(self.annual_estimate(id,p,today)?,c),"overdue":is_due});
            v["actualYear"] = json!(fx::fmt(*year_actual.get(&(id, c)).unwrap_or(&0), c));
            all.push(v);
        }
        all.sort_by(|l, r| {
            s(l, "name")
                .cmp(s(r, "name"))
                .then_with(|| s(l, "id").cmp(s(r, "id")))
        });
        due.sort_by(|l, r| {
            s(l, "day")
                .cmp(s(r, "day"))
                .then_with(|| s(l, "id").cmp(s(r, "id")))
        });
        let mut forecast = Vec::new();
        for (id, days) in buckets {
            let a = self.lookup(id).ok_or("未选择账户")?;
            let c = a.ccy();
            let base = accounts[id];
            for (window, end) in [(7, &end7), (30, &end30)] {
                let mut planned = 0;
                let mut first: Option<&str> = if base < 0 { Some(today) } else { None };
                for (d, n) in &days {
                    if d > end {
                        break;
                    }
                    planned += n;
                    if first.is_none() && base - planned < 0 {
                        first = Some(d);
                    }
                }
                forecast.push(json!({"a":id,"accountName":a.name,"currency":c,"days":window,"balance":fx::fmt(base,c),"planned":fx::fmt(planned,c),"shortfall":fx::fmt((planned-base).max(0),c),"firstShortfall":first}));
            }
        }
        Ok(json!({"plans":all,"due":due,"forecast":forecast,"moreDue":more,"autoDue":auto_due}))
    }
}
