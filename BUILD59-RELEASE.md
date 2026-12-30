# NeverLeak v2.0.0 · Build 59 正式版源码

应用包名为 `cn.xiaoyu.ledger`，内部构建号为 59。Android 8.0 起可用。签名密钥和密码不在源码包内。

- 参阅 [构建说明](README.md)、[修订记录](RELEASE_NOTES.md) 和 [CSV 加密导出](docs/BUILD59-CSV-ZIP.md)。
- 源码已含四种架构的 Rust 库、ZXing 与 Zip4j。使用 JDK 17、Android SDK 35 及 Gradle Wrapper 构建。修改引擎后请先重编底层库。
- 从此版本的源码独立构建得到的未签名 Release APK 与正式签名前的输入逐字节一致。签名后所有 184 个归档条目的内容保持一致。
- SHA256SUMS.txt 记录正式 APK 的校验值。SOURCE-CONTENTS.sha256 覆盖源码包内除清单自身以外的文件。历史文档和测试记录按原构建号保留。
