package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.ApexExportEngine
import com.example.core.ApexPdfPrintEngine
import com.example.data.local.*
import com.example.data.repository.formatInrFromPaise
import com.example.ui.components.*
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalApexColors
import com.example.viewmodel.ApexStudioUiState
import com.example.viewmodel.ApexStudioViewModel

@Composable
fun CrmScreen(
    state: ApexStudioUiState,
    viewModel: ApexStudioViewModel,
    onBack: (() -> Unit)? = null
) {
    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedClientId by remember { mutableStateOf<String?>(null) }

    var showAddClient by remember { mutableStateOf(false) }
    var showAddLead by remember { mutableStateOf(false) }
    var showAddFollowUp by remember { mutableStateOf(false) }
    var showAddQuotation by remember { mutableStateOf(false) }
    var showAddContract by remember { mutableStateOf(false) }
    var showAddService by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<PendingDeleteTarget?>(null) }

    val context = LocalContext.current
    val currency = state.activeCompany?.currency ?: "INR"
    val masked = state.settings.maskFinancials
    val apexColors = LocalApexColors.current

    val selectedClient = state.clients.firstOrNull { it.id == selectedClientId }
    if (selectedClient != null) {
        BackHandler { selectedClientId = null }
        Client360Workspace(
            client = selectedClient,
            state = state,
            viewModel = viewModel,
            onBack = { selectedClientId = null }
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ApexModuleTopBar(
            title = "Apex CRM",
            subtitle = "${state.clients.size} clients • ${state.leads.size} leads • ${state.contracts.size} contracts",
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = {
                        when (selectedTab) {
                            0 -> showAddClient = true
                            1 -> showAddLead = true
                            2 -> showAddFollowUp = true
                            3 -> showAddQuotation = true
                            4 -> showAddContract = true
                            5 -> showAddService = true
                            else -> showAddClient = true
                        }
                    },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("crm_add_button")
                ) {
                    Icon(Icons.Default.AddCircle, contentDescription = "Add CRM Record", tint = apexColors.cyanAccent)
                }
            }
        )

        ApexTabRow(
            tabs = listOf("Clients", "Sales Pipeline", "Follow-ups", "Quotations", "Contracts", "Services"),
            selectedIndex = selectedTab,
            onSelect = { selectedTab = it }
        )

        if (selectedTab == 0) {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search client company, contact, GSTIN...") },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("crm_search_input")
            )
        }

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (selectedTab) {
                0 -> {
                    val filtered = state.clients.filter {
                        searchQuery.isBlank() ||
                            it.companyName.contains(searchQuery, true) ||
                            it.contactPerson.contains(searchQuery, true) ||
                            it.gstin.contains(searchQuery, true)
                    }
                    if (filtered.isEmpty()) {
                        item {
                            ApexEmptyState(
                                icon = Icons.Default.People,
                                title = "No clients yet",
                                description = "Clients created in CRM automatically sync to Projects, Quotations, Contracts, Invoices, Servers & Support Tickets.",
                                actionLabel = "Add Client",
                                onAction = { showAddClient = true }
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { client ->
                            val clientInvoices = state.invoices.filter { it.clientId == client.id && it.status != "Cancelled" }
                            val clientProjects = state.projects.count { it.clientId == client.id }
                            val contactsCount = state.clientContacts.count { it.clientId == client.id }
                            val outstanding = clientInvoices.sumOf { (it.totalPaise - it.paidPaise).coerceAtLeast(0L) }
                            ApexSurfaceCard(
                                onClick = { selectedClientId = client.id },
                                modifier = Modifier.fillMaxWidth().testTag("client_card_${client.id}")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(client.companyName, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "${client.contactPerson} • ${client.clientType} • $contactsCount extra contacts",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    ApexStatusChip(client.status, statusColorFor(client.status))
                                }
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "$clientProjects Projects • ${clientInvoices.size} Invoices",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = apexColors.cyanAccent
                                    )
                                    Text(
                                        "Due: ${formatInrFromPaise(outstanding, currency, masked)}",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (outstanding > 0) apexColors.warning else apexColors.success
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TextButton(
                                        onClick = {
                                            val clientPayments = state.payments.filter { it.clientId == client.id }
                                            ApexPdfPrintEngine.printClientStatement(
                                                context = context,
                                                company = state.activeCompany,
                                                client = client,
                                                invoices = clientInvoices,
                                                payments = clientPayments
                                            )
                                        },
                                        modifier = Modifier.testTag("print_statement_${client.id}")
                                    ) {
                                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Statement PDF")
                                    }
                                    ApexDeleteIconButton(
                                        contentDescription = "Delete client ${client.companyName}",
                                        tag = "delete_client_${client.id}",
                                        onClick = {
                                            pendingDelete = PendingDeleteTarget("Client", client.companyName) {
                                                viewModel.deleteClient(client)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                1 -> {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            ApexKpiCard(
                                label = "Total Pipeline",
                                value = formatInrFromPaise(state.metrics.totalPipelinePaise, currency, masked),
                                subtitle = "${state.metrics.openLeads} active deals",
                                icon = Icons.Default.FilterAlt,
                                accentColor = apexColors.cyanAccent,
                                modifier = Modifier.weight(1f)
                            )
                            ApexKpiCard(
                                label = "Weighted Value",
                                value = formatInrFromPaise(state.metrics.weightedPipelinePaise, currency, masked),
                                subtitle = "Amount × Probability",
                                icon = Icons.AutoMirrored.Filled.ShowChart,
                                accentColor = apexColors.violetAccent,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    if (state.leads.isEmpty()) {
                        item {
                            ApexEmptyState(
                                icon = Icons.Default.Leaderboard,
                                title = "Sales pipeline is empty",
                                description = "Track enquiries from LinkedIn, referrals, WhatsApp or website forms and convert Won deals into clients & projects.",
                                actionLabel = "Add Lead",
                                onAction = { showAddLead = true }
                            )
                        }
                    } else {
                        val stages = listOf("New Lead", "Contacted", "Qualified", "Quotation Sent", "Negotiation", "Won", "Lost")
                        items(state.leads, key = { it.id }) { lead ->
                            ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(lead.name, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "${lead.companyName.ifBlank { "Independent" }} • ${lead.interestedService}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    ApexStatusChip("${lead.stage} (${lead.probabilityPercent}%)", statusColorFor(lead.stage))
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "Est. Value: ${formatInrFromPaise(lead.estimatedBudgetPaise, currency, masked)} • Source: ${lead.source}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = apexColors.cyanAccent
                                )
                                if (lead.requirement.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(lead.requirement, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    val nextStageIdx = (stages.indexOf(lead.stage) + 1).coerceAtMost(stages.lastIndex)
                                    if (lead.stage != "Won" && lead.stage != "Lost") {
                                        OutlinedButton(
                                            onClick = { viewModel.updateLeadStage(lead, stages[nextStageIdx]) },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Advance -> ${stages[nextStageIdx]}", maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        }
                                    }
                                    if (lead.convertedClientId == null) {
                                        Button(
                                            onClick = { viewModel.convertLead(lead, createProject = true) },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Convert")
                                        }
                                    } else {
                                        ApexStatusChip("Converted", apexColors.success)
                                    }
                                    ApexDeleteIconButton(
                                        contentDescription = "Delete lead ${lead.name}",
                                        tag = "delete_lead_${lead.id}",
                                        onClick = {
                                            pendingDelete = PendingDeleteTarget("Lead", lead.name) {
                                                viewModel.deleteLead(lead)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                2 -> {
                    if (state.followUps.isEmpty()) {
                        item {
                            ApexEmptyState(
                                icon = Icons.Default.EventRepeat,
                                title = "No follow-ups scheduled",
                                description = "Schedule client calls, quotation reviews, payment reminders, or renewal follow-ups.",
                                actionLabel = "Schedule Follow-up",
                                onAction = { showAddFollowUp = true }
                            )
                        }
                    } else {
                        items(state.followUps, key = { it.id }) { fu ->
                            val clientName = state.clients.firstOrNull { it.id == fu.clientId }?.companyName
                            ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                                        Checkbox(
                                            checked = fu.status == "Completed",
                                            onCheckedChange = { viewModel.toggleFollowUpDone(fu) }
                                        )
                                        Column {
                                            Text(fu.title, style = MaterialTheme.typography.titleMedium)
                                            Text(
                                                "${clientName ?: "General"} • ${fu.channel} • Due ${fu.dueDate}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        ApexStatusChip(fu.status, statusColorFor(fu.status))
                                        ApexDeleteIconButton(
                                            contentDescription = "Delete follow-up ${fu.title}",
                                            tag = "delete_followup_${fu.id}",
                                            onClick = {
                                                pendingDelete = PendingDeleteTarget("Follow-up", fu.title) {
                                                    viewModel.deleteFollowUp(fu)
                                                }
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                3 -> {
                    if (state.quotations.isEmpty()) {
                        item {
                            ApexEmptyState(
                                icon = Icons.Default.Description,
                                title = "No quotations created",
                                description = "Build GST-ready software quotations, share Markdown proposals, and onboard approved deals directly into projects.",
                                actionLabel = "Create Quotation",
                                onAction = { showAddQuotation = true }
                            )
                        }
                    } else {
                        items(state.quotations, key = { it.id }) { q ->
                            val client = state.clients.firstOrNull { it.id == q.clientId }
                            val clientName = client?.companyName ?: "Client"
                            ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(q.quoteNumber, style = MaterialTheme.typography.labelMedium, color = apexColors.cyanAccent)
                                        Text(q.title, style = MaterialTheme.typography.titleMedium)
                                        Text("$clientName • Valid until ${q.validUntil}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    ApexStatusChip(q.status, statusColorFor(q.status))
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    "Total: ${formatInrFromPaise(q.totalPaise, currency, masked)} (incl. ${q.gstRatePercent}% GST)",
                                    style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = apexColors.success
                                )
                                if (q.scopeSummary.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(q.scopeSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            ApexPdfPrintEngine.printQuotation(
                                                context = context,
                                                quotation = q,
                                                company = state.activeCompany,
                                                client = client
                                            )
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("print_quotation_${q.id}")
                                    ) {
                                        Icon(Icons.Default.Print, contentDescription = "Print Quotation PDF", modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("PDF")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val md = ApexExportEngine.buildProposalSowMarkdown(
                                                quotation = q,
                                                clientName = clientName,
                                                companyName = state.activeCompany?.name ?: "Apex Business Studio",
                                                currency = currency
                                            )
                                            val share = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_SUBJECT, "Proposal & SOW ${q.quoteNumber} - ${q.title}")
                                                putExtra(Intent.EXTRA_TEXT, md)
                                            }
                                            context.startActivity(Intent.createChooser(share, "Share Proposal / SOW"))
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("share_sow_${q.id}")
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("SOW")
                                    }
                                    if (q.status != "Accepted") {
                                        OutlinedButton(
                                            onClick = { viewModel.updateQuotationStatus(q, "Sent") },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                        ) { Text("Sent") }
                                        Button(
                                            onClick = { viewModel.updateQuotationStatus(q, "Accepted") },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                        ) { Text("Approve") }
                                    } else {
                                        Button(
                                            onClick = { viewModel.convertQuotationToProject(q) },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Text("Onboard")
                                        }
                                    }
                                    ApexDeleteIconButton(
                                        contentDescription = "Delete quotation ${q.quoteNumber}",
                                        tag = "delete_quotation_${q.id}",
                                        onClick = {
                                            pendingDelete = PendingDeleteTarget("Quotation", "${q.quoteNumber} (${q.title})") {
                                                viewModel.deleteQuotation(q)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                4 -> {
                    if (state.contracts.isEmpty()) {
                        item {
                            ApexEmptyState(
                                icon = Icons.Default.Gavel,
                                title = "No contracts or AMCs tracked",
                                description = "Manage development agreements, annual maintenance contracts, hosting SLAs, and included support hours.",
                                actionLabel = "Add Contract",
                                onAction = { showAddContract = true }
                            )
                        }
                    } else {
                        items(state.contracts, key = { it.id }) { c ->
                            val clientName = state.clients.firstOrNull { it.id == c.clientId }?.companyName ?: "Client"
                            ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(c.contractNumber, style = MaterialTheme.typography.labelMedium, color = apexColors.cyanAccent)
                                        Text(c.contractType, style = MaterialTheme.typography.titleMedium)
                                        Text("$clientName • ${c.startDate} to ${c.endDate}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    ApexStatusChip(c.status, statusColorFor(c.status))
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "${c.billingFrequency} • ${c.includedSupportHours}h support incl.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        formatInrFromPaise(c.contractValuePaise, currency, masked),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = apexColors.success
                                    )
                                }
                                Spacer(Modifier.height(10.dp))
                                val contractClient = state.clients.firstOrNull { it.id == c.clientId }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            ApexPdfPrintEngine.printContractAgreement(
                                                context = context,
                                                contract = c,
                                                company = state.activeCompany,
                                                client = contractClient
                                            )
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("print_contract_${c.id}")
                                    ) {
                                        Icon(Icons.Default.Print, contentDescription = "Print Contract PDF", modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("PDF")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val summaryText = buildString {
                                                appendLine("Contract / AMC Summary — ${c.contractNumber}")
                                                appendLine("Client: $clientName")
                                                appendLine("Type: ${c.contractType} (${c.status})")
                                                appendLine("Period: ${c.startDate} to ${c.endDate}")
                                                appendLine("Billing: ${c.billingFrequency} • Value: ${formatInrFromPaise(c.contractValuePaise, currency, false)}")
                                                appendLine("Included Support: ${c.includedSupportHours} hrs")
                                                if (c.notes.isNotBlank()) appendLine("Terms: ${c.notes}")
                                            }
                                            val share = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_SUBJECT, "Contract ${c.contractNumber} - $clientName")
                                                putExtra(Intent.EXTRA_TEXT, summaryText)
                                            }
                                            context.startActivity(Intent.createChooser(share, "Share Contract Summary"))
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("share_contract_${c.id}")
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Share")
                                    }
                                    if (c.status != "Renewed" && c.status != "Completed") {
                                        OutlinedButton(
                                            onClick = { viewModel.updateContractStatus(c, "Renewed") },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("renew_contract_${c.id}")
                                        ) { Text("Renewed") }
                                        Button(
                                            onClick = { viewModel.updateContractStatus(c, "Completed") },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("complete_contract_${c.id}")
                                        ) { Text("Complete") }
                                    }
                                    ApexDeleteIconButton(
                                        contentDescription = "Delete contract ${c.contractNumber}",
                                        tag = "delete_contract_${c.id}",
                                        onClick = {
                                            pendingDelete = PendingDeleteTarget("Contract", c.contractNumber) {
                                                viewModel.deleteContract(c)
                                            }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                5 -> {
                    if (state.services.isEmpty()) {
                        item {
                            ApexEmptyState(
                                icon = Icons.Default.DesignServices,
                                title = "Service catalog is empty",
                                description = "Define standard agency offerings with default rates, SAC codes, and GST rates for quick quotations.",
                                actionLabel = "Add Service",
                                onAction = { showAddService = true }
                            )
                        }
                    } else {
                        items(state.services, key = { it.id }) { svc ->
                            ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(svc.name, style = MaterialTheme.typography.titleMedium)
                                        Text("${svc.category} • ${svc.pricingModel} • ${svc.estimatedDuration}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(
                                        formatInrFromPaise(svc.defaultRatePaise, currency, masked),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = apexColors.cyanAccent
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(svc.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Spacer(Modifier.height(4.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("SAC ${svc.sacCode} • GST ${svc.gstRatePercent}%", style = MaterialTheme.typography.labelSmall, color = apexColors.textMuted)
                                    ApexDeleteIconButton(
                                        contentDescription = "Delete service ${svc.name}",
                                        tag = "delete_service_${svc.id}",
                                        onClick = {
                                            pendingDelete = PendingDeleteTarget("Service", svc.name) {
                                                viewModel.deleteService(svc)
                                            }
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

    if (showAddClient) {
        AddClientDialog(
            onDismiss = { showAddClient = false },
            onSave = { company, contact, type, email, mobile, gstin, industry, status, notes ->
                viewModel.addClient(company, contact, type, email, mobile, gstin, industry, status, notes)
                showAddClient = false
            }
        )
    }

    if (showAddLead) {
        AddLeadDialog(
            services = state.services.map { it.name }.ifEmpty { listOf("Native Android Application", "React Web Application", "PHP REST API") },
            onDismiss = { showAddLead = false },
            onSave = { name, company, contact, service, budget, prob, stage, source, req ->
                viewModel.addLead(name, company, contact, service, budget, prob, stage, source, req)
                showAddLead = false
            }
        )
    }

    if (showAddFollowUp) {
        AddFollowUpDialog(
            clients = state.clients,
            onDismiss = { showAddFollowUp = false },
            onSave = { title, date, channel, clientId, notes ->
                viewModel.addFollowUp(title, date, channel, clientId, notes)
                showAddFollowUp = false
            }
        )
    }

    if (showAddQuotation) {
        AddQuotationDialog(
            clients = state.clients,
            onDismiss = { showAddQuotation = false },
            onSave = { clientId, title, sub, disc, gst, valid, scope ->
                viewModel.addQuotation(clientId, title, sub, disc, gst, valid, scope)
                showAddQuotation = false
            }
        )
    }

    if (showAddContract) {
        AddContractDialog(
            clients = state.clients,
            onDismiss = { showAddContract = false },
            onSave = { cid, type, start, end, value, freq, hrs, notes ->
                viewModel.addContract(cid, type, start, end, value, freq, hrs, notes)
                showAddContract = false
            }
        )
    }

    if (showAddService) {
        var name by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("Mobile App") }
        var pricingModel by remember { mutableStateOf("Fixed") }
        var defaultRate by remember { mutableStateOf("75000") }
        var duration by remember { mutableStateOf("4-6 Weeks") }
        var sacCode by remember { mutableStateOf("998314") }
        var gstRate by remember { mutableStateOf("18") }
        var desc by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddService = false },
            title = { Text("Add Service Catalog Offering") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Service Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ApexDropdownSelector("Category", listOf("Mobile App", "Web App", "API & Backend", "Cloud & DevOps", "AMC / Support", "UI/UX Design"), category, { category = it }, Modifier.weight(1f))
                        ApexDropdownSelector("Pricing", listOf("Fixed", "Monthly Retainer", "Hourly", "Milestone"), pricingModel, { pricingModel = it }, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = defaultRate, onValueChange = { defaultRate = it }, label = { Text("Default Rate") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = duration, onValueChange = { duration = it }, label = { Text("Est. Duration") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = sacCode, onValueChange = { sacCode = it }, label = { Text("SAC Code") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = gstRate, onValueChange = { gstRate = it }, label = { Text("GST %") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = desc, onValueChange = { desc = it }, label = { Text("Deliverables / Description") }, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addServiceCatalogItem(
                            name = name,
                            category = category,
                            pricingModel = pricingModel,
                            defaultRateRupees = defaultRate.toDoubleOrNull() ?: 0.0,
                            estimatedDuration = duration,
                            sacCode = sacCode,
                            gstRatePercent = gstRate.toIntOrNull() ?: 18,
                            description = desc
                        )
                        showAddService = false
                    },
                    enabled = name.isNotBlank()
                ) { Text("Save Service") }
            },
            dismissButton = { TextButton(onClick = { showAddService = false }) { Text("Cancel") } }
        )
    }

    ApexDeleteConfirmDialog(target = pendingDelete, onDismiss = { pendingDelete = null })
}

@Composable
private fun Client360Workspace(
    client: ClientEntity,
    state: ApexStudioUiState,
    viewModel: ApexStudioViewModel,
    onBack: () -> Unit
) {
    var showAddContact by remember { mutableStateOf(false) }
    var showAddComm by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<PendingDeleteTarget?>(null) }

    val currency = state.activeCompany?.currency ?: "INR"
    val masked = state.settings.maskFinancials
    val apexColors = LocalApexColors.current

    val clientContacts = state.clientContacts.filter { it.clientId == client.id }
    val clientContracts = state.contracts.filter { it.clientId == client.id }
    val clientComms = state.communicationLogs.filter { it.clientId == client.id }
    val clientProjects = state.projects.filter { it.clientId == client.id }
    val clientInvoices = state.invoices.filter { it.clientId == client.id && it.status != "Cancelled" }
    val clientPayments = state.payments.filter { it.clientId == client.id }
    val clientServers = state.servers.filter { it.clientId == client.id }
    val clientMonitors = state.monitors.filter { it.clientId == client.id }
    val clientTickets = state.supportTickets.filter { it.clientId == client.id }

    val totalInvoiced = clientInvoices.sumOf { it.totalPaise }
    val totalPaid = clientPayments.sumOf { it.amountPaise }
    val outstanding = clientInvoices.sumOf { (it.totalPaise - it.paidPaise).coerceAtLeast(0L) }

    Column(modifier = Modifier.fillMaxSize()) {
        ApexModuleTopBar(
            title = client.companyName,
            subtitle = "Client 360° • ${client.contactPerson} • ${client.status}",
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = { showAddComm = true },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("client360_add_comm_button")
                ) {
                    Icon(Icons.Default.Forum, contentDescription = "Log Communication", tint = apexColors.violetAccent)
                }
                IconButton(onClick = { showAddContact = true }, modifier = Modifier.minimumInteractiveComponentSize()) {
                    Icon(Icons.Default.PersonAdd, contentDescription = "Add Contact Person", tint = apexColors.cyanAccent)
                }
            }
        )
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ApexKpiCard(
                        label = "Invoiced Value",
                        value = formatInrFromPaise(totalInvoiced, currency, masked),
                        subtitle = "Paid: ${formatInrFromPaise(totalPaid, currency, masked)}",
                        icon = Icons.Default.Payments,
                        accentColor = apexColors.success,
                        modifier = Modifier.weight(1f)
                    )
                    ApexKpiCard(
                        label = "Outstanding",
                        value = formatInrFromPaise(outstanding, currency, masked),
                        subtitle = "${clientProjects.size} projects • ${clientTickets.size} tickets",
                        icon = Icons.Default.AccountBalance,
                        accentColor = if (outstanding > 0) apexColors.warning else apexColors.cyanAccent,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            item {
                ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Stakeholder Contacts (${clientContacts.size + 1})", style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = { showAddContact = true }) { Text("+ Add") }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("${client.contactPerson} (Primary) • ${client.mobile.ifBlank { client.email }}", style = MaterialTheme.typography.bodyMedium)
                    clientContacts.forEach { contact ->
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${contact.name} ${if (contact.designation.isNotBlank()) "• ${contact.designation}" else ""}", style = MaterialTheme.typography.titleSmall)
                                Text(listOf(contact.email, contact.mobile).filter { it.isNotBlank() }.joinToString(" • "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                                if (contact.isBilling) ApexStatusChip("Billing", apexColors.success)
                                if (contact.isTechnical) ApexStatusChip("Tech", apexColors.cyanAccent)
                                if (contact.isDecisionMaker) ApexStatusChip("Decision", apexColors.violetAccent)
                                ApexDeleteIconButton(
                                    contentDescription = "Delete contact ${contact.name}",
                                    tag = "delete_contact_${contact.id}",
                                    onClick = {
                                        pendingDelete = PendingDeleteTarget("Contact", contact.name) {
                                            viewModel.deleteClientContact(contact)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
            item {
                ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Contracts & AMC (${clientContracts.size})", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    if (clientContracts.isEmpty()) {
                        Text("No active contracts linked.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    } else {
                        clientContracts.forEach { c ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text("${c.contractNumber} • ${c.contractType}", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
                                Text(formatInrFromPaise(c.contractValuePaise, currency, masked), style = MaterialTheme.typography.labelSmall, color = apexColors.success)
                            }
                        }
                    }
                }
            }
            item {
                ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Communication Timeline (${clientComms.size})", style = MaterialTheme.typography.titleMedium)
                        TextButton(onClick = { showAddComm = true }) { Text("+ Log") }
                    }
                    Spacer(Modifier.height(6.dp))
                    if (clientComms.isEmpty()) {
                        Text(
                            "No calls, meetings, approvals, or WhatsApp summaries recorded yet.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        clientComms.forEach { entry ->
                            val projName = entry.projectId?.let { pid -> clientProjects.firstOrNull { it.id == pid }?.name }
                            Column(modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(entry.subject, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        ApexStatusChip(entry.channel, apexColors.violetAccent)
                                        ApexDeleteIconButton(
                                            contentDescription = "Delete communication log ${entry.subject}",
                                            tag = "delete_comm_${entry.id}",
                                            onClick = {
                                                pendingDelete = PendingDeleteTarget("Communication Log", entry.subject) {
                                                    viewModel.deleteCommunicationLog(entry)
                                                }
                                            }
                                        )
                                    }
                                }
                                if (entry.summary.isNotBlank()) {
                                    Spacer(Modifier.height(2.dp))
                                    Text(entry.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    buildString {
                                        append("${entry.loggedDate} • By ${entry.loggedBy}")
                                        if (projName != null) append(" • Project: $projName")
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = apexColors.textMuted
                                )
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        }
                    }
                }
            }
            item {
                ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Text("Linked Projects (${clientProjects.size}) & Infrastructure", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.height(6.dp))
                    clientProjects.forEach { p ->
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(p.name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                            ApexStatusChip(p.status, statusColorFor(p.status))
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Text("Servers: ${clientServers.size} • Website Monitors: ${clientMonitors.size}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }

    ApexDeleteConfirmDialog(target = pendingDelete, onDismiss = { pendingDelete = null })

    if (showAddComm) {
        var channel by remember { mutableStateOf("Phone Call") }
        var subject by remember { mutableStateOf("") }
        var summary by remember { mutableStateOf("") }
        var selectedProject by remember { mutableStateOf("General Client") }

        AlertDialog(
            onDismissRequest = { showAddComm = false },
            title = { Text("Log Client Communication") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ApexDropdownSelector(
                        label = "Channel / Type",
                        options = listOf("Phone Call", "Meeting Notes", "Email", "WhatsApp Summary", "Client Approval", "Requirement Change"),
                        selected = channel,
                        onSelected = { channel = it }
                    )
                    if (clientProjects.isNotEmpty()) {
                        ApexDropdownSelector(
                            label = "Linked Project",
                            options = listOf("General Client") + clientProjects.map { it.name },
                            selected = selectedProject,
                            onSelected = { selectedProject = it }
                        )
                    }
                    OutlinedTextField(
                        value = subject,
                        onValueChange = { subject = it },
                        label = { Text("Subject / Topic *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = summary,
                        onValueChange = { summary = it },
                        label = { Text("Key Decisions & Summary") },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 84.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val pid = clientProjects.firstOrNull { it.name == selectedProject }?.id
                        viewModel.addCommunicationLog(client.id, pid, channel, subject, summary)
                        showAddComm = false
                    },
                    enabled = subject.isNotBlank()
                ) { Text("Save Log") }
            },
            dismissButton = { TextButton(onClick = { showAddComm = false }) { Text("Cancel") } }
        )
    }

    if (showAddContact) {
        var name by remember { mutableStateOf("") }
        var designation by remember { mutableStateOf("") }
        var email by remember { mutableStateOf("") }
        var mobile by remember { mutableStateOf("") }
        var isBilling by remember { mutableStateOf(false) }
        var isTech by remember { mutableStateOf(false) }
        var isDecision by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showAddContact = false },
            title = { Text("Add Client Contact") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Full Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = designation, onValueChange = { designation = it }, label = { Text("Designation (e.g. CTO, Accounts)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = mobile, onValueChange = { mobile = it }, label = { Text("Mobile / WhatsApp") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(selected = isBilling, onClick = { isBilling = !isBilling }, label = { Text("Billing") })
                        FilterChip(selected = isTech, onClick = { isTech = !isTech }, label = { Text("Tech") })
                        FilterChip(selected = isDecision, onClick = { isDecision = !isDecision }, label = { Text("Decision") })
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addClientContact(client.id, name, designation, email, mobile, false, isBilling, isTech, isDecision)
                        showAddContact = false
                    },
                    enabled = name.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddContact = false }) { Text("Cancel") } }
        )
    }
}

@Composable
fun AddClientDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, String, String, String, String) -> Unit
) {
    var company by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    var clientType by remember { mutableStateOf("Small Business") }
    var email by remember { mutableStateOf("") }
    var mobile by remember { mutableStateOf("") }
    var gstin by remember { mutableStateOf("") }
    var industry by remember { mutableStateOf("Software / Tech") }
    var status by remember { mutableStateOf("Active") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New CRM Client") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = company, onValueChange = { company = it }, label = { Text("Company Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = contact, onValueChange = { contact = it }, label = { Text("Primary Contact Person") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                ApexDropdownSelector("Client Category", listOf("Small Business", "Startup", "Enterprise", "Interior Contractor", "Retail Business", "Individual"), clientType, { clientType = it })
                OutlinedTextField(value = email, onValueChange = { email = it }, label = { Text("Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = mobile, onValueChange = { mobile = it }, label = { Text("Mobile / WhatsApp") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = gstin, onValueChange = { gstin = it }, label = { Text("GSTIN (Optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(company, contact, clientType, email, mobile, gstin, industry, status, notes) },
                enabled = company.isNotBlank()
            ) { Text("Save Client") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun AddLeadDialog(
    services: List<String>,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, Double, Int, String, String, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var company by remember { mutableStateOf("") }
    var contact by remember { mutableStateOf("") }
    var service by remember { mutableStateOf(services.firstOrNull() ?: "Native Android Application") }
    var budget by remember { mutableStateOf("100000") }
    var prob by remember { mutableStateOf("40") }
    var stage by remember { mutableStateOf("New Lead") }
    var source by remember { mutableStateOf("Referral") }
    var req by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Sales Lead") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Lead Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = company, onValueChange = { company = it }, label = { Text("Company") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = contact, onValueChange = { contact = it }, label = { Text("Phone or Email") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                ApexDropdownSelector("Interested Service", services, service, { service = it })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = budget, onValueChange = { budget = it }, label = { Text("Est. Budget") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = prob, onValueChange = { prob = it }, label = { Text("Prob %") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                ApexDropdownSelector("Lead Source", listOf("Referral", "LinkedIn", "Website Enquiry", "WhatsApp", "Instagram", "Campaign"), source, { source = it })
                OutlinedTextField(value = req, onValueChange = { req = it }, label = { Text("Requirement Summary") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(name, company, contact, service, budget.toDoubleOrNull() ?: 0.0, prob.toIntOrNull() ?: 30, stage, source, req)
                },
                enabled = name.isNotBlank()
            ) { Text("Add Lead") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun AddFollowUpDialog(
    clients: List<ClientEntity>,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String?, String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("") }
    var channel by remember { mutableStateOf("Phone") }
    var selectedClientName by remember { mutableStateOf(clients.firstOrNull()?.companyName ?: "None") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Schedule Follow-up") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Follow-up Action *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                if (clients.isNotEmpty()) {
                    ApexDropdownSelector("Client", listOf("None") + clients.map { it.companyName }, selectedClientName, { selectedClientName = it })
                }
                OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Due Date (DD-MM-YYYY)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                ApexDropdownSelector("Channel", listOf("Phone", "WhatsApp", "Email", "Meeting"), channel, { channel = it })
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cid = clients.firstOrNull { it.companyName == selectedClientName }?.id
                    onSave(title, date, channel, cid, notes)
                },
                enabled = title.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun AddQuotationDialog(
    clients: List<ClientEntity>,
    onDismiss: () -> Unit,
    onSave: (String, String, Double, Double, Int, String, String) -> Unit
) {
    var selectedClientName by remember { mutableStateOf(clients.firstOrNull()?.companyName ?: "") }
    var title by remember { mutableStateOf("") }
    var subtotal by remember { mutableStateOf("100000") }
    var discount by remember { mutableStateOf("0") }
    var gst by remember { mutableStateOf("18") }
    var validUntil by remember { mutableStateOf("") }
    var scope by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Quotation") },
        text = {
            if (clients.isEmpty()) {
                Text("Please add a client in CRM first before creating a quotation.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ApexDropdownSelector("Client *", clients.map { it.companyName }, selectedClientName, { selectedClientName = it })
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Quotation Title *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = subtotal, onValueChange = { subtotal = it }, label = { Text("Subtotal") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = discount, onValueChange = { discount = it }, label = { Text("Discount") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = gst, onValueChange = { gst = it }, label = { Text("GST %") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = validUntil, onValueChange = { validUntil = it }, label = { Text("Valid Until") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = scope, onValueChange = { scope = it }, label = { Text("Scope & Deliverables") }, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            if (clients.isNotEmpty()) {
                Button(
                    onClick = {
                        val cid = clients.firstOrNull { it.companyName == selectedClientName }?.id.orEmpty()
                        onSave(cid, title, subtotal.toDoubleOrNull() ?: 0.0, discount.toDoubleOrNull() ?: 0.0, gst.toIntOrNull() ?: 18, validUntil, scope)
                    },
                    enabled = title.isNotBlank() && selectedClientName.isNotBlank()
                ) { Text("Create") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun AddContractDialog(
    clients: List<ClientEntity>,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, Double, String, Int, String) -> Unit
) {
    var selectedClient by remember { mutableStateOf(clients.firstOrNull()?.companyName ?: "") }
    var type by remember { mutableStateOf("Annual Maintenance Contract") }
    var start by remember { mutableStateOf("") }
    var end by remember { mutableStateOf("") }
    var value by remember { mutableStateOf("48000") }
    var freq by remember { mutableStateOf("Annual") }
    var hours by remember { mutableStateOf("24") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Contract / AMC") },
        text = {
            if (clients.isEmpty()) {
                Text("Add a client in CRM first.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ApexDropdownSelector("Client *", clients.map { it.companyName }, selectedClient, { selectedClient = it })
                    ApexDropdownSelector("Agreement Type", listOf("Annual Maintenance Contract", "Development Agreement", "Hosting & VPS SLA", "Monthly Retainer", "Support Agreement"), type, { type = it })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = start, onValueChange = { start = it }, label = { Text("Start DD-MM-YYYY") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = end, onValueChange = { end = it }, label = { Text("End DD-MM-YYYY") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = value, onValueChange = { value = it }, label = { Text("Value") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = hours, onValueChange = { hours = it }, label = { Text("Support Hrs") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    ApexDropdownSelector("Billing Frequency", listOf("Annual", "Quarterly", "Monthly", "Milestone-based"), freq, { freq = it })
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("SLA / Terms Notes") }, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            if (clients.isNotEmpty()) {
                Button(
                    onClick = {
                        val cid = clients.firstOrNull { it.companyName == selectedClient }?.id.orEmpty()
                        onSave(cid, type, start, end, value.toDoubleOrNull() ?: 0.0, freq, hours.toIntOrNull() ?: 24, notes)
                    },
                    enabled = selectedClient.isNotBlank()
                ) { Text("Save Contract") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
