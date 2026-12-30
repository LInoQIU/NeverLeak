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
    #[serde(skip_serializing_if="fx::zero")] fees:i64,
    #[serde(skip_serializing_if="fx::zero")] unpriced:i64,
}

impl Totals {
    fn record(&mut self, row: &Row, account: &str) {
        self.count += 1;
        self.expense+=row.expense();self.income+=row.income();
        if row.kind=="move"{self.moves+=1;self.transfer+=row.booked().unwrap_or(0);self.fees+=row.fee_booked().unwrap_or(0);}
        if row.missing_flow() || row.kind=="move"&&row.booked().is_none(){self.unpriced+=1;}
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
            "in" => self.income(),
            "out" => -self.expense(),
            _ if id.is_empty() => -self.fee_booked().unwrap_or(0),
            _ if id == self.a => -self.booked().unwrap_or(0)-self.fee_booked().unwrap_or(0),
            _ => self.booked().unwrap_or(0),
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
        // The two modes can differ even without inferred matches: separate search terms may
        // occur in different fields, whereas literal mode looks for a contiguous phrase.
        // Only the history UI opts in. Compare membership in the same filtered pass BEFORE
        // pagination; discard the secondary predicate as soon as one differing row is found.
        let compare_literal = selection.is_none() && q["compareLiteral"] == true
            && q["literal"] != true && !s(q,"q").trim().is_empty();
        let mut alternate = compare_literal.then(|| search::Query::new(s(q,"q"), true, self.hidden));
        let mut literal_diff = false;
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
        let (mut missing_expense, mut missing_daily) = (0usize, 0usize);
        let (mut missing_month,mut missing_matched,mut missing_curve,mut missing_history)=(0usize,0usize,0usize,0usize);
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
                start += a.opening_booked().unwrap_or(0);missing_curve+=usize::from(a.opening_booked().is_none());
            } else if a.start.starts_with(month) {
                delta[a.start[8..].parse::<usize>().unwrap_or(1) - 1] += a.opening_booked().unwrap_or(0);missing_curve+=usize::from(a.opening_booked().is_none());
            }
        }
        for (key, n, r) in self.rows() {
            let v = r.income()+r.expense();
            let sign = r.net("");
            let m = &r.day[..7];
            if let Some(x) = balance.get_mut(r.a.as_str()) {
                *x += r.native_net(&r.a)
            }
            if !r.b.is_empty() {
                if let Some(x) = balance.get_mut(r.b.as_str()) {
                    *x += r.native_net(&r.b)
                }
            }
            if m<=month && r.missing_flow(){missing_curve+=1;}
            if m < month {
                start += sign
            }
            if m == month {
                let day = r.day[8..].parse::<usize>().unwrap_or(1) - 1;
                if r.missing_flow() {
                    missing_month += 1;
                    // An unpriced transfer fee is spending, not income or principal.
                    if r.kind != "in" {
                        missing_expense += 1;
                        missing_daily += usize::from((day as i64) < elapsed);
                    }
                }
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
                    *categories.entry(if r.kind=="move"{"~fxfee"}else{search::parent(&r.cat)}).or_default() += v;
                }
            }
            let ago = current - num(m);
            if (0..6).contains(&ago)&&r.missing_flow(){missing_history+=1;}
            if (0..6).contains(&ago) && sign != 0 {
                history[5 - ago as usize][usize::from(sign > 0)] += v
            }
            if (!all && m != month)
                || (!on_day.is_empty() && r.day != on_day)
                || !r.involves(id)
                || !ty.is_empty() && ty != r.kind && !(ty=="out"&&r.kind=="move"&&r.fee()>0)
                || !(search::matches(cat,&r.cat)||r.kind=="move"&&r.fee()>0&&(cat=="~fxfee" || search::matches(cat,"其他·银行费用")))
            {
                continue;
            }
            let fee_query=r.fee()>0 && q["literal"]!=true && matches!(s(q,"q").trim().to_ascii_lowercase().as_str(),"手续费"|"转账手续费"|"transfer fee"|"transfer fees");
            let hit = search.hit(self,r,id).or(if fee_query{Some(true)}else{None});
            if alternate.as_ref().is_some_and(|literal| literal.hit(self,r,id).is_some() != hit.is_some()) {
                literal_diff = true;
                alternate = None;
            }
            let Some(inferred) = hit else {continue};
            related+=usize::from(inferred);
            missing_matched+=usize::from(r.missing_flow()||!id.is_empty()&&r.booked().is_none());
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
                if r.fx.is_some(){
                    x["nativeNet"]=json!(r.native_net(id));
                    x["displayCcy"]=json!(if r.kind=="move"&&!id.is_empty()&&id==r.b{r.dst()}else{r.src()});
                    x["postedCny"]=json!(r.booked());x["feeCny"]=json!(r.fee_booked());
                    if r.kind=="move"&&r.fee()>0&&(ty=="out"||!cat.is_empty()&&(cat=="~fxfee" || search::matches(cat,"其他·银行费用"))){x["feeOnly"]=json!(true);}
                }
                x
            })
            .collect();
        let mut breakdown: Vec<_> = categories.iter().map(|(k, v)| (*k, *v)).collect();
        breakdown.sort_by_key(|x| std::cmp::Reverse(x.1));
        let base=q["valuationBase"].as_str().filter(|s|fx::known(s)).unwrap_or("CNY");
        let quotes=&q["quotes"];let mut valued=0i128;let mut missing=Vec::new();
        let accounts: Vec<V> = account_list
            .into_iter()
            .map(|(key, _, a)| {
                let mut x = json!(a);
                x["id"] = json!(key);
                let native=balance[key];x["balance"]=json!(native);
                let est=if native==0{Some(0)}else if a.ccy()==base{Some(native)}else{
                    fx::lookup(quotes,a.ccy()).zip(fx::lookup(quotes,base)).and_then(|(src,dst)|fx::convert(native,a.ccy(),base,src,dst).ok())
                };
                if let Some(v)=est{valued+=v as i128}else{missing.push(key.to_string())}
                x["valuation"]=json!(est);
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
        let over=valued.abs()>8_000_000_000_000_000i128;
        let known=if over{None}else{Some(valued as i64)};
        let total=if missing.is_empty(){known}else{None};
        let mut result =
            json!({"planCount":self.plans().count(),"hidden":self.hidden,"fxActive":self.version>=4,"hasFees":self.version>=4 && self.rows().any(|(_,_,r)|r.fee()>0),"total":total,"valuation":{"base":base,"known":known,"missing":missing,"overflow":over},"missingMonth":missing_month,"missingMatched":missing_matched,"missingCurve":missing_curve,"missingHistory":missing_history,"accounts":accounts,
   "missingExpense":missing_expense,"missingIncome":missing_month-missing_expense,"missingDaily":missing_daily,
   "elapsedDays":elapsed,"dailyAverage":average,"budget":budget,"exp":exp,"inc":inc,"surplus":inc-exp,"categories":breakdown,"history":history,
   "groups":groups,"daily":daily,"curve":curve,"opening":start,"rows":rows,"matches":matches,"net":net,"income":income,"expense":expense,
   "rowCount":self.rows().count(),"related":related,"library":self.library(),"catalog":search::catalog(),"outCats":OUT,"inCats":IN});
        if compare_literal { result["literalDiff"] = json!(literal_diff); }
        Ok(result)
    }
}
