package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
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
import com.example.core.ForecastScenario
import com.example.core.RenewalState
import com.example.data.local.*
import com.example.data.repository.formatInrFromPaise
import com.example.ui.components.*
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalApexColors
import com.example.viewmodel.ApexStudioUiState
import com.example.viewmodel.ApexStudioViewModel

@Composable
fun BusinessHubScreen(
    state: ApexStudioUiState,
    viewModel: ApexStudioViewModel,
    onOpenInvoiceStudio: () -> Unit = {},
    onBack: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    var showAddInvoice by remember { mutableStateOf(false) }
    var showAddExpense by remember { mutableStateOf(false) }
    var showAddVendor by remember { mutableStateOf(false) }
    var showAddRenewal by remember { mutableStateOf(false) }
    var paymentTargetInvoice by remember { mutableStateOf<InvoiceEntity?>(null) }
    var paymentTargetVendor by remember { mutableStateOf<VendorEntity?>(null) }
    var cancelTargetInvoice by remember { mutableStateOf<InvoiceEntity?>(null) }
    var invoiceQuery by remember { mutableStateOf("") }
    var invoiceStatusFilter by remember { mutableStateOf("All") }
    var forecastScenario by remember { mutableStateOf(ForecastScenario.EXPECTED) }
    var forecastHorizonDays by remember { mutableIntStateOf(30) }
    var pendingDelete by remember { mutableStateOf<PendingDeleteTarget?>(null) }

    val context = LocalContext.current
    val apexColors = LocalApexColors.current
    val currency = state.activeCompany?.currency ?: "INR"
    val masked = state.settings.maskFinancials
    val m = state.metrics

    Column(modifier = Modifier.fillMaxSize()) {
        ApexModuleTopBar(
            title = "Apex Business Hub",
            subtitle = "GST Invoicing • AR Aging • Cash-Flow • Vendors",
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = {
                        when (tab) {
                            2 -> showAddExpense = true
                            3 -> showAddVendor = true
                            4 -> showAddRenewal = true
                            else -> showAddInvoice = true
                        }
                    },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("finance_add_button")
                ) {
                    Icon(Icons.Default.AddCircle, contentDescription = "Add Financial Record", tint = apexColors.cyanAccent)
                }
            }
        )

        ApexTabRow(
            tabs = listOf(
                "Invoices (${state.invoices.size})",
                "AR Aging & Forecast",
                "Expenses (${state.expenses.size})",
                "Vendors (${state.vendors.size})",
                "Renewals (${state.renewals.size})",
                "Payments (${state.payments.size})"
            ),
            selectedIndex = tab,
            onSelect = { tab = it }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ApexKpiCard(
                        label = "Cash Collected",
                        value = formatInrFromPaise(m.cashReceivedPaise, currency, masked),
                        subtitle = "AR Due: ${formatInrFromPaise(m.outstandingReceivablesPaise, currency, masked)}",
                        icon = Icons.Default.AccountBalanceWallet,
                        accentColor = apexColors.success,
                        modifier = Modifier.weight(1f)
                    )
                    ApexKpiCard(
                        label = "Net Cash Surplus",
                        value = formatInrFromPaise(m.cashSurplusPaise, currency, masked),
                        subtitle = "Payables: ${formatInrFromPaise(m.vendorPayablesPaise, currency, masked)}",
                        icon = Icons.Default.Analytics,
                        accentColor = if (m.cashSurplusPaise >= 0) apexColors.cyanAccent else apexColors.error,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            when (tab) {
                0 -> {
                    item {
                        ApexSurfaceCard(
                            onClick = onOpenInvoiceStudio,
                            accentBorder = apexColors.cyanAccent.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth().testTag("open_invoice_studio_banner")
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Invoice Studio • 10 PDF Templates", style = MaterialTheme.typography.titleSmall, color = apexColors.cyanAccent)
                                    Text(
                                        "Multi-line GST wizard, HSN tables, recurring schedules, credit notes & live PDF preview",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(Icons.Default.ChevronRight, contentDescription = "Open Invoice Studio", tint = apexColors.cyanAccent)
                            }
                        }
                    }
                    if (state.invoices.isNotEmpty()) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = invoiceQuery,
                                    onValueChange = { invoiceQuery = it },
                                    placeholder = { Text("Search invoice #, client, or notes...") },
                                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("invoice_search_input")
                                )
                                val statuses = listOf("All", "Issued", "Partial", "Paid", "Overdue", "Cancelled")
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    items(statuses) { st ->
                                        FilterChip(
                                            selected = invoiceStatusFilter == st,
                                            onClick = { invoiceStatusFilter = st },
                                            label = { Text(st) },
                                            modifier = Modifier.testTag("invoice_filter_${st.lowercase()}")
                                        )
                                    }
                                }
                            }
                        }
                    }
                    val filteredInvoices = state.invoices.filter { inv ->
                        val clientName = state.clients.firstOrNull { it.id == inv.clientId }?.companyName.orEmpty()
                        val matchesStatus = invoiceStatusFilter == "All" || inv.status.equals(invoiceStatusFilter, ignoreCase = true)
                        val matchesQuery = invoiceQuery.isBlank() ||
                            inv.invoiceNumber.contains(invoiceQuery, ignoreCase = true) ||
                            clientName.contains(invoiceQuery, ignoreCase = true) ||
                            inv.notes.contains(invoiceQuery, ignoreCase = true)
                        matchesStatus && matchesQuery
                    }
                    if (filteredInvoices.isEmpty()) {
                        item {
                            ApexEmptyState(
                                icon = Icons.AutoMirrored.Filled.ReceiptLong,
                                title = if (state.invoices.isEmpty()) "No invoices issued" else "No matching invoices",
                                description = if (state.invoices.isEmpty()) {
                                    "Issue deterministic Indian GST (CGST+SGST / IGST) or Non-GST invoices, share tax summaries, and track partial/full payments."
                                } else {
                                    "Clear the invoice search or select All statuses to inspect your full billing register."
                                },
                                actionLabel = if (state.invoices.isEmpty()) "Issue Invoice" else "Show All",
                                onAction = {
                                    if (state.invoices.isEmpty()) showAddInvoice = true else {
                                        invoiceQuery = ""
                                        invoiceStatusFilter = "All"
                                    }
                                }
                            )
                        }
                    } else {
                        items(filteredInvoices, key = { it.id }) { inv ->
                            val client = state.clients.firstOrNull { it.id == inv.clientId }
                            val clientName = client?.companyName ?: "Client"
                            val duePaise = (inv.totalPaise - inv.paidPaise).coerceAtLeast(0L)
                            ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(inv.invoiceNumber, style = MaterialTheme.typography.labelMedium, color = apexColors.cyanAccent)
                                        Text(clientName, style = MaterialTheme.typography.titleMedium)
                                        Text("${inv.invoiceType} • Issued ${inv.issueDate} • Due ${inv.dueDate}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    ApexStatusChip(inv.status, statusColorFor(inv.status))
                                }
                                Spacer(Modifier.height(8.dp))
                                Text(
                                    text = if (inv.gstType == "IGST") {
                                        "Subtotal ${formatInrFromPaise(inv.subtotalPaise, currency, masked)} + IGST(${inv.gstRatePercent}%) ${formatInrFromPaise(inv.igstPaise, currency, masked)}"
                                    } else if (inv.gstRatePercent > 0) {
                                        "Subtotal ${formatInrFromPaise(inv.subtotalPaise, currency, masked)} + CGST ${formatInrFromPaise(inv.cgstPaise, currency, masked)} + SGST ${formatInrFromPaise(inv.sgstPaise, currency, masked)}"
                                    } else {
                                        "Tax-Exempt / Non-GST"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = apexColors.textMuted
                                )
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            "Total: ${formatInrFromPaise(inv.totalPaise, currency, masked)}",
                                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily)
                                        )
                                        Text(
                                            "Balance Due: ${formatInrFromPaise(duePaise, currency, masked)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (duePaise > 0) apexColors.warning else apexColors.success
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                        OutlinedButton(
                                            onClick = {
                                                ApexPdfPrintEngine.printGstInvoice(
                                                    context = context,
                                                    invoice = inv,
                                                    company = state.activeCompany,
                                                    client = client
                                                )
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("print_invoice_${inv.id}")
                                        ) {
                                            Icon(Icons.Default.Print, contentDescription = "Print or Save PDF", modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("PDF")
                                        }
                                        val companyUpi = state.activeCompany?.upiId.orEmpty()
                                        if (duePaise > 0L && companyUpi.isNotBlank()) {
                                            OutlinedButton(
                                                onClick = {
                                                    val upiUri = ApexPdfPrintEngine.buildUpiPaymentUri(
                                                        upiId = companyUpi,
                                                        payeeName = state.activeCompany?.name ?: "Apex Studio",
                                                        amountPaise = duePaise,
                                                        invoiceNumber = inv.invoiceNumber,
                                                        currency = currency
                                                    )
                                                    if (upiUri != null) {
                                                        val msg = "Payment Request for ${inv.invoiceNumber} (${formatInrFromPaise(duePaise, currency, false)})\nUPI Link: $upiUri"
                                                        val intent = Intent(Intent.ACTION_SEND).apply {
                                                            type = "text/plain"
                                                            putExtra(Intent.EXTRA_SUBJECT, "UPI Payment - ${inv.invoiceNumber}")
                                                            putExtra(Intent.EXTRA_TEXT, msg)
                                                        }
                                                        context.startActivity(Intent.createChooser(intent, "Share UPI Payment Link"))
                                                    }
                                                },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                                modifier = Modifier.testTag("upi_invoice_${inv.id}")
                                            ) {
                                                Icon(Icons.Default.QrCode2, contentDescription = "Share UPI Payment Link", modifier = Modifier.size(16.dp))
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                val company = state.activeCompany
                                                val taxSummary = when {
                                                    inv.gstRatePercent <= 0 -> "Tax: Exempt / Non-GST"
                                                    inv.gstType == "IGST" -> "IGST (${inv.gstRatePercent}%): ${formatInrFromPaise(inv.igstPaise, currency, false)}"
                                                    else -> "CGST (${inv.gstRatePercent / 2}%): ${formatInrFromPaise(inv.cgstPaise, currency, false)}\nSGST (${inv.gstRatePercent / 2}%): ${formatInrFromPaise(inv.sgstPaise, currency, false)}"
                                                }
                                                val shareBody = buildString {
                                                    appendLine("${inv.invoiceType.uppercase()}: ${inv.invoiceNumber}")
                                                    appendLine("From: ${company?.name ?: "Apex Studio"}")
                                                    if (company != null && company.gstin.isNotBlank()) appendLine("Seller GSTIN: ${company.gstin}")
                                                    appendLine("Bill To: $clientName")
                                                    if (client != null && client.gstin.isNotBlank()) appendLine("Client GSTIN: ${client.gstin}")
                                                    appendLine("Issue Date: ${inv.issueDate} | Due Date: ${inv.dueDate}")
                                                    appendLine("---")
                                                    appendLine("Taxable Value: ${formatInrFromPaise(inv.subtotalPaise, currency, false)}")
                                                    appendLine(taxSummary)
                                                    appendLine("Grand Total: ${formatInrFromPaise(inv.totalPaise, currency, false)}")
                                                    appendLine("Paid: ${formatInrFromPaise(inv.paidPaise, currency, false)}")
                                                    appendLine("Balance Due: ${formatInrFromPaise(duePaise, currency, false)}")
                                                    if (company != null && company.upiId.isNotBlank()) appendLine("UPI Payment ID: ${company.upiId}")
                                                    if (inv.notes.isNotBlank()) appendLine("Notes: ${inv.notes}")
                                                }
                                                val intent = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_SUBJECT, "${inv.invoiceNumber} - $clientName")
                                                    putExtra(Intent.EXTRA_TEXT, shareBody)
                                                }
                                                context.startActivity(Intent.createChooser(intent, "Share GST Invoice"))
                                            },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("share_invoice_${inv.id}")
                                        ) {
                                            Icon(Icons.Default.Share, contentDescription = "Share Invoice", modifier = Modifier.size(16.dp))
                                        }
                                        if (duePaise > 0 && inv.status != "Cancelled") {
                                            Button(
                                                onClick = { paymentTargetInvoice = inv },
                                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                            ) {
                                                Text("Pay")
                                            }
                                        }
                                    }
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (inv.paidPaise == 0L && inv.status != "Cancelled") {
                                        TextButton(
                                            onClick = { cancelTargetInvoice = inv },
                                            modifier = Modifier.testTag("void_invoice_${inv.id}")
                                        ) {
                                            Icon(Icons.Default.Cancel, contentDescription = null, modifier = Modifier.size(14.dp), tint = apexColors.warning)
                                            Spacer(Modifier.width(4.dp))
                                            Text("Void", color = apexColors.warning)
                                        }
                                    }
                                    ApexDeleteIconButton(
                                        contentDescription = "Delete invoice ${inv.invoiceNumber}",
                                        tag = "delete_invoice_${inv.id}",
                                        onClick = {
                                            pendingDelete = PendingDeleteTarget(
                                                section = "Invoice",
                                                label = inv.invoiceNumber,
                                                warning = if (inv.paidPaise > 0L) "This invoice has recorded payments. Deleting it removes it from billing totals." else null
                                            ) { viewModel.deleteInvoice(inv) }
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                1 -> {
                    item {
                        val aging = m.receivablesAging
                        ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            ApexSectionHeader(
                                title = "Accounts Receivable Aging",
                                subtitle = "Deterministic bucket breakdown by invoice due date"
                            )
                            Spacer(Modifier.height(12.dp))
                            ApexFinanceBarChart(
                                bars = listOf(
                                    Triple("Not Yet Due (${formatInrFromPaise(aging.notDuePaise, currency, masked)})", aging.notDuePaise, apexColors.success),
                                    Triple("1–30 Days Overdue (${formatInrFromPaise(aging.days1To30Paise, currency, masked)})", aging.days1To30Paise, apexColors.cyanAccent),
                                    Triple("31–60 Days Overdue (${formatInrFromPaise(aging.days31To60Paise, currency, masked)})", aging.days31To60Paise, apexColors.warning),
                                    Triple("61–90 Days Overdue (${formatInrFromPaise(aging.days61To90Paise, currency, masked)})", aging.days61To90Paise, apexColors.violetAccent),
                                    Triple("90+ Days Overdue (${formatInrFromPaise(aging.over90DaysPaise, currency, masked)})", aging.over90DaysPaise, apexColors.error)
                                )
                            )
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "Total Unpaid Receivables: ${formatInrFromPaise(aging.totalPaise, currency, masked)}",
                                style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = apexColors.cyanAccent
                            )
                        }
                    }

                    item {
                        val recurringMonthlyPaise = state.expenses
                            .filter { it.isRecurring }
                            .sumOf { it.amountPaise + it.taxPaise }
                        val forecast = remember(
                            forecastScenario,
                            forecastHorizonDays,
                            m.cashSurplusPaise,
                            m.outstandingReceivablesPaise,
                            m.weightedPipelinePaise,
                            m.upcomingRenewalsPaise,
                            recurringMonthlyPaise
                        ) {
                            BusinessCalculations.calculateCashFlowForecast(
                                scenario = forecastScenario,
                                horizonDays = forecastHorizonDays,
                                currentCashSurplusPaise = m.cashSurplusPaise,
                                outstandingReceivablesPaise = m.outstandingReceivablesPaise,
                                weightedPipelinePaise = m.weightedPipelinePaise,
                                upcomingRenewalsPaise = m.upcomingRenewalsPaise,
                                monthlyRecurringExpensesPaise = recurringMonthlyPaise
                            )
                        }

                        ApexSurfaceCard(
                            accentBorder = apexColors.violetAccent.copy(alpha = 0.35f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            ApexSectionHeader(
                                title = "Deterministic Cash-Flow Forecast",
                                subtitle = "Transparent assumptions — zero invented figures"
                            )
                            Spacer(Modifier.height(10.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ForecastScenario.entries.forEach { scen ->
                                    FilterChip(
                                        selected = forecastScenario == scen,
                                        onClick = { forecastScenario = scen },
                                        label = { Text(scen.label) },
                                        modifier = Modifier.testTag("forecast_scenario_${scen.name.lowercase()}")
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(30, 90).forEach { days ->
                                    FilterChip(
                                        selected = forecastHorizonDays == days,
                                        onClick = { forecastHorizonDays = days },
                                        label = { Text("$days-Day Horizon") },
                                        modifier = Modifier.testTag("forecast_horizon_$days")
                                    )
                                }
                            }
                            Spacer(Modifier.height(12.dp))
                            ForecastMetricRow("Starting Net Cash Surplus", formatInrFromPaise(forecast.startingCashPaise, currency, masked), MaterialTheme.colorScheme.onSurface)
                            ForecastMetricRow(
                                "+ Expected AR Collections (${(forecastScenario.collectionFactor * 100).toInt()}%)",
                                formatInrFromPaise(forecast.expectedCollectionsPaise, currency, masked),
                                apexColors.success
                            )
                            ForecastMetricRow(
                                "+ Weighted Pipeline Inflow (${(forecastScenario.pipelineFactor * 100).toInt()}%)",
                                formatInrFromPaise(forecast.weightedPipelineInflowPaise, currency, masked),
                                apexColors.cyanAccent
                            )
                            ForecastMetricRow(
                                "− Renewals & Recurring Outflows",
                                formatInrFromPaise(forecast.projectedOutflowsPaise, currency, masked),
                                apexColors.error
                            )
                            HorizontalDivider(modifier = Modifier.padding(vertical = 8.dp), color = apexColors.border)
                            ForecastMetricRow(
                                "Projected Ending Cash ($forecastHorizonDays days)",
                                formatInrFromPaise(forecast.projectedEndingCashPaise, currency, masked),
                                if (forecast.projectedEndingCashPaise >= 0) apexColors.success else apexColors.error
                            )
                        }
                    }
                }

                2 -> {
                    if (state.expenses.isEmpty()) {
                        item {
                            ApexEmptyState(
                                icon = Icons.Default.MoneyOff,
                                title = "No expenses logged",
                                description = "Track VPS hosting, domains, AI costs, software licenses, and project-allocated expenses.",
                                actionLabel = "Add Expense",
                                onAction = { showAddExpense = true }
                            )
                        }
                    } else {
                        items(state.expenses, key = { it.id }) { exp ->
                            ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(exp.vendor, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "${exp.category} • ${exp.expenseDate} • ${exp.paymentMethod}" + if (exp.isRecurring) " • Recurring" else "",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            formatInrFromPaise(exp.amountPaise + exp.taxPaise, currency, masked),
                                            style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                            color = apexColors.error
                                        )
                                        ApexDeleteIconButton(
                                            contentDescription = "Delete expense ${exp.vendor}",
                                            tag = "delete_expense_${exp.id}",
                                            onClick = {
                                                pendingDelete = PendingDeleteTarget("Expense", "${exp.vendor} (${exp.category})") {
                                                    viewModel.deleteExpense(exp)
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
                    if (state.vendors.isEmpty()) {
                        item {
                            ApexEmptyState(
                                icon = Icons.Default.Handshake,
                                title = "No vendors or subcontractors",
                                description = "Track freelancers, cloud infrastructure providers, UI designers, and pending subcontractor payables.",
                                actionLabel = "Add Vendor",
                                onAction = { showAddVendor = true }
                            )
                        }
                    } else {
                        items(state.vendors, key = { it.id }) { vendor ->
                            val payablePaise = (vendor.totalBilledPaise - vendor.totalPaidPaise).coerceAtLeast(0L)
                            ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(vendor.name, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "${vendor.serviceProvided} ${if (vendor.contactInfo.isNotBlank()) "• ${vendor.contactInfo}" else ""}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        ApexStatusChip(
                                            if (payablePaise > 0) "Payable Due" else "Settled",
                                            if (payablePaise > 0) apexColors.warning else apexColors.success
                                        )
                                        ApexDeleteIconButton(
                                            contentDescription = "Delete vendor ${vendor.name}",
                                            tag = "delete_vendor_${vendor.id}",
                                            onClick = {
                                                pendingDelete = PendingDeleteTarget("Vendor", vendor.name) {
                                                    viewModel.deleteVendor(vendor)
                                                }
                                            }
                                        )
                                    }
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "Billed: ${formatInrFromPaise(vendor.totalBilledPaise, currency, masked)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "Paid: ${formatInrFromPaise(vendor.totalPaidPaise, currency, masked)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = apexColors.success
                                    )
                                    Text(
                                        "Due: ${formatInrFromPaise(payablePaise, currency, masked)}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = if (payablePaise > 0) apexColors.warning else apexColors.textMuted
                                    )
                                }
                                if (vendor.notes.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(vendor.notes, style = MaterialTheme.typography.bodySmall, color = apexColors.textMuted)
                                }
                                if (payablePaise > 0L) {
                                    Spacer(Modifier.height(8.dp))
                                    OutlinedButton(
                                        onClick = { paymentTargetVendor = vendor },
                                        modifier = Modifier.testTag("pay_vendor_${vendor.id}")
                                    ) {
                                        Icon(Icons.Default.Payments, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Record Payout")
                                    }
                                }
                            }
                        }
                    }
                }

                4 -> {
                    if (state.renewals.isEmpty()) {
                        item {
                            ApexEmptyState(
                                icon = Icons.Default.Autorenew,
                                title = "No renewals tracked",
                                description = "Keep domains, SSL certificates, VPS hosting plans, and AMC contracts in one renewal calendar.",
                                actionLabel = "Add Renewal",
                                onAction = { showAddRenewal = true }
                            )
                        }
                    } else {
                        val nowMs = System.currentTimeMillis()
                        val sortedRenewals = state.renewals
                            .map { it to BusinessCalculations.calculateRenewalUrgency(it.renewalDate, it.status, nowMs) }
                            .sortedWith(
                                compareBy<Pair<RenewalEntity, com.example.core.RenewalUrgency>> {
                                    when (it.second.state) {
                                        RenewalState.OVERDUE -> 0
                                        RenewalState.DUE_SOON -> 1
                                        RenewalState.UPCOMING -> 2
                                        RenewalState.RENEWED -> 3
                                    }
                                }.thenBy { it.second.daysRemaining ?: Int.MAX_VALUE }
                            )
                        items(sortedRenewals, key = { it.first.id }) { (ren, urgency) ->
                            val urgencyColor = when (urgency.state) {
                                RenewalState.OVERDUE -> apexColors.error
                                RenewalState.DUE_SOON -> apexColors.warning
                                RenewalState.UPCOMING -> apexColors.cyanAccent
                                RenewalState.RENEWED -> apexColors.success
                            }
                            ApexSurfaceCard(
                                accentBorder = if (urgency.state == RenewalState.OVERDUE) apexColors.error.copy(alpha = 0.5f) else null,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(ren.itemName, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "${ren.category} • ${ren.provider} • ${ren.billingCycle} • Due ${ren.renewalDate}",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(horizontalAlignment = Alignment.End) {
                                            Text(
                                                formatInrFromPaise(ren.amountPaise, currency, masked),
                                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                                color = urgencyColor
                                            )
                                            Spacer(Modifier.height(4.dp))
                                            ApexStatusChip(urgency.statusText, urgencyColor)
                                        }
                                        ApexDeleteIconButton(
                                            contentDescription = "Delete renewal ${ren.itemName}",
                                            tag = "delete_renewal_${ren.id}",
                                            onClick = {
                                                pendingDelete = PendingDeleteTarget("Renewal", ren.itemName) {
                                                    viewModel.deleteRenewal(ren)
                                                }
                                            }
                                        )
                                    }
                                }
                                if (ren.status != "Renewed") {
                                    Spacer(Modifier.height(8.dp))
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { viewModel.renewAndLogExpense(ren) },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("renew_rollover_${ren.id}")
                                        ) {
                                            Icon(Icons.Default.Autorenew, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Renew & Log Expense")
                                        }
                                        OutlinedButton(
                                            onClick = { viewModel.markRenewalCompleted(ren) },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                            modifier = Modifier.testTag("complete_renewal_${ren.id}")
                                        ) {
                                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Mark Paid")
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                5 -> {
                    if (state.payments.isEmpty()) {
                        item {
                            ApexEmptyState(
                                icon = Icons.Default.Payments,
                                title = "No payments recorded",
                                description = "Record UPI, NEFT, IMPS, RTGS, or card receipts against issued invoices."
                            )
                        }
                    } else {
                        items(state.payments, key = { it.id }) { pay ->
                            val linkedInv = state.invoices.firstOrNull { it.id == pay.invoiceId }
                            val invNum = linkedInv?.invoiceNumber ?: "Invoice"
                            val client = state.clients.firstOrNull { it.id == pay.clientId }
                            ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("$invNum • ${pay.method}", style = MaterialTheme.typography.titleMedium)
                                        Text("Date: ${pay.paymentDate} ${if (pay.referenceNumber.isNotBlank()) "• Ref: ${pay.referenceNumber}" else ""}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    Text(
                                        formatInrFromPaise(pay.amountPaise, currency, masked),
                                        style = MaterialTheme.typography.titleSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = apexColors.success
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(
                                        onClick = {
                                            ApexPdfPrintEngine.printPaymentReceipt(
                                                context = context,
                                                payment = pay,
                                                invoice = linkedInv,
                                                company = state.activeCompany,
                                                client = client
                                            )
                                        },
                                        modifier = Modifier.testTag("print_receipt_${pay.id}")
                                    ) {
                                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Receipt PDF")
                                    }
                                    TextButton(
                                        onClick = {
                                            val receiptText = buildString {
                                                appendLine("PAYMENT RECEIPT — ${state.activeCompany?.name ?: "Apex Business Studio"}")
                                                appendLine("Receipt Ref: RCPT-${pay.id.take(8).uppercase()}")
                                                appendLine("Received From: ${client?.companyName ?: "Client"}")
                                                appendLine("Invoice: $invNum | Date: ${pay.paymentDate}")
                                                appendLine("Mode: ${pay.method}${if (pay.referenceNumber.isNotBlank()) " (Ref: ${pay.referenceNumber})" else ""}")
                                                appendLine("Amount Received: ${formatInrFromPaise(pay.amountPaise, currency, false)}")
                                            }
                                            val share = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_SUBJECT, "Payment Receipt - $invNum")
                                                putExtra(Intent.EXTRA_TEXT, receiptText)
                                            }
                                            context.startActivity(Intent.createChooser(share, "Share Payment Receipt"))
                                        },
                                        modifier = Modifier.testTag("share_receipt_${pay.id}")
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Share")
                                    }
                                    ApexDeleteIconButton(
                                        contentDescription = "Delete payment for $invNum",
                                        tag = "delete_payment_${pay.id}",
                                        onClick = {
                                            pendingDelete = PendingDeleteTarget(
                                                section = "Payment",
                                                label = "${formatInrFromPaise(pay.amountPaise, currency, false)} ($invNum)",
                                                warning = "The linked invoice balance will be automatically recalculated."
                                            ) { viewModel.deletePayment(pay) }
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

    ApexDeleteConfirmDialog(target = pendingDelete, onDismiss = { pendingDelete = null })

    if (showAddInvoice) {
        AddInvoiceDialog(
            clients = state.clients,
            projects = state.projects,
            onDismiss = { showAddInvoice = false },
            onSave = { cid, pid, type, sub, gstType, rate, due, notes ->
                viewModel.addInvoice(cid, pid, type, sub, gstType, rate, due, notes)
                showAddInvoice = false
            }
        )
    }

    cancelTargetInvoice?.let { inv ->
        var voidReason by remember(inv.id) { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { cancelTargetInvoice = null },
            title = { Text("Void Invoice ${inv.invoiceNumber}?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Cancelled invoices are excluded from GST turnover, GSTR-1 exports, and accounts receivable balances. Invoices with recorded payments cannot be voided.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = voidReason,
                        onValueChange = { voidReason = it },
                        label = { Text("Cancellation Reason (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.cancelInvoice(inv, voidReason)
                        cancelTargetInvoice = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = apexColors.error)
                ) { Text("Confirm Void") }
            },
            dismissButton = {
                TextButton(onClick = { cancelTargetInvoice = null }) { Text("Keep Invoice") }
            }
        )
    }

    if (showAddExpense) {
        AddExpenseDialog(
            projects = state.projects,
            onDismiss = { showAddExpense = false },
            onSave = { cat, vendor, amt, tax, pid, rec, cycle, method, notes ->
                viewModel.addExpense(cat, vendor, amt, tax, pid, rec, cycle, method, notes)
                showAddExpense = false
            }
        )
    }

    if (showAddVendor) {
        AddVendorDialog(
            onDismiss = { showAddVendor = false },
            onSave = { name, service, contact, billed, paid, notes ->
                viewModel.addVendor(name, service, contact, billed, paid, notes)
                showAddVendor = false
            }
        )
    }

    if (showAddRenewal) {
        var name by remember { mutableStateOf("") }
        var cat by remember { mutableStateOf("Domain") }
        var provider by remember { mutableStateOf("") }
        var amt by remember { mutableStateOf("1200") }
        var date by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddRenewal = false },
            title = { Text("Add Renewal Reminder") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Item / Domain / Plan *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    ApexDropdownSelector("Category", listOf("Domain", "VPS Hosting", "SSL Certificate", "AMC Contract", "Software License"), cat, { cat = it })
                    OutlinedTextField(value = provider, onValueChange = { provider = it }, label = { Text("Provider") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = amt, onValueChange = { amt = it }, label = { Text("Amount") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Due DD-MM-YYYY") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addRenewal(name, cat, provider, amt.toDoubleOrNull() ?: 0.0, date, "Yearly", null)
                        showAddRenewal = false
                    },
                    enabled = name.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddRenewal = false }) { Text("Cancel") } }
        )
    }

    paymentTargetInvoice?.let { inv ->
        val dueRupees = ((inv.totalPaise - inv.paidPaise).coerceAtLeast(0L)) / 100.0
        var amount by remember(inv.id) { mutableStateOf("%.2f".format(dueRupees)) }
        var method by remember { mutableStateOf("UPI") }
        var ref by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { paymentTargetInvoice = null },
            title = { Text("Record Payment (${inv.invoiceNumber})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text("Amount Received *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    ApexDropdownSelector("Payment Method", listOf("UPI", "NEFT", "IMPS", "RTGS", "Bank Transfer", "Card", "Cash"), method, { method = it })
                    OutlinedTextField(value = ref, onValueChange = { ref = it }, label = { Text("UTR / Transaction Reference") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.recordInvoicePayment(inv, amount.toDoubleOrNull() ?: 0.0, method, ref)
                        paymentTargetInvoice = null
                    },
                    enabled = (amount.toDoubleOrNull() ?: 0.0) > 0.0
                ) { Text("Allocate Payment") }
            },
            dismissButton = { TextButton(onClick = { paymentTargetInvoice = null }) { Text("Cancel") } }
        )
    }

    paymentTargetVendor?.let { vendor ->
        val dueRupees = ((vendor.totalBilledPaise - vendor.totalPaidPaise).coerceAtLeast(0L)) / 100.0
        var amount by remember(vendor.id) { mutableStateOf("%.2f".format(dueRupees)) }
        AlertDialog(
            onDismissRequest = { paymentTargetVendor = null },
            title = { Text("Record Vendor Payout") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${vendor.name} (${vendor.serviceProvided})", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    OutlinedTextField(
                        value = amount,
                        onValueChange = { amount = it },
                        label = { Text("Payout Amount *") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.recordVendorPayment(vendor, amount.toDoubleOrNull() ?: 0.0)
                        paymentTargetVendor = null
                    },
                    enabled = (amount.toDoubleOrNull() ?: 0.0) > 0.0
                ) { Text("Save Payout") }
            },
            dismissButton = { TextButton(onClick = { paymentTargetVendor = null }) { Text("Cancel") } }
        )
    }
}

@Composable
private fun ForecastMetricRow(
    label: String,
    value: String,
    valueColor: androidx.compose.ui.graphics.Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.labelLarge.copy(fontFamily = JetBrainsMonoFontFamily), color = valueColor)
    }
}

@Composable
fun AddVendorDialog(
    onDismiss: () -> Unit,
    onSave: (String, String, String, Double, Double, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var service by remember { mutableStateOf("Freelance Developer") }
    var contact by remember { mutableStateOf("") }
    var billed by remember { mutableStateOf("") }
    var paid by remember { mutableStateOf("0") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Vendor / Subcontractor") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Vendor / Freelancer Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                ApexDropdownSelector("Service Provided", listOf("Freelance Developer", "UI/UX Designer", "Cloud / VPS Provider", "QA / Security Audit", "Domain & SSL Registrar", "Marketing Partner"), service, { service = it })
                OutlinedTextField(value = contact, onValueChange = { contact = it }, label = { Text("Email / Mobile / UPI") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = billed, onValueChange = { billed = it }, label = { Text("Total Billed") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = paid, onValueChange = { paid = it }, label = { Text("Total Paid") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes / Agreement") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(name, service, contact, billed.toDoubleOrNull() ?: 0.0, paid.toDoubleOrNull() ?: 0.0, notes)
                },
                enabled = name.isNotBlank()
            ) { Text("Save Vendor") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun AddInvoiceDialog(
    clients: List<ClientEntity>,
    projects: List<ProjectEntity>,
    onDismiss: () -> Unit,
    onSave: (String, String?, String, Double, String, Int, String, String) -> Unit
) {
    var selectedClient by remember { mutableStateOf(clients.firstOrNull()?.companyName ?: "") }
    var selectedProject by remember { mutableStateOf("None") }
    var invoiceType by remember { mutableStateOf("GST Invoice") }
    var subtotal by remember { mutableStateOf("50000") }
    var gstType by remember { mutableStateOf("CGST+SGST") }
    var gstRate by remember { mutableStateOf("18") }
    var dueDate by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Issue Invoice") },
        text = {
            if (clients.isEmpty()) {
                Text("Please add a client in Apex CRM first.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ApexDropdownSelector("Client *", clients.map { it.companyName }, selectedClient, { selectedClient = it })
                    if (projects.isNotEmpty()) {
                        ApexDropdownSelector("Project (Optional)", listOf("None") + projects.map { it.name }, selectedProject, { selectedProject = it })
                    }
                    ApexDropdownSelector("Invoice Type", listOf("GST Invoice", "Non-GST Invoice", "Milestone Invoice", "Advance Invoice", "Proforma Invoice"), invoiceType, { invoiceType = it })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = subtotal, onValueChange = { subtotal = it }, label = { Text("Taxable Amt") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = gstRate, onValueChange = { gstRate = it }, label = { Text("GST %") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    ApexDropdownSelector("Tax Mode", listOf("CGST+SGST", "IGST"), gstType, { gstType = it })
                    OutlinedTextField(value = dueDate, onValueChange = { dueDate = it }, label = { Text("Due Date (DD-MM-YYYY)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Line Item / Notes") }, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            if (clients.isNotEmpty()) {
                Button(
                    onClick = {
                        val cid = clients.firstOrNull { it.companyName == selectedClient }?.id.orEmpty()
                        val pid = projects.firstOrNull { it.name == selectedProject }?.id
                        onSave(cid, pid, invoiceType, subtotal.toDoubleOrNull() ?: 0.0, gstType, gstRate.toIntOrNull() ?: 18, dueDate, notes)
                    },
                    enabled = (subtotal.toDoubleOrNull() ?: 0.0) > 0.0 && selectedClient.isNotBlank()
                ) { Text("Issue Invoice") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun AddExpenseDialog(
    projects: List<ProjectEntity>,
    onDismiss: () -> Unit,
    onSave: (String, String, Double, Double, String?, Boolean, String, String, String) -> Unit
) {
    var category by remember { mutableStateOf("VPS Hosting") }
    var vendor by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
    var tax by remember { mutableStateOf("0") }
    var selectedProject by remember { mutableStateOf("General Business") }
    var isRecurring by remember { mutableStateOf(false) }
    var method by remember { mutableStateOf("UPI") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Record Business Expense") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                ApexDropdownSelector("Category", listOf("VPS Hosting", "Domains", "Software Subscriptions", "AI API Costs", "Developer Tools", "Freelancer Payment", "Marketing", "Office"), category, { category = it })
                OutlinedTextField(value = vendor, onValueChange = { vendor = it }, label = { Text("Vendor Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = amount, onValueChange = { amount = it }, label = { Text("Amount *") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = tax, onValueChange = { tax = it }, label = { Text("Tax") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                if (projects.isNotEmpty()) {
                    ApexDropdownSelector("Allocate to Project", listOf("General Business") + projects.map { it.name }, selectedProject, { selectedProject = it })
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = isRecurring, onCheckedChange = { isRecurring = it })
                    Text("Monthly recurring expense (used in Cash-Flow Forecast)", style = MaterialTheme.typography.bodySmall)
                }
                ApexDropdownSelector("Payment Method", listOf("UPI", "Card", "Bank Transfer", "Cash"), method, { method = it })
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val pid = projects.firstOrNull { it.name == selectedProject }?.id
                    onSave(category, vendor, amount.toDoubleOrNull() ?: 0.0, tax.toDoubleOrNull() ?: 0.0, pid, isRecurring, if (isRecurring) "Monthly" else "One-time", method, notes)
                },
                enabled = (amount.toDoubleOrNull() ?: 0.0) > 0.0
            ) { Text("Save Expense") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
