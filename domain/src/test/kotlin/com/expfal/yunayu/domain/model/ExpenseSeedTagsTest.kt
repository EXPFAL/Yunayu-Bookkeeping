package com.expfal.yunayu.domain.model

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/** [ExpenseSeedTags] 新库生活叶子清单。 */
class ExpenseSeedTagsTest {

    @Test
    fun `new life seed has 10 reorganized leaves`() {
        val life = ExpenseSeedTags.SEED_SUB_TAGS.getValue(ExpenseSeedTags.LIFE_ROOT_NAME)
        assertEquals(
            listOf(
                "外出就餐",
                "囤货食材",
                "饮品零食",
                "日用个护",
                "服饰鞋包",
                "数码外设",
                "交通出行",
                "生活缴费",
                "医疗健康",
                "经营进货",
            ),
            life,
        )
        assertFalse("餐饮" in life)
        assertFalse("洗衣" in life)
        assertFalse("水果" in life)
        assertFalse("购物" in life)
    }

    @Test
    fun `ensure list is the three incremental life leaves`() {
        assertEquals(
            listOf("囤货食材", "外出就餐", "经营进货"),
            ExpenseSeedTags.ENSURE_LIFE_CHILDREN,
        )
    }

    @Test
    fun `other roots match reorganized seed children`() {
        assertEquals(
            listOf("学习资料", "软件订阅", "考试认证", "学费住宿"),
            ExpenseSeedTags.SEED_SUB_TAGS.getValue(ExpenseSeedTags.STUDY_ROOT_NAME),
        )
        assertEquals(
            listOf("聚餐社交", "借还支出"),
            ExpenseSeedTags.SEED_SUB_TAGS.getValue(ExpenseSeedTags.SOCIAL_ROOT_NAME),
        )
        assertEquals(
            listOf("骑行工具", "游戏影音", "钓鱼户外"),
            ExpenseSeedTags.SEED_SUB_TAGS.getValue(ExpenseSeedTags.FUN_ROOT_NAME),
        )
        assertTrue(
            ExpenseSeedTags.ROOT_TAGS.map { it.first }.containsAll(
                listOf(
                    "学习",
                    "社交",
                    "生活",
                    "娱乐",
                ),
            ),
        )
    }
}
