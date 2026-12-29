# NeverLeak 界面参考

## Alpha 5 · Build 51 r4

Pixel 9 Pro XL 模拟器（API 36）最终 APK 的系统截图局部：[空金额](images/b51-r4-amount.png) · [数字](images/b51-r4-typed.png) · [表达式](images/b51-r4-expression.png) · [再记/完成](images/b51-r4-buttons.png) · [资产显示币种弹窗](images/b51-r4-currency.png)。详见 [实屏验收](../qa/Build51-r4.md)。不同于物理手机实测。

## 2.0 Alpha 4（50）

[全球账户图标](images/b50-icon-search.png) · [英文账户](images/b50-accounts-en.png) · [语言设置](images/b50-settings.png) · [中文记账](images/b50-entry-zh.png) · [英文记账](images/b50-entry-en.png) · [窄屏](images/b50-narrow.png) · [双栏](images/b50-wide.png) · [同步预览](images/b50-sync-en.png)。全部使用合成测试数据。

## 1.1.1（44）

Android 9 模拟器，合成数据。中间帧使用指定进度绘制。

- [账户单栏](images/b44-phone.png)
- [展开起点](images/b44-start.png)
- [展开 50%](images/b44-mid.png)
- [展开结束](images/b44-wide.png)
- [分隔铰链 50%](images/b44-hinge.png)
- [单日流水](images/b44-list.png)
- [单栏月份](images/b44-monthPhone.png)
- [双栏月份](images/b44-monthWide.png)
- [全部日期](images/b44-all.png)
- [双栏单日](images/b44-day.png)
- [窄屏单日](images/b44-dayPhone.png)

## 1.1.1（43）

Android 9 模拟器，合成测试账户。

- [选择月份](images/b43-month.png)
- [快速选年](images/b43-years.png)
- [末年边界](images/b43-last.png)
- [支出分类](images/b43-catalog.png)
- [数字服务多选](images/b43-digital.png)
- [双栏日期范围](images/b43-wide.png)

## 1.1.1（42）

Android 9 模拟器，8 笔合成测试流水。

- [饭卡充值](images/b42-charge.png)
- [食堂支出](images/b42-canteen.png)
- [双栏多选](images/b42-batch.png)

## 1.1.1（41）

Android 9 模拟器，3,000 笔合成测试流水。

- [小卖部关联](images/b41-snack.png)
- [两个条件同时命中](images/b41-pair.png)
- [双栏三个条件](images/b41-triple.png)
- [跨页核对](images/b41-batch.png)

## 1.1.1（40）

Android 9 模拟器，合成压力数据。大额和负数为测试边界。

- [日统计](images/b40-day.png)
- [多选收支](images/b40-mobile.png)
- [已选流水按日汇总](images/b40-days91.png)
- [单账户转账净变动](images/b40-transfer.png)
- [平板日统计](images/b40-tablet.png)
- [双栏多选](images/b40-batch.png)
- [单日流水](images/b40-ledger.png)

## 1.1.1（39）

Android 9 模拟器，合成数据。旧截图中的勾号与选择方式已更新。

- [600dp 双栏金额](images/b39-ledger600.png)
- [720dp 流水详情](images/b39-ledger720.png)
- [细分三选](images/b39-picker.png)
- [小卖部关联零食](images/b39-search.png)
- [流水关联匹配](images/b39-result.png)

## 1.1.2（37）

Android 11 模拟器，320 dpi。以下是通过应用视图直接绘制的合成账本截图，尺寸以 dp 标注，实际像素为两倍。铰链为注入坐标，系统栏不在图中。点击图片文件查看原图。

- [流水 · 日期、多选和编辑](images/b37-controls.png)　720 × 794 dp
- [折叠屏 · 流水与详情](images/b37-ledger.png)　720 × 794 dp
- [折叠屏 · 总览](images/b37-home.png)　720 × 794 dp
- [平板横屏 · 账户与月流水](images/b37-tablet.png)　1080 × 740 dp
- [平板竖屏 · 统计](images/b37-stats.png)　840 × 1000 dp
- [全面屏 · 总览](images/b37-phone.png)　393 × 852 dp
- [窄外屏 · 总览](images/b37-narrow.png)　320 × 740 dp
- [分栏临界宽度](images/b37-threshold.png)　600 × 780 dp
- [模拟 24 dp 竖向铰链](images/b37-hinge.png)　720 × 794 dp
- [低矮横屏 · 滚动中](images/b37-landscape.png)　790 × 338 dp

## 历史图册


首页空账本及账户表单以 b33 开头的三张图为准，设置及多选参考 b32。历史图片中仍有顶部齿轮或旧多选栏。四个主页面从左至右为总览、流水、统计、账户。以 b31 开头的图片来自构建 31。另见下方 b34 的新记账和流水界面。其他历史图中，除更新页取自内部构建 27，批量操作来自构建 30，其余均取自早期测试。均为测试数据，包含视图截取和模拟尺寸，不代表真机拍摄。分辨率是 PNG 像素，dp 是测试窗口。

样式以 Ui.java 为准。背景 #151F29，面板 #1F2C39，强调 #36A9FA，收入 #50D8A0，转账 #B39AFF。胶囊本身不透明，外侧保留底下内容。按住切页和减弱动效等行为以 HANDOFF.md 为准。

[打开离线图册](index.html)



## 构建 34 的界面

Android 11 独立体验包使用虚构测试数据。以下为 360 × 780 dp 模拟器原图。

- [新建流水 · 未选择](images/b34-entry.png)
- [餐饮细分](images/b34-meal.png)
- [细分只读回显](images/b34-chosen.png)
- [居家 · 买房与贷款](images/b34-house.png)
- [拼音纠错 · 买房](images/b34-search.png)
- [流水汇总与关联结果](images/b34-history.png)
- [日期范围](images/b34-period.png)

## 构建 33 的界面

- [首页扫码快速同步](images/b33-empty.png)
- [新建账户](images/b33-add.png)
- [编辑账户](images/b33-edit.png)

## 构建 32 的界面

- [多选操作栏](images/b32-batch.png)
- [搜索流水](images/b32-search.png)
- [数据与设置](images/b32-account.png)
- [安全与偏好](images/b32-preferences.png)

## 主页面

### [总览](images/phone.png) · 585×1245 px

MainActivity.home、Art.Sea、Dock　390×830dp，先读余额，再看收支、预算与流水。留意底栏外侧露出的列表。

![总览](images/phone.png)

### [流水](images/history.png) · 540×1044 px

MainActivity、Forms　搜索、筛选与日期分组。末行滚动后应能避开底栏。

![流水](images/history.png)

### [统计](images/report.png) · 585×1245 px

Art.Trend、Ring　此图为旧光效。现版光带为9、6、4dp，主线2.2dp，光晕半径9dp。仅沿用布局。

![统计](images/report.png)

### [账户](images/wallet.png) · 585×1245 px

MainActivity、Art.Sea　余额卡、账户列表和管理入口的层级。

![账户](images/wallet.png)

### [首次使用](images/fresh.png) · 567×1110 px

MainActivity　无账户时只突出创建入口，不填充示例账目。

![首次使用](images/fresh.png)

## 表单与同步

### [记一笔](images/entry.png) · 525×988 px

Forms.Editor　类型切换、金额、分类和主按钮。支出图标避开绿色。

![记一笔](images/entry.png)

### [添加账户](images/account.png) · 525×650 px

Forms.account　类型网格和动态示例，名称与初始值按账户区分。

![添加账户](images/account.png)

### [筛选账户](images/picker.png) · 540×1044 px

Forms.Accounts　保留原页面遮罩，面板显示类型、余额和选中标记。

![筛选账户](images/picker.png)

### [跨设备同步](images/menu.png) · 525×943 px

Tools.syncMenu、QrSync　区分扫码与文件路径，完整恢复与合并需明确区分。

![跨设备同步](images/menu.png)

## 更新检查

### [初始状态](images/initial.png) · 525×615 px

Tools.settings、Updates.show　默认关闭。界面来自内部构建27，检测逻辑以29为准。

![初始状态](images/initial.png)

### [模拟发现新版](images/newer.png) · 525×653 px

Updates.render　测试用版本号和时间，不表示线上状态。显示前往发布页的入口。

![模拟发现新版](images/newer.png)

## 窗口适配

### [超窄屏](images/narrow.png) · 438×956 px

Ui、MainActivity　292×637dp，核对金额、按钮和三列月度数据。

![超窄屏](images/narrow.png)

### [标准手机](images/regular.png) · 540×1044 px

MainActivity　360×696dp，注意留白与触控范围。

![标准手机](images/regular.png)

### [展开屏](images/fold.png) · 1080×1131 px

MainActivity、Hinge　720×754dp，连续屏左右两栏。

![展开屏](images/fold.png)

### [分隔铰链](images/hinge.png) · 1095×1125 px

Hinge、MainActivity　730×750dp，模拟中间铰链，检查底栏与内容避让。

![分隔铰链](images/hinge.png)

### [平板](images/tablet.png) · 1650×1103 px

MainActivity　1100×735dp，双栏比例与阅读宽度。

![平板](images/tablet.png)

### [横屏](images/landscape.png) · 1140×518 px

Art.Dock、MainActivity　760×345dp，矮屏紧凑导航。

![横屏](images/landscape.png)

## 1.0.2（30）多选测试界面

![跨页多选](images/selected.png)

![批量删除确认](images/confirm.png)

## 构建 31 的界面

- [收支分类与固定配色](images/b31-filters.png)
- [餐饮细分筛选](images/b31-details.png)
- [外卖搜索与关联标识](images/b31-related.png)
- [流水列表](images/b31-history.png)
- [统计与大类配色](images/b31-report.png)
