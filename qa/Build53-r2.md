> 历史验收：本报告是 Build 53 r2。当前 r3 结果请看 [Build53-r3.md](Build53-r3.md)。

# NeverLeak Beta 1 · Build 53 r2 验收

## 交付身份

- 最终应用 SHA-256：0863ea1f60b3154bd3200b5e7c05d71a22c2ff3ae59a381af98c9d2c0701c54a
- 测试 APK SHA-256：bb8315066e04fae00816c984bf906cfadddd257f454def751c7bbe6f60e17a5e
- cn.xiaoyu.ledger.alpha · 2.0.0-beta.1（53）。与 r1 同一 Debug 签名及应用权限，minSdk 26 / targetSdk 35。本版为测试修订，不是正式发布。

## 本次改动与旧数据

生产 APK 已移除账户卡面渲染器、切换控件、单栏/双栏的外观入口及专用偏好访问代码；保留通用卡片组件、账户机构和卡组织图标、原列表及票据。账本 Rust 所有源码及锁定依赖与 r1 源码字节相同，四个 ELF 库与最终 r1 APK 逐字节一致。旧卡面偏好不再读取或用于界面，不进行破坏性删除或格式迁移。

## 实际测试

在仅供测试的 Google APIs API 36 x86_64 模拟器、合成账本上使用同一份最终应用和测试 APK。每组均取得 PASS 和 INSTRUMENTATION_CODE: -1。没有在用户原模拟器或手机安装、清数据或截屏。

| 用例 | 已实际验证 |
|---|---|
| list53 | 先验证默认列表；写入与 r1 格式一致的加密本机卡面偏好、卡面颜色和独立默认付款账户后，再加载并显示原列表。无切换/外观入口，原顺序、Visa 标记、长按及选中保留；查看前后账本和偏好密文不变。支出、跨币转账手续费/到账/汇率、分期/订阅票据、编辑和隐私遮挡均通过。 |
| listWide53 | 640dp 双栏下重复旧偏好测试。保留右侧选中账户详情，无卡面外观按钮。 |
| csv53 | 明文风险确认、取消、系统文档回调、真实系统目标文件字节、筛选、转义及写入前中断。 |
| stats53 | 月/年度统计与明细下钻、缺价与隐私。 |
| theme53 | 深海蓝/晨雾白/系统，真实系统深浅色切换和编辑草稿保持。 |
| home53 | 一键随手记、原笔撤销、临时改金额、隐藏/恢复模块与首页排序。 |
| plans52 / plans52Compact / plans52Wide | 原计划功能、320dp 英文 1.4×、640dp 中文 1.0×，金额分隔线和主次按钮及双栏末行可达性回归。 |

Rust：119/119；Gradle 离线完整重建：58 项任务成功。签名、权限、ZIP 16KiB 对齐、四 ABI ELF 的 PT_LOAD 均核验。另检查应用 DEX 不含旧偏好键或卡面渲染器。

~~~text
APK 0863ea1f60b3154bd3200b5e7c05d71a22c2ff3ae59a381af98c9d2c0701c54a androidTest bb8315066e04fae00816c984bf906cfadddd257f454def751c7bbe6f60e17a5e signing certificate e422668eac48a8b9fef77d48ab6efe7bd5f0a69076a6eb3fbbd2a2e667a7722b
Verified R1/R2 signatures, app ID, version, permissions and 16 KiB ZIP alignment.
arm64-v8a 00241fbd7f77ad63f637225a16a7fd2b07c885ade580ad9834a24cb982af3a14 1132720 R1 == R2 == jniLibs; all PT_LOAD >= 16384
armeabi-v7a 3bd5bcb050c5b3bac536d455747ba1f44a8bd84f8e6f11e179b47280198efd95 786000 R1 == R2 == jniLibs; all PT_LOAD >= 16384
x86 d7392a54ffa83098af9238259364b76f1395ccc8c3bec88fba8de091714f8936 1412568 R1 == R2 == jniLibs; all PT_LOAD >= 16384
x86_64 5167b1a812d6d3e49fa42180a58bc3bc60f5fafe72f674a0ae2d141c43c3b7f9 1334616 R1 == R2 == jniLibs; all PT_LOAD >= 16384
Production DEX has no old account-card renderer or preference accessors.
~~~

本次归档 20 张最终模拟器合成截图，包括账户列表手机/双栏对照。本次旧版偏好用例按 r1 的加密本地格式生成并加载样本，不声称做了真实用户数据升级或物理手机测试。实机性能、真实折叠屏、真实双机同步及断电恢复仍待 Beta 2。
