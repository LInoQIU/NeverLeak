# NeverLeak

**当前版本：2.0.0 · Build 55**。见 [更新说明](RELEASE_NOTES.md)、[RC 压力验收](qa/Build55.md) 与 [发布候选说明](docs/BUILD55-RELEASE-CANDIDATE.md)。下方较早版本记录保留为历史，不代表当前版本。

**当前预览：2.0.0-beta.2 · Build 54**。详见 [本版变化](docs/BUILD54-CHANGES.md)、[验收报告](qa/Build54.md)、[实体测试清单](qa/Build54-PHYSICAL.md)。预览包不是正式商店签名版。

## 上一开发预览：2.0.0-beta.1 / Build 53 r3

本版新增 CSV、月年统计、三主题、随手记模板、固定布局首页、流水及计划票据，账户保留原列表。详见[使用指南](docs/BUILD53-USER-GUIDE.md)、[复现构建](docs/BUILD53-BUILD.md)、[本版验收](qa/Build53-r3.md)和[设计规范](DESIGN.md)。

## 上一开发预览：2.0.0-alpha.6 / Build 52

账户页新增分期、订阅与计划记账，只在本地生成流水。未使用计划的旧账本不升级，首次保存计划或确认接收 v5 时先备份。

[本版使用指南](docs/BUILD52-USER-GUIDE.md) · [账本和日期契约](docs/BUILD52-PLAN-RFC.md) · [构建与验收](qa/Build52.md)

---

以下保留之前版本的说明与开发沿革。

<p align="center">
  <img src="docs/showcase/logo.svg" width="94" alt="NeverLeak">
</p>
<h1 align="center">NeverLeak</h1>

> **2.0 测试分支：Alpha 5 · Build 51 r5** · [发布说明](RELEASE_NOTES.md) · [r5 弹窗核验](qa/Build51-r5.md) · [Pixel 实屏与文案审核](qa/Build51-r4.md) · [首版核账记录](qa/Build51.md)。22 币种原币记账、跨币转账与独立手续费；可关闭的公共参考汇率默认联网，账本不发给汇率服务。下方稳定版介绍及历史信息保留供对照。

<p align="center"><strong>一本留在你手机里的 Android 账本。</strong></p>
<p align="center">分开记微信、银行卡和饭卡，合起来看手上还有多少钱。</p>
<p align="center">
  <a href="https://github.com/LinoQIU/NeverLeak/releases"><img alt="Version 1.1.1" src="https://img.shields.io/badge/Release-1.1.1-5579ed"></a>
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-268672">
  <img alt="Rust + Java" src="https://img.shields.io/badge/Rust-Java-b86241">
  <a href="LICENSE"><img alt="Apache 2.0" src="https://img.shields.io/badge/License-Apache_2.0-8063c7"></a>
</p>
<p align="center">
  <a href="https://github.com/LinoQIU/NeverLeak/releases"><b>下载 APK</b></a>　·　
  <a href="GUIDE.md">使用指南</a>　·　
  <a href="UI/README.md">界面图册</a>　·　
  <a href="https://github.com/LinoQIU/NeverLeak/issues">反馈问题</a>
</p>

![NeverLeak 的手机账户页与大屏账户详情](docs/showcase/cover.jpg)

## 打开账本，先看两个数

**当前总余额**告诉你手上还有多少钱。**月结余**告诉你所选月份收入减去支出还剩多少。翻到上个月查账，当前余额依然是今天的数字。

例如，从微信往饭卡充 100 元，记一笔转账。微信少 100 元，饭卡多 100 元，总余额不变。中午刷饭卡花了 13 元，这时餐饮支出才增加 13 元。

## 开始记账

1. 在 [Releases](https://github.com/LinoQIU/NeverLeak/releases) 下载以 `.apk` 结尾的安装包。支持 Android 8.0 及以上，目前使用中文和人民币。
2. 新建一个账户。从今天开始就填现有余额，补记旧账则填开始日第一笔流水发生前的余额。
3. 点底部 **＋** 记下第一笔。换手机时，也可以直接从首页进入 **扫码快速同步**。

> 升级前请先导出加密备份。已安装同为 1.1.1 的较早构建时，请手动下载 Build 44 覆盖安装。

## 日常使用

### 一笔账可以同时属于三个细分

![数字服务分类与多选细分面板](docs/showcase/tags.jpg)

一笔 ChatGPT 月费可以同时选「数字服务 · AI 服务、软件订阅」。以后按任一细分都能查到它，合计只算一次。按调用量付费时，也可以选择「模型接口」。

### 记得买了什么，忘了怎么分类

![用生活用语和组合条件搜索流水](docs/showcase/search.jpg)

搜「小卖部」能关联到零食。再输入「早餐」缩小范围，只有同时满足两个条件的记录才会留下。想精确区分新旧分类，可以用「数字服务·软件订阅」。[查看搜索规则](SEARCH.md)

### 单独核对几笔支出

![批量选择流水和按日查看统计](docs/showcase/batch.jpg)

出游回来，勾选车费、住宿和几顿饭，就能查看选中记录的收支合计。按日期看每天的流水，还能找到漏记的是哪一天。

### 展开手机，边看列表边核对

![折叠屏左侧流水与右侧详情](docs/showcase/fold.jpg)

宽度足够时，流水和详情并排显示。点左侧的下一笔，右侧跟着切换。账户页也可以这样查看余额与关联流水。

<sub>封面和双栏图取自 Build 44，其他功能图取自同系列历史测试构建。画面使用模拟账本，实际布局随屏幕宽度变化。</sub>

## 数据与换机

日常记账无需联网或注册。账本在本机加密保存，可开启应用锁。自动检查更新默认关闭，检查时只向 GitHub 查询版本，不上传账本。

| 你想做什么 | 选择哪个入口 |
| --- | --- |
| 把旧手机的账本带到新手机 | 旧机出示加密二维码，新机扫码，输入密码后核对并合并 |
| 两台手机都有新增记录 | 先合并到一台，再把合并后的账本同步回另一台 |
| 账本较大或两台设备不在一起 | 导出加密同步文件，单独传递密码 |
| 从备份恢复整个账本 | 先备份当前数据，完整恢复会替换本机账本 |

同步传输的是整本账。请勿公开二维码、备份文件或密码。详见[数据格式与兼容性](DATA.md)。

## 从源码构建

使用 JDK 17 和 Android SDK 35。工程包含四种 ABI 的 Rust 动态库，修改 Java 界面可以直接运行下面的命令。

```bash
git clone https://github.com/LinoQIU/NeverLeak.git
cd NeverLeak
bash gradlew :app:assembleDebug
```

Windows 使用 `gradlew.bat :app:assembleDebug`。修改 Rust 后需要先重建动态库，详见[构建指南](GUIDE.md#构建与测试)。自签名调试包请在独立测试设备上安装。

## 项目文档

[AI 接手入口](AI-HANDOFF/START.md) · [可复用设计规范](docs/design-system/README.md)


[工程交接](HANDOFF.md) · [分类规则](CATEGORIES.md) · [测试说明](TESTING.md) · [Build 44 审核](RELEASE-CHECKS.md) · [更新记录](RELEASE-1.1.1.md)

欢迎通过 [Issues](https://github.com/LinoQIU/NeverLeak/issues) 反馈问题。请注明设备型号、Android 版本、应用构建号和复现步骤，截图前请遮住个人账目信息。

---

由 **LiZewei#1999**（[@LinoQIU](https://github.com/LinoQIU)）开发维护。源代码采用 [Apache License 2.0](LICENSE)，再分发时请保留适用的[署名与声明](NOTICE)。
