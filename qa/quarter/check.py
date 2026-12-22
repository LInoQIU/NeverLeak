"""Cross-check the synthetic QA output using sqlite3, without Android or external modules.
Use a throwaway directory. Input must be the test fixture, never a user's backup.
"""
import csv
import json
import sqlite3
import sys
from pathlib import Path

fixture = json.loads(Path(sys.argv[1]).read_text(encoding='utf-8'))
rows = fixture['rows']
assert len(rows) == 2264 and [a['id'] for a in fixture['accounts']] == ['ac'+str(i) for i in range(6)]
assert {r['id'] for r in rows} == {'q'+str(i) for i in range(len(rows))}
db = sqlite3.connect(':memory:')
db.execute("create table tx(id text primary key, day text, kind text, value integer, a text, b text, cat text)")
db.executemany("insert into tx values(:id,:day,:kind,:value,:a,:b,:cat)", rows)
summary = list(db.execute("""
select day,count(*),sum(kind='out'),sum((kind='out')*value),sum(kind='in'),sum((kind='in')*value),
       sum(kind='move'),sum((kind='move')*value),sum(case kind when 'in' then value when 'out' then -value else 0 end)
from tx group by day order by day
"""))
assert len(summary) == 91
assert min(r[2] for r in summary) == 14 and min(r[4] for r in summary) == 8
assert {r[0] for r in summary if r[1]>40} == {'2024-02-29'}
assert len({(r['kind'],r['cat'].split('·')[0]) for r in rows if r['kind'] != 'move'}) == 17
assert min(r['value'] for r in rows)==1 and max(r['value'] for r in rows)==999999999999
balance = sum(a['base'] for a in fixture['accounts'])
with open('daily.csv','w',encoding='utf-8-sig',newline='') as file:
    out=csv.writer(file)
    out.writerow(['日期','总笔数','支出笔数','支出分','收入笔数','收入分','转账笔数','转账分','净收支分','日末余额分'])
    for r in summary:
        balance += r[8]
        out.writerow([*r,balance])
assert balance == -6001337191111
for m in ['2024-01','2024-02','2024-03']:
    totals=[sum(r[i] for r in summary if r[0].startswith(m)) for i in range(1,9)]
    print(m, *totals)
for account in fixture['accounts']:
    movement=db.execute("""select sum(case when b=? then value when a=? and kind='in' then value
      when a=? then -value else 0 end) from tx""", [account['id']]*3).fetchone()[0]
    print(account['id'],account['base']+movement)
print('PASS',len(rows),balance)
