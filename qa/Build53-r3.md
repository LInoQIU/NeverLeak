# NeverLeak Beta 1 · Build 53 r3 验收

## 变更与数据

移除“首页与随手记”的布局管理页面、排序、显隐、序号、恢复默认和旧键的读取/写入逻辑。以真实默认顺序直接渲染各模块；无内容时自动收起，无占位。随手记管理直达、首页模板一键记账、相关撤销与长按调整均保留。首次设置预算入口在记账偏好。未改 Rust 引擎/账本格式、权限、签名或旧用户文件。真实旧偏好兼容判据：测试注入 r2 的倒序和全部隐藏设置，读取界面并比较加密账本与偏好值，不删除它们。

## 证据

- 最终应用 SHA-256：2616a1a03a92f02fabb44c00ab58eec5e62a0c1d3777826d441481f549e6b66c
- 最终测试 APK SHA-256：092287cded5992fff54764ac88a475fd3648fe8f10a5b81b66d2c233faf17595
- Rust 119/119；重新编译运行近期账单日期边界的 24 项 JVM 断言；Gradle 58 项任务完成。
- Rust 工程与依赖锁文件共 36 个，与 r2 归档逐字节一致。四 ABI 与 r2 APK 中的同名 ELF 一致，PT_LOAD 及 APK ZIP 对齐、签名、权限均核验。生产 DEX 不含账户卡面渲染器、旧首页配置键及布局管理控件标识。
- API 36 Google APIs x86_64 专用空白模拟器、仅合成账本，最终这份 APK+测试 APK 的十组均返回 PASS 及 INSTRUMENTATION_CODE: -1。没有操作用户原模拟器或手机。

| 设备用例 | 验证范围 |
|---|---|
| home53 / homeWide53 | 手机与 640dp 双栏，旧“全部隐藏 + 倒序”无效且不被清除；空账单/空模板收起，有内容时顺序为模板、近期账单、最近流水；账户余额区仅宽屏；无“管理首页”按钮；模板管理从设置直达，新增、临时金额、单笔撤销、归档账户、失效分类、隐私保护、预算入口均正常。 |
| list53 / listWide53 | 账户始终用 r2 原列表；r1 的卡面偏好不影响显示；账户标记、排序、单栏/双栏与流水/计划票据保留。 |
| csv53 | 明文风险确认/取消、筛选、实际系统目标文件内容及写入前中断。文件选择器结果由测试控制，非逐按钮手测系统文件浏览器。 |
| stats53 / theme53 | 月年度下钻、缺价和隐私；三主题及 Android 系统深浅变化时未保存草稿保留。 |
| plans52 / plans52Compact / plans52Wide | 原计划记账实际链路；320dp 英文大字号与 640dp 中文双栏的表单、金额横线、主次按钮。 |

~~~text
APK 2616a1a03a92f02fabb44c00ab58eec5e62a0c1d3777826d441481f549e6b66c androidTest 092287cded5992fff54764ac88a475fd3648fe8f10a5b81b66d2c233faf17595 signing certificate e422668eac48a8b9fef77d48ab6efe7bd5f0a69076a6eb3fbbd2a2e667a7722b
Verified R2/R3 signatures, app ID, version, permissions and 16 KiB ZIP alignment.
arm64-v8a 00241fbd7f77ad63f637225a16a7fd2b07c885ade580ad9834a24cb982af3a14 1132720 R2 == R3 == jniLibs; all PT_LOAD >= 16384
armeabi-v7a 3bd5bcb050c5b3bac536d455747ba1f44a8bd84f8e6f11e179b47280198efd95 786000 R2 == R3 == jniLibs; all PT_LOAD >= 16384
x86 d7392a54ffa83098af9238259364b76f1395ccc8c3bec88fba8de091714f8936 1412568 R2 == R3 == jniLibs; all PT_LOAD >= 16384
x86_64 5167b1a812d6d3e49fa42180a58bc3bc60f5fafe72f674a0ae2d141c43c3b7f9 1334616 R2 == R3 == jniLibs; all PT_LOAD >= 16384
Production DEX has no obsolete card or home-layout controls, renderer or preference keys.
~~~

本次 22 张截图均来自同一最终包的合成模拟器测试；随源包与 UI-checks.zip 归档。未在实体手机、真实双机或真实折叠屏测试，不代表可跳过 Beta 2 的老版迁移、恢复和实机验证。
