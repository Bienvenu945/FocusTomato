/**
 * Écran Tâches : recherche, filtre par catégorie, groupement intelligent,
 * sous-tâches avec progression, récurrence, tags suggérés et lancement direct du focus.
 */
package com.example.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Close
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material3.Button
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.db.SubTaskEntity
import com.example.data.db.TagEntity
import com.example.data.db.TaskCategory
import com.example.data.db.TaskEntity
import com.example.data.db.TaskPriority
import com.example.data.db.TaskRecurrence
import com.example.data.db.TaskWithSubTasks
import com.example.ui.components.CupertinoCheckCircle
import com.example.ui.components.CupertinoChip
import com.example.ui.components.CupertinoSegmentedControl
import com.example.ui.components.CupertinoStepper
import com.example.ui.components.CupertinoTextField
import kotlinx.coroutines.flow.SharedFlow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

@Composable
fun TasksScreen(
    groupedTasks: GroupedTasksUiState,
    searchQuery: String,
    selectedCategory: TaskCategory?,
    availableTags: List<TagEntity>,
    pinLimitAlert: SharedFlow<Unit>,
    onSearchQueryChange: (String) -> Unit,
    onSelectCategory: (TaskCategory?) -> Unit,
    onSaveTask: (Long, String, TaskCategory, TaskPriority, String, Int, Long?, TaskRecurrence, List<String>) -> Unit,
    onTogglePin: (TaskEntity) -> Unit,
    onToggleCompleted: (TaskWithSubTasks) -> Unit,
    onToggleSubTask: (SubTaskEntity) -> Unit,
    onDeleteTask: (TaskEntity) -> Unit,
    onStartFocusOnTask: (TaskEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    var editingTarget by remember { mutableStateOf<TaskWithSubTasks?>(null) }
    var showEditor by remember { mutableStateOf(false) }

    LaunchedEffect(pinLimitAlert) {
        pinLimitAlert.collect {
            snackbarHostState.showSnackbar(context.getString(R.string.task_pin_limit_msg))
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .fillMaxSize()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, top = 14.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = stringResource(R.string.tasks_title),
                        style = MaterialTheme.typography.headlineMedium
                    )
                    Surface(
                        shape = CircleShape,
                        color = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .size(40.dp)
                            .minimumInteractiveComponentSize()
                            .clickable {
                                editingTarget = null
                                showEditor = true
                            }
                            .testTag("add_task_fab")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Outlined.Add,
                                contentDescription = stringResource(R.string.tasks_add),
                                modifier = Modifier.size(22.dp)
                            )
                        }
                    }
                }

                if (groupedTasks.hasAnyTasksInDb || searchQuery.isNotEmpty() || selectedCategory != null) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                    ) {
                        CupertinoTextField(
                            value = searchQuery,
                            onValueChange = onSearchQueryChange,
                            placeholder = stringResource(R.string.tasks_search_hint),
                            leadingIcon = Icons.Outlined.Search,
                            trailingContent = if (searchQuery.isNotEmpty()) {
                                {
                                    Icon(
                                        imageVector = Icons.Outlined.Close,
                                        contentDescription = stringResource(R.string.task_cancel),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clickable { onSearchQueryChange("") }
                                    )
                                }
                            } else {
                                null
                            }
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState())
                        ) {
                            CupertinoChip(
                                label = stringResource(R.string.tasks_filter_all),
                                selected = selectedCategory == null,
                                onClick = { onSelectCategory(null) }
                            )
                            TaskCategory.entries.forEach { cat ->
                                CupertinoChip(
                                    label = categoryLabel(cat),
                                    selected = selectedCategory == cat,
                                    onClick = {
                                        onSelectCategory(if (selectedCategory == cat) null else cat)
                                    }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }

                if (groupedTasks.isCompletelyEmpty) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Outlined.TaskAlt,
                                contentDescription = null,
                                modifier = Modifier.size(48.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                text = stringResource(
                                    if (groupedTasks.hasAnyTasksInDb) R.string.tasks_filter_empty else R.string.tasks_empty
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(
                            start = 20.dp,
                            end = 20.dp,
                            bottom = 96.dp
                        ),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        taskGroupSection(
                            headerRes = R.string.task_section_pinned,
                            items = groupedTasks.pinned,
                            onTogglePin = onTogglePin,
                            onToggleCompleted = onToggleCompleted,
                            onToggleSubTask = onToggleSubTask,
                            onEdit = {
                                editingTarget = it
                                showEditor = true
                            },
                            onStartFocus = onStartFocusOnTask
                        )
                        taskGroupSection(
                            headerRes = R.string.task_section_overdue,
                            items = groupedTasks.overdue,
                            onTogglePin = onTogglePin,
                            onToggleCompleted = onToggleCompleted,
                            onToggleSubTask = onToggleSubTask,
                            onEdit = {
                                editingTarget = it
                                showEditor = true
                            },
                            onStartFocus = onStartFocusOnTask
                        )
                        taskGroupSection(
                            headerRes = R.string.task_section_today,
                            items = groupedTasks.today,
                            onTogglePin = onTogglePin,
                            onToggleCompleted = onToggleCompleted,
                            onToggleSubTask = onToggleSubTask,
                            onEdit = {
                                editingTarget = it
                                showEditor = true
                            },
                            onStartFocus = onStartFocusOnTask
                        )
                        taskGroupSection(
                            headerRes = R.string.task_section_upcoming,
                            items = groupedTasks.upcoming,
                            onTogglePin = onTogglePin,
                            onToggleCompleted = onToggleCompleted,
                            onToggleSubTask = onToggleSubTask,
                            onEdit = {
                                editingTarget = it
                                showEditor = true
                            },
                            onStartFocus = onStartFocusOnTask
                        )
                        taskGroupSection(
                            headerRes = R.string.task_section_no_date,
                            items = groupedTasks.noDate,
                            onTogglePin = onTogglePin,
                            onToggleCompleted = onToggleCompleted,
                            onToggleSubTask = onToggleSubTask,
                            onEdit = {
                                editingTarget = it
                                showEditor = true
                            },
                            onStartFocus = onStartFocusOnTask
                        )
                        taskGroupSection(
                            headerRes = R.string.task_section_completed,
                            items = groupedTasks.completed,
                            onTogglePin = onTogglePin,
                            onToggleCompleted = onToggleCompleted,
                            onToggleSubTask = onToggleSubTask,
                            onEdit = {
                                editingTarget = it
                                showEditor = true
                            },
                            onStartFocus = onStartFocusOnTask
                        )
                    }
                }
            }
        }
    }

    if (showEditor) {
        TaskEditorSheet(
            initial = editingTarget,
            availableTags = availableTags,
            onSave = { id, title, cat, prio, tags, est, due, rec, subs ->
                onSaveTask(id, title, cat, prio, tags, est, due, rec, subs)
                showEditor = false
            },
            onDelete = { task ->
                onDeleteTask(task)
                showEditor = false
            },
            onDismiss = { showEditor = false }
        )
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.taskGroupSection(
    headerRes: Int,
    items: List<TaskWithSubTasks>,
    onTogglePin: (TaskEntity) -> Unit,
    onToggleCompleted: (TaskWithSubTasks) -> Unit,
    onToggleSubTask: (SubTaskEntity) -> Unit,
    onEdit: (TaskWithSubTasks) -> Unit,
    onStartFocus: (TaskEntity) -> Unit
) {
    if (items.isEmpty()) return
    item(key = "header_$headerRes") {
        Text(
            text = "${stringResource(headerRes)} (${items.size})",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)
        )
    }
    items(items, key = { it.task.id }) { item ->
        TaskCard(
            item = item,
            onTogglePin = { onTogglePin(item.task) },
            onToggleCompleted = { onToggleCompleted(item) },
            onToggleSubTask = onToggleSubTask,
            onEdit = { onEdit(item) },
            onStartFocus = { onStartFocus(item.task) }
        )
    }
}

@Composable
private fun TaskCard(
    item: TaskWithSubTasks,
    onTogglePin: () -> Unit,
    onToggleCompleted: () -> Unit,
    onToggleSubTask: (SubTaskEntity) -> Unit,
    onEdit: () -> Unit,
    onStartFocus: () -> Unit
) {
    val task = item.task
    val dateFormatter = remember { DateTimeFormatter.ofPattern("dd/MM") }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("task_item_card_${task.id}")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                CupertinoCheckCircle(
                    checked = task.isCompleted,
                    onToggle = onToggleCompleted
                )

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clickable(onClick = onEdit)
                ) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.titleMedium,
                        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else null,
                        color = if (task.isCompleted) {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = categoryLabel(task.category),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = "• ${task.completedPomodoros}/${task.estimatedPomodoros}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (item.subTasks.isNotEmpty()) {
                            val doneSubs = item.subTasks.count { it.isCompleted }
                            Text(
                                text = "• $doneSubs/${item.subTasks.size} étapes",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (task.dueDateEpochDay != null) {
                            val d = LocalDate.ofEpochDay(task.dueDateEpochDay).format(dateFormatter)
                            Text(
                                text = "• $d",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (task.recurrence != TaskRecurrence.NONE) {
                            Icon(
                                imageVector = Icons.Outlined.Repeat,
                                contentDescription = null,
                                modifier = Modifier.size(14.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    if (task.tagsCsv.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = task.tagsCsv.split(",").joinToString(" ") { "#${it.trim()}" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (!task.isCompleted) {
                    IconButton(
                        onClick = onTogglePin,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = if (task.isPinned) Icons.Rounded.PushPin else Icons.Outlined.PushPin,
                            contentDescription = stringResource(R.string.task_section_pinned),
                            tint = if (task.isPinned) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            }
                        )
                    }

                    IconButton(
                        onClick = onStartFocus,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("task_focus_button_${task.id}")
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.PlayCircleOutline,
                            contentDescription = stringResource(R.string.task_start_focus),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                } else {
                    IconButton(
                        onClick = onEdit,
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Edit,
                            contentDescription = stringResource(R.string.tasks_edit),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            if (item.subTasks.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                item.subTasks.sortedBy { it.sortOrder }.forEach { sub ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 36.dp)
                            .clickable { onToggleSubTask(sub) }
                    ) {
                        CupertinoCheckCircle(
                            checked = sub.isCompleted,
                            onToggle = { onToggleSubTask(sub) }
                        )
                        Text(
                            text = sub.title,
                            style = MaterialTheme.typography.bodyMedium,
                            textDecoration = if (sub.isCompleted) TextDecoration.LineThrough else null,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun TaskEditorSheet(
    initial: TaskWithSubTasks?,
    availableTags: List<TagEntity>,
    onSave: (Long, String, TaskCategory, TaskPriority, String, Int, Long?, TaskRecurrence, List<String>) -> Unit,
    onDelete: (TaskEntity) -> Unit,
    onDismiss: () -> Unit
) {
    val existing = initial?.task
    var title by remember(existing?.id) { mutableStateOf(existing?.title ?: "") }
    var category by remember(existing?.id) { mutableStateOf(existing?.category ?: TaskCategory.WORK) }
    var priority by remember(existing?.id) { mutableStateOf(existing?.priority ?: TaskPriority.MEDIUM) }
    var tagsCsv by remember(existing?.id) { mutableStateOf(existing?.tagsCsv ?: "") }
    var estimate by remember(existing?.id) { mutableIntStateOf(existing?.estimatedPomodoros ?: 1) }
    var dueDateEpochDay by remember(existing?.id) { mutableStateOf(existing?.dueDateEpochDay) }
    var recurrence by remember(existing?.id) { mutableStateOf(existing?.recurrence ?: TaskRecurrence.NONE) }
    val subTasks = remember(existing?.id) {
        mutableStateListOf<String>().apply {
            initial?.subTasks?.sortedBy { it.sortOrder }?.forEach { add(it.title) }
        }
    }
    var newSubTaskText by remember { mutableStateOf("") }
    var showDatePicker by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Text(
                text = stringResource(if (existing == null) R.string.tasks_add else R.string.tasks_edit),
                style = MaterialTheme.typography.titleLarge
            )
            Spacer(modifier = Modifier.height(14.dp))

            CupertinoTextField(
                value = title,
                onValueChange = { title = it },
                placeholder = stringResource(R.string.task_title_label),
                singleLine = true,
                modifier = Modifier.testTag("task_title_input")
            )

            Spacer(modifier = Modifier.height(14.dp))
            Text(stringResource(R.string.task_category_label), style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(8.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                TaskCategory.entries.forEach { cat ->
                    CupertinoChip(
                        label = categoryLabel(cat),
                        selected = category == cat,
                        onClick = { category = cat }
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(stringResource(R.string.task_priority_label), style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(8.dp))
            CupertinoSegmentedControl(
                options = TaskPriority.entries.map { priorityLabel(it) },
                selectedIndex = TaskPriority.entries.indexOf(priority),
                onSelect = { priority = TaskPriority.entries[it] },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(14.dp))
            CupertinoTextField(
                value = tagsCsv,
                onValueChange = { tagsCsv = it },
                placeholder = stringResource(R.string.task_tags_label),
                singleLine = true
            )
            if (availableTags.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val currentTags = tagsCsv.split(",").map { it.trim().lowercase() }.filter { it.isNotEmpty() }.toSet()
                    availableTags.take(8).forEach { tagEntity ->
                        val isUsed = currentTags.contains(tagEntity.name.lowercase())
                        CupertinoChip(
                            label = "#${tagEntity.name}",
                            selected = isUsed,
                            onClick = {
                                val nextList = if (isUsed) {
                                    currentTags - tagEntity.name.lowercase()
                                } else {
                                    currentTags + tagEntity.name.lowercase()
                                }
                                tagsCsv = nextList.joinToString(", ")
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(stringResource(R.string.task_estimate_label), style = MaterialTheme.typography.labelLarge)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "$estimate",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(end = 12.dp)
                    )
                    CupertinoStepper(
                        onDecrement = { if (estimate > 1) estimate-- },
                        onIncrement = { if (estimate < 20) estimate++ },
                        decrementEnabled = estimate > 1,
                        incrementEnabled = estimate < 20
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(stringResource(R.string.task_due_date_label), style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(8.dp))
            val todayEpoch = LocalDate.now().toEpochDay()
            val tomorrowEpoch = LocalDate.now().plusDays(1).toEpochDay()
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CupertinoChip(
                    label = stringResource(R.string.task_due_none),
                    selected = dueDateEpochDay == null,
                    onClick = { dueDateEpochDay = null }
                )
                CupertinoChip(
                    label = stringResource(R.string.task_due_today),
                    selected = dueDateEpochDay == todayEpoch,
                    onClick = { dueDateEpochDay = todayEpoch }
                )
                CupertinoChip(
                    label = stringResource(R.string.task_due_tomorrow),
                    selected = dueDateEpochDay == tomorrowEpoch,
                    onClick = { dueDateEpochDay = tomorrowEpoch }
                )
                val customLabel = dueDateEpochDay
                    ?.takeIf { it != todayEpoch && it != tomorrowEpoch }
                    ?.let { LocalDate.ofEpochDay(it).format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) }
                    ?: stringResource(R.string.task_due_pick)
                CupertinoChip(
                    label = customLabel,
                    selected = dueDateEpochDay != null && dueDateEpochDay != todayEpoch && dueDateEpochDay != tomorrowEpoch,
                    onClick = { showDatePicker = true }
                )
            }

            Spacer(modifier = Modifier.height(14.dp))
            Text(stringResource(R.string.task_recurrence_label), style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(8.dp))
            CupertinoSegmentedControl(
                options = TaskRecurrence.entries.map { recurrenceLabel(it) },
                selectedIndex = TaskRecurrence.entries.indexOf(recurrence),
                onSelect = { recurrence = TaskRecurrence.entries[it] },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(14.dp))
            Text(stringResource(R.string.task_subtasks_label), style = MaterialTheme.typography.labelLarge)
            Spacer(modifier = Modifier.height(6.dp))
            subTasks.forEachIndexed { index, subTitle ->
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "• $subTitle",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { subTasks.removeAt(index) }) {
                        Icon(
                            imageVector = Icons.Outlined.Close,
                            contentDescription = stringResource(R.string.task_delete),
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth()
            ) {
                CupertinoTextField(
                    value = newSubTaskText,
                    onValueChange = { newSubTaskText = it },
                    placeholder = stringResource(R.string.task_subtask_add_hint),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(
                    onClick = {
                        if (newSubTaskText.isNotBlank()) {
                            subTasks.add(newSubTaskText.trim())
                            newSubTaskText = ""
                        }
                    },
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(Icons.Outlined.Add, contentDescription = stringResource(R.string.task_subtask_add_hint))
                }
            }

            Spacer(modifier = Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (existing != null) {
                    TextButton(onClick = { onDelete(existing) }) {
                        Icon(Icons.Outlined.DeleteOutline, contentDescription = null)
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.task_delete))
                    }
                } else {
                    Spacer(modifier = Modifier.width(1.dp))
                }
                Row {
                    OutlinedButton(
                        onClick = onDismiss,
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(stringResource(R.string.task_cancel))
                    }
                    Spacer(modifier = Modifier.width(10.dp))
                    Button(
                        onClick = {
                            onSave(
                                existing?.id ?: 0L,
                                title,
                                category,
                                priority,
                                tagsCsv,
                                estimate,
                                dueDateEpochDay,
                                recurrence,
                                subTasks.toList()
                            )
                        },
                        enabled = title.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("task_save_button")
                    ) {
                        Text(stringResource(R.string.action_save))
                    }
                }
            }
            Spacer(modifier = Modifier.height(20.dp))
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = (dueDateEpochDay ?: LocalDate.now().toEpochDay()) * 86_400_000L
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            dueDateEpochDay = Instant.ofEpochMilli(millis)
                                .atZone(ZoneOffset.UTC)
                                .toLocalDate()
                                .toEpochDay()
                        }
                        showDatePicker = false
                    }
                ) { Text(stringResource(R.string.action_save)) }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text(stringResource(R.string.task_cancel))
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun categoryLabel(category: TaskCategory): String = when (category) {
    TaskCategory.WORK -> stringResource(R.string.category_work)
    TaskCategory.STUDY -> stringResource(R.string.category_study)
    TaskCategory.LIFE -> stringResource(R.string.category_life)
    TaskCategory.SPORT -> stringResource(R.string.category_sport)
    TaskCategory.LEISURE -> stringResource(R.string.category_leisure)
}

@Composable
private fun priorityLabel(priority: TaskPriority): String = when (priority) {
    TaskPriority.LOW -> stringResource(R.string.priority_low)
    TaskPriority.MEDIUM -> stringResource(R.string.priority_medium)
    TaskPriority.HIGH -> stringResource(R.string.priority_high)
}

@Composable
private fun recurrenceLabel(recurrence: TaskRecurrence): String = when (recurrence) {
    TaskRecurrence.NONE -> stringResource(R.string.recurrence_none)
    TaskRecurrence.DAILY -> stringResource(R.string.recurrence_daily)
    TaskRecurrence.WEEKLY -> stringResource(R.string.recurrence_weekly)
    TaskRecurrence.MONTHLY -> stringResource(R.string.recurrence_monthly)
}
