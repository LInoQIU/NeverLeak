# Build 51 r5 · 确认框文案回归

**变更边界**：与已冻结的 r4 完整源包逐文件比较，正式代码只有 `FxUi.java` 一行确认框正文不同。标题、切换/取消按钮、`fxBase` 写入、显示与核算逻辑均未改。资产解释、历史人民币统计和预算帮助保留。APK 的清单、资源和四个 ABI 原生库与 r4 对应条目按字节一致。

- 从总览和账户页共用的生产入口 `baseControl → chooseBase → 选择币种 → confirm` 测试。主机用例执行生产选择回调并捕获实际确认正文；22 币种 × 中/英共 44 组全通过，确认之前不改偏好。另查重复选当前币种、取消不写、确定后的原有回调。
- 明确断言 CNY 中文等于「总资产将以人民币（CNY）显示。账户原币余额、历史收支和预算均不受影响。」；选 USD、JPY 等不得沿用上一次目标货币，英文同样使用当前目标币种名称及代码。中英文当前资产/历史口径、缺价/过期、隐私和恢复提醒的既有主机回归通过。
- 离线单 worker `:app:assembleDebug :app:assembleDebugAndroidTest` 成功，Android 测试新增英文弹窗断言；**本轮未执行 Android 设备测试，没有访问 5554 或现有账本**。r4 的 Pixel 截图是历史记录，不作为 r5 截图。
- `cn.xiaoyu.ledger.alpha`，`versionCode 51 / versionName 2.0.0-alpha.5`，minSdk 26、targetSdk 35；v2 验签及 16 KiB 对齐通过。签名证书 SHA-256：`e422668eac48a8b9fef77d48ab6efe7bd5f0a69076a6eb3fbbd2a2e667a7722b`，与 r4 相同。

APK 3,090,145 字节，SHA-256：`add730a1eedede9a256c6048040dc7e12ec6117c2f79fb0768042d9384d55b47`。打包不覆盖 r4，开发/完整源码归档均逐文件验证。
