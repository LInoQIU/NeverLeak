<p align="center">
  <img src="docs/showcase/logo.svg" width="104" alt="NeverLeak Logo">
</p>

<h1 align="center">NeverLeak</h1>

<p align="center"><strong>你的账本，由你掌控。</strong></p>
<p align="center">一款轻量、开源的 Android 离线记账应用，由 Rust 驱动账务核心。<br>
Track your money, keep your data.</p>

<p align="center">
  <a href="https://github.com/LInoQIU/NeverLeak/releases"><img src="https://img.shields.io/github/v/release/LInoQIU/NeverLeak?label=Release&color=4379d8&style=flat-square" alt="GitHub Release"></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3c9a69?style=flat-square" alt="Android 8.0+">
  <img src="https://img.shields.io/badge/Rust%20%2B%20Java-Native-cc744a?style=flat-square" alt="Rust and Java">
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-Apache%202.0-8468c9?style=flat-square" alt="Apache 2.0"></a>
</p>

<p align="center">
  <a href="https://github.com/LInoQIU/NeverLeak/releases"><strong>下载 APK</strong></a>
  &nbsp;·&nbsp;
  <a href="#neverleak-20">了解 V2.0</a>
  &nbsp;·&nbsp;
  <a href="#安装与升级">安装与升级</a>
  &nbsp;·&nbsp;
  <a href="https://github.com/LInoQIU/NeverLeak/issues">反馈问题</a>
</p>

---

## NeverLeak 2.0

**记清每一笔，也看清每个账户还有多少钱。**

NeverLeak 不要求注册账号。你可以分别管理现金、微信、支付宝、银行卡及其他账户，记录日常收支、账户间转账和未来计划，再从总览、流水和统计中了解自己的财务状况。

<p align="center">
  <img src="docs/showcase/v2/overview.png" width="205" alt="NeverLeak V2 总览">
  <img src="docs/showcase/v2/entry.png" width="205" alt="NeverLeak V2 英文记账">
  <img src="docs/showcase/v2/currency.png" width="205" alt="NeverLeak V2 资产显示币种">
  <img src="docs/showcase/v2/insights.png" width="205" alt="NeverLeak V2 年度统计">
</p>
<p align="center"><sub>V2.0.0 Build 57 验收界面，采用模拟账本；支持简体中文和英文。</sub></p>

### 核心功能

| 功能 | 说明 |
| :--- | :--- |
| **快速记账** | 收入、支出、转账一体化；支持金额计算、分类搜索、细分分类、备注与日期。 |
| **多账户管理** | 每个账户独立余额；提供金融机构图标、银行卡组织标识及自定义颜色。 |
| **22 种货币** | 账户按原币种记录；支持跨币种转账、手续费、汇率查询与手动设置、资产估值切换。 |
| **流水与统计** | 按账户、分类或日期筛选，支持关联搜索、多选、月度与年度统计、预算和 CSV 导出。 |
| **计划记账** | 管理分期、订阅和周期支出；可设置到期确认或在应用前台自动补记，并查看未来预计支出。 |
| **本地数据** | 加密账本、应用锁、加密备份、二维码及文件跨设备同步，不依赖云端账号。 |
| **界面体验** | 原生 Android 界面、深浅色主题、中英文切换、统一底部导航，以及宽屏和折叠屏布局。 |

### 资产、收支与汇率

NeverLeak 区分账户余额与期间收支。例如，把 100 元从微信转入银行卡并不会增加总资产；如果实际产生手续费，手续费才计入支出。

外币账户保留原币种金额；总资产按最新可用汇率估算，历史收支使用记账时保存的汇率。缺少有效参考汇率的账户会单独提示，而不是把无法估算的金额当成零。网络参考汇率并非实时成交价，记账和手动换算在离线时仍可使用。

## 正式版 Build 59

本源码对应 v2.0.0 正式签名版（Build 59）。[Build 59](docs/BUILD59-CSV-ZIP.md) 的流水表格只以密码保护的 ZIP 导出。Build 58 的改动继续保留。修复隐私显示、备份核对、自动补记和外币统计问题，改善余额卡及统计页排版。[查看修订与验证说明](docs/BUILD58-REVIEW.md)。上方展示图保留了 Build 57 的历史界面。

## 安装与升级

| 项目 | V2.0.0 |
| :--- | :--- |
| 正式版本 | `2.0.0`（Build 59） |
| 交接基线 | `2.0.0`（Build 57） |
| Android | 8.0（API 26）及以上 |
| 支持架构 | arm64-v8a · armeabi-v7a · x86 · x86_64 |
| 正式包名 | `cn.xiaoyu.ledger` |

前往 [GitHub Releases](https://github.com/LInoQIU/NeverLeak/releases)，选择对应正式发布的 APK。各版本的下载文件、变更记录和源代码以对应 Release 为准。

| 场景 | 建议操作 |
| :--- | :--- |
| 首次使用 | 安装正式 APK，创建账户并填写期初余额，点击底部加号记一笔。 |
| 从正式版 Build 57 升级 | 备份后手动下载 Build 59 APK 并覆盖安装。两个构建的版本名相同，应用内检查更新不会提示此次更新。 |
| 从官方 v1.1.1 升级 | 先导出加密备份，再直接覆盖安装正式 V2.0.0。无需卸载旧版。 |
| 从独立 Alpha/Beta 预览版迁移 | 使用加密 `.island` 备份导出及恢复，确认数据无误后再处理旧应用。 |
| 多设备同步 | 先将参与同步的设备升级到兼容版本，再合并账本。 |

> **升级前请保留独立的加密备份。** 新版本可能使用旧版无法读取的数据格式，不应直接降级或卸载原应用来解决升级问题。正式签名版与自行签名的开发包也不可混用。

## 隐私与数据

- 核心记账、搜索、统计及本地数据操作可离线完成，无需注册。
- 账本在本机加密保存，可设置应用锁。更换设备时使用加密备份或同步。
- 可选的更新检查会向 GitHub 查询公开版本信息；在线汇率查询获取公开参考汇率，不上传账本内容。
- 计划记账只影响本地账本，不会发起真实付款、取消订阅或连接银行账户。
- CSV 仅可通过密码保护的 ZIP 导出，解压后为明文表格。恢复账本请使用 .island 加密备份。请勿公开个人账本、同步二维码或备份密码。

## 从源码构建

NeverLeak 使用 **Rust** 处理金额计算、账本、统计及合并逻辑，使用 **Java / Android 原生视图** 实现界面与系统能力。

源代码版本应与目标 APK 对应。若默认分支保留旧版代码，请从对应的 Release 下载 V2.0.0 源码包，而不是把旧版主分支当作 V2.0.0 构建。

准备 JDK 17 和 Android SDK 35，在对应源代码目录运行：

```bash
./gradlew :app:assembleDebug
```

Windows：

```powershell
.\gradlew.bat :app:assembleDebug
```

若修改 Rust 核心，需重新构建相应的 native libraries。自行构建的调试包没有官方发布签名，建议安装在独立测试设备或模拟器中。

## 项目文档

| 文档 | 内容 |
| :--- | :--- |
| [使用指南](GUIDE.md) | 安装、基础操作、备份与同步（与所在源码版本对应） |
| [数据格式](DATA.md) | 账本结构、同步与迁移规则 |
| [分类说明](CATEGORIES.md) · [搜索说明](SEARCH.md) | 分类及离线关联搜索 |
| [测试说明](TESTING.md) · [工程交接](HANDOFF.md) | 本地构建、测试与开发维护 |
| [历史界面图册](UI/README.md) · [Releases](https://github.com/LInoQIU/NeverLeak/releases) | 版本演进与发布记录 |

欢迎在 [Issues](https://github.com/LInoQIU/NeverLeak/issues) 提交问题或建议。反馈时请附上 Android 版本、设备型号、应用构建号及复现步骤；截图前请遮盖个人账目信息。

---

<p align="center">
  由 <a href="https://github.com/LInoQIU"><strong>LiZewei#1999</strong></a> 开发与维护。<br>
  Licensed under the <a href="LICENSE">Apache License 2.0</a> · <a href="NOTICE">第三方许可声明</a>
</p>
