# Build 54 复现与验证

仅在独立解压目录编译。项目仍使用原生 Java、Rust；未新增第三方依赖或权限。测试用例和确知哈希的 Build 44 合成备份只位于 androidTest/qa，不能作为用户备份。

1. 本版本沿用 JDK 17、Gradle Wrapper 8.9、SDK 35、NDK 27.2.12479018、Rust 1.88；为当前主机修正 `tools/build52/Set-LocalEnv.ps1` 路径并 dot-source。以下命令从源码根执行。
2. 以独立空 Cargo 目录运行 `cargo +1.88.0 test --manifest-path engine/Cargo.toml --offline --locked --release`。被忽略的一项为 12,000 笔对比耗时的手动性能基准，不是业务测试跳过；可用 `cargo +1.88.0 test --manifest-path engine/Cargo.toml --offline --locked --release profile_compare_on_large_ledger -- --ignored --nocapture` 另行运行。
3. 再设 `$env:CARGO_TARGET_DIR = Join-Path $PWD '.native54'`（不要复用旧版产物），运行 `& .\tools\build52\Rebuild-Native.ps1`。四个 release 库分别复制到 app/src/main/jniLibs。运行 `.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest --offline --no-daemon --max-workers=1`。
4. 用本地 `qa/verify-build54.py` 校验签名、权限、身份、四 ABI、16 KiB ZIP/ELF 对齐，以及账户图标、配色和布局保护范围。参数为 `--r3-apk`、`--r3-source`、`--native-target`、`--build-tools`。自建 APK 如使用不同 Debug 证书不能覆盖安装已交付的包。不要卸载保存真实账本的应用，也不要提供私钥。
5. Android 仪器运行器是 `cn.xiaoyu.ledger.alpha.test/cn.xiaoyu.ledger.Build50Smoke`，**仅可在预先核对名称的专用空白 AVD** 使用。分组：`ui54`（含窄/宽配置）、`data54`、`access54`、`perf54Seed` → `perf54Measure`、`upgrade54` 及既有 suite。按各组要求 `-e disposable54 yes`、`-e disposable53 yes`、`-e disposable52 yes`；判据须同时返回 PASS 和 INSTRUMENTATION_CODE -1。各独立组从空白合成账本开始；性能/升级/布局序列需要前置数据，不要把它们当独立用例。
6. Build 44 的旧核心、旧版加密导出及其合成输入来历见 `qa/Build54-data.md`。最终证据见 `qa/Build54.md`；除设备明确允许的安装/测试以外，不自动写用户原账本、不触发正式发布。

