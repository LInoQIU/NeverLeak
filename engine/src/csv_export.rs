//! Read-only CSV projection. No mutation, quote fetch, staging, clipboard or plaintext cache.
use super::*;
use std::ops::Bound::Excluded;

const SCAN: usize = 128;
const COLUMNS: [&str; 18] = [
    "record_id",
    "date",
    "type",
    "account_id",
    "account",
    "currency",
    "amount",
    "category_id",
    "category",
    "note",
    "to_account_id",
    "to_account",
    "received_currency",
    "received_amount",
    "fee_currency",
    "fee_amount",
    "historical_income_cny",
    "historical_expense_cny",
];
const ZH: [&str; 18] = [
    "流水编号",
    "日期",
    "类型",
    "账户编号",
    "账户",
    "原币币种",
    "原币金额",
    "分类标识",
    "分类",
    "备注",
    "转入账户编号",
    "转入账户",
    "到账币种",
    "实际到账",
    "手续费币种",
    "手续费",
    "历史收入（CNY）",
    "历史支出（CNY）",
];

// Quoting alone does not make an untrusted string safe for a spreadsheet.
// Keep literal quotes reversible; prefix formula-like cells and leading control characters.
// Numeric cells below are generated only from validated integer minor units.
fn text_cell(out: &mut String, value: &str) {
    out.push('"');
    let ignored = |c: char| {
        c.is_whitespace()
            || c.is_control()
            || matches!(
                c,
                '\u{feff}' | '\u{200b}' | '\u{200c}' | '\u{200d}' | '\u{2060}'
            )
    };
    let first = value.trim_start_matches(ignored).chars().next();
    if value.starts_with('\'')
        || value.starts_with(['\t', '\r', '\n'])
        || matches!(
            first,
            Some('=' | '+' | '-' | '@' | '＝' | '＋' | '－' | '＠')
        )
    {
        out.push('\'');
    }
    for c in value.chars() {
        if c == '"' {
            out.push('"');
        }
        out.push(c);
    }
    out.push('"');
}
fn texts(out: &mut String, cells: &[&str]) {
    for (i, c) in cells.iter().enumerate() {
        if i != 0 {
            out.push(',');
        }
        text_cell(out, c);
    }
    out.push_str("\r\n");
}
fn opt_text<'a>(q: &'a V, k: &str) -> Res<&'a str> {
    match q.get(k) {
        None => Ok(""),
        Some(V::String(x)) => Ok(x.as_str()),
        _ => Err("CSV_FILTER".into()),
    }
}
// Ordered stable row IDs, not the truncated/paged list rendered in Java. Java holds
// the book's disk transaction lock and single Rust work queue until the last chunk.
pub(super) fn page(book: &Book, q: &V) -> Res<V> {
    ok(!book.hidden, "CSV_HIDDEN")?;
    let from = opt_text(q, "from")?;
    let to = opt_text(q, "to")?;
    let acct = opt_text(q, "account")?;
    let after = opt_text(q, "after")?;
    ok(
        (from.is_empty() || valid_date(from))
            && (to.is_empty() || valid_date(to))
            && (from.is_empty() || to.is_empty() || from <= to)
            && (acct.is_empty() || id_ok(acct) && book.lookup(acct).is_some())
            && (after.is_empty() || id_ok(after)),
        "CSV_FILTER",
    )?;
    let en = opt_text(q, "displayLang")? == "en";
    let mut out = String::with_capacity(4096);
    if after.is_empty() {
        out.push('\u{feff}');
        texts(&mut out, if en { &COLUMNS } else { &ZH });
    }
    let mut it = book
        .entries
        .range((Excluded(format!("r/{after}")), Excluded("s/".to_owned())));
    let mut last = "";
    let mut count = 0;
    for (k, node) in it.by_ref().take(SCAN) {
        last = &k[2..];
        let Some(Item::R(r)) = &node.data else {
            continue;
        };
        if (!from.is_empty() && r.day.as_str() < from)
            || (!to.is_empty() && r.day.as_str() > to)
            || !r.involves(acct)
        {
            continue;
        }
        let a = book.lookup(&r.a).ok_or("CSV_ACCOUNT")?;
        let moving = r.kind == "move";
        let b = if moving {
            Some(book.lookup(&r.b).ok_or("CSV_ACCOUNT")?)
        } else {
            None
        };
        let typ = match (&*r.kind, en) {
            ("out", true) => "Expense",
            ("out", false) => "支出",
            ("in", true) => "Income",
            ("in", false) => "收入",
            ("move", true) => "Transfer",
            ("move", false) => "转账",
            _ => return Err("CSV_ROW".into()),
        };
        let cat = if moving {
            if en {
                "Transfer".into()
            } else {
                "转账".into()
            }
        } else if en {
            book.label_en(&r.kind, &r.cat)
        } else {
            book.display(&r.kind, &r.cat)
        };
        // Text vs integer-generated decimal is deliberate: user strings never become formulas.
        let currency = r.src();
        let value = fx::fmt(r.value, currency);
        for cell in [last, &r.day, typ, &r.a, &a.name, currency] {
            text_cell(&mut out, cell);
            out.push(',')
        }
        out.push_str(&value);
        out.push(',');
        for cell in [
            &*r.cat,
            &*cat,
            &*r.note,
            &*r.b,
            b.map_or("", |x| &*x.name),
            b.map_or("", Account::ccy),
        ] {
            text_cell(&mut out, cell);
            out.push(',')
        }
        if moving {
            out.push_str(&fx::fmt(r.received(), r.dst()));
        }
        out.push(',');
        text_cell(&mut out, if moving { currency } else { "" });
        out.push(',');
        if moving {
            out.push_str(&fx::fmt(r.fee(), currency));
        }
        out.push(',');
        if r.kind == "in" {
            if let Some(c) = r.booked() {
                out.push_str(&money(c));
            }
        }
        out.push(',');
        let exp = match &*r.kind {
            "out" => r.booked(),
            "move" => r.fee_booked(),
            _ => None,
        };
        if let Some(c) = exp {
            out.push_str(&money(c));
        }
        out.push_str("\r\n");
        count += 1;
    }
    let next = if it.next().is_some() { last } else { "" };
    Ok(json!({"csv":out,"next":next,"count":count}))
}

#[cfg(test)]
mod tests {
    use super::*;
    fn account(b: &mut Book, id: &str, name: &str, ccy: &str) {
        let mut q = json!({"op":"account","id":id,"name":name,"amount":"0","day":"2024-01-01","style":1,"today":"2024-03-01","currency":ccy});
        q["stamp"] = json!(42);
        b.edit(&q).unwrap();
    }
    fn row(b: &mut Book, id: &str, kind: &str, acct: &str, amt: &str, ccy_rate: &str, day: &str) {
        b.edit(&json!({"op":"row","id":id,"kind":kind,"a":acct,"b":"","amount":amt,"cat":if kind=="out"{"餐饮"}else{"工资"},"day":day,"today":"2024-03-01","note":"synthetic","postingRate":ccy_rate,"stamp":42})).unwrap();
    }
    fn fixture() -> Book {
        let mut b = Book::new();
        account(&mut b, "a", "=QA, \"USD\"", "USD");
        account(&mut b, "b", "QA JPY", "JPY");
        row(&mut b, "expense", "out", "a", "2.08", "", "2024-02-29");
        row(&mut b, "income", "in", "a", "12.34", "7", "2024-02-28");
        b.edit(&json!({"op":"row","id":"transfer","kind":"move","a":"a","b":"b","amount":"10","received":"1500","fee":"0.50","postingRate":"7","cat":"转账","day":"2024-02-29","today":"2024-03-01","note":"@test","stamp":43})).unwrap();
        b
    }
    // Independent small RFC-4180 reader for tests, including embedded CR/LF and escaped quotes.
    fn parse(input: &str) -> Vec<Vec<String>> {
        let mut it = input.trim_start_matches('\u{feff}').chars().peekable();
        let (mut lines, mut row, mut cell, mut quoted) = (vec![], vec![], String::new(), false);
        while let Some(c) = it.next() {
            match c {
                '"' if quoted && it.peek() == Some(&'"') => {
                    it.next();
                    cell.push('"')
                }
                '"' => quoted = !quoted,
                ',' if !quoted => row.push(std::mem::take(&mut cell)),
                '\r' if !quoted => {
                    assert_eq!(it.next(), Some('\n'));
                    row.push(std::mem::take(&mut cell));
                    lines.push(std::mem::take(&mut row));
                }
                _ => cell.push(c),
            }
        }
        assert!(!quoted && row.is_empty() && cell.is_empty());
        lines
    }
    #[test]
    fn field_safety() {
        let mut out = String::new();
        texts(
            &mut out,
            &[
                "a,\"b\"\r\n下一行",
                "  =1+1",
                "\t@cmd",
                "－9",
                "'literal",
                "普通",
                "a+b",
            ],
        );
        assert_eq!(
            parse(&out)[0],
            [
                "a,\"b\"\r\n下一行",
                "'  =1+1",
                "'\t@cmd",
                "'－9",
                "''literal",
                "普通",
                "a+b"
            ]
        );
    }
    #[test]
    fn transfer_history_unpriced_integer_and_filters() {
        let b = fixture();
        let before = bytes(&b).unwrap();
        let res = page(&b, &json!({"displayLang":"en"})).unwrap();
        assert_eq!(res["count"], 3);
        let rows = parse(res["csv"].as_str().unwrap());
        assert_eq!(rows[0], COLUMNS);
        assert!(rows.iter().all(|r| r.len() == 18));
        assert_eq!(rows[1][0], "expense");
        assert_eq!(rows[1][4], "'=QA, \"USD\"");
        assert_eq!(rows[1][6], "2.08");
        assert_eq!(rows[1][17], "");
        assert_eq!(rows[2][16], "86.38");
        let r = &rows[3];
        assert_eq!(
            (&r[0], &r[2]),
            (&"transfer".to_owned(), &"Transfer".to_owned())
        );
        assert_eq!(&r[12..], ["JPY", "1500", "USD", "0.50", "", "3.50"]);
        assert_eq!(r[9], "'@test");
        for a in ["a", "b"] {
            let f = page(
                &b,
                &json!({"from":"2024-02-29","to":"2024-02-29","account":a}),
            )
            .unwrap();
            let x = parse(f["csv"].as_str().unwrap());
            assert_eq!(x.iter().filter(|r| r[0] == "transfer").count(), 1);
            assert_eq!(f["count"], if a == "a" { 2 } else { 1 });
            assert_eq!(x[0], ZH);
        }
        assert_eq!(bytes(&b).unwrap(), before);
    }
    #[test]
    fn invalid_filter_rejects_without_changes() {
        let b = fixture();
        for q in [
            json!({"from":"2024-02-30"}),
            json!({"from":"2024-02-02","to":"2024-02-01"}),
            json!({"account":"absent"}),
            json!({"after":"../b"}),
            json!({"from":true}),
        ] {
            assert!(page(&b, &q).is_err());
        }
        assert_eq!(page(&b, &json!({"from":"2025-01-01"})).unwrap()["count"], 0);
    }
    #[test]
    fn stable_paging_no_double_count_or_extra_header() {
        let mut b = Book::new();
        account(&mut b, "a", "A", "CNY");
        for i in 0..(SCAN * 2 + 1) {
            row(
                &mut b,
                &format!("x{i:04}"),
                "out",
                "a",
                "0.01",
                "",
                "2024-02-01",
            );
        }
        let before = bytes(&b).unwrap();
        let mut cursor = String::new();
        let mut joined = String::new();
        let mut counts = vec![];
        loop {
            let part = page(&b, &json!({"displayLang":"en","after":cursor})).unwrap();
            joined.push_str(part["csv"].as_str().unwrap());
            counts.push(part["count"].as_u64().unwrap());
            cursor = part["next"].as_str().unwrap().to_owned();
            if cursor.is_empty() {
                break;
            }
        }
        assert_eq!(counts, [128, 128, 1]);
        let r = parse(&joined);
        assert_eq!(r.len(), 258);
        assert_eq!(r[1][0], "x0000");
        assert_eq!(r[257][0], "x0256");
        assert_eq!(r[257][17], "0.01");
        assert_eq!(bytes(&b).unwrap(), before);
    }

    #[test]
    fn privacy_guard_and_true_zero_vs_missing() {
        let mut b = fixture();
        row(
            &mut b,
            "low",
            "out",
            "a",
            "0.01",
            "0.00000001",
            "2024-02-01",
        );
        b.edit(&json!({"op":"row","id":"nofee","kind":"move","a":"a","b":"b","amount":"1","received":"140","day":"2024-02-01","today":"2024-03-01","note":"", "cat":"转账"})).unwrap();
        let exported = page(&b, &json!({"displayLang":"en"})).unwrap();
        let rows = parse(exported["csv"].as_str().unwrap());
        assert_eq!(rows.iter().find(|r| r[0] == "low").unwrap()[17], "0.00");
        assert_eq!(rows.iter().find(|r| r[0] == "expense").unwrap()[17], "");
        assert_eq!(rows.iter().find(|r| r[0] == "nofee").unwrap()[17], "0.00");
        b.hidden = true;
        let before = bytes(&b).unwrap();
        assert!(page(&b, &json!({})).is_err());
        assert_eq!(bytes(&b).unwrap(), before);
    }

    #[test]
    fn filtered_empty_chunk_crosses_tombstones_legacy_unchanged() {
        let mut b=Book::decode(r#"{"version":1,"hidden":false,"accounts":[{"id":"a","name":"A","base":100,"start":"2024-01-01","style":2}],"rows":[],"budgets":{}}"#.as_bytes()).unwrap();
        for i in 0..SCAN {
            let id = format!("x{i:04}");
            row(&mut b, &id, "out", "a", "1.00", "", "2024-01-01");
            if i % 2 == 0 {
                b.edit(&json!({"op":"delete","id":format!("r/{id}"),"today":"2024-03-01"}))
                    .unwrap();
            }
        }
        row(&mut b, "zlast", "out", "a", "0.19", "", "2024-02-29");
        let before = bytes(&b).unwrap();
        let mut q = json!({"account":"a","from":"2024-02-29","to":"2024-02-29"});
        let first = page(&b, &q).unwrap();
        assert_eq!(first["count"], 0);
        assert!(!first["next"].as_str().unwrap().is_empty());
        q["after"] = first["next"].clone();
        let second = page(&b, &q).unwrap();
        assert_eq!(second["next"], "");
        assert_eq!(second["count"], 1);
        assert_eq!(parse(second["csv"].as_str().unwrap())[0][0], "zlast");
        assert_eq!(b.version, 2);
        assert_eq!(before, bytes(&b).unwrap());
    }
}
