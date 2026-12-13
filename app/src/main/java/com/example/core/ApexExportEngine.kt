package com.example.core

import com.example.data.local.*
import com.example.data.repository.formatInrFromPaise
import com.example.viewmodel.ApexStudioUiState
import com.squareup.moshi.Moshi
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class GstTaxSummary(
    val totalTaxablePaise: Long,
    val totalCgstPaise: Long,
    val totalSgstPaise: Long,
    val totalIgstPaise: Long,
    val totalOutputGstPaise: Long,
    val totalInputTaxCreditPaise: Long,
    val netGstPayableEstimatePaise: Long
)

object ApexExportEngine {

    private val moshi: Moshi = Moshi.Builder().build()

    fun calculateGstSummary(
        invoices: List<InvoiceEntity>,
        expenses: List<ExpenseEntity>
    ): GstTaxSummary {
        val activeInvoices = invoices.filter { it.status != "Cancelled" }
        val taxable = activeInvoices.sumOf { it.subtotalPaise }
        val cgst = activeInvoices.sumOf { it.cgstPaise }
        val sgst = activeInvoices.sumOf { it.sgstPaise }
        val igst = activeInvoices.sumOf { it.igstPaise }
        val outputGst = cgst + sgst + igst
        val inputTax = expenses.sumOf { it.taxPaise }
        return GstTaxSummary(
            totalTaxablePaise = taxable,
            totalCgstPaise = cgst,
            totalSgstPaise = sgst,
            totalIgstPaise = igst,
            totalOutputGstPaise = outputGst,
            totalInputTaxCreditPaise = inputTax,
            netGstPayableEstimatePaise = (outputGst - inputTax).coerceAtLeast(0L)
        )
    }

    fun escapeCsvField(raw: String): String {
        val needsQuotes = raw.contains(',') || raw.contains('"') || raw.contains('\n') || raw.contains('\r')
        return if (needsQuotes) {
            "\"${raw.replace("\"", "\"\"")}\""
        } else {
            raw
        }
    }

    fun buildInvoicesCsv(
        invoices: List<InvoiceEntity>,
        clients: List<ClientEntity>
    ): String {
        val clientMap = clients.associateBy { it.id }
        val sb = StringBuilder()
        sb.appendLine("InvoiceNumber,Type,IssueDate,DueDate,ClientName,ClientGSTIN,TaxableINR,GSTMode,GSTRatePct,CGST,SGST,IGST,GrandTotal,Paid,BalanceDue,Status")
        invoices.forEach { inv ->
            val client = clientMap[inv.clientId]
            val duePaise = (inv.totalPaise - inv.paidPaise).coerceAtLeast(0L)
            val cols = listOf(
                inv.invoiceNumber,
                inv.invoiceType,
                inv.issueDate,
                inv.dueDate,
                client?.companyName ?: "Client",
                client?.gstin.orEmpty(),
                paiseToDecimal(inv.subtotalPaise),
                inv.gstType,
                inv.gstRatePercent.toString(),
                paiseToDecimal(inv.cgstPaise),
                paiseToDecimal(inv.sgstPaise),
                paiseToDecimal(inv.igstPaise),
                paiseToDecimal(inv.totalPaise),
                paiseToDecimal(inv.paidPaise),
                paiseToDecimal(duePaise),
                inv.status
            )
            sb.appendLine(cols.joinToString(",") { escapeCsvField(it) })
        }
        return sb.toString()
    }

    /**
     * Generates a Support Desk Tickets CSV with live deterministic SLA compliance status.
     */
    fun buildSupportTicketsCsv(
        tickets: List<SupportTicketEntity>,
        clients: List<ClientEntity>,
        nowMs: Long = System.currentTimeMillis()
    ): String {
        val clientMap = clients.associateBy { it.id }
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        val sb = StringBuilder()
        sb.appendLine("TicketNumber,ClientName,Subject,Category,Priority,Status,SlaHours,SlaState,SlaDetail,CreatedAtUTC")
        tickets.forEach { tkt ->
            val sla = BusinessCalculations.calculateTicketSlaStatus(tkt.createdAt, tkt.slaHours, tkt.status, nowMs)
            val cols = listOf(
                tkt.ticketNumber,
                clientMap[tkt.clientId]?.companyName ?: "Client",
                tkt.subject,
                tkt.category,
                tkt.priority,
                tkt.status,
                tkt.slaHours.toString(),
                sla.state.label,
                sla.statusText,
                fmt.format(Date(tkt.createdAt))
            )
            sb.appendLine(cols.joinToString(",") { escapeCsvField(it) })
        }
        return sb.toString()
    }

    /**
     * Generates a Controlled Release & Deployment Audit CSV linking projects, servers, branches, and backup checks.
     */
    fun buildDeploymentsCsv(
        deployments: List<DeploymentEntity>,
        projects: List<ProjectEntity>,
        servers: List<ServerEntity>
    ): String {
        val projectMap = projects.associateBy { it.id }
        val serverMap = servers.associateBy { it.id }
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        val sb = StringBuilder()
        sb.appendLine("DeployedAtUTC,ProjectName,ServerName,Environment,Branch,VersionTag,BackupVerified,RollbackVersion,Status,Notes")
        deployments.forEach { dep ->
            val cols = listOf(
                fmt.format(Date(dep.deployedAt)),
                projectMap[dep.projectId]?.name ?: "Project",
                dep.serverId?.let { serverMap[it]?.displayName } ?: "Unassigned",
                dep.environment,
                dep.branch,
                dep.versionTag,
                if (dep.backupVerified) "Yes" else "No",
                dep.rollbackVersion,
                dep.status,
                dep.notes
            )
            sb.appendLine(cols.joinToString(",") { escapeCsvField(it) })
        }
        return sb.toString()
    }

    /**
     * Formats a transparent, client-ready Planned Maintenance Advisory notice for email or WhatsApp sharing.
     */
    fun buildMaintenanceAdvisoryText(
        window: MaintenanceWindowEntity,
        monitorName: String,
        companyName: String
    ): String = buildString {
        appendLine("PLANNED MAINTENANCE ADVISORY — $companyName")
        appendLine("Title: ${window.title}")
        appendLine("Affected Service: $monitorName")
        appendLine("Window: ${window.startWindow} to ${window.endWindow}")
        appendLine("Status: ${window.status}")
        if (window.reason.isNotBlank()) appendLine("Scope / Reason: ${window.reason}")
        appendLine("Monitoring Alerts: ${if (window.suppressAlerts) "Temporarily suppressed during window" else "Active"}")
        appendLine()
        appendLine("Thank you for your patience. We will notify you once verification checks complete.")
    }.trim()

    fun buildExpensesCsv(
        expenses: List<ExpenseEntity>,
        projects: List<ProjectEntity>
    ): String {
        val projectMap = projects.associateBy { it.id }
        val sb = StringBuilder()
        sb.appendLine("ExpenseDate,Category,Vendor,Project,Amount,Tax,Total,PaymentMethod,Recurring,Notes")
        expenses.forEach { exp ->
            val cols = listOf(
                exp.expenseDate,
                exp.category,
                exp.vendor,
                exp.projectId?.let { projectMap[it]?.name } ?: "General Business",
                paiseToDecimal(exp.amountPaise),
                paiseToDecimal(exp.taxPaise),
                paiseToDecimal(exp.amountPaise + exp.taxPaise),
                exp.paymentMethod,
                if (exp.isRecurring) "Yes (${exp.billingCycle})" else "No",
                exp.notes
            )
            sb.appendLine(cols.joinToString(",") { escapeCsvField(it) })
        }
        return sb.toString()
    }

    /**
     * Generates an Indian GSTR-1-compatible invoice register CSV (B2B vs B2C supply classification)
     * excluding Cancelled invoices.
     */
    fun buildGstr1SummaryCsv(
        invoices: List<InvoiceEntity>,
        clients: List<ClientEntity>
    ): String {
        val clientMap = clients.associateBy { it.id }
        val sb = StringBuilder()
        sb.appendLine("SupplyCategory,ReceiverGSTIN,ReceiverName,InvoiceNumber,InvoiceDate,InvoiceValueINR,SACCode,TaxMode,GSTRatePct,TaxableValueINR,CGST,SGST,IGST")
        invoices.filter { it.status != "Cancelled" }.forEach { inv ->
            val client = clientMap[inv.clientId]
            val gstin = client?.gstin?.trim().orEmpty()
            val supplyCategory = if (gstin.length == 15) "B2B" else "B2C"
            val cols = listOf(
                supplyCategory,
                gstin,
                client?.companyName ?: "Client",
                inv.invoiceNumber,
                inv.issueDate,
                paiseToDecimal(inv.totalPaise),
                inv.sacCode.ifBlank { "998314" },
                inv.gstType,
                inv.gstRatePercent.toString(),
                paiseToDecimal(inv.subtotalPaise),
                paiseToDecimal(inv.cgstPaise),
                paiseToDecimal(inv.sgstPaise),
                paiseToDecimal(inv.igstPaise)
            )
            sb.appendLine(cols.joinToString(",") { escapeCsvField(it) })
        }
        return sb.toString()
    }

    /**
     * Generates a client-auditable Timesheets CSV with billable vs internal classification.
     */
    fun buildTimesheetsCsv(
        timesheets: List<TimesheetEntity>,
        projects: List<ProjectEntity>
    ): String {
        val projectMap = projects.associateBy { it.id }
        val sb = StringBuilder()
        sb.appendLine("WorkDate,ProjectName,WorkCategory,DurationMinutes,DurationHours,Billable,Description")
        timesheets.forEach { ts ->
            val hours = String.format(Locale.US, "%.2f", ts.durationMinutes / 60.0)
            val cols = listOf(
                ts.workDate,
                projectMap[ts.projectId]?.name ?: "Project",
                ts.workCategory,
                ts.durationMinutes.toString(),
                hours,
                if (ts.isBillable) "Yes" else "No",
                ts.description
            )
            sb.appendLine(cols.joinToString(",") { escapeCsvField(it) })
        }
        return sb.toString()
    }

    /**
     * Generates a compliance-ready Audit Trail CSV with UTC timestamps.
     */
    fun buildAuditLogCsv(logs: List<ActivityLogEntity>): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        val sb = StringBuilder()
        sb.appendLine("TimestampUTC,Module,EntityTitle,ActionSummary")
        logs.forEach { log ->
            val cols = listOf(
                fmt.format(Date(log.timestamp)),
                log.module,
                log.entityTitle,
                log.actionSummary
            )
            sb.appendLine(cols.joinToString(",") { escapeCsvField(it) })
        }
        return sb.toString()
    }

    /**
     * Generates a CRM Client Directory CSV with live project counts, invoiced turnover, and balance due.
     */
    fun buildClientsCsv(
        clients: List<ClientEntity>,
        invoices: List<InvoiceEntity>,
        projects: List<ProjectEntity>
    ): String {
        val sb = StringBuilder()
        sb.appendLine("CompanyName,ContactPerson,ClientType,Status,GSTIN,Email,Mobile,ProjectsCount,TotalInvoicedINR,BalanceDueINR")
        clients.forEach { client ->
            val clientInvoices = invoices.filter { it.clientId == client.id && it.status != "Cancelled" }
            val totalInvoiced = clientInvoices.sumOf { it.totalPaise }
            val balanceDue = clientInvoices.sumOf { (it.totalPaise - it.paidPaise).coerceAtLeast(0L) }
            val projCount = projects.count { it.clientId == client.id }
            val cols = listOf(
                client.companyName,
                client.contactPerson,
                client.clientType,
                client.status,
                client.gstin,
                client.email,
                client.mobile,
                projCount.toString(),
                paiseToDecimal(totalInvoiced),
                paiseToDecimal(balanceDue)
            )
            sb.appendLine(cols.joinToString(",") { escapeCsvField(it) })
        }
        return sb.toString()
    }

    fun buildExecutiveReportMarkdown(state: ApexStudioUiState): String {
        val company = state.activeCompany
        val currency = company?.currency ?: "INR"
        val m = state.metrics
        val gst = calculateGstSummary(state.invoices, state.expenses)
        val generatedAt = SimpleDateFormat("dd-MM-yyyy HH:mm", Locale.US).format(Date())

        return buildString {
            appendLine("# Executive Business Report — ${company?.name ?: "Apex Business Studio"}")
            appendLine("Generated: $generatedAt | FY: ${company?.financialYear ?: "2026-27"} | Currency: $currency")
            if (company != null && company.gstin.isNotBlank()) appendLine("GSTIN: ${company.gstin}")
            appendLine()
            appendLine("## 1. Financial Statement (Cash vs Accrual)")
            appendLine("- Total Invoiced (Accrual): ${formatInrFromPaise(m.totalInvoicedPaise, currency)}")
            appendLine("- Cash Collected (Payments): ${formatInrFromPaise(m.cashReceivedPaise, currency)}")
            appendLine("- Outstanding Receivables: ${formatInrFromPaise(m.outstandingReceivablesPaise, currency)}")
            appendLine("- Total Business Expenses: ${formatInrFromPaise(m.totalExpensesPaise, currency)}")
            appendLine("- Net Cash Surplus: ${formatInrFromPaise(m.cashSurplusPaise, currency)}")
            appendLine("- Vendor Payables Due: ${formatInrFromPaise(m.vendorPayablesPaise, currency)}")
            appendLine()
            appendLine("## 2. Indian GST Summary")
            appendLine("- Taxable Turnover: ${formatInrFromPaise(gst.totalTaxablePaise, currency)}")
            appendLine("- Output CGST: ${formatInrFromPaise(gst.totalCgstPaise, currency)}")
            appendLine("- Output SGST: ${formatInrFromPaise(gst.totalSgstPaise, currency)}")
            appendLine("- Output IGST: ${formatInrFromPaise(gst.totalIgstPaise, currency)}")
            appendLine("- Input Tax Logged on Expenses: ${formatInrFromPaise(gst.totalInputTaxCreditPaise, currency)}")
            appendLine("- Est. Net GST Payable: ${formatInrFromPaise(gst.netGstPayableEstimatePaise, currency)}")
            appendLine()
            appendLine("## 3. CRM, Projects & Operations")
            appendLine("- Clients: ${m.totalClients} (${m.activeClients} active) | Open Leads: ${m.openLeads}")
            appendLine("- Weighted Sales Pipeline: ${formatInrFromPaise(m.weightedPipelinePaise, currency)}")
            appendLine("- Active Projects: ${m.activeProjects} | Completed: ${m.completedProjects} | Open Tasks: ${m.openTasks} | Open Bugs: ${m.openBugs}")
            appendLine("- Total Logged Hours: ${"%.1f".format(m.totalBillableHours)}h")
            appendLine("- Infrastructure: ${m.serversCount} servers | Monitors UP: ${m.monitorsUpCount}/${m.monitorsCount} | Open Incidents: ${m.openIncidentsCount}")
            appendLine("- Active AMC/Contracts: ${m.activeContractsCount} | Open Support Tickets: ${m.openTicketsCount}")
        }
    }

    /**
     * Generates a portable JSON backup of the active company's business records using Moshi.
     * Security rule: Credentials, API keys, and passwords are never included.
     */
    fun buildPortableWorkspaceJson(state: ApexStudioUiState): String {
        val company = state.activeCompany
        val payload = linkedMapOf<String, Any>(
            "schemaVersion" to 4,
            "exportedAtUtc" to SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date()),
            "containsCredentials" to false,
            "counts" to linkedMapOf(
                "clients" to state.clients.size,
                "communicationLogs" to state.communicationLogs.size,
                "leads" to state.leads.size,
                "quotations" to state.quotations.size,
                "contracts" to state.contracts.size,
                "projects" to state.projects.size,
                "sprints" to state.sprints.size,
                "testCases" to state.testCases.size,
                "tasks" to state.tasks.size,
                "timesheets" to state.timesheets.size,
                "invoices" to state.invoices.size,
                "payments" to state.payments.size,
                "expenses" to state.expenses.size,
                "vendors" to state.vendors.size,
                "renewals" to state.renewals.size,
                "knowledgeArticles" to state.knowledgeArticles.size,
                "servers" to state.servers.size,
                "serverBackups" to state.serverBackups.size,
                "monitors" to state.monitors.size,
                "maintenanceWindows" to state.maintenanceWindows.size,
                "deployments" to state.deployments.size,
                "portfolioItems" to state.portfolioItems.size
            ),
            "clients" to state.clients.map { c ->
                linkedMapOf(
                    "id" to c.id,
                    "companyName" to c.companyName,
                    "contactPerson" to c.contactPerson,
                    "email" to c.email,
                    "mobile" to c.mobile,
                    "gstin" to c.gstin,
                    "status" to c.status
                )
            },
            "projects" to state.projects.map { p ->
                linkedMapOf(
                    "id" to p.id,
                    "clientId" to p.clientId,
                    "name" to p.name,
                    "status" to p.status,
                    "contractValuePaise" to p.contractValuePaise,
                    "techStack" to p.techStack
                )
            },
            "invoices" to state.invoices.map { i ->
                linkedMapOf(
                    "id" to i.id,
                    "invoiceNumber" to i.invoiceNumber,
                    "clientId" to i.clientId,
                    "subtotalPaise" to i.subtotalPaise,
                    "cgstPaise" to i.cgstPaise,
                    "sgstPaise" to i.sgstPaise,
                    "igstPaise" to i.igstPaise,
                    "totalPaise" to i.totalPaise,
                    "paidPaise" to i.paidPaise,
                    "status" to i.status,
                    "issueDate" to i.issueDate,
                    "dueDate" to i.dueDate
                )
            },
            "expenses" to state.expenses.map { e ->
                linkedMapOf(
                    "id" to e.id,
                    "category" to e.category,
                    "vendor" to e.vendor,
                    "amountPaise" to e.amountPaise,
                    "taxPaise" to e.taxPaise,
                    "expenseDate" to e.expenseDate,
                    "isRecurring" to e.isRecurring
                )
            },
            "vendors" to state.vendors.map { v ->
                linkedMapOf(
                    "id" to v.id,
                    "name" to v.name,
                    "serviceProvided" to v.serviceProvided,
                    "contactInfo" to v.contactInfo,
                    "totalBilledPaise" to v.totalBilledPaise,
                    "totalPaidPaise" to v.totalPaidPaise,
                    "notes" to v.notes
                )
            },
            "renewals" to state.renewals.map { r ->
                linkedMapOf(
                    "id" to r.id,
                    "itemName" to r.itemName,
                    "category" to r.category,
                    "provider" to r.provider,
                    "amountPaise" to r.amountPaise,
                    "renewalDate" to r.renewalDate,
                    "billingCycle" to r.billingCycle,
                    "status" to r.status
                )
            },
            "knowledgeArticles" to state.knowledgeArticles.map { k ->
                linkedMapOf(
                    "id" to k.id,
                    "title" to k.title,
                    "category" to k.category,
                    "articleType" to k.articleType,
                    "content" to k.content,
                    "tags" to k.tags,
                    "errorSignature" to k.errorSignature
                )
            }
        )
        if (company != null) {
            payload["company"] = linkedMapOf(
                "id" to company.id,
                "name" to company.name,
                "brandName" to company.brandName,
                "gstin" to company.gstin,
                "city" to company.city,
                "state" to company.state,
                "country" to company.country,
                "currency" to company.currency,
                "financialYear" to company.financialYear,
                "invoicePrefix" to company.invoicePrefix,
                "upiId" to company.upiId
            )
        }
        val adapter = moshi.adapter<Map<String, Any>>(Map::class.java).indent("  ")
        return adapter.toJson(payload)
    }

    fun buildProposalSowMarkdown(
        quotation: QuotationEntity,
        clientName: String,
        companyName: String,
        currency: String = "INR"
    ): String {
        val kickoffPaise = (quotation.totalPaise * 40L) / 100L
        val uatPaise = (quotation.totalPaise * 40L) / 100L
        val handoverPaise = quotation.totalPaise - kickoffPaise - uatPaise

        return buildString {
            appendLine("# Software Proposal & Statement of Work (Template)")
            appendLine("> **Template Notice:** This customizable SOW template is for commercial scoping and does not constitute legal advice.")
            appendLine()
            appendLine("- **Reference:** ${quotation.quoteNumber}")
            appendLine("- **Prepared By:** $companyName")
            appendLine("- **Prepared For:** $clientName")
            appendLine("- **Project Title:** ${quotation.title}")
            appendLine("- **Valid Until:** ${quotation.validUntil}")
            appendLine()
            appendLine("## 1. Scope & Deliverables")
            appendLine(quotation.scopeSummary.ifBlank { "Custom software design, development, QA verification, and deployment as discussed." })
            appendLine()
            appendLine("## 2. Commercial Schedule")
            appendLine("- Base Subtotal: ${formatInrFromPaise(quotation.subtotalPaise, currency)}")
            if (quotation.discountPaise > 0L) {
                appendLine("- Commercial Discount: -${formatInrFromPaise(quotation.discountPaise, currency)}")
            }
            appendLine("- GST (${quotation.gstRatePercent}%): ${formatInrFromPaise(quotation.gstAmountPaise, currency)}")
            appendLine("- **Total Contract Value:** ${formatInrFromPaise(quotation.totalPaise, currency)}")
            appendLine()
            appendLine("## 3. Proposed Payment Milestones")
            appendLine("1. **40% Project Kickoff & Architecture Sign-off:** ${formatInrFromPaise(kickoffPaise, currency)}")
            appendLine("2. **40% Staging Delivery & User Acceptance Testing (UAT):** ${formatInrFromPaise(uatPaise, currency)}")
            appendLine("3. **20% Production Deployment & Source Handover:** ${formatInrFromPaise(handoverPaise, currency)}")
            appendLine()
            appendLine("## 4. Change Request & Exclusions Policy")
            appendLine("- Any feature requests outside the agreed scope will be documented via a written Change Request (CR) with effort & cost impact before implementation.")
            appendLine("- Third-party cloud hosting, domains, SMS/email gateway charges, and Play Store/App Store developer fees are billed directly to the client unless specified in an AMC.")
        }
    }

    /**
     * Enforces explicit client public-approval gate before exporting a portfolio case study.
     * Returns null when clientApprovedForPublic is false.
     */
    fun buildPortfolioCaseStudyMarkdown(
        item: PortfolioCaseStudyEntity,
        companyName: String
    ): String? {
        if (!item.clientApprovedForPublic) return null
        return buildString {
            appendLine("# Case Study: ${item.projectName}")
            appendLine("**Delivered By:** $companyName | **Industry:** ${item.clientIndustry}")
            if (item.techStack.isNotBlank()) {
                appendLine("**Technology Stack:** ${item.techStack}")
            }
            appendLine()
            if (item.summary.isNotBlank()) {
                appendLine("## Solution Overview")
                appendLine(item.summary)
                appendLine()
            }
            if (item.outcomeMetrics.isNotBlank()) {
                appendLine("## Verified Outcomes")
                appendLine(item.outcomeMetrics)
                appendLine()
            }
            appendLine("_Client-approved public portfolio summary._")
        }
    }

    private fun paiseToDecimal(paise: Long): String {
        val sign = if (paise < 0) "-" else ""
        val abs = kotlin.math.abs(paise)
        return "$sign${abs / 100}.${String.format(Locale.US, "%02d", abs % 100)}"
    }
}
