package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.core.*
import com.example.data.local.*
import com.example.data.repository.formatInrFromPaise
import com.example.data.repository.todayDdMmYyyy
import com.example.ui.components.ApexDropdownSelector
import com.example.viewmodel.ApexStudioUiState

/**
 * Computes a complete StudioInvoiceCalculation for any invoice (both multi-line
 * Invoice Studio invoices and legacy single-line Business Hub invoices).
 */
fun buildStudioCalcForInvoice(
    invoice: InvoiceEntity,
    state: ApexStudioUiState
): StudioInvoiceCalculation {
    val currency = state.activeCompany?.currency ?: "INR"
    val meta = state.invoiceStudioMeta.firstOrNull { it.invoiceId == invoice.id }
    val rawLines = state.invoiceLineItems
        .filter { it.invoiceId == invoice.id }
        .sortedBy { it.sortOrder }

    val lineInputs = if (rawLines.isNotEmpty()) {
        rawLines.map { line ->
            StudioLineItemInput(
                id = line.id,
                name = line.itemName,
                description = line.description,
                hsnSac = line.hsnSac,
                quantity = line.quantity,
                unit = line.unit,
                unitPricePaise = line.unitPricePaise,
                discountMode = runCatching { DiscountMode.valueOf(line.discountMode) }.getOrDefault(DiscountMode.PERCENT),
                discountValue = line.discountValue,
                gstRatePercent = line.gstRatePercent,
                cessPercent = line.cessPercent
            )
        }
    } else {
        listOf(
            StudioLineItemInput(
                name = invoice.notes.ifBlank { "${invoice.invoiceType} Services" },
                hsnSac = invoice.sacCode.ifBlank { "998314" },
                quantity = 1.0,
                unit = "Job",
                unitPricePaise = invoice.subtotalPaise,
                gstRatePercent = invoice.gstRatePercent
            )
        )
    }

    val chargeInputs = state.invoiceAdditionalCharges
        .filter { it.invoiceId == invoice.id }
        .map { StudioChargeInput(id = it.id, label = it.label, amountPaise = it.amountPaise, gstRatePercent = it.gstRatePercent) }

    val gstMode = when {
        invoice.gstRatePercent == 0 || invoice.gstType.equals("Exempt", true) || invoice.gstType.equals("Non-GST", true) -> InvoiceGstMode.EXEMPT
        invoice.gstType.equals("IGST", true) -> InvoiceGstMode.IGST
        invoice.gstType.contains("UTGST", true) -> InvoiceGstMode.UTGST_CGST
        else -> InvoiceGstMode.CGST_SGST
    }

    val pricingMode = runCatching { InvoicePricingMode.valueOf(meta?.pricingMode ?: "EXCLUSIVE") }
        .getOrDefault(InvoicePricingMode.EXCLUSIVE)
    val invDiscMode = runCatching { DiscountMode.valueOf(meta?.invoiceDiscountMode ?: "FIXED") }
        .getOrDefault(DiscountMode.FIXED)

    val appliedCreditsPaise = state.creditDebitNotes
        .filter { it.invoiceId == invoice.id && it.noteType.equals("Credit Note", true) && !it.status.equals("Cancelled", true) }
        .sumOf { it.totalPaise }

    return InvoiceStudioEngine.calculate(
        lineItems = lineInputs,
        additionalCharges = chargeInputs,
        pricingMode = pricingMode,
        gstMode = gstMode,
        invoiceDiscountMode = invDiscMode,
        invoiceDiscountValue = meta?.invoiceDiscountValue ?: 0.0,
        autoRoundOff = meta?.autoRoundOff ?: true,
        manualRoundOffPaise = meta?.roundOffPaise ?: 0L,
        paidPaise = invoice.paidPaise,
        appliedCreditsPaise = appliedCreditsPaise,
        currency = currency
    )
}

fun buildSamplePreviewData(
    state: ApexStudioUiState,
    template: InvoiceTemplateId,
    accentHex: String
): Triple<InvoiceEntity, StudioInvoiceCalculation, InvoiceTemplateOptions> {
    val company = state.activeCompany
    val currency = company?.currency ?: "INR"
    val sampleItems = listOf(
        StudioLineItemInput(
            name = "Custom Android & Web App Architecture",
            description = "Kotlin Jetpack Compose mobile suite + REST API integration",
            hsnSac = "998314",
            quantity = 1.0,
            unit = "Job",
            unitPricePaise = 8_500_000L,
            gstRatePercent = 18
        ),
        StudioLineItemInput(
            name = "Cloud Infrastructure & SSL Hardening",
            description = "Dedicated server setup, automated daily backups & monitoring",
            hsnSac = "998315",
            quantity = 2.0,
            unit = "Month",
            unitPricePaise = 1_200_000L,
            discountMode = DiscountMode.PERCENT,
            discountValue = 5.0,
            gstRatePercent = 18
        )
    )
    val sampleCharges = listOf(
        StudioChargeInput(label = "Priority Onboarding & Setup", amountPaise = 250_000L, gstRatePercent = 18)
    )
    val calc = InvoiceStudioEngine.calculate(
        lineItems = sampleItems,
        additionalCharges = sampleCharges,
        pricingMode = InvoicePricingMode.EXCLUSIVE,
        gstMode = InvoiceGstMode.CGST_SGST,
        autoRoundOff = true,
        currency = currency
    )
    val sampleInvoice = InvoiceEntity(
        id = "sample_preview",
        companyId = company?.id.orEmpty(),
        clientId = state.clients.firstOrNull()?.id.orEmpty(),
        invoiceNumber = "${company?.invoicePrefix ?: "INV/2026-27/"}0042",
        invoiceType = "GST Tax Invoice",
        subtotalPaise = calc.totalTaxablePaise,
        gstType = "CGST+SGST",
        gstRatePercent = 18,
        cgstPaise = calc.totalCgstPaise,
        sgstPaise = calc.totalSgstPaise,
        igstPaise = 0L,
        totalPaise = calc.grandTotalPaise,
        paidPaise = 0L,
        status = "Issued",
        issueDate = todayDdMmYyyy(),
        dueDate = InvoiceStudioEngine.advanceRecurringDate(todayDdMmYyyy(), "Weekly"),
        notes = "Thank you for partnering with us."
    )
    val options = InvoiceTemplateOptions(
        template = template,
        accentColorHex = accentHex,
        pageSize = "A4 Portrait",
        watermark = "NONE"
    )
    return Triple(sampleInvoice, calc, options)
}

@Composable
fun StudioCreditDebitNoteDialog(
    invoices: List<InvoiceEntity>,
    clients: List<ClientEntity>,
    preselectedInvoice: InvoiceEntity? = null,
    onDismiss: () -> Unit,
    onSave: (InvoiceEntity, String, Double, Int, String, String) -> Unit
) {
    val eligible = remember(invoices) { invoices.filter { it.status != "Draft" && it.status != "Cancelled" } }
    var selectedInv by remember { mutableStateOf(preselectedInvoice ?: eligible.firstOrNull()) }
    var noteType by remember { mutableStateOf("Credit Note") }
    var amountStr by remember { mutableStateOf("") }
    var gstRateStr by remember { mutableStateOf((selectedInv?.gstRatePercent ?: 18).toString()) }
    var reason by remember { mutableStateOf("") }
    var refundRef by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Issue Credit / Debit Note") },
        text = {
            if (eligible.isEmpty()) {
                Text("Issue at least one invoice before creating a Credit or Debit Note.")
            } else {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val labels = eligible.map { inv ->
                        val cName = clients.firstOrNull { it.id == inv.clientId }?.companyName ?: "Client"
                        "${inv.invoiceNumber} • $cName"
                    }
                    val currentLabel = selectedInv?.let { inv ->
                        val cName = clients.firstOrNull { it.id == inv.clientId }?.companyName ?: "Client"
                        "${inv.invoiceNumber} • $cName"
                    } ?: labels.first()
                    ApexDropdownSelector(
                        label = "Original Invoice *",
                        options = labels,
                        selected = currentLabel,
                        onSelected = { chosen ->
                            val idx = labels.indexOf(chosen)
                            if (idx in eligible.indices) {
                                selectedInv = eligible[idx]
                                gstRateStr = eligible[idx].gstRatePercent.toString()
                            }
                        }
                    )
                    ApexDropdownSelector(
                        label = "Note Type *",
                        options = listOf("Credit Note", "Debit Note"),
                        selected = noteType,
                        onSelected = { noteType = it }
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = amountStr,
                            onValueChange = { amountStr = it },
                            label = { Text("Taxable Amount *") },
                            singleLine = true,
                            modifier = Modifier.weight(1.3f).testTag("cdn_amount_input")
                        )
                        ApexDropdownSelector(
                            label = "GST %",
                            options = listOf("0", "5", "12", "18", "28"),
                            selected = gstRateStr,
                            onSelected = { gstRateStr = it },
                            modifier = Modifier.weight(0.7f)
                        )
                    }
                    OutlinedTextField(
                        value = reason,
                        onValueChange = { reason = it },
                        label = { Text("Reason for Adjustment *") },
                        placeholder = { Text("e.g. Scope discount / service return / rate revision") },
                        modifier = Modifier.fillMaxWidth().testTag("cdn_reason_input")
                    )
                    OutlinedTextField(
                        value = refundRef,
                        onValueChange = { refundRef = it },
                        label = { Text("Refund / UTR Reference (Optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            if (eligible.isNotEmpty()) {
                val amt = amountStr.toDoubleOrNull() ?: 0.0
                Button(
                    onClick = {
                        selectedInv?.let { inv ->
                            onSave(inv, noteType, amt, gstRateStr.toIntOrNull() ?: 18, reason, refundRef)
                        }
                    },
                    enabled = selectedInv != null && amt > 0.0 && reason.isNotBlank(),
                    modifier = Modifier.testTag("cdn_save_btn")
                ) { Text("Issue $noteType") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun StudioRecurringDialog(
    clients: List<ClientEntity>,
    defaultTemplateId: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, Double, Int, String, String, Boolean, String) -> Unit
) {
    var selectedClientId by remember { mutableStateOf(clients.firstOrNull()?.id.orEmpty()) }
    var title by remember { mutableStateOf("") }
    var frequency by remember { mutableStateOf("Monthly") }
    var startDate by remember { mutableStateOf(todayDdMmYyyy()) }
    var endDate by remember { mutableStateOf("") }
    var amountStr by remember { mutableStateOf("") }
    var gstRateStr by remember { mutableStateOf("18") }
    var gstType by remember { mutableStateOf("CGST+SGST") }
    var templateName by remember { mutableStateOf(InvoiceTemplateId.fromId(defaultTemplateId).displayName) }
    var autoIssue by remember { mutableStateOf(true) }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("New Recurring Invoice Schedule") },
        text = {
            if (clients.isEmpty()) {
                Text("Add a client first to create a recurring billing schedule.")
            } else {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val clientNames = clients.map { it.companyName }
                    val selectedName = clients.firstOrNull { it.id == selectedClientId }?.companyName ?: clientNames.first()
                    ApexDropdownSelector(
                        label = "Client *",
                        options = clientNames,
                        selected = selectedName,
                        onSelected = { name -> selectedClientId = clients.firstOrNull { it.companyName == name }?.id.orEmpty() }
                    )
                    OutlinedTextField(
                        value = title,
                        onValueChange = { title = it },
                        label = { Text("Retainer / Subscription Title *") },
                        placeholder = { Text("e.g. Monthly Cloud & Maintenance Retainer") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("rec_title_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ApexDropdownSelector(
                            label = "Frequency",
                            options = listOf("Weekly", "Monthly", "Quarterly", "Yearly"),
                            selected = frequency,
                            onSelected = { frequency = it },
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = amountStr,
                            onValueChange = { amountStr = it },
                            label = { Text("Base Amount *") },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("rec_amount_input")
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = startDate,
                            onValueChange = { startDate = it },
                            label = { Text("Start Date") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = endDate,
                            onValueChange = { endDate = it },
                            label = { Text("End Date (Opt)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ApexDropdownSelector(
                            label = "GST Mode",
                            options = listOf("CGST+SGST", "IGST", "Exempt"),
                            selected = gstType,
                            onSelected = { gstType = it },
                            modifier = Modifier.weight(1f)
                        )
                        ApexDropdownSelector(
                            label = "GST %",
                            options = listOf("0", "5", "12", "18", "28"),
                            selected = gstRateStr,
                            onSelected = { gstRateStr = it },
                            modifier = Modifier.weight(0.7f)
                        )
                    }
                    ApexDropdownSelector(
                        label = "PDF Template",
                        options = InvoiceTemplateId.entries.map { it.displayName },
                        selected = templateName,
                        onSelected = { templateName = it }
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Auto-Issue Official Invoice", style = MaterialTheme.typography.bodyMedium)
                            Text("Off = saves as Draft for review", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Switch(checked = autoIssue, onCheckedChange = { autoIssue = it })
                    }
                    OutlinedTextField(
                        value = notes,
                        onValueChange = { notes = it },
                        label = { Text("Cycle Notes") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            if (clients.isNotEmpty()) {
                val amt = amountStr.toDoubleOrNull() ?: 0.0
                Button(
                    onClick = {
                        val tplId = InvoiceTemplateId.entries.firstOrNull { it.displayName == templateName }?.id ?: defaultTemplateId
                        onSave(
                            selectedClientId,
                            title,
                            frequency,
                            startDate,
                            endDate,
                            amt,
                            gstRateStr.toIntOrNull() ?: 18,
                            gstType,
                            tplId,
                            autoIssue,
                            notes
                        )
                    },
                    enabled = selectedClientId.isNotBlank() && title.isNotBlank() && amt > 0.0,
                    modifier = Modifier.testTag("rec_save_btn")
                ) { Text("Create Schedule") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun StudioBankAccountDialog(
    defaultHolder: String,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, String, String, Boolean) -> Unit
) {
    var holder by remember { mutableStateOf(defaultHolder) }
    var bankName by remember { mutableStateOf("") }
    var branch by remember { mutableStateOf("") }
    var accountNumber by remember { mutableStateOf("") }
    var ifsc by remember { mutableStateOf("") }
    var swift by remember { mutableStateOf("") }
    var upi by remember { mutableStateOf("") }
    var isDefault by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Company Bank Account") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(value = holder, onValueChange = { holder = it }, label = { Text("Account Holder Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = bankName, onValueChange = { bankName = it }, label = { Text("Bank Name *") }, placeholder = { Text("e.g. HDFC Bank / ICICI Bank") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("bank_name_input"))
                OutlinedTextField(value = branch, onValueChange = { branch = it }, label = { Text("Branch") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = accountNumber, onValueChange = { accountNumber = it }, label = { Text("Account Number *") }, singleLine = true, modifier = Modifier.fillMaxWidth().testTag("bank_acc_input"))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = ifsc, onValueChange = { ifsc = it }, label = { Text("IFSC Code *") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = swift, onValueChange = { swift = it }, label = { Text("SWIFT / BIC") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = upi, onValueChange = { upi = it }, label = { Text("UPI ID (for QR / Pay Link)") }, placeholder = { Text("company@okhdfcbank") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Set as Default Bank for PDFs", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = isDefault, onCheckedChange = { isDefault = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(holder, bankName, branch, accountNumber, ifsc, swift, upi, isDefault) },
                enabled = bankName.isNotBlank() && accountNumber.isNotBlank(),
                modifier = Modifier.testTag("bank_save_btn")
            ) { Text("Save Account") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun StudioRecordPaymentDialog(
    invoice: InvoiceEntity,
    balanceDuePaise: Long,
    currency: String,
    onDismiss: () -> Unit,
    onSave: (Double, String, String) -> Unit
) {
    var amountStr by remember { mutableStateOf(String.format("%.2f", balanceDuePaise / 100.0)) }
    var method by remember { mutableStateOf("UPI") }
    var reference by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Record Payment • ${invoice.invoiceNumber}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Balance Due: ${formatInrFromPaise(balanceDuePaise, currency)}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                OutlinedTextField(
                    value = amountStr,
                    onValueChange = { amountStr = it },
                    label = { Text("Amount Received *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("studio_pay_amount_input")
                )
                ApexDropdownSelector(
                    label = "Payment Method",
                    options = listOf("UPI", "NEFT/RTGS", "IMPS", "Bank Transfer", "Card", "Cash", "Cheque"),
                    selected = method,
                    onSelected = { method = it }
                )
                OutlinedTextField(
                    value = reference,
                    onValueChange = { reference = it },
                    label = { Text("UTR / Transaction Reference") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            val amt = amountStr.toDoubleOrNull() ?: 0.0
            Button(
                onClick = { onSave(amt, method, reference) },
                enabled = amt > 0.0,
                modifier = Modifier.testTag("studio_pay_save_btn")
            ) { Text("Save Payment") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun StudioPaymentReminderDialog(
    invoice: InvoiceEntity,
    client: ClientEntity?,
    company: CompanyEntity?,
    balanceDuePaise: Long,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val currency = company?.currency ?: "INR"
    val presets = listOf("7 Days Before Due", "3 Days Before Due", "On Due Date", "Overdue Follow-Up")
    var selectedPreset by remember {
        val overdue = InvoiceStudioEngine.daysOverdue(invoice.dueDate) > 0
        mutableStateOf(if (overdue) "Overdue Follow-Up" else "3 Days Before Due")
    }
    val upiLink = remember(company, balanceDuePaise, invoice) {
        val upi = company?.upiId.orEmpty()
        if (upi.isNotBlank() && balanceDuePaise > 0) {
            ApexPdfPrintEngine.buildUpiPaymentUri(
                upiId = upi,
                payeeName = company?.name ?: "Apex Studio",
                amountPaise = balanceDuePaise,
                invoiceNumber = invoice.invoiceNumber,
                currency = currency
            )
        } else null
    }
    val defaultMessage = remember(selectedPreset, invoice, client, company, balanceDuePaise, upiLink) {
        val clientLabel = client?.contactPerson?.ifBlank { client.companyName } ?: "Team"
        val amtText = formatInrFromPaise(balanceDuePaise, currency, false)
        val opener = when (selectedPreset) {
            "7 Days Before Due" -> "Friendly early reminder that invoice ${invoice.invoiceNumber} is due in 7 days (${invoice.dueDate})."
            "3 Days Before Due" -> "Gentle reminder that invoice ${invoice.invoiceNumber} is due shortly on ${invoice.dueDate}."
            "On Due Date" -> "This is a reminder that invoice ${invoice.invoiceNumber} is due today (${invoice.dueDate})."
            else -> "Follow-up: invoice ${invoice.invoiceNumber} (due ${invoice.dueDate}) is currently overdue."
        }
        buildString {
            appendLine("Hello $clientLabel,")
            appendLine()
            appendLine(opener)
            appendLine("Outstanding Amount: $amtText")
            if (upiLink != null) {
                appendLine()
                appendLine("Quick UPI Payment Link: $upiLink")
            }
            appendLine()
            append("Regards,\n${company?.name ?: "Apex Business Studio"}")
        }
    }
    var editableMessage by remember(defaultMessage) { mutableStateOf(defaultMessage) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Payment Reminder • ${invoice.invoiceNumber}") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                ApexDropdownSelector(
                    label = "Reminder Preset",
                    options = presets,
                    selected = selectedPreset,
                    onSelected = { selectedPreset = it }
                )
                OutlinedTextField(
                    value = editableMessage,
                    onValueChange = { editableMessage = it },
                    label = { Text("Message (WhatsApp / Email / SMS)") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp)
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(Intent.EXTRA_SUBJECT, "Payment Reminder: ${invoice.invoiceNumber}")
                        putExtra(Intent.EXTRA_TEXT, editableMessage)
                    }
                    context.startActivity(Intent.createChooser(intent, "Send Payment Reminder"))
                    onDismiss()
                },
                modifier = Modifier.testTag("reminder_send_btn")
            ) {
                Icon(Icons.Default.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Share Reminder")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Close") } }
    )
}
