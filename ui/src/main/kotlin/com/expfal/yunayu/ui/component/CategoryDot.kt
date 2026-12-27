package com.expfal.yunayu.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 18 色柔和低饱和色板：覆盖 360° 均匀色相，保证高区分度同时保持奶油樱粉暖调和谐。
 */
val CATEGORY_DOT_PALETTE: List<Color> = listOf(
    Color(0xFFE06D88), // 0  樱粉红
    Color(0xFFD97254), // 1  珊瑚橘
    Color(0xFFE39B4B), // 2  暖杏橙
    Color(0xFFC9A63E), // 3  姜黄
    Color(0xFF8AA850), // 4  苔藓绿
    Color(0xFF4E9E6E), // 5  薄荷绿
    Color(0xFF3E9C94), // 6  青瓷绿
    Color(0xFF4B96B8), // 7  湖水蓝
    Color(0xFF6482C4), // 8  雾霾蓝
    Color(0xFF7D74C4), // 9  鸢尾紫
    Color(0xFFA472BD), // 10 丁香紫
    Color(0xFFC96EA4), // 11 梅子粉
    Color(0xFFB86B5E), // 12 砖红
    Color(0xFFA68663), // 13 奶茶褐
    Color(0xFF5D9482), // 14 灰松绿
    Color(0xFF5C82A6), // 15 钢青蓝
    Color(0xFF8E74A6), // 16 烟紫
    Color(0xFFBF796E), // 17 陶土粉
)

val INCOME_DOT_COLOR: Color = Color(0xFF4F965D)
val UNCATEGORIZED_DOT_COLOR: Color = Color(0xFF9C8D89)
private val BORROW_REPAY_EXPENSE_COLOR: Color = Color(0xFF9C7E76)

/** 内置支出标签显式色位映射（含旧名别名），确保所有常用标签互不撞色。 */
private val BUILTIN_EXPENSE_COLORS: Map<String, Color> = mapOf(
    "外出就餐" to CATEGORY_DOT_PALETTE[0], // 樱粉红
    "囤货食材" to CATEGORY_DOT_PALETTE[1], // 珊瑚橘
    "囤货三餐" to CATEGORY_DOT_PALETTE[1],
    "饮品零食" to CATEGORY_DOT_PALETTE[2], // 暖杏橙
    "饮品" to CATEGORY_DOT_PALETTE[2],
    "日用个护" to CATEGORY_DOT_PALETTE[17], // 陶土粉
    "购物" to CATEGORY_DOT_PALETTE[17],
    "服饰鞋包" to CATEGORY_DOT_PALETTE[10], // 丁香紫
    "数码外设" to CATEGORY_DOT_PALETTE[15], // 钢青蓝
    "交通出行" to CATEGORY_DOT_PALETTE[7], // 湖水蓝
    "交通" to CATEGORY_DOT_PALETTE[7],
    "生活缴费" to CATEGORY_DOT_PALETTE[6], // 青瓷绿
    "医疗健康" to CATEGORY_DOT_PALETTE[12], // 砖红
    "医疗" to CATEGORY_DOT_PALETTE[12],
    "经营进货" to CATEGORY_DOT_PALETTE[13], // 奶茶褐
    "学习资料" to CATEGORY_DOT_PALETTE[8], // 雾霾蓝
    "课本教辅" to CATEGORY_DOT_PALETTE[8],
    "软件订阅" to CATEGORY_DOT_PALETTE[16], // 烟紫
    "订阅" to CATEGORY_DOT_PALETTE[16],
    "考试认证" to CATEGORY_DOT_PALETTE[9], // 鸢尾紫
    "考证" to CATEGORY_DOT_PALETTE[9],
    "学费住宿" to CATEGORY_DOT_PALETTE[14], // 灰松绿
    "学费" to CATEGORY_DOT_PALETTE[14],
    "骑行工具" to CATEGORY_DOT_PALETTE[4], // 苔藓绿
    "骑行" to CATEGORY_DOT_PALETTE[4],
    "游戏影音" to CATEGORY_DOT_PALETTE[3], // 姜黄
    "游戏" to CATEGORY_DOT_PALETTE[3],
    "钓鱼户外" to CATEGORY_DOT_PALETTE[5], // 薄荷绿
    "运动" to CATEGORY_DOT_PALETTE[5],
    "聚餐社交" to CATEGORY_DOT_PALETTE[11], // 梅子粉
    "聚餐" to CATEGORY_DOT_PALETTE[11],
    "借还支出" to BORROW_REPAY_EXPENSE_COLOR, // 暖褐灰
    "还款" to BORROW_REPAY_EXPENSE_COLOR,
    // 旧名兼容
    "餐饮" to CATEGORY_DOT_PALETTE[0],
    "水果" to CATEGORY_DOT_PALETTE[4],
    "洗衣" to CATEGORY_DOT_PALETTE[6],
    "实习" to CATEGORY_DOT_PALETTE[15],
    "出游" to CATEGORY_DOT_PALETTE[5],
)

/** 内置收入标签显式色位映射（以清爽绿/青/暖金系区分不同来源）。 */
private val BUILTIN_INCOME_COLORS: Map<String, Color> = mapOf(
    "生活费" to Color(0xFF4F965D), // 鼠尾草绿
    "兼职经营" to Color(0xFF3E9C94), // 青瓷绿
    "AA收款" to Color(0xFF4B96B8), // 湖水蓝
    "他人还款" to Color(0xFF7D9E52), // 橄榄绿
    "还款" to Color(0xFF7D9E52),
    "理财收益" to Color(0xFFD29B44), // 琥珀金
    "红包其他" to Color(0xFF5D9482), // 松针绿
    "其他收入" to Color(0xFF5D9482),
)

/** 统一极简线性图标类型（24×24 归一化矢量，统一线宽与圆头转角）。 */
private enum class CategoryGlyph {
    BOWL,
    BOX,
    CUP,
    BOTTLE,
    SHIRT,
    DEVICE,
    TRANSIT,
    BOLT,
    CROSS,
    STACK,
    BOOK,
    CLOUD,
    AWARD,
    CAP,
    WRENCH,
    GAME,
    FISH,
    USERS,
    SWAP,
    WALLET,
    BRIEFCASE,
    SPLIT,
    RETURN,
    TREND,
    GIFT,
    TAG,
}

private val BUILTIN_EXPENSE_GLYPHS: Map<String, CategoryGlyph> = mapOf(
    "外出就餐" to CategoryGlyph.BOWL,
    "餐饮" to CategoryGlyph.BOWL,
    "囤货食材" to CategoryGlyph.BOX,
    "囤货三餐" to CategoryGlyph.BOX,
    "水果" to CategoryGlyph.BOX,
    "饮品零食" to CategoryGlyph.CUP,
    "饮品" to CategoryGlyph.CUP,
    "日用个护" to CategoryGlyph.BOTTLE,
    "购物" to CategoryGlyph.BOTTLE,
    "洗衣" to CategoryGlyph.BOTTLE,
    "服饰鞋包" to CategoryGlyph.SHIRT,
    "数码外设" to CategoryGlyph.DEVICE,
    "交通出行" to CategoryGlyph.TRANSIT,
    "交通" to CategoryGlyph.TRANSIT,
    "生活缴费" to CategoryGlyph.BOLT,
    "医疗健康" to CategoryGlyph.CROSS,
    "医疗" to CategoryGlyph.CROSS,
    "经营进货" to CategoryGlyph.STACK,
    "学习资料" to CategoryGlyph.BOOK,
    "课本教辅" to CategoryGlyph.BOOK,
    "软件订阅" to CategoryGlyph.CLOUD,
    "订阅" to CategoryGlyph.CLOUD,
    "考试认证" to CategoryGlyph.AWARD,
    "考证" to CategoryGlyph.AWARD,
    "学费住宿" to CategoryGlyph.CAP,
    "学费" to CategoryGlyph.CAP,
    "骑行工具" to CategoryGlyph.WRENCH,
    "骑行" to CategoryGlyph.WRENCH,
    "游戏影音" to CategoryGlyph.GAME,
    "游戏" to CategoryGlyph.GAME,
    "钓鱼户外" to CategoryGlyph.FISH,
    "运动" to CategoryGlyph.FISH,
    "聚餐社交" to CategoryGlyph.USERS,
    "聚餐" to CategoryGlyph.USERS,
    "借还支出" to CategoryGlyph.SWAP,
    "还款" to CategoryGlyph.SWAP,
)

private val BUILTIN_INCOME_GLYPHS: Map<String, CategoryGlyph> = mapOf(
    "生活费" to CategoryGlyph.WALLET,
    "兼职经营" to CategoryGlyph.BRIEFCASE,
    "AA收款" to CategoryGlyph.SPLIT,
    "他人还款" to CategoryGlyph.RETURN,
    "还款" to CategoryGlyph.RETURN,
    "理财收益" to CategoryGlyph.TREND,
    "红包其他" to CategoryGlyph.GIFT,
    "其他收入" to CategoryGlyph.GIFT,
)

/** 按分类名稳定映射颜色：内置标签零冲突，自定义标签使用 FNV-1a 均匀分布到 18 色板。 */
fun categoryColorFor(tagName: String?, isIncome: Boolean = false): Color {
    val trimmed = tagName?.trim().orEmpty()
    if (trimmed.isEmpty() || trimmed == "未分类") return UNCATEGORIZED_DOT_COLOR
    if (isIncome) {
        BUILTIN_INCOME_COLORS[trimmed]?.let { return it }
        return CATEGORY_DOT_PALETTE[fnvIndex(trimmed, CATEGORY_DOT_PALETTE.size)]
    }
    BUILTIN_EXPENSE_COLORS[trimmed]?.let { return it }
    return CATEGORY_DOT_PALETTE[fnvIndex(trimmed, CATEGORY_DOT_PALETTE.size)]
}

private fun resolveGlyph(tagName: String?, isIncome: Boolean): CategoryGlyph {
    val trimmed = tagName?.trim().orEmpty()
    if (trimmed.isEmpty() || trimmed == "未分类") return CategoryGlyph.TAG
    return if (isIncome) {
        BUILTIN_INCOME_GLYPHS[trimmed] ?: CategoryGlyph.TAG
    } else {
        BUILTIN_EXPENSE_GLYPHS[trimmed] ?: CategoryGlyph.TAG
    }
}

/**
 * 统一分类极简线性矢量徽章：柔彩圆角方底 + 1.8dp 圆头线条图标（无生硬描边，全站统一）。
 */
@Composable
fun CategoryBadge(
    tagName: String?,
    isIncome: Boolean = false,
    modifier: Modifier = Modifier,
    size: Dp = 34.dp,
) {
    val color = categoryColorFor(tagName, isIncome = isIncome)
    val glyph = resolveGlyph(tagName, isIncome = isIncome)
    Surface(
        modifier = modifier.size(size),
        shape = RoundedCornerShape(size * 0.34f),
        color = color.copy(alpha = 0.14f),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Canvas(modifier = Modifier.size(size * 0.54f)) {
                val stroke = Stroke(
                    width = 1.8.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round,
                )
                drawCategoryGlyph(glyph, color, stroke)
            }
        }
    }
}

private fun DrawScope.drawCategoryGlyph(glyph: CategoryGlyph, color: Color, stroke: Stroke) {
    val u = size.minDimension / 24f
    fun pt(x: Float, y: Float) = Offset(x * u, y * u)

    when (glyph) {
        CategoryGlyph.BOWL -> {
            drawArc(
                color = color,
                startAngle = 0f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = pt(3.5f, 6.5f),
                size = Size(17f * u, 13f * u),
                style = stroke,
            )
            drawLine(color, pt(3.5f, 13f), pt(20.5f, 13f), stroke.width, StrokeCap.Round)
            drawLine(color, pt(8f, 6f), pt(8f, 9.5f), stroke.width, StrokeCap.Round)
            drawLine(color, pt(12f, 4.5f), pt(12f, 9.5f), stroke.width, StrokeCap.Round)
            drawLine(color, pt(16f, 6f), pt(16f, 9.5f), stroke.width, StrokeCap.Round)
        }
        CategoryGlyph.BOX -> {
            val p = Path().apply {
                moveTo(12f * u, 3.5f * u)
                lineTo(20f * u, 7.8f * u)
                lineTo(20f * u, 16.2f * u)
                lineTo(12f * u, 20.5f * u)
                lineTo(4f * u, 16.2f * u)
                lineTo(4f * u, 7.8f * u)
                close()
            }
            drawPath(p, color, style = stroke)
            drawLine(color, pt(4f, 7.8f), pt(12f, 12.1f), stroke.width, StrokeCap.Round)
            drawLine(color, pt(20f, 7.8f), pt(12f, 12.1f), stroke.width, StrokeCap.Round)
            drawLine(color, pt(12f, 12.1f), pt(12f, 20.5f), stroke.width, StrokeCap.Round)
        }
        CategoryGlyph.CUP -> {
            val p = Path().apply {
                moveTo(6.5f * u, 8.5f * u)
                lineTo(17.5f * u, 8.5f * u)
                lineTo(15.8f * u, 20f * u)
                lineTo(8.2f * u, 20f * u)
                close()
            }
            drawPath(p, color, style = stroke)
            drawLine(color, pt(5f, 8.5f), pt(19f, 8.5f), stroke.width, StrokeCap.Round)
            drawLine(color, pt(12.5f, 8.5f), pt(14.5f, 3.5f), stroke.width, StrokeCap.Round)
            drawLine(color, pt(14.5f, 3.5f), pt(17f, 3.5f), stroke.width, StrokeCap.Round)
        }
        CategoryGlyph.BOTTLE -> {
            drawRoundRect(
                color = color,
                topLeft = pt(7.5f, 8.5f),
                size = Size(9f * u, 12f * u),
                cornerRadius = CornerRadius(2.5f * u, 2.5f * u),
                style = stroke,
            )
            drawLine(color, pt(12f, 8.5f), pt(12f, 4.5f), stroke.width, StrokeCap.Round)
            drawLine(color, pt(9.5f, 4.5f), pt(14.5f, 4.5f), stroke.width, StrokeCap.Round)
            drawLine(color, pt(14.5f, 4.5f), pt(16.5f, 6f), stroke.width, StrokeCap.Round)
        }
        CategoryGlyph.SHIRT -> {
            val p = Path().apply {
                moveTo(8.5f * u, 4.5f * u)
                lineTo(4f * u, 7f * u)
                lineTo(5.8f * u, 10.5f * u)
                lineTo(8f * u, 9.5f * u)
                lineTo(8f * u, 19.5f * u)
                lineTo(16f * u, 19.5f * u)
                lineTo(16f * u, 9.5f * u)
                lineTo(18.2f * u, 10.5f * u)
                lineTo(20f * u, 7f * u)
                lineTo(15.5f * u, 4.5f * u)
                quadraticBezierTo(12f * u, 7.5f * u, 8.5f * u, 4.5f * u)
                close()
            }
            drawPath(p, color, style = stroke)
        }
        CategoryGlyph.DEVICE -> {
            drawRoundRect(
                color = color,
                topLeft = pt(7f, 3.5f),
                size = Size(10f * u, 17f * u),
                cornerRadius = CornerRadius(2.5f * u, 2.5f * u),
                style = stroke,
            )
            drawLine(color, pt(10.5f, 17f), pt(13.5f, 17f), stroke.width, StrokeCap.Round)
        }
        CategoryGlyph.TRANSIT -> {
            drawRoundRect(
                color = color,
                topLeft = pt(5.5f, 3.5f),
                size = Size(13f * u, 13.5f * u),
                cornerRadius = CornerRadius(3f * u, 3f * u),
                style = stroke,
            )
            drawLine(color, pt(5.5f, 11f), pt(18.5f, 11f), stroke.width, StrokeCap.Round)
            drawLine(color, pt(9f, 17f), pt(7f, 20.5f), stroke.width, StrokeCap.Round)
            drawLine(color, pt(15f, 17f), pt(17f, 20.5f), stroke.width, StrokeCap.Round)
            drawCircle(color, radius = 1f * u, center = pt(9f, 14f))
            drawCircle(color, radius = 1f * u, center = pt(15f, 14f))
        }
        CategoryGlyph.BOLT -> {
            val p = Path().apply {
                moveTo(13.5f * u, 3f * u)
                lineTo(6f * u, 13f * u)
                lineTo(12f * u, 13f * u)
                lineTo(10.5f * u, 21f * u)
                lineTo(18f * u, 11f * u)
                lineTo(12f * u, 11f * u)
                close()
            }
            drawPath(p, color, style = stroke)
        }
        CategoryGlyph.CROSS -> {
            drawRoundRect(
                color = color,
                topLeft = pt(4f, 4f),
                size = Size(16f * u, 16f * u),
                cornerRadius = CornerRadius(4f * u, 4f * u),
                style = stroke,
            )
            drawLine(color, pt(12f, 8.5f), pt(12f, 15.5f), stroke.width, StrokeCap.Round)
            drawLine(color, pt(8.5f, 12f), pt(15.5f, 12f), stroke.width, StrokeCap.Round)
        }
        CategoryGlyph.STACK -> {
            val top = Path().apply {
                moveTo(12f * u, 4f * u)
                lineTo(20f * u, 8.2f * u)
                lineTo(12f * u, 12.4f * u)
                lineTo(4f * u, 8.2f * u)
                close()
            }
            drawPath(top, color, style = stroke)
            val mid = Path().apply {
                moveTo(4f * u, 12.3f * u)
                lineTo(12f * u, 16.5f * u)
                lineTo(20f * u, 12.3f * u)
            }
            drawPath(mid, color, style = stroke)
            val bot = Path().apply {
                moveTo(4f * u, 16.4f * u)
                lineTo(12f * u, 20.6f * u)
                lineTo(20f * u, 16.4f * u)
            }
            drawPath(bot, color, style = stroke)
        }
        CategoryGlyph.BOOK -> {
            val p = Path().apply {
                moveTo(12f * u, 6.5f * u)
                quadraticBezierTo(8f * u, 4.5f * u, 3.5f * u, 5.5f * u)
                lineTo(3.5f * u, 18.5f * u)
                quadraticBezierTo(8f * u, 17.5f * u, 12f * u, 19.5f * u)
                quadraticBezierTo(16f * u, 17.5f * u, 20.5f * u, 18.5f * u)
                lineTo(20.5f * u, 5.5f * u)
                quadraticBezierTo(16f * u, 4.5f * u, 12f * u, 6.5f * u)
                close()
            }
            drawPath(p, color, style = stroke)
            drawLine(color, pt(12f, 6.5f), pt(12f, 19.5f), stroke.width, StrokeCap.Round)
        }
        CategoryGlyph.CLOUD -> {
            drawRoundRect(
                color = color,
                topLeft = pt(3.5f, 5.5f),
                size = Size(17f * u, 13f * u),
                cornerRadius = CornerRadius(3f * u, 3f * u),
                style = stroke,
            )
            drawLine(color, pt(3.5f, 10f), pt(20.5f, 10f), stroke.width, StrokeCap.Round)
            drawLine(color, pt(7.5f, 14.5f), pt(12f, 14.5f), stroke.width, StrokeCap.Round)
        }
        CategoryGlyph.AWARD -> {
            drawCircle(color, radius = 5.5f * u, center = pt(12f, 9.5f), style = stroke)
            val p = Path().apply {
                moveTo(9f * u, 14.2f * u)
                lineTo(8f * u, 20.5f * u)
                lineTo(12f * u, 18.2f * u)
                lineTo(16f * u, 20.5f * u)
                lineTo(15f * u, 14.2f * u)
            }
            drawPath(p, color, style = stroke)
        }
        CategoryGlyph.CAP -> {
            val top = Path().apply {
                moveTo(12f * u, 5f * u)
                lineTo(21f * u, 9.5f * u)
                lineTo(12f * u, 14f * u)
                lineTo(3f * u, 9.5f * u)
                close()
            }
            drawPath(top, color, style = stroke)
            val base = Path().apply {
                moveTo(6.5f * u, 11.8f * u)
                lineTo(6.5f * u, 16.5f * u)
                quadraticBezierTo(12f * u, 19.5f * u, 17.5f * u, 16.5f * u)
                lineTo(17.5f * u, 11.8f * u)
            }
            drawPath(base, color, style = stroke)
            drawLine(color, pt(20.5f, 10f), pt(20.5f, 15f), stroke.width, StrokeCap.Round)
        }
        CategoryGlyph.WRENCH -> {
            drawLine(color, pt(6.5f, 17.5f), pt(14.5f, 9.5f), stroke.width, StrokeCap.Round)
            drawArc(
                color = color,
                startAngle = 30f,
                sweepAngle = 240f,
                useCenter = false,
                topLeft = pt(11.5f, 3.5f),
                size = Size(8.5f * u, 8.5f * u),
                style = stroke,
            )
            drawCircle(color, radius = 1.4f * u, center = pt(6f, 18f))
        }
        CategoryGlyph.GAME -> {
            drawRoundRect(
                color = color,
                topLeft = pt(3f, 7f),
                size = Size(18f * u, 10.5f * u),
                cornerRadius = CornerRadius(5f * u, 5f * u),
                style = stroke,
            )
            drawLine(color, pt(8f, 10.2f), pt(8f, 14.2f), stroke.width, StrokeCap.Round)
            drawLine(color, pt(6f, 12.2f), pt(10f, 12.2f), stroke.width, StrokeCap.Round)
            drawCircle(color, radius = 1.1f * u, center = pt(15.2f, 11.2f))
            drawCircle(color, radius = 1.1f * u, center = pt(17.6f, 13.4f))
        }
        CategoryGlyph.FISH -> {
            val wave = Path().apply {
                moveTo(3.5f * u, 17.5f * u)
                quadraticBezierTo(6.5f * u, 14.5f * u, 9.5f * u, 17.5f * u)
                quadraticBezierTo(12.5f * u, 20.5f * u, 15.5f * u, 17.5f * u)
                quadraticBezierTo(18f * u, 15f * u, 20.5f * u, 17.5f * u)
            }
            drawPath(wave, color, style = stroke)
            val hook = Path().apply {
                moveTo(13.5f * u, 4f * u)
                lineTo(13.5f * u, 11f * u)
                quadraticBezierTo(13.5f * u, 14.2f * u, 10.5f * u, 14.2f * u)
                quadraticBezierTo(8f * u, 14.2f * u, 8f * u, 11.5f * u)
            }
            drawPath(hook, color, style = stroke)
        }
        CategoryGlyph.USERS -> {
            drawCircle(color, radius = 3.2f * u, center = pt(9.5f, 8.5f), style = stroke)
            drawArc(
                color = color,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = pt(4f, 14f),
                size = Size(11f * u, 8.5f * u),
                style = stroke,
            )
            drawCircle(color, radius = 2.4f * u, center = pt(16.5f, 9.5f), style = stroke)
            drawArc(
                color = color,
                startAngle = 210f,
                sweepAngle = 135f,
                useCenter = false,
                topLeft = pt(13.5f, 14.5f),
                size = Size(7f * u, 7f * u),
                style = stroke,
            )
        }
        CategoryGlyph.SWAP -> {
            drawLine(color, pt(5f, 8.5f), pt(18.5f, 8.5f), stroke.width, StrokeCap.Round)
            drawLine(color, pt(15.5f, 5.5f), pt(18.5f, 8.5f), stroke.width, StrokeCap.Round)
            drawLine(color, pt(15.5f, 11.5f), pt(18.5f, 8.5f), stroke.width, StrokeCap.Round)
            drawLine(color, pt(19f, 15.5f), pt(5.5f, 15.5f), stroke.width, StrokeCap.Round)
            drawLine(color, pt(8.5f, 12.5f), pt(5.5f, 15.5f), stroke.width, StrokeCap.Round)
            drawLine(color, pt(8.5f, 18.5f), pt(5.5f, 15.5f), stroke.width, StrokeCap.Round)
        }
        CategoryGlyph.WALLET -> {
            drawRoundRect(
                color = color,
                topLeft = pt(3.5f, 6f),
                size = Size(17f * u, 12.5f * u),
                cornerRadius = CornerRadius(3f * u, 3f * u),
                style = stroke,
            )
            drawRoundRect(
                color = color,
                topLeft = pt(14.5f, 10.5f),
                size = Size(6f * u, 4f * u),
                cornerRadius = CornerRadius(1.2f * u, 1.2f * u),
                style = stroke,
            )
        }
        CategoryGlyph.BRIEFCASE -> {
            drawRoundRect(
                color = color,
                topLeft = pt(3.5f, 7.5f),
                size = Size(17f * u, 12f * u),
                cornerRadius = CornerRadius(2.5f * u, 2.5f * u),
                style = stroke,
            )
            drawArc(
                color = color,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = pt(8.5f, 4f),
                size = Size(7f * u, 7f * u),
                style = stroke,
            )
            drawLine(color, pt(3.5f, 12.5f), pt(20.5f, 12.5f), stroke.width, StrokeCap.Round)
        }
        CategoryGlyph.SPLIT -> {
            drawCircle(color, radius = 2.6f * u, center = pt(7.5f, 7.5f), style = stroke)
            drawCircle(color, radius = 2.6f * u, center = pt(16.5f, 16.5f), style = stroke)
            drawLine(color, pt(18f, 6f), pt(6f, 18f), stroke.width, StrokeCap.Round)
        }
        CategoryGlyph.RETURN -> {
            val p = Path().apply {
                moveTo(9f * u, 6f * u)
                lineTo(4.5f * u, 10f * u)
                lineTo(9f * u, 14f * u)
            }
            drawPath(p, color, style = stroke)
            val curve = Path().apply {
                moveTo(5f * u, 10f * u)
                lineTo(14.5f * u, 10f * u)
                quadraticBezierTo(19.5f * u, 10f * u, 19.5f * u, 14.5f * u)
                quadraticBezierTo(19.5f * u, 18.5f * u, 14.5f * u, 18.5f * u)
                lineTo(11f * u, 18.5f * u)
            }
            drawPath(curve, color, style = stroke)
        }
        CategoryGlyph.TREND -> {
            val p = Path().apply {
                moveTo(4f * u, 17f * u)
                lineTo(9.5f * u, 11.5f * u)
                lineTo(13.5f * u, 14.5f * u)
                lineTo(20f * u, 7f * u)
            }
            drawPath(p, color, style = stroke)
            drawLine(color, pt(15f, 7f), pt(20f, 7f), stroke.width, StrokeCap.Round)
            drawLine(color, pt(20f, 7f), pt(20f, 12f), stroke.width, StrokeCap.Round)
        }
        CategoryGlyph.GIFT -> {
            drawRoundRect(
                color = color,
                topLeft = pt(4f, 9f),
                size = Size(16f * u, 11f * u),
                cornerRadius = CornerRadius(2f * u, 2f * u),
                style = stroke,
            )
            drawLine(color, pt(12f, 9f), pt(12f, 20f), stroke.width, StrokeCap.Round)
            drawLine(color, pt(4f, 12.5f), pt(20f, 12.5f), stroke.width, StrokeCap.Round)
            drawArc(
                color = color,
                startAngle = 150f,
                sweepAngle = 210f,
                useCenter = false,
                topLeft = pt(6.5f, 4.5f),
                size = Size(5.5f * u, 4.5f * u),
                style = stroke,
            )
            drawArc(
                color = color,
                startAngle = 180f,
                sweepAngle = 210f,
                useCenter = false,
                topLeft = pt(12f, 4.5f),
                size = Size(5.5f * u, 4.5f * u),
                style = stroke,
            )
        }
        CategoryGlyph.TAG -> {
            val p = Path().apply {
                moveTo(4.5f * u, 11.5f * u)
                lineTo(4.5f * u, 5.5f * u)
                quadraticBezierTo(4.5f * u, 4.5f * u, 5.5f * u, 4.5f * u)
                lineTo(11.5f * u, 4.5f * u)
                lineTo(19.5f * u, 12.5f * u)
                lineTo(12.5f * u, 19.5f * u)
                close()
            }
            drawPath(p, color, style = stroke)
            drawCircle(color, radius = 1.2f * u, center = pt(8.5f, 8.5f))
        }
    }
}

private fun fnvIndex(text: String, modulo: Int): Int {
    var hash = 0x811c9dc5.toInt()
    for (ch in text) {
        hash = hash xor ch.code
        hash *= 0x01000193
    }
    return ((hash.toLong() and 0x7fffffffL) % modulo).toInt()
}
