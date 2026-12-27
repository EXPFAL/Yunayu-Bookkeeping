package com.expfal.yunayu.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.expfal.yunayu.data.local.dao.AccountDao
import com.expfal.yunayu.data.local.dao.ReportDao
import com.expfal.yunayu.data.local.dao.SubscriptionDao
import com.expfal.yunayu.data.local.dao.TagDao
import com.expfal.yunayu.data.local.dao.TransactionDao
import com.expfal.yunayu.data.local.dao.TransferDao
import com.expfal.yunayu.data.local.entity.AccountEntity
import com.expfal.yunayu.data.local.entity.ReportEntity
import com.expfal.yunayu.data.local.entity.SubscriptionEntity
import com.expfal.yunayu.data.local.entity.TagEntity
import com.expfal.yunayu.data.local.entity.TransactionEntity
import com.expfal.yunayu.data.local.entity.TransferEntity
import com.expfal.yunayu.domain.model.AccountPresets
import com.expfal.yunayu.domain.model.ExpenseSeedTags

/**
 * Yunayu 数据库。包含 accounts / tags / transactions / transfers / reports / subscriptions
 * （月度预算经 DataStore 存储，不落库）。
 *
 * Schema 变更策略：version 递增 + 显式 Migration，禁止 fallbackToDestructiveMigration
 * （用户数据不可丢失）；schema 经 exportSchema 输出至 data/schemas。
 */
@Database(
    entities = [
        AccountEntity::class,
        TagEntity::class,
        TransactionEntity::class,
        TransferEntity::class,
        ReportEntity::class,
        SubscriptionEntity::class,
    ],
    version = 11,
    exportSchema = true,
)
abstract class YunayuDatabase : RoomDatabase() {

    abstract fun accountDao(): AccountDao

    abstract fun tagDao(): TagDao

    abstract fun transactionDao(): TransactionDao

    abstract fun transferDao(): TransferDao

    abstract fun reportDao(): ReportDao

    abstract fun subscriptionDao(): SubscriptionDao

    companion object {
        const val NAME = "yunayu.db"

        /** PRD P0-3 内置四大类根标签；名与图标见 [ExpenseSeedTags.ROOT_TAGS]。 */
        private val ROOT_TAGS = ExpenseSeedTags.ROOT_TAGS

        /**
         * 种子子标签：与 [ExpenseSeedTags.SEED_SUB_TAGS] 同一数据源。
         * 仅首次建库（onCreate）执行一次；存量库由 [com.expfal.yunayu.domain.usecase.EnsureExpenseTagsUseCase] 补增量叶子。
         */
        private val SEED_SUB_TAGS = ExpenseSeedTags.SEED_SUB_TAGS

        /**
         * Schema v1 → v2 迁移（见 SCAFFOLD.md「Schema v2 增强记录」）。
         *
         * 1. tags 表重建：新增自引用外键 parent_id → id (CASCADE) 与唯一索引 (parent_id, name)。
         * 2. transactions 新增复合索引 (occurred_at, type)。
         * 3. 新建 date_ranges 子表（考试周 / 假期区间）。
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Room 2.6.1 不会自动为 migration 包事务：任何一条语句中断都会留下
                // 半迁移状态，导致下次启动在 version=2 与缺失对象之间反复崩溃。故整体包事务。
                db.beginTransaction()
                try {
                    // 1) tags 表重建：自引用外键 + 唯一索引（保留四大类根节点及其子树）
                    // 外键指向临时名 tags_new，RENAME 后由 SQLite 改写为 tags
                    db.execSQL(
                        "CREATE TABLE `tags_new` (" +
                            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                            "`name` TEXT NOT NULL, " +
                            "`parent_id` INTEGER, " +
                            "`sort_order` INTEGER NOT NULL, " +
                            "`icon` TEXT, " +
                            "`created_at` INTEGER NOT NULL, " +
                            "`updated_at` INTEGER NOT NULL, " +
                            "FOREIGN KEY(`parent_id`) REFERENCES `tags`(`id`) " +
                            "ON UPDATE NO ACTION ON DELETE CASCADE )",
                    )
                    db.execSQL(
                        "INSERT INTO `tags_new` " +
                            "(`id`, `name`, `parent_id`, `sort_order`, `icon`, `created_at`, `updated_at`) " +
                            "SELECT `id`, `name`, `parent_id`, `sort_order`, `icon`, `created_at`, `updated_at` " +
                            "FROM `tags`",
                    )
                    // 备份 transactions.tag_id：DROP 旧 tags 会触发既有外键 SET NULL，需重建后恢复
                    db.execSQL(
                        "CREATE TABLE `_tx_tag_backup` " +
                            "(`id` INTEGER PRIMARY KEY NOT NULL, `tag_id` INTEGER)",
                    )
                    db.execSQL(
                        "INSERT INTO `_tx_tag_backup` (`id`, `tag_id`) " +
                            "SELECT `id`, `tag_id` FROM `transactions` WHERE `tag_id` IS NOT NULL",
                    )
                    db.execSQL("DROP TABLE `tags`")
                    db.execSQL("ALTER TABLE `tags_new` RENAME TO `tags`")
                    db.execSQL(
                        "UPDATE `transactions` SET `tag_id` = (" +
                            "SELECT `_tx_tag_backup`.`tag_id` FROM `_tx_tag_backup` " +
                            "WHERE `_tx_tag_backup`.`id` = `transactions`.`id`" +
                            ") WHERE `id` IN (SELECT `id` FROM `_tx_tag_backup`)",
                    )
                    db.execSQL("DROP TABLE `_tx_tag_backup`")
                    db.execSQL(
                        "CREATE UNIQUE INDEX IF NOT EXISTS `index_tags_parent_id_name` " +
                            "ON `tags` (`parent_id`, `name`)",
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_tags_parent_id_sort_order` " +
                            "ON `tags` (`parent_id`, `sort_order`)",
                    )

                    // 2) transactions 新增复合索引 (occurred_at, type)
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_transactions_occurred_at_type` " +
                            "ON `transactions` (`occurred_at`, `type`)",
                    )

                    // 3) 新建 date_ranges 子表（考试周 / 假期区间）
                    db.execSQL(
                        "CREATE TABLE `date_ranges` (" +
                            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                            "`semester_id` INTEGER NOT NULL, " +
                            "`range_type` TEXT NOT NULL, " +
                            "`start_date` TEXT NOT NULL, " +
                            "`end_date` TEXT NOT NULL, " +
                            "FOREIGN KEY(`semester_id`) REFERENCES `semesters`(`id`) " +
                            "ON UPDATE NO ACTION ON DELETE CASCADE )",
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_date_ranges_semester_id` " +
                            "ON `date_ranges` (`semester_id`)",
                    )
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            }
        }

        /**
         * Schema v2 → v3 迁移：删除学期两表（semesters / date_ranges）。
         *
         * 学期预算已改为月度预算，semesters 与 date_ranges 不再使用；tags / transactions
         * 数据保留。先 DROP 子表 date_ranges（含指向 semesters 的外键），再 DROP 父表 semesters，
         * 避免外键强制开启时因引用顺序导致约束失败；整体包事务，防止半迁移状态。
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.beginTransaction()
                try {
                    db.execSQL("DROP TABLE `date_ranges`")
                    db.execSQL("DROP TABLE `semesters`")
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            }
        }

        /**
         * Schema v3 → v4 迁移：新增 reports 报告表 + 唯一索引 (report_type, period_key)。
         *
         * SQL 与 Room 由 [ReportEntity] 生成的 schema 严格一致（列名 / 类型 / 非空约束 / 列顺序），
         * 整体包事务，防止半迁移状态。
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.beginTransaction()
                try {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `reports` (" +
                            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                            "`report_type` TEXT NOT NULL, " +
                            "`period_key` TEXT NOT NULL, " +
                            "`window_start_ms` INTEGER NOT NULL, " +
                            "`window_end_ms` INTEGER NOT NULL, " +
                            "`income_cents` INTEGER NOT NULL, " +
                            "`expense_cents` INTEGER NOT NULL, " +
                            "`top_categories` TEXT NOT NULL, " +
                            "`prev_income_cents` INTEGER NOT NULL, " +
                            "`prev_expense_cents` INTEGER NOT NULL, " +
                            "`analysis_text` TEXT, " +
                            "`status` TEXT NOT NULL, " +
                            "`engine` TEXT NOT NULL, " +
                            "`content_version` TEXT NOT NULL, " +
                            "`generated_at` INTEGER NOT NULL)",
                    )
                    db.execSQL(
                        "CREATE UNIQUE INDEX IF NOT EXISTS `index_reports_report_type_period_key` " +
                            "ON `reports` (`report_type`, `period_key`)",
                    )
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            }
        }

        /**
         * Schema v4 → v5 迁移：新增 accounts 账户表 + 种子预置账户，transactions 表重建以新增
         * account_id 外键列。
         *
         * 1. 新建 accounts 表 + 唯一索引 (name)。
         * 2. 种子预置账户（单一数据源 [AccountPresets.PRESET_NAMES]）。
         * 3. transactions 表重建（8 列：原 7 列 + account_id 置于 tag_id 之后），历史数据
         *    account_id 恒为 NULL（历史不导入账户归属）。
         *
         * SQL 与 Room 由 [AccountEntity] / [TransactionEntity] 生成的 schema 严格一致（列名 / 类型 /
         * 非空约束 / 列顺序 / 外键 / 索引），整体包事务，防止半迁移状态。
         */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Room 2.6.1 不会自动为 migration 包事务：任何一条语句中断都会留下半迁移状态。
                db.beginTransaction()
                try {
                    // 1) 新建 accounts 表 + 唯一索引 (name)
                    db.execSQL(
                        "CREATE TABLE `accounts` (" +
                            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                            "`name` TEXT NOT NULL, " +
                            "`created_at` INTEGER NOT NULL)",
                    )
                    db.execSQL(
                        "CREATE UNIQUE INDEX IF NOT EXISTS `index_accounts_name` ON `accounts` (`name`)",
                    )

                    // 2) 种子预置账户（单一数据源 AccountPresets.PRESET_NAMES）
                    val now = System.currentTimeMillis()
                    val seedSql = buildString {
                        append("INSERT OR IGNORE INTO accounts(name, created_at) VALUES ")
                        append(AccountPresets.PRESET_NAMES.joinToString(", ") { "('$it', ?)" })
                    }
                    db.execSQL(seedSql, Array(AccountPresets.PRESET_NAMES.size) { now as Any? })

                    // 3) transactions 表重建：新增 account_id 列（置于 tag_id 之后），
                    // 外键写最终表名（tags / accounts），RENAME 后引用保持有效
                    db.execSQL(
                        "CREATE TABLE `transactions_new` (" +
                            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                            "`amount_cents` INTEGER NOT NULL, " +
                            "`type` TEXT NOT NULL, " +
                            "`note` TEXT, " +
                            "`tag_id` INTEGER, " +
                            "`account_id` INTEGER, " +
                            "`occurred_at` INTEGER NOT NULL, " +
                            "`created_at` INTEGER NOT NULL, " +
                            "FOREIGN KEY(`tag_id`) REFERENCES `tags`(`id`) " +
                            "ON UPDATE NO ACTION ON DELETE SET NULL, " +
                            "FOREIGN KEY(`account_id`) REFERENCES `accounts`(`id`) " +
                            "ON UPDATE NO ACTION ON DELETE SET NULL )",
                    )
                    // 历史数据 account_id 恒 NULL（历史不导入账户归属），无需 1_2 的备份表环节：
                    // 此处 DROP 的是子表 transactions（非被其它表外键引用的父表），不会触发其它表
                    // 对本表的 SET NULL，故直接重建即可。
                    db.execSQL(
                        "INSERT INTO `transactions_new` " +
                            "(`id`, `amount_cents`, `type`, `note`, `tag_id`, `account_id`, `occurred_at`, `created_at`) " +
                            "SELECT `id`, `amount_cents`, `type`, `note`, `tag_id`, NULL, `occurred_at`, `created_at` " +
                            "FROM `transactions`",
                    )
                    db.execSQL("DROP TABLE `transactions`")
                    db.execSQL("ALTER TABLE `transactions_new` RENAME TO `transactions`")

                    // 4) 重建索引（DROP transactions 会连带删除其上的索引）
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_transactions_tag_id` ON `transactions` (`tag_id`)",
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_transactions_occurred_at` ON `transactions` (`occurred_at`)",
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_transactions_occurred_at_type` ON `transactions` (`occurred_at`, `type`)",
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_transactions_account_id` ON `transactions` (`account_id`)",
                    )
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            }
        }

        /**
         * Schema v5 → v6 迁移：新增 accounts 期初余额列 + 新建 transfers 转账表。
         *
         * 1. accounts 新增 `initial_balance_cents` 期初余额列（非空默认 0，简单列添加）。
         * 2. 新建 transfers 表（from_account_id / to_account_id 均非空外键 → accounts.id，
         *    ON DELETE CASCADE）+ occurred_at / from_account_id / to_account_id 三索引。
         *
         * SQL 与 Room 由 [TransferEntity] / [AccountEntity] 生成的 schema 严格一致（列名 / 类型 /
         * 非空约束 / 列顺序 / 外键 / 索引），整体包事务，防止半迁移状态。
         */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.beginTransaction()
                try {
                    // 1) accounts 新增期初余额列（ALTER ADD COLUMN 要求非空列带默认值）
                    db.execSQL(
                        "ALTER TABLE accounts ADD COLUMN initial_balance_cents INTEGER NOT NULL DEFAULT 0",
                    )

                    // 2) 新建 transfers 表
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `transfers` (" +
                            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                            "`from_account_id` INTEGER NOT NULL, " +
                            "`to_account_id` INTEGER NOT NULL, " +
                            "`amount_cents` INTEGER NOT NULL, " +
                            "`note` TEXT, " +
                            "`occurred_at` INTEGER NOT NULL, " +
                            "`created_at` INTEGER NOT NULL, " +
                            "FOREIGN KEY(`from_account_id`) REFERENCES `accounts`(`id`) " +
                            "ON UPDATE NO ACTION ON DELETE CASCADE , " +
                            "FOREIGN KEY(`to_account_id`) REFERENCES `accounts`(`id`) " +
                            "ON UPDATE NO ACTION ON DELETE CASCADE )",
                    )

                    // 3) transfers 三索引
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_transfers_occurred_at` ON `transfers` (`occurred_at`)",
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_transfers_from_account_id` ON `transfers` (`from_account_id`)",
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_transfers_to_account_id` ON `transfers` (`to_account_id`)",
                    )
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            }
        }

        /**
         * Schema v6 → v7 迁移：reports 新增 `local_insights` 列（本地规则洞察 JSON）。
         *
         * 存量行默认 `[]`（空洞察列表）；整体包事务，防止半迁移状态。
         */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.beginTransaction()
                try {
                    db.execSQL(
                        "ALTER TABLE reports ADD COLUMN local_insights TEXT NOT NULL DEFAULT ''",
                    )
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            }
        }

        /**
         * Schema v7 → v10：本仓库 v7 已有 `local_insights`，补建手机端历史已有的 subscriptions 表。
         *
         * 跳过未导出的 v8/v9（旧机分支），直接对齐到 v10 实体集。
         */
        val MIGRATION_7_10 = object : Migration(7, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.beginTransaction()
                try {
                    ensureSubscriptionsTable(db)
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            }
        }

        /**
         * Schema v8 → v10：旧机中间版本兜底（可能已有 subscriptions，可能缺 local_insights）。
         */
        val MIGRATION_8_10 = object : Migration(8, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.beginTransaction()
                try {
                    ensureSubscriptionsTable(db)
                    ensureReportsLocalInsightsColumn(db)
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            }
        }

        /**
         * Schema v9 → v10：手机存量库（user_version=9）已有 subscriptions，缺 `reports.local_insights`。
         *
         * 正是「覆盖安装后打开无记录」的修复路径：Room 此前试图 9→7 降级失败，库打不开。
         */
        val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.beginTransaction()
                try {
                    ensureSubscriptionsTable(db)
                    ensureReportsLocalInsightsColumn(db)
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            }
        }

        /**
         * Schema v10 → v11：订阅可自选记账标签与默认账户。
         */
        val MIGRATION_10_11 = object : Migration(10, 11) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.beginTransaction()
                try {
                    ensureSubscriptionOptionalColumns(db)
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            }
        }

        /** 与手机 v9 一致的 subscriptions DDL（IF NOT EXISTS，可重复执行）。 */
        private fun ensureSubscriptionsTable(db: SupportSQLiteDatabase) {
            db.execSQL(
                "CREATE TABLE IF NOT EXISTS `subscriptions` (" +
                    "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                    "`name` TEXT NOT NULL, " +
                    "`amount_cents` INTEGER NOT NULL, " +
                    "`billing_cycle` TEXT NOT NULL, " +
                    "`note` TEXT, " +
                    "`is_active` INTEGER NOT NULL DEFAULT 1, " +
                    "`created_at` INTEGER NOT NULL, " +
                    "`updated_at` INTEGER NOT NULL, " +
                    "`billing_start_at` INTEGER NOT NULL DEFAULT 0, " +
                    "`last_posted_at` INTEGER, " +
                    "`last_posted_due_at` INTEGER)",
            )
            db.execSQL(
                "CREATE INDEX IF NOT EXISTS `index_subscriptions_is_active` " +
                    "ON `subscriptions` (`is_active`)",
            )
        }

        /** 订阅可选标签 / 默认账户列；已存在则跳过。 */
        private fun ensureSubscriptionOptionalColumns(db: SupportSQLiteDatabase) {
            val columns = mutableSetOf<String>()
            db.query("PRAGMA table_info(`subscriptions`)").use { cursor ->
                val nameIndex = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIndex >= 0) columns += cursor.getString(nameIndex)
                }
            }
            if ("tag_id" !in columns) {
                db.execSQL("ALTER TABLE `subscriptions` ADD COLUMN `tag_id` INTEGER")
            }
            if ("default_account_id" !in columns) {
                db.execSQL("ALTER TABLE `subscriptions` ADD COLUMN `default_account_id` INTEGER")
            }
        }

        /** 仅当 reports 尚无 local_insights 时 ALTER（v7 已有则跳过）。 */
        private fun ensureReportsLocalInsightsColumn(db: SupportSQLiteDatabase) {
            var hasColumn = false
            db.query("PRAGMA table_info(`reports`)").use { cursor ->
                val nameIndex = cursor.getColumnIndex("name")
                while (cursor.moveToNext()) {
                    if (nameIndex >= 0 && cursor.getString(nameIndex) == "local_insights") {
                        hasColumn = true
                        break
                    }
                }
            }
            if (!hasColumn) {
                db.execSQL(
                    "ALTER TABLE `reports` ADD COLUMN `local_insights` TEXT NOT NULL DEFAULT ''",
                )
            }
        }

        /**
         * 首次建库种子化四大类根节点及其子标签（SCAFFOLD.md 4.4 / §12）。
         *
         * 子标签来源：[ExpenseSeedTags]（生活类为囤货三餐 / 外出就餐 / 经营进货等）。
         * 本回调仅在 onCreate 首次建库事务内执行一次。
         */
        fun seedCallback(): Callback = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                val now = System.currentTimeMillis()
                ROOT_TAGS.forEachIndexed { index, (name, icon) ->
                    db.execSQL(
                        "INSERT INTO tags (name, parent_id, sort_order, icon, created_at, updated_at) " +
                            "VALUES (?, NULL, ?, ?, ?, ?)",
                        arrayOf<Any?>(name, index, icon, now, now),
                    )
                }
                ROOT_TAGS.forEach { (rootName, _) ->
                    val rootId = queryRootId(db, rootName)
                    SEED_SUB_TAGS[rootName].orEmpty().forEachIndexed { index, subName ->
                        db.execSQL(
                            "INSERT INTO tags (name, parent_id, sort_order, icon, created_at, updated_at) " +
                                "VALUES (?, ?, ?, ?, ?, ?)",
                            arrayOf<Any?>(subName, rootId, index, null, now, now),
                        )
                    }
                }
            }
        }

        /** 按名称回查根节点 id（不硬编码自增主键，兼容未来根类调整）。 */
        private fun queryRootId(db: SupportSQLiteDatabase, name: String): Long =
            db.query("SELECT id FROM tags WHERE name = ? AND parent_id IS NULL", arrayOf(name))
                .use { cursor ->
                    check(cursor.moveToFirst()) { "种子根标签缺失: $name" }
                    cursor.getLong(0)
                }
    }
}
