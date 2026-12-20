# NeverLeak · 工程交接
 
当前版本 1.1.0（35）的签名状态和验证记录见 [发布交接](RELEASE-CHECKS.md)。

作者 LiZewei#1999（@LinoQIU） · https://github.com/LinoQIU/NeverLeak · Apache-2.0，见 LICENSE 和 NOTICE。

## 接手时先看这里

当前快照为中文、人民币、纯本地的 Android 记账应用。用户打开首页应先读到当前总余额，再看到所选月的支出、收入与结余。切换月份不能把总余额误改成月末余额。用户可以从今天或过去某天开始建账，期初余额指开始日首笔流水前的金额。信用卡允许负余额，还款通过转账处理。

基线 1.1.0，versionCode 35，包名 cn.xiaoyu.ledger，最低 API 26，编译和目标 API 35。版本字段在 app/build.gradle、app/src/main/AndroidManifest.xml 中核对，Updates.java 读取已安装包版本。提交前以当前仓库为准。下次小修可用 1.1.1，内部号需高于所有已分发构建，基线之后至少 36。账本结构版本独立维护。

## 修改入口

Java 路径为 app/src/main/java/cn/xiaoyu/ledger/，Rust 路径为 engine/src/。界面由 Java 构建。继承链从 Ui、Session、Forms 到 MainActivity。

| 任务 | 从哪里读 | 一起检查 |
|---|---|---|
| 首页、流水、统计、账户 | MainActivity.java，首页查 home() | view.rs 的结果、筛选和分页 |
| 卡片、曲线、环图、导航 | Art.java 的 Sea、Trend、Ring、Dock | Ui.java 色值、Icons.java、Hinge.java |
| 录入、编辑、账户选择 | Forms.java 的 Editor 和 Accounts | Session.java 保存与刷新、转账互斥 |
| 锁屏、后台切换 | Session.java、Vault.java | 文件选择、相机返回时的验证与草稿 |
| 存取与业务命令 | Core.java 的 WORK、call、load、save | lib.rs、view.rs、tests.rs |
| 同步、恢复、冲突 | Tools.java 的 Review、sync.rs | DATA.md、取消后原账本完整性 |
| 二维码 | QrSync.java、QrFrames.java | qa/FrameTest.java、相机权限、容量 |
| 加密、定时备份 | Vault.java、BackupJob.java | 外部目录授权、回读、任务延迟 |

先从用户动作找到表单或页面，再沿 Session → Core → JNI → Rust 跟踪请求和结果。Core 用单线程执行器串行处理任务，通过 System.loadLibrary("tide") 加载 libtide.so。变更请求字段时同时检查两端、错误提示和历史格式。仅修改 Rust 文件再跑 Gradle 可能继续打入旧库。

## 已确定的体验

- 总览、流水、统计、账户，独立加号。底栏胶囊本体不透明，外侧与间隙透出列表，禁止整条实色挡板。按住滑动预选、松手切换。减弱动效时仍能操作。
- 总览卡深蓝渐变、右上柔和蓝色曲面、低对比边缘。统计曲线柔光不能盖住数据点。收入绿色、支出避开绿色、转账紫色，标识搭配文字和方向。精确色值见 Ui.java。
- 账户选择显示类型、余额、勾选态，7 项起可搜索。支持下拉关闭并保留草稿。账户名示例按类型区分，如「微信钱包」「招行储蓄卡 · 0628」，不预填真实数据。
- 表单以 600dp 分界，页面以可用宽度 660dp 分单双栏，超 1190dp 限宽。折叠铰链可用时避让。验证横屏、分屏、键盘、系统栏、字体放大和最后一条记录。
- 锁定页只显示「验证身份」，系统可提供备用验证。隐藏金额和应用锁是独立功能。

## 数据与兼容性

账本结构 v2。金额用整数分，日期按本地日历。a/ 是账户，r/ 是流水，b/ 是月份预算。转账只存一条，修改和删除均需同时影响两个余额。完整账本加密写入。接近 48 MiB 明文或 25 万条目上限时先关注峰值内存。列表按页处理。

本机密钥保护账本和快照。跨设备加密文件与扫码共用 TIDE2EX1 容器，PBKDF2-HMAC-SHA256 60 万次，AES-256-GCM。二维码先加密整本账再分片，密码单独传递，超过 60 KiB 改用加密文件。相机可拒绝。外部自动备份须用户选目录，账本变动后约每日检查，不能承诺准点执行。

合并按稳定 ID、rev、past 和删除标记判断，不按设备时间覆盖。双边编辑或删除冲突交用户选择。先预览再确认。A 发给 B 只改变 B，双方均有新增时需反向合并。完整恢复会替换本机账本。未知格式、错误密码、损坏数据须停止写入。改结构时补逐版本迁移、校验、回读、回滚和旧样本测试，详见 DATA.md。

## 开发与验证

在工程根目录执行。JDK 17 或 21，SDK 35。Windows PowerShell 可运行：

```powershell
.\gradlew.bat :app:assembleDebug
```

Linux 或具备相应环境的 Bash 可分项执行。首次构建可能需要下载依赖。Rust 参考版本 1.88，NDK r27c，设置 ANDROID_NDK_HOME。Android SDK 设置 ANDROID_HOME，离线脚本需要 Build Tools 35.0.0。

```bash
cargo test --release --locked --manifest-path engine/Cargo.toml
bash qa/test-qr.sh
bash qa/test-release.sh
# 修改 Rust 时安装目标并重建四种架构
rustup target add i686-linux-android aarch64-linux-android armv7-linux-androideabi x86_64-linux-android
bash native.sh
bash assemble-local.sh
```

未签名输出 build/NeverLeak-unsigned.apk。仅改界面时可使用随附四份库。测试签名使用独立模拟器，避免卸载用户已有正式版。发布前对照原证书、签名轮换关系、版本、四种 ABI、对齐与哈希。构建 33 原正式 APK 的 SHA-256 为 caf835f4a05e9093bc56b5cae66eb685dc2df470cee2961d423dd7c775454223。此值仅用于识别既有文件。

**正式更新依赖单独保管的原签名材料。** 本包不含这些材料，也未确认维护者已备份。Android 8 兼容签名及 Android 9 起的轮换关系见 README。用同名新证书无法证明更新身份。普通本地签名脚本不能视为已经复现原有轮换流程。

## 最小回归场景

| 操作 | 预期 |
|---|---|
| A 期初 1000，B 期初 −100，A 收入 200、支出 30，再转 B 80 | A 1090，B −20，合计 1070，当月结余 170，预算消耗 30 |
| 将转账改成 50，再删除 | 修改后 A 1120、B −50，删除后 A 1170、B −100，总额都为 1070 |
| 同一份同步数据连续导入两次 | 第二次不重复计入。双端分别修改同一笔后再合并应出现选择 |
| 用错密码、截断文件、取消恢复、扫码混组 | 不改变现有账本。正确文件可恢复，乱序完整扫码可预览 |
| 禁止相机、撤销目录权限、后台后返回 | 仍有文件路径，备份失败可见，锁定时不泄露金额 |
| 录入一半展开折叠屏，再关选择器、滚动到末行 | 不丢草稿，选项仍可达，底栏不挡最后一项 |

以上是验收清单。历史记录见 TESTING.md。本次交接验证见 TESTING.md 顶部。后续维护请填写日期、分支及提交、需求、改动位置、格式变化、实测结果与未测项、回退方式、下一步。

## 1.0.1 的维护重点

以下为上一版维护记录，目前已升级到内部版本 33。27 与 29 显示版本相同，28 是修复过程中的内部构建。检查更新比较的是三段版本名，无法提示同名重打包，早期同名用户需要手动覆盖。以后递增显示版本与内部号。正式发布前核对 RELEASE-1.0.2.md 中的哈希。署名 LiZewei#1999（@LinoQIU）。

- 设置入口在 Tools.settings()。MainActivity.resumeBook() 在通过应用锁后触发 Updates.onForeground()。自动检查默认关闭，开启时及返回前台时按上次尝试起算 24 小时。手动检查可提前发起，不自动下载安装。
- ReleaseCheck.web() 优先读取 https://github.com/LInoQIU/NeverLeak/releases/latest 的跳转，限定同一仓库及合法标签。失败时才调用 GitHub REST API。保留超时、大小限制、禁止跟随未知跳转、普通 403 与限流区分。网络请求不能阻塞记账工作线程。
- GitHub Desktop 提交源码到 main 后 Push origin，网页创建正式 Release，标签使用 v 加三段版本号，附正式签名 APK 并设置 Latest。Fetch origin 仅检查远端。不要上传整个交接目录、签名材料或账本。联网失败时其他功能应继续可用。
- UI/README.md 是界面索引。重点检查 Art.Trend 与截图的历史差别、开启和关闭自动检查、API 限流时的备用路径、无网络反馈，以及返回表单不丢草稿。

## 1.0.2（30）批量操作

Forms.accountChooser 使用与选中项相同的 16dp 圆角 selector。MainActivity 维护选择集合与跨页例外 ID，批量操作时用操作条替换导航和加号。列表范围被锁定。Rust view.rs 在分页之前计算选中集合，lib.rs 的 batchPreview 与 batchDelete 校验数量和版本。Core.save 在写账本前生成 batch 快照。Tools.snapshots 提供恢复入口。

回归时建立至少 41 笔数据，覆盖账户两侧转账、跨月、搜索和翻页取消。验证撤销选择不写盘，确认后仅选中流水被标记删除，恢复快照之前需说明整本替换。账户必须单独删除。

## 1.0.2（31）分类与搜索（历史）

先看 UI/images/b31-filters.png、b31-details.png 和 b31-related.png。Ui.expenseColor 为大类指定固定颜色，细分继承其颜色与图标，收入图标保持 MINT。Forms 负责新建、编辑与草稿，MainActivity 处理筛选、搜索及批量确认。

Rust 的 engine/src/categories.txt 每行以空格分隔方向、大类、细分和别名，短横线表示不限定细分。既有分类值会随账本传输，避免重命名或删除。新增词条须重新运行 Rust 测试并编译四种架构。search.rs 在搜索时匹配完整别名，原文按包含关系匹配，不改写旧流水。统计按大类汇总。精确范围用分类筛选。注意未细分的旧账可以是关联候选，清除筛选或切换原文匹配后要重新确认删除范围。

构建 30 与 31 的显示版本相同，检查更新不会提示。升级双方后再同步带细分的账本。回归覆盖大类和细分、未细分旧账、微信 外卖、外卖骑手工资、切换仅看原文、隐藏金额、批量操作及备份往返。验证详情见 TESTING.md。

## 1.0.2（32）界面调整

当前入口位于「账户 → 数据与设置」。MainActivity.header 不再创建齿轮。同步与备份各保留一个直接入口。Tools.settings 只列应用锁、本机加密、减弱动效、检查更新、使用说明。Updates 的前台提示也指向账户页。保留应用锁系统验证逻辑和默认关闭的自动检查。

MainActivity.search 仅提供输入框和提交动作，键盘可提交，Rust 搜索规则未变。多选栏在 resize 中设置四边相同内距，按钮使用 MATCH_PARENT 填满可用高度，端部等宽。颜色、描边及按下反馈均沿用原生控件。进入低高度窗口时同步缩小内距。布局回归要覆盖窄屏全选后的「取消全选」字样、较长笔数、横屏和大屏。

本次未修改账本格式。同版本名需要手动覆盖安装。若需回退界面，应基于构建 31 源码还原相应改动，以更高内部版本号和原签名发布。先备份，勿卸载或强制降级。详见 TESTING.md。

## 1.0.2（33）首页扫码与账户表单

MainActivity.home 仅在 accounts.length() 为零时显示「开始记账 → 扫码快速同步」。点击调用 QrSync.request，与账户页同一套权限申请、相机、分帧、密码及合并流程。不要在首页绘制时请求权限。添加账户后首页改为显示最近流水，从「账户 → 跨设备同步」继续扫码。

Forms.account 共用新增和编辑表单。accountField 根据实际可用宽度及字体缩放，在并排和上下排布之间切换。改布局不重建输入框，保留输入与焦点。日期与正负号共用末端操作列。accountAction 仅在编辑时显示关联流水和删除入口。回归必须保留删除确认、有关联流水时禁止删除、负起始余额、动态示例和早于今天的起始日期。

资产与账本结构未变，覆盖更新需要原签名。若回退界面，按构建 32 源码还原相关改动后使用新的更高版本号重打包，不要卸载。参见 TESTING.md。


## 2026-12-20 · 1.0.3（34）记账、分类与流水

以用户提供的 Build 33 源码快照为基线，无本地 Git 历史。只读查询公开 main 返回 5ecdf38，提交标题为 1.0.1，未据此替换本地文件。未向远端写入或发布。

- Forms.java 共用大类网格、细分面板、分类搜索以及账户表单的字段和操作样式。Editor 按收支方向保存本轮选项，只有明确点选才写回。转账沿用双账户互斥。Ui.java 清除旧日期按钮。Tools.java 补充使用说明。
- MainActivity.java 收拢流水筛选与统计，多选确认显示搜索模式。日期入口统一在页头，空结果可保留条件跨月查找。Forms.monthPicker 仅在流水页提供全部日期。
- Rust 在 lib.rs 注册 pickCategory，picker.rs 计算候选，search.rs 与 categories.txt 共用词典。详见 DATA.md、CATEGORIES.md 和 engine/src/tests.rs。应用仍使用原包名和账本 v2。四份 libtide.so 已更新。
- 构建文件为 app/build.gradle、app/src/main/AndroidManifest.xml、assemble-local.sh。测试见 TESTING.md 和 qa/EntrySmoke.java。签名材料由发布者保管。回退 UI 应保留新分类解析能力，恢复旧界面后以更高版本号和原签名发布。完整回退旧核心可能无法读取新增分类，先保留完整备份，禁止直接卸载正式版或强制降级。
