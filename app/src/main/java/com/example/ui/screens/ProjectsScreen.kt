package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsRun
import androidx.compose.material.icons.automirrored.filled.FactCheck
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.ApexPdfPrintEngine
import com.example.core.BusinessCalculations
import com.example.data.local.*
import com.example.data.repository.formatInrFromPaise
import com.example.ui.components.*
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalApexColors
import com.example.viewmodel.ApexStudioUiState
import com.example.viewmodel.ApexStudioViewModel

@Composable
fun ProjectsScreen(
    state: ApexStudioUiState,
    viewModel: ApexStudioViewModel,
    onBack: (() -> Unit)? = null
) {
    var selectedProjectId by remember { mutableStateOf<String?>(null) }
    var showAddProject by remember { mutableStateOf(false) }
    var projectQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("All") }
    var pendingDelete by remember { mutableStateOf<PendingDeleteTarget?>(null) }

    val currency = state.activeCompany?.currency ?: "INR"
    val masked = state.settings.maskFinancials
    val apexColors = LocalApexColors.current

    val selectedProject = state.projects.firstOrNull { it.id == selectedProjectId }
    if (selectedProject != null) {
        BackHandler { selectedProjectId = null }
        Project360Workspace(
            project = selectedProject,
            state = state,
            viewModel = viewModel,
            onBack = { selectedProjectId = null }
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ApexModuleTopBar(
            title = "Apex Project Manager",
            subtitle = "${state.metrics.activeProjects} active • ${state.metrics.openTasks} open tasks • ${"%.1f".format(state.metrics.totalBillableHours)}h logged",
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = { showAddProject = true },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("project_add_button")
                ) {
                    Icon(Icons.Default.AddCircle, contentDescription = "Create Project", tint = apexColors.cyanAccent)
                }
            }
        )

        // Running Global Work Timer Banner
        state.activeTimer?.let { timer ->
            ApexSurfaceCard(
                accentBorder = apexColors.success,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Timer Running • ${timer.projectName}", style = MaterialTheme.typography.titleSmall, color = apexColors.success)
                        Text(
                            "${BusinessCalculations.formatDurationHms(timer.elapsedSeconds)} • ${timer.workCategory}",
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily)
                        )
                    }
                    Button(onClick = { viewModel.stopAndSaveWorkTimer() }) {
                        Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Stop & Log")
                    }
                }
            }
        }

        OutlinedTextField(
            value = projectQuery,
            onValueChange = { projectQuery = it },
            placeholder = { Text("Search projects, clients, or tech stack...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .testTag("project_search_input")
        )

        val statusFilters = listOf("All", "Development", "Testing", "Client Review", "Completed", "On Hold")
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(statusFilters) { status ->
                FilterChip(
                    selected = statusFilter == status,
                    onClick = { statusFilter = status },
                    label = { Text(status) },
                    modifier = Modifier.testTag("project_filter_${status.lowercase().replace(" ", "_")}")
                )
            }
        }

        val filteredProjects = state.projects.filter { project ->
            val clientName = state.clients.firstOrNull { it.id == project.clientId }?.companyName.orEmpty()
            val matchesStatus = statusFilter == "All" || project.status.equals(statusFilter, ignoreCase = true)
            val matchesQuery = projectQuery.isBlank() ||
                project.name.contains(projectQuery, ignoreCase = true) ||
                project.techStack.contains(projectQuery, ignoreCase = true) ||
                project.projectType.contains(projectQuery, ignoreCase = true) ||
                clientName.contains(projectQuery, ignoreCase = true)
            matchesStatus && matchesQuery
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (filteredProjects.isEmpty()) {
                item {
                    ApexEmptyState(
                        icon = Icons.Default.Workspaces,
                        title = if (state.projects.isEmpty()) "No software projects yet" else "No matching projects",
                        description = if (state.projects.isEmpty()) {
                            "Create a project linked to any CRM client to unlock Kanban boards, live work timers, change requests, milestones, and economic profitability."
                        } else {
                            "Try clearing the search text or selecting All statuses to view your full project portfolio."
                        },
                        actionLabel = if (state.projects.isEmpty()) "Create Project" else "Show All",
                        onAction = {
                            if (state.projects.isEmpty()) showAddProject = true else {
                                projectQuery = ""
                                statusFilter = "All"
                            }
                        }
                    )
                }
            } else {
                items(filteredProjects, key = { it.id }) { project ->
                    val clientName = state.clients.firstOrNull { it.id == project.clientId }?.companyName ?: "Client"
                    val projectTasks = state.tasks.filter { it.projectId == project.id }
                    val doneTasks = projectTasks.count { it.kanbanColumn == "Done" }
                    val openBugs = state.bugs.count { it.projectId == project.id && it.status !in listOf("Closed", "Duplicate") }
                    val crCount = state.changeRequests.count { it.projectId == project.id }
                    val progress = if (projectTasks.isEmpty()) 0f else doneTasks.toFloat() / projectTasks.size.toFloat()

                    ApexSurfaceCard(
                        onClick = { selectedProjectId = project.id },
                        modifier = Modifier.fillMaxWidth().testTag("project_card_${project.id}")
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(project.name, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "$clientName • ${project.projectType}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                ApexStatusChip(project.status, statusColorFor(project.status))
                                ApexDeleteIconButton(
                                    contentDescription = "Delete project ${project.name}",
                                    tag = "delete_project_${project.id}",
                                    onClick = {
                                        pendingDelete = PendingDeleteTarget("Project", project.name) {
                                            viewModel.deleteProject(project)
                                        }
                                    }
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(project.techStack, style = MaterialTheme.typography.labelSmall, color = apexColors.cyanAccent)
                        Spacer(Modifier.height(10.dp))
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier.fillMaxWidth(),
                            color = apexColors.cyanAccent,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                "Tasks: $doneTasks/${projectTasks.size} • Bugs: $openBugs • CRs: $crCount",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                formatInrFromPaise(project.contractValuePaise, currency, masked),
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = apexColors.success
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddProject) {
        AddProjectDialog(
            clients = state.clients,
            onDismiss = { showAddProject = false },
            onSave = { cid, name, type, stack, contract, estCost, target, desc ->
                viewModel.addProject(cid, name, type, stack, contract, estCost, target, desc)
                showAddProject = false
            }
        )
    }

    ApexDeleteConfirmDialog(target = pendingDelete, onDismiss = { pendingDelete = null })
}

@Composable
private fun Project360Workspace(
    project: ProjectEntity,
    state: ApexStudioUiState,
    viewModel: ApexStudioViewModel,
    onBack: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    var showAddTask by remember { mutableStateOf(false) }
    var showAddBug by remember { mutableStateOf(false) }
    var showAddMilestone by remember { mutableStateOf(false) }
    var showAddCr by remember { mutableStateOf(false) }
    var showManualTime by remember { mutableStateOf(false) }
    var showAddSprint by remember { mutableStateOf(false) }
    var showAddTestCase by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<PendingDeleteTarget?>(null) }

    val context = LocalContext.current
    val apexColors = LocalApexColors.current
    val currency = state.activeCompany?.currency ?: "INR"
    val masked = state.settings.maskFinancials

    val client = state.clients.firstOrNull { it.id == project.clientId }
    val tasks = state.tasks.filter { it.projectId == project.id }
    val sprints = state.sprints.filter { it.projectId == project.id }
    val testCases = state.testCases.filter { it.projectId == project.id }
    val bugs = state.bugs.filter { it.projectId == project.id }
    val milestones = state.milestones.filter { it.projectId == project.id }
    val crs = state.changeRequests.filter { it.projectId == project.id }
    val timesheets = state.timesheets.filter { it.projectId == project.id }
    val invoices = state.invoices.filter { it.projectId == project.id && it.status != "Cancelled" }
    val expenses = state.expenses.filter { it.projectId == project.id }

    val approvedCrPaise = crs.filter { it.status in listOf("Approved", "Implemented") }.sumOf { it.additionalCostPaise }
    val loggedHours = tasks.sumOf { it.actualHours } + (timesheets.sumOf { it.durationMinutes } / 60.0)
    val profit = BusinessCalculations.calculateProjectProfitability(
        baseContractPaise = project.contractValuePaise,
        approvedChangeRequestsPaise = approvedCrPaise,
        invoicedPaise = invoices.sumOf { it.totalPaise },
        cashCollectedPaise = invoices.sumOf { it.paidPaise },
        directExpensesPaise = expenses.sumOf { it.amountPaise + it.taxPaise },
        totalLoggedHours = loggedHours
    )
    val sprintVelocity = BusinessCalculations.calculateSprintVelocity(
        sprints.map { Triple(it.status, it.storyPointsPlanned, it.storyPointsCompleted) }
    )
    val qaSummary = BusinessCalculations.calculateQaSummary(testCases.map { it.status })

    val kanbanColumns = listOf("Backlog", "To Do", "In Progress", "Code Review", "Testing", "Done")

    Column(modifier = Modifier.fillMaxSize()) {
        ApexModuleTopBar(
            title = project.name,
            subtitle = "${client?.companyName ?: "Client"} • ${project.status}",
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = {
                        ApexPdfPrintEngine.printProjectStatusReport(
                            context = context,
                            project = project,
                            company = state.activeCompany,
                            client = client,
                            tasks = tasks,
                            milestones = milestones,
                            bugs = bugs,
                            sprints = sprints,
                            qaSummary = qaSummary,
                            profitability = profit
                        )
                    },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("project360_print_pdf")
                ) {
                    Icon(Icons.Default.Print, contentDescription = "Print Project Status PDF", tint = apexColors.violetAccent)
                }
                IconButton(
                    onClick = {
                        when (tab) {
                            1 -> showAddTask = true
                            2 -> showAddSprint = true
                            3 -> showAddTestCase = true
                            4 -> showManualTime = true
                            5 -> showAddCr = true
                            6 -> showAddMilestone = true
                            7 -> showAddBug = true
                            else -> showAddTask = true
                        }
                    },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("project360_add_button")
                ) {
                    Icon(Icons.Default.AddCircle, contentDescription = "Add item", tint = apexColors.cyanAccent)
                }
            }
        )

        ApexTabRow(
            tabs = listOf(
                "Profitability",
                "Kanban (${tasks.size})",
                "Sprints (${sprints.size})",
                "QA Tests (${testCases.size})",
                "Timesheets (${timesheets.size})",
                "Change Req (${crs.size})",
                "Milestones (${milestones.size})",
                "Bugs (${bugs.size})"
            ),
            selectedIndex = tab,
            onSelect = { tab = it }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (tab) {
                0 -> {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ApexKpiCard(
                                label = "Approved Scope",
                                value = formatInrFromPaise(profit.totalApprovedScopePaise, currency, masked),
                                subtitle = "CRs: +${formatInrFromPaise(profit.approvedChangeRequestsPaise, currency, masked)}",
                                icon = Icons.Default.AssignmentTurnedIn,
                                accentColor = apexColors.cyanAccent,
                                modifier = Modifier.weight(1f)
                            )
                            ApexKpiCard(
                                label = "Economic Margin",
                                value = formatInrFromPaise(profit.economicContributionPaise, currency, masked),
                                subtitle = "Realized/hr: ${formatInrFromPaise(profit.effectiveHourlyRatePaise, currency, masked)}",
                                icon = Icons.AutoMirrored.Filled.TrendingUp,
                                accentColor = if (profit.economicContributionPaise >= 0) apexColors.success else apexColors.error,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    item {
                        ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Text("Deterministic Project Profitability", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(8.dp))
                            ProfitRow("Base Contract Value", formatInrFromPaise(profit.baseContractPaise, currency, masked))
                            ProfitRow("Approved Change Requests", formatInrFromPaise(profit.approvedChangeRequestsPaise, currency, masked))
                            ProfitRow("Invoiced Revenue", formatInrFromPaise(profit.invoicedPaise, currency, masked))
                            ProfitRow("Cash Collected", formatInrFromPaise(profit.cashCollectedPaise, currency, masked))
                            ProfitRow("Direct Project Expenses", formatInrFromPaise(profit.directExpensesPaise, currency, masked))
                            ProfitRow("Internal Labor (${"%.1f".format(profit.totalLoggedHours)}h @ ₹1,500/h)", formatInrFromPaise(profit.internalLaborCostPaise, currency, masked))
                            HorizontalDivider(modifier = Modifier.padding(vertical = 6.dp))
                            ProfitRow("Gross Cash Contribution", formatInrFromPaise(profit.grossCashContributionPaise, currency, masked))
                            ProfitRow("Economic Contribution (After Labor)", formatInrFromPaise(profit.economicContributionPaise, currency, masked))
                        }
                    }
                    item {
                        ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Text("Project Lifecycle", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(8.dp))
                            ApexDropdownSelector(
                                label = "Status",
                                options = listOf("Approved", "Planning", "Design", "Development", "Testing", "Client Review", "Deployment", "Completed", "Maintenance", "On Hold"),
                                selected = project.status,
                                onSelected = { viewModel.updateProjectStatus(project, it) }
                            )
                            if (project.description.isNotBlank()) {
                                Spacer(Modifier.height(8.dp))
                                Text(project.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }

                1 -> {
                    if (tasks.isEmpty()) {
                        item {
                            ApexEmptyState(
                                icon = Icons.Default.ViewKanban,
                                title = "No tasks on board",
                                description = "Create engineering tasks, move them across Kanban stages, and log actual billable hours.",
                                actionLabel = "Add Task",
                                onAction = { showAddTask = true }
                            )
                        }
                    } else {
                        items(tasks, key = { it.id }) { task ->
                            ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(task.title, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "${task.taskType} • ${task.assignee} • ${task.actualHours}h / ${task.estimatedHours}h",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    ApexStatusChip(task.kanbanColumn, statusColorFor(task.kanbanColumn))
                                }
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    val idx = kanbanColumns.indexOf(task.kanbanColumn)
                                    if (idx in 0 until kanbanColumns.lastIndex) {
                                        Button(
                                            onClick = { viewModel.moveTaskColumn(task, kanbanColumns[idx + 1]) },
                                            modifier = Modifier.weight(1f)
                                        ) { Text("Move -> ${kanbanColumns[idx + 1]}") }
                                    }
                                    OutlinedButton(onClick = { viewModel.logTaskHours(task, 1.0) }) { Text("+1h") }
                                    ApexDeleteIconButton(
                                        contentDescription = "Delete task ${task.title}",
                                        tag = "delete_task_${task.id}",
                                        onClick = {
                                            pendingDelete = PendingDeleteTarget("Task", task.title) {
                                                viewModel.deleteTask(task)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                2 -> {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ApexKpiCard(
                                label = "Avg Velocity",
                                value = "${"%.1f".format(sprintVelocity.averageVelocityPoints)} pts",
                                subtitle = "${sprintVelocity.completedSprintsCount} completed sprints",
                                icon = Icons.Default.Speed,
                                accentColor = apexColors.cyanAccent,
                                modifier = Modifier.weight(1f)
                            )
                            ApexKpiCard(
                                label = "Sprint Delivery",
                                value = "${sprintVelocity.completionRatePercent}%",
                                subtitle = "${sprintVelocity.totalCompletedPoints}/${sprintVelocity.totalPlannedPoints} story pts",
                                icon = Icons.Default.TrackChanges,
                                accentColor = apexColors.violetAccent,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    if (sprints.isEmpty()) {
                        item {
                            ApexEmptyState(
                                icon = Icons.AutoMirrored.Filled.DirectionsRun,
                                title = "No agile sprints planned",
                                description = "Plan time-boxed sprints with story-point goals to track historical delivery velocity without conflating story points with hours.",
                                actionLabel = "Create Sprint",
                                onAction = { showAddSprint = true }
                            )
                        }
                    } else {
                        items(sprints, key = { it.id }) { sprint ->
                            val pct = if (sprint.storyPointsPlanned > 0) {
                                (sprint.storyPointsCompleted.toFloat() / sprint.storyPointsPlanned.toFloat()).coerceIn(0f, 1f)
                            } else 0f
                            ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(sprint.name, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "${sprint.startDate} to ${sprint.endDate}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        ApexStatusChip(sprint.status, statusColorFor(sprint.status))
                                        ApexDeleteIconButton(
                                            contentDescription = "Delete sprint ${sprint.name}",
                                            tag = "delete_sprint_${sprint.id}",
                                            onClick = {
                                                pendingDelete = PendingDeleteTarget("Sprint", sprint.name) {
                                                    viewModel.deleteSprint(sprint)
                                                }
                                            }
                                        )
                                    }
                                }
                                if (sprint.goal.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text("Goal: ${sprint.goal}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(Modifier.height(8.dp))
                                LinearProgressIndicator(
                                    progress = { pct },
                                    modifier = Modifier.fillMaxWidth(),
                                    color = apexColors.cyanAccent,
                                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                                )
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "Story Points: ${sprint.storyPointsCompleted} / ${sprint.storyPointsPlanned}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = apexColors.cyanAccent
                                )
                                if (sprint.status != "Completed") {
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        if (sprint.status == "Planned") {
                                            OutlinedButton(
                                                onClick = { viewModel.updateSprintProgress(sprint, sprint.storyPointsCompleted, "Active") }
                                            ) { Text("Start") }
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                val nextPts = (sprint.storyPointsCompleted + 2).coerceAtMost(sprint.storyPointsPlanned.coerceAtLeast(sprint.storyPointsCompleted + 2))
                                                viewModel.updateSprintProgress(sprint, nextPts, if (sprint.status == "Planned") "Active" else sprint.status)
                                            }
                                        ) { Text("+2 pts") }
                                        Button(
                                            onClick = { viewModel.updateSprintProgress(sprint, sprint.storyPointsCompleted, "Completed") }
                                        ) { Text("Complete") }
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> {
                    item {
                        ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("QA Verification Suite", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Passed: ${qaSummary.passedCount} • Failed: ${qaSummary.failedCount} • Blocked: ${qaSummary.blockedCount} • Untested: ${qaSummary.untestedCount}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                ApexStatusChip(
                                    "${qaSummary.passRatePercent}% Pass",
                                    when {
                                        qaSummary.failedCount > 0 -> apexColors.error
                                        qaSummary.passedCount > 0 -> apexColors.success
                                        else -> apexColors.textMuted
                                    }
                                )
                            }
                        }
                    }
                    if (testCases.isEmpty()) {
                        item {
                            ApexEmptyState(
                                icon = Icons.AutoMirrored.Filled.FactCheck,
                                title = "No QA test cases defined",
                                description = "Document module test cases and expected results to verify release readiness before production deployment.",
                                actionLabel = "Add Test Case",
                                onAction = { showAddTestCase = true }
                            )
                        }
                    } else {
                        items(testCases, key = { it.id }) { tc ->
                            val chipColor = when (tc.status) {
                                "Passed" -> apexColors.success
                                "Failed" -> apexColors.error
                                "Blocked" -> apexColors.warning
                                else -> apexColors.textMuted
                            }
                            ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(tc.moduleName, style = MaterialTheme.typography.labelSmall, color = apexColors.cyanAccent)
                                        Text(tc.title, style = MaterialTheme.typography.titleMedium)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        ApexStatusChip(tc.status, chipColor)
                                        ApexDeleteIconButton(
                                            contentDescription = "Delete QA test case ${tc.title}",
                                            tag = "delete_testcase_${tc.id}",
                                            onClick = {
                                                pendingDelete = PendingDeleteTarget("QA Test Case", tc.title) {
                                                    viewModel.deleteTestCase(tc)
                                                }
                                            }
                                        )
                                    }
                                }
                                if (tc.expectedResult.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text("Expected: ${tc.expectedResult}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    FilterChip(
                                        selected = tc.status == "Passed",
                                        onClick = { viewModel.updateTestCaseStatus(tc, "Passed") },
                                        label = { Text("Pass") }
                                    )
                                    FilterChip(
                                        selected = tc.status == "Failed",
                                        onClick = { viewModel.updateTestCaseStatus(tc, "Failed") },
                                        label = { Text("Fail") }
                                    )
                                    FilterChip(
                                        selected = tc.status == "Blocked",
                                        onClick = { viewModel.updateTestCaseStatus(tc, "Blocked") },
                                        label = { Text("Block") }
                                    )
                                }
                            }
                        }
                    }
                }

                4 -> {
                    item {
                        var workCategory by remember { mutableStateOf("Development") }
                        var timerNote by remember { mutableStateOf("") }
                        var isBillable by remember { mutableStateOf(true) }
                        val timer = state.activeTimer
                        val isThisProjectRunning = timer?.projectId == project.id

                        ApexSurfaceCard(
                            accentBorder = if (isThisProjectRunning) apexColors.success else apexColors.cyanAccent.copy(alpha = 0.35f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Live Work Timer", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(8.dp))
                            if (timer != null && timer.projectId == project.id) {
                                Text(
                                    BusinessCalculations.formatDurationHms(timer.elapsedSeconds),
                                    style = MaterialTheme.typography.displaySmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = apexColors.success
                                )
                                Text("${timer.workCategory} • ${timer.description}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(10.dp))
                                Button(
                                    onClick = { viewModel.stopAndSaveWorkTimer() },
                                    modifier = Modifier.fillMaxWidth().testTag("stop_work_timer_button")
                                ) {
                                    Icon(Icons.Default.Stop, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Stop & Save Timesheet Entry")
                                }
                            } else {
                                ApexDropdownSelector("Work Category", listOf("Development", "Design", "Testing", "Meeting", "Deployment", "Support"), workCategory, { workCategory = it })
                                Spacer(Modifier.height(8.dp))
                                OutlinedTextField(
                                    value = timerNote,
                                    onValueChange = { timerNote = it },
                                    label = { Text("What are you working on?") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth()
                                )
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    FilterChip(selected = isBillable, onClick = { isBillable = !isBillable }, label = { Text(if (isBillable) "Billable" else "Non-billable") })
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(onClick = { showManualTime = true }) { Text("Manual Entry") }
                                        Button(
                                            onClick = { viewModel.startWorkTimer(project, workCategory, timerNote, isBillable) },
                                            modifier = Modifier.testTag("start_work_timer_button")
                                        ) {
                                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Start")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (timesheets.isEmpty()) {
                        item {
                            ApexEmptyState(
                                icon = Icons.Default.Timer,
                                title = "No timesheet entries logged",
                                description = "Start the live timer above or add a manual entry to calculate real project labor cost and realized hourly rate."
                            )
                        }
                    } else {
                        items(timesheets, key = { it.id }) { ts ->
                            ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${ts.workCategory} • ${ts.workDate}", style = MaterialTheme.typography.titleSmall)
                                        Text(ts.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text("${ts.durationMinutes} min", style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily), color = apexColors.cyanAccent)
                                            ApexStatusChip(if (ts.isBillable) "Billable" else "Internal", if (ts.isBillable) apexColors.success else apexColors.textMuted)
                                        }
                                        ApexDeleteIconButton(
                                            contentDescription = "Delete timesheet entry",
                                            tag = "delete_timesheet_${ts.id}",
                                            onClick = {
                                                pendingDelete = PendingDeleteTarget("Timesheet Entry", "${ts.workCategory} (${ts.durationMinutes} min)") {
                                                    viewModel.deleteTimesheet(ts)
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                5 -> {
                    if (crs.isEmpty()) {
                        item {
                            ApexEmptyState(
                                icon = Icons.Default.ChangeCircle,
                                title = "No scope change requests",
                                description = "Track out-of-scope client requests separately so unapproved changes never dilute your base contract margin.",
                                actionLabel = "New Change Request",
                                onAction = { showAddCr = true }
                            )
                        }
                    } else {
                        items(crs, key = { it.id }) { cr ->
                            ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(cr.crNumber, style = MaterialTheme.typography.labelMedium, color = apexColors.cyanAccent)
                                        Text(cr.title, style = MaterialTheme.typography.titleMedium)
                                        Text("+${cr.additionalHours}h • +${formatInrFromPaise(cr.additionalCostPaise, currency, masked)}", style = MaterialTheme.typography.labelSmall, color = apexColors.success)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        ApexStatusChip(cr.status, statusColorFor(cr.status))
                                        ApexDeleteIconButton(
                                            contentDescription = "Delete change request ${cr.crNumber}",
                                            tag = "delete_cr_${cr.id}",
                                            onClick = {
                                                pendingDelete = PendingDeleteTarget("Change Request", "${cr.crNumber}: ${cr.title}") {
                                                    viewModel.deleteChangeRequest(cr)
                                                }
                                            }
                                        )
                                    }
                                }
                                if (cr.impactAnalysis.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text("Impact: ${cr.impactAnalysis}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (cr.status !in listOf("Approved", "Implemented", "Rejected")) {
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(onClick = { viewModel.updateChangeRequestStatus(cr, "Rejected") }) { Text("Reject") }
                                        Button(onClick = { viewModel.updateChangeRequestStatus(cr, "Approved") }) { Text("Approve Scope") }
                                    }
                                }
                            }
                        }
                    }
                }

                6 -> {
                    if (milestones.isEmpty()) {
                        item {
                            ApexEmptyState(
                                icon = Icons.Default.Flag,
                                title = "No milestones defined",
                                description = "Track billable project milestones and issue linked GST invoices upon client approval.",
                                actionLabel = "Add Milestone",
                                onAction = { showAddMilestone = true }
                            )
                        }
                    } else {
                        items(milestones, key = { it.id }) { ms ->
                            ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Checkbox(
                                            checked = ms.isCompleted,
                                            onCheckedChange = { viewModel.toggleMilestoneCompleted(ms) }
                                        )
                                        Column {
                                            Text(ms.title, style = MaterialTheme.typography.titleMedium)
                                            Text("Target: ${ms.targetDate}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(formatInrFromPaise(ms.amountPaise, currency, masked), style = MaterialTheme.typography.labelMedium, color = apexColors.success)
                                            if (ms.billedInvoiceId != null) {
                                                Spacer(Modifier.height(4.dp))
                                                ApexStatusChip("Billed", apexColors.success)
                                            }
                                        }
                                        ApexDeleteIconButton(
                                            contentDescription = "Delete milestone ${ms.title}",
                                            tag = "delete_milestone_${ms.id}",
                                            onClick = {
                                                pendingDelete = PendingDeleteTarget("Milestone", ms.title) {
                                                    viewModel.deleteMilestone(ms)
                                                }
                                            }
                                        )
                                    }
                                }
                                if (ms.isCompleted && ms.billedInvoiceId == null && ms.amountPaise > 0L) {
                                    Spacer(Modifier.height(8.dp))
                                    OutlinedButton(
                                        onClick = { viewModel.billMilestoneToInvoice(project, ms) },
                                        modifier = Modifier.testTag("bill_milestone_${ms.id}")
                                    ) {
                                        Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Issue Milestone Invoice")
                                    }
                                }
                            }
                        }
                    }
                }

                7 -> {
                    if (bugs.isEmpty()) {
                        item {
                            ApexEmptyState(
                                icon = Icons.Default.BugReport,
                                title = "No bugs logged",
                                description = "Track defects by severity, environment, module, and reproduction steps.",
                                actionLabel = "Log Bug",
                                onAction = { showAddBug = true }
                            )
                        }
                    } else {
                        items(bugs, key = { it.id }) { bug ->
                            ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(bug.title, style = MaterialTheme.typography.titleMedium)
                                        Text("${bug.moduleName} • ${bug.environment} • Severity: ${bug.severity}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        ApexStatusChip(bug.status, statusColorFor(bug.status))
                                        ApexDeleteIconButton(
                                            contentDescription = "Delete bug ${bug.title}",
                                            tag = "delete_bug_${bug.id}",
                                            onClick = {
                                                pendingDelete = PendingDeleteTarget("Bug", bug.title) {
                                                    viewModel.deleteBug(bug)
                                                }
                                            }
                                        )
                                    }
                                }
                                if (bug.status != "Closed") {
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(onClick = { viewModel.updateBugStatus(bug, "Fixed") }) { Text("Mark Fixed") }
                                        Button(onClick = { viewModel.updateBugStatus(bug, "Closed") }) { Text("Close") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    ApexDeleteConfirmDialog(target = pendingDelete, onDismiss = { pendingDelete = null })

    if (showAddTask) {
        var title by remember { mutableStateOf("") }
        var type by remember { mutableStateOf("Feature") }
        var priority by remember { mutableStateOf("Medium") }
        var est by remember { mutableStateOf("4") }
        AlertDialog(
            onDismissRequest = { showAddTask = false },
            title = { Text("New Project Task") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Task Title *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    ApexDropdownSelector("Task Type", listOf("Feature", "Bug", "Design", "Testing", "Deployment", "Documentation"), type, { type = it })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ApexDropdownSelector("Priority", listOf("Low", "Medium", "High", "Critical"), priority, { priority = it }, Modifier.weight(1f))
                        OutlinedTextField(value = est, onValueChange = { est = it }, label = { Text("Est. Hrs") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addTask(project.id, title, type, priority, est.toDoubleOrNull() ?: 4.0, "Owner")
                        showAddTask = false
                    },
                    enabled = title.isNotBlank()
                ) { Text("Add Task") }
            },
            dismissButton = { TextButton(onClick = { showAddTask = false }) { Text("Cancel") } }
        )
    }

    if (showManualTime) {
        var cat by remember { mutableStateOf("Development") }
        var mins by remember { mutableStateOf("60") }
        var desc by remember { mutableStateOf("") }
        var billable by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showManualTime = false },
            title = { Text("Manual Timesheet Entry") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ApexDropdownSelector("Category", listOf("Development", "Design", "Testing", "Meeting", "Deployment", "Support"), cat, { cat = it })
                    OutlinedTextField(value = mins, onValueChange = { mins = it }, label = { Text("Duration (Minutes) *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Work Description") }, modifier = Modifier.fillMaxWidth())
                    FilterChip(selected = billable, onClick = { billable = !billable }, label = { Text(if (billable) "Billable Time" else "Non-Billable Internal") })
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addManualTimesheet(project.id, cat, mins.toIntOrNull() ?: 0, billable, desc)
                        showManualTime = false
                    },
                    enabled = (mins.toIntOrNull() ?: 0) > 0
                ) { Text("Log Time") }
            },
            dismissButton = { TextButton(onClick = { showManualTime = false }) { Text("Cancel") } }
        )
    }

    if (showAddCr) {
        var title by remember { mutableStateOf("") }
        var reason by remember { mutableStateOf("") }
        var impact by remember { mutableStateOf("") }
        var hrs by remember { mutableStateOf("8") }
        var cost by remember { mutableStateOf("15000") }
        AlertDialog(
            onDismissRequest = { showAddCr = false },
            title = { Text("New Change Request") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Requested Change *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Client Reason") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = impact, onValueChange = { impact = it }, label = { Text("Timeline / Tech Impact") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = hrs, onValueChange = { hrs = it }, label = { Text("Addl. Hrs") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = cost, onValueChange = { cost = it }, label = { Text("Addl. Cost") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addChangeRequest(project.id, title, reason, impact, hrs.toDoubleOrNull() ?: 0.0, cost.toDoubleOrNull() ?: 0.0)
                        showAddCr = false
                    },
                    enabled = title.isNotBlank()
                ) { Text("Create CR") }
            },
            dismissButton = { TextButton(onClick = { showAddCr = false }) { Text("Cancel") } }
        )
    }

    if (showAddBug) {
        var title by remember { mutableStateOf("") }
        var severity by remember { mutableStateOf("High") }
        var module by remember { mutableStateOf("API") }
        var steps by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddBug = false },
            title = { Text("Log Project Bug") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Bug Summary *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    ApexDropdownSelector("Severity", listOf("Low", "Medium", "High", "Critical"), severity, { severity = it })
                    OutlinedTextField(value = module, onValueChange = { module = it }, label = { Text("Module") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = steps, onValueChange = { steps = it }, label = { Text("Steps to Reproduce") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addBug(project.id, title, severity, module, steps)
                        showAddBug = false
                    },
                    enabled = title.isNotBlank()
                ) { Text("Log Bug") }
            },
            dismissButton = { TextButton(onClick = { showAddBug = false }) { Text("Cancel") } }
        )
    }

    if (showAddMilestone) {
        var title by remember { mutableStateOf("") }
        var date by remember { mutableStateOf("") }
        var amount by remember { mutableStateOf("50000") }
        AlertDialog(
            onDismissRequest = { showAddMilestone = false },
            title = { Text("Add Billable Milestone") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Milestone Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Target Date (DD-MM-YYYY)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text("Billable Amount") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addMilestone(project.id, title, date, amount.toDoubleOrNull() ?: 0.0)
                        showAddMilestone = false
                    },
                    enabled = title.isNotBlank()
                ) { Text("Add") }
            },
            dismissButton = { TextButton(onClick = { showAddMilestone = false }) { Text("Cancel") } }
        )
    }

    if (showAddSprint) {
        var name by remember { mutableStateOf("Sprint ${sprints.size + 1}") }
        var goal by remember { mutableStateOf("") }
        var startDate by remember { mutableStateOf("") }
        var endDate by remember { mutableStateOf("") }
        var plannedPts by remember { mutableStateOf("20") }
        AlertDialog(
            onDismissRequest = { showAddSprint = false },
            title = { Text("Create Agile Sprint") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Sprint Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = goal, onValueChange = { goal = it }, label = { Text("Sprint Goal") }, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = startDate, onValueChange = { startDate = it }, label = { Text("Start Date") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = endDate, onValueChange = { endDate = it }, label = { Text("End Date") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = plannedPts, onValueChange = { plannedPts = it }, label = { Text("Planned Story Points") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addSprint(project.id, name, goal, startDate, endDate, plannedPts.toIntOrNull() ?: 0)
                        showAddSprint = false
                    },
                    enabled = name.isNotBlank()
                ) { Text("Create Sprint") }
            },
            dismissButton = { TextButton(onClick = { showAddSprint = false }) { Text("Cancel") } }
        )
    }

    if (showAddTestCase) {
        var moduleName by remember { mutableStateOf("Auth") }
        var title by remember { mutableStateOf("") }
        var expected by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddTestCase = false },
            title = { Text("Add QA Test Case") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = moduleName, onValueChange = { moduleName = it }, label = { Text("Module / Feature") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Test Scenario *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = expected, onValueChange = { expected = it }, label = { Text("Expected Result") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addTestCase(project.id, moduleName, title, expected)
                        showAddTestCase = false
                    },
                    enabled = title.isNotBlank()
                ) { Text("Save Case") }
            },
            dismissButton = { TextButton(onClick = { showAddTestCase = false }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ProfitRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily))
    }
}

@Composable
fun AddProjectDialog(
    clients: List<ClientEntity>,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, Double, Double, String, String) -> Unit
) {
    var selectedClient by remember { mutableStateOf(clients.firstOrNull()?.companyName ?: "") }
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf("Mobile Application") }
    var stack by remember { mutableStateOf("Kotlin, Jetpack Compose, PHP, MySQL") }
    var contract by remember { mutableStateOf("150000") }
    var estCost by remember { mutableStateOf("60000") }
    var target by remember { mutableStateOf("") }
    var desc by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Software Project") },
        text = {
            if (clients.isEmpty()) {
                Text("Add a client in Apex CRM first so this project links to an authoritative client record.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ApexDropdownSelector("Client *", clients.map { it.companyName }, selectedClient, { selectedClient = it })
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Project Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    ApexDropdownSelector("Type", listOf("Mobile Application", "Website", "SaaS", "ERP", "CRM", "API", "Maintenance"), type, { type = it })
                    OutlinedTextField(value = stack, onValueChange = { stack = it }, label = { Text("Technology Stack") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = contract, onValueChange = { contract = it }, label = { Text("Contract Value") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = estCost, onValueChange = { estCost = it }, label = { Text("Est. Cost") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Scope Summary") }, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            if (clients.isNotEmpty()) {
                Button(
                    onClick = {
                        val cid = clients.firstOrNull { it.companyName == selectedClient }?.id.orEmpty()
                        onSave(cid, name, type, stack, contract.toDoubleOrNull() ?: 0.0, estCost.toDoubleOrNull() ?: 0.0, target, desc)
                    },
                    enabled = name.isNotBlank() && selectedClient.isNotBlank()
                ) { Text("Create") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
