//! Build 52: deterministic Gregorian *civil* dates and integer minor-unit splits.
//! No timezone lookup, clock, storage, or locale. The caller supplies the effective
//! date in its chosen accounting timezone. A date is never an epoch-millisecond interval.
use super::{valid_date, Res};

const MIN_YEAR: u32 = 1900;
const MAX_YEAR: u32 = 2199;
const MONTH_START: [u32; 12] = [0, 31, 59, 90, 120, 151, 181, 212, 243, 273, 304, 334];
const DATE_ERR: &str = "计划日期无效";
const CYCLE_ERR: &str = "计划周期无效";
const SPLIT_ERR: &str = "分期金额或期数无效";

const fn leap(y: u32) -> bool {
    y % 4 == 0 && (y % 100 != 0 || y % 400 == 0)
}

const fn days_in(y: u32, m: u32) -> u32 {
    match m {
        2 => {
            if leap(y) {
                29
            } else {
                28
            }
        }
        4 | 6 | 9 | 11 => 30,
        _ => 31,
    }
}

// Days before January 1st of y, from Gregorian 0001-01-01 (ordinal zero).
const fn year_start(y: u32) -> u32 {
    let n = y - 1;
    365 * n + n / 4 - n / 100 + n / 400
}

#[derive(Clone, Copy, PartialEq, Eq, PartialOrd, Ord, Debug)]
struct Civil {
    y: u32,
    m: u32,
    d: u32,
}

impl Civil {
    fn parse(s: &str) -> Res<Self> {
        if !valid_date(s) {
            return Err(DATE_ERR.into());
        }
        let b = s.as_bytes();
        let number = |xs: &[u8]| xs.iter().fold(0u32, |v, c| 10 * v + u32::from(*c - b'0'));
        Ok(Self {
            y: number(&b[..4]),
            m: number(&b[5..7]),
            d: number(&b[8..]),
        })
    }
    fn iso(self) -> String {
        format!("{:04}-{:02}-{:02}", self.y, self.m, self.d)
    }
    fn ordinal(self) -> u32 {
        year_start(self.y)
            + MONTH_START[(self.m - 1) as usize]
            + u32::from(self.m > 2 && leap(self.y))
            + self.d
            - 1
    }
    fn absolute_month(self) -> u32 {
        self.y * 12 + self.m - 1
    }
    fn add_months(self, n: u64) -> Option<Self> {
        let m = u64::from(self.absolute_month()).checked_add(n)?;
        if m >= u64::from((MAX_YEAR + 1) * 12) {
            return None;
        }
        let (y, m) = ((m / 12) as u32, (m % 12 + 1) as u32);
        Some(Self {
            y,
            m,
            d: self.d.min(days_in(y, m)),
        })
    }
    fn add_days(self, n: u64) -> Option<Self> {
        let ord = u64::from(self.ordinal()).checked_add(n)?;
        if ord >= u64::from(year_start(MAX_YEAR + 1)) {
            return None;
        }
        let ord = ord as u32;
        let (mut lo, mut hi) = (MIN_YEAR, MAX_YEAR + 1);
        while lo + 1 < hi {
            let mid = lo + (hi - lo) / 2;
            if year_start(mid) <= ord {
                lo = mid;
            } else {
                hi = mid;
            }
        }
        let mut rem = ord - year_start(lo);
        for m in 1..=12 {
            let len = days_in(lo, m);
            if rem < len {
                return Some(Self {
                    y: lo,
                    m,
                    d: rem + 1,
                });
            }
            rem -= len;
        }
        None
    }
}

#[derive(Clone, Copy)]
enum Step {
    Days(u32),
    Months(u32),
}

impl Step {
    fn parse(unit: &str, every: u32) -> Res<Self> {
        if !(1..=366).contains(&every) {
            return Err(CYCLE_ERR.into());
        }
        match unit {
            "day" => Ok(Self::Days(every)),
            "week" => Ok(Self::Days(every * 7)),
            "month" => Ok(Self::Months(every)),
            "quarter" => Ok(Self::Months(every * 3)),
            "year" => Ok(Self::Months(every * 12)),
            _ => Err(CYCLE_ERR.into()),
        }
    }
    fn at(self, first: Civil, index: u32) -> Option<Civil> {
        match self {
            Self::Days(n) => first.add_days(u64::from(n) * u64::from(index)),
            // Always clamp the original anchor, NOT the previous clamped occurrence.
            Self::Months(n) => first.add_months(u64::from(n) * u64::from(index)),
        }
    }
}

/// Index zero is the first contractual date. Exhaustion past 2199 is not invalid input.
pub(super) fn due(first: &str, unit: &str, every: u32, index: u32) -> Res<Option<String>> {
    let first = Civil::parse(first)?;
    Ok(Step::parse(unit, every)?.at(first, index).map(Civil::iso))
}

/// Returns the first occurrence index whose date is >= day, with a constant number
/// of date calculations. No iteration since plan inception (e.g. daily since 1900).
pub(super) fn first_on_or_after(
    first: &str,
    unit: &str,
    every: u32,
    day: &str,
) -> Res<Option<u32>> {
    let first = Civil::parse(first)?;
    let day = Civil::parse(day)?;
    let step = Step::parse(unit, every)?;
    if day <= first {
        return Ok(Some(0));
    }
    let floor = match step {
        Step::Days(n) => (day.ordinal() - first.ordinal()) / n,
        Step::Months(n) => (day.absolute_month() - first.absolute_month()) / n,
    };
    let result = match step.at(first, floor) {
        Some(d) if d >= day => Some(floor),
        Some(_) => step.at(first, floor + 1).map(|_| floor + 1),
        None => None,
    };
    Ok(result)
}

pub(super) fn after(day: &str, days: u32) -> Res<Option<String>> {
    Ok(Civil::parse(day)?.add_days(u64::from(days)).map(Civil::iso))
}

/// Unsigned magnitude in the account's smallest currency unit. All remainder belongs
/// to the last period. A fee/interest component may be zero. A caller creating rows
/// must separately ensure a payable row is positive and within its ledger amount cap.
pub(super) fn part(total: i64, count: u32, index: u32) -> Res<i64> {
    if total < 0 || !(1..=600).contains(&count) || index >= count {
        return Err(SPLIT_ERR.into());
    }
    let n = i64::from(count);
    Ok(total / n + if index == count - 1 { total % n } else { 0 })
}

#[cfg(test)]
mod tests {
    use super::*;

    fn dates(first: &str, unit: &str, every: u32, expected: &[&str]) {
        for (i, exp) in expected.iter().enumerate() {
            assert_eq!(
                due(first, unit, every, i as u32).unwrap().as_deref(),
                Some(*exp)
            );
            assert_eq!(
                first_on_or_after(first, unit, every, exp).unwrap(),
                Some(i as u32)
            );
        }
    }
    #[test]
    fn month_end_does_not_drift_or_promote_short_month() {
        dates(
            "2023-01-31",
            "month",
            1,
            &[
                "2023-01-31",
                "2023-02-28",
                "2023-03-31",
                "2023-04-30",
                "2023-05-31",
            ],
        );
        dates(
            "2024-01-31",
            "month",
            1,
            &["2024-01-31", "2024-02-29", "2024-03-31"],
        );
        dates(
            "2024-02-29",
            "month",
            1,
            &["2024-02-29", "2024-03-29", "2024-04-29"],
        );
        dates(
            "2023-12-30",
            "month",
            2,
            &["2023-12-30", "2024-02-29", "2024-04-30", "2024-06-30"],
        );
    }
    #[test]
    fn quarters_and_years_restore_original_anchor() {
        dates(
            "2023-08-31",
            "quarter",
            1,
            &["2023-08-31", "2023-11-30", "2024-02-29", "2024-05-31"],
        );
        dates(
            "2024-02-29",
            "year",
            1,
            &[
                "2024-02-29",
                "2025-02-28",
                "2026-02-28",
                "2027-02-28",
                "2028-02-29",
            ],
        );
        assert_eq!(
            due("2096-02-29", "year", 4, 1).unwrap().as_deref(),
            Some("2100-02-28")
        );
        assert_eq!(
            due("1996-02-29", "year", 4, 1).unwrap().as_deref(),
            Some("2000-02-29")
        );
    }
    #[test]
    fn weekly_custom_interval_and_dst_are_calendar_operations() {
        dates(
            "2023-12-29",
            "week",
            2,
            &["2023-12-29", "2024-01-12", "2024-01-26"],
        );
        dates(
            "2024-02-25",
            "day",
            10,
            &["2024-02-25", "2024-03-06", "2024-03-16"],
        );
        dates("2024-03-08", "week", 1, &["2024-03-08", "2024-03-15"]);
        dates(
            "2024-11-02",
            "day",
            1,
            &["2024-11-02", "2024-11-03", "2024-11-04"],
        );
    }
    #[test]
    fn supported_range_and_invalid_requests_are_distinct() {
        for first in [
            "2023-02-29",
            "2100-02-29",
            "2024-02-30",
            "2024-00-01",
            "2024-13-01",
            "2024-1-31",
            "1899-12-31",
            "2200-01-01",
            "aéxx-01-01",
            "",
        ] {
            assert!(due(first, "month", 1, 0).is_err());
            assert!(after(first, 0).is_err());
        }
        for (unit, every) in [("weeks", 1), ("day", 0), ("day", 367), ("year", u32::MAX)] {
            assert!(due("2024-01-01", unit, every, 0).is_err());
            assert!(first_on_or_after("2024-01-01", unit, every, "1900-01-01").is_err());
        }
        assert_eq!(
            after("2199-12-31", 0).unwrap().as_deref(),
            Some("2199-12-31")
        );
        assert_eq!(after("2199-12-31", 1).unwrap(), None);
        assert_eq!(after("1900-01-01", u32::MAX).unwrap(), None);
        for u in ["day", "week", "month", "quarter", "year"] {
            assert_eq!(due("1900-01-01", u, 366, u32::MAX).unwrap(), None);
        }
        assert_eq!(
            after("1900-02-28", 1).unwrap().as_deref(),
            Some("1900-03-01")
        );
        assert_eq!(
            after("2000-02-28", 1).unwrap().as_deref(),
            Some("2000-02-29")
        );
    }
    #[test]
    fn find_first_without_scanning_years_of_backlog() {
        for (first, u, k, day, expected) in [
            ("2024-01-31", "month", 1, "2024-01-01", Some(0)),
            ("2024-01-31", "month", 1, "2024-02-01", Some(1)),
            ("2024-01-31", "month", 1, "2024-03-01", Some(2)),
            ("2024-01-15", "month", 3, "2024-05-01", Some(2)),
            ("2024-02-29", "year", 1, "2025-03-01", Some(2)),
            ("1900-01-01", "day", 1, "2000-01-01", Some(36524)),
            ("2199-12-01", "month", 1, "2199-12-02", None),
            ("2199-12-29", "week", 1, "2199-12-30", None),
        ] {
            assert_eq!(first_on_or_after(first, u, k, day).unwrap(), expected);
        }
        assert!(first_on_or_after("2024-01-01", "day", 1, "2100-02-29").is_err());
    }
    #[test]
    fn every_day_roundtrips_full_supported_gregorian_domain() {
        let epoch = Civil::parse("1900-01-01").unwrap();
        let mut offset = 0u64;
        // Independent nested calendar enumerator also covers 2100, a non-leap century.
        for y in 1900..=2199 {
            for m in 1..=12 {
                let len = if m == 2 {
                    if matches!(y % 400, 0) || y % 4 == 0 && y % 100 != 0 {
                        29
                    } else {
                        28
                    }
                } else if [4, 6, 9, 11].contains(&m) {
                    30
                } else {
                    31
                };
                for d in 1..=len {
                    let expected = Civil { y, m, d };
                    assert_eq!(epoch.add_days(offset), Some(expected));
                    assert_eq!(u64::from(expected.ordinal() - epoch.ordinal()), offset);
                    offset += 1;
                }
            }
        }
        assert_eq!(offset, 109573);
        assert_eq!(epoch.add_days(offset), None);
    }
    #[test]
    fn split_tail_currency_agnostic_and_checked() {
        for (total, expected) in [
            (10000, [3333, 3333, 3334]),
            (100, [33, 33, 34]),
            (101, [33, 33, 35]),
            (2, [0, 0, 2]),
            (0, [0, 0, 0]),
        ] {
            for i in 0..3 {
                assert_eq!(part(total, 3, i).unwrap(), expected[i as usize]);
            }
        }
        assert_eq!(part(i64::MAX, 1, 0).unwrap(), i64::MAX);
        assert!(part(50, 3, 3).is_err());
        assert!(part(50, 0, 0).is_err());
        assert!(part(50, 601, 0).is_err());
        assert!(part(-1, 2, 0).is_err());
        for n in 1..=600 {
            for total in [0, 1, 100, 10000, 999_999_999_999, i64::MAX] {
                let mut sum = 0i128;
                for i in 0..n {
                    sum += i128::from(part(total, n, i).unwrap());
                }
                assert_eq!(sum, i128::from(total));
            }
        }
    }
}
