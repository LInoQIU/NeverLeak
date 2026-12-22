// Only explicit choices returned by this picker become ledger filters or records.
// Typo tolerance must never widen the set of rows used for a batch operation.
use super::*;

// One insertion, deletion, substitution, or adjacent swap. No quadratic edit matrix.
fn near(a: &str, b: &str) -> bool {
    let n = a.chars().count();
    let m = b.chars().count();
    if n.min(m) < 3 || n.abs_diff(m) > 1 {
        return false;
    }
    let (mut x, mut y) = (a.chars(), b.chars());
    loop {
        let (l, r) = (x.next(), y.next());
        if l != r {
            if n > m {
                return x.eq(r.into_iter().chain(y));
            }
            if n < m {
                return y.eq(l.into_iter().chain(x));
            }
            if x.clone().eq(y.clone()) {
                return true;
            }
            return x.next() == r && y.next() == l && x.eq(y);
        }
        if l.is_none() {
            return true;
        }
    }
}

fn rank(word: &str, text: &str) -> u16 {
    if text == word {
        return 0;
    }
    if text.starts_with(word) {
        return 3;
    }
    if text.contains(word) {
        return 5;
    }
    if word.chars().count() >= 2 {
        let mut rest = text.chars();
        if word.chars().all(|c| rest.any(|x| x == c)) {
            return 8;
        }
        if near(word, text) {
            return 12;
        }
    }
    100
}

pub(super) fn choices(q: &V) -> V {
    let kind = s(q, "kind");
    let group = s(q, "group");
    let query = search::fold(s(q, "q"));
    let words: Vec<_> = query.split_whitespace().collect();
    let mut rows = Vec::new();
    for item in &search::dictionary().picker {
        if item.kind != kind || (words.is_empty() && item.group != group) {
            continue;
        }
        let mut total = 0;
        for word in &words {
            let mut score = rank(word, if item.name=="AI服务" {"ai服务"}else{item.name});
            for (i, alias) in item.keys.iter().enumerate() {
                // Pinyin and initials are only used for category lookup.
                if i < 2 && (word.len() < 2 || !word.is_ascii()) {
                    continue;
                }
                score = score.min(rank(word, alias) + if i < 2 { 2 } else { 1 });
            }
            if item.name != item.group {
                score = score
                    .min(rank(word, item.group) + 6)
                    .min(rank(word, item.section) + 9);
            }
            if score >= 100 {
                total = 10000;
                break;
            }
            total += score;
        }
        if total < 10000 {
            rows.push((total, item.group != group, item));
        }
    }
    rows.sort_by_key(|r| (r.0, r.1));
    json!({"items":rows.into_iter().map(|(_,_,i)|[i.group,i.section,i.name]).collect::<Vec<_>>()})
}

#[cfg(test)]
mod tests {
    use super::*;
    fn hits(term: &str) -> V {
        choices(&json!({"kind":"out","group":"餐饮","q":term}))["items"].take()
    }
    #[test]
    fn ranked_local_lookup() {
        for (term, expected) in [
            ("买房", "买房"),
            ("购车", "买车"),
            ("買車", "买车"),
            ("买房首付", "购房首付"),
            ("房  首付", "购房首付"),
            ("房首", "购房首付"),
            ("买房首负", "购房首付"),
            ("ＭＡＩＣＨＥ", "买车"),
            ("maifnag", "买房"),
            ("gfsf", "购房首付"),
            ("房贷", "房贷"),
            ("滴滴", "打车"),
            ("咖啡", "咖啡"),
            ("首付 交通", "购车首付"),
        ] {
            assert_eq!(hits(term)[0][2], expected, "{term}");
        }
        assert!(hits("不存在的分类").as_array().unwrap().is_empty());
        assert!(hits("工资")
            .as_array()
            .unwrap()
            .iter()
            .all(|r| r[0] != "工资"));
        assert!(hits("").as_array().unwrap().iter().all(|r| r[0] == "餐饮"));
    }
    #[test]
    fn choices_are_unique_and_valid() {
        for (kind, groups) in [("out", &OUT[..]), ("in", &IN[..])] {
            let mut seen = Set::new();
            for group in groups {
                let result = choices(&json!({"kind":kind,"group":group}));
                let rows = result["items"].as_array().unwrap();
                assert_eq!(rows[0][1], "-");
                for r in rows {
                    let key = if r[1] == "-" {
                        group.to_string()
                    } else {
                        format!("{group}·{}", r[2].as_str().unwrap())
                    };
                    assert!(search::valid(kind, &key));
                    assert!(seen.insert(key));
                }
            }
        }
    }
}
