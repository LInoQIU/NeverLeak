# NeverLeak 1.1.0（35）发布交接

2026-12-20 · LiZewei#1999 · [@LinoQIU](https://github.com/LInoQIU) · [项目](https://github.com/LInoQIU/NeverLeak)

## 发布状态

编译、正式签名及附件校验通过。尚未进行真机覆盖安装验证。没有提交、推送、打标签或发布。1.1 按更新检查器要求写作 1.1.0，标签使用 v1.1.0。正式应用 ID 保持 cn.xiaoyu.ledger，最低 API 26，目标 API 35。

| 版本 | 核对依据 |
| --- | --- |
| v1.0.1（29） | 查询时最新公开 Release。已下载 NeverLeak-1.0.1-Release.apk 并核对内部版本、签名和 GitHub 摘要。SHA-256 为 4ddae009fc96f357cc4d4ef45da1ae92407d37afc1995dc4b6971696d1d2af5f。 |
| v1.0.2（33） | 用户交接源码。仅有历史摘要记录，缺少对应正式 APK，无法独立验证文件名和摘要。该版文案仅适用于 33，不能用于 35。 |
| 1.0.3（34） | 上次本地体验构建。应用 ID 独立，不能用体验密钥签署正式更新。 |
| v1.1.0（35） | 以 34 为基础，调整 Gradle、Manifest、应用内兼容提示、文档和版本回归测试。未改变账本格式、权限、JNI 入口或记账规则。 |

仓库公开提交包括 c066196、90139b4 和 5ecdf38。v1.0.1 标签归档内 app/build.gradle 仍声明 1.0.0（26），实际 Release APK 对应版本为 1.0.1（29）。本轮以 5ecdf38 的版本及发布说明比较主要变更。发布时核对目标提交中的版本字段，避免标签与附件再度错位。两份 GitHub 文案分别对照公开 v1.0.1，不能连续当作两个版本的增量说明。若选择 1.1.0，使用该版文案即可。

## 构建核验

- 执行 cargo test --release --locked --offline --manifest-path engine/Cargo.toml，39 项通过。bash qa/test-release.sh 通过 56 项。bash qa/test-qr.sh 通过 10 组共 159 帧。
- bash native.sh 和 bash assemble-local.sh 成功。核对 APK 的 81 个条目、包名、版本、权限、四份原生库与源工程对应二进制一致、ELF 16 KiB 对齐和 zipalign。编译器有旧 API 提示。未在本轮重测手机、折叠屏、跨设备扫码和系统升级。UI 图册及模拟器结果来自 34。
- 审核范围为版本、核心及界面变更、回归测试、打包和更新兼容性。未逐行审计全部依赖。更早的 UI 和测试材料保留原版本标识。
- 旧账可保留原值，新细分会被不支持该值的旧客户端拒绝。使用前先备份并升级同步设备。回退时保留新分类解析能力，以更高内部号和原签名重发，勿卸载或强制降级。

## 正式附件

`NeverLeak-1.1.0-Release.apk`

SHA-256　`6862ca40b7dc9e800bc16d915f5090996a7b11eaca838ba3f80c177f8542923f`

已核对 APK v2、v3 签名和 16 KiB 对齐。API 26、27、28、32、33、35 的证书均与 v1.0.1 一致。签名密钥不随工程分发。

发布前请用测试设备覆盖安装旧正式版并验证账本、应用锁和备份恢复。先导出加密备份，勿卸载旧版。发布文案见 NeverLeak-v1.1.0-GitHub-Final.md。源码目录内的 HANDOFF.md、TESTING.md 和 UI/index.html 包含工程说明、历史验证及界面参考。
