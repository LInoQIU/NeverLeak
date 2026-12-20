use super::*;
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
        let month = s(q, "month");
        ok(month_ok(month), "月份无效")?;
        let id = s(q, "filter");
        let ty = s(q, "kind");
        let cat = s(q, "category");
        let w = s(q, "q").trim().to_lowercase();
        // The UI formats numbers with comma groups and a typographic minus.
        // Keep unmodified text for category, account, date and note matches.
        let (direction, digits) = match w.chars().next() {
            Some(ch @ ('−' | '-')) => (-1, &w[ch.len_utf8()..]),
            Some('+') => (1, &w[1..]),
            _ => (0, w.as_str())
        };
        let normalized = digits.replace(',', "");
        let search_value = !self.hidden && !normalized.is_empty()
            && normalized.bytes().all(|x| x.is_ascii_digit()||x==b'.');
        let all = q["all"] == true;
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
                delta[r.day[8..].parse::<usize>().unwrap_or(1) - 1] += sign;
                if sign < 0 {
                    exp += v
                } else if sign > 0 {
                    inc += v
                }
                if (q["metric"] == "in" && sign > 0) || (q["metric"] != "in" && sign < 0) {
                    *categories.entry(&r.cat).or_default() += v;
                }
            }
            let ago = current - num(m);
            if (0..6).contains(&ago) && sign != 0 {
                history[5 - ago as usize][usize::from(sign > 0)] += v
            }
            if (!all && m != month)
                || !r.involves(id)
                || !ty.is_empty() && ty != r.kind
                || !cat.is_empty() && cat != r.cat
            {
                continue;
            }
            if !w.is_empty()
                && ![&r.cat, &r.note, &r.day]
                    .iter()
                    .any(|x| x.to_lowercase().contains(&w))
                && ![&r.a, &r.b].iter().any(|x| {
                    self.lookup(x)
                        .is_some_and(|a| a.name.to_lowercase().contains(&w))
                })
                && !(search_value && (direction == 0 || r.net(id).signum()==direction)
                    && money(v).contains(&normalized))
            {
                continue;
            }
            net += r.net(id);
            if sign < 0 {
                expense += v
            } else if sign > 0 {
                income += v
            }
            chosen.push((key, n, r))
        }
        // The overview needs only a few of the most recent rows. Partition
        // before sorting so a large history is not fully sorted for every tab.
        let matches = chosen.len();
        let end = (offset + limit).min(matches);
        if end < matches {
            chosen.select_nth_unstable_by(end, |(k, a, x), (h, b, y)| {
                (&y.day, b.order, h).cmp(&(&x.day, a.order, k))
            });
            chosen.truncate(end);
        }
        chosen.sort_unstable_by(|(k, a, x), (h, b, y)| {
            (&y.day, b.order, h).cmp(&(&x.day, a.order, k))
        });
        let rows: Vec<V> = chosen
            .iter()
            .skip(offset)
            .take(limit)
            .map(|(id_, _, r)| {
                let mut x = json!(r);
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
        let mut end = start;
        let curve = delta.map(|d| {
            end += d;
            end
        });
        Ok(
            json!({"hidden":self.hidden,"total":balance.values().sum::<i64>(),"accounts":accounts,
   "budget":budget,"exp":exp,"inc":inc,"surplus":inc-exp,"categories":breakdown,"history":history,
   "curve":curve,"opening":start,"rows":rows,"matches":matches,"net":net,"income":income,"expense":expense,
   "rowCount":self.rows().count(),"outCats":OUT,"inCats":IN}),
        )
    }
}
