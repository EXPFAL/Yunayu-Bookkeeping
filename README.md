<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="96" height="96" alt="云娅记账图标" />
</p>

<h1 align="center">云娅记账</h1>

<p align="center">
  <strong>Yunayu</strong> · 读「云娅」<br />
  个人独占 · 学生向 Android 原生记账
</p>

<p align="center">
  <a href="https://github.com/EXPFAL/Yunayu-Bookkeeping/releases/latest"><img src="https://img.shields.io/github/v/release/EXPFAL/Yunayu-Bookkeeping?style=flat-square&label=release" alt="Latest release" /></a>
  <a href="https://developer.android.com/"><img src="https://img.shields.io/badge/Android-API%2026%2B-3DDC84?logo=android&logoColor=white&style=flat-square" alt="Android API 26+" /></a>
  <a href="https://kotlinlang.org/"><img src="https://img.shields.io/badge/Kotlin-7F52FF?logo=kotlin&logoColor=white&style=flat-square" alt="Kotlin" /></a>
  <img src="https://img.shields.io/badge/UI-Jetpack%20Compose-4285F4?style=flat-square" alt="Jetpack Compose" />
  <a href="./LICENSE"><img src="https://img.shields.io/badge/License-MIT-yellow?style=flat-square" alt="MIT License" /></a>
</p>

## 简介

**云娅记账**（英文名 **Yunayu**，读作「云娅」）是一款个人独占、学生向的 Android 原生记账应用，围绕三件事：**财务自律**、**学业生活融合**、**极简高效记录**。

数据全部在本机（Room + DataStore）：无云同步、无多用户。首页 FAB + 自绘数字键盘可 3 秒记一笔；也可输入「昨天图书馆买咖啡 28」由自然语言解析。

> 自然语言记账与 AI 报告需自备 OpenAI 兼容 API Key（交易文本会发往该服务）。其余功能**无需联网**。

## 1.3.0 亮点

- **记后反馈** — 保存后首页 Snackbar 提示「本周还可花」
- **首页可点编辑** — 最近记录直达编辑，返回仍回首页
- **备份更稳** — 偏好与 Room 写入顺序加固、旧备份（db 7–10）可导入、标签拓扑插入
- **性能** — 首页 Flow 合流、标签/账户计数去 N+1、报告懒启动与详情分块 Lazy、冷启动延后种子任务
- **Release** — 开启 R8 压缩；收支列表默认「本月」

完整变更见 [Releases](https://github.com/EXPFAL/Yunayu-Bookkeeping/releases)。

## 功能特性

- **极速记账** — FAB + 数字键盘；收支分向高频分类预选
- **自然语言记账** — 解析时间 / 金额 / 标签；未命中则「未分类」
- **预算与资金** — 按周初余额分配本周额度，预记下周收支不改变本周额度；非「生活费」收入可抵消支出；持有资金含期初
- **账户与转账** — 预置微信 / 支付宝 / 银行卡；转账不计入预算与报告
- **学业标签** — 学习 / 社交 / 生活 / 娱乐 + 收入根；拖拽排序、合并整合
- **管理与整理** — 收支和转账默认显示本月，按每批 500 条加载更早记录；支持筛选、编辑和未分类批量整理
- **报告** — 周报 / 月报、饼图下钻、本地洞察、周日复盘通知。补记旧账后，引用该笔交易的环比和趋势报告会标为待更新。历史月报按该月实际支出和生成时设置的月预算估算进度，不保存历月预算。
- **备份** — JSON 整库导出 / 导入（不含 API Key）

## 界面一览

| 界面 | 用途 |
| --- | --- |
| 首页 | 预算看板、持有资金、最近记录（可点编辑）、记一笔 |
| 记一笔 | 手动键盘 / 自动自然语言；支出 · 收入 · 转账 |
| 收支管理 | 筛选、编辑、删除、「整理」未分类 |
| 分析报告 | 周报 / 月报、还可花主轴、分类下钻 |
| 备份与恢复 | 导出 / 导入账本 JSON |
| 标签 / 账户 / 订阅 / API | 侧栏低频入口 |

## 技术栈

版本以 [`gradle/libs.versions.toml`](gradle/libs.versions.toml) 为唯一来源。

| 项 | 内容 |
| --- | --- |
| 语言 / 构建 | Kotlin · Gradle · AGP |
| UI | Jetpack Compose · Material 3 |
| DI / 存储 | Hilt · Room · DataStore |
| 异步 | Coroutines · Flow · WorkManager |
| 运行环境 | minSdk 26 · targetSdk 34 · JVM 17 |

## 架构

```text
:app  →  :ui  →  :domain
         :data →  :domain
```

- `:domain` 纯 Kotlin，零 Android 依赖
- 金额以「分」（`Long`）存储；Room 版本化迁移，禁止破坏性迁移

## 快速开始

需要 JDK 17 与 Android SDK 34。

```bash
git clone https://github.com/EXPFAL/Yunayu-Bookkeeping.git
cd Yunayu-Bookkeeping
# 根目录 local.properties：sdk.dir=...

./gradlew.bat assembleDebug   # app/build/outputs/apk/debug/
```

可选：应用内「API 设置」填写 Base URL / 模型 / Key，启用自动记与 AI 报告。

## 测试门禁

```bash
./gradlew.bat test
./gradlew.bat ktlintCheck
./gradlew.bat assembleDebug
./gradlew.bat :data:assembleDebugAndroidTest  # 编译 Room 设备测试，CI 同步检查
./gradlew.bat :data:connectedDebugAndroidTest # 需连接设备或启动模拟器
```

## 文档

- [`docs/PRD.md`](docs/PRD.md) — 产品需求
- [`docs/SCAFFOLD.md`](docs/SCAFFOLD.md) — 工程决策留痕（以靠后章节为准）

## 不做的事

多成员账本、商户/项目、人情礼簿、多币种、Web/小程序等——专注个人 Android 原生场景。

## 项目状态

- 当前版本 **1.3.0**（`versionCode` 4）
- 推送 `v*` tag 时 CI 打 debug 签名 APK 并发布 GitHub Release（需 Secret `YUNAYU_DEBUG_KEYSTORE_B64`）
- Release 构建已开启 R8；日常分发沿用可覆盖安装的 debug 钥匙
- 备份不含 API Key，导入不会覆盖本机 API 设置；换机后需重新填写

## 许可证

[MIT](LICENSE) · Copyright (c) 2026 EXPFAL
