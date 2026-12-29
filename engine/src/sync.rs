use super::*;
fn scheduled_order_key(key:&str,node:&Node,v:u8)->bool {
    if v<5{return false}
    if key.starts_with("p/"){return true}
    match node.data.as_ref(){
        Some(Item::S(_))|Some(Item::R(Row{plan:Some(_),..}))=>true,
        None=>key.strip_prefix("r/p52").is_some_and(|tail|tail.len()==32 && tail.bytes().all(|b| b.is_ascii_hexdigit())),
        _=>false,
    }
}
type PostedRef<'a>=(&'a str,&'a Node,u32,&'a str,bool);
type PostedRefs<'a>=Map<&'a str,Vec<PostedRef<'a>>>;
fn posted_refs(b:&Book)->PostedRefs<'_>{
    let mut out=PostedRefs::new();
    for (k,n) in &b.entries {
        let detail=match n.data.as_ref(){
            Some(Item::S(x))=>Some((x.pid.as_str(),x.index,x.day.as_str(),false)),
            Some(Item::R(r))=>r.plan.as_ref().map(|o|(o.pid.as_str(),o.index,o.day.as_str(),o.settled)),
            _=>None};
        if let Some((id,i,day,settled))=detail{out.entry(id).or_default().push((k,n,i,day,settled));}
    }out
}
impl Book {
    // Distinguish the immutable occurrence identity from the ordinary posting payload.
    // This tag is presentation only; it must never be part of a revision or a duplicate heuristic.
    pub(super) fn sync_origin_caption(&self,k:&str,base:String,en:bool)->String {
        let Some(Item::R(row))=self.entries.get(k).and_then(|n|n.data.as_ref()) else{return base;};
        let Some(origin)=row.plan.as_ref() else{return base;};
        let title=self.entries.get(&format!("p/{}",origin.pid)).and_then(|n|match n.data.as_ref()?{
            Item::P(p)=>Some(p.name.as_str()),_=>None
        }).unwrap_or(&origin.pid);
        let occurrence=if origin.settled {
            if en{"Early settlement".to_owned()}else{"提前结清".to_owned()}
        } else if en{format!("Occurrence {}",u64::from(origin.index)+1)}else{format!("第 {} 期",u64::from(origin.index)+1)};
        format!("{}\n{}: {} · {} · {}",base,if en{"Plan"}else{"计划"},title,occurrence,origin.day)
    }
    pub(super) fn sync_plan_caption(&self,p:&plans::Plan,en:bool)->String {
        let tr=|zh:&'static str,eng:&'static str| if en{eng}else{zh};
        let kind=if p.kind=="installment"{tr("分期","Installment")}else{tr("订阅","Subscription")};
        let status=match p.status.as_str(){"paused"=>tr("已暂停","Paused"),"cancelled"=>tr("已取消","Cancelled"),"settled"=>tr("已结清","Settled"),_=>tr("进行中","Active")};
        let unit=match p.unit.as_str(){"week"=>tr("周","week"),"month"=>tr("个月","month"),"quarter"=>tr("个季度","quarter"),"year"=>tr("年","year"),"day"=>tr("天","day"),other=>other};
        let cadence=if en {
            if p.every==1{format!("Every {unit}")}else{format!("Every {} {}s",p.every,unit)}
        } else if p.every==1 {
            match p.unit.as_str(){"day"=>"每日","week"=>"每周","month"=>"每月","quarter"=>"每季度","year"=>"每年",_=>"每期"}.to_owned()
        }else{format!("每 {} {}",p.every,unit)};
        let account=self.lookup(&p.a).map_or(p.a.as_str(),|a|a.name.as_str());
        let cat=if en{self.label_en("out",&p.cat)}else{self.display("out",&p.cat)};
        let mode=if p.auto{tr("本地自动记账","Auto-record locally")}else{tr("逐期确认","Confirm each occurrence")};
        let mut text=format!("{} · {} · {}\n{}: {} {} · {} · {}\n{}: {} · {} · {}",
            p.name,kind,status,if p.kind=="installment"{tr("本金总额","Principal")}else{tr("每期金额","Amount per occurrence")},
            p.currency,fx::fmt(p.amount,&p.currency),account,cat,tr("首期","First due"),p.first,cadence,mode);
        if p.kind=="installment"{
            text.push_str(&format!("\n{}: {} · {}: {} {} · {}: {} {}",tr("期数","Occurrences"),p.count,
                tr("手续费","Fees"),p.currency,fx::fmt(p.fee,&p.currency),tr("利息","Interest"),p.currency,fx::fmt(p.interest,&p.currency)));
        }
        if p.floor>0{text.push_str(&format!("\n{}: {}",tr("恢复起始期次","First occurrence after resuming"),p.floor+1));}
        if p.split_from>0{text.push_str(&format!("\n{}: {} · {}: {} {}",tr("重新分摊起始期次","Reallocation starts at occurrence"),p.split_from+1,tr("已计本金","Allocated principal"),p.currency,fx::fmt(p.charged[0],&p.currency)));}
        let icon=match p.icon.as_str(){"clock"=>tr("时钟","Clock"),"list"=>tr("清单","List"),"wallet"=>tr("钱包","Wallet"),"digital"=>tr("数字服务","Digital services"),"film"=>tr("电影","Film"),"music"=>tr("音乐","Music"),"star"=>tr("星标","Star"),other=>other};
        text.push_str(&format!("\n{}: {}",tr("图标","Icon"),icon));
        text
    }
    pub(super) fn sync_skip_caption(&self,x:&plans::Skipped,en:bool)->String {
        let title=self.entries.get(&format!("p/{}",x.pid)).and_then(|e|match e.data.as_ref()?{Item::P(p)=>Some(p.name.as_str()),_=>None}).unwrap_or(&x.pid);
        if en{format!("{title} · Skipped occurrence {} · {}",u64::from(x.index)+1,x.day)}
        else{format!("{title} · 已跳过第 {} 期 · {}",u64::from(x.index)+1,x.day)}
    }
    fn describe(&self, k: &str) -> String { self.sync_origin_caption(k,self.describe_base(k),false) }
    fn describe_base(&self,k:&str)->String {
        if let Some(s)=self.fx_description(k,false){return s}
        let name = |a: &str| self.lookup(a).map_or("未知账户", |x| x.name.as_str());
        match self.entries.get(k).and_then(|n| n.data.as_ref()) {
            Some(Item::A(a)) => format!(
                "{} · {}{}\n{} 起  ¥ {}",
                a.name,
                [
                    "微信",
                    "储蓄卡",
                    "现金",
                    "存折",
                    "钱包",
                    "其他",
                    "支付宝",
                    "信用卡"
                ][a.style as usize],
                card_networks::description(&a.networks,false),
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
            Some(Item::P(p))=>self.sync_plan_caption(p,false),
            Some(Item::S(x))=>self.sync_skip_caption(x,false),
            Some(Item::C(c)) => {
                let (kind,path)=k[2..].split_once('/').unwrap();
                self.category_details(kind,path,c,false)
            }
            Some(Item::B(v)) => format!("{} 预算 ¥ {}", &k[2..], money(*v)),
            None => "已删除".into(),
        }
    }
    fn counts(&self) -> V {
        let total=self.accounts().filter_map(|(_,_,a)|a.opening_booked()).sum::<i64>()+self.rows().map(|(_,_,r)|r.net("")).sum::<i64>();
        let missing=self.accounts().filter(|(_,_,a)|a.opening_booked().is_none()).count()+self.rows().filter(|(_,_,r)|r.missing_flow()).count();
        let mut c=json!({"accounts":self.accounts().count(),"rows":self.rows().count(),"total":total});if missing>0{c["unpriced"]=json!(missing);}if self.version>=4{c["historicalCny"]=json!(true);}
        if self.version>=5{c["plans"]=json!(self.entries.values().filter(|n|matches!(n.data,Some(Item::P(_)))).count());}c
    }
    // Merge is side effect free. The same validation runs after all choices, before disk I/O.
    pub(super) fn reconcile(&self, other: &Book, q: &V, preview: bool) -> Res<(Book, V)> {
        let en = q["displayLang"] == "en";
        let describe = |book:&Book,k:&str| if en {book.describe_en(k)}else{book.describe(k)};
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
        let signature = |r: &Row| bytes(&(&r.a, &r.b, &r.kind, &r.cat, &r.day, &r.note, &r.fx));
        let mut similar = Map::new();
        if !replace && !self.entries.is_empty() {
            for (id, _, r) in self.rows().filter(|(_,_,r)|r.plan.is_none()) {
                let k = format!("r/{id}");
                if !other.entries.contains_key(&k) {
                    local_only.entry(bytes(r)?).or_default().push(k.clone());
                    if r.note.trim().chars().count() >= 2 {
                        by_note.entry(signature(r)?).or_default().0.push(k);
                    }
                }
            }
            if !by_note.is_empty() {
                for (id, _, r) in other.rows().filter(|(_,_,r)|r.plan.is_none()) {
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
                json!({"key":k,"type":kind,"mine":describe(self,left),"theirs":describe(other,k)}),
            );
            Ok(0)
        };
        // Construct the history index once, and only if a schedule actually moves.
        // A normal name, icon, or amount change must not scan all posted occurrences.
        let local_refs=std::cell::OnceCell::new();let remote_refs=std::cell::OnceCell::new();
        for (k, r) in &other.entries {
            let Some(l) = self.entries.get(k) else {
                let mut n = r.clone();
                // Distinct planned occurrences and manual rows are never similar-row candidates.
                if let Some(Item::R(row)) = r.data.as_ref().filter(|d|matches!(d,Item::R(x) if x.plan.is_none())) {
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
                // Revision intentionally excludes display order. Concurrent confirmations on
                // two phones can therefore have equal content and different wall-clock stamps.
                // Normalize only v5 schedule records, without changing legacy rows or lineage.
                if scheduled_order_key(k,l,self.version.min(other.version)) && r.order<l.order {
                    out.entries.get_mut(k).unwrap().order=r.order;
                }
                continue;
            }
            let right_new = r.past.contains(&l.rev);
            let left_new = l.past.contains(&r.rev);
            ok(!(left_new && right_new), "文件版本链无效")?;
            let mut take = replace || right_new;
            let mut join = !right_new && !left_new || replace && left_new;
            if !replace && l.data != r.data {
                let (target,source)=if right_new{(other,self)}else{(self,other)};
                let plan_dependency = source.version>=5 && (right_new || left_new) && if let Some(id)=k.strip_prefix("a/") {
                    source.plans().any(|(pid,rec,p)|p.a==id &&
                        target.entries.get(&format!("p/{pid}")).map_or(true,|t|!t.past.contains(&rec.rev)) &&
                        target.lookup(id).map_or(true,|a|a.ccy()!=p.currency))
                } else if let Some(path)=k.strip_prefix("c/out/") {
                    source.plans().any(|(pid,rec,p)|
                        search::matches(path,&p.cat) && !target.valid_cat("out",&p.cat)
                        && target.entries.get(&format!("p/{pid}")).map_or(true,|t|!t.past.contains(&rec.rev)))
                } else if let Some(id)=k.strip_prefix("p/") {
                    // A device can amend an unposted schedule while an offline peer has
                    // already recorded the original due date. Let the user retain the plan
                    // compatible with history; never rewrite the posted day to fit an edit.
                    let target_plan=target.plan(id);
                    let same_schedule=source.plan(id).zip(target_plan).is_some_and(|(a,b)|
                        a.first==b.first && a.unit==b.unit && a.every==b.every && a.kind==b.kind && a.count==b.count);
                    !same_schedule && {
                        let refs=if right_new{local_refs.get_or_init(||posted_refs(self))}
                            else{remote_refs.get_or_init(||posted_refs(other))};
                        refs.get(id).is_some_and(|history|history.iter().any(|&(rk,rec,i,day,settled)|{
                            target.entries.get(rk).map_or(true,|t|!t.past.contains(&rec.rev)) &&
                                target_plan.map_or(true,|p|!settled && (p.kind=="installment" && i>=p.count ||
                                    plan_math::due(&p.first,&p.unit,p.every,i).ok().flatten().as_deref()!=Some(day)))
                        }))
                    }
                } else {false};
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
                if join || dependency || plan_dependency {
                    take = decide(
                        k,
                        if plan_dependency {
                            "计划关联冲突"
                        } else if k.starts_with("p/") {
                            "计划冲突"
                        } else if [l,r].iter().any(|node|match node.data.as_ref(){
                            Some(Item::S(_))=>true,Some(Item::R(row))=>row.plan.is_some(),_=>false}) {
                            "计划期次冲突"
                        } else if dependency {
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
        // Never downgrade a ledger that may retain revision ancestry from a v3 account.
        out.version=self.version.max(other.version);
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
                    format!("{}{}", if en {"Added: "}else{"新增　"}, describe(&out,k))
                } else if n.data.is_none() {
                    format!("{}{}", if en {"Removed: "}else{"删除　"}, describe(self,k))
                } else {
                    if en {format!("Before: {}\nAfter: {}",describe(self,k),describe(&out,k))}else{format!("原有　{}\n改为　{}",self.describe(k),out.describe(k))}
                };
                changes.push(summary);
            }
        }
        let mut report = json!({"changes":changes,"local":self.counts(),"remote":other.counts(),"added":added,"changed":changed,
     "removed":removed,"conflicts":conflicts,"shared":common,
     "restoresHidden":replace && self.hidden != other.hidden,
     "remoteHidden":other.hidden,
     "identical":(!replace || self.hidden == other.hidden) && self.entries.len()==other.entries.len()&&
     self.entries.iter().all(|(k,n)|other.entries.get(k).is_some_and(|r|n.rev==r.rev &&
             (!scheduled_order_key(k,n,self.version.min(other.version)) || n.order==r.order)))});
        if !preview || conflicts.is_empty() {
            validation?;
            report["result"] = out.counts();
        }
        Ok((out, report))
    }
}

#[cfg(test)]
#[path="tests/plan_sync.rs"]
mod plan_sync;
