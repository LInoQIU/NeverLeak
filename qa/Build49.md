# NeverLeak 2.0 Alpha 3 · Build 49

`2.0.0-alpha.3` · `cn.xiaoyu.ledger.alpha` · 可覆盖同签名的 Build 48 预览版，正式版独立。

## 试用路径

1. 打开「账户 → 安全与偏好 → 分类管理」，切换支出或收入。点大类名称可改名、设置关联词、图标与颜色。点「细分」管理二级项，细分的图标和颜色始终跟随大类。长按分类名拖动，恢复默认排列会保留自建项。
2. 在「记一笔」输入金额与备注，点分类区的加号新建大类。选择大类后，加号用于添加该大类的细分。成功保存分类后自动选中它。分类单独保存，取消记账时已创建的分类仍保留。
3. 默认使用标准模式。简洁模式收起常用细分，精细模式自动展开完整面板。三种模式都可以只记大类。点掉最后一个细分后仍保留大类。
4. 试着给「餐饮」添加「螺蛳粉」，填入关联词「好欢螺」。搜索流水时勾选「仅看原文」可排除关联词。隐藏后历史流水和筛选保留，新记账与最近列表不再显示。
5. 编辑分类时选择「合并到其他分类」。预览显示受影响的笔数、总额和至多五笔示例。可取消。确认后来源隐藏，原流水编号与金额保留。大类之间可以合并，同一大类内可以合并细分。仅无流水引用且不含下属细分的自建项可删除。

[分类管理](../UI/images/b49-category-library.png) · [新建大类](../UI/images/b49-category-edit.png) · [记账选中细分](../UI/images/b49-category-entry.png) · [合并预览](../UI/images/b49-category-merge.png)

## 兼容与回退

- 升级前用 Build 48 导出独立加密备份。含新分类条目的账本或备份要求所有参与同步、恢复的设备升级到 Build 49 或更高兼容版本。记账模式和最近分类只保存在本机，分类定义和顺序随账本保存。
- 首次本机修改分类前生成一份加密快照。合并前也会生成快照，最多保留最近三份合并前快照。可从本机快照恢复。恢复会替换整个账本，包含合并后新记的流水，因此先备份当前数据。快照依赖本机密钥，卸载后无法依靠它恢复。
- 回退客户端时使用旧客户端升级前导出的兼容备份，先在独立环境验证。保留当前包及账本，避免强制降级。源码可从 D 盘 NeverLeak-before49.zip 解压到独立目录。
- 本版没有分期和订阅记录，计划迁移随 Alpha 6 接入。自建分类的拼音、首字母可手动添加为关联词。尚未验证实体折叠屏、厂商系统、真机双端扫码和正式签名安装。

## 本轮验收

| 命令或场景 | 结果 |
| --- | --- |
| `cargo test --offline --release --locked --manifest-path engine/Cargo.toml --quiet` | 66 项通过。覆盖兼容旧账、四笔餐饮样例、别名、隐藏、合并去重、无引用删除、同编号并发修改、不同编号同名及备份往返 |
| `build-native-local.ps1 -UpdateBundledLibraries` | arm64-v8a、armeabi-v7a、x86、x86_64 全部重编。对照 Rust release、jniLibs、APK 三处，四份库分别逐字节一致 |
| `gradlew.bat :app:assembleDebug --offline` | 生成 `app/build/outputs/apk/debug/app-debug.apk` |
| `javac` 与 `java` | PaneTest、ReleaseTest、FrameTest、CalculatorTest 通过 |
| `apksigner verify --verbose`、`zipalign -c -P 16 4`、`aapt2 dump badging` | 签名、对齐、包名、版本和架构通过 |
| `adb shell am instrument -w`，EntrySmoke 的 seed48、upgrade49 | 独立 Pixel 9 Pro XL API 36 测试机，先用 Build 48 写入合成账本，覆盖到 49。两个账户、余额、预算、原流水编号及多选分类核对一致。改名后历史分类回显正确 |
| EntrySmoke 的 library | 记账中新增分类、保留金额账户备注、图标颜色、实际长按拖动、恢复排列、重命名、隐藏与恢复、三模式、取消合并、合并、读取并恢复合并前加密快照均通过 |
| EntrySmoke 的 entry、profile、order、wide | 记账与筛选、账户偏好、34 个账户跨页拖动、宽窄屏与模拟铰链回归通过 |

## 文件范围

- Rust 核心涉及 `engine/src/{lib,library,search,view,sync,tests}.rs`、`engine/src/tests/library.rs` 及四份 `libtide.so`。
- Android 涉及 `app/build.gradle`、`CategoryLibrary.java`、`Core.java`、`Forms.java`、`Session.java`、`Tools.java`、`MainActivity.java`、`DetailPane.java`。
- 测试及说明涉及 `qa/EntrySmoke.java`、`qa/read-entry-shots.py`、`qa/Build49.md`、`DATA.md`、`SEARCH.md`、开发计划和四张合成账本截图。

预览 APK 的 SHA-256 为 `E062F51EBE11FFC3174DED52C65DAC839EE3D617A38FA365CB6B7B76EB53AA42`。

## 单行图文对齐修订

调整 Ui.java、MainActivity.java 和 g_11.xml。普通单行标题按字形垂直居中，日期按钮共用 28 dp 内容高度并保留 48 dp 触控区。Pixel API 36 的 393 dp 宽合成首页截图中，日历、月份与下拉箭头的可见边界中心差不超过 1 个物理像素。多行、省略文字和输入框沿用系统布局。
