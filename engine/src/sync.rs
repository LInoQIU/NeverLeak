use super::*;
impl Book {
    fn describe(&self, k: &str) -> String {
        let name = |a: &str| self.lookup(a).map_or("未知账户", |x| x.name.as_str());
        match self.entries.get(k).and_then(|n| n.data.as_ref()) {
            Some(Item::A(a)) => format!(
                "{} · {}\n{} 起  ¥ {}",
                a.name,
                [
                    "微信",
                    "银行卡",
                    "现金",
                    "存折",
                    "钱包",
                    "其他",
                    "支付宝",
                    "信用卡"
                ][a.style as usize],
                a.start,
                money(a.base)
            ),
            Some(Item::R(r)) => format!(
                "{} · {}  {}{}\n{}{}{}{}",
                r.day,
                match r.kind.as_str(){
                  "in"=>format!("收入 · {}",self.display(&r.kind,&r.cat)),
                  "out"=>format!("支出 · {}",self.display(&r.kind,&r.cat)),
                  _=>"转账".to_string()
                },
                match r.kind.as_str(){"in"=>"+","out"=>"−",_=>""},
                money(r.value),
                name(&r.a),
                if r.b.is_empty() { "" } else { " → " },
                if r.b.is_empty() { "" } else { name(&r.b) },
                if r.note.is_empty() {
                    String::new()
                } else {
                    format!(" · {}", r.note)
                }
            ),
            Some(Item::C(c)) => {
                let (kind,path)=k[2..].split_once('/').unwrap();
                format!("{}分类 {}{} · 关联词 {} · 顺序 {} · 图标 {} · 色值 {:06X}", if kind=="in"{"收入"}else{"支出"},self.display(kind,path),if c.hidden{"（隐藏）"}else{""}, c.alias,c.rank,c.icon,c.color & 0xffffff)
            }
            Some(Item::B(v)) => format!("{} 预算 ¥ {}", &k[2..], money(*v)),
            None => "已删除".into(),
        }
    }
    fn counts(&self) -> V {
        let total = self.accounts().map(|(_, _, a)| a.base).sum::<i64>()
            + self.rows().map(|(_, _, r)| r.net("")).sum::<i64>();
        json!({"accounts":self.accounts().count(),"rows":self.rows().count(),"total":total})
    }
    // Merge is side effect free. The same validation runs after all choices, before disk I/O.
    pub(super) fn reconcile(&self, other: &Book, q: &V, preview: bool) -> Res<(Book, V)> {
        let replace = q["replace"] == true;
        let mut out = self.clone();
        let mut added = 0;
        let mut changed = 0;
        let mut removed = 0;
        let mut conflicts = Vec::new();
        let mut common = 0;
        // Exact matches are paired one-to-one. A different amount is only
        // flagged when both sides contain one unambiguous new record with a
        // meaningful note. Similarity is never sufficient to discard a row.
        let mut local_only: Map<Vec<u8>, Vec<String>> = Map::new();
        let mut by_note: Map<Vec<u8>, (Vec<String>, Vec<String>)> = Map::new();
        let signature = |r: &Row| bytes(&(&r.a, &r.b, &r.kind, &r.cat, &r.day, &r.note));
        let mut similar = Map::new();
        if !replace && !self.entries.is_empty() {
            for (id, _, r) in self.rows() {
                let k = format!("r/{id}");
                if !other.entries.contains_key(&k) {
                    local_only.entry(bytes(r)?).or_default().push(k.clone());
                    if r.note.trim().chars().count() >= 2 {
                        by_note.entry(signature(r)?).or_default().0.push(k);
                    }
                }
            }
            if !by_note.is_empty() {
                for (id, _, r) in other.rows() {
                    let k = format!("r/{id}");
                    if !self.entries.contains_key(&k) && r.note.trim().chars().count() >= 2 {
                        if let Some(pair) = by_note.get_mut(&signature(r)?) {
                            pair.1.push(k);
                        }
                    }
                }
                for (left, right) in by_note.into_values() {
                    if left.len() == 1
                        && right.len() == 1
                        && self.entries[&left[0]].data != other.entries[&right[0]].data
                    {
                        similar.insert(right[0].clone(), left[0].clone());
                    }
                }
            }
        }
        let mut decide = |k: &str, kind: &str, left: &str| -> Res<u8> {
            if let Some(v) = q["choices"][k].as_bool() {
                return Ok(u8::from(v));
            }
            if kind == "金额待核对" && q["choices"][k] == "both" {
                return Ok(2);
            }
            ok(preview, "请先选择所有冲突记录的处理方式")?;
            ok(
                conflicts.len() < 1500,
                "差异太多，请核对是否来自同一账本。原数据未变动。",
            )?;
            conflicts.push(
                json!({"key":k,"type":kind,"mine":self.describe(left),"theirs":other.describe(k)}),
            );
            Ok(0)
        };
        for (k, r) in &other.entries {
            let Some(l) = self.entries.get(k) else {
                let mut n = r.clone();
                if let Some(Item::R(row)) = &r.data {
                    let exact = if !local_only.is_empty() {
                        local_only.get_mut(&bytes(row)?).and_then(Vec::pop)
                    } else {
                        None
                    };
                    let near = similar.get(k);
                    if let Some(left) = exact.as_ref().or(near) {
                        let kind = if near.is_some() {
                            "金额待核对"
                        } else {
                            "疑似重复流水"
                        };
                        let decision = decide(k, kind, left)?;
                        let keep_both = if near.is_some() {
                            decision == 2
                        } else {
                            decision == 1
                        };
                        if !keep_both {
                            // Use the same surviving ID when both phones resolve
                            // duplicates independently in opposite directions.
                            let local = &self.entries[left];
                            let chosen = if decision == 1 { r } else { local };
                            if left < k {
                                n = Node::new(k, None, r.order, r.lineage())?;
                                if near.is_some() {
                                    out.entries.insert(
                                        left.clone(),
                                        Node::new(
                                            left,
                                            chosen.data.clone(),
                                            local.order,
                                            local.lineage(),
                                        )?,
                                    );
                                }
                            } else {
                                out.entries.insert(
                                    left.clone(),
                                    Node::new(left, None, local.order, local.lineage())?,
                                );
                                if near.is_some() {
                                    n = Node::new(k, chosen.data.clone(), r.order, r.lineage())?;
                                }
                            }
                        }
                    }
                }
                out.entries.insert(k.clone(), n);
                continue;
            };
            if k.starts_with("a/") && l.data.is_some() && r.data.is_some() {
                common += 1
            }
            if l.rev == r.rev {
                continue;
            }
            let right_new = r.past.contains(&l.rev);
            let left_new = l.past.contains(&r.rev);
            ok(!(left_new && right_new), "文件版本链无效")?;
            let mut take = replace || right_new;
            let mut join = !right_new && !left_new || replace && left_new;
            if !replace && l.data != r.data {
                let dependency = if k.starts_with("a/") && (right_new || left_new) {
                    let id = &k[2..];
                    let target = if right_new { other } else { self };
                    let source = if right_new { self } else { other };
                    source.rows().any(|(rid, rec, row)| {
                        if !row.involves(id) {
                            return false;
                        }
                        let still_used = target
                            .entries
                            .get(&format!("r/{rid}"))
                            .map_or(true, |t| !t.past.contains(&rec.rev));
                        still_used && target.lookup(id).map_or(true, |a| row.day < a.start)
                    })
                } else {
                    false
                };
                if join || dependency {
                    take = decide(
                        k,
                        if dependency {
                            "账户关联冲突"
                        } else if k.starts_with("a/") {
                            "账户冲突"
                        } else if k.starts_with("c/") {
                            "分类冲突"
                        } else if k.starts_with("b/") {
                            "预算冲突"
                        } else {
                            "流水冲突"
                        },
                        k,
                    )? == 1;
                    join = true;
                }
            }
            if join {
                out.entries.insert(k.clone(), l.joint(k, r, take)?);
            } else if take {
                out.entries.insert(k.clone(), r.clone());
            }
        }
        if replace {
            for (k, n) in &self.entries {
                if !other.entries.contains_key(k) && n.data.is_some() {
                    out.entries
                        .insert(k.clone(), Node::new(k, None, n.order, n.lineage())?);
                }
            }
        }
        if replace || self.entries.is_empty() {
            out.hidden = other.hidden
        }
        if !replace && conflicts.is_empty() {
            out.name_conflicts(self,q,preview,&mut conflicts)?;
        }
        let validation = out.validate(false);
        let mut changes = Vec::new();
        // Compare the actual result after choices, including restored rows,
        // instead of counting every incoming version as a new booking.
        for (k, n) in &out.entries {
            let before = self.entries.get(k).and_then(|r| r.data.as_ref());
            if before == n.data.as_ref() {
                continue;
            }
            if before.is_none() {
                added += 1;
            } else if n.data.is_none() {
                removed += 1;
            } else {
                changed += 1;
            }
            if changes.len() < 6 && !replace && !self.entries.is_empty() {
                let summary = if before.is_none() {
                    format!("新增　{}", out.describe(k))
                } else if n.data.is_none() {
                    format!("删除　{}", self.describe(k))
                } else {
                    format!("原有　{}\n改为　{}", self.describe(k), out.describe(k))
                };
                changes.push(summary);
            }
        }
        let mut report = json!({"changes":changes,"local":self.counts(),"remote":other.counts(),"added":added,"changed":changed,
     "removed":removed,"conflicts":conflicts,"shared":common,
     "restoresHidden":replace && self.hidden != other.hidden,
     "remoteHidden":other.hidden,
     "identical":(!replace || self.hidden == other.hidden) && self.entries.len()==other.entries.len()&&
     self.entries.iter().all(|(k,n)|other.entries.get(k).is_some_and(|r|n.rev==r.rev))});
        if !preview || conflicts.is_empty() {
            validation?;
            report["result"] = out.counts();
        }
        Ok((out, report))
    }
}
