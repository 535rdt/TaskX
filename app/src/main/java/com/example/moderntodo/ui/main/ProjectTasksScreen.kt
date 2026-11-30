package com.example.moderntodo.ui.main

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Comment
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.moderntodo.data.local.ProjectNoteEntity
import com.example.moderntodo.data.local.TaskBookEntity
import com.example.moderntodo.data.local.TaskEntity
import com.example.moderntodo.util.PriorityLevel
import com.example.moderntodo.util.ProjectPreferences
import com.example.moderntodo.viewmodel.SortOrder
import com.example.moderntodo.viewmodel.TaskViewModel
import java.text.SimpleDateFormat
import java.util.*

sealed class ProjectFeedItem {
    abstract val key: String
    abstract val isCompleted: Boolean
    abstract val priorityLevel: PriorityLevel
    abstract val sortTimestamp: Long
    abstract val title: String

    data class Task(val task: TaskEntity) : ProjectFeedItem() {
        override val key: String = "task_${task.id ?: 0}"
        override val isCompleted: Boolean = task.isCompleted
        override val priorityLevel: PriorityLevel = PriorityLevel.fromTask(task)
        override val sortTimestamp: Long = (task.dueDate ?: 0L) + (task.dueTime ?: 0L)
        override val title: String = task.title
    }

    data class Note(val note: ProjectNoteEntity, val attachedTasks: List<TaskEntity>) : ProjectFeedItem() {
        override val key: String = "note_${note.id ?: 0}"
        override val isCompleted: Boolean = attachedTasks.isNotEmpty() && attachedTasks.all { it.isCompleted }
        override val priorityLevel: PriorityLevel = run {
            if (attachedTasks.isNotEmpty()) {
                val highestAttached = attachedTasks.minOfOrNull { PriorityLevel.fromTask(it).level } ?: 2
                PriorityLevel.fromLevel(highestAttached)
            } else {
                PriorityLevel.HIGH
            }
        }
        override val sortTimestamp: Long = note.updatedAt
        override val title: String = note.title
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ProjectTasksScreen(
    viewModel: TaskViewModel,
    projectTaskBooks: List<TaskBookEntity>,
    onEditTask: (TaskEntity) -> Unit,
    onAddNewTask: (targetProjectId: Int?) -> Unit,
    onAddNote: () -> Unit = {},
    onEditNote: (ProjectNoteEntity) -> Unit = {},
    onOpenTemplates: () -> Unit = {}
) {
    val context = LocalContext.current
    val projectTasks by viewModel.projectTasks.collectAsState()
    val allProjectTasks by viewModel.allProjectTasks.collectAsState()
    val projectNotes by viewModel.projectNotes.collectAsState()
    val allProjectNotes by viewModel.allProjectNotes.collectAsState()
    val selectedProjectId by viewModel.selectedProjectId.collectAsState()
    val searchQuery by viewModel.projectSearchQuery.collectAsState()
    val statusFilter by viewModel.projectStatusFilter.collectAsState()
    val priorityFilter by viewModel.projectPriorityFilter.collectAsState()
    val sortOrder by viewModel.projectSortOrder.collectAsState()

    // 3 Primary View Modes: "Feed", "Workflow", "Notes"
    var projectViewMode by remember { mutableStateOf("Feed") }
    // Quick Tag Filter: "All", "Urgent", "Due Soon", "Working", "Starred"
    var quickFilterTag by remember { mutableStateOf("All") }

    var showFilterSheet by remember { mutableStateOf(false) }
    var showCreateProjectDialog by remember { mutableStateOf(false) }

    // Multi-select project tasks deletion state
    val selectedProjectTaskIds = remember { mutableStateListOf<Int>() }
    val isProjectSelectionMode = selectedProjectTaskIds.isNotEmpty()
    var showProjectDeleteMultipleConfirm by remember { mutableStateOf(false) }

    BackHandler(enabled = isProjectSelectionMode) {
        selectedProjectTaskIds.clear()
    }

    LaunchedEffect(selectedProjectId) {
        selectedProjectTaskIds.clear()
    }

    // Active project metadata
    val selectedProject = remember(projectTaskBooks, selectedProjectId) {
        projectTaskBooks.find { it.id == selectedProjectId }
    }
    val primaryColor = MaterialTheme.colorScheme.primary
    val currentProjectColor = remember(selectedProjectId, primaryColor) {
        selectedProjectId?.let { ProjectPreferences.getColorHex(it) }?.let {
            parseProjectColor(it, primaryColor)
        } ?: primaryColor
    }
    val currentProjectIcon = remember(selectedProjectId) {
        selectedProjectId?.let { ProjectPreferences.getIconName(it) }?.let {
            getIconForName(it)
        } ?: Icons.Filled.Folder
    }
    val currentProjectDesc = remember(selectedProjectId) {
        selectedProjectId?.let { ProjectPreferences.getDescription(it) } ?: ""
    }
    val currentProjectDeadline = remember(selectedProjectId) {
        selectedProjectId?.let { ProjectPreferences.getDeadline(it) }
    }

    // Notes filtered for this project & query
    val filteredNotes = remember(projectNotes, allProjectNotes, selectedProjectId, searchQuery) {
        val base = if (selectedProjectId != null) {
            projectNotes.filter { it.projectId == selectedProjectId }
        } else {
            allProjectNotes
        }
        if (searchQuery.isNotBlank()) {
            base.filter {
                it.title.contains(searchQuery, ignoreCase = true) ||
                it.content.contains(searchQuery, ignoreCase = true)
            }
        } else {
            base
        }
    }

    // Target tasks for metric calculations
    val targetTasks = remember(allProjectTasks, selectedProjectId) {
        if (selectedProjectId != null) {
            allProjectTasks.filter { it.projectId == selectedProjectId || it.bookId == selectedProjectId }
        } else {
            allProjectTasks
        }
    }
    val pendingTasksCount = remember(targetTasks) {
        targetTasks.count { !it.isCompleted && (it.status == null || it.status == "Pending") }
    }
    val workingTasksCount = remember(targetTasks) {
        targetTasks.count { !it.isCompleted && (it.status == "Working" || it.status == "In Progress") }
    }
    val completedTasksCount = remember(targetTasks) {
        targetTasks.count { it.isCompleted || it.status == "Completed" || it.status == "Full Complete" }
    }
    val totalTasksCount = targetTasks.size
    val progressPercentage = if (totalTasksCount > 0) {
        completedTasksCount.toFloat() / totalTasksCount.toFloat()
    } else 0f
    val notesCount = filteredNotes.size

    // Tasks filtered by search & quick filter tags
    val displayedTasks = remember(
        projectTasks,
        searchQuery,
        quickFilterTag,
        statusFilter,
        priorityFilter
    ) {
        projectTasks.filter { task ->
            val matchesSearch = searchQuery.isBlank() ||
                task.title.contains(searchQuery, ignoreCase = true) ||
                task.description.contains(searchQuery, ignoreCase = true) ||
                task.assignee.contains(searchQuery, ignoreCase = true)

            val matchesQuickTag = when (quickFilterTag) {
                "Urgent" -> {
                    val p = PriorityLevel.fromTask(task)
                    p == PriorityLevel.URGENT || p == PriorityLevel.HIGH
                }
                "Due Soon" -> task.dueDate != null || task.dueTime != null
                "Working" -> task.status == "Working" || task.status == "In Progress"
                "Starred" -> task.isImportant
                else -> true
            }

            matchesSearch && matchesQuickTag
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Multi-select banner
        if (isProjectSelectionMode) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                tonalElevation = 2.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { selectedProjectTaskIds.clear() }) {
                            Icon(Icons.Filled.Close, contentDescription = "Close Selection")
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = "${selectedProjectTaskIds.size} Selected",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val allProjTasks = displayedTasks
                        val allSelected = allProjTasks.isNotEmpty() && allProjTasks.all { it.id in selectedProjectTaskIds }
                        IconButton(onClick = {
                            if (allSelected) {
                                selectedProjectTaskIds.clear()
                            } else {
                                selectedProjectTaskIds.clear()
                                selectedProjectTaskIds.addAll(allProjTasks.mapNotNull { it.id })
                            }
                        }) {
                            Icon(
                                imageVector = if (allSelected) Icons.Filled.Deselect else Icons.Filled.SelectAll,
                                contentDescription = if (allSelected) "Deselect All" else "Select All"
                            )
                        }
                        IconButton(onClick = { showProjectDeleteMultipleConfirm = true }) {
                            Icon(
                                imageVector = Icons.Filled.Delete,
                                contentDescription = "Delete Selected",
                                tint = Color(0xFFEF4444)
                            )
                        }
                    }
                }
            }
        }

        // -------------------------------------------------------------
        // 1. Projects Carousel & Quick Selector
        // -------------------------------------------------------------
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 1.dp,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(modifier = Modifier.padding(top = 8.dp, bottom = 4.dp)) {
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // "All Projects / Portfolio" Card
                    item {
                        val isAllSelected = selectedProjectId == null
                        val totalProjectTasks = allProjectTasks.size
                        val totalDone = allProjectTasks.count { it.isCompleted || it.status == "Completed" || it.status == "Full Complete" }
                        val overallPct = if (totalProjectTasks > 0) (totalDone * 100 / totalProjectTasks) else 0

                        Surface(
                            onClick = { viewModel.selectProjectFilter(null) },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isAllSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            border = if (isAllSelected) BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                            modifier = Modifier.height(68.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isAllSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Outlined.Dashboard,
                                            contentDescription = null,
                                            tint = if (isAllSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "All Projects",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (isAllSelected) FontWeight.Bold else FontWeight.SemiBold,
                                        color = if (isAllSelected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "$totalProjectTasks tasks • $overallPct% done",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (isAllSelected) MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f) else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Individual Project Cards
                    items(projectTaskBooks) { project ->
                        val projId = project.id ?: 0
                        val isSelected = selectedProjectId == projId
                        val projectTasksList = allProjectTasks.filter { (it.projectId == projId || it.bookId == projId) }
                        val projectTasksCount = projectTasksList.size
                        val doneCount = projectTasksList.count { it.isCompleted || it.status == "Completed" || it.status == "Full Complete" }
                        val pct = if (projectTasksCount > 0) (doneCount * 100 / projectTasksCount) else 0

                        val projectColorHex = ProjectPreferences.getColorHex(projId)
                        val projectColor = parseProjectColor(projectColorHex, MaterialTheme.colorScheme.primary)
                        val projectIcon = getIconForName(ProjectPreferences.getIconName(projId))

                        Surface(
                            onClick = {
                                viewModel.selectProjectFilter(if (isSelected) null else projId)
                            },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) projectColor.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.35f),
                            border = if (isSelected) BorderStroke(1.5.dp, projectColor) else BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)),
                            modifier = Modifier.height(68.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = projectColor.copy(alpha = 0.2f),
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = projectIcon,
                                            contentDescription = null,
                                            tint = projectColor,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = project.name,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                        color = if (isSelected) projectColor else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "$projectTasksCount tasks • $pct%",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // "+ New Project" Card
                    item {
                        Surface(
                            onClick = { showCreateProjectDialog = true },
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.height(68.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.size(38.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = Icons.Filled.Add,
                                            contentDescription = "New Project",
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "New Project",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                // -------------------------------------------------------------
                // 2. Project Hero Dashboard Card
                // -------------------------------------------------------------
                ProjectHeroDashboard(
                    selectedProjectId = selectedProjectId,
                    projectName = selectedProject?.name ?: "Project Portfolio",
                    projectColor = currentProjectColor,
                    projectIcon = currentProjectIcon,
                    description = currentProjectDesc,
                    deadline = currentProjectDeadline,
                    totalTasks = totalTasksCount,
                    pendingTasks = pendingTasksCount,
                    workingTasks = workingTasksCount,
                    completedTasks = completedTasksCount,
                    notesCount = notesCount,
                    progressPercentage = progressPercentage,
                    onAddTask = { onAddNewTask(selectedProjectId) },
                    onAddNote = onAddNote,
                    onOpenTemplates = onOpenTemplates
                )

                // -------------------------------------------------------------
                // 3. Segmented Workflow View Switcher (Feed / Workflow / Notes)
                // -------------------------------------------------------------
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Segment Tabs
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                        modifier = Modifier.weight(1f)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(3.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            listOf(
                                Triple("Feed", Icons.Outlined.Dashboard, "Feed (${displayedTasks.size + filteredNotes.size})"),
                                Triple("Workflow", Icons.Outlined.ViewKanban, "Workflow ($totalTasksCount)"),
                                Triple("Notes", Icons.Outlined.Description, "Notes ($notesCount)")
                            ).forEach { (mode, icon, label) ->
                                val isSelected = projectViewMode == mode
                                Surface(
                                    onClick = { projectViewMode = mode },
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else Color.Transparent,
                                    modifier = Modifier.weight(1f)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(vertical = 8.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = icon,
                                            contentDescription = null,
                                            modifier = Modifier.size(15.dp),
                                            tint = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text(
                                            text = label,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // Filter & Sort Sheet Button
                    FilledTonalIconButton(
                        onClick = { showFilterSheet = true },
                        modifier = Modifier.size(42.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        val hasActiveFilters = statusFilter != "All" || priorityFilter != null || sortOrder != SortOrder.PRIORITY_ASC
                        Box {
                            Icon(Icons.Filled.FilterList, contentDescription = "Filters", modifier = Modifier.size(20.dp))
                            if (hasActiveFilters) {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .align(Alignment.TopEnd)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.error)
                                )
                            }
                        }
                    }
                }

                // -------------------------------------------------------------
                // 4. Search & Quick Filter Pills Carousel
                // -------------------------------------------------------------
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { viewModel.updateProjectSearchQuery(it) },
                        placeholder = { Text("Search project tasks, notes...", style = MaterialTheme.typography.bodySmall) },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { viewModel.updateProjectSearchQuery("") }) {
                                    Icon(Icons.Filled.Close, contentDescription = "Clear", modifier = Modifier.size(16.dp))
                                }
                            }
                        },
                        shape = RoundedCornerShape(12.dp),
                        textStyle = MaterialTheme.typography.bodyMedium
                    )
                }

                // Quick Filter Tags (All, Urgent, Due Soon, Working, Starred)
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    listOf(
                        "All" to Icons.Outlined.SelectAll,
                        "Urgent" to Icons.Filled.LocalFireDepartment,
                        "Due Soon" to Icons.Outlined.Timer,
                        "Working" to Icons.Filled.Bolt,
                        "Starred" to Icons.Filled.Star
                    ).forEach { (tag, icon) ->
                        item {
                            val isSelected = quickFilterTag == tag
                            FilterChip(
                                selected = isSelected,
                                onClick = { quickFilterTag = tag },
                                label = { Text(tag, style = MaterialTheme.typography.labelSmall) },
                                leadingIcon = {
                                    Icon(
                                        imageVector = icon,
                                        contentDescription = null,
                                        modifier = Modifier.size(14.dp),
                                        tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                                )
                            )
                        }
                    }
                }
            }
        }

        // -------------------------------------------------------------
        // 5. Main Content Area by View Mode
        // -------------------------------------------------------------
        when (projectViewMode) {
            "Workflow" -> {
                // Kanban Stages: Pending -> Working -> Completed
                val pendingTasks = displayedTasks.filter { !it.isCompleted && (it.status == null || it.status == "Pending") }
                val workingTasks = displayedTasks.filter { !it.isCompleted && (it.status == "Working" || it.status == "In Progress") }
                val completedTasks = displayedTasks.filter { it.isCompleted || it.status == "Completed" || it.status == "Full Complete" }

                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 96.dp, top = 8.dp)
                ) {
                    // Stage 1: Pending / To-Do
                    item {
                        WorkflowStageHeader(
                            title = "To Do / Pending",
                            count = pendingTasks.size,
                            color = Color(0xFFF59E0B),
                            icon = Icons.Outlined.RadioButtonUnchecked
                        )
                    }
                    if (pendingTasks.isEmpty()) {
                        item {
                            EmptyStagePlaceholder("No pending tasks. You're all caught up!")
                        }
                    } else {
                        items(pendingTasks, key = { "pending_${it.id}" }) { task ->
                            ProjectTaskCardWrapper(
                                task = task,
                                projectTaskBooks = projectTaskBooks,
                                isSelectionMode = isProjectSelectionMode,
                                isSelected = selectedProjectTaskIds.contains(task.id),
                                onToggleSelect = {
                                    task.id?.let { if (selectedProjectTaskIds.contains(it)) selectedProjectTaskIds.remove(it) else selectedProjectTaskIds.add(it) }
                                },
                                onLongClick = { task.id?.let { if (!isProjectSelectionMode) selectedProjectTaskIds.add(it) } },
                                onEditTask = onEditTask,
                                viewModel = viewModel
                            )
                        }
                    }

                    // Stage 2: In Progress / Working
                    item {
                        Spacer(modifier = Modifier.height(14.dp))
                        WorkflowStageHeader(
                            title = "In Progress / Working",
                            count = workingTasks.size,
                            color = Color(0xFF2563EB),
                            icon = Icons.Filled.Bolt
                        )
                    }
                    if (workingTasks.isEmpty()) {
                        item {
                            EmptyStagePlaceholder("No tasks currently in progress. Tap 'Start' on any pending task to begin.")
                        }
                    } else {
                        items(workingTasks, key = { "working_${it.id}" }) { task ->
                            ProjectTaskCardWrapper(
                                task = task,
                                projectTaskBooks = projectTaskBooks,
                                isSelectionMode = isProjectSelectionMode,
                                isSelected = selectedProjectTaskIds.contains(task.id),
                                onToggleSelect = {
                                    task.id?.let { if (selectedProjectTaskIds.contains(it)) selectedProjectTaskIds.remove(it) else selectedProjectTaskIds.add(it) }
                                },
                                onLongClick = { task.id?.let { if (!isProjectSelectionMode) selectedProjectTaskIds.add(it) } },
                                onEditTask = onEditTask,
                                viewModel = viewModel
                            )
                        }
                    }

                    // Stage 3: Completed / Done
                    item {
                        Spacer(modifier = Modifier.height(14.dp))
                        WorkflowStageHeader(
                            title = "Completed / Done",
                            count = completedTasks.size,
                            color = Color(0xFF10B981),
                            icon = Icons.Filled.CheckCircle
                        )
                    }
                    if (completedTasks.isEmpty()) {
                        item {
                            EmptyStagePlaceholder("No tasks completed yet. Keep moving forward!")
                        }
                    } else {
                        items(completedTasks, key = { "completed_${it.id}" }) { task ->
                            ProjectTaskCardWrapper(
                                task = task,
                                projectTaskBooks = projectTaskBooks,
                                isSelectionMode = isProjectSelectionMode,
                                isSelected = selectedProjectTaskIds.contains(task.id),
                                onToggleSelect = {
                                    task.id?.let { if (selectedProjectTaskIds.contains(it)) selectedProjectTaskIds.remove(it) else selectedProjectTaskIds.add(it) }
                                },
                                onLongClick = { task.id?.let { if (!isProjectSelectionMode) selectedProjectTaskIds.add(it) } },
                                onEditTask = onEditTask,
                                viewModel = viewModel
                            )
                        }
                    }
                }
            }
            "Notes" -> {
                // Notes & Specifications View
                if (filteredNotes.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Outlined.Description,
                                contentDescription = null,
                                modifier = Modifier.size(64.dp),
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "No project notes yet",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Keep track of design docs, meeting notes, and task checklists for your project.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = onAddNote,
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Create First Note")
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 96.dp, top = 8.dp)
                    ) {
                        items(filteredNotes, key = { "note_${it.id}" }) { note ->
                            val targetProj = projectTaskBooks.find { (it.id ?: 0) == note.projectId }
                            val attachedIds = note.attachedTaskIds.split(",").mapNotNull { it.trim().toIntOrNull() }
                            val attached = allProjectTasks.filter { attachedIds.contains(it.id) }

                            ProjectNoteCard(
                                note = note,
                                projectName = targetProj?.name ?: "Project #${note.projectId}",
                                projectColorHex = targetProj?.id?.let { ProjectPreferences.getColorHex(it) } ?: "#2563EB",
                                attachedTasks = attached,
                                onToggleTask = { task -> viewModel.toggleTaskCompletion(context, task) },
                                onEdit = { onEditNote(note) },
                                onDelete = { viewModel.deleteProjectNote(note) },
                                onAddTaskDirect = { noteItem, title, priority ->
                                    viewModel.addTaskDirectToNote(noteItem, title, priority)
                                }
                            )
                        }
                    }
                }
            }
            else -> {
                // Unified Feed View (Tasks + Notes)
                val feedItems: List<ProjectFeedItem> = remember(
                    displayedTasks,
                    filteredNotes,
                    allProjectTasks,
                    sortOrder
                ) {
                    val items = mutableListOf<ProjectFeedItem>()
                    items.addAll(displayedTasks.map { ProjectFeedItem.Task(it) })
                    items.addAll(filteredNotes.map { note ->
                        val attachedIds = note.attachedTaskIds.split(",").mapNotNull { it.trim().toIntOrNull() }
                        val attached = allProjectTasks.filter { attachedIds.contains(it.id) }
                        ProjectFeedItem.Note(note, attached)
                    })

                    when (sortOrder) {
                        SortOrder.PRIORITY_ASC -> {
                            items.sortedWith { a, b ->
                                if (a.isCompleted != b.isCompleted) return@sortedWith if (a.isCompleted) 1 else -1
                                val pCompare = a.priorityLevel.level.compareTo(b.priorityLevel.level)
                                if (pCompare != 0) return@sortedWith pCompare
                                val aDue = (a as? ProjectFeedItem.Task)?.task?.dueDate
                                val bDue = (b as? ProjectFeedItem.Task)?.task?.dueDate
                                when {
                                    aDue != null && bDue != null -> {
                                        val aTime = aDue + ((a as ProjectFeedItem.Task).task.dueTime ?: 0L)
                                        val bTime = bDue + ((b as ProjectFeedItem.Task).task.dueTime ?: 0L)
                                        aTime.compareTo(bTime)
                                    }
                                    aDue != null && bDue == null -> -1
                                    aDue == null && bDue != null -> 1
                                    else -> b.sortTimestamp.compareTo(a.sortTimestamp)
                                }
                            }
                        }
                        SortOrder.DEADLINE_ASC -> {
                            items.sortedWith { a, b ->
                                if (a.isCompleted != b.isCompleted) return@sortedWith if (a.isCompleted) 1 else -1
                                val aDue = (a as? ProjectFeedItem.Task)?.task?.dueDate
                                val bDue = (b as? ProjectFeedItem.Task)?.task?.dueDate
                                when {
                                    aDue != null && bDue != null -> {
                                        val aTime = aDue + ((a as ProjectFeedItem.Task).task.dueTime ?: 0L)
                                        val bTime = bDue + ((b as ProjectFeedItem.Task).task.dueTime ?: 0L)
                                        val tCompare = aTime.compareTo(bTime)
                                        if (tCompare != 0) tCompare else a.priorityLevel.level.compareTo(b.priorityLevel.level)
                                    }
                                    aDue != null && bDue == null -> -1
                                    aDue == null && bDue != null -> 1
                                    else -> {
                                        val tCompare = b.sortTimestamp.compareTo(a.sortTimestamp)
                                        if (tCompare != 0) tCompare else a.priorityLevel.level.compareTo(b.priorityLevel.level)
                                    }
                                }
                            }
                        }
                        SortOrder.DATE_CREATED_DESC -> {
                            items.sortedWith { a, b ->
                                if (a.isCompleted != b.isCompleted) return@sortedWith if (a.isCompleted) 1 else -1
                                b.sortTimestamp.compareTo(a.sortTimestamp)
                            }
                        }
                        SortOrder.TITLE_ASC -> {
                            items.sortedWith { a, b ->
                                if (a.isCompleted != b.isCompleted) return@sortedWith if (a.isCompleted) 1 else -1
                                a.title.compareTo(b.title, ignoreCase = true)
                            }
                        }
                        else -> {
                            items.sortedWith { a, b ->
                                if (a.isCompleted != b.isCompleted) return@sortedWith if (a.isCompleted) 1 else -1
                                val pCompare = a.priorityLevel.level.compareTo(b.priorityLevel.level)
                                if (pCompare != 0) pCompare else b.sortTimestamp.compareTo(a.sortTimestamp)
                            }
                        }
                    }
                }

                if (feedItems.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(32.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(
                                imageVector = Icons.Outlined.Assignment,
                                contentDescription = null,
                                modifier = Modifier.size(64.dp),
                                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.5f)
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = if (searchQuery.isNotBlank() || quickFilterTag != "All") {
                                    "No items match your filter"
                                } else {
                                    "No project items yet"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Track milestones, deliverables, and team notes in one unified timeline.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Button(
                                    onClick = { onAddNewTask(selectedProjectId) },
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Add Task")
                                }
                                OutlinedButton(
                                    onClick = onAddNote,
                                    shape = RoundedCornerShape(12.dp)
                                ) {
                                    Icon(Icons.Filled.EditNote, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Add Note")
                                }
                            }
                        }
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(bottom = 96.dp, top = 8.dp)
                    ) {
                        items(feedItems, key = { it.key }) { item ->
                            when (item) {
                                is ProjectFeedItem.Task -> {
                                    val task = item.task
                                    ProjectTaskCardWrapper(
                                        task = task,
                                        projectTaskBooks = projectTaskBooks,
                                        isSelectionMode = isProjectSelectionMode,
                                        isSelected = selectedProjectTaskIds.contains(task.id),
                                        onToggleSelect = {
                                            task.id?.let { if (selectedProjectTaskIds.contains(it)) selectedProjectTaskIds.remove(it) else selectedProjectTaskIds.add(it) }
                                        },
                                        onLongClick = { task.id?.let { if (!isProjectSelectionMode) selectedProjectTaskIds.add(it) } },
                                        onEditTask = onEditTask,
                                        viewModel = viewModel
                                    )
                                }
                                is ProjectFeedItem.Note -> {
                                    val note = item.note
                                    val targetProj = projectTaskBooks.find { (it.id ?: 0) == note.projectId }

                                    ProjectNoteCard(
                                        note = note,
                                        projectName = targetProj?.name ?: "Project #${note.projectId}",
                                        projectColorHex = targetProj?.id?.let { ProjectPreferences.getColorHex(it) } ?: "#2563EB",
                                        attachedTasks = item.attachedTasks,
                                        onToggleTask = { task -> viewModel.toggleTaskCompletion(context, task) },
                                        onEdit = { onEditNote(note) },
                                        onDelete = { viewModel.deleteProjectNote(note) },
                                        onAddTaskDirect = { noteItem, title, priority ->
                                            viewModel.addTaskDirectToNote(noteItem, title, priority)
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // -------------------------------------------------------------
    // Delete Multiple Tasks Dialog
    // -------------------------------------------------------------
    if (showProjectDeleteMultipleConfirm) {
        AlertDialog(
            onDismissRequest = { showProjectDeleteMultipleConfirm = false },
            title = { Text("Delete ${selectedProjectTaskIds.size} Tasks?") },
            text = { Text("Are you sure you want to permanently delete these ${selectedProjectTaskIds.size} selected tasks? This cannot be undone.") },
            confirmButton = {
                Button(
                    onClick = {
                        val tasksToDelete = projectTasks.filter { it.id in selectedProjectTaskIds }
                        viewModel.deleteTasks(tasksToDelete, context)
                        val count = tasksToDelete.size
                        selectedProjectTaskIds.clear()
                        showProjectDeleteMultipleConfirm = false
                        Toast.makeText(context, "Deleted $count tasks", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFEF4444))
                ) {
                    Text("Delete", color = Color.White)
                }
            },
            dismissButton = {
                TextButton(onClick = { showProjectDeleteMultipleConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // -------------------------------------------------------------
    // Create New Project Dialog
    // -------------------------------------------------------------
    if (showCreateProjectDialog) {
        CreateProjectDialog(
            onDismiss = { showCreateProjectDialog = false },
            onCreate = { name, desc, colorHex, iconName ->
                viewModel.addBookWithDetails(
                    name = name,
                    description = desc,
                    colorHex = colorHex,
                    iconName = iconName,
                    context = context,
                    userEmail = com.example.moderntodo.util.SettingsRepository.userEmailFlow.value,
                    onCreated = { newBookId ->
                        viewModel.selectProjectFilter(newBookId)
                    }
                )
                showCreateProjectDialog = false
                Toast.makeText(context, "Project '$name' created!", Toast.LENGTH_SHORT).show()
            }
        )
    }

    // -------------------------------------------------------------
    // Filter & Sort Bottom Sheet for Project Feed
    // -------------------------------------------------------------
    if (showFilterSheet) {
        ModalBottomSheet(onDismissRequest = { showFilterSheet = false }) {
            Column(
                modifier = Modifier
                    .padding(20.dp)
                    .fillMaxWidth()
                    .navigationBarsPadding()
            ) {
                Text(
                    text = "Filter & Sort Projects",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(16.dp))

                // Sort Order
                Text("Sort By", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = sortOrder == SortOrder.PRIORITY_ASC,
                        onClick = { viewModel.updateProjectSortOrder(SortOrder.PRIORITY_ASC) },
                        label = { Text("Priority") }
                    )
                    FilterChip(
                        selected = sortOrder == SortOrder.DEADLINE_ASC,
                        onClick = { viewModel.updateProjectSortOrder(SortOrder.DEADLINE_ASC) },
                        label = { Text("Deadline") }
                    )
                    FilterChip(
                        selected = sortOrder == SortOrder.DATE_CREATED_DESC,
                        onClick = { viewModel.updateProjectSortOrder(SortOrder.DATE_CREATED_DESC) },
                        label = { Text("Newest") }
                    )
                    FilterChip(
                        selected = sortOrder == SortOrder.TITLE_ASC,
                        onClick = { viewModel.updateProjectSortOrder(SortOrder.TITLE_ASC) },
                        label = { Text("A-Z") }
                    )
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Status Filter
                Text("Status", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("All", "Pending", "Working", "Completed").forEach { st ->
                        FilterChip(
                            selected = statusFilter == st,
                            onClick = { viewModel.updateProjectStatusFilter(st) },
                            label = { Text(st) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))

                // Priority Filter
                Text("Priority Level", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                Spacer(modifier = Modifier.height(8.dp))
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = priorityFilter == null,
                        onClick = { viewModel.setProjectPriorityFilter(null) },
                        label = { Text("All") }
                    )
                    PriorityLevel.values().forEach { pLevel ->
                        FilterChip(
                            selected = priorityFilter == pLevel.level,
                            onClick = {
                                viewModel.setProjectPriorityFilter(if (priorityFilter == pLevel.level) null else pLevel.level)
                            },
                            label = { Text(pLevel.code) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(pLevel.color)
                                )
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(28.dp))
            }
        }
    }
}

// -------------------------------------------------------------
// Project Hero Dashboard Composable
// -------------------------------------------------------------
@Composable
fun ProjectHeroDashboard(
    selectedProjectId: Int?,
    projectName: String,
    projectColor: Color,
    projectIcon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    deadline: Long?,
    totalTasks: Int,
    pendingTasks: Int,
    workingTasks: Int,
    completedTasks: Int,
    notesCount: Int,
    progressPercentage: Float,
    onAddTask: () -> Unit,
    onAddNote: () -> Unit,
    onOpenTemplates: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 6.dp),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = projectColor.copy(alpha = 0.08f)
        ),
        border = BorderStroke(1.dp, projectColor.copy(alpha = 0.25f))
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            // Header Row: Icon, Title, Deadline & Progress Indicator
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = projectColor.copy(alpha = 0.2f),
                    modifier = Modifier.size(46.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = projectIcon,
                            contentDescription = null,
                            tint = projectColor,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = projectName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (description.isNotBlank()) {
                        Text(
                            text = description,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (deadline != null) {
                        val format = SimpleDateFormat("MMM d, yyyy", Locale.getDefault())
                        Text(
                            text = "Due: ${format.format(Date(deadline))}",
                            style = MaterialTheme.typography.labelSmall,
                            color = projectColor,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Circular Progress Indicator
                val progressPct = (progressPercentage * 100).toInt()
                Box(contentAlignment = Alignment.Center, modifier = Modifier.size(50.dp)) {
                    CircularProgressIndicator(
                        progress = { progressPercentage },
                        modifier = Modifier.fillMaxSize(),
                        strokeWidth = 4.5.dp,
                        color = projectColor,
                        trackColor = projectColor.copy(alpha = 0.2f)
                    )
                    Text(
                        text = "$progressPct%",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = projectColor
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Metric Stat Pills
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MetricStatPill(
                    label = "Pending",
                    count = pendingTasks,
                    color = Color(0xFFF59E0B),
                    modifier = Modifier.weight(1f)
                )
                MetricStatPill(
                    label = "Working",
                    count = workingTasks,
                    color = Color(0xFF2563EB),
                    modifier = Modifier.weight(1f)
                )
                MetricStatPill(
                    label = "Done",
                    count = completedTasks,
                    color = Color(0xFF10B981),
                    modifier = Modifier.weight(1f)
                )
                MetricStatPill(
                    label = "Notes",
                    count = notesCount,
                    color = Color(0xFF8B5CF6),
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Action Buttons Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onAddTask,
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = projectColor),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Task", style = MaterialTheme.typography.labelMedium)
                }

                FilledTonalButton(
                    onClick = onAddNote,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(Icons.Filled.EditNote, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Add Note", style = MaterialTheme.typography.labelMedium)
                }

                OutlinedButton(
                    onClick = onOpenTemplates,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                ) {
                    Icon(Icons.Outlined.AutoAwesome, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Templates", style = MaterialTheme.typography.labelMedium)
                }
            }
        }
    }
}

@Composable
fun MetricStatPill(
    label: String,
    count: Int,
    color: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.12f),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(vertical = 6.dp, horizontal = 4.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "$count",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = color
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 10.sp
            )
        }
    }
}

// -------------------------------------------------------------
// Workflow Stage Header
// -------------------------------------------------------------
@Composable
fun WorkflowStageHeader(
    title: String,
    count: Int,
    color: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = color,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }

        Surface(
            shape = RoundedCornerShape(12.dp),
            color = color.copy(alpha = 0.15f)
        ) {
            Text(
                text = "$count",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = color,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
            )
        }
    }
}

@Composable
fun EmptyStagePlaceholder(message: String) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(14.dp)
        )
    }
}

// -------------------------------------------------------------
// Project Task Card Wrapper with Swipe-to-Dismiss
// -------------------------------------------------------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProjectTaskCardWrapper(
    task: TaskEntity,
    projectTaskBooks: List<TaskBookEntity>,
    isSelectionMode: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onLongClick: () -> Unit,
    onEditTask: (TaskEntity) -> Unit,
    viewModel: TaskViewModel
) {
    val context = LocalContext.current
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = {
            if (it == SwipeToDismissBoxValue.EndToStart) {
                viewModel.deleteTask(task, context)
                true
            } else false
        }
    )

    val isDismissing = dismissState.dismissDirection == SwipeToDismissBoxValue.EndToStart

    SwipeToDismissBox(
        state = dismissState,
        enableDismissFromStartToEnd = false,
        enableDismissFromEndToStart = !isSelectionMode,
        backgroundContent = {
            if (isDismissing) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 14.dp, vertical = 3.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color(0xFFEF4444))
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.CenterEnd
                ) {
                    Icon(Icons.Filled.Delete, contentDescription = "Delete", tint = Color.White)
                }
            }
        },
        content = {
            val targetProj = projectTaskBooks.find { (it.id ?: 0) == (task.projectId ?: task.bookId) }
            ProjectTaskRow(
                task = task,
                projectName = targetProj?.name ?: "Project",
                projectColorHex = targetProj?.id?.let { ProjectPreferences.getColorHex(it) } ?: "#2563EB",
                isSelectionMode = isSelectionMode,
                isSelected = isSelected,
                onToggleSelect = onToggleSelect,
                onLongClick = onLongClick,
                onToggle = { viewModel.toggleTaskCompletion(context, task) },
                onClick = {
                    if (isSelectionMode) onToggleSelect() else onEditTask(task)
                },
                onRepeatToggle = { mode -> viewModel.toggleTaskRepeat(task, mode) },
                onUndoRepeat = {
                    viewModel.undoRepeatTask(context, task)
                    Toast.makeText(context, "Repeat undone. Task restored.", Toast.LENGTH_SHORT).show()
                },
                onStatusChange = { newStatus -> viewModel.updateTaskStatus(task, newStatus) },
                onCommentChange = { newComment -> viewModel.updateTaskComment(task, newComment) },
                onPriorityChange = { newPriority -> viewModel.updateTaskPriority(task, newPriority) },
                onDelete = { viewModel.deleteTask(task, context) }
            )
        }
    )
}

// -------------------------------------------------------------
// Dedicated Project Task Card (Modern Material 3 Card)
// -------------------------------------------------------------
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ProjectTaskRow(
    task: TaskEntity,
    projectName: String,
    projectColorHex: String,
    onClick: () -> Unit,
    onToggle: () -> Unit,
    isSelectionMode: Boolean = false,
    isSelected: Boolean = false,
    onToggleSelect: () -> Unit = {},
    onLongClick: () -> Unit = {},
    onRepeatToggle: (String?) -> Unit = {},
    onStatusChange: (String) -> Unit = {},
    onCommentChange: (String) -> Unit = {},
    onPriorityChange: (Int) -> Unit = {},
    onDelete: () -> Unit = {},
    onUndoRepeat: (() -> Unit)? = null
) {
    val pLevel = PriorityLevel.fromTask(task)
    val projectColor = parseProjectColor(projectColorHex, MaterialTheme.colorScheme.primary)

    var showPriorityMenu by remember { mutableStateOf(false) }
    var showDeleteConfirm by remember { mutableStateOf(false) }
    var showStatusMenu by remember { mutableStateOf(false) }
    var showCommentDialog by remember { mutableStateOf(false) }
    var showRepeatMenu by remember { mutableStateOf(false) }

    val cardBorder = if (isSelected) {
        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f))
    }

    val cardColor = if (isSelected) {
        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.22f)
    } else {
        MaterialTheme.colorScheme.surface
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 3.dp)
            .combinedClickable(
                onClick = { if (isSelectionMode) onToggleSelect() else onClick() },
                onLongClick = onLongClick
            ),
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = cardColor),
        border = cardBorder,
        elevation = CardDefaults.cardElevation(defaultElevation = if (isSelected) 2.dp else 1.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            // Priority Accent Strip on left edge
            Box(
                modifier = Modifier
                    .width(4.5.dp)
                    .fillMaxHeight()
                    .background(pLevel.color)
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isSelectionMode) {
                    Checkbox(
                        checked = isSelected,
                        onCheckedChange = { onToggleSelect() },
                        modifier = Modifier.size(28.dp)
                    )
                } else {
                    IconButton(
                        onClick = onToggle,
                        modifier = Modifier.size(28.dp)
                    ) {
                        Icon(
                            imageVector = if (task.isCompleted) Icons.Filled.CheckCircle else Icons.Outlined.Circle,
                            contentDescription = "Complete",
                            tint = if (task.isCompleted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Center Column: Title, Sub-info & Stepper
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = task.title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                        color = if (task.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )

                    // Live countdown timer badge
                    val showCountdown by com.example.moderntodo.util.SettingsRepository.showTaskCountdownFlow.collectAsState()
                    if (showCountdown && !task.isCompleted && (task.dueTime != null || task.dueDate != null)) {
                        Spacer(modifier = Modifier.height(2.dp))
                        LiveCountdownTimerBadge(task = task)
                    }

                    // Metadata chips row
                    val hasSubInfo = task.description.isNotBlank() ||
                            task.dueDate != null ||
                            task.dueTime != null ||
                            !task.comments.isNullOrBlank() ||
                            task.assignee.isNotBlank() ||
                            task.attachments.isNotBlank() ||
                            task.repeatMode != null ||
                            task.hasAlarm

                    if (hasSubInfo) {
                        Spacer(modifier = Modifier.height(3.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            if (task.description.isNotBlank()) {
                                Text(
                                    text = task.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                            }

                            if (task.dueDate != null) {
                                val format = SimpleDateFormat("MMM d", Locale.getDefault())
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Outlined.CalendarToday,
                                        contentDescription = null,
                                        modifier = Modifier.size(11.dp),
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(Modifier.width(2.dp))
                                    Text(
                                        text = format.format(Date(task.dueDate)),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }

                            if (!task.comments.isNullOrBlank()) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.clickable { showCommentDialog = true }
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Comment,
                                        contentDescription = null,
                                        modifier = Modifier.size(11.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.width(2.dp))
                                    Text(
                                        text = "Note",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (task.assignee.isNotBlank()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Outlined.Person,
                                        contentDescription = null,
                                        modifier = Modifier.size(11.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.width(2.dp))
                                    Text(
                                        text = task.assignee,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (task.attachments.isNotBlank()) {
                                val count = task.attachments.split(";;").filter { it.isNotBlank() }.size
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Outlined.AttachFile,
                                        contentDescription = null,
                                        modifier = Modifier.size(11.dp),
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.width(2.dp))
                                    Text(
                                        text = "$count",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            // Interactive Repeat Badge
                            val isRepeating = !task.repeatMode.isNullOrBlank() && task.repeatMode != "None"
                            Box {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = if (isRepeating) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.85f) else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                    modifier = Modifier.clickable { showRepeatMenu = true }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.Repeat,
                                            contentDescription = "Repeat",
                                            modifier = Modifier.size(11.dp),
                                            tint = if (isRepeating) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.outline
                                        )
                                        Text(
                                            text = if (isRepeating) (task.repeatMode ?: "Repeat") else "Repeat Off",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (isRepeating) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.outline,
                                            fontWeight = if (isRepeating) FontWeight.SemiBold else FontWeight.Normal,
                                            fontSize = 10.sp
                                        )
                                    }
                                }

                                DropdownMenu(
                                    expanded = showRepeatMenu,
                                    onDismissRequest = { showRepeatMenu = false }
                                ) {
                                    val isRepeatClone = task.syncId?.startsWith("repeat_from_") == true
                                    if (isRepeatClone && onUndoRepeat != null) {
                                        DropdownMenuItem(
                                            text = { Text("Undo Repeat", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold) },
                                            leadingIcon = { Icon(Icons.Filled.Refresh, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp)) },
                                            onClick = {
                                                onUndoRepeat()
                                                showRepeatMenu = false
                                            }
                                        )
                                        HorizontalDivider()
                                    }
                                    DropdownMenuItem(
                                        text = { Text("Repeat: OFF") },
                                        leadingIcon = { Icon(Icons.Outlined.Close, null, tint = Color(0xFFEF4444), modifier = Modifier.size(16.dp)) },
                                        onClick = {
                                            onRepeatToggle("None")
                                            showRepeatMenu = false
                                        }
                                    )
                                    HorizontalDivider()
                                    listOf("Hourly", "Daily", "Weekly", "Monthly", "Yearly").forEach { modeOption ->
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    text = "Repeat $modeOption",
                                                    fontWeight = if (task.repeatMode == modeOption) FontWeight.Bold else FontWeight.Normal
                                                )
                                            },
                                            leadingIcon = {
                                                Icon(
                                                    Icons.Filled.Repeat,
                                                    null,
                                                    tint = if (task.repeatMode == modeOption) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                            },
                                            onClick = {
                                                onRepeatToggle(modeOption)
                                                showRepeatMenu = false
                                            }
                                        )
                                    }
                                }
                            }

                            if (task.hasAlarm) {
                                Icon(
                                    imageVector = Icons.Filled.Alarm,
                                    contentDescription = "Full Alarm",
                                    modifier = Modifier.size(12.dp),
                                    tint = MaterialTheme.colorScheme.error
                                )
                            }
                        }
                    }

                    // Stepper / Workflow Status Transition Row
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Current status badge
                        val currentStatus = task.status ?: if (task.isCompleted) "Completed" else "Pending"
                        val (statusColor, statusBg) = when (currentStatus) {
                            "Working", "In Progress" -> Color(0xFF2563EB) to Color(0xFF2563EB).copy(alpha = 0.15f)
                            "Completed", "Full Complete" -> Color(0xFF10B981) to Color(0xFF10B981).copy(alpha = 0.15f)
                            else -> Color(0xFFF59E0B) to Color(0xFFF59E0B).copy(alpha = 0.15f)
                        }

                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = statusBg,
                            modifier = Modifier.clickable { showStatusMenu = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(6.dp)
                                        .clip(CircleShape)
                                        .background(statusColor)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = currentStatus,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = statusColor,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 10.sp
                                )
                            }
                        }

                        // 1-Tap Quick Transition Button
                        when {
                            task.isCompleted || currentStatus == "Completed" || currentStatus == "Full Complete" -> {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                                    modifier = Modifier.clickable {
                                        onStatusChange("Pending")
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(10.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text("Reopen", style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                }
                            }
                            currentStatus == "Working" || currentStatus == "In Progress" -> {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFF10B981).copy(alpha = 0.15f),
                                    modifier = Modifier.clickable {
                                        onStatusChange("Completed")
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Filled.Check, contentDescription = null, modifier = Modifier.size(10.dp), tint = Color(0xFF10B981))
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text("Complete", style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, color = Color(0xFF10B981), fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                            else -> {
                                Surface(
                                    shape = RoundedCornerShape(6.dp),
                                    color = Color(0xFF2563EB).copy(alpha = 0.15f),
                                    modifier = Modifier.clickable {
                                        onStatusChange("Working")
                                    }
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(Icons.Filled.PlayArrow, contentDescription = null, modifier = Modifier.size(10.dp), tint = Color(0xFF2563EB))
                                        Spacer(modifier = Modifier.width(3.dp))
                                        Text("Start Working", style = MaterialTheme.typography.labelSmall, fontSize = 10.sp, color = Color(0xFF2563EB), fontWeight = FontWeight.Bold)
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                // Right Badges: Project Chip & Priority Chip & Delete Button
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    // Project Pill
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = projectColor.copy(alpha = 0.12f)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(projectColor)
                            )
                            Spacer(modifier = Modifier.width(3.dp))
                            Text(
                                text = projectName,
                                color = projectColor,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }

                    // Interactive Priority Flag Chip
                    Box {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = pLevel.color.copy(alpha = 0.15f),
                            modifier = Modifier.clickable { showPriorityMenu = true }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Filled.Flag,
                                    contentDescription = null,
                                    tint = pLevel.color,
                                    modifier = Modifier.size(11.dp)
                                )
                                Spacer(modifier = Modifier.width(2.dp))
                                Text(
                                    text = pLevel.code,
                                    color = pLevel.color,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        DropdownMenu(
                            expanded = showPriorityMenu,
                            onDismissRequest = { showPriorityMenu = false }
                        ) {
                            PriorityLevel.values().forEach { levelOption ->
                                DropdownMenuItem(
                                    text = {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(levelOption.color)
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                text = "${levelOption.code} • ${levelOption.label}",
                                                fontWeight = if (levelOption == pLevel) FontWeight.Bold else FontWeight.Normal
                                            )
                                        }
                                    },
                                    onClick = {
                                        onPriorityChange(levelOption.level)
                                        showPriorityMenu = false
                                    }
                                )
                            }
                        }
                    }

                    // Compact Delete button
                    IconButton(
                        onClick = { showDeleteConfirm = true },
                        modifier = Modifier.size(24.dp)
                    ) {
                        Icon(
                            Icons.Filled.Delete,
                            contentDescription = "Delete Task",
                            modifier = Modifier.size(14.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                        )
                    }
                }
            }
        }
    }

    // Status menu dialog
    if (showStatusMenu) {
        AlertDialog(
            onDismissRequest = { showStatusMenu = false },
            title = { Text("Update Task Status") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf("Pending", "Working", "Completed").forEach { st ->
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if ((task.status ?: "Pending") == st) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onStatusChange(st)
                                    showStatusMenu = false
                                }
                        ) {
                            Text(
                                text = st,
                                modifier = Modifier.padding(12.dp),
                                fontWeight = if ((task.status ?: "Pending") == st) FontWeight.Bold else FontWeight.Normal,
                                color = if ((task.status ?: "Pending") == st) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            },
            confirmButton = {},
            dismissButton = {
                TextButton(onClick = { showStatusMenu = false }) { Text("Cancel") }
            }
        )
    }

    // Comment editor dialog
    if (showCommentDialog) {
        var newComment by remember { mutableStateOf(task.comments ?: "") }
        AlertDialog(
            onDismissRequest = { showCommentDialog = false },
            title = { Text("Task Comments") },
            text = {
                OutlinedTextField(
                    value = newComment,
                    onValueChange = { newComment = it },
                    label = { Text("Comment") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onCommentChange(newComment.trim())
                    showCommentDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showCommentDialog = false }) { Text("Cancel") }
            }
        )
    }

    // Delete confirmation dialog
    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Task") },
            text = { Text("Are you sure you want to delete \"${task.title}\"?") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteConfirm = false
                    onDelete()
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

// -------------------------------------------------------------
// Project Note Card with Attached Tasks Live Checklist
// -------------------------------------------------------------
@Composable
fun ProjectNoteCard(
    note: ProjectNoteEntity,
    projectName: String,
    projectColorHex: String,
    attachedTasks: List<TaskEntity>,
    onToggleTask: (TaskEntity) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    onAddTaskDirect: (ProjectNoteEntity, String, Int) -> Unit = { _, _, _ -> }
) {
    val projectColor = parseProjectColor(projectColorHex, MaterialTheme.colorScheme.primary)
    var showDeleteConfirm by remember { mutableStateOf(false) }

    val highestAttachedPriority = attachedTasks.minOfOrNull { PriorityLevel.fromTask(it).level }
    val pLevel = highestAttachedPriority?.let { PriorityLevel.fromLevel(it) } ?: PriorityLevel.HIGH

    Card(
        onClick = onEdit,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.6f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(IntrinsicSize.Min)
        ) {
            // Note & Priority Left Accent Strip
            Box(
                modifier = Modifier
                    .width(4.5.dp)
                    .fillMaxHeight()
                    .background(if (attachedTasks.isNotEmpty()) pLevel.color else projectColor)
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(14.dp)
            ) {
                // Header Row: Badges & Action Buttons
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // Project Tag
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = projectColor.copy(alpha = 0.12f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(7.dp)
                                        .clip(CircleShape)
                                        .background(projectColor)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = projectName,
                                    color = projectColor,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }

                        // Note Badge
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.6f)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.Description,
                                    contentDescription = null,
                                    modifier = Modifier.size(11.dp),
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer
                                )
                                Spacer(modifier = Modifier.width(3.dp))
                                Text(
                                    text = "Doc",
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        // Priority Badge
                        if (attachedTasks.isNotEmpty()) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = pLevel.color.copy(alpha = 0.15f)
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Filled.Flag,
                                        contentDescription = null,
                                        tint = pLevel.color,
                                        modifier = Modifier.size(11.dp)
                                    )
                                    Spacer(modifier = Modifier.width(3.dp))
                                    Text(
                                        text = pLevel.code,
                                        color = pLevel.color,
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onEdit, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Filled.Edit, contentDescription = "Edit Note", modifier = Modifier.size(15.dp))
                        }
                        IconButton(onClick = { showDeleteConfirm = true }, modifier = Modifier.size(28.dp)) {
                            Icon(Icons.Filled.Delete, contentDescription = "Delete Note", modifier = Modifier.size(15.dp), tint = MaterialTheme.colorScheme.error)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                // Note Title
                Text(
                    text = note.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                // Formatted Date
                val dateStr = SimpleDateFormat("MMM d, yyyy • h:mm a", Locale.getDefault()).format(Date(note.updatedAt))
                Text(
                    text = "Updated $dateStr",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                // Note Content Excerpt
                if (note.content.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = note.content,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                // Project Note Tasks Section (Interactive Checklist & Direct Add)
                Spacer(modifier = Modifier.height(10.dp))
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        val completedCount = attachedTasks.count { it.isCompleted }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Outlined.Checklist,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Action Items for this Note",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (attachedTasks.isNotEmpty()) {
                                Text(
                                    text = "$completedCount / ${attachedTasks.size} done",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (completedCount == attachedTasks.size) Color(0xFF10B981) else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }

                        if (attachedTasks.isNotEmpty()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            attachedTasks.forEach { task ->
                                val taskPLevel = PriorityLevel.fromTask(task)
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp)
                                ) {
                                    Checkbox(
                                        checked = task.isCompleted,
                                        onCheckedChange = { onToggleTask(task) },
                                        modifier = Modifier.size(28.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = task.title,
                                        style = MaterialTheme.typography.bodyMedium,
                                        textDecoration = if (task.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                                        color = if (task.isCompleted) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = taskPLevel.color.copy(alpha = 0.15f)
                                    ) {
                                        Text(
                                            text = taskPLevel.code,
                                            color = taskPLevel.color,
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Inline Task Creation directly into this Note
                        var newDirectTaskTitle by remember { mutableStateOf("") }
                        var newDirectPriority by remember { mutableStateOf(PriorityLevel.HIGH) }
                        var showDirectPriorityDropdown by remember { mutableStateOf(false) }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = newDirectTaskTitle,
                                onValueChange = { newDirectTaskTitle = it },
                                placeholder = { Text("Add task direct to note...", style = MaterialTheme.typography.bodySmall) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                textStyle = MaterialTheme.typography.bodyMedium,
                                shape = RoundedCornerShape(10.dp),
                                trailingIcon = {
                                    Box {
                                        Surface(
                                            shape = RoundedCornerShape(6.dp),
                                            color = newDirectPriority.color.copy(alpha = 0.15f),
                                            modifier = Modifier
                                                .clickable { showDirectPriorityDropdown = true }
                                                .padding(end = 4.dp)
                                        ) {
                                            Text(
                                                text = newDirectPriority.code,
                                                color = newDirectPriority.color,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                                            )
                                        }

                                        DropdownMenu(
                                            expanded = showDirectPriorityDropdown,
                                            onDismissRequest = { showDirectPriorityDropdown = false }
                                        ) {
                                            PriorityLevel.values().forEach { levelOption ->
                                                DropdownMenuItem(
                                                    text = {
                                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .size(10.dp)
                                                                    .clip(CircleShape)
                                                                    .background(levelOption.color)
                                                            )
                                                            Spacer(modifier = Modifier.width(6.dp))
                                                            Text("${levelOption.code} • ${levelOption.label}")
                                                        }
                                                    },
                                                    onClick = {
                                                        newDirectPriority = levelOption
                                                        showDirectPriorityDropdown = false
                                                    }
                                                )
                                            }
                                        }
                                    }
                                }
                            )

                            Spacer(modifier = Modifier.width(6.dp))

                            IconButton(
                                onClick = {
                                    if (newDirectTaskTitle.isNotBlank()) {
                                        onAddTaskDirect(note, newDirectTaskTitle.trim(), newDirectPriority.level)
                                        newDirectTaskTitle = ""
                                    }
                                },
                                enabled = newDirectTaskTitle.isNotBlank(),
                                modifier = Modifier
                                    .size(40.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (newDirectTaskTitle.isNotBlank()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Icon(
                                    Icons.Filled.Add,
                                    contentDescription = "Add Task to Note",
                                    tint = if (newDirectTaskTitle.isNotBlank()) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete Project Note?") },
            text = { Text("Are you sure you want to delete note '${note.title}'?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteConfirm = false
                        onDelete()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)
                ) {
                    Text("Delete")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

// -------------------------------------------------------------
// Create New Project Dialog Composable
// -------------------------------------------------------------
@Composable
fun CreateProjectDialog(
    onDismiss: () -> Unit,
    onCreate: (name: String, desc: String, colorHex: String, iconName: String) -> Unit
) {
    var projectName by remember { mutableStateOf("") }
    var projectDesc by remember { mutableStateOf("") }
    var selectedColor by remember { mutableStateOf(ProjectPreferences.COLOR_PALETTE[0]) }
    var selectedIcon by remember { mutableStateOf(ProjectPreferences.ICONS[0]) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create New Project", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                OutlinedTextField(
                    value = projectName,
                    onValueChange = { projectName = it },
                    label = { Text("Project Name *") },
                    placeholder = { Text("e.g. Mobile App v2") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                OutlinedTextField(
                    value = projectDesc,
                    onValueChange = { projectDesc = it },
                    label = { Text("Description / Goal") },
                    placeholder = { Text("Brief scope or purpose") },
                    modifier = Modifier.fillMaxWidth(),
                    minLines = 2
                )

                // Color Picker Swatches
                Text("Theme Color", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(ProjectPreferences.COLOR_PALETTE) { hex ->
                        val color = parseProjectColor(hex, MaterialTheme.colorScheme.primary)
                        val isSelected = selectedColor == hex
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(color)
                                .clickable { selectedColor = hex },
                            contentAlignment = Alignment.Center
                        ) {
                            if (isSelected) {
                                Icon(Icons.Filled.Check, contentDescription = null, tint = Color.White, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }

                // Icon Picker Swatches
                Text("Project Icon", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(ProjectPreferences.ICONS) { iconName ->
                        val icon = getIconForName(iconName)
                        val isSelected = selectedIcon == iconName
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = if (isSelected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant,
                            modifier = Modifier
                                .size(36.dp)
                                .clickable { selectedIcon = iconName }
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = icon,
                                    contentDescription = iconName,
                                    modifier = Modifier.size(18.dp),
                                    tint = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (projectName.isNotBlank()) {
                        onCreate(projectName.trim(), projectDesc.trim(), selectedColor, selectedIcon)
                    }
                },
                enabled = projectName.isNotBlank()
            ) {
                Text("Create Project")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
