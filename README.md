<p align="center">
  <img src="app/src/main/res/mipmap-xxxhdpi/ic_launcher.png" width="96" height="96" alt="云娅记账" />
</p>

<h1 align="center">云娅记账</h1>

<p align="center">
  <strong>Yunayu</strong> · 读「云娅」<br />
  本地优先 · 学生向 · Android 原生记账
</p>

<p align="center">
  <a href="https://github.com/EXPFAL/Yunayu-Bookkeeping/releases/latest"><img src="https://img.shields.io/github/v/release/EXPFAL/Yunayu-Bookkeeping?style=flat-square&label=最新版" alt="Latest release" /></a>
  <a href="https://github.com/EXPFAL/Yunayu-Bookkeeping/actions/workflows/ci.yml"><img src="https://img.shields.io/github/actions/workflow/status/EXPFAL/Yunayu-Bookkeeping/ci.yml?branch=main&style=flat-square&label=CI" alt="CI" /></a>
  <img src="https://img.shields.io/badge/Android-API%2026%2B-3DDC84?logo=android&logoColor=white&style=flat-square" alt="Android API 26+" />
  <img src="https://img.shields.io/badge/Kotlin-Compose-7F52FF?logo=kotlin&logoColor=white&style=flat-square" alt="Kotlin Compose" />
  <a href="./LICENSE"><img src="https://img.shields.io/badge/License-MIT-yellow?style=flat-square" alt="MIT" /></a>
</p>

<p align="center">
  <a href="https://github.com/EXPFAL/Yunayu-Bookkeeping/releases/latest"><strong>下载最新 APK</strong></a>
  ·
  <a href="#功能">功能</a>
  ·
  <a href="#隐私与数据">隐私</a>
  ·
  <a href="#快速开始">构建</a>
</p>

## 为什么做它

记一笔要快，预算要看得见，学业和生活要能分清楚——而且数据最好不要离开手机。

**云娅记账**面向个人使用的学生场景：本机 Room + DataStore，无账号、无云同步、无广告。首页 FAB + 自绘数字键盘大约 3 秒记一笔；也可以写「昨天图书馆咖啡 28」，由可选的 OpenAI 兼容 API 解析。

## 功能

| | |
| --- | --- |
| **极速记账** | 支出 / 收入 / 转账；键盘支持 `+` / `-` 两段运算；常用模板一键填入；系统键盘弹出时自动收起数字键盘 |
| **自然语言** | 解析时间、金额、标签；可选备注猜分类 |
| **预算** | 按周初余额分配本周额度；预记下周收支不改本周额度；非「生活费」收入可抵消支出 |
| **账户** | 微信 / 支付宝 / 银行卡；交易笔数实时刷新；加载失败可重试 |
| **标签** | 学习 / 社交 / 生活 / 娱乐 + 收入根；拖拽排序不覆盖改名；改名 / 删除会标脏相关报告 |
| **管理** | 收支可按类型 / 未分类 / 自选日期筛选，顶部汇总当前筛选全量；每批 500 条加载更早记录 |
| **报告** | 周报 / 月报、分类下钻、本地洞察；补记旧账后依赖期会标为待更新 |
| **备份** | JSON 整库导出 / 导入；CSV 导出交易与转账；超过 14 天未备份会提示 |
| **订阅** | 周期扣费记一笔；可自选标签与默认账户；同账期并发只落一笔 |

## 隐私与数据

- 账本默认**只存在本机**；备份文件由你自己保管
- 自然语言记账、备注猜分类、报告深读才需要联网，且需你在「API 设置」填写 Key
- API Key 用 Android Keystore 加密后写入本机；备份 JSON **不含** API Key；导入不会改本机 API 配置

## 界面

| 界面 | 用途 |
| --- | --- |
| 首页 | 预算、持有资金、最近记录（可点编辑） |
| 记一笔 | 手动键盘 / 自然语言；支出 · 收入 · 转账 |
| 收支管理 | 筛选、编辑、删除、「整理」未分类 |
| 分析报告 | 周报 / 月报、分类下钻、本地洞察 |
| 备份与恢复 | 导出 / 导入账本 JSON，导出 CSV |
| 标签 / 账户 / 订阅 / API | 侧栏低频入口 |

## 技术栈

版本以 [`gradle/libs.versions.toml`](gradle/libs.versions.toml) 为准。

| | |
| --- | --- |
| Kotlin · Jetpack Compose · Material 3 | Hilt · Room · DataStore · WorkManager |
| minSdk 26 · targetSdk 34 · JVM 17 | `:app` → `:ui` / `:data` → `:domain` |

`:domain` 纯 Kotlin，金额统一用「分」（`Long`）。

## 快速开始

需要 **JDK 17** 与 **Android SDK 34**。

```bash
git clone https://github.com/EXPFAL/Yunayu-Bookkeeping.git
cd Yunayu-Bookkeeping
# 根目录 local.properties：sdk.dir=...

./gradlew.bat assembleDebug
# APK：app/build/outputs/apk/debug/app-debug.apk
```

日常使用直接装 [Releases](https://github.com/EXPFAL/Yunayu-Bookkeeping/releases/latest) 里的 debug 签名包即可（可覆盖更新）。

可选：应用内「API 设置」填写 Base URL / 模型 / Key，启用自动记与 AI 深读。

## 测试

```bash
./gradlew.bat test ktlintCheck :app:assembleDebug :data:assembleDebugAndroidTest
./gradlew.bat :data:connectedDebugAndroidTest   # 需设备或模拟器
```

## 文档

- [`docs/PRD.md`](docs/PRD.md) — 产品需求
- [`docs/SCAFFOLD.md`](docs/SCAFFOLD.md) — 工程决策（以靠后章节为准）

## 不做

多成员账本、商户/项目、人情礼簿、多币种、Web / 小程序——专注个人 Android 原生场景。

## 状态

- 当前版本 **1.5.0**（`versionCode` 7）
- 推送 `v*` tag 时 CI 发布 debug 签名 APK（需 Secret `YUNAYU_DEBUG_KEYSTORE_B64`）
- Release 构建开启 R8；日常分发沿用可覆盖安装的 debug 钥匙

## 许可证

[MIT](LICENSE) · Copyright (c) 2026 EXPFAL
