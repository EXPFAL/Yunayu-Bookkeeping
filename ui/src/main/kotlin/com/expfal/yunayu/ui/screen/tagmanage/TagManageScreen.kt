package com.expfal.yunayu.ui.screen.tagmanage

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.expfal.yunayu.domain.model.IncomeTags
import com.expfal.yunayu.domain.model.Tag
import com.expfal.yunayu.domain.model.TagDeleteImpact
import com.expfal.yunayu.ui.component.CategoryBadge
import com.expfal.yunayu.ui.util.moveItem
import com.expfal.yunayu.ui.util.reorderTargetIndex

/** 标签行固定高度，拖拽换算目标索引与 [Modifier.height] 使用同一常量，保证行高口径一致。 */
private val rowHeight = 56.dp

/** 扁平列表项：根分区头、空分组占位或子标签行，供单个 [LazyColumn] 使用。 */
private sealed interface TagListItem {
    val key: Any
    val contentType: String

    data object Hint : TagListItem {
        override val key: Any get() = "hint"
        override val contentType: String get() = "hint"
    }

    data class Header(
        val root: Tag,
        val childCount: Int,
    ) : TagListItem {
        override val key: Any get() = "header-${root.id}"
        override val contentType: String get() = "header"
    }

    data class EmptyGroup(val rootId: Long) : TagListItem {
        override val key: Any get() = "empty-$rootId"
        override val contentType: String get() = "empty"
    }

    data class Child(
        val tag: Tag,
        val parentId: Long,
        val index: Int,
        val isFirst: Boolean,
        val isLast: Boolean,
        val isIncome: Boolean,
    ) : TagListItem {
        override val key: Any get() = tag.id
        override val contentType: String get() = "child"
    }
}

private fun flattenTagItems(
    roots: List<Tag>,
    childrenByRoot: Map<Long, List<Tag>>,
    draggingParentId: Long?,
    draggingList: List<Tag>,
): List<TagListItem> = buildList {
    add(TagListItem.Hint)
    roots.forEach { root ->
        val children = if (draggingParentId == root.id) {
            draggingList
        } else {
            childrenByRoot[root.id].orEmpty()
        }
        val isIncome = root.name == IncomeTags.INCOME_ROOT_NAME
        add(TagListItem.Header(root = root, childCount = children.size))
        if (children.isEmpty()) {
            add(TagListItem.EmptyGroup(root.id))
        } else {
            children.forEachIndexed { index, tag ->
                add(
                    TagListItem.Child(
                        tag = tag,
                        parentId = root.id,
                        index = index,
                        isFirst = index == 0,
                        isLast = index == children.lastIndex,
                        isIncome = isIncome,
                    ),
                )
            }
        }
    }
}

/**
 * 「标签管理」全屏：根标签只读分组头，子标签以圆角白卡呈现，支持增/改/删与同分区手柄拖拽排序。
 *
 * 内容保持单个 [LazyColumn] 平铺结构与固定 [rowHeight]，拖拽基于全局 Y 坐标（`localToRoot`）
 * 换算目标槽位，并配合触感反馈与行内浮起位移，避免交换行时局部坐标跳变。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TagManageScreen(
    onBack: () -> Unit,
    viewModel: TagManageViewModel = viewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val itemHeightPx = with(LocalDensity.current) { rowHeight.roundToPx() }
    val latestChildren = rememberUpdatedState(uiState.childrenByRoot)
    val latestReorder = rememberUpdatedState(viewModel::onReorder)
    val dragState = remember(itemHeightPx) {
        TagDragState(
            itemHeightPx = itemHeightPx,
            currentChildren = { latestChildren.value },
            onReorder = { parentId, tags -> latestReorder.value(parentId, tags) },
        )
    }

    var addRoot by remember { mutableStateOf<Tag?>(null) }
    var addSubmitted by remember { mutableStateOf(false) }

    val handleBack = remember(viewModel, onBack) {
        {
            viewModel.cancelDelete()
            viewModel.dismissRename()
            viewModel.clearError()
            onBack()
        }
    }
    BackHandler(onBack = handleBack)

    val latestErrorMessage = rememberUpdatedState(uiState.errorMessage)
    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                TagManageEvent.Deleted -> snackbarHostState.showSnackbar("已删除")
                TagManageEvent.Failed -> snackbarHostState.showSnackbar(
                    latestErrorMessage.value ?: "操作失败，请重试",
                )
            }
        }
    }

    LaunchedEffect(uiState.busy, uiState.errorMessage) {
        if (addSubmitted && !uiState.busy) {
            if (uiState.errorMessage == null) addRoot = null
            addSubmitted = false
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                ),
                title = { Text("标签管理", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = handleBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
    ) { innerPadding ->
        if (uiState.loading) {
            Box(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                contentAlignment = Alignment.Center,
            ) {
                Text("加载中…", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            val listItems = remember(
                uiState.roots,
                uiState.childrenByRoot,
                dragState.parentId,
                dragState.list,
            ) {
                flattenTagItems(
                    uiState.roots,
                    uiState.childrenByRoot,
                    dragState.parentId,
                    dragState.list,
                )
            }
            val draggingItemId = dragState.itemId
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(innerPadding),
                userScrollEnabled = draggingItemId == null,
                contentPadding = PaddingValues(bottom = 24.dp),
            ) {
                items(
                    listItems,
                    key = { it.key },
                    contentType = { it.contentType },
                ) { item ->
                    when (item) {
                        TagListItem.Hint -> Text(
                            text = "按住左侧手柄上下拖拽，调整同组顺序",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 4.dp, bottom = 2.dp),
                        )
                        is TagListItem.Header -> RootHeader(
                            root = item.root,
                            childCount = item.childCount,
                            onAdd = {
                                addRoot = item.root
                                addSubmitted = false
                                viewModel.clearError()
                            },
                        )
                        is TagListItem.EmptyGroup -> Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                        ) {
                            Text(
                                text = "暂无子标签，点右上角「添加」",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                            )
                        }
                        is TagListItem.Child -> TagRow(
                            tagId = item.tag.id,
                            name = item.tag.name,
                            parentId = item.parentId,
                            index = item.index,
                            isFirst = item.isFirst,
                            isLast = item.isLast,
                            isIncome = item.isIncome,
                            isDragging = draggingItemId == item.tag.id,
                            dragState = dragState,
                            onRename = { viewModel.requestRename(item.tag) },
                            onDelete = { viewModel.requestDelete(item.tag) },
                        )
                    }
                }
            }
        }
    }

    addRoot?.let { root ->
        AddTagDialog(
            root = root,
            errorMessage = uiState.errorMessage,
            onConfirm = { name ->
                addSubmitted = true
                viewModel.addSubTag(root.id, name)
            },
            onDismiss = {
                addRoot = null
                viewModel.clearError()
            },
        )
    }

    uiState.renamingTag?.let { tag ->
        RenameDialog(
            tag = tag,
            errorMessage = uiState.errorMessage,
            onConfirm = { name -> viewModel.rename(tag.id, name) },
            onDismiss = { viewModel.dismissRename() },
        )
    }

    uiState.pendingDelete?.let { (tag, impact) ->
        DeleteConfirmDialog(
            tag = tag,
            impact = impact,
            onConfirm = { viewModel.confirmDelete() },
            onDismiss = { viewModel.cancelDelete() },
        )
    }
}

/** 根标签分区头：根名 + 数量胶囊 + 添加子标签胶囊入口。 */
@Composable
private fun RootHeader(
    root: Tag,
    childCount: Int,
    onAdd: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 24.dp, end = 20.dp, top = 14.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = root.name,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.width(8.dp))
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Text(
                text = "$childCount 项",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
        Spacer(Modifier.weight(1f))
        Surface(
            onClick = onAdd,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(14.dp),
                )
                Text(
                    text = "添加",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}

/** 子标签行：固定 [rowHeight]，按首尾行拼接成分组圆角白卡，拖拽手柄 + 线性徽章 + 名称 + 改名/删除。 */
@Composable
private fun TagRow(
    tagId: Long,
    name: String,
    parentId: Long,
    index: Int,
    isFirst: Boolean,
    isLast: Boolean,
    isIncome: Boolean,
    isDragging: Boolean,
    dragState: TagDragState,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val latestIndex = rememberUpdatedState(index)
    val latestRename = rememberUpdatedState(onRename)
    val latestDelete = rememberUpdatedState(onDelete)
    val onDragStart = remember(tagId, parentId, dragState) {
        {
                startRootY: Float ->
            dragState.start(
                parentId = parentId,
                itemId = tagId,
                index = latestIndex.value,
                children = dragState.childrenOf(parentId),
                startRootY = startRootY,
            )
        }
    }
    val onDragToRootY = remember(tagId, dragState) {
        {
                rootY: Float ->
            dragState.onDragToRootY(rootY, tagId)
        }
    }
    val onDragEnd = remember(dragState) { dragState::end }
    val onDragCancel = remember(dragState) { dragState::cancel }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(rowHeight)
            .zIndex(if (isDragging) 1f else 0f)
            .padding(horizontal = 20.dp)
            .graphicsLayer {
                translationY = dragState.visualTranslationY(tagId)
                scaleX = if (isDragging) 1.015f else 1f
                scaleY = if (isDragging) 1.015f else 1f
            },
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.surface,
            border = if (isDragging) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else null,
            shadowElevation = if (isDragging) 6.dp else 0.dp,
            shape = if (isDragging) {
                RoundedCornerShape(18.dp)
            } else {
                RoundedCornerShape(
                    topStart = if (isFirst) 18.dp else 0.dp,
                    topEnd = if (isFirst) 18.dp else 0.dp,
                    bottomStart = if (isLast) 18.dp else 0.dp,
                    bottomEnd = if (isLast) 18.dp else 0.dp,
                )
            },
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                if (!isFirst && !isDragging) {
                    HorizontalDivider(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(horizontal = 14.dp),
                        color = MaterialTheme.colorScheme.outlineVariant,
                    )
                }
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DragHandle(tagId, onDragStart, onDragToRootY, onDragEnd, onDragCancel)
                    Spacer(Modifier.width(4.dp))
                    CategoryBadge(tagName = name, isIncome = isIncome, size = 32.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        text = name,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                    )
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "改名",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier
                            .size(38.dp)
                            .clickable(onClick = { latestRename.value() })
                            .padding(9.dp),
                    )
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "删除",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier
                            .size(38.dp)
                            .clickable(onClick = { latestDelete.value() })
                            .padding(9.dp),
                    )
                }
            }
        }
    }
}

/** 专属拖拽手柄：按住即纵向拖拽，使用全局 Y 坐标（localToRoot）避免交换行时局部坐标跳变。 */
@Composable
private fun DragHandle(
    tagId: Long,
    onDragStart: (Float) -> Unit,
    onDragToRootY: (Float) -> Boolean,
    onDragEnd: () -> Unit,
    onDragCancel: () -> Unit,
) {
    val currentOnDragStart by rememberUpdatedState(onDragStart)
    val currentOnDragToRootY by rememberUpdatedState(onDragToRootY)
    val currentOnDragEnd by rememberUpdatedState(onDragEnd)
    val currentOnDragCancel by rememberUpdatedState(onDragCancel)
    val haptic = LocalHapticFeedback.current
    var handleCoords by remember { mutableStateOf<LayoutCoordinates?>(null) }

    Box(
        modifier = Modifier
            .width(44.dp)
            .fillMaxHeight()
            .onGloballyPositioned { handleCoords = it }
            .pointerInput(tagId) {
                detectVerticalDragGestures(
                    onDragStart = { startOffset ->
                        val rootY = handleCoords?.localToRoot(startOffset)?.y ?: 0f
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        currentOnDragStart(rootY)
                    },
                    onVerticalDrag = { change, _ ->
                        change.consume()
                        val rootY = handleCoords?.localToRoot(change.position)?.y
                        if (rootY != null && currentOnDragToRootY(rootY)) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    },
                    onDragEnd = { currentOnDragEnd() },
                    onDragCancel = { currentOnDragCancel() },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Default.Menu,
            contentDescription = "拖拽排序",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp),
        )
    }
}

/** 添加子标签弹窗：输入 + 错误文案，空名禁用确认。 */
@Composable
private fun AddTagDialog(
    root: Tag,
    errorMessage: String?,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
        title = { Text("在「${root.name}」下添加子标签", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("标签名") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (errorMessage != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(errorMessage, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) { Text("添加") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/** 改名弹窗：预填当前名，空名禁用确认，失败透出错误文案。 */
@Composable
private fun RenameDialog(
    tag: Tag,
    errorMessage: String?,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by remember { mutableStateOf(tag.name) }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
        title = { Text("重命名标签", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("标签名") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant,
                        focusedBorderColor = MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
                if (errorMessage != null) {
                    Spacer(Modifier.height(8.dp))
                    Text(errorMessage, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }, enabled = name.isNotBlank()) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

/** 删除二次确认弹窗：展示子树规模与受影响交易数，删除用错误色突出。 */
@Composable
private fun DeleteConfirmDialog(
    tag: Tag,
    impact: TagDeleteImpact,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val childrenCount = (impact.subtreeNodeCount - 1).coerceAtLeast(0)
    val childNames = impact.subtreeNames.drop(1)
    val nameSnippet = when {
        childNames.isEmpty() -> ""
        childNames.size > 3 -> "（${childNames.take(3).joinToString("、")} 等）"
        else -> "（${childNames.joinToString("、")}）"
    }
    val message = buildString {
        if (childrenCount > 0) {
            append("删除「${tag.name}」会同时删除 $childrenCount 个子标签")
            append(nameSnippet)
            append("，")
        }
        append("${impact.affectedTransactionCount} 笔记账将变为未分类，确定吗？")
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        shape = MaterialTheme.shapes.large,
        title = { Text("删除标签", fontWeight = FontWeight.Bold) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text("删除", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("再想想") } },
    )
}

/**
 * 拖拽会话：基于全局手指 Y 坐标相对起点的偏移换算目标索引，
 * 并通过 [visualTranslationY] 让被拖拽行平滑跟手，抵消列表交换行时的位移。
 */
private class TagDragState(
    private val itemHeightPx: Int,
    private val currentChildren: () -> Map<Long, List<Tag>>,
    private val onReorder: (Long, List<Tag>) -> Unit,
) {
    var parentId by mutableStateOf<Long?>(null)
        private set
    var itemId by mutableStateOf<Long?>(null)
        private set
    var list by mutableStateOf<List<Tag>>(emptyList())
        private set
    var dragDeltaY by mutableStateOf(0f)
        private set
    private var startIndex = 0
    private var startRootY = 0f

    fun childrenOf(parentId: Long): List<Tag> {
        if (this.parentId == parentId && list.isNotEmpty()) return list
        return currentChildren()[parentId].orEmpty()
    }

    fun start(
        parentId: Long,
        itemId: Long,
        index: Int,
        children: List<Tag>,
        startRootY: Float,
    ) {
        this.parentId = parentId
        this.itemId = itemId
        list = children
        startIndex = index
        this.startRootY = startRootY
        dragDeltaY = 0f
    }

    fun onDragToRootY(rootY: Float, itemId: Long): Boolean {
        dragDeltaY = rootY - startRootY
        val currentList = list
        if (currentList.isEmpty()) return false
        val delta = reorderTargetIndex(currentList.size, itemHeightPx, dragDeltaY)
        val target = (startIndex + delta).coerceIn(0, currentList.lastIndex)
        val current = currentList.indexOfFirst { it.id == itemId }
        if (current >= 0 && current != target) {
            list = moveItem(currentList, current, target)
            return true
        }
        return false
    }

    fun visualTranslationY(tagId: Long): Float {
        if (itemId != tagId) return 0f
        val current = list.indexOfFirst { it.id == tagId }.takeIf { it >= 0 } ?: startIndex
        return dragDeltaY - (current - startIndex) * itemHeightPx
    }

    fun end() {
        val pid = parentId
        val dragged = list
        if (pid != null && dragged != currentChildren()[pid].orEmpty()) {
            onReorder(pid, dragged)
        }
        clear()
    }

    fun cancel() = clear()

    private fun clear() {
        parentId = null
        itemId = null
        list = emptyList()
        startIndex = 0
        startRootY = 0f
        dragDeltaY = 0f
    }
}
