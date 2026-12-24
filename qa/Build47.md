# NeverLeak 2.0 Alpha 1 · Build 47

从 `v2-redesign` 的 `0b57e52` 开始，保留 Build 44 的账本格式、存折类型和需求草案。Debug 包使用 `cn.xiaoyu.ledger.alpha`，桌面名称为 NeverLeak Alpha，账本、快照、密钥与正式版相互独立。仅用于试用。正式应用 ID 和 JNI 入口保持不变。

## 试用路径

- **总览**　月预算压缩成一行。切换月份时，当前余额仍按全部实际流水计算。
- **记一笔**　点加号进入，长按可先选支出、收入或转账。点大类后即可完成。常用细分可就地多选，最多三项。点「更多」可查完整列表，退出时放弃面板内未确认的选择。取消全部细分会保留大类。
- **金额**　输入 `36+0.5` 可预览 36.50。先乘除后加减，乘除每一步四舍五入到分。「再记」在写入成功后沿用账户、日期和收支方向，清空金额、备注和分类。横屏和大字模式可滚动表单查看所有按键。
- **统计**　日均支出按自然日计算，包含零消费日。本月截至今天，历史月取整月，未来月份显示「—」。转账不计入。例：23 天累计 47.50 元，日均 2.07 元。
- **账户**　长按账户，拖到目标行松手。靠近列表上下边缘会滚动或翻页，放到列表外取消。顺序只在本机保存，记账及转账共用。
- **启动**　在「账户 → 安全与偏好 → 启动页面」选择总览、流水、账户或直接记账。直接记账在解锁且已有账户后打开。进程存活时回到应用保留原表单，未实现进程被杀后的草稿恢复。

## 本轮验证

在 D 盘工作树中加载 `dev-env.ps1` 后执行。

| 命令或测试 | 结果 |
| --- | --- |
| `cargo test --offline --release --locked --manifest-path engine/Cargo.toml --quiet` | 61 项通过，含日均支出、闰年、舍入和未来月 |
| `.\build-native-local.ps1 -UpdateBundledLibraries` | 重编 arm64-v8a、armeabi-v7a、x86、x86_64 |
| `.\gradlew.bat :app:assembleDebug --offline` | 生成 `app/build/outputs/apk/debug/app-debug.apk` |
| `apksigner verify --verbose` 与 Python zipfile 比对 | 签名有效。APK、jniLibs、Rust release 目录中的四份对应库逐字节一致 |
| `javac` 和 `java` | PaneTest、ReleaseTest、FrameTest、CalculatorTest 均通过 |

Pixel 9 Pro XL API 36 使用只读临时实例，测试数据全部为合成数据。通过 `adb shell am instrument -w` 运行 EntrySmoke，目标为独立 Alpha。默认套件验证记账、细分取消、搜索、再记、日均统计。参数 `-e suite wide` 覆盖窄屏、双栏、模拟铰链、隐私遮挡和多选。参数 `-e suite order` 使用 34 个账户验证跨页拖动和启动偏好。每套从独立的空测试账本开始。

仍需真机验证厂商隐藏手势条、实体折叠屏、应用锁生物识别及正式签名覆盖升级。账户排序不参与同步。多币种和汇率、英文、全球银行图标、自定义分类库、分期与订阅待后续阶段开发。

回退时直接打开原正式版。Alpha 账本不会自动合并回正式版，卸载 Alpha 前请先导出需要保留的测试数据。源码可从 `0b57e52` 另建工作树复现开发前的状态。
