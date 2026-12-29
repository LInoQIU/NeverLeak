use super::*;

#[derive(Debug, Clone, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(deny_unknown_fields)]
pub(super) struct Category {
    pub(super) name: String,
    pub(super) alias: String,
    pub(super) hidden: bool,
    pub(super) rank: u32,
    pub(super) icon: String,
    pub(super) color: i32,
}

fn leaf(path: &str) -> &str {
    path.split_once('·').map_or(path, |(_, t)| t)
}
fn scope(path: &str) -> &str {
    path.split_once('·').map_or("", |(g, _)| g)
}
fn custom(id: &str) -> bool {
    id.strip_prefix('@').is_some_and(id_ok)
}
fn key(kind: &str, path: &str) -> String {
    format!("c/{kind}/{path}")
}
fn split(id: &str) -> Res<(&str, &str)> {
    let (kind, path) = id.split_once('/').ok_or("缺少分类类型")?;
    ok(
        matches!(kind, "in" | "out")
            && !path.starts_with('·')
            && !path.contains(['、', '/'])
            && (search::valid(kind, path)
                || (custom(leaf(path))
                    && (scope(path).is_empty()
                        || custom(scope(path))
                        || search::valid(kind, scope(path))))),
        "分类编号无效",
    )?;
    Ok((kind, path))
}
impl Book {
    fn meta(&self, kind: &str, path: &str) -> Option<&Category> {
        match self.entries.get(&key(kind, path))?.data.as_ref()? {
            Item::C(c) => Some(c),
            _ => None,
        }
    }
    fn paths<'a>(&'a self, kind: &str) -> impl Iterator<Item = (&'a str, &'a Category)> {
        let prefix = key(kind, "");
        self.entries
            .range(prefix.clone()..)
            .take_while(move |(k, _)| k.starts_with(&prefix))
            .filter_map(|(k, n)| match n.data.as_ref()? {
                Item::C(c) => Some((k[2..].split_once('/')?.1, c)),
                _ => None,
            })
    }
    pub(super) fn library(&self) -> V {
        json!({"in":self.paths("in").collect::<Map<_,_>>(),"out":self.paths("out").collect::<Map<_,_>>()})
    }
    pub(super) fn label<'a>(&'a self, kind: &str, path: &'a str) -> &'a str {
        self.meta(kind, path).map_or(leaf(path), |c| &c.name)
    }
    pub(super) fn display(&self, kind: &str, path: &str) -> String {
        let group = search::parent(path);
        let mut name = self.label(kind, group).to_owned();
        if let Some((_, tags)) = path.split_once('·') {
            name.push('·');
            for (i, t) in tags.split('、').enumerate() {
                if i > 0 {
                    name.push('、')
                }
                name.push_str(self.label(kind, &format!("{group}·{t}")));
            }
        }
        name
    }
    pub(super) fn alias_hit(&self, kind: &str, path: &str, w: &str) -> bool {
        let hit = |p: &str| {
            self.meta(kind, p).is_some_and(|c| {
                c.alias
                    .split([' ', ',', '，', '、'])
                    .any(|a| search::fold(a) == w)
            })
        };
        hit(search::parent(path))
            || path
                .split_once('·')
                .is_some_and(|(g, tags)| tags.split('、').any(|t| hit(&format!("{g}·{t}"))))
    }
    pub(super) fn valid_cat(&self, kind: &str, path: &str) -> bool {
        let exists = |p: &str| search::valid(kind, p) || self.meta(kind, p).is_some();
        if search::valid(kind, path) {
            return true;
        }
        if let Some((g, tags)) = path.split_once('·') {
            let mut seen = Set::new();
            exists(g)
                && tags
                    .split('、')
                    .all(|t| seen.insert(t) && seen.len() <= 3 && exists(&format!("{g}·{t}")))
        } else {
            exists(path)
        }
    }
    pub(super) fn validate_library(&self) -> Res<()> {
        if !self
            .entries
            .range("c/".to_owned()..)
            .next()
            .is_some_and(|(k, _)| k.starts_with("c/"))
        {
            return Ok(());
        }
        let mut names = Set::new();
        for (k, n) in self
            .entries
            .range("c/".to_owned()..)
            .take_while(|(k, _)| k.starts_with("c/"))
        {
            let (kind, p) = split(&k[2..])?;
            if let Some(Item::C(c)) = &n.data {
                ok(
                    !c.name.trim().is_empty()
                        && c.name.trim() == c.name
                        && c.name.encode_utf16().count() <= 16
                        && !c.name.contains(['·', '、', '/'])
                        && !c.name.chars().any(char::is_control)
                        && c.alias.encode_utf16().count() <= 100
                        && c.icon.len() <= 48
                        && (c.color == 0 || c.color >> 24 == -1)
                        && !(kind == "out"
                            && c.color != 0
                            && ((c.color >> 8) & 255) > ((c.color >> 16) & 255)
                            && ((c.color >> 8) & 255) > (c.color & 255)),
                    "分类名限 1–16 字，请去掉分隔符，关联词限 100 字",
                )?;
                ok(self.valid_cat(kind, search::parent(p)), "所属大类不存在")?;
                ok(
                    names.insert((kind, scope(p), search::fold(&c.name))),
                    "同一层已有同名分类，请更换名称",
                )?;
            }
        }
        for i in &search::dictionary().picker {
            let parent = if i.section == "-" { "" } else { i.group };
            if names.contains(&(i.kind, parent, search::fold(i.name))) {
                let path = if parent.is_empty() {
                    i.name.to_string()
                } else {
                    format!("{parent}·{}", i.name)
                };
                ok(
                    self.meta(i.kind, &path).is_some(),
                    "与内置分类同名，请更换名称",
                )?;
            }
        }
        Ok(())
    }
    fn set_item(&mut self, k: String, value: Item, stamp: i64) -> Res<()> {
        let old = self.entries.get(&k);
        if old.and_then(|n| n.data.as_ref()) == Some(&value) {
            return Ok(());
        }
        let n = Node::new(
            &k,
            Some(value),
            old.map_or(stamp, |n| n.order),
            old.map(Node::lineage).unwrap_or_default(),
        )?;
        self.entries.insert(k, n);
        Ok(())
    }
    fn settings(&self, kind: &str, p: &str) -> Category {
        self.meta(kind, p).cloned().unwrap_or_else(|| Category {
            name: leaf(p).into(),
            ..Default::default()
        })
    }
    pub(super) fn unused_category(&self, kind: &str, p: &str) -> Res<String> {
        let k = key(kind, p);
        ok(
            custom(leaf(p)) && self.meta(kind, p).is_some(),
            "内置分类只能隐藏",
        )?;
        ok(
            !self.paths(kind).any(|(child, _)| scope(child) == p),
            "请先移走或删除下属细分",
        )?;
        ok(
            !self
                .rows()
                .any(|(_, _, r)| r.kind == kind && search::matches(p, &r.cat)),
            "已有流水使用此分类，请隐藏或合并",
        )?;
        ok(kind != "out" || !self.entries.values().any(|n|
            matches!(n.data.as_ref(), Some(Item::P(plan)) if search::matches(p,&plan.cat))
        ), "此分类仍被计划引用。请先更换计划分类，或隐藏分类以保留历史。")?;
        Ok(k)
    }

    // Separate devices can create two unrelated keys with the same title. Keep
    // both keys and their rows. Ask which label should receive a suffix.
    pub(super) fn name_conflicts(
        &mut self,
        local: &Book,
        q: &V,
        preview: bool,
        conflicts: &mut Vec<V>,
    ) -> Res<()> {
        for kind in ["in", "out"] {
            let mut seen = Map::new();
            let mut occupied = Set::new();
            let mut paths: Vec<_> = self
                .paths(kind)
                .map(|(p, c)| (p.to_owned(), c.clone()))
                .collect();
            paths.sort_by_key(|(p, c)| !local.meta(kind, p).is_some_and(|x| x.name == c.name));
            for (p, c) in &paths {
                occupied.insert((scope(p).to_owned(), search::fold(&c.name)));
            }
            for i in &search::dictionary().picker {
                if i.kind == kind {
                    occupied.insert((
                        if i.section == "-" {
                            String::new()
                        } else {
                            i.group.into()
                        },
                        search::fold(i.name),
                    ));
                }
            }
            for (p, c) in &paths {
                let group = scope(p);
                let label = (group, search::fold(&c.name));
                let Some(left) = seen.insert(label, p) else {
                    continue;
                };
                let proof = format!("name/{kind}/{left}/{p}");
                let suffix = (2..)
                    .map(|n| {
                        let end = format!(" ({n})");
                        let mut base = c.name.clone();
                        while base.encode_utf16().count() + end.len() > 16 {
                            base.pop();
                        }
                        base + &end
                    })
                    .find(|name| occupied.insert((group.to_owned(), search::fold(name))))
                    .unwrap();
                let Some(remote) = q["choices"][&proof].as_bool() else {
                    ok(preview, "请先确认同名分类的处理方式")?;
                    ok(conflicts.len() < 1500, "分类差异过多，请先改名")?;
                    conflicts.push(json!({"key":proof,"type":"分类同名",
                      "mine":if q["displayLang"]=="en" {format!("Keep “{}”; rename the other category to “{}”.",self.label_en(kind,left),suffix)}else{format!("保留「{}」，对方改为「{}」",self.display(kind,left),suffix)},
                      "theirs":if q["displayLang"]=="en" {format!("Keep “{}”; rename the local category to “{}”.",self.label_en(kind,p),suffix)}else{format!("保留「{}」，本机改为「{}」",self.display(kind,p),suffix)}}));
                    continue;
                };
                let rename = if remote { left } else { p };
                let mut entry = self.settings(kind, rename);
                entry.name = suffix;
                self.set_item(key(kind, rename), Item::C(entry), 0)?;
            }
        }
        Ok(())
    }
    pub(super) fn category_order(&mut self, q: &V) -> Res<()> {
        let kind = s(q, "kind");
        let mut seen = Set::new();
        for (i, id) in q["ids"].as_array().ok_or("没有分类")?.iter().enumerate() {
            let p = id.as_str().ok_or("无效分类")?;
            ok(
                scope(p) == s(q, "parent") && seen.insert(p) && self.valid_cat(kind, p),
                "分类顺序已变化",
            )?;
            let mut c = self.settings(kind, p);
            let rank = if q["reset"] == true { 0 } else { i as u32 + 1 };
            if rank != c.rank {
                c.rank = rank;
                self.set_item(key(kind, p), Item::C(c), 0)?;
            }
        }
        self.validate(false)
    }
    pub(super) fn impact(&self, q: &V) -> Res<V> {
        let (kind, from, to) = (s(q, "kind"), s(q, "id"), s(q, "to"));
        ok(
            matches!(kind, "in" | "out")
                && from != to
                && scope(from) == scope(to)
                && [from, to]
                    .iter()
                    .all(|p| !p.contains('、') && self.valid_cat(kind, p))
                && !self.settings(kind, to).hidden,
            "请选择同级可见分类",
        )?;
        let mut amount = 0;
        let mut count = 0;
        let mut days = Vec::new();let mut unpriced=0usize;
        for (_, _, r) in self
            .rows()
            .filter(|(_, _, r)| r.kind == kind && search::matches(from, &r.cat))
        {
            if let Some(posted)=r.booked(){amount+=posted}else{unpriced+=1;}
            count += 1;
            if days.len() < 5 {
                days.push(json!([r.day, self.display(kind, &r.cat), r.booked()]));
            }
        }
        let proof = format!("{:x}", Sha256::digest(bytes(&(kind, from, to, self))?));
        let mut report=json!({"count":count,"amount":amount,"unpriced":unpriced,"examples":days,"proof":proof});
        if self.version>=5 {
            let plans=self.entries.iter().filter_map(|(k,n)| match n.data.as_ref()? {
                Item::P(p) if kind=="out" && matches!(p.status.as_str(),"active"|"paused")
                    && search::matches(from,&p.cat) => Some((&k[2..],p.name.as_str())),
                _=>None
            }).collect::<Vec<_>>();
            report["planCount"]=json!(plans.len());
            report["planExamples"]=json!(plans.iter().take(5).map(|(id,name)|json!({"id":id,"name":name})).collect::<Vec<_>>());
        }
        Ok(report)
    }
    pub(super) fn migrate_category(&mut self, q: &V) -> Res<()> {
        let preview = self.impact(q)?;
        ok(preview["proof"] == q["proof"], "账本已变化，请重新预览")?;
        let (kind, from, to) = (s(q, "kind"), s(q, "id"), s(q, "to"));
        let rows: Vec<_> = self
            .rows()
            .filter(|(_, _, r)| r.kind == kind && search::matches(from, &r.cat))
            .map(|(id, _, r)| (format!("r/{id}"), r.clone()))
            .collect();
        // Group merges preserve details. Match labels in the destination or
        // create a new child there without changing any original child keys.
        let mut dest = Map::new();
        if scope(from).is_empty() {
            for i in &search::dictionary().picker {
                if i.kind == kind && i.group == to && i.section != "-" {
                    dest.insert(
                        search::fold(self.label(kind, &format!("{to}·{}", i.name))),
                        i.name.to_owned(),
                    );
                }
            }
            for (p, c) in self.paths(kind).filter(|(p, _)| scope(p) == to) {
                dest.insert(search::fold(&c.name), leaf(p).to_owned());
            }
        }
        // One mapping for historical postings (only after the explicit preview)
        // and future categories on open plans. Do not rewrite closed plans or price history.
        let pending:Vec<_>=self.entries.iter().filter_map(|(k,n)|match n.data.as_ref()?{
            Item::P(p) if kind=="out" && matches!(p.status.as_str(),"active"|"paused")
                && search::matches(from,&p.cat)=>Some((k.clone(),p.clone())),
            _=>None
        }).collect();
        let mut remap=|book:&mut Book,category:&str|->Res<String>{
            if let Some((g, tags)) = category.split_once('·') {
                let mut mapped = Vec::new();
                for tag in tags.split('、') {
                    let t = if scope(from).is_empty() {
                        let path = format!("{g}·{tag}");
                        let mut child = book.settings(kind, &path);
                        let label = search::fold(&child.name);
                        if let Some(t) = dest.get(&label) {
                            t.clone()
                        } else {
                            let t = format!(
                                "@{:.32}",
                                format!(
                                    "{:x}",
                                    Sha256::digest(bytes(&(kind, &path, to, &preview["proof"]))?)
                                )
                            );
                            child.rank = 0;
                            book.set_item(key(kind, &format!("{to}·{t}")), Item::C(child), 0)?;
                            dest.insert(label, t.clone());
                            t
                        }
                    } else if tag == leaf(from) {
                        leaf(to).into()
                    } else {
                        tag.into()
                    };
                    if !mapped.contains(&t) {
                        mapped.push(t)
                    }
                }
                Ok(format!("{}·{}", search::parent(to), mapped.join("、")))
            } else {
                Ok(to.to_owned())
            }
        };
        for (k, mut row) in rows {
            row.cat=remap(self,&row.cat)?;
            self.set_item(k, Item::R(row), 0)?;
        }
        for (k, mut plan) in pending {
            plan.cat=remap(self,&plan.cat)?;
            self.set_item(k,Item::P(plan),0)?;
        }
        let mut c = self.settings(kind, from);
        c.hidden = true;
        self.set_item(key(kind, from), Item::C(c), 0)?;
        self.validate(false)
    }
}
impl Book {
    pub(super) fn pick(&self, q: &V) -> V {
        let (kind, group) = (s(q, "kind"), s(q, "group"));
        let query = search::fold(s(q, "q"));
        let browsing = query.trim().is_empty();
        let mut base = picker::choices(q);
        let mut items = Vec::new();
        let mut keys = Set::new();
        let mut add = |root: &str, section: &str, tag: &str| {
            let path = if section == "-" {
                root.to_string()
            } else {
                format!("{root}·{tag}")
            };
            if q["filtering"] != true
                && [root, &path]
                    .iter()
                    .any(|p| self.meta(kind, p).is_some_and(|c| c.hidden))
            {
                return;
            }
            if keys.insert(path.clone()) {
                let rank = self.meta(kind, &path).map_or(0, |c| c.rank);
                items.push((
                    if section == "-" {
                        0
                    } else if rank == 0 {
                        u32::MAX
                    } else {
                        rank
                    },
                    json!([root, section, tag]),
                ));
            }
        };
        for (path, c) in self.paths(kind) {
            let root = search::parent(path);
            if browsing && group != root {
                continue;
            }
            if !browsing
                && !query.split_whitespace().all(|w| {
                    search::fold(&self.display(kind, path)).contains(w)
                        || search::fold(&c.alias).contains(w)
                })
            {
                continue;
            }
            if path == root {
                add(root, "-", root)
            } else if !browsing || !search::valid(kind, path) {
                add(root, "自建细分", leaf(path))
            }
        }
        for row in base["items"].take().as_array().unwrap() {
            add(
                row[0].as_str().unwrap(),
                row[1].as_str().unwrap(),
                row[2].as_str().unwrap(),
            );
        }
        if browsing {
            items.sort_by_key(|(rank, _)| *rank);
            if items.iter().any(|(rank, _)| *rank > 0 && *rank < u32::MAX) {
                for (rank, row) in &mut items {
                    if *rank > 0 {
                        row[1] = json!("全部细分");
                    }
                }
            }
        }
        json!({"items":items.into_iter().map(|(_,row)|row).collect::<Vec<_>>()})
    }
}
