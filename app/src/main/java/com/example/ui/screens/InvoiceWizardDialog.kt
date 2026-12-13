package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.*
import com.example.data.local.*
import com.example.data.repository.formatInrFromPaise
import com.example.data.repository.todayDdMmYyyy
import com.example.ui.components.ApexDropdownSelector
import com.example.ui.components.ApexStatusChip
import com.example.ui.components.ApexSurfaceCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalApexColors
import com.example.viewmodel.ApexStudioUiState
import com.example.viewmodel.ApexStudioViewModel

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InvoiceWizardDialog(
    state: ApexStudioUiState,
    viewModel: ApexStudioViewModel,
    editingInvoice: InvoiceEntity? = null,
    initialTemplateId: String? = null,
    onDismiss: () -> Unit
) {
    val apexColors = LocalApexColors.current
    val company = state.activeCompany
    val currency = company?.currency ?: "INR"

    val existingMeta = remember(editingInvoice, state.invoiceStudioMeta) {
        editingInvoice?.let { inv -> state.invoiceStudioMeta.firstOrNull { it.invoiceId == inv.id } }
    }
    val existingLineItems = remember(editingInvoice, state.invoiceLineItems) {
        editingInvoice?.let { inv ->
            state.invoiceLineItems.filter { it.invoiceId == inv.id }.map {
                StudioLineItemInput(
                    id = it.id,
                    name = it.itemName,
                    description = it.description,
                    hsnSac = it.hsnSac,
                    quantity = it.quantity,
                    unit = it.unit,
                    unitPricePaise = it.unitPricePaise,
                    discountMode = runCatching { DiscountMode.valueOf(it.discountMode) }.getOrDefault(DiscountMode.PERCENT),
                    discountValue = it.discountValue,
                    gstRatePercent = it.gstRatePercent,
                    cessPercent = it.cessPercent
                )
            }
        }.orEmpty()
    }
    val existingCharges = remember(editingInvoice, state.invoiceAdditionalCharges) {
        editingInvoice?.let { inv ->
            state.invoiceAdditionalCharges.filter { it.invoiceId == inv.id }.map {
                StudioChargeInput(id = it.id, label = it.label, amountPaise = it.amountPaise, gstRatePercent = it.gstRatePercent)
            }
        }.orEmpty()
    }

    var currentStep by remember { mutableIntStateOf(0) }
    val stepTitles = listOf("1. Details", "2. Items", "3. Tax & Charges", "4. Terms & Bank", "5. Template")

    // Step 1 state
    var selectedClientId by remember { mutableStateOf(editingInvoice?.clientId ?: state.clients.firstOrNull()?.id.orEmpty()) }
    var selectedProjectId by remember { mutableStateOf(editingInvoice?.projectId) }
    var invoiceType by remember { mutableStateOf(editingInvoice?.invoiceType ?: "GST Tax Invoice") }
    var issueDate by remember { mutableStateOf(editingInvoice?.issueDate ?: todayDdMmYyyy()) }
    var dueDate by remember { mutableStateOf(editingInvoice?.dueDate ?: InvoiceStudioEngine.advanceRecurringDate(todayDdMmYyyy(), "Weekly")) }
    var placeOfSupply by remember { mutableStateOf(existingMeta?.placeOfSupply ?: "27 - Maharashtra") }
    var poNumber by remember { mutableStateOf(existingMeta?.poNumber.orEmpty()) }
    var referenceNumber by remember { mutableStateOf(existingMeta?.referenceNumber.orEmpty()) }
    var deliveryNote by remember { mutableStateOf(existingMeta?.deliveryNote.orEmpty()) }
    var salesperson by remember { mutableStateOf(existingMeta?.salesperson.orEmpty()) }
    var reverseCharge by remember { mutableStateOf(existingMeta?.reverseCharge ?: false) }

    // Step 2 state
    val lineItems = remember {
        mutableStateListOf<StudioLineItemInput>().apply {
            if (existingLineItems.isNotEmpty()) addAll(existingLineItems)
            else if (editingInvoice != null) {
                add(
                    StudioLineItemInput(
                        name = editingInvoice.notes.ifBlank { "Software Engineering Services" },
                        hsnSac = editingInvoice.sacCode,
                        quantity = 1.0,
                        unit = "Job",
                        unitPricePaise = editingInvoice.subtotalPaise,
                        gstRatePercent = editingInvoice.gstRatePercent
                    )
                )
            }
        }
    }
    var showAddLineItemDialog by remember { mutableStateOf(false) }
    var showQuickClientDialog by remember { mutableStateOf(false) }

    // Step 3 state
    var pricingMode by remember {
        mutableStateOf(runCatching { InvoicePricingMode.valueOf(existingMeta?.pricingMode ?: "EXCLUSIVE") }.getOrDefault(InvoicePricingMode.EXCLUSIVE))
    }
    var gstMode by remember {
        mutableStateOf(
            when (editingInvoice?.gstType?.uppercase()) {
                "IGST" -> InvoiceGstMode.IGST
                "CGST+UTGST" -> InvoiceGstMode.UTGST_CGST
                "EXEMPT" -> InvoiceGstMode.EXEMPT
                else -> InvoiceGstMode.CGST_SGST
            }
        )
    }
    var invDiscountMode by remember {
        mutableStateOf(runCatching { DiscountMode.valueOf(existingMeta?.invoiceDiscountMode ?: "PERCENT") }.getOrDefault(DiscountMode.PERCENT))
    }
    var invDiscountStr by remember { mutableStateOf((existingMeta?.invoiceDiscountValue ?: 0.0).let { if (it == 0.0) "" else it.toString() }) }
    var autoRoundOff by remember { mutableStateOf(existingMeta?.autoRoundOff ?: true) }
    val additionalCharges = remember { mutableStateListOf<StudioChargeInput>().apply { addAll(existingCharges) } }
    var showAddChargeDialog by remember { mutableStateOf(false) }

    // Step 4 state
    var selectedBankId by remember {
        mutableStateOf(existingMeta?.bankAccountId ?: state.bankAccounts.firstOrNull { it.isDefault }?.id ?: state.bankAccounts.firstOrNull()?.id)
    }
    var notes by remember { mutableStateOf(editingInvoice?.notes.orEmpty()) }
    var terms by remember {
        mutableStateOf(
            existingMeta?.termsAndConditions?.ifBlank { null }
                ?: "1. Payment due on or before the due date.\n2. Please mention the invoice number on bank/UPI transfers."
        )
    }
    var watermark by remember { mutableStateOf(existingMeta?.watermark ?: "NONE") }

    // Step 5 state
    var templateId by remember {
        mutableStateOf(initialTemplateId ?: existingMeta?.templateId ?: state.settings.defaultInvoiceTemplateId)
    }
    var accentHex by remember {
        mutableStateOf(existingMeta?.accentColorHex ?: state.settings.defaultInvoiceAccentHex)
    }
    var pageSize by remember { mutableStateOf(existingMeta?.pageSize ?: "A4 Portrait") }
    var showLivePreview by remember { mutableStateOf(false) }

    // Auto-select newly added client when user creates one inline
    LaunchedEffect(state.clients.size) {
        if (selectedClientId.isBlank() && state.clients.isNotEmpty()) {
            selectedClientId = state.clients.first().id
        }
    }

    val calculation = remember(
        lineItems.toList(),
        additionalCharges.toList(),
        pricingMode,
        gstMode,
        invDiscountMode,
        invDiscountStr,
        autoRoundOff,
        currency
    ) {
        InvoiceStudioEngine.calculate(
            lineItems = lineItems.toList(),
            additionalCharges = additionalCharges.toList(),
            pricingMode = pricingMode,
            gstMode = gstMode,
            invoiceDiscountMode = invDiscountMode,
            invoiceDiscountValue = invDiscountStr.toDoubleOrNull() ?: 0.0,
            autoRoundOff = autoRoundOff,
            paidPaise = editingInvoice?.paidPaise ?: 0L,
            currency = currency
        )
    }

    fun submit(asDraft: Boolean) {
        viewModel.saveStudioInvoice(
            existingInvoiceId = editingInvoice?.id,
            clientId = selectedClientId,
            projectId = selectedProjectId,
            invoiceType = invoiceType,
            issueDate = issueDate,
            dueDate = dueDate,
            lineItems = lineItems.toList(),
            additionalCharges = additionalCharges.toList(),
            pricingMode = pricingMode,
            gstMode = gstMode,
            invoiceDiscountMode = invDiscountMode,
            invoiceDiscountValue = invDiscountStr.toDoubleOrNull() ?: 0.0,
            autoRoundOff = autoRoundOff,
            placeOfSupply = placeOfSupply,
            poNumber = poNumber,
            referenceNumber = referenceNumber,
            deliveryNote = deliveryNote,
            salesperson = salesperson,
            reverseCharge = reverseCharge,
            notes = notes,
            termsAndConditions = terms,
            bankAccountId = selectedBankId,
            templateId = templateId,
            accentColorHex = accentHex,
            pageSize = pageSize,
            watermark = watermark,
            saveAsDraft = asDraft
        )
        onDismiss()
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                TopAppBar(
                    title = {
                        Column {
                            Text(if (editingInvoice != null) "Edit ${editingInvoice.invoiceNumber}" else "Invoice Studio Wizard")
                            Text(stepTitles[currentStep], style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss, modifier = Modifier.testTag("wizard_close_btn")) {
                            Icon(Icons.Default.Close, contentDescription = "Close Wizard")
                        }
                    },
                    actions = {
                        TextButton(
                            onClick = { showLivePreview = true },
                            enabled = lineItems.isNotEmpty(),
                            modifier = Modifier.testTag("wizard_preview_btn")
                        ) {
                            Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Preview")
                        }
                    }
                )

                // Stepper Pills
                LazyRow(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    itemsIndexed(stepTitles) { idx, title ->
                        FilterChip(
                            selected = currentStep == idx,
                            onClick = { currentStep = idx },
                            label = { Text(title, style = MaterialTheme.typography.labelSmall) },
                            modifier = Modifier.testTag("wizard_step_$idx")
                        )
                    }
                }

                // Step Content
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    when (currentStep) {
                        // STEP 1: Customer & Invoice Details
                        0 -> {
                            item {
                                ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Customer & Classification", style = MaterialTheme.typography.titleMedium)
                                        TextButton(
                                            onClick = { showQuickClientDialog = true },
                                            modifier = Modifier.testTag("wizard_inline_add_client")
                                        ) {
                                            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("New Client")
                                        }
                                    }
                                    if (state.clients.isEmpty()) {
                                        Text(
                                            "No clients yet. Tap '+ New Client' above without losing invoice progress.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = apexColors.warning
                                        )
                                    } else {
                                        val selectedClientName = state.clients.firstOrNull { it.id == selectedClientId }?.companyName.orEmpty()
                                        ApexDropdownSelector(
                                            label = "Customer *",
                                            options = state.clients.map { it.companyName },
                                            selected = selectedClientName,
                                            onSelected = { name ->
                                                selectedClientId = state.clients.firstOrNull { it.companyName == name }?.id.orEmpty()
                                            }
                                        )
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    ApexDropdownSelector(
                                        label = "Invoice Type",
                                        options = InvoiceStudioEngine.INVOICE_TYPES,
                                        selected = invoiceType,
                                        onSelected = {
                                            invoiceType = it
                                            if (it == "Non-GST Invoice" || it == "Bill of Supply") {
                                                gstMode = InvoiceGstMode.EXEMPT
                                            } else if (gstMode == InvoiceGstMode.EXEMPT) {
                                                gstMode = InvoiceGstMode.CGST_SGST
                                            }
                                        }
                                    )
                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = issueDate,
                                            onValueChange = { issueDate = it },
                                            label = { Text("Issue Date") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = dueDate,
                                            onValueChange = { dueDate = it },
                                            label = { Text("Due Date") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    ApexDropdownSelector(
                                        label = "Place of Supply",
                                        options = InvoiceStudioEngine.INDIAN_STATES,
                                        selected = placeOfSupply,
                                        onSelected = { placeOfSupply = it }
                                    )
                                }
                            }
                            item {
                                ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                    Text("References & Supply Metadata", style = MaterialTheme.typography.titleMedium)
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(value = poNumber, onValueChange = { poNumber = it }, label = { Text("PO Number") }, singleLine = true, modifier = Modifier.weight(1f))
                                        OutlinedTextField(value = referenceNumber, onValueChange = { referenceNumber = it }, label = { Text("Ref Number") }, singleLine = true, modifier = Modifier.weight(1f))
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(value = deliveryNote, onValueChange = { deliveryNote = it }, label = { Text("Delivery Note") }, singleLine = true, modifier = Modifier.weight(1f))
                                        OutlinedTextField(value = salesperson, onValueChange = { salesperson = it }, label = { Text("Salesperson") }, singleLine = true, modifier = Modifier.weight(1f))
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Reverse Charge Applicable", style = MaterialTheme.typography.bodyMedium)
                                            Text("Display Reverse Charge: Yes on GST tax invoice", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Switch(checked = reverseCharge, onCheckedChange = { reverseCharge = it })
                                    }
                                }
                            }
                        }

                        // STEP 2: Products & Services Line Items
                        1 -> {
                            if (state.services.isNotEmpty()) {
                                item {
                                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("Quick-Add from Catalog", style = MaterialTheme.typography.labelLarge, color = apexColors.cyanAccent)
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            items(state.services) { svc ->
                                                AssistChip(
                                                    onClick = {
                                                        lineItems.add(
                                                            StudioLineItemInput(
                                                                id = newUuid(),
                                                                name = svc.name,
                                                                description = svc.description,
                                                                hsnSac = svc.sacCode.ifBlank { "998314" },
                                                                quantity = 1.0,
                                                                unit = "Job",
                                                                unitPricePaise = svc.defaultRatePaise,
                                                                gstRatePercent = svc.gstRatePercent
                                                            )
                                                        )
                                                    },
                                                    label = { Text("+ ${svc.name} (${formatInrFromPaise(svc.defaultRatePaise, currency)})") }
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            item {
                                Button(
                                    onClick = { showAddLineItemDialog = true },
                                    modifier = Modifier.fillMaxWidth().testTag("wizard_add_custom_item")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null)
                                    Spacer(Modifier.width(6.dp))
                                    Text("Add Custom Line Item")
                                }
                            }
                            if (lineItems.isEmpty()) {
                                item {
                                    ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                        Text("No line items added yet", style = MaterialTheme.typography.titleSmall)
                                        Text(
                                            "Tap any saved catalog item above or add a custom product/service with HSN/SAC, quantity, unit, item discount, and GST rate.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            } else {
                                itemsIndexed(lineItems) { idx, item ->
                                    val computed = calculation.items.getOrNull(idx)
                                    ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("${idx + 1}. ${item.name}", style = MaterialTheme.typography.titleSmall)
                                                Text(
                                                    "HSN/SAC ${item.hsnSac} • ${item.quantity} ${item.unit} × ${formatInrFromPaise(item.unitPricePaise, currency)} • GST ${item.gstRatePercent}%",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                if (item.discountValue > 0.0) {
                                                    Text(
                                                        "Item Discount: ${item.discountValue}${if (item.discountMode == DiscountMode.PERCENT) "%" else " $currency"}",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = apexColors.success
                                                    )
                                                }
                                            }
                                            Text(
                                                formatInrFromPaise(computed?.lineTotalPaise ?: 0L, currency),
                                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                                color = apexColors.cyanAccent
                                            )
                                        }
                                        Spacer(Modifier.height(6.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            IconButton(
                                                onClick = {
                                                    if (idx > 0) {
                                                        val tmp = lineItems[idx - 1]
                                                        lineItems[idx - 1] = lineItems[idx]
                                                        lineItems[idx] = tmp
                                                    }
                                                },
                                                enabled = idx > 0
                                            ) { Icon(Icons.Default.ArrowUpward, contentDescription = "Move Up", modifier = Modifier.size(18.dp)) }
                                            IconButton(
                                                onClick = {
                                                    if (idx < lineItems.lastIndex) {
                                                        val tmp = lineItems[idx + 1]
                                                        lineItems[idx + 1] = lineItems[idx]
                                                        lineItems[idx] = tmp
                                                    }
                                                },
                                                enabled = idx < lineItems.lastIndex
                                            ) { Icon(Icons.Default.ArrowDownward, contentDescription = "Move Down", modifier = Modifier.size(18.dp)) }
                                            IconButton(
                                                onClick = { lineItems.add(idx + 1, item.copy(id = newUuid())) }
                                            ) { Icon(Icons.Default.ContentCopy, contentDescription = "Duplicate Item", modifier = Modifier.size(18.dp)) }
                                            Spacer(Modifier.weight(1f))
                                            IconButton(
                                                onClick = { lineItems.removeAt(idx) }
                                            ) { Icon(Icons.Default.Delete, contentDescription = "Remove Item", tint = apexColors.error, modifier = Modifier.size(18.dp)) }
                                        }
                                    }
                                }
                            }
                        }

                        // STEP 3: Discounts, Taxes & Additional Charges
                        2 -> {
                            item {
                                ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                    Text("Tax & Pricing Rules", style = MaterialTheme.typography.titleMedium)
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        InvoicePricingMode.entries.forEach { pm ->
                                            FilterChip(
                                                selected = pricingMode == pm,
                                                onClick = { pricingMode = pm },
                                                label = { Text(pm.label) }
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        items(InvoiceGstMode.entries) { gm ->
                                            FilterChip(
                                                selected = gstMode == gm,
                                                onClick = { gstMode = gm },
                                                label = { Text(gm.label) }
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        OutlinedTextField(
                                            value = invDiscountStr,
                                            onValueChange = { invDiscountStr = it },
                                            label = { Text("Invoice Discount (${invDiscountMode.label})") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        FilterChip(
                                            selected = invDiscountMode == DiscountMode.PERCENT,
                                            onClick = { invDiscountMode = DiscountMode.PERCENT },
                                            label = { Text("%") }
                                        )
                                        FilterChip(
                                            selected = invDiscountMode == DiscountMode.FIXED,
                                            onClick = { invDiscountMode = DiscountMode.FIXED },
                                            label = { Text(currency) }
                                        )
                                    }
                                    Spacer(Modifier.height(8.dp))
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("Auto Round-Off to Nearest Rupee", style = MaterialTheme.typography.bodyMedium)
                                        Switch(checked = autoRoundOff, onCheckedChange = { autoRoundOff = it })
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
                                        Text("Additional Charges (${additionalCharges.size})", style = MaterialTheme.typography.titleMedium)
                                        TextButton(onClick = { showAddChargeDialog = true }) {
                                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Add Charge")
                                        }
                                    }
                                    if (additionalCharges.isEmpty()) {
                                        Text(
                                            "Optional shipping, packaging, labour, or installation charges with configurable GST.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        additionalCharges.forEachIndexed { idx, ch ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Text("${ch.label} (GST ${ch.gstRatePercent}%)", style = MaterialTheme.typography.bodyMedium)
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Text(formatInrFromPaise(ch.amountPaise, currency), style = MaterialTheme.typography.labelLarge)
                                                    IconButton(onClick = { additionalCharges.removeAt(idx) }) {
                                                        Icon(Icons.Default.Close, contentDescription = "Remove", modifier = Modifier.size(16.dp))
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            item {
                                ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                    Text("Live Financial Breakdown", style = MaterialTheme.typography.titleMedium)
                                    Spacer(Modifier.height(6.dp))
                                    Text("Taxable Value: ${formatInrFromPaise(calculation.totalTaxablePaise, currency)}", style = MaterialTheme.typography.bodySmall)
                                    if (calculation.invoiceDiscountPaise > 0L) {
                                        Text("Invoice Discount: -${formatInrFromPaise(calculation.invoiceDiscountPaise, currency)}", style = MaterialTheme.typography.bodySmall, color = apexColors.success)
                                    }
                                    Text(
                                        "GST Total: ${formatInrFromPaise(calculation.totalTaxPaise, currency)} (CGST ${formatInrFromPaise(calculation.totalCgstPaise, currency)} • SGST ${formatInrFromPaise(calculation.totalSgstPaise, currency)} • IGST ${formatInrFromPaise(calculation.totalIgstPaise, currency)})",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    if (calculation.roundOffPaise != 0L) {
                                        Text("Round-Off: ${formatInrFromPaise(calculation.roundOffPaise, currency)}", style = MaterialTheme.typography.bodySmall)
                                    }
                                    Spacer(Modifier.height(6.dp))
                                    Text(
                                        calculation.amountInWords,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = apexColors.cyanAccent
                                    )
                                }
                            }
                        }

                        // STEP 4: Payment Terms & Bank Account
                        3 -> {
                            item {
                                ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                    Text("Bank Account & Payment Terms", style = MaterialTheme.typography.titleMedium)
                                    Spacer(Modifier.height(8.dp))
                                    if (state.bankAccounts.isEmpty()) {
                                        Text(
                                            "No bank accounts added yet. Company UPI (${company?.upiId?.ifBlank { "not set" }}) will be shown. You can add bank accounts in the 'Bank & Reports' tab.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        val selectedBankLabel = state.bankAccounts.firstOrNull { it.id == selectedBankId }
                                            ?.let { "${it.bankName} (••••${it.accountNumber.takeLast(4)})" }.orEmpty()
                                        ApexDropdownSelector(
                                            label = "Bank Account on Invoice",
                                            options = state.bankAccounts.map { "${it.bankName} (••••${it.accountNumber.takeLast(4)})" },
                                            selected = selectedBankLabel,
                                            onSelected = { lbl ->
                                                selectedBankId = state.bankAccounts.firstOrNull { "${it.bankName} (••••${it.accountNumber.takeLast(4)})" == lbl }?.id
                                            }
                                        )
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    OutlinedTextField(
                                        value = notes,
                                        onValueChange = { notes = it },
                                        label = { Text("Customer Notes") },
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp)
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    OutlinedTextField(
                                        value = terms,
                                        onValueChange = { terms = it },
                                        label = { Text("Terms & Conditions") },
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 84.dp)
                                    )
                                    Spacer(Modifier.height(8.dp))
                                    ApexDropdownSelector(
                                        label = "PDF Watermark",
                                        options = listOf("NONE", "DRAFT", "PAID", "CONFIDENTIAL"),
                                        selected = watermark,
                                        onSelected = { watermark = it }
                                    )
                                }
                            }
                        }

                        // STEP 5: Template Selection & Styling
                        4 -> {
                            item {
                                ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                    Text("Brand Accent & Page Format", style = MaterialTheme.typography.titleMedium)
                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                        INVOICE_STUDIO_ACCENT_SWATCHES.forEach { (hex, _) ->
                                            val sel = accentHex.equals(hex, true)
                                            Box(
                                                modifier = Modifier
                                                    .size(32.dp)
                                                    .clip(CircleShape)
                                                    .background(parseHexColor(hex))
                                                    .border(
                                                        width = if (sel) 3.dp else 1.dp,
                                                        color = if (sel) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.4f),
                                                        shape = CircleShape
                                                    )
                                                    .clickable { accentHex = hex }
                                            )
                                        }
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        listOf("A4 Portrait", "A4 Landscape", "Letter").forEach { sz ->
                                            FilterChip(
                                                selected = pageSize == sz,
                                                onClick = { pageSize = sz },
                                                label = { Text(sz) }
                                            )
                                        }
                                    }
                                }
                            }
                            items(InvoiceTemplateId.entries) { tpl ->
                                val selected = templateId == tpl.id
                                ApexSurfaceCard(
                                    onClick = { templateId = tpl.id },
                                    accentBorder = if (selected) parseHexColor(accentHex) else null,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(tpl.displayName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                            Text(tpl.tagline, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        if (selected) ApexStatusChip("Selected", parseHexColor(accentHex))
                                    }
                                }
                            }
                        }
                    }
                }

                // Sticky Bottom Grand Total & Action Bar
                Surface(tonalElevation = 6.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(
                                    "Grand Total (${lineItems.size} item${if (lineItems.size == 1) "" else "s"})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    formatInrFromPaise(calculation.grandTotalPaise, currency),
                                    style = MaterialTheme.typography.titleLarge.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = apexColors.cyanAccent
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { submit(asDraft = true) },
                                    enabled = selectedClientId.isNotBlank() && lineItems.isNotEmpty(),
                                    modifier = Modifier.testTag("wizard_save_draft_btn")
                                ) { Text("Draft") }
                                if (currentStep < 4) {
                                    Button(
                                        onClick = { currentStep++ },
                                        modifier = Modifier.testTag("wizard_next_btn")
                                    ) { Text("Next") }
                                } else {
                                    Button(
                                        onClick = { submit(asDraft = false) },
                                        enabled = selectedClientId.isNotBlank() && lineItems.isNotEmpty(),
                                        modifier = Modifier.testTag("wizard_issue_btn")
                                    ) { Text("Issue Invoice") }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddLineItemDialog) {
        AddLineItemDialog(
            onDismiss = { showAddLineItemDialog = false },
            onAdd = {
                lineItems.add(it)
                showAddLineItemDialog = false
            }
        )
    }

    if (showAddChargeDialog) {
        AddChargeDialog(
            onDismiss = { showAddChargeDialog = false },
            onAdd = {
                additionalCharges.add(it)
                showAddChargeDialog = false
            }
        )
    }

    if (showQuickClientDialog) {
        AddClientDialog(
            onDismiss = { showQuickClientDialog = false },
            onSave = { c, p, t, e, m, g, i, s, n ->
                viewModel.addClient(c, p, t, e, m, g, i, s, n)
                showQuickClientDialog = false
            }
        )
    }

    if (showLivePreview && lineItems.isNotEmpty()) {
        val previewInvoice = InvoiceEntity(
            id = editingInvoice?.id ?: "preview",
            companyId = company?.id.orEmpty(),
            clientId = selectedClientId,
            invoiceNumber = editingInvoice?.invoiceNumber ?: "${company?.invoicePrefix ?: "INV/"}PREVIEW",
            invoiceType = invoiceType,
            subtotalPaise = calculation.totalTaxablePaise,
            gstType = gstMode.label,
            gstRatePercent = lineItems.maxOfOrNull { it.gstRatePercent } ?: 18,
            cgstPaise = calculation.totalCgstPaise,
            sgstPaise = calculation.totalSgstPaise,
            igstPaise = calculation.totalIgstPaise,
            totalPaise = calculation.grandTotalPaise,
            paidPaise = editingInvoice?.paidPaise ?: 0L,
            status = editingInvoice?.status ?: "Draft",
            issueDate = issueDate,
            dueDate = dueDate,
            notes = notes
        )
        val previewMeta = InvoiceStudioMetaEntity(
            invoiceId = previewInvoice.id,
            companyId = company?.id.orEmpty(),
            templateId = templateId,
            accentColorHex = accentHex,
            pageSize = pageSize,
            pricingMode = pricingMode.name,
            placeOfSupply = placeOfSupply,
            poNumber = poNumber,
            referenceNumber = referenceNumber,
            deliveryNote = deliveryNote,
            salesperson = salesperson,
            reverseCharge = reverseCharge,
            termsAndConditions = terms,
            bankAccountId = selectedBankId,
            watermark = watermark
        )
        InvoicePreviewDialog(
            invoice = previewInvoice,
            company = company,
            client = state.clients.firstOrNull { it.id == selectedClientId },
            calc = calculation,
            meta = previewMeta,
            bankAccount = state.bankAccounts.firstOrNull { it.id == selectedBankId },
            initialOptions = InvoiceTemplateOptions(
                template = InvoiceTemplateId.fromId(templateId),
                accentColorHex = accentHex,
                pageSize = pageSize,
                watermark = watermark
            ),
            onSetDefaultTemplate = { tpl, hex ->
                templateId = tpl
                accentHex = hex
                viewModel.setDefaultInvoiceTemplate(tpl, hex)
            },
            onDismiss = { showLivePreview = false }
        )
    }
}

@Composable
private fun AddLineItemDialog(
    onDismiss: () -> Unit,
    onAdd: (StudioLineItemInput) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var hsn by remember { mutableStateOf("998314") }
    var qtyStr by remember { mutableStateOf("1") }
    var unit by remember { mutableStateOf("Nos") }
    var priceStr by remember { mutableStateOf("") }
    var discStr by remember { mutableStateOf("0") }
    var discMode by remember { mutableStateOf(DiscountMode.PERCENT) }
    var gstRate by remember { mutableStateOf("18") }
    var cessStr by remember { mutableStateOf("0") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Line Item") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Item / Service Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = description, onValueChange = { description = it }, label = { Text("Description") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = hsn, onValueChange = { hsn = it }, label = { Text("HSN / SAC") }, singleLine = true, modifier = Modifier.weight(1f))
                    ApexDropdownSelector("Unit", InvoiceStudioEngine.SUPPORTED_UNITS, unit, { unit = it }, Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = qtyStr, onValueChange = { qtyStr = it }, label = { Text("Qty *") }, singleLine = true, modifier = Modifier.weight(0.8f))
                    OutlinedTextField(value = priceStr, onValueChange = { priceStr = it }, label = { Text("Unit Rate *") }, singleLine = true, modifier = Modifier.weight(1.2f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(value = discStr, onValueChange = { discStr = it }, label = { Text("Discount") }, singleLine = true, modifier = Modifier.weight(1f))
                    FilterChip(selected = discMode == DiscountMode.PERCENT, onClick = { discMode = DiscountMode.PERCENT }, label = { Text("%") })
                    FilterChip(selected = discMode == DiscountMode.FIXED, onClick = { discMode = DiscountMode.FIXED }, label = { Text("₹") })
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ApexDropdownSelector("GST %", listOf("0", "5", "12", "18", "28"), gstRate, { gstRate = it }, Modifier.weight(1f))
                    OutlinedTextField(value = cessStr, onValueChange = { cessStr = it }, label = { Text("Cess %") }, singleLine = true, modifier = Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val pricePaise = ((priceStr.toDoubleOrNull() ?: 0.0) * 100.0).toLong().coerceAtLeast(0L)
                    val qty = (qtyStr.toDoubleOrNull() ?: 1.0).coerceAtLeast(0.01)
                    onAdd(
                        StudioLineItemInput(
                            id = newUuid(),
                            name = name.trim(),
                            description = description.trim(),
                            hsnSac = hsn.trim().ifBlank { "998314" },
                            quantity = qty,
                            unit = unit,
                            unitPricePaise = pricePaise,
                            discountMode = discMode,
                            discountValue = discStr.toDoubleOrNull() ?: 0.0,
                            gstRatePercent = gstRate.toIntOrNull() ?: 18,
                            cessPercent = cessStr.toDoubleOrNull() ?: 0.0
                        )
                    )
                },
                enabled = name.isNotBlank() && (priceStr.toDoubleOrNull() ?: 0.0) > 0.0
            ) { Text("Add Item") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun AddChargeDialog(
    onDismiss: () -> Unit,
    onAdd: (StudioChargeInput) -> Unit
) {
    var preset by remember { mutableStateOf(InvoiceStudioEngine.CHARGE_PRESETS.first()) }
    var customLabel by remember { mutableStateOf("") }
    var amountStr by remember { mutableStateOf("") }
    var gstRate by remember { mutableStateOf("18") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Additional Charge") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ApexDropdownSelector("Charge Type", InvoiceStudioEngine.CHARGE_PRESETS, preset, { preset = it })
                if (preset == "Custom Charge") {
                    OutlinedTextField(value = customLabel, onValueChange = { customLabel = it }, label = { Text("Custom Label *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = amountStr, onValueChange = { amountStr = it }, label = { Text("Amount *") }, singleLine = true, modifier = Modifier.weight(1.2f))
                    ApexDropdownSelector("GST %", listOf("0", "5", "12", "18", "28"), gstRate, { gstRate = it }, Modifier.weight(0.8f))
                }
            }
        },
        confirmButton = {
            val label = if (preset == "Custom Charge") customLabel.trim() else preset
            Button(
                onClick = {
                    val paise = ((amountStr.toDoubleOrNull() ?: 0.0) * 100.0).toLong().coerceAtLeast(0L)
                    onAdd(StudioChargeInput(id = newUuid(), label = label, amountPaise = paise, gstRatePercent = gstRate.toIntOrNull() ?: 0))
                },
                enabled = label.isNotBlank() && (amountStr.toDoubleOrNull() ?: 0.0) > 0.0
            ) { Text("Add") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
