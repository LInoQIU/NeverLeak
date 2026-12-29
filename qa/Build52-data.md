# Alpha 6 · Build 52 数据兼容与同步专项验收
2026-12-28；宿主 Windows，Rust 1.88.0，Cargo offline/locked/release。所有数据均为本次新建的合成测试，未打开用户账本或操作 Android 设备。

## 真实版本双向验收
- 验证 Alpha5 Build51 r5 冻结 Core ZIP SHA-256：0802ac51b229697a234eb889c5d1ce25f46f43085eb9fa2bdfe7250ed2689655。只从内部开发源码包取出真实 engine/Cargo.toml、Cargo.lock、src 到独立临时目录；没有修改冻结源码。
- 用真实 r5 Engine 通过 load/edit/commit 生成：普通修订+删除墓碑+预算 v2；增加 UnionPay 和 Visa 的 v3；加入 USD、JPY、跨币 $10→JPY1500、$0.50 费用、原币无历史价的支出 v4。
- 用 r5 和 Build52 各自加载三种账本：规范序列化字节完全相同（包括修订/祖先/墓碑），账户原币余额、当月历史收支、预算、缺价计数和当前估值相同。相同数据的同步 preview 不写、apply 后 abort 不改变 live。
- v4 合成基准：cash 8765 分；USD 8950 美分；JPY 1417 日元；2024-03 历史支出 CNY 1585 分（含手续费 350 分），预算 25000 分，缺价 1 笔。测试报价下估值 79395 分，不将估值回填为历史汇率。
- Build52 首次 planSave：formatTransition: live=4, next=5；abort 回 v4 原字节；重新暂存并 commit 后记入美元首期、真实重开 v5 成功。
- 冻结 r5 的 check / preview / apply / load 全部拒读上述真实 v5：旧 v4 live 字节未变、没有残留 staged。未以手写版本头来冒充跨版本兼容。

| 合成账本 | SHA-256 |
|---|---|
| v2.json | eb49dbf1db5e22ef0a176e20a1de855563b4c56d12a194b5705e35977b99409f |
| v3.json | 29c93c28c99ad98ba0b12c95410f5e85e4a0b01e9518ec287be114c4aaf5f016 |
| v4.json | 2d7f759ce559fdb5bc0dbd9278bf9241a25fcb5e594a21838f2b2810a9f8f76f |
| v5.synthetic.json | d3953803138a6fc96380d17b020136d24877797586484a9c4df075d2c3bd0526 |

## 双端与分类专项：8/8 通过
1. A、B 以不同本机时间分别入账同一计划期次：只有一个流水键、只记一次；两方向合并规范字节一致。
2. 不同计划的相同金额/分类/日/备注，以及完全相同的独立手工流水，不走普通“疑似重复”合并。
3. 同一期“已记”与“跳过”需要显式选择，无选择不写；有选择产生联合祖先，再合并旧分支不复活。
4. 删除计划流水或显式以旧版整本恢复后，修订墓碑保留；旧分支重投不恢复已删计划/流水，格式不降级。
5. 一边删账户、一边新计划引用账户：预览显示可处置的关联冲突，保留引用账户可合并，制造孤儿的选择拒写。
6. 分类合并分开列出已入账流水及活跃/暂停计划，原金额不包含预计支出；已结束计划不改，过期 proof 拒绝；未来计划引用仍保护分类不被误删。
7. 单端提前结清、另一端离线继续分期，若组合会超本金则预览/应用拒绝，原账不变。不是自动替用户决定丢弃哪笔。
8. 在首期未到时 A 变更首期日期，B 离线后已按旧日期入账；产生计划关联冲突，选择能解释已发生流水的计划后合并，不改写旧流水日期。

## 文件及用户可复现入口
项目中的已实现文件：engine/src/sync.rs、locale.rs、library.rs、tests/plan_sync.rs。独立专项脚本或日志保留在 Alpha6-QA-data，并非账本。
- qa_data52.py baseline：用锁定源生成并回测 v2/v3/v4。
- qa_data52.py candidate --engine <Build52/engine>：新版本读旧数据、升级/中止并生成实际合成 v5。
- qa_data52.py fence：用冻结老版本验证 v5 拒绝。
- qa_data52.py sync --engine <Build52/engine>：运行上述 8 个双端合并测试；完整工程 cargo test 也会执行。
- 真实运行日志夹：probe-0g2kkp77（基准）、probe-1idwba4t（新版本）、probe-lb7v5ovb（旧版拒绝）、probe-xjto8xit（最终 8/8）。

## 仍待设备验证
Android 同设备加密升级快照、磁盘空间不足/掉电/系统杀进程、SAF/二维码传输、两台真实设备恢复与合并、前台自动补记与系统时区变化、无障碍和多形态 UI。源码已核对 Core.save 的 pre-v5 快照先于原子写，Vault.atomic 有文件同步和写后字节回读；该静态核对不等价于故障注入实测。不要直接用用户账本或默认模拟器覆盖验证。
