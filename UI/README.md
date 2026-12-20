# 界面参考 · 38 张 Android 模拟器原图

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
