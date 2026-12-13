package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.*
import com.example.data.local.*
import com.example.data.repository.formatInrFromPaise
import com.example.ui.components.*
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalApexColors
import com.example.viewmodel.ApexStudioUiState
import com.example.viewmodel.ApexStudioViewModel

@Composable
fun InvoiceStudioScreen(
    state: ApexStudioUiState,
    viewModel: ApexStudioViewModel,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val apexColors = LocalApexColors.current
    val company = state.activeCompany
    val currency = company?.currency ?: "INR"
    val masked = state.settings.maskFinancials

    var selectedTab by remember { mutableIntStateOf(0) }
    var searchQuery by remember { mutableStateOf("") }
    var statusFilter by remember { mutableStateOf("All") }

    // Wizard & Preview modal states
    var showWizard by remember { mutableStateOf(false) }
    var editingInvoice by remember { mutableStateOf<InvoiceEntity?>(null) }
    var wizardInitialTemplateId by remember { mutableStateOf<String?>(null) }
    var previewInvoice by remember { mutableStateOf<InvoiceEntity?>(null) }
    var samplePreviewTemplate by remember { mutableStateOf<InvoiceTemplateId?>(null) }

    // Action dialogs
    var showCreditDebitDialog by remember { mutableStateOf(false) }
    var creditDebitTargetInvoice by remember { mutableStateOf<InvoiceEntity?>(null) }
    var showRecurringDialog by remember { mutableStateOf(false) }
    var showBankDialog by remember { mutableStateOf(false) }
    var paymentTargetInvoice by remember { mutableStateOf<InvoiceEntity?>(null) }
    var reminderTargetInvoice by remember { mutableStateOf<InvoiceEntity?>(null) }
    var pendingDelete by remember { mutableStateOf<PendingDeleteTarget?>(null) }

    val draftCount = remember(state.invoices) { state.invoices.count { it.status.equals("Draft", true) } }
    val defaultBank = remember(state.bankAccounts) {
        state.bankAccounts.firstOrNull { it.isDefault } ?: state.bankAccounts.firstOrNull()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ApexModuleTopBar(
            title = "Invoice Studio",
            subtitle = "10 PDF Templates • Multi-Line GST • Recurring & Notes",
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = {
                        when (selectedTab) {
                            2 -> {
                                creditDebitTargetInvoice = null
                                showCreditDebitDialog = true
                            }
                            3 -> showRecurringDialog = true
                            4 -> showBankDialog = true
                            else -> {
                                editingInvoice = null
                                wizardInitialTemplateId = state.settings.defaultInvoiceTemplateId
                                showWizard = true
                            }
                        }
                    },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("invoice_studio_add_btn")
                ) {
                    Icon(Icons.Default.AddCircle, contentDescription = "Create New", tint = apexColors.cyanAccent)
                }
            }
        )

        ApexTabRow(
            tabs = listOf(
                "Invoices (${state.invoices.size})",
                "10 Templates",
                "Credit/Debit (${state.creditDebitNotes.size})",
                "Recurring (${state.recurringInvoices.size})",
                "Bank & GST"
            ),
            selectedIndex = selectedTab,
            onSelect = { selectedTab = it }
        )

        when (selectedTab) {
            0 -> StudioInvoicesTab(
                state = state,
                currency = currency,
                masked = masked,
                draftCount = draftCount,
                searchQuery = searchQuery,
                onSearchChange = { searchQuery = it },
                statusFilter = statusFilter,
                onStatusFilterChange = { statusFilter = it },
                onCreateNew = {
                    editingInvoice = null
                    wizardInitialTemplateId = state.settings.defaultInvoiceTemplateId
                    showWizard = true
                },
                onPreview = { previewInvoice = it },
                onEdit = {
                    editingInvoice = it
                    wizardInitialTemplateId = null
                    showWizard = true
                },
                onIssueDraft = { viewModel.issueDraftInvoice(it) },
                onDuplicate = { viewModel.duplicateStudioInvoice(it) },
                onDeleteInvoice = { inv ->
                    pendingDelete = PendingDeleteTarget(
                        section = "Invoice",
                        label = inv.invoiceNumber,
                        warning = if (inv.paidPaise > 0L) "This invoice has recorded payments." else null
                    ) { viewModel.deleteInvoice(inv) }
                },
                onCreditNote = {
                    creditDebitTargetInvoice = it
                    showCreditDebitDialog = true
                },
                onRecordPayment = { paymentTargetInvoice = it },
                onRemind = { reminderTargetInvoice = it }
            )

            1 -> StudioTemplatesGalleryTab(
                defaultTemplateId = state.settings.defaultInvoiceTemplateId,
                defaultAccentHex = state.settings.defaultInvoiceAccentHex,
                onSetDefault = { id, accent -> viewModel.setDefaultInvoiceTemplate(id, accent) },
                onPreviewSample = { tpl -> samplePreviewTemplate = tpl },
                onUseInWizard = { tpl ->
                    editingInvoice = null
                    wizardInitialTemplateId = tpl.id
                    showWizard = true
                }
            )

            2 -> StudioCreditDebitTab(
                state = state,
                currency = currency,
                masked = masked,
                onAddNote = {
                    creditDebitTargetInvoice = null
                    showCreditDebitDialog = true
                },
                onPrintNote = { note ->
                    val orig = state.invoices.firstOrNull { it.id == note.invoiceId }
                    val client = state.clients.firstOrNull { it.id == note.clientId }
                    InvoiceStudioTemplateRenderer.printCreditDebitNote(context, note, orig, company, client)
                },
                onDeleteNote = { note ->
                    pendingDelete = PendingDeleteTarget(note.noteType, note.noteNumber) {
                        viewModel.deleteCreditDebitNote(note)
                    }
                }
            )

            3 -> StudioRecurringRemindersTab(
                state = state,
                currency = currency,
                masked = masked,
                onAddSchedule = { showRecurringDialog = true },
                onToggleStatus = { viewModel.toggleRecurringInvoiceStatus(it) },
                onGenerateNow = { viewModel.generateInvoiceFromRecurring(it) },
                onDeleteSchedule = { rec ->
                    pendingDelete = PendingDeleteTarget("Recurring Schedule", rec.title) {
                        viewModel.deleteRecurringInvoice(rec)
                    }
                },
                onOpenReminder = { reminderTargetInvoice = it }
            )

            4 -> StudioBankAndReportsTab(
                state = state,
                currency = currency,
                masked = masked,
                onAddBank = { showBankDialog = true },
                onSetDefaultBank = { viewModel.setDefaultBankAccount(it.id) },
                onDeleteBank = { bank ->
                    pendingDelete = PendingDeleteTarget("Bank Account", "${bank.bankName} (${bank.accountNumber.takeLast(4)})") {
                        viewModel.deleteCompanyBankAccount(bank)
                    }
                }
            )
        }
    }

    // 5-Step Multi-Line Invoice Wizard
    if (showWizard) {
        InvoiceWizardDialog(
            state = state,
            viewModel = viewModel,
            editingInvoice = editingInvoice,
            initialTemplateId = wizardInitialTemplateId,
            onDismiss = {
                showWizard = false
                editingInvoice = null
                wizardInitialTemplateId = null
            }
        )
    }

    // Live Zoomable PDF Preview for an existing invoice
    previewInvoice?.let { inv ->
        val client = state.clients.firstOrNull { it.id == inv.clientId }
        val meta = state.invoiceStudioMeta.firstOrNull { it.invoiceId == inv.id }
        val calc = remember(inv, state) { buildStudioCalcForInvoice(inv, state) }
        val bank = meta?.bankAccountId?.let { id -> state.bankAccounts.firstOrNull { it.id == id } } ?: defaultBank
        val options = InvoiceTemplateOptions(
            template = InvoiceTemplateId.fromId(meta?.templateId ?: state.settings.defaultInvoiceTemplateId),
            accentColorHex = meta?.accentColorHex?.ifBlank { state.settings.defaultInvoiceAccentHex }
                ?: state.settings.defaultInvoiceAccentHex,
            pageSize = meta?.pageSize ?: "A4 Portrait",
            watermark = meta?.watermark ?: if (inv.status == "Draft") "DRAFT" else if (inv.status == "Paid") "PAID" else if (inv.status == "Cancelled") "CANCELLED" else "NONE"
        )
        InvoicePreviewDialog(
            invoice = inv,
            company = company,
            client = client,
            calc = calc,
            meta = meta,
            bankAccount = bank,
            initialOptions = options,
            onSetDefaultTemplate = { tplId, accent -> viewModel.setDefaultInvoiceTemplate(tplId, accent) },
            onDismiss = { previewInvoice = null }
        )
    }

    // Live Sample Preview from the 10-Template Gallery
    samplePreviewTemplate?.let { tpl ->
        val (sampleInv, sampleCalc, sampleOpts) = remember(tpl, state.settings.defaultInvoiceAccentHex, company) {
            buildSamplePreviewData(state, tpl, tpl.defaultAccentHex)
        }
        InvoicePreviewDialog(
            invoice = sampleInv,
            company = company,
            client = state.clients.firstOrNull(),
            calc = sampleCalc,
            meta = null,
            bankAccount = defaultBank,
            initialOptions = sampleOpts,
            onSetDefaultTemplate = { tplId, accent -> viewModel.setDefaultInvoiceTemplate(tplId, accent) },
            onDismiss = { samplePreviewTemplate = null }
        )
    }

    if (showCreditDebitDialog) {
        StudioCreditDebitNoteDialog(
            invoices = state.invoices,
            clients = state.clients,
            preselectedInvoice = creditDebitTargetInvoice,
            onDismiss = {
                showCreditDebitDialog = false
                creditDebitTargetInvoice = null
            },
            onSave = { inv, type, sub, gst, reason, ref ->
                viewModel.addCreditDebitNote(inv, type, sub, gst, reason, ref)
                showCreditDebitDialog = false
                creditDebitTargetInvoice = null
            }
        )
    }

    if (showRecurringDialog) {
        StudioRecurringDialog(
            clients = state.clients,
            defaultTemplateId = state.settings.defaultInvoiceTemplateId,
            onDismiss = { showRecurringDialog = false },
            onSave = { cid, title, freq, start, end, amt, gst, gstType, tplId, autoIssue, notes ->
                viewModel.addRecurringInvoice(cid, title, freq, start, end, amt, gst, gstType, tplId, autoIssue, notes)
                showRecurringDialog = false
            }
        )
    }

    if (showBankDialog) {
        StudioBankAccountDialog(
            defaultHolder = company?.name.orEmpty(),
            onDismiss = { showBankDialog = false },
            onSave = { holder, bank, branch, acc, ifsc, swift, upi, isDef ->
                viewModel.addCompanyBankAccount(holder, bank, branch, acc, ifsc, swift, upi, isDef)
                showBankDialog = false
            }
        )
    }

    paymentTargetInvoice?.let { inv ->
        val calc = remember(inv, state) { buildStudioCalcForInvoice(inv, state) }
        StudioRecordPaymentDialog(
            invoice = inv,
            balanceDuePaise = calc.outstandingBalancePaise,
            currency = currency,
            onDismiss = { paymentTargetInvoice = null },
            onSave = { amt, method, ref ->
                viewModel.recordInvoicePayment(inv, amt, method, ref)
                paymentTargetInvoice = null
            }
        )
    }

    reminderTargetInvoice?.let { inv ->
        val client = state.clients.firstOrNull { it.id == inv.clientId }
        val calc = remember(inv, state) { buildStudioCalcForInvoice(inv, state) }
        StudioPaymentReminderDialog(
            invoice = inv,
            client = client,
            company = company,
            balanceDuePaise = calc.outstandingBalancePaise,
            onDismiss = { reminderTargetInvoice = null }
        )
    }

    ApexDeleteConfirmDialog(target = pendingDelete, onDismiss = { pendingDelete = null })
}

@Composable
private fun StudioInvoicesTab(
    state: ApexStudioUiState,
    currency: String,
    masked: Boolean,
    draftCount: Int,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    statusFilter: String,
    onStatusFilterChange: (String) -> Unit,
    onCreateNew: () -> Unit,
    onPreview: (InvoiceEntity) -> Unit,
    onEdit: (InvoiceEntity) -> Unit,
    onIssueDraft: (InvoiceEntity) -> Unit,
    onDuplicate: (InvoiceEntity) -> Unit,
    onDeleteInvoice: (InvoiceEntity) -> Unit,
    onCreditNote: (InvoiceEntity) -> Unit,
    onRecordPayment: (InvoiceEntity) -> Unit,
    onRemind: (InvoiceEntity) -> Unit
) {
    val apexColors = LocalApexColors.current
    val m = state.metrics

    val filtered = remember(state.invoices, state.clients, searchQuery, statusFilter) {
        state.invoices.filter { inv ->
            val cName = state.clients.firstOrNull { it.id == inv.clientId }?.companyName.orEmpty()
            val matchStatus = statusFilter == "All" || inv.status.equals(statusFilter, true)
            val matchQuery = searchQuery.isBlank() ||
                inv.invoiceNumber.contains(searchQuery, true) ||
                cName.contains(searchQuery, true) ||
                inv.notes.contains(searchQuery, true)
            matchStatus && matchQuery
        }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ApexKpiCard(
                    label = "Total Billed",
                    value = formatInrFromPaise(m.totalInvoicedPaise, currency, masked),
                    subtitle = "$draftCount drafts saved",
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    accentColor = apexColors.cyanAccent,
                    modifier = Modifier.weight(1f)
                )
                ApexKpiCard(
                    label = "Outstanding",
                    value = formatInrFromPaise(m.outstandingReceivablesPaise, currency, masked),
                    subtitle = "Collected ${formatInrFromPaise(m.cashReceivedPaise, currency, masked)}",
                    icon = Icons.Default.AccountBalanceWallet,
                    accentColor = if (m.outstandingReceivablesPaise > 0) apexColors.warning else apexColors.success,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            Button(
                onClick = onCreateNew,
                modifier = Modifier.fillMaxWidth().testTag("studio_new_invoice_btn")
            ) {
                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Launch 5-Step Invoice Builder")
            }
        }

        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = onSearchChange,
                    placeholder = { Text("Search invoice #, client, or notes...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("studio_search_input")
                )
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(listOf("All", "Draft", "Issued", "Partial", "Paid", "Overdue", "Cancelled")) { st ->
                        FilterChip(
                            selected = statusFilter == st,
                            onClick = { onStatusFilterChange(st) },
                            label = { Text(st) },
                            modifier = Modifier.testTag("studio_filter_${st.lowercase()}")
                        )
                    }
                }
            }
        }

        if (filtered.isEmpty()) {
            item {
                ApexEmptyState(
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    title = if (state.invoices.isEmpty()) "No invoices yet" else "No matching invoices",
                    description = "Build multi-line GST or Non-GST invoices with 10 customizable PDF templates, HSN summaries, and payment tracking.",
                    actionLabel = "Create Invoice",
                    onAction = onCreateNew
                )
            }
        } else {
            items(filtered, key = { it.id }) { inv ->
                val client = state.clients.firstOrNull { it.id == inv.clientId }
                val meta = state.invoiceStudioMeta.firstOrNull { it.invoiceId == inv.id }
                val itemCount = state.invoiceLineItems.count { it.invoiceId == inv.id }.coerceAtLeast(1)
                val tpl = InvoiceTemplateId.fromId(meta?.templateId ?: state.settings.defaultInvoiceTemplateId)
                val appliedCredits = state.creditDebitNotes
                    .filter { it.invoiceId == inv.id && it.noteType.equals("Credit Note", true) && !it.status.equals("Cancelled", true) }
                    .sumOf { it.totalPaise }
                val balanceDue = (inv.totalPaise - inv.paidPaise - appliedCredits).coerceAtLeast(0L)
                val isDraft = inv.status.equals("Draft", true)

                ApexSurfaceCard(modifier = Modifier.fillMaxWidth().testTag("studio_inv_card_${inv.id}")) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(inv.invoiceNumber, style = MaterialTheme.typography.labelLarge, color = apexColors.cyanAccent)
                                Text("• ${tpl.displayName}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Text(client?.companyName ?: "Client", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${inv.invoiceType} • $itemCount items • Due ${inv.dueDate}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        ApexStatusChip(inv.status, statusColorFor(inv.status))
                    }

                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                formatInrFromPaise(inv.totalPaise, currency, masked),
                                style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily)
                            )
                            Text(
                                if (appliedCredits > 0L)
                                    "Due ${formatInrFromPaise(balanceDue, currency, masked)} (Credit -${formatInrFromPaise(appliedCredits, currency, masked)})"
                                else
                                    "Balance Due: ${formatInrFromPaise(balanceDue, currency, masked)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (balanceDue > 0L && !isDraft) apexColors.warning else apexColors.success
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilledTonalButton(
                                onClick = { onPreview(inv) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("studio_preview_${inv.id}")
                            ) {
                                Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("PDF")
                            }
                            if (isDraft) {
                                Button(
                                    onClick = { onIssueDraft(inv) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("studio_issue_${inv.id}")
                                ) { Text("Issue") }
                            } else if (balanceDue > 0L && !inv.status.equals("Cancelled", true)) {
                                Button(
                                    onClick = { onRecordPayment(inv) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.testTag("studio_pay_${inv.id}")
                                ) { Text("Pay") }
                            }
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                    Spacer(Modifier.height(6.dp))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            AssistChip(
                                onClick = { onEdit(inv) },
                                label = { Text("Edit") },
                                leadingIcon = { Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                        }
                        item {
                            AssistChip(
                                onClick = { onDuplicate(inv) },
                                label = { Text("Duplicate") },
                                leadingIcon = { Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp)) }
                            )
                        }
                        if (!isDraft && !inv.status.equals("Cancelled", true)) {
                            item {
                                AssistChip(
                                    onClick = { onCreditNote(inv) },
                                    label = { Text("Credit/Debit Note") },
                                    leadingIcon = { Icon(Icons.Default.NoteAdd, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                )
                            }
                            if (balanceDue > 0L) {
                                item {
                                    AssistChip(
                                        onClick = { onRemind(inv) },
                                        label = { Text("Remind") },
                                        leadingIcon = { Icon(Icons.Default.NotificationsActive, contentDescription = null, modifier = Modifier.size(16.dp)) }
                                    )
                                }
                            }
                        }
                        item {
                            AssistChip(
                                onClick = { onDeleteInvoice(inv) },
                                label = { Text("Delete", color = apexColors.error) },
                                leadingIcon = { Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp), tint = apexColors.error) },
                                modifier = Modifier.testTag("studio_delete_invoice_${inv.id}")
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioTemplatesGalleryTab(
    defaultTemplateId: String,
    defaultAccentHex: String,
    onSetDefault: (String, String) -> Unit,
    onPreviewSample: (InvoiceTemplateId) -> Unit,
    onUseInWizard: (InvoiceTemplateId) -> Unit
) {
    var selectedAccent by remember(defaultAccentHex) { mutableStateOf(defaultAccentHex) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Text("Brand Accent Color", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(INVOICE_STUDIO_ACCENT_SWATCHES) { (hex, label) ->
                        val color = parseHexColor(hex)
                        val isSelected = selectedAccent.equals(hex, true)
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Box(
                                modifier = Modifier
                                    .size(36.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .border(
                                        width = if (isSelected) 3.dp else 1.dp,
                                        color = if (isSelected) MaterialTheme.colorScheme.onSurface else Color.Transparent,
                                        shape = CircleShape
                                    )
                                    .clickable {
                                        selectedAccent = hex
                                        onSetDefault(defaultTemplateId, hex)
                                    }
                                    .testTag("gallery_accent_$hex")
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(label.substringBefore(" "), style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }
        }

        val pairs = InvoiceTemplateId.entries.chunked(2)
        items(pairs) { rowTemplates ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.fillMaxWidth()) {
                rowTemplates.forEach { tpl ->
                    val isDefault = tpl.id.equals(defaultTemplateId, true)
                    val headerColor = parseHexColor(tpl.headerBgHex, Color.White)
                    val accentColor = parseHexColor(tpl.defaultAccentHex)

                    ApexSurfaceCard(
                        onClick = { onPreviewSample(tpl) },
                        accentBorder = if (isDefault) accentColor else null,
                        modifier = Modifier.weight(1f).testTag("template_card_${tpl.id}")
                    ) {
                        // Stylized Miniature Invoice Thumbnail
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(106.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White)
                                .border(1.dp, Color(0xFFE2E8F0), RoundedCornerShape(8.dp))
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(headerColor)
                                    .padding(horizontal = 8.dp, vertical = 7.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .width(42.dp)
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(if (tpl.isDarkHeader) Color.White else accentColor)
                                )
                                Box(
                                    modifier = Modifier
                                        .width(24.dp)
                                        .height(6.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(accentColor)
                                )
                            }
                            Column(
                                modifier = Modifier.padding(8.dp),
                                verticalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(8.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .background(accentColor.copy(alpha = 0.2f))
                                )
                                repeat(3) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Box(Modifier.weight(2f).height(4.dp).background(Color(0xFFCBD5E1)))
                                        Box(Modifier.weight(1f).height(4.dp).background(Color(0xFFE2E8F0)))
                                    }
                                }
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                    Box(
                                        modifier = Modifier
                                            .width(40.dp)
                                            .height(10.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                            .background(accentColor)
                                    )
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                tpl.displayName,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            if (isDefault) {
                                Icon(Icons.Default.CheckCircle, contentDescription = "Default", tint = accentColor, modifier = Modifier.size(16.dp))
                            }
                        }
                        Text(
                            tpl.tagline,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { onSetDefault(tpl.id, selectedAccent) },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                modifier = Modifier.weight(1f)
                            ) { Text(if (isDefault) "Default" else "Set", style = MaterialTheme.typography.labelSmall) }
                            Button(
                                onClick = { onUseInWizard(tpl) },
                                contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                modifier = Modifier.weight(1f)
                            ) { Text("Use", style = MaterialTheme.typography.labelSmall) }
                        }
                    }
                }
                if (rowTemplates.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun StudioCreditDebitTab(
    state: ApexStudioUiState,
    currency: String,
    masked: Boolean,
    onAddNote: () -> Unit,
    onPrintNote: (CreditDebitNoteEntity) -> Unit,
    onDeleteNote: (CreditDebitNoteEntity) -> Unit
) {
    val apexColors = LocalApexColors.current
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Button(
                onClick = onAddNote,
                modifier = Modifier.fillMaxWidth().testTag("studio_add_cdn_btn")
            ) {
                Icon(Icons.Default.NoteAdd, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Issue Credit or Debit Note")
            }
        }
        if (state.creditDebitNotes.isEmpty()) {
            item {
                ApexEmptyState(
                    icon = Icons.Default.Receipt,
                    title = "No Credit or Debit Notes",
                    description = "Issue GST-compliant Credit Notes to adjust receivables or Debit Notes for scope additions.",
                    actionLabel = "Issue Note",
                    onAction = onAddNote
                )
            }
        } else {
            items(state.creditDebitNotes, key = { it.id }) { note ->
                val orig = state.invoices.firstOrNull { it.id == note.invoiceId }
                val client = state.clients.firstOrNull { it.id == note.clientId }
                val isCredit = note.noteType.equals("Credit Note", true)
                ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(note.noteNumber, style = MaterialTheme.typography.labelLarge, color = if (isCredit) apexColors.warning else apexColors.cyanAccent)
                            Text(client?.companyName ?: "Client", style = MaterialTheme.typography.titleMedium)
                            Text("Against ${orig?.invoiceNumber ?: "Invoice"} • ${note.issueDate}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        ApexStatusChip(note.noteType, if (isCredit) apexColors.warning else apexColors.cyanAccent)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(note.reason, style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            formatInrFromPaise(note.totalPaise, currency, masked),
                            style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMonoFontFamily)
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            OutlinedButton(onClick = { onPrintNote(note) }) {
                                Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Print PDF")
                            }
                            ApexDeleteIconButton(
                                contentDescription = "Delete ${note.noteNumber}",
                                tag = "studio_delete_note_${note.id}",
                                onClick = { onDeleteNote(note) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioRecurringRemindersTab(
    state: ApexStudioUiState,
    currency: String,
    masked: Boolean,
    onAddSchedule: () -> Unit,
    onToggleStatus: (RecurringInvoiceEntity) -> Unit,
    onGenerateNow: (RecurringInvoiceEntity) -> Unit,
    onDeleteSchedule: (RecurringInvoiceEntity) -> Unit,
    onOpenReminder: (InvoiceEntity) -> Unit
) {
    val apexColors = LocalApexColors.current
    val unpaidInvoices = remember(state.invoices) {
        state.invoices.filter { !it.status.equals("Draft", true) && !it.status.equals("Cancelled", true) && it.totalPaise > it.paidPaise }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Button(
                onClick = onAddSchedule,
                modifier = Modifier.fillMaxWidth().testTag("studio_add_recurring_btn")
            ) {
                Icon(Icons.Default.Repeat, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("New Recurring Billing Schedule")
            }
        }

        if (state.recurringInvoices.isEmpty()) {
            item {
                ApexEmptyState(
                    icon = Icons.Default.Repeat,
                    title = "No recurring schedules",
                    description = "Automate weekly, monthly, quarterly, or yearly retainer invoices with one-tap generation.",
                    actionLabel = "Create Schedule",
                    onAction = onAddSchedule
                )
            }
        } else {
            items(state.recurringInvoices, key = { it.id }) { rec ->
                val client = state.clients.firstOrNull { it.id == rec.clientId }
                val isActive = rec.status == "Active"
                ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(rec.title, style = MaterialTheme.typography.titleMedium)
                            Text("${client?.companyName ?: "Client"} • ${rec.frequency} • Next: ${rec.nextRunDate}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        ApexStatusChip(rec.status, if (isActive) apexColors.success else apexColors.warning)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "${formatInrFromPaise(rec.amountPaise, currency, masked)} + ${rec.gstRatePercent}% ${rec.gstType} • ${rec.generatedCount} generated",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily)
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onGenerateNow(rec) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                            modifier = Modifier.testTag("rec_generate_${rec.id}")
                        ) { Text("Generate Now") }
                        OutlinedButton(
                            onClick = { onToggleStatus(rec) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                        ) { Text(if (isActive) "Pause" else "Resume") }
                        IconButton(onClick = { onDeleteSchedule(rec) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete Schedule", tint = apexColors.error)
                        }
                    }
                }
            }
        }

        item {
            Spacer(Modifier.height(4.dp))
            Text("Payment Reminders Queue", style = MaterialTheme.typography.titleMedium)
            Text("Compose & send WhatsApp / Email reminders with embedded UPI links", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (unpaidInvoices.isEmpty()) {
            item {
                ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Text("All issued invoices are settled. No payment reminders needed.", style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else {
            items(unpaidInvoices, key = { "rem_${it.id}" }) { inv ->
                val client = state.clients.firstOrNull { it.id == inv.clientId }
                val overdue = InvoiceStudioEngine.daysOverdue(inv.dueDate)
                val due = (inv.totalPaise - inv.paidPaise).coerceAtLeast(0L)
                ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${inv.invoiceNumber} • ${client?.companyName ?: "Client"}", style = MaterialTheme.typography.titleSmall)
                            Text(
                                if (overdue > 0) "Overdue by $overdue days • Due ${formatInrFromPaise(due, currency, masked)}"
                                else "Due ${inv.dueDate} • ${formatInrFromPaise(due, currency, masked)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (overdue > 0) apexColors.error else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        FilledTonalButton(onClick = { onOpenReminder(inv) }) {
                            Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Remind")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StudioBankAndReportsTab(
    state: ApexStudioUiState,
    currency: String,
    masked: Boolean,
    onAddBank: () -> Unit,
    onSetDefaultBank: (CompanyBankAccountEntity) -> Unit,
    onDeleteBank: (CompanyBankAccountEntity) -> Unit
) {
    val apexColors = LocalApexColors.current

    // 5-Bucket Receivables Aging
    val agingBuckets = remember(state.invoices, state.creditDebitNotes) {
        var notDue = 0L; var d1To30 = 0L; var d31To60 = 0L; var d61To90 = 0L; var d90Plus = 0L
        state.invoices
            .filter { !it.status.equals("Draft", true) && !it.status.equals("Cancelled", true) }
            .forEach { inv ->
                val credits = state.creditDebitNotes
                    .filter { it.invoiceId == inv.id && it.noteType.equals("Credit Note", true) && !it.status.equals("Cancelled", true) }
                    .sumOf { it.totalPaise }
                val due = (inv.totalPaise - inv.paidPaise - credits).coerceAtLeast(0L)
                if (due > 0L) {
                    val days = InvoiceStudioEngine.daysOverdue(inv.dueDate)
                    when {
                        days <= 0 -> notDue += due
                        days <= 30 -> d1To30 += due
                        days <= 60 -> d31To60 += due
                        days <= 90 -> d61To90 += due
                        else -> d90Plus += due
                    }
                }
            }
        listOf(
            "Not Due" to notDue,
            "1–30 Days Overdue" to d1To30,
            "31–60 Days Overdue" to d31To60,
            "61–90 Days Overdue" to d61To90,
            "90+ Days Overdue" to d90Plus
        )
    }

    // Aggregate GST HSN/SAC Tax Summary across all issued invoices
    val hsnAggregate = remember(state.invoices, state.invoiceLineItems, state.invoiceAdditionalCharges, state.invoiceStudioMeta) {
        val grouped = linkedMapOf<Pair<String, Int>, HsnTaxSummaryRow>()
        state.invoices
            .filter { !it.status.equals("Draft", true) && !it.status.equals("Cancelled", true) }
            .forEach { inv ->
                val calc = buildStudioCalcForInvoice(inv, state)
                calc.taxSummaryByHsn.forEach { row ->
                    val key = row.hsnSac to row.gstRatePercent
                    val prev = grouped[key]
                    grouped[key] = if (prev == null) row else prev.copy(
                        taxablePaise = prev.taxablePaise + row.taxablePaise,
                        cgstPaise = prev.cgstPaise + row.cgstPaise,
                        sgstPaise = prev.sgstPaise + row.sgstPaise,
                        igstPaise = prev.igstPaise + row.igstPaise,
                        cessPaise = prev.cessPaise + row.cessPaise,
                        totalTaxPaise = prev.totalTaxPaise + row.totalTaxPaise
                    )
                }
            }
        grouped.values.toList()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("Company Bank Accounts", style = MaterialTheme.typography.titleMedium)
                FilledTonalButton(onClick = onAddBank, modifier = Modifier.testTag("studio_add_bank_btn")) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Add Bank")
                }
            }
        }

        if (state.bankAccounts.isEmpty()) {
            item {
                ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        "No dedicated bank accounts added yet. Invoices will fall back to your company UPI ID (${state.activeCompany?.upiId ?: "not set"}).",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        } else {
            items(state.bankAccounts, key = { it.id }) { bank ->
                ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(bank.bankName, style = MaterialTheme.typography.titleSmall)
                            Text(bank.accountHolderName, style = MaterialTheme.typography.bodySmall)
                            Text(
                                "A/C: ${bank.accountNumber} • IFSC: ${bank.ifscCode}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (bank.upiId.isNotBlank()) {
                                Text("UPI: ${bank.upiId}", style = MaterialTheme.typography.labelSmall, color = apexColors.cyanAccent)
                            }
                        }
                        if (bank.isDefault) {
                            ApexStatusChip("Default", apexColors.success)
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (!bank.isDefault) {
                            OutlinedButton(onClick = { onSetDefaultBank(bank) }) { Text("Set Default") }
                        }
                        TextButton(onClick = { onDeleteBank(bank) }) {
                            Text("Remove", color = apexColors.error)
                        }
                    }
                }
            }
        }

        item {
            ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Text("Receivables Aging Breakdown", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                agingBuckets.forEach { (label, paise) ->
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(label, style = MaterialTheme.typography.bodySmall)
                        Text(
                            formatInrFromPaise(paise, currency, masked),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.SemiBold),
                            color = if (label.contains("90+") && paise > 0) apexColors.error else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }

        item {
            ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Text("GST Tax Summary (HSN / SAC)", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                if (hsnAggregate.isEmpty()) {
                    Text("Issue GST invoices to generate live HSN/SAC filing totals.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                } else {
                    hsnAggregate.forEach { row ->
                        Column(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("HSN/SAC ${row.hsnSac} (${row.gstRatePercent}%)", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    formatInrFromPaise(row.totalTaxPaise, currency, masked),
                                    style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = apexColors.cyanAccent
                                )
                            }
                            Text(
                                "Taxable ${formatInrFromPaise(row.taxablePaise, currency, masked)} • CGST ${formatInrFromPaise(row.cgstPaise, currency, masked)} • SGST ${formatInrFromPaise(row.sgstPaise, currency, masked)} • IGST ${formatInrFromPaise(row.igstPaise, currency, masked)}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
                    }
                }
            }
        }
    }
}
