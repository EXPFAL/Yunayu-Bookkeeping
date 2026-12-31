> [!IMPORTANT]
> **项目已全面转向全新重构版 [SpineMsg](https://github.com/EXPFAL/SpineMsg)，本仓库现已只读归档。**
>
> - 新版采用 **瑞士白黑 × 荧光黄 + 48dp 左黑竖脊 + IM 气泡记账流** 全新设计语言，独立包名 `com.expfal.spinemsg.app`，可与旧版「云娅记账」在手机上共存。
> - **数据无缝迁移**：在本版「备份与恢复」中导出 JSON 备份，安装 [SpineMsg](https://github.com/EXPFAL/SpineMsg) 后直接导入即可完整恢复全部账本。
> - 如仍偏好「奶油白 × 樱粉」旧版界面，可继续从本仓库 [Releases (v2.1.0)](https://github.com/EXPFAL/Yunayu-Bookkeeping/releases/tag/v2.1.0) 下载安装。

<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="96" height="96" alt="Yunayu · 云娅记账" />
</p>

<h1 align="center">Yunayu · 云娅记账</h1>

<p align="center">
  <strong>2.1.0</strong> · 100% 离线 · 学生向 Android 原生记账<br />
  奶油白 × 樱粉 · 零网络权限 · 桌面直达，账本永远只留在你的手机里
</p>

<p align="center">
  <a href="https://github.com/EXPFAL/Yunayu-Bookkeeping/releases/latest"><img src="https://img.shields.io/github/v/release/EXPFAL/Yunayu-Bookkeeping?style=flat-square&label=最新版本&color=E27890" alt="Latest release" /></a>
  <a href="https://github.com/EXPFAL/Yunayu-Bookkeeping/actions/workflows/ci.yml"><img src="https://img.shields.io/github/actions/workflow/status/EXPFAL/Yunayu-Bookkeeping/ci.yml?branch=main&style=flat-square&label=CI" alt="CI" /></a>
  <img src="https://img.shields.io/badge/Android-API%2026%2B-3DDC84?logo=android&logoColor=white&style=flat-square" alt="Android API 26+" />
  <img src="https://img.shields.io/badge/Kotlin-Compose-7F52FF?logo=kotlin&logoColor=white&style=flat-square" alt="Kotlin Compose" />
  <img src="https://img.shields.io/badge/离线-零网络权限-7A4F4F?style=flat-square" alt="100% Offline" />
  <a href="./LICENSE"><img src="https://img.shields.io/badge/License-MIT-F2B8C6?style=flat-square" alt="MIT" /></a>
</p>

<p align="center">
  <a href="https://github.com/EXPFAL/Yunayu-Bookkeeping/releases/latest"><strong>下载最新 APK</strong></a>
  ·
  <a href="#200-谷谷歌歌焕新亮点">2.0 焕新</a>
  ·
  <a href="#核心功能">核心功能</a>
  ·
  <a href="#隐私承诺">隐私承诺</a>
  ·
  <a href="#快速开始">构建与测试</a>
</p>

---

## 关于 2.0.0「谷谷歌歌」

**Yunayu（云娅记账）** 是一款为学生与个人日常打造的 Android 原生记账应用。

在经历 1.x 阶段对自然语言记账、云端 AI 解析和离线快照报告的反复试错后，**2.0.0「谷谷歌歌」** 做了一次彻底的减法与重塑——**砍掉几乎不用的联网 AI 与 `INTERNET` 权限**，把全部精力放回「打开即记、一眼看清、隐私安心、界面顺眼」这四件最重要的事上。

无账号、无云端、无广告、无多余权限。

---

## 2.0.0「谷谷歌歌」焕新亮点

1. **零网络权限 · 纯净离线**
   全面移除在线自然语言解析、AI 整理、AI 标签合并、API 设置与 `INTERNET` 权限。你的每一笔账目在物理上都不会离开本机。
2. **全站奶油白 × 樱粉视觉重塑**
   统一暖奶油画布（`#FBF6F4`）、纯白描边卡片、可可棕主色与克制樱粉点缀（含暖炭深色模式）；自绘 **26 枚 1.8dp 极简线性矢量分类图标 + 18 色柔和底色**；侧栏重构为分组白卡并展示真实应用图标。
3. **单页实时统计**
   告别需要补生成、容易过期的旧版离线快照报告，升级为无缓存的**实时统计页**：支持周 / 月切换、预算额度进度、近 6 期支出趋势、分类占比下钻与本期大额 Top 3。
4. **更顺手的交互细节**
   - **4×4 圆形数字键盘**：参考小米计算器布局，高亮竖胶囊保存键，软键盘弹出时自动切为底部保存按钮
   - **月度预算智能推荐**：不再写死固定档位，直接依据近两个完整自然月的实际支出自动给出「偏省 / 近两月均 / 留余量」建议
   - **单抽屉月历 + 吸附滚轮选时**：彻底替换生硬的原版日期时间弹窗，支持「昨天 / 此刻」快捷胶囊与丝滑滚轮
   - **标签跟手拖拽排序**：改用全局 Y 坐标（`localToRoot`）计算目标槽位并锁定列表滚动，辅以触感反馈与边框浮起效果
5. **精简收支分类体系**
   支出 4 大根类（学习 / 生活 / 娱乐 / 社交）共 **19 个叶子标签** + 独立「收入」根类 **6 个叶子标签**，覆盖校园日常与兼职经营，避免重复与冗余。

---

## 核心功能

| 模块 | 能力 |
| --- | --- |
| **极速记账** | 首页悬浮底栏 / 桌面小组件 / 快捷方式 / 下拉磁贴直达；支出 / 收入 / 转账三合一顶栏切换；圆形键盘支持 `+ / - / × / ÷ / =` 轻计算；支持直接选时间；常用模板一键填入 |
| **预算与资金** | 月度预算支持近两月实际支出智能推荐，并提示生效订阅月均固定开支；按周起点冻结本周额度，首页直显「本周还可花」与持有资金 |
| **实时统计** | 周 / 月 / 年实时聚合（含全年 12 月趋势与大额 Top 5）；支持「支出分类 / 收入来源」与「细项 / 大类」切换并精准下钻至流水 |
| **收支管理** | 按时间、自定义日期范围、账户、收支类型、未分类、多标签与备注关键词筛选，顶部汇总全量结果；支持批量多选改分类、改账户与删除 |
| **分类标签** | 仅叶子标签可选，父类仅作分组；支持增删改名、删除影响面提示与同组拖拽排序 |
| **账户与转账** | 微信 / 支付宝 / 银行卡等账户维护、期初余额汇总与交易数统计；账户间转账不计入收支与预算 |
| **桌面与快捷入口** | Jetpack Glance 桌面小组件直显「本周还可花 / 持有资金」与一键 `+ 记一笔`；长按图标 App Shortcuts（记一笔 / 看统计）；下拉控制中心快捷磁贴 |
| **定期订阅** | 周期扣费自动推算并折算月均摊，统一月历抽屉选日期，支持暂停、自选分类（默认「软件订阅」）与账户、到期轻提醒与一键记账 |
| **备份与导出** | SAF 导出 / 导入整库 JSON 备份（含常用模板与主题偏好）；支持每周自动本地备份（自选文件夹、滚动保留最近 5 份）；导出 CSV 流水与转账表格 |

---

## 隐私承诺

- **零网络权限**：[`AndroidManifest.xml`](app/src/main/AndroidManifest.xml) 仅声明 `VIBRATE`（保存成功轻震动）与 `POST_NOTIFICATIONS`（可选的周日复盘与订阅到期提醒），**不包含 `INTERNET` 权限**。
- **完全本机存储**：账本数据存放在本机 Room 数据库与 DataStore 中，无登录、无遥测、无云同步。
- **数据自主掌控**：随时通过系统文件选择器导出 JSON 完整备份或 CSV 表格，换机或重装可整库恢复。

---

## 界面导览

| 页面 | 说明 |
| --- | --- |
| **首页** | 顶部 `Yunayu`、纯白 Hero 主卡（本周还可花 + 可展开持有资金）、按天分组记录、悬浮胶囊底栏（`流水 / 统计 / 订阅 \| + 记一笔`） |
| **记一笔 / 编辑** | 单层胶囊切换、右对齐大额区、分类色点 / 账户 / 备注 / 模板 / 时间胶囊、4×4 圆形键盘（含 `+ - × ÷ =` 轻计算） |
| **统计** | 周 / 月 / 年切换、收支净结余与预算进度、近 6 期 / 全年 12 月趋势、支出分类 / 收入来源与细项 / 大类占比（可精准下钻）、大额 Top 3 / Top 5 |
| **收支管理** | 收支 / 转账切换、搜索框与可折叠筛选卡片、全量汇总卡、按天分组纯白列表、批量多选整理 |
| **订阅开支** | 月均摊总览主卡、待记状态胶囊、一键记入到期项、带分类图标的订阅卡片 |
| **账户 / 标签 / 备份** | 侧栏分组白卡直达，统一奶油白 × 樱粉卡片设计语言与真实应用图标，支持手动与每周自动本地备份 |

---

## 技术栈与架构

依赖版本统一由 [`gradle/libs.versions.toml`](gradle/libs.versions.toml) 管理。

- **语言与界面**：Kotlin · Jetpack Compose · Material 3 · 自绘 Canvas 矢量分类图标
- **架构与存储**：Clean Architecture + MVVM · Hilt · Room（schema v11）· DataStore · WorkManager
- **模块划分**：`:app`（组装与启动）→ `:ui`（界面、主题、ViewModel）/ `:data`（Room、DataStore、备份与装配）→ `:domain`（纯 Kotlin 领域模型与用例）
- **金额精度**：全链路统一以「分」（`Long`）存储与计算，杜绝浮点误差
- **系统范围**：`minSdk 26` · `targetSdk 34` · `JVM 17`

---

## 快速开始

环境要求：**JDK 17** 与 **Android SDK 34**。

```bash
git clone https://github.com/EXPFAL/Yunayu-Bookkeeping.git
cd Yunayu-Bookkeeping
# 在根目录创建 local.properties 并设置 sdk.dir=...

./gradlew.bat assembleDebug
# 输出：app/build/outputs/apk/debug/app-debug.apk
```

日常使用推荐直接从 [Releases](https://github.com/EXPFAL/Yunayu-Bookkeeping/releases/latest) 下载正式 R8 签名版 `release.apk`（后续正式版支持直接覆盖更新）。若从早期 debug 签名包首次迁移至正式签名版，请先导出 JSON 备份 → 卸载旧包 → 安装新包 → 恢复备份。本地若在 `local.properties` 配置 `YUNAYU_RELEASE_*` 属性（或同名环境变量），执行 `./gradlew.bat assembleRelease` 即可产出已签名的 `app/build/outputs/apk/release/app-release.apk`。

### 测试与检查

```bash
./gradlew.bat test ktlintCheck :app:assembleDebug :app:assembleRelease :data:assembleDebugAndroidTest
./gradlew.bat :data:connectedDebugAndroidTest   # 需连接设备或模拟器
```

CI 每次推送与 PR 均执行单测、`ktlintCheck`、R8 Release 冒烟构建与测试包编译；发版 tag、每周定时及手动触发时会在 API 34 模拟器上实跑 `:data:connectedDebugAndroidTest`（含 Room v1 → v11 迁移回归）。

---

## 边界与后续计划

**明确不做**：多成员共享账本、商家 / 项目管理、人情礼簿、多币种汇率、云盘与 Web / 小程序——专注做好个人 Android 原生记账。

---

## 文档与版本状态

- [`docs/PRD.md`](docs/PRD.md) — 产品需求文档（对齐 2.1.0）
- [`docs/SCAFFOLD.md`](docs/SCAFFOLD.md) — 工程演进与架构决策（以靠后章节为准）
- **当前版本**：**2.1.0**（`versionCode 9`）
- **发布流程**：推送 `v*` tag 后由 GitHub Actions CI 自动构建并发布正式 R8 签名 APK（需 Secrets：`YUNAYU_RELEASE_KEYSTORE_B64`、`YUNAYU_RELEASE_KEYSTORE_PASSWORD`、`YUNAYU_RELEASE_KEY_ALIAS`、`YUNAYU_RELEASE_KEY_PASSWORD`）

---

## 许可证

[MIT](LICENSE) · Copyright (c) 2026 EXPFAL

2.0.0「谷谷歌歌」由 EXPFAL 与 Google Antigravity（Gemini）共同打磨。
