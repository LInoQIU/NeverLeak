# 验收清单

## 构建与测试

- bash qa/test-panes.sh
- bash qa/test-release.sh
- bash qa/test-qr.sh
- cargo test --release --locked --manifest-path engine/Cargo.toml
- bash assemble-local.sh
- Android Studio 使用 JDK 17、SDK 35 运行 gradlew :app:assembleDebug。Windows 使用 gradlew.bat。
- 修改 Rust 后按 GUIDE.md 安装 NDK 和四种目标架构，执行 bash native.sh，再重建 APK。测试需对应工具链和依赖。

## 场景

- 空账本建立账户，记录收入和支出，转账前后总余额不变。
- 一笔选择三个细分，按任一细分搜索，汇总只计一次。组合词需同时匹配。
- 批量选择、取消、删除与日统计一致。测试大额、负余额和长账户名。
- 加密备份恢复、错误密码、扫码乱序与重复、双方冲突合并。只使用合成账本。
- 窄屏到双栏再收回，保留列表位置；测试实体折痕、大字体、减少动效及键盘。
- 原签名升级验证使用测试设备。没有原签名链无法覆盖已安装正式版。先导出加密备份，避免卸载。

构建 44 的已执行结果见 RELEASE-CHECKS.md。真实折叠屏帧率仍需真机验证。代码变更后按影响范围重新测试。
