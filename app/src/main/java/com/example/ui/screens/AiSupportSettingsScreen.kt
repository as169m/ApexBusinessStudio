package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.core.ApexExportEngine
import com.example.core.ApexPdfPrintEngine
import com.example.core.ApexPermission
import com.example.core.ApexRbac
import com.example.core.BusinessCalculations
import com.example.core.SlaState
import com.example.data.repository.formatInrFromPaise
import com.example.ui.components.*
import com.example.ui.theme.ApexThemeMode
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalApexColors
import com.example.viewmodel.AiUiState
import com.example.viewmodel.ApexStudioUiState
import com.example.viewmodel.ApexStudioViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun ApexAiAssistantScreen(
    state: ApexStudioUiState,
    viewModel: ApexStudioViewModel,
    prefillPrompt: String? = null,
    onConsumedPrefill: () -> Unit = {},
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val apexColors = LocalApexColors.current
    var inputText by remember { mutableStateOf("") }
    var selectedAgent by remember { mutableStateOf("Business Assistant") }

    LaunchedEffect(prefillPrompt) {
        if (!prefillPrompt.isNullOrBlank()) {
            inputText = prefillPrompt
            onConsumedPrefill()
        }
    }

    val agents = listOf("Business Assistant", "Sales & Quotation", "Software Architect", "DevOps & Logs", "Marketing Copywriter")
    val quickPrompts = remember(selectedAgent) {
        when (selectedAgent) {
            "Sales & Quotation" -> listOf(
                "Prepare a professional GST quotation scope for a React + Android project",
                "Draft a polite overdue invoice payment reminder email for a B2B client",
                "Write a follow-up message for a warm lead considering an AMC contract"
            )
            "Software Architect" -> listOf(
                "Design a clean offline-first Room + REST sync architecture for an Android ERP",
                "Review security checklist for a multi-tenant PHP 8 + MySQL SaaS API",
                "Recommend modular Kotlin Compose state patterns for large business apps"
            )
            "DevOps & Logs" -> listOf(
                "Checklist for zero-downtime Nginx + PHP-FPM + MySQL production deployment",
                "Write a MySQL automated backup and restore-drill verification SOP",
                "Diagnose intermittent 502 Bad Gateway errors behind Nginx reverse proxy"
            )
            "Marketing Copywriter" -> listOf(
                "Create a 7-day LinkedIn & Instagram content plan for Indian SMEs",
                "Draft a client-approved case study post highlighting mobile app ROI",
                "Write bilingual English + Hindi WhatsApp outreach copy for AMC renewals"
            )
            else -> listOf(
                "Summarize my business performance, receivables, and open risks",
                "Which clients, projects, or renewals need my immediate attention today?",
                "Suggest 3 actions to improve cash collection and delivery velocity this week"
            )
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ApexModuleTopBar(
            title = "Apex AI Assistant",
            subtitle = "Gemini AI grounded in live Room business records",
            onBack = onBack,
            actions = {
                if (state.aiMessages.isNotEmpty()) {
                    IconButton(onClick = { viewModel.clearAiChat() }) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = "Clear Chat", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        )

        ApexTabRow(
            tabs = agents,
            selectedIndex = agents.indexOf(selectedAgent).coerceAtLeast(0),
            onSelect = { selectedAgent = agents[it] }
        )

        LazyColumn(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            if (state.aiMessages.isEmpty() && state.aiState is AiUiState.Idle) {
                item {
                    ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = apexColors.violetAccent)
                            Text("Grounded Business Intelligence", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "Ask natural-language questions about your active company's real CRM pipeline, projects, invoices, receivables, or incidents, or draft proposals, code reviews, and marketing campaigns.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(12.dp))
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            quickPrompts.forEach { prompt ->
                                OutlinedButton(
                                    onClick = { viewModel.askApexAi(prompt, selectedAgent) },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(prompt, style = MaterialTheme.typography.bodySmall)
                                }
                            }
                        }
                    }
                }
            }

            items(state.aiMessages, key = { it.id }) { msg ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = if (msg.isUser) Arrangement.End else Arrangement.Start
                ) {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (msg.isUser) apexColors.cyanAccent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surface,
                        border = androidx.compose.foundation.BorderStroke(
                            1.dp,
                            if (msg.isUser) apexColors.cyanAccent.copy(alpha = 0.45f) else apexColors.border
                        ),
                        modifier = Modifier.widthIn(max = 330.dp)
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                text = if (msg.isUser) "You" else "Apex AI • ${msg.agentRole}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (msg.isUser) apexColors.cyanAccent else apexColors.violetAccent
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(msg.text, style = MaterialTheme.typography.bodyMedium)
                            if (!msg.isUser) {
                                Spacer(Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    TextButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(msg.text))
                                            viewModel.showInfoToast("Copied AI response")
                                        },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                        modifier = Modifier.testTag("ai_copy_${msg.id}")
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Copy", style = MaterialTheme.typography.labelSmall)
                                    }
                                    TextButton(
                                        onClick = {
                                            val share = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_SUBJECT, "Apex AI • ${msg.agentRole}")
                                                putExtra(Intent.EXTRA_TEXT, msg.text)
                                            }
                                            context.startActivity(Intent.createChooser(share, "Share AI Draft"))
                                        },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                        modifier = Modifier.testTag("ai_share_${msg.id}")
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Share", style = MaterialTheme.typography.labelSmall)
                                    }
                                    TextButton(
                                        onClick = {
                                            val firstLine = msg.text.lines().firstOrNull { it.isNotBlank() }
                                                ?.replace(Regex("^[#*\\s]+"), "")
                                                ?.take(60)
                                                .orEmpty()
                                                .ifBlank { "AI Draft (${msg.agentRole})" }
                                            viewModel.addKnowledgeArticle(
                                                title = firstLine,
                                                category = when (msg.agentRole) {
                                                    "DevOps & Logs" -> "DevOps"
                                                    "Software Architect" -> "Android"
                                                    else -> "Business Processes"
                                                },
                                                articleType = "Guide",
                                                content = msg.text,
                                                tags = "apex-ai,${msg.agentRole.lowercase(Locale.US).replace(" ", "-")}",
                                                errorSignature = ""
                                            )
                                        },
                                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                        modifier = Modifier.testTag("ai_save_kb_${msg.id}")
                                    ) {
                                        Icon(Icons.Default.BookmarkAdd, contentDescription = null, modifier = Modifier.size(14.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Save KB", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            when (val aiState = state.aiState) {
                is AiUiState.Loading -> {
                    item {
                        ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Text("Analyzing ${state.activeCompany?.name ?: "workspace"} with Gemini...", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
                is AiUiState.Streaming -> {
                    item {
                        ApexSurfaceCard(accentBorder = apexColors.violetAccent.copy(alpha = 0.5f), modifier = Modifier.fillMaxWidth()) {
                            Text("Apex AI • $selectedAgent (streaming...)", style = MaterialTheme.typography.labelSmall, color = apexColors.violetAccent)
                            Spacer(Modifier.height(4.dp))
                            Text(aiState.text, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                is AiUiState.Error -> {
                    item {
                        ApexSurfaceCard(accentBorder = apexColors.error, modifier = Modifier.fillMaxWidth()) {
                            Text("AI Request Error", style = MaterialTheme.typography.titleSmall, color = apexColors.error)
                            Spacer(Modifier.height(4.dp))
                            Text(aiState.message, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                else -> {}
            }
        }

        // Input Composer
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = inputText,
                onValueChange = { inputText = it },
                placeholder = { Text("Ask Apex AI anything about your business...") },
                modifier = Modifier.weight(1f).testTag("ai_prompt_input"),
                maxLines = 3
            )
            val isBusy = state.aiState is AiUiState.Loading || state.aiState is AiUiState.Streaming
            IconButton(
                onClick = {
                    val q = inputText.trim()
                    if (q.isNotEmpty() && !isBusy) {
                        inputText = ""
                        viewModel.askApexAi(q, selectedAgent)
                    }
                },
                enabled = inputText.isNotBlank() && !isBusy,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .clip(RoundedCornerShape(12.dp))
                    .background(apexColors.cyanAccent.copy(alpha = 0.16f))
                    .testTag("ai_send_button")
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send prompt", tint = apexColors.cyanAccent)
            }
        }
    }
}

@Composable
fun SupportDeskScreen(
    state: ApexStudioUiState,
    viewModel: ApexStudioViewModel,
    onDraftAiReply: (String) -> Unit = {},
    onBack: () -> Unit
) {
    var showAddTicket by remember { mutableStateOf(false) }
    var filterTab by remember { mutableIntStateOf(0) }
    var pendingDelete by remember { mutableStateOf<PendingDeleteTarget?>(null) }
    val apexColors = LocalApexColors.current
    val nowMs = remember(state.supportTickets) { System.currentTimeMillis() }

    val ticketsWithSla = remember(state.supportTickets, nowMs) {
        state.supportTickets.map { tkt ->
            tkt to BusinessCalculations.calculateTicketSlaStatus(tkt.createdAt, tkt.slaHours, tkt.status, nowMs)
        }
    }
    val breachedOrRiskCount = ticketsWithSla.count { it.second.state == SlaState.BREACHED || it.second.state == SlaState.AT_RISK }
    val filteredTickets = when (filterTab) {
        1 -> ticketsWithSla.filter { it.first.status !in listOf("Resolved", "Closed") }
        2 -> ticketsWithSla.filter { it.second.state == SlaState.BREACHED || it.second.state == SlaState.AT_RISK }
        3 -> ticketsWithSla.filter { it.first.status in listOf("Resolved", "Closed") }
        else -> ticketsWithSla
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ApexModuleTopBar(
            title = "Support Desk",
            subtitle = "${state.metrics.openTicketsCount} open • $breachedOrRiskCount SLA risk/breached",
            onBack = onBack,
            actions = {
                IconButton(onClick = { showAddTicket = true }, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Default.AddCircle, contentDescription = "Open Support Ticket", tint = apexColors.cyanAccent)
                }
            }
        )

        ApexTabRow(
            tabs = listOf(
                "All (${state.supportTickets.size})",
                "Open (${state.metrics.openTicketsCount})",
                "SLA Risk ($breachedOrRiskCount)",
                "Resolved"
            ),
            selectedIndex = filterTab,
            onSelect = { filterTab = it }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (filteredTickets.isEmpty()) {
                item {
                    ApexEmptyState(
                        icon = Icons.Default.SupportAgent,
                        title = if (state.supportTickets.isEmpty()) "No support tickets" else "No tickets in this filter",
                        description = "Log client support requests, monitor live SLA breach timers, and draft client responses.",
                        actionLabel = "New Ticket",
                        onAction = { showAddTicket = true }
                    )
                }
            } else {
                items(filteredTickets, key = { it.first.id }) { (tkt, sla) ->
                    val clientName = state.clients.firstOrNull { it.id == tkt.clientId }?.companyName ?: "Client"
                    val slaColor = when (sla.state) {
                        SlaState.BREACHED -> apexColors.error
                        SlaState.AT_RISK -> apexColors.warning
                        SlaState.ON_TRACK -> apexColors.cyanAccent
                        SlaState.MET -> apexColors.success
                    }
                    ApexSurfaceCard(
                        accentBorder = if (sla.state == SlaState.BREACHED) apexColors.error.copy(alpha = 0.5f) else null,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${tkt.ticketNumber} • $clientName", style = MaterialTheme.typography.labelMedium, color = apexColors.cyanAccent)
                                Text(tkt.subject, style = MaterialTheme.typography.titleMedium)
                                Text("${tkt.category} • Priority: ${tkt.priority}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            ApexStatusChip(tkt.status, statusColorFor(tkt.status))
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            ApexStatusChip(sla.state.label, slaColor)
                            Text(
                                sla.statusText,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = slaColor
                            )
                        }
                        if (tkt.description.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(tkt.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (tkt.status != "Resolved" && tkt.status != "Closed") {
                                OutlinedButton(
                                    onClick = {
                                        onDraftAiReply(
                                            "Draft a clear, empathetic technical support response for client '$clientName' regarding ticket ${tkt.ticketNumber} (${tkt.subject}, Priority: ${tkt.priority}, SLA: ${sla.statusText}). Issue details: ${tkt.description.ifBlank { "No additional notes" }}"
                                        )
                                    },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("ticket_ai_reply_${tkt.id}")
                                ) {
                                    Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("AI Reply")
                                }
                                OutlinedButton(
                                    onClick = { viewModel.updateSupportTicketStatus(tkt, "In Progress") },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                ) { Text("In Progress") }
                                Button(
                                    onClick = { viewModel.updateSupportTicketStatus(tkt, "Resolved") },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                ) { Text("Resolve") }
                            }
                            Spacer(Modifier.weight(1f))
                            ApexDeleteIconButton(
                                contentDescription = "Delete ticket ${tkt.ticketNumber}",
                                tag = "delete_ticket_${tkt.id}",
                                onClick = {
                                    pendingDelete = PendingDeleteTarget(
                                        section = "Support Ticket",
                                        label = "${tkt.ticketNumber} • ${tkt.subject}",
                                        onConfirm = { viewModel.deleteSupportTicket(tkt) }
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddTicket) {
        var selectedClient by remember { mutableStateOf(state.clients.firstOrNull()?.companyName ?: "") }
        var subject by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("Technical Support") }
        var priority by remember { mutableStateOf("High") }
        var desc by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddTicket = false },
            title = { Text("New Support Ticket") },
            text = {
                if (state.clients.isEmpty()) {
                    Text("Please add a client in Apex CRM first.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ApexDropdownSelector("Client *", state.clients.map { it.companyName }, selectedClient, { selectedClient = it })
                        OutlinedTextField(value = subject, onValueChange = { subject = it }, label = { Text("Subject *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ApexDropdownSelector("Category", listOf("Technical Support", "Hosting / SSL", "Bug Report", "Billing", "Change Request"), category, { category = it }, Modifier.weight(1f))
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
                            showAddTicket = false
                        },
                        enabled = subject.isNotBlank() && selectedClient.isNotBlank()
                    ) { Text("Create Ticket") }
                }
            },
            dismissButton = { TextButton(onClick = { showAddTicket = false }) { Text("Cancel") } }
        )
    }

    ApexDeleteConfirmDialog(target = pendingDelete, onDismiss = { pendingDelete = null })
}

@Composable
fun ReportsScreen(
    state: ApexStudioUiState,
    viewModel: ApexStudioViewModel,
    onBack: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    var auditSearch by remember { mutableStateOf("") }
    var pendingExportContent by remember { mutableStateOf<String?>(null) }

    val context = LocalContext.current
    val apexColors = LocalApexColors.current
    val currency = state.activeCompany?.currency ?: "INR"
    val masked = state.settings.maskFinancials
    val m = state.metrics
    val gst = remember(state.invoices, state.expenses) {
        ApexExportEngine.calculateGstSummary(state.invoices, state.expenses)
    }
    val canExport = ApexRbac.hasPermission(state.settings.userRole, ApexPermission.DATA_EXPORT)

    val csvSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val content = pendingExportContent
        if (uri != null && content != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray()) }
            }.onSuccess {
                viewModel.showInfoToast("CSV exported successfully")
            }.onFailure {
                viewModel.showInfoToast("Export failed: ${it.localizedMessage}")
            }
        }
        pendingExportContent = null
    }

    val jsonSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val content = pendingExportContent
        if (uri != null && content != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray()) }
            }.onSuccess {
                viewModel.showInfoToast("Portable JSON backup saved")
            }.onFailure {
                viewModel.showInfoToast("Backup failed: ${it.localizedMessage}")
            }
        }
        pendingExportContent = null
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ApexModuleTopBar(
            title = "Reports & Sync Diagnostics",
            subtitle = "GST Summary • Profitability • CSV/JSON Exports",
            onBack = onBack
        )

        ApexTabRow(
            tabs = listOf("Finance & GST", "Projects & Clients", "Sales & Marketing", "Sync & Audit"),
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
                        ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Text("Financial Statement (Cash vs Accrual)", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(10.dp))
                            ReportLine("Total Invoiced (Accrual)", formatInrFromPaise(m.totalInvoicedPaise, currency, masked))
                            ReportLine("Cash Collected (Payments)", formatInrFromPaise(m.cashReceivedPaise, currency, masked))
                            ReportLine("Outstanding Receivables", formatInrFromPaise(m.outstandingReceivablesPaise, currency, masked))
                            ReportLine("Total Business Expenses", formatInrFromPaise(m.totalExpensesPaise, currency, masked))
                            ReportLine("Vendor Payables Due", formatInrFromPaise(m.vendorPayablesPaise, currency, masked))
                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                            ReportLine("Net Cash Surplus", formatInrFromPaise(m.cashSurplusPaise, currency, masked))
                        }
                    }
                    item {
                        ApexSurfaceCard(accentBorder = apexColors.cyanAccent.copy(alpha = 0.35f), modifier = Modifier.fillMaxWidth()) {
                            Text("Indian GST Ledger Summary", style = MaterialTheme.typography.titleMedium)
                            Text("Calculated deterministically from non-cancelled invoices & logged expense taxes", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(10.dp))
                            ReportLine("Taxable Turnover", formatInrFromPaise(gst.totalTaxablePaise, currency, masked))
                            ReportLine("Output CGST", formatInrFromPaise(gst.totalCgstPaise, currency, masked))
                            ReportLine("Output SGST", formatInrFromPaise(gst.totalSgstPaise, currency, masked))
                            ReportLine("Output IGST", formatInrFromPaise(gst.totalIgstPaise, currency, masked))
                            ReportLine("Total Output GST", formatInrFromPaise(gst.totalOutputGstPaise, currency, masked))
                            ReportLine("Input Tax (Expenses)", formatInrFromPaise(gst.totalInputTaxCreditPaise, currency, masked))
                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp))
                            ReportLine("Est. Net GST Payable", formatInrFromPaise(gst.netGstPayableEstimatePaise, currency, masked))
                        }
                    }
                    item {
                        ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Text("Zero-Permission Exports & Sharing", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(10.dp))
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Button(
                                        onClick = { ApexPdfPrintEngine.printExecutiveReport(context, state) },
                                        enabled = canExport,
                                        modifier = Modifier.weight(1f).testTag("print_executive_report_button")
                                    ) {
                                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Print / PDF")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val report = ApexExportEngine.buildExecutiveReportMarkdown(state)
                                            val intent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_SUBJECT, "Executive Report - ${state.activeCompany?.name ?: "Apex Studio"}")
                                                putExtra(Intent.EXTRA_TEXT, report)
                                            }
                                            context.startActivity(Intent.createChooser(intent, "Share Executive Report"))
                                        },
                                        enabled = canExport,
                                        modifier = Modifier.weight(1f).testTag("share_executive_report_button")
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Share MD")
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            pendingExportContent = ApexExportEngine.buildInvoicesCsv(state.invoices, state.clients)
                                            csvSaver.launch("apex_gst_invoices.csv")
                                        },
                                        enabled = canExport,
                                        modifier = Modifier.weight(1f).testTag("export_invoices_csv_button")
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Invoices CSV")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            pendingExportContent = ApexExportEngine.buildExpensesCsv(state.expenses, state.projects)
                                            csvSaver.launch("apex_expenses.csv")
                                        },
                                        enabled = canExport,
                                        modifier = Modifier.weight(1f).testTag("export_expenses_csv_button")
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Expenses CSV")
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            pendingExportContent = ApexExportEngine.buildGstr1SummaryCsv(state.invoices, state.clients)
                                            csvSaver.launch("apex_gstr1_register.csv")
                                        },
                                        enabled = canExport,
                                        modifier = Modifier.weight(1f).testTag("export_gstr1_csv_button")
                                    ) {
                                        Icon(Icons.Default.AccountBalance, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("GSTR-1 CSV")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            pendingExportContent = ApexExportEngine.buildTimesheetsCsv(state.timesheets, state.projects)
                                            csvSaver.launch("apex_timesheets.csv")
                                        },
                                        enabled = canExport,
                                        modifier = Modifier.weight(1f).testTag("export_timesheets_csv_button")
                                    ) {
                                        Icon(Icons.Default.Timer, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Timesheets CSV")
                                    }
                                }
                            }
                        }
                    }
                }

                1 -> {
                    item {
                        ApexSectionHeader(
                            title = "Project Economic Profitability",
                            subtitle = "Contract + Approved CRs vs Direct Expenses & Labor",
                            actionLabel = if (canExport && state.clients.isNotEmpty()) "Clients CSV" else null,
                            onAction = if (canExport && state.clients.isNotEmpty()) {
                                {
                                    pendingExportContent = ApexExportEngine.buildClientsCsv(
                                        state.clients, state.invoices, state.projects
                                    )
                                    csvSaver.launch("apex_clients_directory.csv")
                                }
                            } else null
                        )
                    }
                    if (state.projects.isEmpty()) {
                        item {
                            ApexEmptyState(
                                icon = Icons.Default.Workspaces,
                                title = "No projects to analyze",
                                description = "Create software projects and link invoices, expenses, and timesheets to track contribution margins."
                            )
                        }
                    } else {
                        items(state.projects, key = { it.id }) { proj ->
                            val approvedCrPaise = state.changeRequests
                                .filter { it.projectId == proj.id && it.status in listOf("Approved", "Billed") }
                                .sumOf { it.additionalCostPaise }
                            val invoicedPaise = state.invoices
                                .filter { it.projectId == proj.id && it.status != "Cancelled" }
                                .sumOf { it.totalPaise }
                            val paidPaise = state.invoices
                                .filter { it.projectId == proj.id && it.status != "Cancelled" }
                                .sumOf { it.paidPaise }
                            val directExpPaise = state.expenses
                                .filter { it.projectId == proj.id }
                                .sumOf { it.amountPaise + it.taxPaise }
                            val hours = state.tasks.filter { it.projectId == proj.id }.sumOf { it.actualHours } +
                                state.timesheets.filter { it.projectId == proj.id }.sumOf { it.durationMinutes } / 60.0

                            val prof = BusinessCalculations.calculateProjectProfitability(
                                baseContractPaise = proj.contractValuePaise,
                                approvedChangeRequestsPaise = approvedCrPaise,
                                invoicedPaise = invoicedPaise,
                                cashCollectedPaise = paidPaise,
                                directExpensesPaise = directExpPaise,
                                totalLoggedHours = hours
                            )

                            ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(proj.name, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                                    ApexStatusChip(proj.status, statusColorFor(proj.status))
                                }
                                Spacer(Modifier.height(6.dp))
                                ReportLine("Total Scope (Base + CRs)", formatInrFromPaise(prof.totalApprovedScopePaise, currency, masked))
                                ReportLine("Cash Collected", formatInrFromPaise(prof.cashCollectedPaise, currency, masked))
                                ReportLine("Total Cost (Direct + Labor)", formatInrFromPaise(prof.totalCostPaise, currency, masked))
                                ReportLine("Economic Contribution", formatInrFromPaise(prof.economicContributionPaise, currency, masked))
                                ReportLine("Logged Effort / Realized Rate", "${"%.1f".format(prof.totalLoggedHours)}h • ${formatInrFromPaise(prof.effectiveHourlyRatePaise, currency, masked)}/h")
                            }
                        }
                    }

                    item {
                        Spacer(Modifier.height(4.dp))
                        ApexSectionHeader("Client Revenue Distribution", "Ranked by cash collected from authoritative invoices")
                    }
                    if (state.clients.isEmpty()) {
                        item {
                            Text("No clients recorded yet.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    } else {
                        val clientTotals = state.clients.map { cli ->
                            val paid = state.invoices.filter { it.clientId == cli.id && it.status != "Cancelled" }.sumOf { it.paidPaise }
                            val inv = state.invoices.filter { it.clientId == cli.id && it.status != "Cancelled" }.sumOf { it.totalPaise }
                            Triple(cli.companyName, paid, inv)
                        }.sortedByDescending { it.second }

                        item {
                            ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                ApexFinanceBarChart(
                                    bars = clientTotals.take(6).map { (name, paid, inv) ->
                                        Triple(
                                            "$name (Paid ${formatInrFromPaise(paid, currency, masked)} / Inv ${formatInrFromPaise(inv, currency, masked)})",
                                            paid,
                                            apexColors.success
                                        )
                                    }
                                )
                            }
                        }
                    }
                }

                2 -> {
                    item {
                        val totalLeads = state.leads.size
                        val wonLeads = state.leads.count { it.stage == "Won" }
                        val convPct = if (totalLeads == 0) "N/A" else "${"%.1f".format((wonLeads.toDouble() / totalLeads) * 100)}%"
                        val leadsBySource = state.leads.groupBy { it.source.ifBlank { "Direct" } }

                        ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Text("Sales Funnel & Attribution", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(8.dp))
                            ReportLine("Total Leads Recorded", "$totalLeads")
                            ReportLine("Won Leads", "$wonLeads")
                            ReportLine("Lead Conversion Rate", convPct)
                            ReportLine("Weighted Pipeline Value", formatInrFromPaise(m.weightedPipelinePaise, currency, masked))
                            if (leadsBySource.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                ApexFinanceBarChart(
                                    bars = leadsBySource.entries.map { (src, list) ->
                                        Triple("$src (${list.size} leads)", list.size.toLong(), apexColors.violetAccent)
                                    }
                                )
                            }
                        }
                    }

                    item {
                        ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Text("Marketing & Infrastructure Health", style = MaterialTheme.typography.titleMedium)
                            Spacer(Modifier.height(8.dp))
                            ReportLine("Active Campaigns", "${m.activeCampaignsCount}")
                            ReportLine("Campaign Budget Allocated", formatInrFromPaise(state.campaigns.sumOf { it.budgetPaise }, currency, masked))
                            ReportLine("Content Calendar Scheduled", "${m.scheduledPostsCount}")
                            ReportLine("Monitors UP / Total", "${m.monitorsUpCount} / ${m.monitorsCount}")
                            ReportLine("Open Incidents / Tickets", "${m.openIncidentsCount} incidents • ${m.openTicketsCount} tickets")
                            if (canExport && state.supportTickets.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = {
                                        pendingExportContent = ApexExportEngine.buildSupportTicketsCsv(
                                            tickets = state.supportTickets,
                                            clients = state.clients
                                        )
                                        csvSaver.launch("apex_support_tickets_sla.csv")
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("export_tickets_csv_button")
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Export Support Tickets & SLA CSV")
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
                                Text("Offline-First Sync Queue", style = MaterialTheme.typography.titleMedium)
                                ApexStatusChip("${m.pendingSyncCount} Pending", if (m.pendingSyncCount > 0) apexColors.warning else apexColors.success)
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Endpoint: ${state.settings.backendApiUrl.ifBlank { "Offline-Only Mode (configure in Settings)" }}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { viewModel.testAndSyncBackend() },
                                    modifier = Modifier.weight(1f).testTag("test_and_sync_backend_button")
                                ) {
                                    Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Test & Sync")
                                }
                                OutlinedButton(
                                    onClick = {
                                        pendingExportContent = ApexExportEngine.buildPortableWorkspaceJson(state)
                                        jsonSaver.launch("apex_workspace_backup.json")
                                    },
                                    enabled = canExport,
                                    modifier = Modifier.weight(1f).testTag("export_json_backup_button")
                                ) {
                                    Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("JSON Backup")
                                }
                            }
                            if (m.pendingSyncCount > 0) {
                                Spacer(Modifier.height(6.dp))
                                TextButton(
                                    onClick = { viewModel.markSyncQueueCompleted() },
                                    modifier = Modifier.align(Alignment.End)
                                ) {
                                    Text("Mark Local Queue Synced Manually")
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            state.syncQueue.take(10).forEach { op ->
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(op.payloadSummary, style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                    ApexStatusChip(op.status, if (op.status == "Synced") apexColors.success else apexColors.warning)
                                }
                            }
                        }
                    }

                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            OutlinedTextField(
                                value = auditSearch,
                                onValueChange = { auditSearch = it },
                                placeholder = { Text("Filter audit log...") },
                                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedButton(
                                onClick = {
                                    pendingExportContent = ApexExportEngine.buildAuditLogCsv(state.activityLogs)
                                    csvSaver.launch("apex_audit_trail.csv")
                                },
                                enabled = canExport && state.activityLogs.isNotEmpty(),
                                modifier = Modifier.testTag("export_audit_csv_button")
                            ) {
                                Icon(Icons.Default.Download, contentDescription = "Export Audit Trail CSV", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("CSV")
                            }
                        }
                    }

                    val filteredLogs = state.activityLogs.filter {
                        auditSearch.isBlank() ||
                            it.module.contains(auditSearch, true) ||
                            it.entityTitle.contains(auditSearch, true) ||
                            it.actionSummary.contains(auditSearch, true)
                    }
                    items(filteredLogs.take(25), key = { it.id }) { log ->
                        val ts = remember(log.timestamp) {
                            SimpleDateFormat("dd MMM HH:mm", Locale.US).format(Date(log.timestamp))
                        }
                        ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                ApexStatusChip(log.module, apexColors.cyanAccent)
                                Text(ts, style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily), color = apexColors.textMuted)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(log.entityTitle, style = MaterialTheme.typography.titleSmall)
                            Text(log.actionSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportLine(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    state: ApexStudioUiState,
    viewModel: ApexStudioViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val apexColors = LocalApexColors.current
    var showAddCompany by remember { mutableStateOf(false) }
    var showEditCompany by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<PendingDeleteTarget?>(null) }
    var apiUrl by remember(state.settings.backendApiUrl) { mutableStateOf(state.settings.backendApiUrl) }
    var pendingBackupJson by remember { mutableStateOf<String?>(null) }

    val backupSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        val json = pendingBackupJson
        if (uri != null && json != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(json.toByteArray()) }
            }.onSuccess {
                viewModel.showInfoToast("Workspace backup exported (no credentials included)")
            }.onFailure {
                viewModel.showInfoToast("Backup error: ${it.localizedMessage}")
            }
        }
        pendingBackupJson = null
    }

    val backupImporter = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }.orEmpty()
            }.onSuccess { text ->
                if (text.isBlank()) {
                    viewModel.showInfoToast("Selected backup file is empty")
                } else {
                    viewModel.importWorkspaceBackupJson(text)
                }
            }.onFailure {
                viewModel.showInfoToast("Import read failed: ${it.localizedMessage}")
            }
        }
    }

    val activePerms = remember(state.settings.userRole) {
        ApexRbac.permissionsFor(state.settings.userRole)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ApexModuleTopBar(
            title = "Company & Settings",
            subtitle = "Multi-company isolation • RBAC • Portable Backups",
            onBack = onBack
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Multi-Company Profiles (${state.companies.size})", style = MaterialTheme.typography.titleMedium)
                        Row {
                            if (state.activeCompany != null) {
                                TextButton(onClick = { showEditCompany = true }, modifier = Modifier.testTag("edit_company_button")) {
                                    Text("Edit Active")
                                }
                            }
                            TextButton(onClick = { showAddCompany = true }, modifier = Modifier.testTag("add_company_button")) {
                                Text("+ Add")
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    state.companies.forEach { comp ->
                        val active = comp.id == state.activeCompany?.id
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(comp.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "${comp.city}, ${comp.state} • ${comp.currency} • FY ${comp.financialYear}" +
                                        if (comp.gstin.isNotBlank()) " • GSTIN: ${comp.gstin}" else "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (active) {
                                    ApexStatusChip("Active", apexColors.success)
                                } else {
                                    OutlinedButton(onClick = { viewModel.switchCompany(comp.id) }) { Text("Switch") }
                                }
                                if (state.companies.size > 1) {
                                    ApexDeleteIconButton(
                                        contentDescription = "Delete company ${comp.name}",
                                        tag = "delete_company_${comp.id}",
                                        onClick = {
                                            pendingDelete = PendingDeleteTarget(
                                                section = "Company Profile",
                                                label = comp.name,
                                                warning = "This archives the company profile and hides it from active workspaces.",
                                                onConfirm = { viewModel.deleteCompany(comp) }
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }

            item {
                ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Appearance & Privacy", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ApexThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = state.settings.themeMode == mode,
                                onClick = { viewModel.setThemeMode(mode) },
                                label = { Text(mode.label) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Mask Financial Figures", style = MaterialTheme.typography.titleSmall)
                            Text("Hide currency values during screen sharing or client demos", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(
                            checked = state.settings.maskFinancials,
                            onCheckedChange = { viewModel.setMaskFinancials(it) }
                        )
                    }
                }
            }

            item {
                ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Role-Based Access Control (RBAC)", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    ApexDropdownSelector(
                        label = "Active RBAC Role",
                        options = ApexRbac.allRoles,
                        selected = state.settings.userRole,
                        onSelected = { viewModel.setUserRole(it) }
                    )
                    Spacer(Modifier.height(10.dp))
                    Text("Granted Permissions (${activePerms.size}/${ApexPermission.entries.size})", style = MaterialTheme.typography.labelMedium, color = apexColors.textMuted)
                    Spacer(Modifier.height(6.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ApexPermission.entries.forEach { perm ->
                            val granted = perm in activePerms
                            ApexStatusChip(
                                text = (if (granted) "✓ " else "✕ ") + perm.label,
                                color = if (granted) apexColors.success else apexColors.textMuted
                            )
                        }
                    }
                }
            }

            item {
                ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Backend Endpoint & Disaster Recovery", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(10.dp))
                    OutlinedTextField(
                        value = apiUrl,
                        onValueChange = { apiUrl = it },
                        label = { Text("Apex PHP/MySQL REST API Base URL") },
                        placeholder = { Text("https://api.yourdomain.com/api/v1") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { viewModel.setBackendApiUrl(apiUrl) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Save Backend Endpoint")
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                pendingBackupJson = ApexExportEngine.buildPortableWorkspaceJson(state)
                                backupSaver.launch("apex_studio_backup.json")
                            },
                            enabled = ApexPermission.DATA_EXPORT in activePerms,
                            modifier = Modifier.weight(1f).testTag("settings_backup_json_button")
                        ) {
                            Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Export JSON")
                        }
                        OutlinedButton(
                            onClick = {
                                backupImporter.launch(arrayOf("application/json", "text/plain"))
                            },
                            enabled = ApexPermission.SETTINGS_MANAGE in activePerms,
                            modifier = Modifier.weight(1f).testTag("settings_import_json_button")
                        ) {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Import JSON")
                        }
                    }
                }
            }
        }
    }

    if (showEditCompany && state.activeCompany != null) {
        val current = state.activeCompany
        var name by remember(current.id) { mutableStateOf(current.name) }
        var brand by remember(current.id) { mutableStateOf(current.brandName) }
        var gstin by remember(current.id) { mutableStateOf(current.gstin) }
        var city by remember(current.id) { mutableStateOf(current.city) }
        var st by remember(current.id) { mutableStateOf(current.state) }
        var currency by remember(current.id) { mutableStateOf(current.currency) }
        var fy by remember(current.id) { mutableStateOf(current.financialYear) }
        var prefix by remember(current.id) { mutableStateOf(current.invoicePrefix) }
        var upi by remember(current.id) { mutableStateOf(current.upiId) }

        AlertDialog(
            onDismissRequest = { showEditCompany = false },
            title = { Text("Edit Active Company Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Company Legal Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = brand, onValueChange = { brand = it }, label = { Text("Brand Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = gstin, onValueChange = { gstin = it }, label = { Text("GSTIN") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("City") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = st, onValueChange = { st = it }, label = { Text("State") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ApexDropdownSelector("Currency", listOf("INR", "USD", "EUR", "GBP"), currency, { currency = it }, Modifier.weight(1f))
                        OutlinedTextField(value = fy, onValueChange = { fy = it }, label = { Text("FY") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = prefix, onValueChange = { prefix = it }, label = { Text("Invoice Prefix") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = upi, onValueChange = { upi = it }, label = { Text("UPI Payment ID") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateActiveCompany(name, brand, gstin, city, st, currency, fy, prefix, upi)
                        showEditCompany = false
                    },
                    enabled = name.isNotBlank()
                ) { Text("Save Profile") }
            },
            dismissButton = { TextButton(onClick = { showEditCompany = false }) { Text("Cancel") } }
        )
    }

    if (showAddCompany) {
        var name by remember { mutableStateOf("") }
        var gstin by remember { mutableStateOf("") }
        var city by remember { mutableStateOf("Pune") }
        var currency by remember { mutableStateOf("INR") }
        var prefix by remember { mutableStateOf("INV/2026-27/") }
        AlertDialog(
            onDismissRequest = { showAddCompany = false },
            title = { Text("Create New Business Profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Company Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = gstin, onValueChange = { gstin = it }, label = { Text("GSTIN (Optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = city, onValueChange = { city = it }, label = { Text("City") }, singleLine = true, modifier = Modifier.weight(1f))
                        ApexDropdownSelector("Currency", listOf("INR", "USD", "EUR", "GBP"), currency, { currency = it }, Modifier.weight(1f))
                    }
                    OutlinedTextField(value = prefix, onValueChange = { prefix = it }, label = { Text("Invoice Prefix") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.createAdditionalCompany(name, gstin, city, currency, prefix)
                        showAddCompany = false
                    },
                    enabled = name.isNotBlank()
                ) { Text("Create & Switch") }
            },
            dismissButton = { TextButton(onClick = { showAddCompany = false }) { Text("Cancel") } }
        )
    }

    ApexDeleteConfirmDialog(target = pendingDelete, onDismiss = { pendingDelete = null })
}
