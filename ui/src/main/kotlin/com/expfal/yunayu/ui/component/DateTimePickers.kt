package com.expfal.yunayu.ui.component

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

private val WHEEL_ITEM_HEIGHT = 36.dp
private val WEEKDAY_LABELS = listOf("一", "二", "三", "四", "五", "六", "日")

/**
 * 日期 + 时间选择底部弹层：单张奶油底抽屉内集成轻量月历卡 + 滚轮选时 + 昨天/此刻快捷胶囊。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DateTimePickerFlow(
    initialMillis: Long,
    onConfirm: (Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val initialZoned = remember(initialMillis) { Instant.ofEpochMilli(initialMillis).atZone(zone) }
    var selectedDate by remember(initialMillis) { mutableStateOf(initialZoned.toLocalDate()) }
    var displayedMonth by remember(initialMillis) { mutableStateOf(YearMonth.from(initialZoned.toLocalDate())) }
    var selectedHour by remember(initialMillis) { mutableIntStateOf(initialZoned.hour) }
    var selectedMinute by remember(initialMillis) { mutableIntStateOf(initialZoned.minute) }
    var wheelSyncToken by remember { mutableIntStateOf(0) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { SheetDragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "选择时间",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = "${selectedDate.monthValue}月${selectedDate.dayOfMonth}日 " +
                            "${"%02d".format(selectedHour)}:${"%02d".format(selectedMinute)}",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                QuickDatePill(label = "昨天") {
                    val yesterday = LocalDate.now().minusDays(1)
                    selectedDate = yesterday
                    displayedMonth = YearMonth.from(yesterday)
                }
                Spacer(Modifier.width(6.dp))
                QuickDatePill(label = "此刻") {
                    val now = LocalDateTime.now()
                    selectedDate = now.toLocalDate()
                    displayedMonth = YearMonth.from(now.toLocalDate())
                    selectedHour = now.hour
                    selectedMinute = now.minute
                    wheelSyncToken++
                }
            }

            YunayuCalendarCard(
                displayedMonth = displayedMonth,
                selectedDate = selectedDate,
                rangeStart = null,
                rangeEnd = null,
                onPrevMonth = { displayedMonth = displayedMonth.minusMonths(1) },
                onNextMonth = { displayedMonth = displayedMonth.plusMonths(1) },
                onSelectDate = { selectedDate = it },
            )

            TimeWheelCard(
                hour = selectedHour,
                minute = selectedMinute,
                syncToken = wheelSyncToken,
                onHourChange = { selectedHour = it },
                onMinuteChange = { selectedMinute = it },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Text("取消", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(
                    onClick = {
                        val localTime = LocalTime.of(selectedHour, selectedMinute)
                        val millis = selectedDate.atTime(localTime).atZone(zone).toInstant().toEpochMilli()
                        onConfirm(millis)
                    },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp),
                ) {
                    Text("确定", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/**
 * 单日期选择底部弹层：复用 [YunayuCalendarCard]，用于订阅起始日 / 已记至等纯日期表单字段。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun YunayuDateSheet(
    title: String,
    initialDate: LocalDate,
    allowClear: Boolean = false,
    onConfirm: (LocalDate) -> Unit,
    onClear: (() -> Unit)? = null,
    onDismiss: () -> Unit,
) {
    var displayedMonth by remember(initialDate) { mutableStateOf(YearMonth.from(initialDate)) }
    var selectedDate by remember(initialDate) { mutableStateOf(initialDate) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { SheetDragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.width(8.dp))
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = "${selectedDate.year}-${"%02d".format(selectedDate.monthValue)}-" +
                            "%02d".format(selectedDate.dayOfMonth),
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.SemiBold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
                Spacer(Modifier.weight(1f))
                QuickDatePill(label = "今天") {
                    val today = LocalDate.now()
                    selectedDate = today
                    displayedMonth = YearMonth.from(today)
                }
            }

            YunayuCalendarCard(
                displayedMonth = displayedMonth,
                selectedDate = selectedDate,
                rangeStart = null,
                rangeEnd = null,
                onPrevMonth = { displayedMonth = displayedMonth.minusMonths(1) },
                onNextMonth = { displayedMonth = displayedMonth.plusMonths(1) },
                onSelectDate = { selectedDate = it },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (allowClear && onClear != null) {
                    OutlinedButton(
                        onClick = onClear,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                    ) {
                        Text("清除", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                } else {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                    ) {
                        Text("取消", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                Button(
                    onClick = { onConfirm(selectedDate) },
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp),
                ) {
                    Text("确定", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/**
 * 日期范围选择底部弹层：复用 [YunayuCalendarCard]，点选起止日并以淡樱粉高亮区间。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun YunayuDateRangeSheet(
    onConfirm: (LocalDate, LocalDate) -> Unit,
    onDismiss: () -> Unit,
) {
    var displayedMonth by remember { mutableStateOf(YearMonth.now()) }
    var rangeStart by remember { mutableStateOf<LocalDate?>(null) }
    var rangeEnd by remember { mutableStateOf<LocalDate?>(null) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.background,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { SheetDragHandle() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "选择日期范围",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
                val preview = when {
                    rangeStart != null && rangeEnd != null ->
                        "${rangeStart!!.monthValue}/${rangeStart!!.dayOfMonth} - " +
                            "${rangeEnd!!.monthValue}/${rangeEnd!!.dayOfMonth}"
                    rangeStart != null ->
                        "${rangeStart!!.monthValue}/${rangeStart!!.dayOfMonth} 起"
                    else -> "轻点选择起止日"
                }
                Surface(
                    shape = CircleShape,
                    color = if (rangeStart != null) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHigh
                    },
                ) {
                    Text(
                        text = preview,
                        style = MaterialTheme.typography.labelMedium.copy(fontFeatureSettings = "tnum"),
                        color = if (rangeStart != null) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            YunayuCalendarCard(
                displayedMonth = displayedMonth,
                selectedDate = null,
                rangeStart = rangeStart,
                rangeEnd = rangeEnd,
                onPrevMonth = { displayedMonth = displayedMonth.minusMonths(1) },
                onNextMonth = { displayedMonth = displayedMonth.plusMonths(1) },
                onSelectDate = { date ->
                    val start = rangeStart
                    val end = rangeEnd
                    when {
                        start == null || end != null -> {
                            rangeStart = date
                            rangeEnd = null
                        }
                        date.isBefore(start) -> {
                            rangeStart = date
                            rangeEnd = start
                        }
                        else -> rangeEnd = date
                    }
                },
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                OutlinedButton(
                    onClick = onDismiss,
                    shape = CircleShape,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                ) {
                    Text("取消", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Button(
                    onClick = {
                        val start = rangeStart ?: return@Button
                        val end = rangeEnd ?: start
                        onConfirm(start, end)
                    },
                    enabled = rangeStart != null,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                    modifier = Modifier
                        .weight(1.4f)
                        .height(48.dp),
                ) {
                    Text("确定", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
internal fun YunayuCalendarCard(
    displayedMonth: YearMonth,
    selectedDate: LocalDate?,
    rangeStart: LocalDate?,
    rangeEnd: LocalDate?,
    onPrevMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onSelectDate: (LocalDate) -> Unit,
) {
    val today = remember { LocalDate.now() }
    val firstDayOffset = remember(displayedMonth) {
        displayedMonth.atDay(1).dayOfWeek.value - 1
    }
    val daysInMonth = remember(displayedMonth) { displayedMonth.lengthOfMonth() }
    val totalCells = firstDayOffset + daysInMonth
    val weekCount = (totalCells + 6) / 7

    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                IconButton(onClick = onPrevMonth, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = "上个月",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = "${displayedMonth.year}年 ${displayedMonth.monthValue}月",
                    style = MaterialTheme.typography.titleSmall.copy(
                        fontWeight = FontWeight.Bold,
                        fontFeatureSettings = "tnum",
                    ),
                    color = MaterialTheme.colorScheme.onSurface,
                )
                IconButton(onClick = onNextMonth, modifier = Modifier.size(34.dp)) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = "下个月",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth()) {
                WEEKDAY_LABELS.forEach { label ->
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            for (week in 0 until weekCount) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 2.dp),
                ) {
                    for (dayOfWeek in 0 until 7) {
                        val cellIndex = week * 7 + dayOfWeek
                        val day = cellIndex - firstDayOffset + 1
                        if (day in 1..daysInMonth) {
                            val date = displayedMonth.atDay(day)
                            val isSelected = selectedDate == date || rangeStart == date || rangeEnd == date
                            val isInRange = rangeStart != null && rangeEnd != null &&
                                !date.isBefore(rangeStart) && !date.isAfter(rangeEnd) && !isSelected
                            val isToday = date == today
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(36.dp)
                                    .background(
                                        if (isInRange) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            Color.Transparent
                                        },
                                        shape = RoundedCornerShape(8.dp),
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(34.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                isSelected -> MaterialTheme.colorScheme.primary
                                                isToday && !isInRange -> MaterialTheme.colorScheme.primaryContainer
                                                else -> Color.Transparent
                                            },
                                        )
                                        .clickable { onSelectDate(date) },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = day.toString(),
                                        style = MaterialTheme.typography.bodyMedium.copy(
                                            fontWeight = when {
                                                isSelected -> FontWeight.Bold
                                                isToday -> FontWeight.SemiBold
                                                else -> FontWeight.Normal
                                            },
                                            fontFeatureSettings = "tnum",
                                        ),
                                        color = when {
                                            isSelected -> MaterialTheme.colorScheme.onPrimary
                                            isToday || isInRange -> MaterialTheme.colorScheme.primary
                                            else -> MaterialTheme.colorScheme.onSurface
                                        },
                                    )
                                }
                            }
                        } else {
                            Spacer(modifier = Modifier.weight(1f).height(36.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimeWheelCard(
    hour: Int,
    minute: Int,
    syncToken: Int,
    onHourChange: (Int) -> Unit,
    onMinuteChange: (Int) -> Unit,
) {
    Surface(
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "具体时间",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "24 小时制",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                )
            }
            Spacer(Modifier.height(6.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(WHEEL_ITEM_HEIGHT * 3),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(WHEEL_ITEM_HEIGHT)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.75f)),
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    NumberWheel(
                        count = 24,
                        selectedValue = hour,
                        syncToken = syncToken,
                        onValueChange = onHourChange,
                        modifier = Modifier.width(88.dp),
                    )
                    Text(
                        text = ":",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 10.dp),
                    )
                    NumberWheel(
                        count = 60,
                        selectedValue = minute,
                        syncToken = syncToken,
                        onValueChange = onMinuteChange,
                        modifier = Modifier.width(88.dp),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun NumberWheel(
    count: Int,
    selectedValue: Int,
    syncToken: Int,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = selectedValue.coerceIn(0, count - 1))
    val flingBehavior = rememberSnapFlingBehavior(lazyListState = listState)
    val scope = rememberCoroutineScope()
    val centerIndex by remember {
        derivedStateOf {
            val layoutInfo = listState.layoutInfo
            val viewportCenter = (layoutInfo.viewportStartOffset + layoutInfo.viewportEndOffset) / 2
            layoutInfo.visibleItemsInfo
                .minByOrNull { info -> kotlin.math.abs((info.offset + info.size / 2) - viewportCenter) }
                ?.index
                ?: listState.firstVisibleItemIndex
        }
    }

    LaunchedEffect(listState) {
        snapshotFlow { centerIndex }
            .distinctUntilChanged()
            .collect { index -> onValueChange(index.coerceIn(0, count - 1)) }
    }

    LaunchedEffect(syncToken) {
        if (syncToken > 0) {
            listState.animateScrollToItem(selectedValue.coerceIn(0, count - 1))
        }
    }

    LazyColumn(
        state = listState,
        flingBehavior = flingBehavior,
        contentPadding = PaddingValues(vertical = WHEEL_ITEM_HEIGHT),
        modifier = modifier.height(WHEEL_ITEM_HEIGHT * 3),
    ) {
        items(count) { value ->
            val isCenter = value == centerIndex
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(WHEEL_ITEM_HEIGHT)
                    .clickable {
                        scope.launch { listState.animateScrollToItem(value) }
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "%02d".format(value),
                    style = if (isCenter) {
                        MaterialTheme.typography.titleLarge.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        )
                    } else {
                        MaterialTheme.typography.bodyLarge.copy(fontFeatureSettings = "tnum")
                    },
                    color = if (isCenter) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                    },
                )
            }
        }
    }
}

@Composable
private fun QuickDatePill(label: String, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
        )
    }
}

@Composable
private fun SheetDragHandle() {
    Box(
        modifier = Modifier
            .padding(top = 12.dp, bottom = 8.dp)
            .size(width = 36.dp, height = 4.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.outline),
    )
}

/** 供测试或非 Compose 路径：把本地日期与时分合成毫秒。 */
fun combineLocalDateTimeMillis(
    date: LocalDate,
    hour: Int,
    minute: Int,
    zoneId: ZoneId = ZoneId.systemDefault(),
): Long = date.atTime(LocalTime.of(hour, minute)).atZone(zoneId).toInstant().toEpochMilli()
