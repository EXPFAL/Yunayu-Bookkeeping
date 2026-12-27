# Sprint 0 脚手架计划（Yunayu-Bookkeeping）

> 对齐文档：`docs/PRD.md`（PRD v1）
> 分支：develop
> MVP 范围红线（来自 PRD 第四节）：仅 P0 三项（3 秒极速记账 / 每月预算看板 / 学业关联标签）+ P1 自然语言记账。P2（课程表联动、兼职/奖学金追踪）与 PRD 第二节明确砍掉的功能一律不在本计划中出现。
>
> 本计划只定义工程结构与接口草图，不包含任何实现代码。

---

## 1. 最小可编译 Compose + Room 工程结构

### 1.1 架构原则

- Clean Architecture + MVVM 三层隔离：UI / Domain / Data。
- 依赖方向只能向内：`:app` → `:ui` → `:domain` ← `:data`；`:domain` 是纯 Kotlin 模块，不依赖 Android 框架，不依赖任何其他模块。
- `:domain` 只定义 Repository 接口与 UseCase；`:data` 实现接口（Room + DataStore）；`:ui` 只面向接口编程，经 Hilt 注入具体实现。

### 1.2 模块划分

| 模块 | 职责 | 关键依赖 |
| --- | --- | --- |
| `:app` | 组装层：Application（Hilt 入口）、MainActivity、模块组装与导航根 | `:ui` `:data` `:domain`、Hilt |
| `:domain` | 纯 Kotlin：领域模型、Repository 接口、UseCase、预算引擎接口 | 仅 Kotlin stdlib + Coroutines |
| `:data` | Room 数据库 + DAO + Entity、RepositoryImpl、DataStore 偏好 | Room（KSP）、DataStore、Hilt |
| `:ui` | Compose 屏幕、ViewModel、主题 | Compose BOM、lifecycle、Hilt、`:domain` |

### 1.3 目录树草图

```
Yunayu-Bookkeeping/
├── app/                          # :app 组装层
│   └── src/main/kotlin/com/expfal/yunayu/app/
│       ├── YunayuApplication.kt  # @HiltAndroidApp
│       └── MainActivity.kt       # 空 Activity，仅 setContent 欢迎页
├── domain/                       # :domain 纯 Kotlin，无 Android 依赖
│   └── src/main/kotlin/com/expfal/yunayu/domain/
│       ├── model/                # Transaction / Tag / Semester 等领域模型
│       ├── repository/           # Repository 接口
│       └── usecase/              # UseCase（含预算引擎接口）
├── data/                         # :data Room + DataStore
│   └── src/main/kotlin/com/expfal/yunayu/data/
│       ├── local/entity/         # Room Entity
│       ├── local/dao/            # DAO
│       ├── local/YunayuDatabase.kt
│       ├── repository/           # RepositoryImpl
│       └── di/                   # Hilt Module
├── ui/                           # :ui Compose
│   └── src/main/kotlin/com/expfal/yunayu/ui/
│       ├── screen/               # 各功能屏幕
│       ├── viewmodel/            # 各功能 ViewModel
│       ├── theme/                # Material3 主题（深色跟随系统）
│       └── navigation/
├── gradle/libs.versions.toml     # 版本目录，唯一版本来源
└── docs/                         # PRD / SCAFFOLD
```

### 1.4 最小可编译验证标准

Sprint 0 完成的判定条件（全部满足才算脚手架通过）：

1. `./gradlew assembleDebug` 成功产出 APK，无编译错误、无 warning 阻塞。
2. `:app` 空 `MainActivity` + Compose 欢迎页可启动（显示应用名即可）。
3. `:data` 空数据库可建表：`YunayuDatabase` 包含 `tags` / `transactions` / `semesters` 表，首次启动 Room 建表成功（Instrumented 或 `createFromAsset`/内存库冒烟验证）。
4. Hilt 依赖图可编译：`:app` 能注入 `:data` 提供的一个 Repository 实现（编译通过即可）。
5. `ktlintCheck` 通过。
6. `:domain` 模块 `dependencies` 中无任何 Android/AndroidX 依赖（纯 Kotlin 验证）。

---

## 2. 包名与模块划分

- applicationId：`com.expfal.yunayu.app`（沿用项目历史包名前缀 `com.expfal.yunayu`）
- 各模块包结构：

| 模块 | 包 | 内容 |
| --- | --- | --- |
| `:app` | `com.expfal.yunayu.app` | Application、MainActivity |
| `:domain` | `com.expfal.yunayu.domain.model` | 领域模型（Transaction、Tag、Semester、BudgetSnapshot 等） |
|  | `com.expfal.yunayu.domain.repository` | TransactionRepository、TagRepository、SemesterRepository 接口 |
|  | `com.expfal.yunayu.domain.usecase` | UseCase（动词+名词命名，如 AddTransactionUseCase）、SemesterBudgetEngine 接口 |
| `:data` | `com.expfal.yunayu.data.local.entity` | TransactionEntity、TagEntity、SemesterEntity |
|  | `com.expfal.yunayu.data.local.dao` | TransactionDao、TagDao、SemesterDao |
|  | `com.expfal.yunayu.data.local` | YunayuDatabase |
|  | `com.expfal.yunayu.data.repository` | 各 RepositoryImpl |
|  | `com.expfal.yunayu.data.di` | Hilt @Module / @Provides |
| `:ui` | `com.expfal.yunayu.ui.screen.{feature}` | {Feature}Screen.kt |
|  | `com.expfal.yunayu.ui.viewmodel` | {Feature}ViewModel |
|  | `com.expfal.yunayu.ui.theme` | Material3 主题，深色模式默认跟随系统 |
|  | `com.expfal.yunayu.ui.navigation` | 导航图 |

命名规范沿用既定约定：ViewModel={Feature}ViewModel；Screen={Feature}Screen.kt；Repository={Feature}Repository/{Feature}RepositoryImpl；Entity={Feature}Entity；UseCase={Verb}{Noun}UseCase。

---

## 3. 依赖版本清单

以下组合已经调研核实，直接采用。所有版本集中在 `gradle/libs.versions.toml`，代码中一律经 `alias(libs.xxx)` / `implementation(libs.xxx)` 引用，不允许散落硬编码版本号。仓库源：Google Maven + Maven Central。

### 3.1 构建工具链

| 项 | 版本 | 兼容性依据 |
| --- | --- | --- |
| AGP | 8.5.2 | AGP 8.5 官方要求 Gradle ≥ 8.7、JDK 17，最高支持 API 34 |
| Gradle wrapper | 8.7 | 满足 AGP 8.5 的最低要求 |
| JDK | 17 | AGP 8.5 官方要求；**注意：本机当前仅有 JDK 26，脚手架执行前必须先安装 JDK 17，并在 `gradle.properties` 配置 `org.gradle.java.home` 指向 JDK 17。这是已知阻塞项，见第 6 节** |
| compileSdk / targetSdk | 34 | AGP 8.5 最高支持 API 34 |
| minSdk | 26 | 满足 Room/DataStore/Compose 要求，覆盖主流学生机 |

### 3.2 Kotlin 与 Compose

| 项 | 版本 | 说明 |
| --- | --- | --- |
| Kotlin | 2.0.10 | — |
| KSP | 2.0.10-1.0.24 | KSP 版本前缀必须与 Kotlin 版本严格一致（2.0.10-*） |
| Compose BOM | 2024.08.00 | Compose 依赖一律由 BOM 管理，不写单个版本号 |
| Compose Compiler | `org.jetbrains.kotlin.plugin.compose` 插件 | 与 Kotlin 同版本（2.0.10）；不再使用 `composeOptions` 块 |

### 3.3 AndroidX 与 DI

| 项 | 版本 | 说明 |
| --- | --- | --- |
| Room | 2.6.1 | 编译器用 `ksp(room-compiler)`，**禁用 kapt**；Entity 必须有 migration 策略 |
| Hilt | 2.51.1 | 编译器用 ksp |
| DataStore | 1.1.1 | 偏好设置（如首次启动标记、提醒开关） |
| core-ktx | 1.13.1 | — |
| activity-compose | 1.9.1 | — |
| lifecycle | 2.8.4 | ViewModel + compose 集成 |
| ktlint | 0.50.0 | 代码风格门禁 |

### 3.4 备选组合（本次不采用）

较新组合 AGP 8.7.3 + Kotlin 2.0.21 + Compose BOM 2024.10.00 本次不采用，理由：求稳优先，优先保证已知可编译组合快速落地，后续迭代再评估升级。

---

## 4. 学业标签体系初始数据模型草图（仅 Room Entity schema，不写实现）

对应 PRD P0-3「学业关联标签」：内置「学习 / 社交 / 生活 / 娱乐」四大类根节点 + 自定义子标签（教材 / 考证 / 实习等），标签树存 Room，支持拖拽排序。

### 4.1 表 `tags`

> Schema v2 已重建本表，详见 §7。

| 字段 | 类型 | 说明 |
| --- | --- | --- |
| id | Long, PK, autoGenerate | 主键 |
| name | String | 标签名 |
| parentId | Long? | null = 根节点；四大类「学习/社交/生活/娱乐」种子化为根节点 |
| sortOrder | Int | 拖拽排序，同级递增 |
| icon | String? | emoji 图标 |
| createdAt | Long | 创建时间戳（epochMillis） |
| updatedAt | Long | 更新时间戳（epochMillis） |

### 4.2 Entity 草图

> Schema v2 已重建本表，详见 §7。

```kotlin
@Entity(tableName = "tags")
data class TagEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "parent_id") val parentId: Long?,   // null = 根节点
    @ColumnInfo(name = "sort_order") val sortOrder: Int,   // 同级递增，支持拖拽排序
    @ColumnInfo(name = "icon") val icon: String?,          // emoji
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)
```

### 4.3 交易 ↔ 标签关联（MVP 决策）

- **方案 A（本计划默认，简化）**：单标签外键 `TransactionEntity.tagId: Long?`，一笔交易最多挂一个学业标签。
- 方案 B（多对多关联表）留待后续迭代，不在 MVP 落地。
- 决策待用户确认，见第 6 节上报事项 (c)。

### 4.4 DAO 需求点（仅列需求，不写实现）

- 按 `parentId` 查子节点，返回 `Flow<List<TagEntity>>`（根节点查询传 `parentId = null`）。
- 批量更新 `sortOrder`（拖拽排序后整层重写）。
- 种子化：首次建库插入四大类根节点（学习/社交/生活/娱乐）。

---

## 5. 学期预算引擎接口签名草图（仅 interface，不写实现）

> 本节为历史记录：学期引擎已随 §10 月度预算改造废止。

对应 PRD P0-2「学期预算看板」：按学期设总预算 → 自动拆解周/月可用额度 → 进度条预警；考试周/寒暑假自动切换预算策略。

```kotlin
data class Semester(
    id: Long,
    name: String,
    startDate: LocalDate,
    endDate: LocalDate,
    totalBudgetCents: Long,
    examWeekRanges: List<DateRange>,
    vacationRanges: List<DateRange>,
)

enum class BudgetPhase { NORMAL, EXAM_WEEK, VACATION }

data class BudgetSnapshot(
    totalBudgetCents: Long,
    spentCents: Long,
    remainingCents: Long,
    remainingDays: Int,
    weeklyQuotaCents: Long,
    monthlyQuotaCents: Long,
    phase: BudgetPhase,
)

interface SemesterBudgetEngine {
    fun observeBudgetSnapshot(semesterId: Long, today: LocalDate): Flow<BudgetSnapshot>
    fun calcWeeklyQuota(remainingCents: Long, remainingDays: Int, phase: BudgetPhase): Long
    fun calcMonthlyQuota(remainingCents: Long, remainingDays: Int, phase: BudgetPhase): Long
    fun resolvePhase(semester: Semester, date: LocalDate): BudgetPhase
}
```

要点说明：

- **核心算法**（来自 PRD）：周额度 = (剩余总额 ÷ 剩余天数) × 7；月额度按同一日均值 × 30 推导。
- **金额单位**：一律用分（`Long`），避免浮点误差；展示层再格式化为元。
- **不持久化额度**：weeklyQuota / monthlyQuota 不落库，由 `Flow.combine`（学期信息 + 已花费聚合）实时推导，保证数据单一事实来源。
- `DateRange` 为 domain 层值对象草图（起止日期），具体字段随实现确定。
- 文案遵循 PRD 温和提醒原则（如"本周还剩 ¥320"），引擎只产出数据不产出文案。

---

## 6. 上报事项（需用户决策）

| # | 事项 | 状态 / 建议 |
| --- | --- | --- |
| (a) | **JDK 阻塞项**：本机当前仅有 JDK 26，AGP 8.5.2 官方要求 JDK 17。脚手架执行前必须先安装 JDK 17，并在 `gradle.properties` 配置 `org.gradle.java.home` 指向 JDK 17，否则无法构建 | 已解决：本机已安装 JDK 17（`C:\Program Files\Eclipse Adoptium\jdk-17.0.20.8-hotspot`）；`org.gradle.java.home` 已从仓库 `gradle.properties` 移除，改由用户级 `~/.gradle/gradle.properties` 生效，不污染仓库 |
| (b) | **Gradle wrapper jar 获取**：本机 Gradle CLI 未安装，且历史执行中曾出现网络不可达。`gradle-wrapper.jar` 需在线下载或手工放置到 `gradle/wrapper/`，执行脚手架前需确认网络可用或离线提供 jar | 已解决：`gradle-wrapper.jar` 已就绪；`distributionUrl` 保留腾讯云镜像（官方源在本机曾超时），并补充 `distributionSha256Sum` 校验发行包完整性 |
| (c) | **交易↔标签关联方案**：方案 A 单标签外键（`TransactionEntity.tagId: Long?`，简化，本计划默认）vs 方案 B 多对多关联表（更灵活，留待后续）。本计划按方案 A 推进，未经确认不切换到方案 B | 默认方案 A，待用户确认 |
| (d) | **仓库历史**：旧代码归档分支 `archive/v1-final` 在本地已不存在；用户已确认以 `git init` 重建仓库，当前 develop 分支仅含 `docs/PRD.md`（commit 07249e2），不再追溯旧历史 | 已确认，仅备案 |

---

## 7. Schema v2 增强记录

> 触发时机：零用户数据增强窗口。Schema 版本 1 → 2，通过显式 `MIGRATION_1_2` 迁移，禁止 fallbackToDestructiveMigration。

### 7.1 变更内容

1. **tags 表重建**
   - 新增自引用外键 `parent_id → tags(id)`，`ON DELETE CASCADE`：删除父标签级联删除整棵子树；子树上交易的 `tag_id` 经既有外键 `ON DELETE SET NULL` 自动置空。
   - 新增唯一索引 `(parent_id, name)`：同父节点下不允许重名。
   - 删除冗余单列索引 `index_tags_parent_id`（已被 `(parent_id, sort_order)` 复合索引最左前缀覆盖）。
2. **transactions 表**：新增复合索引 `(occurred_at, type)`，服务预算聚合查询形态。
3. **新增 date_ranges 子表**：持久化考试周 / 假期区间，修复 `SemesterRepositoryImpl` 此前静默丢弃 `examWeekRanges` / `vacationRanges` 的契约漂移。字段：`id`(PK) / `semester_id`(FK→semesters, CASCADE, 带索引) / `range_type`(EXAM_WEEK|VACATION) / `start_date` / `end_date`（ISO LocalDate 文本，snake_case 命名与现有表一致）。

### 7.2 关键决策理由

- **CASCADE 语义**：标签树删除父节点即删除整棵子树，避免孤儿子树残留；交易与标签为弱关联（`SET NULL`），标签删除后交易保留、仅置空 `tag_id`，符合「交易不可因标签清理而丢失」原则。
- **(parent_id, name) 唯一的 NULL 根节点注意点**：SQLite 唯一索引中多个 `NULL parent_id` 可共存（NULL 互不相等），因此根节点（`parent_id IS NULL`）重名不会被该唯一索引拦截，需在仓储层写入前显式同名校验并返回明确错误（`TagRepositoryImpl.addRootTag` 已做内存判重并抛 `DuplicateTagNameException`）。
- **date_ranges 子表而非 JSON 列**：区间需要按 `semester_id` 关联查询、级联删除、以及未来按日期范围做预算阶段判定，独立子表 + 外键比 JSON 列更利于索引与关系完整性，也避免 JSON 解析开销与 Room 类型映射负担。
- **删除入口安全规则（硬性）**：任何标签/学期删除入口必须先查询并展示影响面（子树节点数、将被置空的交易笔数、将级联的区间数），并经用户二次确认；删除须经仓储层封装，不走 DAO 直删。

### 7.3 Migration(1, 2)

`MIGRATION_1_2`（定义于 `YunayuDatabase`，经 `DatabaseModule` 注册）分三步：

1. **tags 重建**：`CREATE TABLE tags_new`（带自引用外键）→ `INSERT SELECT` 迁移数据（保留四大类根节点及子树）→ `DROP TABLE tags` → `RENAME tags_new TO tags` → 重建唯一/复合索引。为防 `DROP tags` 触发既有外键 `SET NULL` 清空 `transactions.tag_id`，迁移前先备份、重建后恢复该关联。
2. **transactions**：`CREATE INDEX IF NOT EXISTS (occurred_at, type)`。
3. **date_ranges**：`CREATE TABLE date_ranges` + `CREATE INDEX (semester_id)`。

导出 schema 见 `data/schemas/com.expfal.yunayu.data.local.YunayuDatabase/2.json`。

### 7.4 v3 已知欠账

> 本节为历史记录：学期引擎已随 §10 月度预算改造废止。

以下为 Schema v2 遗留、留待 v3 迁移解决的已知欠账：

1. **`date_ranges.range_type` 无 CHECK 约束**：非法取值无法在 DB 层拦截，目前仅由仓储层映射时丢弃并在日志告警。
2. **区间合法性无约束**：`date_ranges` 的 `start_date` / `end_date` 顺序、跨区间重叠、区间越出学期范围等未在 DB 层校验。
3. **`semesters` 无唯一约束**：同名或同日期区间的重复学期可被写入，需引入唯一索引（如 `name` 或 `(start_date, end_date)`）并在迁移前做数据去重。

---

## 8. 测试基建记录

> 触发时机：全仓零测试 + Schema v2 落地后，为评审认定的最高风险区（SemesterRepository 与 Migration）补齐关键测试。仅新增测试类依赖，未实现任何 PRD 功能逻辑，未改动 PRD.md。

### 8.1 测试栈清单

| 项 | 版本 | 用途 |
| --- | --- | --- |
| JUnit5（junit-jupiter） | 5.10.2 | JVM 单元测试框架，经 `useJUnitPlatform()` 启用 |
| kotlinx-coroutines-test | 1.8.1 | `runTest` 与 Flow 测试（与既有 coroutines 同版） |
| androidx.room:room-testing | 2.6.1 | `MigrationTestHelper`（androidTest 用） |
| androidx.test:core / ext:junit | 1.6.1 / 1.2.1 | instrumented 测试运行器 |
| JaCoCo | 0.8.12 | Gradle 内置 `jacoco` 插件，覆盖率报告 |

### 8.2 模块配置

- `:data`：`testOptions.unitTests.all { it.useJUnitPlatform() }`；`sourceSets.androidTest.assets.srcDir("$projectDir/schemas")` 暴露 Room 导出 schema 给 `MigrationTestHelper`；应用 `jacoco` 插件并自定义 `testCoverage`（`JacocoReport`）报告任务。
- `:domain`：`tasks.test { useJUnitPlatform() }`；应用 `jacoco` 插件，报告用内置 `jacocoTestReport` 任务。
- `:ui`：`testOptions.unitTests.isReturnDefaultValues = true` 使未 mock 的 Android API（如 `android.util.Log`）静默返回默认值而非抛「not mocked」；需要真实 Android 行为的测试应改用 Robolectric（后续引入），避免假绿。
- 暂不设硬性覆盖率门禁，报告可用即可（避免 Scaffold 阶段误杀）。

### 8.3 JVM 单元测试（data/src/test）

- `MonthlyBudgetRepositoryImplTest`：以 [PreferenceDataStoreFactory.create] 临时文件直测生产常量 `MONTHLY_BUDGET_CENTS_KEY` 的读写语义（初值 0、写后可读、覆盖写）。
- `TagRepositoryImplTest`：`getChildren` 实体→领域映射、缺失父节点返回空列表、`getRecentUsedTags` 聚合行映射与入参透传。
- `TransactionRepositoryImplTest`：`add` 支出/收入字段映射、`observeExpenseSumBetween` 窗口透传、`observeRecent` 行映射（含 tagName 为空）。
- `TestFakes`：手写 fake DAO/仓储（不引入 mock 库）。

运行方式：`./gradlew.bat test`（主命令，覆盖 :domain JVM 模块等全部本地单测）；`testDebugUnitTest` 仅覆盖 Android 模块（:app/:data/:ui）的本地单测，不含 :domain 的 JVM 测试任务。

### 8.4 Migration 测试（data/src/androidTest，待设备执行）

- `MigrationTest`：`MigrationTestHelper` + `InstrumentationRegistry`，校验 v1 → v2 迁移后 `tags` 数据保留、`transactions.tag_id` 关联恢复、唯一索引 `index_tags_parent_id_name` 存在。
- 本机无模拟器/设备，该测试写好但不执行，接入 CI 后启用。

---

## 9. P0-2 评审修复决策留痕

> 触发时机：三维评审合并清单落地（DatePicker UTC 错位、统一时间源、金额输入收紧、观察链防崩溃、考试周/假期区间配置 UI 等）。

### 9.1 本次已交付

- **月额度展示**：预算看板激活态辅助区展示「本月可花 ¥…」，数据来自快照 `monthlyQuotaCents`。
- **考试周 / 假期区间配置 UI**：学期设置弹层新增两个可折叠区块，支持查看、删除、添加区间（起≤止校验）；编辑模式预填现有区间，UI 成为区间唯一来源。
- **千分位为统一展示规范**：`formatCents` 输出带千分位 + 固定两位小数；Sprint 1 QuickAdd 展示基线同步遵循该规范。

### 9.2 推迟项

> 本节为历史记录：学期引擎已随 §10 月度预算改造废止。

- **历史学期查阅与自动归档推迟**：数据保全（`semesters` 全量落库、引擎支持任意 `semesterId` 计算），但历史学期列表/切换 UI 待后续迭代。

### 9.3 硬约束与约定

- **禁止持久化 `date_ranges.id`**：区间采用「先删（仅已知类型 EXAM_WEEK / VACATION）后重写」语义，`date_ranges.id` 不稳定，调用方不得依赖区间主键。
- **DI 装配约定**：domain 用例装配可置于 `:data`，后续新增用例遵循既有装配位置，不在 `:domain` 内自建 DI。
- **transactions 全表 Flow 规模假设**：预算引擎对 `transactions` 全表 Flow 实时聚合，假设单用户万笔量级；超过后再改为按学期聚合查询。
- **门禁主命令**：`./gradlew.bat test`（覆盖 `:domain` 等全部本地单测），辅以 `ktlintCheck` 与 `assembleDebug`。

---

## 10. 月度预算改造记录

> 触发时机：用户实机反馈「学期维度过重」，P0-2 从学期预算看板改造为月度预算看板；Domain/Data 已先行交付，本节记录决策留痕。

### 10.1 学期 → 月度决策

- **用户实机反馈**：学期维度（考试周/寒暑假策略、跨学期归档）对个人学生记账偏重，日常真正关心的是「每月生活费还能花多少」。
- **决策**：删除 `semesters` / `date_ranges` 两表与 `Semester` / `SemesterBudgetEngine` / `BudgetSnapshot` / `BudgetPhase` 等领域模型，改为月度预算单值配置，按自然月滚动、跨月自动重算。

### 10.2 存储与数据口径

- **月度预算**：经 DataStore 单 key（`budget_prefs` / `monthly_budget_cents`）持久化，未设置发射 `0` 由 UI 转译引导态。
- **预算引擎**：月剩余 = max(月预算 − 当月支出 + 本月抵消收入, 0)；抵消收入 = 当月收入中标签名不是「生活费」的部分（`IncomeTags.LIVING_ALLOWANCE_TAG`）。周额度在周起点冻结（含周前抵消收入）× 本周∩本月天数 ÷ 周起点到月末天数；本周还可花 = max(周额度 − 本周支出 + 本周抵消收入, 0)。额度不落库（`Flow.combine` 单一事实来源）。
- **最近列表口径**：`transactions JOIN tags` 取 `tag_name`，`LIMIT` 最近 N 笔按 `occurred_at` 倒序，`distinctUntilChanged` 抑制重复发射。
- **预测补足语义**：`recent` 高频分类不足时以 `roots` 补足、按 `id` 去重后取前 4。

### 10.3 Schema v3 与 MIGRATION_2_3

- schema 版本 2 → 3：`MIGRATION_2_3` 以事务包裹 `DROP TABLE date_ranges` 与 `DROP TABLE semesters`（先删区间子表再删学期主表），`transactions` / `tags` 表不变。
- 升级影响：v2 存量学期配置随表删除一并清除、不做数据迁移（用户已确认废弃学期维度）；`tags` / `transactions` 两表及数据不受影响。
- 导出 schema 见 `data/schemas/com.expfal.yunayu.data.local.YunayuDatabase/3.json`。

### 10.4 约束废止与门禁

- 旧 §9.3「禁止持久化 `date_ranges.id`」约束随 `date_ranges` 表删除而废止。
- 门禁主命令沿用 `./gradlew.bat test`（覆盖 `:domain` 等全部本地单测），辅以 `ktlintCheck` 与 `assembleDebug`。

---

## 11. P0-3 学业关联标签交付记录

> 触发时机：P0-3「学业关联标签」UI 层与文档落地。Domain/Data 已先行交付（`TagRepository` 扩展 `addSubTag` / `renameTag` / `getDeleteImpact` / `deleteTag`，`TagDeleteImpact` 影响面快照，`TagRepositoryImpl` BFS 影响面计算与根只读规则）。

### 11.1 全屏 Screen 方案决策

- **全屏而非弹层**：标签管理是低频但结构较深的配置页（4 根分区 + 各根下可变子标签 + 拖拽排序），用全屏 Screen + `TopAppBar` 返回 + `BackHandler` 承接系统返回，比底部弹层更能容纳拖拽手势与多级确认弹窗；首页经「管理标签」入口进入。
- **单一 LazyColumn 平铺**：根头与子标签平铺进同一个 `LazyColumn`（`items(key = tag.id)`），规避「垂直滚动 Column 内嵌 LazyColumn」的无限高度约束崩溃；子标签用 `Modifier.animateItemPlacement()` 做重排动画（Compose 1.6.8 无 `animateItem()`，为其等价物，见 §11.4 偏差）。

### 11.2 BFS 影响面 vs 递归 SQL 取舍

- 删除影响面采用**内存 BFS**（`TagRepositoryImpl.getDeleteImpact` 拉全量标签、按 `parentId` 分组、队列遍历子树），而非递归 CTE 或逐层 SQL。
- 取舍：单用户标签量级小（几十到数百），全量载入 + BFS 一次遍历的复杂度可忽略；SQLite 递归 CTE 可读性差、Room 不支持直接建模，逐层递归 SQL 又会放大连接开销。交易影响数经 `countByTagIds` 一次 `IN` 查询聚合，避免 N+1。

### 11.3 根只读与删除规则闭环

- **根标签只读**：四大类根节点不提供改名/删除/拖拽入口，由 `TagRepositoryImpl.renameTag` / `deleteTag` 对 `parentId == null` 抛 `IllegalArgumentException` 兜底（UI 不暴露入口 + 仓储层拒绝双重防护）。
- **删除两段式**：`requestDelete` 先经 `getDeleteImpact` 计算影响面（子树节点数含自身、受影响交易数、子树名列表）置入 `pendingDelete`，`DeleteConfirmDialog` 按 `subtreeNodeCount - 1` 与 `affectedTransactionCount` 组织文案，`subtreeNodeCount == 1` 时省略前半句；确认后 `deleteTag` 并清态发 `Deleted` 事件。
- §7.2「删除入口安全规则」在本屏形成闭环：先查影响面 → 二次确认 → 经仓储封装删除，不走 DAO 直删。

### 11.4 拖拽排序口径与偏差

- **手势方案（主路径）**：长按拖拽手柄（`detectDragGesturesAfterLongPress`），累计纵向偏移经纯函数 `reorderTargetIndex(itemCount, itemHeight, dragOffsetY)` 换算目标索引，`moveItem` 生成新序；拖拽期间以本地 `dragList` 门控观察链重发射覆盖，`onDragEnd` 提交 `onReorder(parentId, 新序列表)` 乐观更新 + 持久化，失败回滚并透出「排序保存失败」。
- **偏差记录**：`animateItem()` 在 Compose 1.6.8（BOM 2024.08.00）不存在，改用等价的 `Modifier.animateItemPlacement()`；拖拽为「槽位式」重排（跨半行即换位），未做手指跟随平移的额外视觉，属可接受简化。
- **sortOrder 空洞约束**：`sortOrder` 由 `MAX+1` 生成且删除会留空洞，故允许不连续；消费方（排序、拖拽整层重写、同级比较）只允许按数值比较先后，不允许假设密集（如按下标取位、假设连续递增）。

### 11.5 测试与门禁

- 新增 `TagManageViewModelTest`（11 例）、`TagDisplayNameTest`（4 例）、`ReorderTest`（5 例），并为 `QuickAddViewModelTest` 补 1 例根名映射 + 4 个 fake stub。
- 门禁沿用 `./gradlew.bat test` + `ktlintCheck` + `clean assembleDebug`。

### 11.6 更多分类选择层

- QuickAdd 建议 chips 行末尾新增「更多」入口（始终可见），打开底部选择层：按四根类分组展示全部子标签（根类名做分组标题，根标签自身也可选），点选任意标签即选中并关闭选择层，解决「新建子标签永远无法被首次选中」的首用闭环缺口。
- 数据经 `QuickAddViewModel.loadAllTags()` 加载（`getChildren(null)` 取根 + 逐根 `getChildren(rootId)` 取子），失败置空并记日志降级（`CancellationException` 重抛），选择层仅在打开时触发加载，不阻塞记账主流程。

---

## 12. 种子标签树 v3

> 触发时机：v2 基于用户 2026-06~08 三个月真实账单（307 笔）建立；v3 基于半年账单分析（832 条）扩充 4 个子标签，贴合宿舍洗衣、水果、医疗、骑行等高频消费场景。

### 12.1 子标签清单

首次建库时，在四大根类下种子化 17 个子标签（`icon` 置 `NULL`，`sortOrder` 按列出顺序递增）：

| 根类 | 子标签 |
| --- | --- |
| 学习 | 课本教辅、考证、实习、订阅 |
| 社交 | 聚餐 |
| 生活 | 餐饮、饮品、交通、购物、生活缴费、洗衣、水果、医疗 |
| 娱乐 | 游戏、运动、出游、骑行 |

### 12.2 数据来源与语义

- **v2 来源**：用户 2026-06~08 真实账单消费分类结构归纳，2026-08 决策。
- **v3 扩充**：半年账单分析（832 条）追加 4 个子标签，2026-08 决策：
  - 生活·洗衣：105 次（频次第 2），宿舍扫码洗衣。
  - 生活·水果：46 次 / 834 元。
  - 生活·医疗：5 次药费，边缘但语义清晰，纳入。
  - 娱乐·骑行：43 次 / 2,214 元，自行车配件维保（用户核心爱好）；与现有「运动」并存，不删。
- **幂等语义**：种子化仅在 `YunayuDatabase.seedCallback` 的 `onCreate`（首次建库事务）执行一次；存量库不会自动追加，需卸载重装或经标签管理界面手工添加。
- **无 schema 变更**：本迭代仅改 `seedCallback`，`data/schemas/.../3.json` 与 migration 均不动；子标签插入按根类名回查 `id`（`parent_id IS NULL`），不硬编码自增主键。
- **调整途径**：标签管理界面（P0-3）可新增 / 重命名 / 删除子标签、拖拽排序，四根类保持只读。

---

## 13. P1 自然语言记账原型记录

> 触发时机：P1「自然语言记账」原型落地；端侧 LiteRT-LM 路线真机实测 NO-GO 后，经用户拍板转用在线 OpenAI 兼容 API。本节记录三阶段决策轨迹与架构取舍。

### 13.1 范围

- P1 = 自然语言记账「解析引擎 + `NLTransactionParser` 接缝」，**不含新 UI**（无界面入口，仅有引擎 + 接缝）。
- 交付物集中在 `:domain` 纯 Kotlin 接缝与 `:data` 在线后端装配。

### 13.2 决策轨迹（三阶段）

**阶段一：端侧路线（LiteRT-LM + Qwen2.5-1.5B q8）→ NO-GO**

- 为接入 `com.google.ai.edge.litertlm:litertlm-android:0.16.0`，构建栈整体升级：Kotlin 2.0.10 → 2.3.21（连带 KSP 2.3.11 / AGP 8.13.2 / Gradle 8.13 / Hilt 2.57.2 / Room 2.8.4）；compileSdk/targetSdk=34、minSdk=26 保持不变。
- 独立 spike 真机实测（Redmi K80 Ultra / 天玑 9400+）：

| 指标 | 结果 |
| --- | --- |
| init | 4.3s |
| 端到端 | ~2.3s |
| JSON 可解析 | 100% |
| 金额命中 | 100% |
| 标签映射命中 | 25%（CPU）/ 0%（GPU） |
| decode | 15-17 tok/s |
| 峰值 RSS | 3.7-4GB |

- **VERDICT：NO-GO**。根因：1.5B 模型太小，把输入自由词回填为标签，而非从候选标签集选取。
- **FUSE 教训**：`adb push` 到应用私有外部目录的文件属主为 shell，应用进程经 FUSE 读不到；改用共享存储 `/sdcard/Download` + `MANAGE_EXTERNAL_STORAGE` 解决。

**阶段二：3B 路线调研（端侧备选）**

- **llama.cpp**：GGUF 原生 + GBNF grammar 约束解码，可行且能确定性修复标签映射，为**首选端侧备选**。
- **MLC-LLM**：GPU 后端，工程量 2-3 倍，暂缓。
- **MediaTek NeuroPilot**：SDK 需联发科商务申请、无 Qwen2.5-3B 现成 NPU 产物，个人不可自助，仅长期愿景。

**阶段三：最终决策 —— 在线 OpenAI 兼容 API（用户拍板）**

- **理由**：最快跑通、云端大模型彻底解决标签映射。
- **已接受代价**：放弃离线（PRD 原 P1 为本地 + 离线）、记账数据上云、按量计费、需 `INTERNET` 权限。
- 同时移除端侧 LiteRT 后端（NO-GO 且占 ~46MB）。

### 13.3 架构决策

- **接缝后端无关**：`NLTransactionParser`（`isAvailable` / `generate`）定义于 `:domain`；在线实现 `ApiNlParser` 位于 `:data/nlparse`，用 `java.net.HttpURLConnection` + 框架自带 `org.json`，零新增第三方库；`NlParseModule` 仿 `BudgetModule` 以 `@Provides @Singleton` 装配。
- **配置注入**：`:data` 开启 `buildConfig`，从根 `local.properties` 读取 `NL_API_BASE_URL` / `NL_API_MODEL` / `NL_API_KEY` 生成 `BuildConfig` 字段；默认 DeepSeek（`https://api.deepseek.com` / `deepseek-chat`）；API key 不进仓库（`local.properties` 已被 `.gitignore` 忽略）。
- **`:domain` 复用未改动**：提示词构建（`NlPromptBuilder`）、宽松 JSON 解析（`NlOutputParser`）、编排（`ParseNaturalLanguageTransactionUseCase`）与全部测试复用。

### 13.4 门禁与产物

- 三门禁三绿（`./gradlew.bat test` + `ktlintCheck` + `assembleDebug`）。
- APK 由 ~56MB 瘦身至 ~9.8MiB（移除 `liblitertlm_jni.so`）。
- `:domain` 新增 32 个 nl 测试全绿。

### 13.5 回滚路径

- **在线后端**：删除 `ApiNlParser` / `NlParseModule` 装配 / `INTERNET` 权限 / `buildConfigField` 即可还原；`:domain` 接缝与测试作为资产保留。
- **端侧路线重启**：走 llama.cpp + GBNF（见 13.2 阶段二调研结论）。

### 13.6 已知限制 / 后续

- 本原型无 UI 入口（仅有引擎 + 接缝）。
- NL_API_KEY 经 BuildConfig 以明文存在于 APK（反编译可提取）——原型可接受，正式版应改为自建后端代理密钥或运行时安全注入。
- NL_API_BASE_URL 需填最终 https 地址（本实现不跨协议跟随重定向）。
- 若需离线，再评估端侧 llama.cpp。
- 若将来端侧采用 Qwen2.5-3B，须注意其为 Qwen RESEARCH 许可（商用需申请）。

---

## 14. 收入与持有资金口径

> 触发时机：P1「收入记录 + 持有资金」落地，补录收入落库、持有资金口径与相关取舍。

### 14.1 收入落库

- `AddTransactionUseCase` 新增 `type` 参数并给默认值 `EXPENSE`，兼容既有支出调用方；收入经同一用例落库，不另设独立入口。
- 数字模式（QuickAdd 数字键盘）可切换收/支；NL 模式不显示收支切换，以 `draft.type` 为准。
- 数字模式收入记录 `note` 仍为 `null`（沿用支出侧无备注口径，备注由 NL 链路保障）。

### 14.2 持有资金口径

- 持有资金 = 累计收入 − 累计支出，由 DAO 单查询净结余（`CASE WHEN type='INCOME'` 分支聚合）实时推导，不落库、不引入账户/期初余额。
- 收入计入持有资金、不计入月支出统计（月支出仅统计 `type='EXPENSE'`）。

### 14.3 全表扫决策

- 持有资金聚合为全表扫，当前单用户量级（百~万笔）实测 <1ms，可接受；超过 5 万笔再评估按 `type` 索引，阈值留痕于此。
- 收入污染「最近分类建议」：收入无 `tagId` 不参与分类聚合，影响轻微，已接受。

---

## 15. NL 备注兜底规则

> 触发时机：P2「NL 备注兜底」落地，记录备注保障的双层兜底与边界。

### 15.1 双层兜底

- **Prompt 强指令**：`NlPromptBuilder` 要求模型输出 2~8 字 `note`。
- **本地剥离兜底**：`NlNoteFallback` 仅在 LLM 未输出 `note` 时生效，按序剥离：日期 → 金额 → 标签短语 → 填充词 → 截断 ≤8 → ≥2 字校验，最终保证每条记录必有备注。

### 15.2 优先级与契约

- 强 note 指令优先级低于金额容错契约：金额缺失时仍返回 `null`（不因补备注掩盖金额缺失的失败语义）。
- 兜底仅作用于 note 字段，不参与金额/时间/类别的容错判定。

### 15.3 已知边界

- 不做复杂分词：剥离基于启发式短语，长句/歧义场景可能产出欠优备注，属可接受边界。

---

## 16. 报告 schema v4 与生成链路

> 触发时机：P2「月度/年度报告」落地，记录 reports 表 schema、补生成与超时语义。

### 16.1 reports 表与迁移

- `reports` 表：`UNIQUE(report_type, period_key)` 唯一索引；`engine='api'`、`content_version='1'` 为本次实际取值（留痕）。
- schema 版本 3 → 4，`MIGRATION_3_4` 以事务包裹建表与唯一索引；导出 schema 见 `data/schemas/com.expfal.yunayu.data.local.YunayuDatabase/4.json`。

### 16.2 时间窗口与补生成

- `TimeWindows` 共享月窗口计算，预算 / 报告 / 补生成同源。
- 打开应用补生成：上月月报、1 月补上年年报，封顶 2 份，串行补生成。

### 16.3 幂等三层

- 幂等由三层保障：`EnsureReportsUseCase` Mutex 防重入 + 数据库唯一索引 + 已存在记录（含 FAILED）跳过。
- `EnsureReports` 与报告页手动重试的竞态由唯一索引兜底。

### 16.4 失败与重试语义

- FAILED 不自动重试，报告页提供手动重试入口。
- 首装无 API 配置时落一条 FAILED 为既定设计（标记不可用状态，待用户配置后手动重试）。

### 16.5 超时语义

- `CompletionRequester` 抽取共用 HTTP，connect/read 双超时参数化：NL 10s/15s、报告 10s/30s。
- `GenerateReportUseCase` 协程兜底 65s；readTimeout 为真正上界。

### 16.6 top_categories 序列化

- `top_categories` 序列化格式「名称:cents:percent;」，标签名中的 `:`/`;` 全角替换（`：`/`；`），解析侧单条非法跳过。

### 16.7 测试与门禁

- `MigrationTest` 与 `TransactionDaoTest` 新用例写好，待设备/CI 执行（沿用既有惯例）。

---

## 17. 记录管理三项功能交付记录

> 触发时机：P1「收支管理界面」与 P2「记录展示优化 / 标签选择折叠优化」落地，记录新增文件边界、筛选查询契约、报告失效机制与接口扩展纪律。

### 17.1 新增文件与模块边界

- **`ui/component`（新增目录）**：此前 `:ui` 仅有 screen / theme / util，本次引入共享组件目录，收敛跨屏复用：
  - `TransactionRow.kt`：公共交易行——左列标签名 + 时间 + 备注次级行，右列方向化金额；`trailing` 插槽供删除按钮等扩展。首页「最近记录」与收支管理列表复用。
  - `TagTreeList.kt`：标签树折叠列表——父类分组头可展开/收起 + 箭头 + 分组分隔线、根自身行独立可点选、子类默认折叠且仅展开时渲染；展开集合用 `rememberSaveable`。只把点击转为 `onToggleSelect`、不关心关闭逻辑，故单选（QuickAdd「更多分类」，点选即关闭）与多选（收支管理标签筛选，点选不关闭）共用。
- **`ui/util`**：`formatSignedCents`（`AmountFormat.kt`）/ `formatTime`（`TimeFormat.kt`）上提为公共纯函数，供最近记录与收支管理复用。
- **`ui/screen/transactionmanage`**：`TransactionManageScreen` + `TransactionManageViewModel`；`ui/di/TransactionManageModule.kt` 显式 `@Provides` 组装 `DeleteTransactionUseCase`（用例本身无 `@Inject`，仿 `BudgetModule` 先例）。

### 17.2 筛选查询契约

- `TransactionDao` 新增 `deleteById` + `observeFiltered` / `observeFilteredByTags` **双查询重载**，规避 Room 对空集合 `IN ()` 的处理差异；标签过滤经 `t.tag_id IN (:tagIds)`，其余条件两查询一致。
- 接口签名：`observeFiltered(startInclusiveMs, endExclusiveMs, tagIds, noteKeyword)`。空参语义：时间参数 `null` = 不设对应边界；`noteKeyword` `null` / 空白 = 不按备注过滤；`tagIds` 空 = 不按标签过滤（由 `TransactionRepositoryImpl` 路由到无标签查询，非双查询语义冲突）。
- **转义归属**：`%` / `_` / `\` 转义在 `TransactionRepositoryImpl.escapeLikeKeyword` 实现（顺序敏感：先 `\` 再 `%`、`_`），DAO 侧用 `ESCAPE '\'` + 参数绑定；ViewModel 只负责 300ms 防抖，不感知转义细节。

### 17.3 报告失效机制与已知限制

- `DeleteTransactionUseCase`：先删除交易（异常上抛），成功后 `invalidateWhereWindowContains(occurredAt)` 置 FAILED（`window_start_ms <= ms < window_end_ms`，月报与年报窗口均按此口径存储，单条更新同时命中二者）；标脏失败不阻断删除成功，仅 `CancellationException` 重抛。
- **置 FAILED 复用重试属既定语义**：沿用报告页既有「生成失败 → 手动重试」UX，非新机制；零 schema 变更。持有资金 / 月度预算经 Room Flow 失效自动重算，零改动。
- **已知限制**：删除后已生成报告的结构化数据（正文 / `top_categories`）保留至重试成功，重试前仍展示旧内容（属既定语义，非 bug）。
- **全量 Flow 规模假设**：`observeFiltered` 返回全量匹配 Flow，沿用 §9.3 / §14.3 口径——单用户万笔量级实时聚合可接受，>5 万条记录时再考虑 LIMIT 分页。

### 17.4 接口扩展 fake 同步纪律

- 接口扩展（`TransactionRepository` 新增 `delete` / `observeFiltered`、`ReportRepository` 新增 `invalidateWhereWindowContains`、`TransactionDao` 新增 `deleteById` / 双查询）**不设默认实现**，`:domain` 无 mock 库、无默认实现先例，须同步更新全部手写 fake：
  - `FakeTransactionRepository` 8 处：`EnsureReportsUseCaseTest`、`GenerateReportUseCaseTest`、`AddParsedTransactionUseCaseTest`、`MonthlyBudgetEngineImplTest`、`AddTransactionUseCaseTest`、`ReportViewModelTest`、`QuickAddViewModelTest`、`HomeViewModelTest`。
  - `FakeReportRepository` 3 处：`EnsureReportsUseCaseTest`、`GenerateReportUseCaseTest`、`ReportViewModelTest`。
  - `FakeTransactionDao` 1 处：`data/.../TestFakes.kt`（补 `deleteById` / `observeFiltered` / `observeFilteredByTags` 并记录调用入参）。
- 本次新增测试自带 2 处 fake（`DeleteTransactionUseCaseTest`、`TransactionManageViewModelTest`）不计入既有同步清单；后续再扩接口，先更新上述 fake 再编译。

---

## 18. 标签与分类四项迭代交付记录

> 已被本次迭代（SCAFFOLD §19.3「NL 未命中直通未分类」）取代，相关组件已删除。

> 触发时机：P1「收入分类推荐」、P2「无匹配标签应对（A+B+AI）」与 TagTreeList 层级视觉 / 滚动修复落地。零 schema 变更（复用既有 `(occurred_at, type)` 复合索引）。

### 18.1 type 感知推荐契约

- `TransactionDao.getRecentFrequentTags(sinceEpochMillis, type: String, limit: Int)`：SQL 新增 `AND transactions.type = :type`（参数绑定），复用 §7.2 既有 `(occurred_at, type)` 复合索引，零 schema 变更。
- `TagRepository.getRecentUsedTags(sinceEpochMillis, type: TransactionType, limit: Int)` 与 `GetRecentCategoriesUseCase.invoke(type: TransactionType, ...)`：`type` 均无默认值，强制调用方显式声明方向，收入与支出各自独立统计、互不污染。
- `TagRepositoryImpl.getRecentUsedTags` 透传 `type.name`；收入历史为空经 §10.2 既有根标签补足语义兜底。
- 竞态处理：`QuickAddViewModel.setType` 切换方向即 `refreshSuggestedTags()`；`refreshSuggestedTags` 以 `suggestedTagsJob?.cancel()` 取消重放，防陈旧方向结果覆盖新方向。`resetForOpen` 不再内部刷新（移除双重刷新），刷新由 `QuickAddSheet` 的 `LaunchedEffect` 显式执行。
- NL 守卫：`refreshSuggestedTags` 在 NL 模式下仅更新 `suggestedTags` / `rootNameById`，不触碰 `selectedTagId` / `nlTagId`，防异步刷新抹掉解析命中或手动修正。

### 18.2 新建标签链路与重名语义

- 入口：QuickAdd「更多分类」选择层（`TagPickerSheet`）顶部「新建标签」→ `QuickAddNewTag` 表单（命名 + 根类 FilterChip 选择 + 创建）。
- 落库：`TagRepository.addSubTag(parentId, name, icon = null)`；`parentId` 为非空 `Long`，类型层面禁止创建根标签（根只读规则沿用 §11.3）。
- 重名双保险：`TagRepositoryImpl.addSubTag` 先 `countByName` 预检，命中抛 `DuplicateTagNameException`；再 catch `SQLiteConstraintException`（UNIQUE）兜底二次判断。
- 重名语义：UI 捕获 `DuplicateTagNameException` → 「同名标签已存在」，其余异常「创建失败，请重试」，均不崩溃。
- 创建即选中：成功按模式写入选中态（NL 同步 `nlTagId` + `selectedTagId`，数字仅 `selectedTagId`），`loadAllTags()` 刷新全量 + `refreshSuggestedTags(preselectTagId = newId)` 防异步覆盖。

### 18.3 AI 建议接缝设计与降级语义

- 设计决策：复用 `NLTransactionParser`（`isAvailable` / `generate`）通用接缝，不新建独立引擎通道；新增 domain 纯函数链 `TagSuggestionPromptBuilder`（object，systemInstruction = 角色 + schema + few-shot + 候选根类）+ `TagSuggestionOutputParser`（object，抽首个 `{`~`}` JSON 片段、逐字段容错、root 不在候选集返回 null）+ `TagSuggestion` 模型 + `SuggestNewTagUseCase` 编排。
- 全链路降级：`SuggestNewTagUseCase` 任何非取消异常 → null（domain 无日志），`CancellationException` 重抛；ViewModel 层 `withTimeoutOrNull(20_000L)` 超时 → null。AI 仅建议、创建必须用户确认、绝不自动落库（可控性优先于适应性）。
- 触发路径：NL 模式解析成功且 `tagId == null` 且 `tagPhrase` 非空白 → 自动 `suggestTagForDraft` → 建议卡「创建并使用」/「不用了」；确认走 `confirmNlTagSuggestion`（resolveRootId + createSubTag，一次完成创建+选中+落库），拒绝仅清空建议降级未分类/手动。数字模式新建表单「AI 推荐所属根类」仅预填 `newTagRootId`（可改），失败提示「AI 推荐不可用，请手动选择」。
- 状态清理：`newTagName` / `newTagRootId` / `newTagBusy` / `newTagError` / `newTagSuggesting` / `nlTagSuggestion` 纳入 `resetForOpen` / `setNlMode` 清理，防跨开闭残留。

### 18.4 TagTreeList 滚动修复与层级视觉

- 问题：ModalBottomSheet 内 LazyColumn 动态插入/移除子项 items 实现折叠，上滑后展开/收起导致滚动位置跳变/重置。
- 修复：显式 `rememberLazyListState()`；toggle 前记录 `scrollAnchor = firstVisibleItemIndex to firstVisibleItemScrollOffset`；`LaunchedEffect(expandedRootIds)` 内 `scrollToItem(index, offset)` 恢复后清空 anchor；外层 `heightIn(max = 420.dp)` 稳定各宿主 ModalBottomSheet 尺寸、防止重测量。
- 两场景共用：QuickAdd「更多分类」单选（点选即关闭）与收支管理标签筛选多选（点选不关闭）共用同一组件，滚动修复同时生效。
- 层级视觉：父类分组头 `titleMedium(16sp)` + Bold + `onSurfaceVariant`，子类 `bodyMedium(14sp)` + `onSurface`，形成字号 + 颜色双重层级；选中态主色 + Check、分组分隔线、子类 32dp 缩进不变。

### 18.5 接口扩展 fake 同步纪律

- 接口扩展（`TagRepository.getRecentUsedTags` 加 `type`、`TransactionDao.getRecentFrequentTags` 加 `type`）不设默认实现，须同步更新全部手写 fake：
  - `GetRecentCategoriesUseCaseTest`、`QuickAddViewModelTest`、`ParseNaturalLanguageTransactionUseCaseTest`、`TagManageViewModelTest`、`TransactionManageViewModelTest` 共 5 处；
  - `TestFakes.kt` 的 `FakeTransactionDao.getRecentFrequentTags` 记录 `(since, type, limit)` 入参；
  - `TagRepositoryImplTest` 补 `getRecentUsedTags` 带 `type` 透传断言。
- 本次新增 `TagSuggestionPromptBuilderTest` / `TagSuggestionOutputParserTest` 自带 fake，不计入同步清单。

### 18.6 已知限制

- AI 建议为「未匹配标签」罕见路径的第二跳网络请求，最坏 20s 超时（`TAG_SUGGESTION_TIMEOUT_MILLIS`）；超时/失败均静默降级，不阻塞记账主流程。
- 推荐 type 过滤复用既有 `(occurred_at, type)` 复合索引；更优的 `(type, occurred_at)` 前缀索引属未来 schema 项，当前单用户万笔量级无需。
- 报告失效机制沿用 §17.3：新建/删除标签不触碰 reports 失效逻辑，仅删除交易触发置 FAILED（合并标签的标脏为 §19 新增语义）。

---

## 19. 标签体系与 AI 治理迭代交付记录

> 触发时机：P1「独立收入标签体系 / NL 未命中直通未分类 / 整理入口 + 批量分类」与 P2「标签整合机制」落地。零 schema 变更（复用既有 `tags` 表、`(parent_id, name)` 唯一索引、`transactions.tag_id` 外键与 `(occurred_at, type)` 复合索引）。

### 19.1 收入种子化机制与 SQLite NULL 唯一空洞对策

- **运行时幂等种子化**：`EnsureIncomeTagsUseCase` 挂 `YunayuApplication.onCreate` 第三协程（`ensureIncomeTags()`，仿 `ensureReports()`），不走 migration、不改 `seedCallback`（后者仅新建库事务内生效）。启动时补齐「收入」根类与 6 种子子标签：根类仅经 `TagRepository.addRootTag` 白名单创建，子标签按名幂等补齐（已存在跳过、竞态命中 `DuplicateTagNameException` 计入 skipped、其余异常上抛）。
- **IncomeTags 单一数据源**：`IncomeTags.INCOME_ROOT_NAME = "收入"`、`INCOME_ROOT_ICON = "💰"`、`LIVING_ALLOWANCE_TAG = "生活费"`、`INCOME_SEED_SUB_TAGS = [生活费, 还款, AA收款, 理财收益, 兼职经营, 其他收入]`（列表顺序即 sortOrder 递增）。种子化、收支过滤、LLM 白名单与预算抵消排除统一引用本处常量，避免根名/子标签/图标多处硬编码漂移。
- **addRootTag 白名单 + 内存判重**：`TagRepositoryImpl.addRootTag` 仅接受 `IncomeTags.INCOME_ROOT_NAME`（白名单外抛 `IllegalArgumentException`）；因 SQLite 唯一索引 `(parent_id, name)` 对 `parent_id IS NULL` 不生效（NULL 互不相等，根节点重名不会被索引拦截，见 §7.2），根级重名须内存判重（`getAll().any { it.parentId == null && it.name == trimmed }` 命中抛 `DuplicateTagNameException`）。
- **根只读闭环**：收入根自然纳入 `TagManageScreen` 展示，根只读规则沿用 §11.3（`renameTag` / `deleteTag` 对 `parentId == null` 抛异常，UI 不暴露入口 + 仓储层拒绝双重防护）。

### 19.2 收支隔离契约

- **推荐回退 type 感知**：`GetRecentCategoriesUseCase` 回退按 `type` 分支——支出仅用四大根类补足（排除收入根）、收入仅用收入根及其子标签补足；`getRecentUsedTags` 已按 type 独立统计（§18.1），收入与支出语境互不污染。
- **选择层按 type 过滤**：`QuickAddViewModel.loadAllTagsByRoot(type)` 收入仅保留收入根、支出排除收入根，QuickAdd「更多分类」选择层收入仅见收入体系、支出四根类不变。
- **管理页筛选树全量**：`TransactionManageViewModel.loadAllTagsByRoot` 不做 type 过滤，收支管理页标签筛选树保持全量（收入根 + 支出四根类），筛选语义不受收支方向影响。

### 19.3 NL 未命中直通未分类（范围收窄）

- **命中保留**：NL 解析命中已有标签自动挂载不动（`ParseNaturalLanguageTransactionUseCase.resolveTagId` 归一匹配候选集）。
- **未命中直通**：未命中 `tagPhrase` → `draft.tagId = null` → 落库 `tag_id IS NULL`（未分类），零打断，替代上轮建议卡。
- **移除数字模式新建表单与单条 AI 建议链**：删除 8 文件——`domain/nl/SuggestNewTagUseCase.kt`、`TagSuggestionPromptBuilder.kt`、`TagSuggestionOutputParser.kt`、`nl/model/TagSuggestion.kt` + 对应 3 个测试 + `ui/screen/quickadd/QuickAddNewTag.kt`。
- **保留瘦身版能力**：`QuickAddViewModel.createSubTag`、`TagRepository.addSubTag` 链路、`NLTransactionParser.generate` 接缝保留，供整理功能复用。

### 19.4 整理批量链路

- **入口与未分类聚合**：收支管理页 `TopAppBar`「整理 N」按钮（N = `observeUncategorizedCount`，`tag_id IS NULL` 走既有索引），点击进入 `OrganizeScreen`。
- **分批策略**：`BATCH_SIZE = 25` 条串行调 LLM（`OrganizeSuggestUseCase`）；提示词要求分类判断优先看备注、金额与时间仅作辅助；收入记录强制收入体系白名单（`OrganizePromptBuilder` incomeRule + `ApplyOrganizeUseCase.resolveCreate` 收入记录 `rootName` 非「收入」即拒绝）。
- **逐条接受/修改/拒绝**：REVIEWING 阶段逐条决定；MODIFY 转 ATTACH 语义（仅可选已有标签，不允许新建）。
- **事务边界 applyTagAssignments**：确认后 `ApplyOrganizeUseCase` 按 tagId 分组，`TransactionDao.applyTagAssignments`（`@Transaction`）单事务批量应用，任一组失败整体回滚；新建标签走 `addSubTag`（重名 `DuplicateTagNameException` 复用同名标签改挂载）。
- **进度与取消**：进度 `doneBatches/totalBatches`（x/y）；批级超时 `BATCH_TIMEOUT_MILLIS = 40_000L` + 重试 1 次（`BATCH_RETRY_ATTEMPTS = 2`）；`organizeJob` 句柄 + 批边界 `ensureActive()` 取消 + `retryFailed` 对失败集可重入续整理。
- **部分成功不丢数据**：失败条目经 `failedRecordIds` 透出并保留未分类可重试；无 API 前置检查（`parser.isAvailable()`）明确 `ERROR_NO_API` 提示不崩。
- **报告标脏**：整理应用后对受影响记录去重 `occurredAt` 循环 `ReportRepository.invalidateWhereWindowContains`（标脏失败不阻断，仅 `CancellationException` 重抛）；ReportRepository 零接口改动（复用 §16/§17.3 既有方法）。

### 19.5 TagMergeExecutor 接缝设计与叶子合并约束

- **FindMergeCandidatesUseCase 预筛**：加载全量标签 → 排除根类与带子级者（仅保留叶子）→ 经 `getDeleteImpact` 取每叶子直接交易记录数 → 预筛 `countA + countB > 3` → 同根优先、按合计降序取上限 `MAX_PAIRS = 30` 对 → 每 `BATCH_SIZE = 15` 对为一批调 LLM → 解析并过滤 `KEEP_BOTH` 返回合并候选。
- **LLM 批量判定**：`MergeCandidatePromptBuilder` 三选（`A_INTO_B` 丢弃 A 保留 B / `B_INTO_A` 丢弃 B 保留 A / `KEEP_BOTH` 两者保留），把握不足一律 KEEP_BOTH；LLM 仅建议、合并必须用户确认（`TagManageViewModel.confirmMerge`）。
- **入口**：标签管理页「整合」按钮 + 整理完成后 best-effort 检测提示（`triggerMergeHint`，失败静默不计、不阻塞 DONE 态）。
- **TagMergeExecutor 接缝**：`TagRepository.mergeTags`（domain）完成业务校验（两标签存在、均非根、drop 为叶子、不可合并自身），委托 `TagMergeExecutor`（data，`RoomTagMergeExecutor`）经 `database.withTransaction` 先迁移 `transactions.tag_id` 再删除冗余标签（同事务原子）。顺序敏感：先迁移后删除，否则外键 `ON DELETE SET_NULL` 先把迁移目标交易置空，合并语义被破坏。
- **仅叶子可合并**：tags 子树外键 `ON DELETE CASCADE`，带子级删除会误删整棵子树，故 `mergeTags` 对 `all.any { it.parentId == dropTagId }` 抛 `IllegalArgumentException`。
- **合并后报告标脏**：`MergeTagsUseCase` 合并前先 `getOccurredAtsByTagIds` 快照 drop 标签直接挂载交易的 `occurredAt`，合并后逐个 `invalidateWhereWindowContains`（标脏失败不阻断）。

### 19.6 接口扩展 fake 同步纪律

- 接口扩展（`TagRepository` 新增 `addRootTag` / `mergeTags`；`TransactionRepository` 新增 `observeUncategorizedCount` / `getUncategorized` / `assignTags` 三方法 + `getOccurredAtsByTagIds` 一方法）不设默认实现，须同步更新全部手写 fake：
  - `FakeTagRepository` 10 处（addRootTag + mergeTags）：`GetRecentCategoriesUseCaseTest`、`FindMergeCandidatesUseCaseTest`、`EnsureIncomeTagsUseCaseTest`、`ApplyOrganizeUseCaseTest`、`MergeTagsUseCaseTest`、`ParseNaturalLanguageTransactionUseCaseTest`、`QuickAddViewModelTest`、`TransactionManageViewModelTest`、`TagManageViewModelTest`、`OrganizeViewModelTest`。
  - `FakeTransactionRepository` 14 处（observeUncategorizedCount / getUncategorized / assignTags / getOccurredAtsByTagIds）：`EnsureReportsUseCaseTest`、`GenerateReportUseCaseTest`、`AddParsedTransactionUseCaseTest`、`AddTransactionUseCaseTest`、`DeleteTransactionUseCaseTest`、`MonthlyBudgetEngineImplTest`、`HomeViewModelTest`、`QuickAddViewModelTest`、`ReportViewModelTest`、`TransactionManageViewModelTest`、`TagManageViewModelTest`、`MergeTagsUseCaseTest`、`OrganizeViewModelTest`、`ApplyOrganizeUseCaseTest`。
  - `data/.../TestFakes.kt`：`FakeTransactionDao` 同步 4 个 DAO 方法（`observeUncategorizedCount` / `getUncategorizedSnapshot` / `applyTagAssignments` / `getOccurredAtsByTagIds`），并新增 `FakeTagMergeExecutor`。
- 本次新增测试（`EnsureIncomeTagsUseCaseTest` / `FindMergeCandidatesUseCaseTest` / `ApplyOrganizeUseCaseTest` / `MergeTagsUseCaseTest` / `OrganizeViewModelTest` 等）自带 fake，其中既有文件仍需同步；后续再扩接口，先更新上述 fake 再编译。

### 19.7 已知限制

- **AI 批量时延串行最坏分钟级**：25 条/批 × 40s 超时 × 2 次尝试，未分类量大时整理耗时为批数 × 最坏 80s，无并发批次。
- **withTimeoutOrNull 无法打断阻塞读**：`CompletionRequester` 的阻塞 HTTP read 超时依赖底层 readTimeout，协程 `withTimeoutOrNull` 仅作外层兜底，不能真正中断已阻塞的 IO 调用。
- **并发整理窗口**：整理期间新增的未分类记录不在本次快照内，需退出重进整理页重新快照。
- **标签整合仅叶子**：带子级的标签不可合并（CASCADE 语义约束），需先处理其子树。
- **OrganizePromptBuilder note JSON 转义已补齐**：本迭代起备注经 `escapeJsonString` 转义（反斜杠 / 双引号 / 换行等），不再破坏提示词 JSON 结构。
- **种子化失败时收入选择层为空可落未分类**：`EnsureIncomeTagsUseCase` 异常上抛时收入体系缺失，收入记账选择层为空仍可落库为未分类，重启后种子化自愈。
- **快照-合并窗口新增交易漏标脏**：`MergeTagsUseCase` 先快照 drop 标签交易 `occurredAt` 再合并，快照后新挂到 drop 标签的交易不会被本次合并标脏报告（窗口极窄，可接受）。

---

## 20. 账户体系迭代交付记录

> 触发时机：P1「账户体系」独立迭代落地（schema v4→v5），按账户分开展示持有资金、记账账户选择、收支管理账户筛选与账户管理页。

### 20.1 Schema v5 与 MIGRATION_4_5

- `accounts` 表：`id`(PK autoGenerate) / `name`(TEXT NOT NULL) / `created_at`，唯一索引 `index_accounts_name`。
- `transactions` 表重建：新增 `account_id`（置于 `tag_id` 之后），可空外键 `REFERENCES accounts(id) ON DELETE SET NULL`，新增索引 `index_transactions_account_id`。
- 迁移步骤（整体包事务，沿用 MIGRATION_1_2 / 2_3 / 3_4 先例）：① 建 accounts 表 + 唯一索引；② `INSERT OR IGNORE` 种子预置三账户（单一数据源 `AccountPresets.PRESET_NAMES`，created_at 取迁移时刻）；③ transactions 重建为 8 列（携带 tag_id / account_id 双外键，外键写最终表名 tags / accounts，RENAME 后引用保持有效），历史数据 `account_id` 恒 NULL（历史不导入账户归属）；④ 重建 4 索引（tag_id / occurred_at / occurred_at+type / account_id）。
- 无需 MIGRATION_1_2 的备份表环节：本次 DROP 的是子表 transactions（非被其它表外键引用的父表），不会触发其它表对本表的 SET NULL。
- 导出 schema `data/schemas/com.expfal.yunayu.data.local.YunayuDatabase/5.json`，identityHash `50d28dd9635842e5301e6f8dbafc478a`。
- `MigrationTest` v4→v5 用例：accounts 种子 3 行且名称顺序对齐、唯一索引与 account_id 索引存在、历史交易 account_id 恒 NULL。

### 20.2 预置账户双路径种子化

- 单一数据源 `AccountPresets.PRESET_NAMES = [微信, 支付宝, 银行卡]`（列表顺序即迁移种子插入顺序），迁移内联与启动补齐统一引用，避免账户名多处硬编码漂移。
- 双路径：迁移 `INSERT OR IGNORE`（存量库升级即补齐）+ `EnsureAccountsUseCase` 挂 `YunayuApplication.onCreate` 第四协程（仿 ensureReports / ensureIncomeTags），按名幂等补齐——已存在跳过、竞态命中 `DuplicateAccountNameException` 计入 skipped、其余异常上抛由调用方记日志兜底。
- 复活语义：删除某预置账户后，下次启动按名补齐（与收入根种子化同语义）；已产生交易的 account_id 已 SET NULL，不因账户复活而重挂。

### 20.3 总资金口径恒等式

- 恒等式：各账户余额之和 + 未指定账户 = 全历史净结余（现有持有资金），不变更 §14.2 口径。
- `TransactionDao.observeHeldCents` SQL 零改动；新增 `observeBalancesByAccount`：单条 `GROUP BY t.account_id`（LEFT JOIN accounts 取账户名），未指定账户（account_id IS NULL）也作为一组（accountId / accountName 均 null）。
- `AccountRepository.observeBalances` 直接映射 `List<AccountBalance>`；空账户 GROUP BY 天然不显示、全未指定仅总计行。
- `TransactionDaoTest` androidTest 恒等式守护：`observeHeldCents() == observeBalancesByAccount().sumOf { balanceCents }`。

### 20.4 账户记忆 DataStore 契约

- 实例名 `account_prefs`（`preferencesDataStore(name = "account_prefs")`，单例按名去重）；键 `longPreferencesKey("last_used_account_id")`。
- null 语义：从未选择 = 键不存在（读为 null）；`saveLastUsedAccountId(null)` 删除键（等价于未选择）。
- 写入时机：记账落库成功后 fire-and-forget（`viewModelScope.launch` + `runCatching`），失败仅记日志、`CancellationException` 重抛、绝不触碰 saving / saveFailed 状态机。
- 预选校验：`QuickAddViewModel.reloadAccounts` 读 lastUsedAccountId 后 `takeIf { id -> accounts.any { it.id == id } }` 校验 id ∈ 账户列表，否则回退 null（未指定）。

### 20.5 AccountFilter 语义与 accountMode 参数化

- `AccountFilter` sealed interface：`All`（不设账户过滤）/ `Unspecified`（account_id IS NULL）/ `Specific(accountId)`。
- DAO `accountMode` 参数化：`ACCOUNT_MODE_ALL = 0` / `ACCOUNT_MODE_UNSPECIFIED = 1` / `ACCOUNT_MODE_SPECIFIC = 2`；`observeFiltered` / `observeFilteredByTags` 双查询重载均新增 `(accountMode, accountId)`，SQL 以 `:accountMode = 0 OR (:accountMode = 1 AND account_id IS NULL) OR (:accountMode = 2 AND account_id = :accountId)` 与时间 / 备注 / 标签自由组合。
- `TransactionRepositoryImpl.observeFiltered` 加 `accountFilter` 参，经 `AccountFilter.toModeAndId()` 映射为 DAO `(mode, id)`。

### 20.6 记账账户选择与账户管理页

- 记账选择：`QuickAddSheet` 数字与 NL 两模式共享 `AccountChipsRow`（首位「未指定」+ 各账户单选互斥，账户列表空则整行不渲染）；`selectedAccountId` 落库透传为 `Transaction.accountId`。
- 账户管理页：`HomeScreen` 新增「管理账户」入口（`FullScreen.ACCOUNT_MANAGE` 六态之一）；增 / 改名经弹窗 OutlinedTextField + 内联错误（重名 `DuplicateAccountNameException` →「同名账户已存在」），删除「先算影响面再二次确认」两段式（文案「删除后 N 条记录将变为未指定」），FK `ON DELETE SET NULL` 由 DB 执行、不级联删除交易。
- 报告口径与账户无关：增 / 改名 / 删除账户不触碰报告失效逻辑（无标脏联动）。

### 20.7 接口扩展 fake 同步纪律

- 接口扩展（`TransactionRepository.observeFiltered` 加 `accountFilter` 参；`AccountRepository` 新增 observeAccounts / getAccounts / observeBalances / addAccount / renameAccount / getDeleteImpact / deleteAccount / observeLastUsedAccountId / saveLastUsedAccountId 九方法）不设默认实现，须同步全部手写 fake。
- `observeFiltered` 加参原子同步 14 处 `FakeTransactionRepository`：EnsureReportsUseCaseTest / GenerateReportUseCaseTest / AddParsedTransactionUseCaseTest / AddTransactionUseCaseTest / DeleteTransactionUseCaseTest / MonthlyBudgetEngineImplTest / MergeTagsUseCaseTest / ApplyOrganizeUseCaseTest（:domain）+ HomeViewModelTest / QuickAddViewModelTest / ReportViewModelTest / TransactionManageViewModelTest / TagManageViewModelTest / OrganizeViewModelTest（:ui）。
- `data/.../TestFakes.kt`：`FakeTransactionDao.observeFiltered` / `observeFilteredByTags` 同步 `(accountMode, accountId)` 入参，并新增 `FakeAccountDao`；`FakeAccountRepository` 由各测试类内私有 fake 承载（HomeViewModelTest / QuickAddViewModelTest / TransactionManageViewModelTest / AccountManageViewModelTest / EnsureAccountsUseCaseTest），不在 TestFakes.kt 中承载。
- 本次新增测试（`EnsureAccountsUseCaseTest`、`AccountRepositoryImplTest`）自带 fake 不计入同步清单；后续再扩接口先更新上述 fake 再编译。

### 20.8 已知限制

- 报告口径与账户无关：报告聚合不区分账户，无账户维度的报告标脏联动（属既定口径，非缺陷）。
- 账户管理页「交易数」取最小实现：逐账户 `getDeleteImpact`（内部单条 COUNT）计数，账户数少、可接受；不做单条聚合 SQL。

---

## 21. 主题美化迭代交付记录

> 触发时机：UI 美化迭代落地（卡通图主题参考），仅主题层改动、零业务逻辑；浅 / 深两套品牌色板整体替换 M3 默认配色。

### 21.1 品牌色板决策

- 来源：卡通图「主题 / 图标」仅作配色 / 风格灵感，非 UI 布局参考；整体气质樱粉 + 奶油暖调、扁平圆润、低饱和、温馨童趣。
- 浅色：background #FFF8F6、primary 暖棕 #7A4F4F、secondary #E8879C（深化腮红粉保证可读）、tertiary #7FA37A（深化鼠尾草绿）、primaryContainer #FFE6E6、outline 暖灰系；error 沿用 M3 默认语义红（不混入粉色）。
- 深色：background #2B2326、primary 提亮樱粉 #F2B8C6、onPrimary #4A2E33、primaryContainer #6B4450 等，整体替换 M3 默认深紫为深暖灰紫底 + 提亮樱粉；error 沿用 M3 深色默认语义红。
- 前景 / 背景组合已做对比度自查（正文 ≥ 4.5:1）。

### 21.2 Theme.kt 覆写策略

- 以 M3 默认 lightColorScheme / darkColorScheme 为基底，仅覆写品牌 token（background / surface / surfaceVariant / primary / onPrimary / primaryContainer / onPrimaryContainer / secondary / secondaryContainer / tertiary / tertiaryContainer / onSurface / onSurfaceVariant / outline），覆盖全仓 91 处语义色调用、零回归。
- onSecondary / onTertiary 未覆写：当前全仓零调用，保持 M3 默认基底派生，留待未来需要时再补。
- `YUNAYU_SHAPES`：仅覆写 medium=16dp（卡片大圆角）、small=10dp（chips / 小控件协调），其余沿用默认。
- `YUNAYU_TYPOGRAPHY`：仅覆写 headlineLarge / displayLarge / headlineMedium / titleLarge 四个金额专用 style——在默认 TextStyle 上仅加 fontWeight=Bold + fontFeatureSettings="tnum"（数字等宽），字号 / 行高 / 字族不动（防布局回归）；仅金额数字使用，勿扩展至通用文本。
- ktlint 顶层 val SCREAMING_SNAKE_CASE 约束：命名 `YUNAYU_SHAPES` / `YUNAYU_TYPOGRAPHY`（ktlint property-naming 规则要求顶层 val 大写蛇形）。

### 21.3 HeldFundsCard 视觉强化

- 透明 Card（containerColor = Color.Transparent）+ 品牌渐变背景：浅色 primaryContainer→surface 两色，深色 primaryContainer→secondaryContainer→surface 三色，`isSystemInDarkTheme` 分支、静态无动画。
- 签名 / 数据流零改动：`HeldFundsCard(heldCents, heldByAccount)` 入参与内部状态（超支 error 语义、按账户分组区、总计行）不变。

### 21.4 已知限制

- 视觉走查留待真机：浅 / 深两套主题的对比度自查为静态测算，真机走查（含 HeldFundsCard 渐变观感）留待设备验证。

---

## 22. 标签收敛与发布工程迭代交付记录

> 触发时机：P1「标签父类选项收敛」行为变更 + P2「App 图标」+ 版本号 + gitignore 工程卫生落地。零 schema 变更（不改 tags / transactions 表，仅行为与资源层调整）。

### 22.1 叶子语义推荐契约

- `GetRecentCategoriesUseCase` 推荐结果收敛为「仅叶子」：`recent` 先过滤「拥有子标签」的父类，仅保留叶子（`recentLeaves`）。
- 叶子判定基于「拥有子标签」而非 `parentId`：先 `getChildren(null)` 取根，再逐根 `getChildren(root.id)` 取子，构建「拥有子级的父类 id 集合」（`childrenByRootId.filterValues { it.isNotEmpty() }.keys`）；推荐结果的 `parentId` 可能缺失，故不用 `parentId` 判叶。
- 补足规则（`DEFAULT_LIMIT = 4`，按 `id` 去重）：
  - 支出：各支出根类子标签平铺（`name != 收入` 的根，有子则平铺子、无子则视该根为叶子），排除收入根子树；
  - 收入：仅收入根的子标签（收入根自身不参与补足）；收入根无子则视收入根为叶子。
- 降级路径：`getChildren(null)` 或任一 `getChildren(root.id)` 失败 → `recent.take(DEFAULT_LIMIT)` 原样返回、补足为空，不崩溃；`CancellationException` 照常重抛。
- 测试：`GetRecentCategoriesUseCaseTest` 全量重写 11 用例（非叶子过滤 / 支出平铺 / 去重 / 满额不补 / 收入仅子 / 支出排收入子树 / 无子根按叶 / 根查询失败降级 / 子查询失败降级 / 时间窗透传 / type 透传）。

### 22.2 TagTreeList 三宿主收敛

- 行为变更：`TagTreeList` 移除根自身可点选 self 行，父类仅作分组头（折叠/展开，`clickable(enabled = hasChildren)`），不可被选为标签；只渲染子类行供点选。
- 三宿主同组件、同时生效：
  - 快速记账选择层（`QuickAddSheet`「更多分类」，单选，点选即关闭）；
  - 收支管理筛选层（`TransactionManageScreen` 标签多选弹层，点选不关闭、底部「完成」关闭）；
  - 整理选择弹层（`OrganizeScreen` 修改目标选择，单选，点选即回填并关闭）。
- 历史数据保留：已挂父类标签的交易照常显示（`tagId` 指向父类的交易不受影响），仅不再提供新选择入口，零数据迁移。

### 22.3 图标资源结构与 adaptive 方案

- 启动器图标替换为用户提供的卡通图（粉色圆脸表情，与 §21 品牌主题同源）。
- 资源结构：mipmap 全密度（hdpi/mdpi/xhdpi/xxhdpi/xxxhdpi）`ic_launcher.png` / `ic_launcher_round.png` + `ic_launcher_foreground.png`；`mipmap-anydpi-v26/ic_launcher.xml` 与 `ic_launcher_round.xml` 为 adaptive icon——`background = @color/ic_launcher_background`（品牌浅粉 #FFF8F6，对齐 ui/theme Color.kt LIGHT_BACKGROUND）、`foreground = @mipmap/ic_launcher_foreground`（提取的表情线条层）。
- 取舍原因：源图脸体与背景同色（同为浅粉），无法完整抠出脸体，故采用「线条前景 + 浅粉底色」方案——background 用品牌浅粉铺底，foreground 仅承载表情线条层，避免脸体与底色粘连成一团。
- `AndroidManifest` 新增 `android:icon="@mipmap/ic_launcher"` / `android:roundIcon="@mipmap/ic_launcher_round"`；minSdk=26，真机（Redmi K80 Ultra）恒走 adaptive 路径。

### 22.4 版本记录

- `versionName` 1.0.0 → 1.1.0（备份 / 编辑时间与转账 / CI），`versionCode` 1 → 2。
- `versionName` 1.1.0 → 1.2.0（周预算余量、支出标签精简、本地生活方式洞察），`versionCode` 2 → 3。
- `versionName` 1.2.0 → 1.3.0（记账热路径 / 备份加固 / 首页合流与体验打磨、Release R8），`versionCode` 3 → 4。
- `versionName` 1.3.0 → 1.4.0（账户聚合观察 / 标签排序一致性 / 共用记账布局），`versionCode` 4 → 5。
- `versionName` 1.4.0 → 1.4.1（通知运行时权限 / 订阅到期轻提醒），`versionCode` 5 → 6。
- `versionName` 1.4.1 → 1.5.0（收支筛选汇总 / 键盘运算与模板 / 订阅 schema v11 / CSV 与备份提醒 / API Key 加密 / 主题），`versionCode` 6 → 7。

### 22.5 已知限制

- 源图无透明背景，无法完整抠出脸体，图标以「线条前景 + 浅粉底色」呈现，非完整脸体形象。
- 历史已挂父类标签的交易数据保留（仅不再提供新选择入口），如需后续清理须经整理 / 标签合并链路处理。

---

## 23. 交易编辑 / 期初余额 / 转账迭代交付记录

> 触发时机：三项需求（交易编辑、账户期初余额、转账）落地。schema v4→v5 后再次升级 v5→v6，新增 accounts 期初余额列与独立 transfers 转账表；TransactionType 不动，转账结构性隔离于收支统计之外。

### 23.1 Schema v6 与 MIGRATION_5_6

- `accounts` 表新增 `initial_balance_cents` 期初余额列（`INTEGER NOT NULL DEFAULT 0`，`ALTER TABLE ADD COLUMN` 简单列添加）。
- 新增 `transfers` 表：`id`(PK autoGenerate) / `from_account_id`(NOT NULL FK→accounts, ON DELETE CASCADE) / `to_account_id`(NOT NULL FK→accounts, ON DELETE CASCADE) / `amount_cents`(NOT NULL) / `note`(TEXT 可空) / `occurred_at`(NOT NULL) / `created_at`(NOT NULL)；三索引 `occurred_at` / `from_account_id` / `to_account_id`。
- `MIGRATION_5_6` 单事务包裹（沿用 MIGRATION_1_2 / 2_3 / 3_4 / 4_5 先例）：① accounts ADD COLUMN 期初；② CREATE TABLE transfers；③ 建三索引。SQL 与 Room 由 `TransferEntity` / `AccountEntity` 生成的 schema 严格一致。
- `YunayuDatabase` version 5→6、`exportSchema` 输出 `data/schemas/com.expfal.yunayu.data.local.YunayuDatabase/6.json`；`DatabaseModule` 注册 `MIGRATION_5_6` 并新增 `provideTransferDao`；`RepositoryModule` 新增 `bindTransferRepository`。
- `MigrationTest` v5→v6 用例：accounts 期初列存在、transfers 表与三索引存在、存量账户期初恒 0。

### 23.2 转账建模决策（独立 transfers 表）

- **结论**：新建独立 `transfers` 表，`TransactionType` 不动（仅 EXPENSE / INCOME），转账经独立 `TransferRepository` / `RecordTransferUseCase` 落库。
- **权衡理由**：独立表对现有收支口径零污染，无需全局排查所有收支聚合 SQL；TRANSFER 类型扩展会污染 transactions 语义（金额正负语义混乱），改动面大且回归测试成本高。
- **结构性隔离**：`RecordTransferUseCase` 仅注入 `TransferRepository`，不触碰 `ReportRepository` / 预算仓储、不触发报告标脏——这是设计而非遗漏（转账只改变账户余额，不影响任何收支口径）。
- **外键语义**：`from_account_id` / `to_account_id` 均 `ON DELETE CASCADE`（转账离开账户后即失去意义），与 `transactions.account_id` 的 `ON DELETE SET NULL`（交易置未指定）不同。
- **转账净额聚合**：`TransferDao.observeNetByAccount` 以 `UNION ALL`（转出记负、转入记正）`GROUP BY account_id` 产出每账户转账净额，供账户余额聚合使用。

### 23.3 资金口径决策（含期初 + 转账守恒）

- **账户余额** = 期初余额 + 交易净额（收入−支出）+ 转账净额（转入−转出）；未指定账户无期初与转账，仅含交易净额。`AccountRepositoryImpl.observeBalances` 以 `combine(observeAll, observeBalancesByAccount, observeNetByAccount)` 三流聚合。
- **observeHeldCents** = 期初总和 + 交易净结余：`TransactionRepositoryImpl` 以 `combine(observeHeldCents, observeInitialBalanceSum)` 求和（`AccountDao.observeInitialBalanceSum` = `SUM(initial_balance_cents)`）。
- **恒等式**：总资金 = Σ账户余额 + 未指定净额 = 期初总和 + 累计净结余；转账在账户间守恒（Σ转出 = Σ转入）不改变总额。
- **报告 / 预算口径与转账无关**：转账不触碰报告标脏、不计入月支出统计。

### 23.4 交易编辑决策

- **数据层**：`TransactionDao` 新增 `@Update update(entity)` + `getById(id)`；`TransactionRepository` 新增 `getById` / `updateTransaction`。
- **整行覆盖 + createdAt 保留**：`TransactionRepositoryImpl.updateTransaction` 先 `getById` 取 `createdAt`（不存在则静默返回，不做无意义 update），再 `update(toEntity(existing.createdAt))` 整行覆盖金额 / 类型 / 备注 / 标签 / 账户，`occurredAt` 由用例透传原值、`createdAt` 保留原值（编辑不改变发生时间与创建时间）。
- **校验**：`UpdateTransactionUseCase` 校验 id 非 0、金额 > 0、type ∈ `TransactionType.entries`；任一失败抛 `IllegalArgumentException` 不产生写入。
- **编辑标脏复用删除单点循环**：更新成功后 `reportRepository.invalidateWhereWindowContains(transaction.occurredAt)` 置覆盖窗口报告 FAILED（标脏失败不阻断更新成功，仅 `CancellationException` 重抛），复用 §17.3 删除标脏先例。
- **occurredAt 本期不可编辑**：`EditTransactionViewModel` 打开时按主键加载并预填，保存时透传加载到的 `occurredAt` 原值，UI 不提供时间编辑入口。

### 23.5 评审修复留痕

- **编辑加载竞态防护**：`EditTransactionViewModel.open` 以 `loadJob?.cancel()` 取消上一次未完成加载并重置全部陈旧状态；回写前两次校验 `_uiState.value.transactionId == transactionId`（旧加载迟到时丢弃结果，防止旧目标数据覆盖新目标）；事件流 `extraBufferCapacity = 1 + DROP_OLDEST` 杜绝跨开闭回放陈旧事件。
- **账户写操作 withTransaction 原子化**：`AccountRepository` 新增 `addAccount(name, initialBalanceCents)` / `updateAccount(id, newName, initialBalanceCents)` 原子接口，`AccountRepositoryImpl` 以 `database.withTransaction` 包裹建户+写期初 / 改名+写期初，任一步失败整体回滚，避免「账户已建但期初丢失」的半写。
- **selectTab 清 pending**：`TransactionManageViewModel.selectTab` 切换「收支 / 转账」时同时清空 `pendingDelete` 与 `pendingTransferDelete`，避免跨 Tab 删除确认弹窗叠加。
- **Composable 拆分**：`QuickAddSheet` 拆分为 `QuickAddForm` / `ExpenseFormHeader` / `TransferFormBranch` / `TypeToggle` / `FeedbackSection` 等子组件；`TransactionManageScreen` 拆分为 `ManageTabRow` / `ManageTabContent` / `ManageDialogs` 等子组件，降复杂度。
- **gate*.log 入 gitignore**：`.gitignore` 追加 `gate*.log`（与既有 `androidtest_assemble.log` / `gate_run.log` 并列，门禁/构建日志不入库）。

### 23.6 接口扩展 fake 同步纪律

- `AccountRepository` 新增 `addAccount(name, initialBalanceCents)` / `updateAccount` / `updateInitialBalance` 三方法、`TransactionRepository` 新增 `getById` / `updateTransaction` 两方法，均不设默认实现，须同步全部手写 fake。
- `FakeAccountRepository`（addAccount 双参 + updateAccount + updateInitialBalance）承载于：`EnsureAccountsUseCaseTest`、`HomeViewModelTest`、`QuickAddViewModelTest`、`TransactionManageViewModelTest`、`AccountManageViewModelTest` 共 5 处。
- `FakeTransactionRepository`（getById + updateTransaction）承载于：`EnsureReportsUseCaseTest`、`GenerateReportUseCaseTest`、`AddParsedTransactionUseCaseTest`、`AddTransactionUseCaseTest`、`DeleteTransactionUseCaseTest`、`MergeTagsUseCaseTest`、`MonthlyBudgetEngineImplTest`、`ApplyOrganizeUseCaseTest`（:domain 8 处）+ `OrganizeViewModelTest`、`ReportViewModelTest`、`TagManageViewModelTest`（:ui 3 处）共 11 处。
- `data/.../TestFakes.kt`：`FakeAccountDao` 补 `updateInitialBalance` / `observeInitialBalanceSum`、`FakeTransactionDao` 补 `update` / `getById`，并新增 `FakeTransferDao`。

### 23.7 已知限制

- **转账编辑不做**：本期仅支持转账录入 / 查看 / 删除，无编辑入口（`TransferRepository` 仅 `observeTransfers` / `insertTransfer` / `deleteById`）。
- **时间编辑不做**：交易编辑不含时间字段（`occurredAt` 保持原值），报告标脏以原 `occurredAt` 命中窗口。
- **NL 不支持转账**：自然语言记账仅收支两态，转账仅数字模式三段切换入口。
- **INFO 级遗留**：`updateTransaction` 对已删行静默成功（`getById` 返回 null 时直接 return，不报错）；转账模式切换残留 from/to 选择（`setType` / `setNlMode` 退出转账时不清理 `fromAccountId` / `toAccountId`，下次进转账模式时若未重选可能残留），均属低风险可接受。

---

## 24. 九项优化迭代交付记录

> 触发时机：用户实机反馈 9 项 UI/UX 优化落地（手动记备注栏、模式改名、自动滚动、侧栏导航、键盘适配、FAB 位置、周常报告+饼图、冷启动画面、标签管理优化）。零 schema 变更，仅 UI 层与报告层增强。

### 24.1 周常报告技术决策

- **ReportPeriodType.WEEKLY**：枚举扩展新增 WEEKLY 值，`ReportPeriodType.entries` 自动包含。
- **周窗口定义**：本周一 00:00 至下周一 00:00 半开区间（与月/年窗口语义一致），`TimeWindows.weekWindow(anchorDate)` 计算。
- **期键格式**：ISO weekBasedYear（`DateTimeFormatter.ofPattern("YYYY-'W'ww")`），跨年周正确性：2027-01-01→2026-W53、2029-12-31→2030-W01。
- **byKey 反推锚点**：锚点从 1 月 1 日改为 1 月 4 日（ISO 周定义：1 月 4 日所在周为该年第一周），`LocalDate.of(year, 1, 4)` + `WeekFields.ISO.weekBasedYear()`。
- **预生成策略**：`EnsureReportsUseCase` 预生成上周周报，置于月/年之后（不阻塞既有补生成逻辑）。
- **标脏机制**：复用既有 `invalidateWhereWindowContains`，经 `window_start_ms/window_end_ms` 范围条件自动覆盖周报，零接口改动。
- **存储**：`reports` 表 `period_type` 字符串存储 WEEKLY，零 schema 变更。

### 24.2 饼状图技术决策

- **Canvas 自绘**：不引入第三方图表库，`PieChart.kt` 位于 `ui/component`，纯 Compose Canvas 绘制。
- **固定色板**：8 色预定义色板（红/橙/黄/绿/蓝/紫/粉/灰），标签映射经稳定哈希（`tag.hashCode() % palette.size`）确保颜色一致性。
- **Top8 +「其他」桶**：按金额降序取 Top8（`ReportCategoryLimits.TOP_CATEGORIES`），剩余归入「其他」，闭合 360°（`total - topSum`）。
- **渲染条件**：`expenseCents > 0` 且分类非空时显示饼状图，否则隐藏。
- **交互**：扇区/图例可点选高亮；圆心显示名称/金额/占比；详情面板含笔数、日均、最近流水与「查看流水」下钻；「其他」展开剩余分类（直播查询）。
- **图例**：标签名 + 占比百分数，位于饼状图下方，与列表色点共用 `PIE_COLORS`。

### 24.3 侧栏导航技术决策

- **ModalNavigationDrawer + TopAppBar**：`rememberDrawerState(DrawerValue.Closed)` + `rememberCoroutineScope()`。
- **DrawerContent 私有 Composable**：5 个 `NavigationDrawerItem`（收支管理 / 管理标签 / API 管理 / 报告 / 管理账户），点击设置 `FullScreen` 枚举 + `drawerState.close()`。
- **FullScreen 枚举分发不变**：`NONE / TAG_MANAGE / API_SETTINGS / REPORT / TRANSACTIONS / ACCOUNT_MANAGE`，`onFullScreenChange(FullScreen.NONE)` 回调传递。
- **TopAppBar 汉堡菜单**：`Icons.Default.Menu`，contentDescription「菜单」。
- **决策理由**：抽屉式侧栏（vs 底部导航）更适合低频配置入口，首页保持简洁。
- **FAB 位置**：FAB 保持 `Alignment.CenterEnd` + `padding(end = 16.dp)`，抽屉从左侧滑出，FAB 在右侧居中，无遮挡冲突。

### 24.4 自动滚动技术决策

- **HomeViewModel 事件机制**：`sealed interface HomeEvent { data class Saved(val feedbackMessage: String? = null) }` + `Channel(BUFFERED)` + `receiveAsFlow()`；记后反馈文案由首页 Snackbar 展示。
- **HomeScreen 收集**：`LaunchedEffect` 收集 events，Saved → `listState.animateScrollToItem(0)`。
- **触发时机**：仅新增记账触发（`homeViewModel.notifySaved()`），编辑弹层不触发。
- **状态传递**：`listState` 从 HomeScreen 传递给 `RecentTransactionsCard`，保持 LazyColumn 状态一致性。

### 24.5 冷启动技术决策

- **core-splashscreen 1.0.1**：`libs.versions.toml` 新增 `core-splashscreen = "1.0.1"`，`:app` build.gradle.kts 新增 `implementation(libs.core.splashscreen)`。
- **Theme.Yunayu.Splash**：`themes.xml` 新增 `Theme.Yunayu.Splash`，`windowSplashScreenBackground = #FED1D0`（浅粉，与图标边缘一致）。
- **installSplashScreen 先于 super.onCreate**：`MainActivity.onCreate` 首行 `installSplashScreen()`，确保过渡画面在 Activity 内容绘制前显示。
- **图标圆形遮罩风险**：部分设备（如 MIUI/HyperOS）可能裁剪图标边缘，需真机冒烟确认。

### 24.6 评审修复留痕

- **ISO 周年键**：周报告期键改用 `DateTimeFormatter.ofPattern("YYYY-'W'ww")`，修复跨年周（2027-01-01→2026-W53、2029-12-31→2030-W01）。
- **jan4 锚点**：`TimeWindows.byKey(weekly, key)` 反推锚点从 1 月 1 日改为 1 月 4 日（ISO 周定义：1 月 4 日所在周为该年第一周）。
- **饼图其他桶**：`total - top5Sum` 确保闭合 360°，避免浮点误差导致缺口。
- **remember(tag)**：`TagTreeList` 记忆展开集合，避免重组丢失状态。
- **ensureWeekly 顺序**：`EnsureReportsUseCase` 周报预生成置于月/年之后，不阻塞既有补生成逻辑。
- **HomeMainContent 拆分**：`HomeScreen` 主内容区抽取为私有 `HomeMainContent` Composable，降圈复杂度。

### 24.7 决策记录

- **抽屉式侧栏（vs 底部导航）**：低频配置入口适合侧栏收纳，首页保持简洁；底部导航适合高频切换的顶级目的地。
- **FAB 右侧居中（vs 底部上移）**：右侧居中避免遮挡最新记录金额，底部上移仍可能遮挡列表尾部。
- **饼图 Canvas 自绘（vs 第三方库）**：零依赖、包体积最小、可控性强；第三方库（如 MPAndroidChart）引入额外依赖且可能过度设计。
- **键盘适配仅自动记**：手动记模式使用数字键盘（系统自带），无需额外适配；自动记模式使用自定义输入框，需 WindowInsets 适配。

### 24.8 已知限制（观感项不修）

- **Drawer 五项同图标**：5 个 NavigationDrawerItem 均未设置 icon，使用默认无图标状态（观感项，不影响功能）。
- **Drawer 关闭动画顺序**：点击 NavigationDrawerItem 后先触发 `drawerState.close()` 再设置 FullScreen，动画与页面切换存在短暂重叠（观感项，不影响功能）。
- **Saved 事件缓冲重放**：`Channel(BUFFERED)` 确保 Saved 事件不丢失，但快速连续保存可能导致多次滚动（观感项，不影响功能）。

### 24.9 接口扩展 fake 同步纪律

- `ReportRepository` 新增 `observeWeekly` / `generateWeekly` 两方法，须同步 `FakeReportRepository`：`EnsureReportsUseCaseTest`、`GenerateReportUseCaseTest`、`ReportViewModelTest` 共 3 处。
- `EnsureReportsUseCase` 新增 `ensureWeekly` 逻辑，`FakeReportRepository` 需同步支持 WEEKLY 类型测试。
- 本次新增 `PieChartTest` 自带 fake，不计入同步清单；后续再扩接口先更新上述 fake 再编译。

---

## 25. 报告本地洞察与 schema v7

> 触发时机：报告升级——本地洞察、当期 ensure、新增记账标脏、分类下钻。

### 25.1 Schema v7

- `reports.local_insights TEXT NOT NULL DEFAULT ''`（实体默认空串；迁移存量行 `DEFAULT '[]'`）。
- `MIGRATION_6_7`：`ALTER TABLE reports ADD COLUMN local_insights TEXT NOT NULL DEFAULT '[]'`。
- 序列化：`j1:` + JSONArray `{k,t,d}`；`top_categories` 可选字段 `i`（tagId）。

### 25.2 生成与标脏语义

- `GenerateReportUseCase`：结构化 + `LocalInsightBuilder` 后恒 `SUCCESS`；LLM 失败仅 `analysisText=null`。
- 标脏统一 `STALE`（非 FAILED）：`AddTransactionUseCase` / `AddParsedTransactionUseCase` / Delete / Update 成功后 `invalidateWhereWindowContains`。
- `EnsureReportsUseCase`：上周/上月/(1 月上年) 之后再补 **本周 + 本月**（已存在则跳过）。

### 25.3 UI / 通知

- 报告详情：概览、双环比、预算块、可点分类、本地洞察卡、仅当有 `analysisText` 时显示 AI。
- 分类下钻：`HomeScreen` → `TransactionManageScreen(initialStart/End/TagIds)` + `applyWindowFilter`。
- `WeeklyReportNotifyWorker`：PeriodicWork 下周日提醒「本周消费复盘已更新」。
- Android 13+ 首次进入 `MainActivity` 申请 `POST_NOTIFICATIONS`；未授权时 Worker 不投递。
- `SubscriptionReminderNotifyWorker`：每日 10:00 调用 `CheckSubscriptionRemindersUseCase`，扣费日在 0–3 天内且未推送过则发轻通知。

---

## 26. AI 备注抽样与记一笔分类建议

> 触发时机：报告 AI 结合分类代表备注；记一笔按备注即时建议已有标签。

### 26.1 记一笔备注猜分类（1A）

- `SuggestTagsFromNoteUseCase`：复用 `NLTransactionParser.generate`；候选标签全名与整理同源；仅 ATTACH 已有标签，最多 3 个；失败/无 API → 空列表。
- `QuickAddViewModel`：`onManualNoteChange` debounce 300ms；`manualNote` 非空且用户未主动选分类时触发；频次预选在输入备注时清除以便建议；结果写入 `noteSuggestedTags`，与 `suggestedTags` 分区展示。
- UI：「根据备注建议」SuggestionChip 行；点选走 `onSelectTag`；已选分类后隐藏。

### 26.2 报告生成（已演进）

- 主路径本地：`GenerateReportUseCase` → 结构化 + `LocalInsightBuilder` + 叙事/建议；恒 SUCCESS。
- 时间纵深：详情现算近 6 期；生活费额度 Hero 复用今日 `MonthlyBudgetSnapshot`。
- 按需深读：`DeepReadReportUseCase` + 薄 prompt，经 `NLTransactionParser.generate`；写入 `analysisText`。
- 旧 `ReportPromptBuilder` / 全量备注抽样链路已移除。

---

## 41. 1.1.0：备份、编辑时间/转账、去密钥 APK、CI

- **签名**：`.gitignore` 忽略 `*.jks` / `*.keystore`；`scripts/backup-debug-keystore.*` 拷贝本机 debug 钥匙到 `Backups/`；CI Secret `YUNAYU_DEBUG_KEYSTORE_B64`；`YUNAYU_KEYSTORE_FILE` 可选注入 debug 签名。
- **API Key**：`data/build.gradle.kts` 的 `BuildConfig.NL_API_KEY` 恒为空串，公开包只认「API 设置」DataStore。1.5.0 起 Key 经 Android Keystore 加密后写入 DataStore，启动时迁移旧明文。
- **备份**：`LedgerBackup` + `LedgerBackupCodec` + `BackupRepository` 整库替换 JSON（不含 API Key）；菜单「备份与恢复」走 SAF。1.5.0 另提供 CSV 导出，并记录上次成功备份时间。
- **编辑**：`UpdateTransactionUseCase` 双窗口标脏；转账 `getById`/`update` + `UpdateTransferUseCase` + `EditTransferScreen`。
- **CI**：`.github/workflows/ci.yml` — main PR/push 跑 `test`+`ktlintCheck`；`v*` tag 打 APK 并发 Release。

---

## 42. 1.5.0：筛选汇总、记账提效、订阅字段、导出与安全

- **Room schema v11**：`subscriptions` 增加可空 `tag_id` / `default_account_id`；`MIGRATION_10_11` 用 `ALTER TABLE` 补列。备份 JSON 带上新字段，旧备份缺字段视为 null。`LedgerBackup.CURRENT_DB_VERSION` 对齐 11。
- **订阅记账**：`PostSubscriptionChargeUseCase` 优先用订阅自选标签与默认账户，未选时仍回退「学习 → 订阅」和页面当场选账户。
- **收支管理**：`observeFiltered` 增加类型与未分类条件；汇总走 SQL 聚合，不受 500 条分页影响。
- **记账键盘**：`NumberPad` 增加 `+` / `-` / `=`，保存前求值两段运算；常用模板存 DataStore，只填表不落库。
- **API**：连接测试用当前输入直调 parser，成功后仍由用户保存；认证头支持 Bearer / api-key / 两者；`max_completion_tokens` 默认 256。
- **主题**：DataStore 记住跟随系统 / 浅色 / 深色。

---

## 43. 2.0.0「谷谷歌歌」：纯离线瘦身、实时统计与全站视觉重构

- **版本号**：`app/build.gradle.kts` 升级为 `versionCode = 8`、`versionName = "2.0.0"`。
- **纯离线与零网络权限**：
  - `app/src/main/AndroidManifest.xml` 移除 `INTERNET` 权限，仅保留 `VIBRATE` 与 `POST_NOTIFICATIONS`。
  - 移除 `:domain` 下全部 `nl/`、`DeepReadReportUseCase`、`AddParsedTransactionUseCase`、`ApplyOrganizeUseCase`、`FindMergeCandidatesUseCase` 及相关模型/仓储接口。
  - 移除 `:data` 下 `ApiKeyCipher`、`NlParseModule`、`ApiNlParser`、`CompletionRequester`、`NlApiConfigRepositoryImpl` 及网络依赖。
  - 移除 `:ui` 下 `apiconfig/`、`organize/`、`TagMergeSheet`、`NlParseSection`、`QuickAddNoteSuggest`、`OrganizeModule`、`TagMergeModule` 及已废弃的 `LedgerEntryLayout`。
- **单页实时统计**：
  - 新增 `:domain` `stats/LoadPeriodStatsUseCase` 与对应模型与单测；`ReportScreen` / `ReportViewModel` 重构为无缓存实时聚合（周 / 月切换、预算额度联动、近 6 期趋势、分类占比下钻、本期大额 Top 3）。
  - Room schema 保持 v11 不变，避免破坏存量数据库与备份文件兼容性。
- **分类体系与预算智能推荐**：
  - `ExpenseSeedTags`（4 根 19 叶子）与 `IncomeTags`（6 叶子）对齐精简体系；`PostSubscriptionChargeUseCase` 优先匹配 `软件订阅` 并回退兼容旧名 `订阅`。
  - `MonthlyBudgetEngine` 新增 `RecentMonthExpense` 与默认方法 `getRecentMonthsExpenses(today)`，`MonthlyBudgetEngineImpl` 优先查询前两个完整自然月支出（无支出时回退当月）。
  - `MonthlyBudgetViewModel` 提供 `buildBudgetRecommendations`（均花 < ¥1000 按 ¥50 取整，否则 ¥100 取整，去重产出 `偏省 / 近两月均 / 留余量` 最多 3 档）。
- **全站视觉与交互体系**：
  - `Color.kt` / `Theme.kt` 确立奶油画布（`#FBF6F4` / 深色 `#181316`）、纯白描边主卡（`#FFFFFF` / `#251E22`）、可可棕主色（`#7A4F4F` / `#F2B8C6`）与克制樱粉容器（`#FCEBEF` / `#3D2830`）。
  - 新增 `CategoryDot.kt`（26 枚 Compose Canvas 1.8dp 圆角描边极简线性矢量图标 + 18 色柔和底色，全站统一使用 `CategoryBadge`）。
  - 重绘首页（顶栏 `Yunayu`、纯白 Hero 卡、按天分组卡片、悬浮胶囊底栏、分组卡片侧栏并加载真实应用图标）、记一笔（4×4 圆形纯数字键盘 + 竖胶囊保存键）、统计、收支管理、订阅开支、账户管理、标签管理、备份与恢复、编辑交易/转账（复用 `NumberPad` + 软键盘保存按钮）及月度预算弹层。
  - `DateTimePickers.kt` 重做为单抽屉奶油底 `ModalBottomSheet`（`YunayuCalendarCard` 月历 + `rememberSnapFlingBehavior` 吸附式时/分滚轮 + 昨天/此刻快捷按钮），并导出 `YunayuDateRangeSheet` 供收支管理页自定义日期范围复用。
  - `TagManageScreen.kt` 拖拽手柄改用 `detectVerticalDragGestures` + `localToRoot` 全局 Y 坐标换算目标槽位，拖拽期间锁定 `LazyColumn` 滚动，加入触感反馈、行内跟手平移与边框浮起效果。

---

## 44. 2.1.0：记账轻计算、快捷选时、Glance 桌面小组件与 1.x 残留清理

- **版本号**：`app/build.gradle.kts` 升级为 `versionCode = 9`、`versionName = "2.1.0"`。
- **清理 1.x 离线报告残留与无入口标签合并死代码（保持 schema v11 不变）**：
  - 保留 `ReportEntity`、`YunayuDatabase` `version = 11` 与 `BackupRepositoryImpl` 对历史 `reports` 表的备份/恢复读写（`ReportDao` 精简为 `getAll` / `insertAll` / `deleteAll`），保留 `CategoryShare` 与 `ReportPeriodType` 供实时统计复用。
  - 删除无入口的离线报告引擎/模型/测试（`EnsureReportsUseCase`、`GenerateReportUseCase`、`LocalInsightBuilder`、`ReportRepository`、`ReportRepositoryImpl`、`PieChart`、`PieChartHitTest` 等）与标签合并死代码（`MergeTagsUseCase`、`MergeResult`、`TagMergeExecutor`、`RoomTagMergeExecutor`、`TagRepository.mergeTags`）。
  - 热路径用例（`AddTransactionUseCase`、`DeleteTransactionUseCase`、`UpdateTransactionUseCase`）、`SubscriptionRepositoryImpl.postCharge` 与 `TagRepositoryImpl` 移除 `ReportRepository` 标脏写入。
- **记账键盘轻计算回归**：
  - `AmountInput.kt` 扩展两段四则运算 `AMOUNT_OPERATORS = setOf('+', '-', '×', '÷')`，内部使用 `BigDecimal` 计算并按 `HALF_UP` 四舍五入至「分」；支持末尾运算符替换与连算自动求值。
  - `NumberPad.kt` 新增顶部 `+ - × ÷ =` 胶囊条（键高微调至 `54.dp`），接入 `QuickAddScreen`、`EditTransactionScreen`、`EditTransferScreen`。
- **「记一笔」支持直接选时间 & 订阅表单日期统一**：
  - `QuickAddViewModel` / `QuickAddScreen` 新增 `occurredAt: Long? = null`（「此刻」胶囊 + 恢复此刻清除按钮，复用 `DateTimePickerFlow`），支出/收入与转账共用，保存后自动重置。
  - `DateTimePickers.kt` 新增 `YunayuDateSheet`，`SubscriptionManageScreen` 起始日 / 已记至替换手输文本框为统一月历抽屉。
- **桌面小组件与系统快捷入口（零新增权限）**：
  - 引入 `androidx.glance:glance-appwidget:1.1.1`，新增 `YunayuBudgetWidget`（`SizeMode.Responsive` 双尺寸、浅/深色 `ColorProvider`、直显「本周还可花 / 持有资金」与 `+ 记一笔` 胶囊）、`YunayuBudgetWidgetReceiver` 与 `YunayuWidgetUpdater`；`YunayuApplication` 观察预算快照与持有资金变化自动刷新小组件。
  - 新增静态 `shortcuts.xml`（记一笔 / 看统计）与下拉快捷设置磁贴 `QuickAddTileService`（Android 14+ 使用 `PendingIntent` 重载调用 `startActivityAndCollapse`）。
  - `HomeScreen` / `MainActivity` 支持 `ACTION_QUICK_ADD` / `EXTRA_OPEN_QUICK_ADD` 与 `ACTION_WEEKLY_REPORT` 深链，消费后清理 action/extra 防止配置变更重放。

---

## 45. 2.1.0（续）：统计深化、订阅预算联动、批量整理与本地自动备份

- **版本归属**：与 §44–§47 一并统一以 `versionCode = 9`、`versionName = "2.1.0"` 发布。
- **实时统计深化**：
  - `TransactionDao` / `TransactionRepository` 新增 `getIncomeByCategory`（带默认空列表实现兼容测试 fake）。
  - `LoadPeriodStatsUseCase` 放开 `ReportPeriodType.ANNUAL`（1–12 月趋势、年度 Top 5、按年天数计日均），新增 `RootCategoryShare` 大类聚合与 `incomeCategories`。
  - `ReportScreen` / `ReportViewModel` 升级为「周 / 月 / 年」三段切换、年度月柱点击进入月度详情、「支出分类 / 收入来源」与「细项 / 大类」切换，并将精准下钻（`tagIds` / `typeFilter` / `uncategorizedOnly`）打通至 `HomeScreen` 与 `TransactionManageViewModel.applyWindowFilter`。
- **预算与订阅联动**：
  - `MonthlyBudgetViewModel` 注入 `SubscriptionRepository`，在 `combine` 中汇总生效订阅数与月均摊总额，`MonthlyBudgetSheet` 温和提示固定开支。
- **收支管理批量多选**：
  - `TransactionDao` 新增 `updateTagIdChunked`、`updateAccountIdChunked`、`deleteByIdsChunked`（每批 900 条避开 SQLite 999 参数上限），零构造变更接入 `TransactionRepositoryImpl`。
  - `TransactionRow` 支持可选 `leading` 与 `onLongClick`；`TransactionManageScreen` / `TransactionManageViewModel` 支持「批量整理」入口与长按多选、全选、改分类、改账户与批量删除。
- **备份补全与本地定时自动备份（零新增权限、零新依赖、schema 保持 v11）**：
  - `LedgerBackup` / `LedgerBackupCodec` / `ImportBackupUseCase` 补全可选 `quickAddTemplates` 与 `themeMode` 字段，兼容老备份缺字段；`BackupRepositoryImpl` 在 `BackupPreferenceChanges.applyAndCommit` 中原子写入并支持失败回滚。
  - 新增 `AutoBackupConfig`、`selectAutoBackupEntriesToDelete`（仅匹配 `yunayu-auto-backup-*.json` 滚动保留最近 5 份）、`AutoBackupPreferencesRepositoryImpl`、`SafAutoBackupWriter`（原生 `DocumentsContract`）、`AutoBackupWorker`（每周周期任务）、`AndroidAutoBackupController` 与 `AutoBackupModule`。
  - `BackupScreen` / `BackupViewModel` 新增 `AutoBackupCard`，支持 `OpenDocumentTree` 选择目录并持久化权限、开关调度、立即备份一次、失效提示与解除绑定。

---

## 46. 工程质量与长期维护加固

- **大文件拆分（零行为变更）**：
  - `HomeScreen.kt` 拆分为 `HomeScreen.kt`（路由栈与脚手架骨架）、`HomeHeroSection.kt`（Hero 预算/资金主卡、备份与首用提示）与 `HomeChrome.kt`（悬浮胶囊底栏与分组侧栏抽屉）。
  - `SubscriptionManageScreen.kt` 拆分为 `SubscriptionManageScreen.kt`（主屏调度）、`SubscriptionCards.kt`（总览卡与订阅项卡片）与 `SubscriptionFormDialog.kt`（添加/编辑表单弹层与日期卡片）。
- **依赖升级与编译警告清理**：
  - `composeBom` 由 `2024.08.00` 升级至 `2025.02.00`（Compose `1.7.8` / Material3 `1.3.1`）；本机 SDK 仅安装 `android-34`，暂保持 `compileSdk = 34` / `targetSdk = 34`，待后续安装 Android 15 SDK 后再升 `targetSdk 35`。
  - 全仓 Hilt 注入参数 `@ApplicationContext` 统一改为 `@param:ApplicationContext`（消除 Kotlin 2.3 `KT-73255` 警告）；同步清理 `SubscriptionManageViewModelTest`、`QuickAddViewModelTest`、`AccountRepositoryImplTest` 中的编译警告。
- **R8 Release 构建加固与可选独立签名**：
  - `app/proguard-rules.pro` 补全 `GlanceAppWidgetReceiver` / `TileService` 与 `app.widget.**` / `app.shortcut.**` 保护规则。
  - `app/build.gradle.kts` 保留既有 `yunayuDebug` 签名不变，新增可选环境变量驱动的 `yunayuRelease` 签名配置。
- **CI 自动化回归升级（`.github/workflows/ci.yml`）**：
  - `test` job 纳入 `:app:assembleRelease`（R8 + LintVital 门禁）。
  - 新增 `android-test` job（发版 tag / `workflow_dispatch` / 每周日 cron 触发），在 API 34 模拟器实跑 `:data:connectedDebugAndroidTest`（覆盖 `MigrationTest` 等全部真库测试）。
  - `release` job 改为同时依赖 `[test, android-test]`，并在配置 `YUNAYU_RELEASE_KEYSTORE_B64` 时额外上传签名的 R8 Release APK（同时保留兼容旧安装的 debug APK）。

---

## 47. 告警清零与正式签名切换

- **Compose 1.7 告警清零**：`CategoryDot.kt` 中 14 处 `quadraticBezierTo` 全部替换为 `quadraticTo`（参数签名一致），全量构建消除 Kotlin 编译告警。
- **正式 R8 Release 签名切换**：
  - 生成独立 PKCS12 正式签名密钥 `Backups/yunayu-release.jks`（RSA 4096、`SHA256withRSA`、alias `yunayu-release`、有效期 25000 天，已 `.gitignore`），本地配置写入 `local.properties`（已 `.gitignore`），并同步上传 4 个 GitHub Actions Secrets（`YUNAYU_RELEASE_KEYSTORE_B64`、`YUNAYU_RELEASE_KEYSTORE_PASSWORD`、`YUNAYU_RELEASE_KEY_ALIAS`、`YUNAYU_RELEASE_KEY_PASSWORD`）。
  - `app/build.gradle.kts` 改为配置缓存友好的 `providers.environmentVariable` 优先、回落 `local.properties` 读取签名参数；未配置密钥的 CI `test` 冒烟构建仍产未签名包。
  - `.github/workflows/ci.yml` 的 `release` 任务切换为强制校验 4 个 `YUNAYU_RELEASE_*` Secrets（不写入 `$GITHUB_ENV` 明文密码），仅构建并发布正式 R8 签名版 `yunayu-bookkeeping-<versionName>-release.apk`（从旧 debug 签名迁移需先导出 JSON 备份再卸载重装恢复）。
- **发版对齐**：§44–§47 全部改动统一以 **`v2.1.0`**（`versionCode = 9`）正式发布。
