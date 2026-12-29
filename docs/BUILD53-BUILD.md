# Build 53：本地构建和设备测试

在**新解压**的 Build 53 源码目录下运行。保留原生 Java + Rust，不引入新依赖。需要本地已有 Rust 1.88、JDK 17、Android SDK 35、NDK 27.2.12479018 和离线 Gradle/Cargo 缓存。检查并按本机修改 `tools/build52/Set-LocalEnv.ps1` 的路径，勿混用其他版本的 Cargo 输出。

```powershell
. .\tools\build52\Set-LocalEnv.ps1
$env:CARGO_TARGET_DIR = Join-Path $PWD '.qa53-host'
cargo +1.88.0 test --locked --offline --release --manifest-path engine/Cargo.toml
if ($LASTEXITCODE) { throw 'Rust tests failed' }
$env:CARGO_TARGET_DIR = Join-Path $PWD '.qa53-native'
# 首次执行时应使用不存在或确定只属于本解压版本的目录，不复用 Alpha 6 的 native-target。
& .\tools\build52\Rebuild-Native.ps1
.\gradlew.bat :app:assembleDebug :app:assembleDebugAndroidTest --offline --no-daemon --max-workers=1 '-Dorg.gradle.jvmargs=-Xmx448m -XX:MaxMetaspaceSize=256m -Dfile.encoding=UTF-8'
if ($LASTEXITCODE) { throw 'APK build failed' }
```

Android 专项由 `cn.xiaoyu.ledger.Build50Smoke` 运行。每一组只在**单独新建、预先核对名称的空白模拟器**和合成数据上执行，不要在个人账本、用户原模拟器或任何手机运行。安装刚构建的 Debug 与 androidTest；分别从全新测试账本执行 `-e disposable53 yes -e suite csv53|stats53|theme53|home53|homeWide53|list53|listWide53`（竖线表示选择一组），`am instrument -w -r` 目标为 `cn.xiaoyu.ledger.alpha.test/cn.xiaoyu.ledger.Build50Smoke`。依据它输出的 `PASS <suite>` **以及** `INSTRUMENTATION_CODE: -1` 判定，不以安装成功代替操作通过。

回归 `plans52` 需 `-e disposable52 yes`。它先创建合成账本；紧接着在不清除这个模拟器数据的前提下跑 `plans52Compact` 和 `plans52Wide`，分别为 320dp/英文 1.4× 与 640dp/中文 1.0×。更改的分辨率、密度、字号应在该模拟器上恢复。

成包后查 `aapt dump badging` 的身份、权限与签名关系，核对四个 Cargo 输出和 APK 里的 `lib/<ABI>/libtide.so` 完全相同，检查 ELF 的 PT_LOAD 对齐，以及 `zipalign -c -P 16 4`、`apksigner verify --print-certs`。本次实测的哈希和限制以 `qa/Build53-r3.md` 为准。自建环境的 Debug 证书可能不同；**不要覆盖安装不匹配签名的包，更不要为绕开签名冲突卸载有账本的应用。**

