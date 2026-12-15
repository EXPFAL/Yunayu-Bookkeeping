package com.expfal.yunayu.domain.util

/**
 * 管理类列表的软上限：避免「全部」时间窗或无边界查询把整表灌进内存。
 * 备份导出仍走一次性 [getAll]，不受此限。
 */
object LedgerListLimits {
    /** 收支 / 转账管理列表默认最多展示行数。 */
    const val MANAGE = 500
}
