# Build 49 发布源码包核验

- 版本：2.0.0-alpha.3（Build 49），Android 包名 cn.xiaoyu.ledger，Debug 测试包 cn.xiaoyu.ledger.alpha。
- 来源：v2-redesign 分支的当前工作树；包含已修改和未跟踪但未被 Git 忽略的源码。未回退到旧提交。
- 原始快照：298 个文件，包含 Java、Rust、资源、Gradle、Cargo 锁文件、四种 ABI 的原生库、构建及测试脚本、许可与文档。未包含 .git、构建缓存、本机 local.properties、签名密钥、APK 或账本数据备份。
- 已验证 ZIP 完整性、版本号以及最新分类实现是否存在；源码打包时复核桌面最新 Build 49 APK 的四个 libtide.so 与工作树中的对应文件 SHA-256 一致。
- 最新测试 APK 的 SHA-256：`e062f51ebe11ffc3174ded52c65dac839ee3d617a38fa365cb6b7b76eb53aa42`。APK 不在本源码包中。
- 源码文件未经改写。原有文档中的历史版本及校验值保留；本次新增 RELEASE_NOTES.md 与本核验说明。
- 开发记录中的 Rust 66 项测试、Pixel 覆盖升级、分类及 UI 回归通过；此次打包未重新编译或运行模拟器，真机及双机同步仍待验证。

发布时建议创建标签 v2.0.0-alpha.3，勾选 Pre-release；先备份真实账本，勿公开任何私有账本或签名密钥。
