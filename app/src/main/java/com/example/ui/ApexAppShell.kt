package com.example.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ui.components.ApexDropdownSelector
import com.example.ui.components.ApexStatusChip
import com.example.ui.components.ApexSurfaceCard
import com.example.ui.screens.*
import com.example.ui.theme.ApexBusinessStudioTheme
import com.example.ui.theme.LocalApexColors
import com.example.viewmodel.ApexStudioUiState
import com.example.viewmodel.ApexStudioViewModel

private data class BottomNavTab(
    val route: String,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ApexAppShell(viewModel: ApexStudioViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(state.toastMessage) {
        val msg = state.toastMessage
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearToast()
        }
    }

    ApexBusinessStudioTheme(themeMode = state.settings.themeMode) {
        if (!state.isReady) {
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            return@ApexBusinessStudioTheme
        }

        if (!state.settings.onboardingCompleted || state.activeCompany == null) {
            OnboardingScreen(
                onComplete = { name, brand, gstin, city, st, curr, fy, prefix, upi, url, theme ->
                    viewModel.completeOnboarding(name, brand, gstin, city, st, curr, fy, prefix, upi, url, theme)
                }
            )
            return@ApexBusinessStudioTheme
        }

        val navController = rememberNavController()
        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = backStackEntry?.destination?.route ?: "home"

        var showQuickAddSheet by remember { mutableStateOf(false) }
        var showCompanySwitcher by remember { mutableStateOf(false) }
        var showCommandPalette by remember { mutableStateOf(false) }
        var pendingAiPrompt by remember { mutableStateOf<String?>(null) }

        // Quick-add modal dialog triggers
        var quickAddType by remember { mutableStateOf<String?>(null) }

        val bottomTabs = listOf(
            BottomNavTab("home", "Home", Icons.Filled.Dashboard, Icons.Outlined.Dashboard),
            BottomNavTab("clients", "Clients", Icons.Filled.People, Icons.Outlined.People),
            BottomNavTab("quick_add", "Add", Icons.Filled.AddCircle, Icons.Outlined.AddCircle),
            BottomNavTab("projects", "Projects", Icons.Filled.Workspaces, Icons.Outlined.Workspaces),
            BottomNavTab("workspace", "Workspace", Icons.Filled.GridView, Icons.Outlined.GridView)
        )

        val navigateTo: (String) -> Unit = { route ->
            if (route == "quick_add") {
                showQuickAddSheet = true
            } else {
                navController.navigate(route) {
                    launchSingleTop = true
                }
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp

            Scaffold(
                modifier = Modifier.fillMaxSize(),
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    if (!useNavRail) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            bottomTabs.forEach { tab ->
                                val isSelected = currentRoute == tab.route
                                NavigationBarItem(
                                    selected = isSelected,
                                    onClick = { navigateTo(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label, maxLines = 1) },
                                    modifier = Modifier.testTag("nav_${tab.route}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (useNavRail) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface
                        ) {
                            Spacer(Modifier.height(12.dp))
                            bottomTabs.forEach { tab ->
                                val isSelected = currentRoute == tab.route
                                NavigationRailItem(
                                    selected = isSelected,
                                    onClick = { navigateTo(tab.route) },
                                    icon = {
                                        Icon(
                                            imageVector = if (isSelected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = tab.label
                                        )
                                    },
                                    label = { Text(tab.label, maxLines = 1) },
                                    modifier = Modifier.testTag("nav_${tab.route}")
                                )
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = "home",
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                    ) {
                        composable("home") {
                            DashboardScreen(
                                state = state,
                                onOpenCompanySwitcher = { showCompanySwitcher = true },
                                onOpenSearchPalette = { showCommandPalette = true },
                                onNavigateRoute = navigateTo,
                                onToggleMaskFinancials = { viewModel.setMaskFinancials(it) },
                                onStopTimer = { viewModel.stopAndSaveWorkTimer() }
                            )
                        }
                        composable("clients") {
                            CrmScreen(state = state, viewModel = viewModel)
                        }
                        composable("projects") {
                            ProjectsScreen(state = state, viewModel = viewModel)
                        }
                        composable("workspace") {
                            WorkspaceHubScreen(state = state, onNavigateRoute = navigateTo)
                        }
                        composable("business_hub") {
                            BusinessHubScreen(
                                state = state,
                                viewModel = viewModel,
                                onOpenInvoiceStudio = { navigateTo("invoice_studio") },
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable("invoice_studio") {
                            InvoiceStudioScreen(
                                state = state,
                                viewModel = viewModel,
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable("server_manager") {
                            InfrastructureScreen(state = state, viewModel = viewModel, initialTab = 0, onBack = { navController.popBackStack() })
                        }
                        composable("website_monitor") {
                            InfrastructureScreen(state = state, viewModel = viewModel, initialTab = 1, onBack = { navController.popBackStack() })
                        }
                        composable("code_studio") {
                            CodeStudioScreen(
                                state = state,
                                viewModel = viewModel,
                                onAskAiCodeReview = { prompt ->
                                    pendingAiPrompt = prompt
                                    navigateTo("ai_assistant")
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable("knowledge_base") {
                            KnowledgeBaseScreen(state = state, viewModel = viewModel, onBack = { navController.popBackStack() })
                        }
                        composable("marketing") {
                            MarketingStudioScreen(
                                state = state,
                                viewModel = viewModel,
                                onAskAiContentDraft = { prompt ->
                                    pendingAiPrompt = prompt
                                    navigateTo("ai_assistant")
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable("ai_assistant") {
                            ApexAiAssistantScreen(
                                state = state,
                                viewModel = viewModel,
                                prefillPrompt = pendingAiPrompt,
                                onConsumedPrefill = { pendingAiPrompt = null },
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable("automation") {
                            AutomationScreen(state = state, viewModel = viewModel, onBack = { navController.popBackStack() })
                        }
                        composable("support_desk") {
                            SupportDeskScreen(
                                state = state,
                                viewModel = viewModel,
                                onDraftAiReply = { prompt ->
                                    pendingAiPrompt = prompt
                                    navigateTo("ai_assistant")
                                },
                                onBack = { navController.popBackStack() }
                            )
                        }
                        composable("reports") {
                            ReportsScreen(state = state, viewModel = viewModel, onBack = { navController.popBackStack() })
                        }
                        composable("settings") {
                            SettingsScreen(state = state, viewModel = viewModel, onBack = { navController.popBackStack() })
                        }
                    }
                }
            }
        }

        // Universal Quick-Add Bottom Sheet
        if (showQuickAddSheet) {
            ModalBottomSheet(onDismissRequest = { showQuickAddSheet = false }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Universal Quick-Add", style = MaterialTheme.typography.titleLarge)
                    Text("Create a record linked to ${state.activeCompany?.name}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(4.dp))
                    val quickActions = listOf(
                        Triple("invoice_studio", "Invoice Studio (10 PDF Templates & Wizard)", Icons.Default.Description),
                        Triple("client", "New CRM Client", Icons.Default.PersonAdd),
                        Triple("lead", "New Sales Lead", Icons.AutoMirrored.Filled.TrendingUp),
                        Triple("project", "New Software Project", Icons.Default.Workspaces),
                        Triple("invoice", "Quick Single-Line GST Invoice", Icons.AutoMirrored.Filled.ReceiptLong),
                        Triple("expense", "Record Business Expense", Icons.Default.MoneyOff),
                        Triple("ticket", "Log Support Ticket", Icons.Default.SupportAgent),
                        Triple("kb", "New Knowledge SOP / Guide", Icons.AutoMirrored.Filled.MenuBook),
                        Triple("server", "Register Server", Icons.Default.Dns),
                        Triple("monitor", "Add Live Website Monitor", Icons.Default.MonitorHeart),
                        Triple("ai", "Ask Apex AI Assistant", Icons.Default.AutoAwesome)
                    )
                    quickActions.forEach { (key, label, icon) ->
                        ListItem(
                            headlineContent = { Text(label) },
                            leadingContent = { Icon(icon, contentDescription = null, tint = LocalApexColors.current.cyanAccent) },
                            modifier = Modifier
                                .clickable {
                                    showQuickAddSheet = false
                                    when (key) {
                                        "ai" -> navigateTo("ai_assistant")
                                        "invoice_studio" -> navigateTo("invoice_studio")
                                        else -> quickAddType = key
                                    }
                                }
                                .testTag("quick_add_$key")
                        )
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }

        // Quick-Add Dialogs
        when (quickAddType) {
            "client" -> AddClientDialog(
                onDismiss = { quickAddType = null },
                onSave = { c, p, t, e, m, g, i, s, n ->
                    viewModel.addClient(c, p, t, e, m, g, i, s, n)
                    quickAddType = null
                }
            )
            "lead" -> AddLeadDialog(
                services = state.services.map { it.name }.ifEmpty { listOf("Native Android Application", "React Web Application") },
                onDismiss = { quickAddType = null },
                onSave = { n, c, ci, sv, b, pr, st, src, r ->
                    viewModel.addLead(n, c, ci, sv, b, pr, st, src, r)
                    quickAddType = null
                }
            )
            "project" -> AddProjectDialog(
                clients = state.clients,
                onDismiss = { quickAddType = null },
                onSave = { cid, n, t, sk, cv, ec, td, d ->
                    viewModel.addProject(cid, n, t, sk, cv, ec, td, d)
                    quickAddType = null
                }
            )
            "invoice" -> AddInvoiceDialog(
                clients = state.clients,
                projects = state.projects,
                onDismiss = { quickAddType = null },
                onSave = { cid, pid, ty, sub, gt, r, d, n ->
                    viewModel.addInvoice(cid, pid, ty, sub, gt, r, d, n)
                    quickAddType = null
                }
            )
            "expense" -> AddExpenseDialog(
                projects = state.projects,
                onDismiss = { quickAddType = null },
                onSave = { cat, v, a, t, pid, rec, cyc, m, n ->
                    viewModel.addExpense(cat, v, a, t, pid, rec, cyc, m, n)
                    quickAddType = null
                }
            )
            "server" -> AddServerDialog(
                clients = state.clients,
                onDismiss = { quickAddType = null },
                onSave = { n, h, ip, p, pr, os, env, cid, notes ->
                    viewModel.addServer(n, h, ip, p, pr, os, env, cid, null, notes)
                    quickAddType = null
                }
            )
            "monitor" -> AddMonitorDialog(
                clients = state.clients,
                onDismiss = { quickAddType = null },
                onSave = { n, u, t, iv, exp, cid ->
                    viewModel.addMonitor(n, u, t, iv, exp, cid, null)
                    quickAddType = null
                }
            )
            "ticket" -> {
                var selectedClient by remember { mutableStateOf(state.clients.firstOrNull()?.companyName.orEmpty()) }
                var subject by remember { mutableStateOf("") }
                var category by remember { mutableStateOf("Technical Support") }
                var priority by remember { mutableStateOf("High") }
                var desc by remember { mutableStateOf("") }
                AlertDialog(
                    onDismissRequest = { quickAddType = null },
                    title = { Text("Quick Support Ticket") },
                    text = {
                        if (state.clients.isEmpty()) {
                            Text("Create a client in CRM first to link this support ticket.")
                        } else {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                ApexDropdownSelector("Client *", state.clients.map { it.companyName }, selectedClient, { selectedClient = it })
                                OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text("Subject *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ApexDropdownSelector("Category", listOf("Technical Support", "Hosting / SSL", "Bug Report", "Billing"), category, { category = it }, Modifier.weight(1f))
                                    ApexDropdownSelector("Priority", listOf("Low", "Medium", "High", "Critical"), priority, { priority = it }, Modifier.weight(1f))
                                }
                                OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Issue Details") }, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    },
                    confirmButton = {
                        if (state.clients.isNotEmpty()) {
                            Button(
                                onClick = {
                                    val cid = state.clients.firstOrNull { it.companyName == selectedClient }?.id.orEmpty()
                                    viewModel.addSupportTicket(cid, null, subject, category, priority, desc)
                                    quickAddType = null
                                },
                                enabled = subject.isNotBlank() && selectedClient.isNotBlank()
                            ) { Text("Create Ticket") }
                        }
                    },
                    dismissButton = { TextButton(onClick = { quickAddType = null }) { Text("Cancel") } }
                )
            }
            "kb" -> {
                var title by remember { mutableStateOf("") }
                var category by remember { mutableStateOf("Android") }
                var type by remember { mutableStateOf("SOP") }
                var content by remember { mutableStateOf("") }
                var tags by remember { mutableStateOf("") }
                AlertDialog(
                    onDismissRequest = { quickAddType = null },
                    title = { Text("Quick Knowledge Article") },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ApexDropdownSelector("Category", listOf("Android", "React", "PHP", "MySQL", "DevOps", "Business Processes"), category, { category = it }, Modifier.weight(1f))
                                ApexDropdownSelector("Type", listOf("SOP", "Guide", "Troubleshooting", "Snippet"), type, { type = it }, Modifier.weight(1f))
                            }
                            OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Steps / Content *") }, modifier = Modifier.fillMaxWidth().heightIn(min = 84.dp))
                            OutlinedTextField(value = tags, onValueChange = { tags = it }, label = { Text("Tags") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        }
                    },
                    confirmButton = {
                        Button(
                            onClick = {
                                viewModel.addKnowledgeArticle(title, category, type, content, tags, "")
                                quickAddType = null
                            },
                            enabled = title.isNotBlank() && content.isNotBlank()
                        ) { Text("Save") }
                    },
                    dismissButton = { TextButton(onClick = { quickAddType = null }) { Text("Cancel") } }
                )
            }
        }

        // Company Switcher Dialog
        if (showCompanySwitcher) {
            AlertDialog(
                onDismissRequest = { showCompanySwitcher = false },
                title = { Text("Switch Business Profile") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        state.companies.forEach { comp ->
                            val isActive = comp.id == state.activeCompany?.id
                            ApexSurfaceCard(
                                onClick = {
                                    viewModel.switchCompany(comp.id)
                                    showCompanySwitcher = false
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(comp.name, style = MaterialTheme.typography.titleSmall)
                                        Text("${comp.currency} • FY ${comp.financialYear}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    if (isActive) ApexStatusChip("Active", LocalApexColors.current.success)
                                }
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showCompanySwitcher = false
                            navigateTo("settings")
                        }
                    ) { Text("Manage Companies") }
                },
                dismissButton = { TextButton(onClick = { showCompanySwitcher = false }) { Text("Close") } }
            )
        }

        // Universal Search & Business Command Palette
        if (showCommandPalette) {
            CommandPaletteDialog(
                state = state,
                onDismiss = { showCommandPalette = false },
                onNavigate = { route ->
                    showCommandPalette = false
                    navigateTo(route)
                }
            )
        }
    }
}

@Composable
private fun CommandPaletteDialog(
    state: ApexStudioUiState,
    onDismiss: () -> Unit,
    onNavigate: (String) -> Unit
) {
    var query by remember { mutableStateOf("") }

    val commands = listOf(
        Triple("business dashboard", "Open Executive Dashboard", "home"),
        Triple("clients list", "Open Apex CRM Clients & Pipeline", "clients"),
        Triple("projects active", "Open Project Manager & Kanban", "projects"),
        Triple("invoice studio templates", "Open Invoice Studio, 10 PDF Templates & Recurring", "invoice_studio"),
        Triple("finance revenue", "Open Business Hub & GST Invoicing", "business_hub"),
        Triple("servers status", "Open Server Manager & SSH Snippets", "server_manager"),
        Triple("backups verify", "Open Server Backups & Restore Ledger", "server_manager"),
        Triple("maintenance windows", "Open Scheduled Server Maintenance", "server_manager"),
        Triple("monitor status", "Open Website Monitor & SSL Probes", "website_monitor"),
        Triple("code projects", "Open Code Studio & REST DevKit", "code_studio"),
        Triple("knowledge search", "Open Knowledge Base & SOPs", "knowledge_base"),
        Triple("marketing calendar", "Open Marketing Studio & Campaigns", "marketing"),
        Triple("portfolio case studies", "Open Client-Approved Portfolio Showcase", "marketing"),
        Triple("ai assistant", "Open Apex AI Business Assistant", "ai_assistant"),
        Triple("automation rules", "Open Apex Automate & Workflow Guards", "automation"),
        Triple("support desk", "Open Support Tickets", "support_desk"),
        Triple("reports monthly", "Open Financial Reports & Sync Queue", "reports"),
        Triple("settings company", "Open Multi-Company & Role Settings", "settings")
    )

    val matchingCommands = commands.filter {
        query.isBlank() || it.first.contains(query, true) || it.second.contains(query, true)
    }
    val matchingClients = if (query.isBlank()) emptyList() else state.clients.filter { it.companyName.contains(query, true) || it.contactPerson.contains(query, true) }
    val matchingProjects = if (query.isBlank()) emptyList() else state.projects.filter { it.name.contains(query, true) }
    val matchingInvoices = if (query.isBlank()) emptyList() else state.invoices.filter { it.invoiceNumber.contains(query, true) || it.notes.contains(query, true) }
    val matchingServers = if (query.isBlank()) emptyList() else state.servers.filter { it.displayName.contains(query, true) || it.hostname.contains(query, true) || it.ipAddress.contains(query, true) }
    val matchingMonitors = if (query.isBlank()) emptyList() else state.monitors.filter { it.displayName.contains(query, true) || it.url.contains(query, true) }
    val matchingTickets = if (query.isBlank()) emptyList() else state.supportTickets.filter { it.subject.contains(query, true) || it.ticketNumber.contains(query, true) || it.status.contains(query, true) }
    val matchingPortfolio = if (query.isBlank()) emptyList() else state.portfolioItems.filter { it.projectName.contains(query, true) || it.clientIndustry.contains(query, true) }
    val matchingArticles = if (query.isBlank()) emptyList() else state.knowledgeArticles.filter { it.title.contains(query, true) || it.tags.contains(query, true) }
    val matchingVendors = if (query.isBlank()) emptyList() else state.vendors.filter { it.name.contains(query, true) || it.serviceProvided.contains(query, true) }
    val matchingRenewals = if (query.isBlank()) emptyList() else state.renewals.filter { it.itemName.contains(query, true) || it.provider.contains(query, true) }
    val matchingContracts = if (query.isBlank()) emptyList() else state.contracts.filter { it.contractNumber.contains(query, true) || it.contractType.contains(query, true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Search & Command Palette") },
        text = {
            Column(modifier = Modifier.heightIn(max = 440.dp)) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    placeholder = { Text("Type command, invoice, server, client, or ticket...") },
                    leadingIcon = { Icon(Icons.Default.Terminal, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("command_palette_input")
                )
                Spacer(Modifier.height(10.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(matchingClients) { c ->
                        ListItem(
                            headlineContent = { Text(c.companyName) },
                            supportingContent = { Text("Client • ${c.contactPerson}") },
                            leadingContent = { Icon(Icons.Default.People, contentDescription = null) },
                            modifier = Modifier.clickable { onNavigate("clients") }
                        )
                    }
                    items(matchingProjects) { p ->
                        ListItem(
                            headlineContent = { Text(p.name) },
                            supportingContent = { Text("Project • ${p.status}") },
                            leadingContent = { Icon(Icons.Default.Workspaces, contentDescription = null) },
                            modifier = Modifier.clickable { onNavigate("projects") }
                        )
                    }
                    items(matchingInvoices) { inv ->
                        ListItem(
                            headlineContent = { Text(inv.invoiceNumber) },
                            supportingContent = { Text("Invoice • ${inv.status}") },
                            leadingContent = { Icon(Icons.AutoMirrored.Filled.ReceiptLong, contentDescription = null) },
                            modifier = Modifier.clickable { onNavigate("business_hub") }
                        )
                    }
                    items(matchingContracts) { con ->
                        ListItem(
                            headlineContent = { Text("${con.contractNumber} • ${con.contractType}") },
                            supportingContent = { Text("Contract • ${con.status} • Ends ${con.endDate}") },
                            leadingContent = { Icon(Icons.Default.Gavel, contentDescription = null) },
                            modifier = Modifier.clickable { onNavigate("clients") }
                        )
                    }
                    items(matchingVendors) { ven ->
                        ListItem(
                            headlineContent = { Text(ven.name) },
                            supportingContent = { Text("Vendor • ${ven.serviceProvided}") },
                            leadingContent = { Icon(Icons.Default.Store, contentDescription = null) },
                            modifier = Modifier.clickable { onNavigate("business_hub") }
                        )
                    }
                    items(matchingRenewals) { ren ->
                        ListItem(
                            headlineContent = { Text(ren.itemName) },
                            supportingContent = { Text("Renewal • ${ren.provider} • Due ${ren.renewalDate}") },
                            leadingContent = { Icon(Icons.Default.Autorenew, contentDescription = null) },
                            modifier = Modifier.clickable { onNavigate("business_hub") }
                        )
                    }
                    items(matchingServers) { srv ->
                        ListItem(
                            headlineContent = { Text(srv.displayName) },
                            supportingContent = { Text("Server • ${srv.environment} • ${srv.ipAddress}") },
                            leadingContent = { Icon(Icons.Default.Dns, contentDescription = null) },
                            modifier = Modifier.clickable { onNavigate("server_manager") }
                        )
                    }
                    items(matchingMonitors) { mon ->
                        ListItem(
                            headlineContent = { Text(mon.displayName) },
                            supportingContent = { Text("Monitor • ${mon.lastStatus} • ${mon.url}") },
                            leadingContent = { Icon(Icons.Default.MonitorHeart, contentDescription = null) },
                            modifier = Modifier.clickable { onNavigate("website_monitor") }
                        )
                    }
                    items(matchingTickets) { t ->
                        ListItem(
                            headlineContent = { Text("${t.ticketNumber}: ${t.subject}") },
                            supportingContent = { Text("Ticket • ${t.priority} • ${t.status}") },
                            leadingContent = { Icon(Icons.Default.SupportAgent, contentDescription = null) },
                            modifier = Modifier.clickable { onNavigate("support_desk") }
                        )
                    }
                    items(matchingPortfolio) { pf ->
                        ListItem(
                            headlineContent = { Text(pf.projectName) },
                            supportingContent = { Text("Portfolio • ${pf.clientIndustry}") },
                            leadingContent = { Icon(Icons.Default.WorkspacePremium, contentDescription = null) },
                            modifier = Modifier.clickable { onNavigate("marketing") }
                        )
                    }
                    items(matchingArticles) { a ->
                        ListItem(
                            headlineContent = { Text(a.title) },
                            supportingContent = { Text("Knowledge • ${a.category}") },
                            leadingContent = { Icon(Icons.AutoMirrored.Filled.MenuBook, contentDescription = null) },
                            modifier = Modifier.clickable { onNavigate("knowledge_base") }
                        )
                    }
                    items(matchingCommands) { (cmd, desc, route) ->
                        ListItem(
                            headlineContent = { Text(cmd, style = MaterialTheme.typography.labelLarge) },
                            supportingContent = { Text(desc, style = MaterialTheme.typography.bodySmall) },
                            leadingContent = { Icon(Icons.Default.ChevronRight, contentDescription = null, tint = LocalApexColors.current.cyanAccent) },
                            modifier = Modifier.clickable { onNavigate(route) }
                        )
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
