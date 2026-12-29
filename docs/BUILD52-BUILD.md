# Build 52｜本地开发与复验

从本版 source.zip 或 dev.zip 解到新的独立目录（两者择一，dev 包只略过 Build 50 前的历史 UI 图）。原始公开源码仍属各自许可；本包不含用户账本、生产密钥或汇率快照，不会自动安装或打开手机。本机验证环境：JDK 17、Android SDK 35、NDK 27.2.12479018、Gradle Wrapper 8.9、Rust 1.88.0。新机器须自行准备相同依赖、Cargo/Gradle 缓存与四个 Android targets。

在源码根的 PowerShell 运行（D 盘路径按本机实际情况调整）；以下均不操作设备：

    . .\tools\build52\Set-LocalEnv.ps1
    cargo +1.88.0 test --manifest-path engine/Cargo.toml --locked --offline --release
    if ($LASTEXITCODE) { throw 'Engine tests failed' }
    & .\tools\build52\Rebuild-Native.ps1
    .\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest --offline --no-daemon --max-workers=1 '-Dorg.gradle.jvmargs=-Xmx448m -XX:MaxMetaspaceSize=256m -Dfile.encoding=UTF-8'
    if ($LASTEXITCODE) { throw 'APK build failed' }

核查 app/build/outputs/apk/debug/app-debug.apk 的包名、Build 52、四 ABI、16 KiB zipalign 和正常 apksigner 验签。四库须各自与 engine/target 下对应 release/libtide.so 及包内 lib/<abi>/libtide.so 完全相同。不同本机构建/debug 密钥、APK 压缩等可能造成整体 APK SHA 不同；该版正式测试交付件以发行 SHA256SUMS.txt 为准，不保证其他机器重编出同一容器指纹。

运行 qa/check-fx51r2-ui.py 与 qa/check-fx51r3-ui.py 可核对继承的两组表单/文案回调；7 组无安卓主机 JVM 测试入口及框架见原项目 TESTING.md 与 r5 交接 BUILD-WINDOWS.md。Engine 的新测试位于 engine/src/plan_math.rs、engine/src/tests/plan_{guards,sync,business}.rs。

Android instrumentation APK 位于 app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk；plans52 场景会在**全新、获准、专用空预览环境**创建合成账本，只可在核对 AVD 身份、应用包名和版本/签名后使用。不得在有真实账本或他人手机运行。测试/生产 APK 在本次验证时的 SHA 及实际执行边界见 qa/Build52.md。完整源归档和 dev 包可通过 qa/package-build52.py 生成，此脚本需要已验证的 r5 完整源码 ZIP 作白名单基线，且只接受全新的输出文件夹。
