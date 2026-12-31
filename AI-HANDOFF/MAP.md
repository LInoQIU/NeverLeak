# Build 60 · 当前基线

当前包名为 `app.neverleak.android`。请参阅 [Build 60 迁移与验证说明](../BUILD60-RELEASE.md)。下面是历史记录，其中旧包覆盖安装说明不适用于 Build 60。

---

# 源码导航

| 需求 | 首先查看 |
| --- | --- |
| 页面、导航、双栏、过渡 | MainActivity.java、DetailPane.java、PanePlan.java、Hinge.java |
| 视觉组件、颜色、卡面 | Ui.java、Art.java、Icons.java、res/drawable |
| 表单、日期、选择 | Forms.java、Tools.java |
| JNI 与账务计算 | Core.java、engine/src/lib.rs、view.rs |
| 分类与搜索 | engine/src/categories.txt、search.rs、search/、CATEGORIES.md、SEARCH.md |
| 同步与冲突 | engine/src/sync.rs、QrSync.java、QrFrames.java、DATA.md |
| 加密和锁 | Vault.java、Session.java、DATA.md |
| 备份与更新 | BackupJob.java、Updates.java、ReleaseCheck.java |
| 构建 | app/build.gradle、engine/Cargo.toml、native.sh、assemble-local.sh |

Java 路径为 app/src/main/java/app/neverleak/android/。从 Core.java 核对 JNI 调用及 Rust 返回结构。余额由 Rust 按整数分计算，转账影响两账户，收支汇总排除内部转账。多细分只影响检索和展示，金额只计一次。
