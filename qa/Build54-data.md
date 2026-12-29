# Build54 旧账与数据可靠性专项（仅合成数据）

## 样本来源
- 本地 NeverLeak Git 提交 `603247a12d536d963a60ce6a3bd2e174d30ca5d0`，`app/build.gradle` 明确 cn.xiaoyu.ledger / versionCode 44 / versionName 1.1.1。
- 从 git object 按字节取出该提交的 engine/Cargo.lock、Cargo.toml、全部 Rust 源；单线程 Rust 1.88.0 --locked --offline 编译。只在独立拷贝加测试模块 generator44.rs。原版引擎生成 1140 字节 v2 样本；SHA256 e0931c3c876d5330623fd608bf4fb66b9c42aa6d2eaaaa8fb44adf7a0a8778f0。
- 样本含两个账户、三笔有效流水（支出、收入、转账）、一次支出改账的修订历史、一条删除墓碑、一笔月预算。原版引擎确认总资产 1358.11，收入 250.45，支出 12.34，预算 500.00 元。Build44 公开源码路径下同名 release APK 已找到，但未以正式 release 签名向 alpha 包覆盖安装。
- Build44 提交原版 Vault.java 与 BackupJob.java 在 Android 35 类路径、JDK17 上编译，用生产 portableFile 生成 test-only 的 b44-synthetic.island。口令 Only-synthetic-b54-check 只用于公开合成测试，非用户口令，绝不可在真实备份使用。备份使用随机盐/IV；重新生成时包哈希自然不同。
- R3 当前生产 Vault 上已测试旧可移植备份导入恢复相同字节、新备份往返、错误口令、4 个截断边界和读取长度保护；这些是标准工厂与格式的互操作/拒绝测试，不是攻击、安全审计或设备 Keystore 证明。

## 跨引擎主机测试
真实旧格式冷启动不重写；首次计划操作才从 v2 提议 v5；未提交/中断保持旧图像、abort 不改旧账本，commit 后每个旧账条目、祖先、墓碑及统计保持，计划预测不算实账。两个逻辑端合并同一基线、重复投递后的幂等、分歧待人工决议再收敛；截断样本在 load/check/preview/apply 各入口全拒绝且 live 快照不变。隐私模式重启后 CSV 拒绝、统计不泄露，解除后导出不丢转账/不复活墓碑。旧账加入 USD 按 1.01+0.02 分 3 期、各次记入汇率 7、变换估值汇率 8，逐次冷加载后历史支出、各账户余额、CSV 和统计仍正确。

## Android 专项（准备完成不等于设备通过，须看正式 Build54 QA 日志）
data54 用例读取测试 APK assets（不是生产包 assets），只允许指定的空白专用模拟器且传 disposable53=yes。用 AndroidKeyStore 和 AtomicFile 实际生产路径在两个独立临时目录测试：旧 .island→v2 、非写入冷启；部分临时文件遗留及主动 failWrite；第一次 v5 写入前让快照目录不可用，必须中止不动原密文；随后可正常升级且有逐字节一致的旧版密文快照。第二逻辑端增量合并、重复合并不变；完整替换恢复原账务总数及金额，当前账本有恢复前快照。返回时重新装载空白 QA 主账本。不测试实机断电、真实双设备间传输、SAF 厂商文件提供器、实际屏幕锁/后台、正式签名升级。
- 复现集成：在 engine/src/tests.rs 注册 `mod data54;`；在安卓烟测器 Build50Smoke.onStart 已有分流前增加 `if(suite.equals("data54")) Build54DataCases.run(this); else`，保留原例程。目标上运行 cargo 全量，以及专用 AVD 下 `-e suite data54 -e disposable53 yes`。
- 账户图标、分类、加密算法、产品代码、账本 schema 均未修改。真实设备、多真机操作/断电及签名前后升级留正式验收。