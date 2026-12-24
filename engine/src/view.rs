use super::*;
// Book-wide cash flow and account movement are distinct when a transfer is selected.
#[derive(Default, Clone, Copy, Serialize)]
struct Totals {
    count: usize,
    expense: i64,
    income: i64,
    moves: usize,
    transfer: i64,
    net: i64,
    change: i64,
}

impl Totals {
    fn record(&mut self, row: &Row, account: &str) {
        self.count += 1;
        match row.kind.as_str() {
            "out" => self.expense += row.value,
            "in" => self.income += row.value,
            _ => {
                self.moves += 1;
                self.transfer += row.value;
            }
        }
        self.net = self.income - self.expense;
        self.change += row.net(account);
    }
}

impl Row {
    pub(super) fn involves(&self, id: &str) -> bool {
        id.is_empty() || self.a == id || self.b == id
    }
    pub(super) fn net(&self, id: &str) -> i64 {
        match self.kind.as_str() {
            "in" => self.value,
            "out" => -self.value,
            _ if id.is_empty() => 0,
            _ if id == self.a => -self.value,
            _ => self.value,
        }
    }
}
impl Book {
    pub(super) fn view(&self, q: &V) -> Res<V> {
        self.filtered_view(q, None)
    }
    // Selection and display share the exact same predicate, before pagination.
    pub(super) fn filtered_view(&self, q: &V, selection: Option<&mut Vec<String>>) -> Res<V> {
        let month = s(q, "month");
        ok(month_ok(month), "月份无效")?;
        let id = s(q, "filter");
        let ty = s(q, "kind");
        let cat = s(q, "category");
        let search = search::Query::new(s(q,"q"), q["literal"]==true, self.hidden);
        let mut related = 0usize;
        let all = q["all"] == true;
        let on_day = s(q, "onDay");
        ok(on_day.is_empty() || (!all && valid_date(on_day) && on_day.starts_with(month)),
           "单日筛选与月份不符")?;
        let today = s(q, "today");
        let elapsed = if !valid_date(today) || month > &today[..7] {
            0
        } else if month == &today[..7] {
            today[8..].parse::<i64>().unwrap_or(0)
        } else {
            (28..=31).rev().find(|n| valid_date(&format!("{month}-{n}"))).unwrap_or(0)
        };
        let mut spent_to_date = 0i64;
        let mut daily = (q["daily"] == true).then(|| [Totals::default(); 31]);
        let offset = q["offset"].as_u64().unwrap_or(0).min(250000) as usize;
        let limit = q["limit"].as_u64().unwrap_or(50).min(100) as usize;
        let mut balance: Map<&str, i64> = self.accounts().map(|(id, _, a)| (id, a.base)).collect();
        let mut chosen = Vec::new();
        let (mut exp, mut inc) = (0i64, 0i64);
        let mut categories: Map<&str, i64> = Map::new();
        let mut history = [[0i64; 2]; 6];
        let mut delta = [0i64; 31];
        let mut start = 0i64;
        let mut net = 0;
        let mut expense = 0;
        let mut income = 0;
        let num =
            |d: &str| d[..4].parse::<i32>().unwrap_or(0) * 12 + d[5..7].parse::<i32>().unwrap_or(0);
        let current = num(month);
        let mut account_list: Vec<_> = self.accounts().collect();
        account_list.sort_by_key(|(_, n, _)| n.order);
        for (_, _, a) in &account_list {
            if &a.start[..7] < month {
                start += a.base
            } else if a.start.starts_with(month) {
                delta[a.start[8..].parse::<usize>().unwrap_or(1) - 1] += a.base
            }
        }
        for (key, n, r) in self.rows() {
            let v = r.value;
            let sign = r.net("");
            let m = &r.day[..7];
            if let Some(x) = balance.get_mut(r.a.as_str()) {
                *x += r.net(&r.a)
            }
            if !r.b.is_empty() {
                if let Some(x) = balance.get_mut(r.b.as_str()) {
                    *x += v
                }
            }
            if m < month {
                start += sign
            }
            if m == month {
                let day = r.day[8..].parse::<usize>().unwrap_or(1) - 1;
                delta[day] += sign;
                if let Some(ref mut list) = daily { list[day].record(r, ""); }
                if sign < 0 {
                    if (day as i64) < elapsed {
                        spent_to_date += v;
                    }
                    exp += v
                } else if sign > 0 {
                    inc += v
                }
                if (q["metric"] == "in" && sign > 0) || (q["metric"] != "in" && sign < 0) {
                    *categories.entry(search::parent(&r.cat)).or_default() += v;
                }
            }
            let ago = current - num(m);
            if (0..6).contains(&ago) && sign != 0 {
                history[5 - ago as usize][usize::from(sign > 0)] += v
            }
            if (!all && m != month)
                || (!on_day.is_empty() && r.day != on_day)
                || !r.involves(id)
                || !ty.is_empty() && ty != r.kind
                || !search::matches(cat, &r.cat)
            {
                continue;
            }
            let Some(inferred)=search.hit(self,r,id) else {continue};
            related+=usize::from(inferred);
            net += r.net(id);
            if sign < 0 {
                expense += v
            } else if sign > 0 {
                income += v
            }
            chosen.push((key, n, r, inferred))
        }
        if let Some(keys) = selection {
            let ids = q["ids"].as_array().ok_or("未选择流水")?;
            let mut marks = Set::new();
            for v in ids {
                let id = v.as_str().ok_or("无效流水编号")?;
                ok(id_ok(id) && marks.insert(id), "流水编号异常")?;
            }
            let inverse = q["inverse"].as_bool().ok_or("请选择流水")?;
            let mut totals = Totals::default();
            let only_totals = q["op"] == "batchTotals";
            let by_day = only_totals && q["byDay"] == true;
            let mut grouped: Map<&str, Totals> = Map::new();
            let mut digest = Sha256::new();
            // Different searches can intentionally resolve to identical record IDs.
            digest.update(bytes(&(month, on_day, id, ty, cat, all, s(q,"q"), q["literal"]==true, inverse))?);
            let mut associated=0;
            for (row_id, node, row, inferred) in chosen {
                if marks.remove(row_id) != inverse {
                    associated+=usize::from(inferred);
                    totals.record(row, id);
                    if by_day { grouped.entry(&row.day).or_default().record(row, id); }
                    if only_totals { continue; }
                    keys.push(format!("r/{row_id}"));
                    digest.update(node.rev.as_bytes());
                }
            }
            ok(marks.is_empty() && totals.count > 0 && q["count"].as_u64() == Some(totals.count as u64),
               "流水或筛选范围已变化，请重新选择")?;
            if by_day {
                let days: Vec<_> = grouped.into_iter().rev().collect();
                return Ok(json!({"days": days, "totals": totals}));
            }
            if only_totals { return Ok(json!(totals)); }
            return Ok(json!({"totals":totals,"related":associated,"moves":totals.moves, "proof":format!("{:x}",digest.finalize())}));
        }
        // The overview needs only a few of the most recent rows. Partition
        // before sorting so a large history is not fully sorted for every tab.
        let matches = chosen.len();
        let end = (offset + limit).min(matches);
        if end < matches {
            chosen.select_nth_unstable_by(end, |(k, a, x, _), (h, b, y, _)| {
                (&y.day, b.order, h).cmp(&(&x.day, a.order, k))
            });
        }
        chosen[..end].sort_unstable_by(|(k, a, x, _), (h, b, y, _)| {
            (&y.day, b.order, h).cmp(&(&x.day, a.order, k))
        });
        // Group only dates displayed on this page, but include every matching row
        // on those dates, including the part before or after a page boundary.
        let mut groups: Map<&str, Totals> = Map::new();
        if q["groups"] == true && offset < end {
            for (_, _, row, _) in &chosen[offset..end] {
                groups.entry(&row.day).or_default();
            }
            for (_, _, row, _) in &chosen {
                if let Some(total) = groups.get_mut(row.day.as_str()) { total.record(row, id); }
            }
        }
        chosen.truncate(end);
        let rows: Vec<V> = chosen
            .iter()
            .skip(offset)
            .take(limit)
            .map(|(id_, _, r, inferred)| {
                let mut x = json!(r);
                x["related"]=json!(inferred);
                x["id"] = json!(id_);
                x["net"] = json!(r.net(id));
                x
            })
            .collect();
        let mut breakdown: Vec<_> = categories.iter().map(|(k, v)| (*k, *v)).collect();
        breakdown.sort_by_key(|x| std::cmp::Reverse(x.1));
        let accounts: Vec<V> = account_list
            .into_iter()
            .map(|(key, _, a)| {
                let mut x = json!(a);
                x["id"] = json!(key);
                x["balance"] = json!(balance[key]);
                x
            })
            .collect();
        let budget = match self
            .entries
            .get(&format!("b/{month}"))
            .and_then(|n| n.data.as_ref())
        {
            Some(Item::B(v)) => *v,
            _ => 0,
        };
        let average = (elapsed > 0).then(|| (spent_to_date + elapsed / 2) / elapsed);
        let mut end = start;
        let curve = delta.map(|d| {
            end += d;
            end
        });
        Ok(
            json!({"hidden":self.hidden,"total":balance.values().sum::<i64>(),"accounts":accounts,
   "elapsedDays":elapsed,"dailyAverage":average,"budget":budget,"exp":exp,"inc":inc,"surplus":inc-exp,"categories":breakdown,"history":history,
   "groups":groups,"daily":daily,"curve":curve,"opening":start,"rows":rows,"matches":matches,"net":net,"income":income,"expense":expense,
   "rowCount":self.rows().count(),"related":related,"library":self.library(),"catalog":search::catalog(),"outCats":OUT,"inCats":IN}),
        )
    }
}
