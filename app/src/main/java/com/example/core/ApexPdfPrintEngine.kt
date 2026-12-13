package com.example.core

import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.data.local.BugEntity
import com.example.data.local.ClientEntity
import com.example.data.local.CompanyEntity
import com.example.data.local.ContractEntity
import com.example.data.local.IncidentEntity
import com.example.data.local.InvoiceEntity
import com.example.data.local.MilestoneEntity
import com.example.data.local.MonitorEntity
import com.example.data.local.PaymentEntity
import com.example.data.local.PortfolioCaseStudyEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.QuotationEntity
import com.example.data.local.SprintEntity
import com.example.data.local.TaskEntity
import com.example.data.repository.formatInrFromPaise
import com.example.viewmodel.ApexStudioUiState
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object ApexPdfPrintEngine {

    fun escapeHtml(raw: String): String {
        return raw
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")
    }

    /**
     * Generates a standards-compliant UPI deep link for unpaid INR invoices.
     * Returns null if UPI ID is blank or amount due <= 0.
     */
    fun buildUpiPaymentUri(
        upiId: String,
        payeeName: String,
        amountPaise: Long,
        invoiceNumber: String,
        currency: String = "INR"
    ): String? {
        val cleanUpi = upiId.trim()
        if (cleanUpi.isEmpty() || amountPaise <= 0L) return null
        val amountStr = String.format(Locale.US, "%.2f", amountPaise / 100.0)
        val pn = URLEncoder.encode(payeeName.ifBlank { "Apex Studio" }, "UTF-8")
        val tn = URLEncoder.encode("Invoice $invoiceNumber", "UTF-8")
        val pa = URLEncoder.encode(cleanUpi, "UTF-8")
        val cu = URLEncoder.encode(currency.uppercase(Locale.US), "UTF-8")
        return "upi://pay?pa=$pa&pn=$pn&am=$amountStr&cu=$cu&tn=$tn"
    }

    fun buildGstInvoiceHtml(
        invoice: InvoiceEntity,
        company: CompanyEntity?,
        client: ClientEntity?,
        currency: String = company?.currency ?: "INR"
    ): String {
        val duePaise = (invoice.totalPaise - invoice.paidPaise).coerceAtLeast(0L)
        val sellerName = escapeHtml(company?.name ?: "Apex Business Studio")
        val sellerCityState = escapeHtml(listOfNotNull(company?.city?.takeIf { it.isNotBlank() }, company?.state?.takeIf { it.isNotBlank() }).joinToString(", "))
        val sellerGstin = escapeHtml(company?.gstin.orEmpty())
        val sellerUpi = escapeHtml(company?.upiId.orEmpty())

        val clientName = escapeHtml(client?.companyName ?: "Client")
        val clientContact = escapeHtml(client?.contactPerson.orEmpty())
        val clientGstin = escapeHtml(client?.gstin.orEmpty())
        val clientEmail = escapeHtml(client?.email.orEmpty())

        val taxRowsHtml = when {
            invoice.gstRatePercent <= 0 || invoice.gstType.equals("Exempt", ignoreCase = true) -> {
                """<tr><td colspan="2">Tax (Exempt / Non-GST)</td><td class="num">${escapeHtml(formatInrFromPaise(0L, currency))}</td></tr>"""
            }
            invoice.gstType.equals("IGST", ignoreCase = true) -> {
                """<tr><td colspan="2">IGST (${invoice.gstRatePercent}%)</td><td class="num">${escapeHtml(formatInrFromPaise(invoice.igstPaise, currency))}</td></tr>"""
            }
            else -> {
                val half = invoice.gstRatePercent / 2.0
                val halfLabel = if (half % 1.0 == 0.0) "${half.toInt()}%" else "$half%"
                """
                <tr><td colspan="2">CGST ($halfLabel)</td><td class="num">${escapeHtml(formatInrFromPaise(invoice.cgstPaise, currency))}</td></tr>
                <tr><td colspan="2">SGST ($halfLabel)</td><td class="num">${escapeHtml(formatInrFromPaise(invoice.sgstPaise, currency))}</td></tr>
                """.trimIndent()
            }
        }

        val notesHtml = if (invoice.notes.isNotBlank()) {
            """<div class="notes"><strong>Line Item / Notes:</strong><br/>${escapeHtml(invoice.notes).replace("\n", "<br/>")}</div>"""
        } else ""

        val upiHtml = if (sellerUpi.isNotBlank()) {
            """<div class="upi"><strong>UPI Payment ID:</strong> $sellerUpi</div>"""
        } else ""

        return wrapA4Document(
            title = escapeHtml(invoice.invoiceNumber),
            body = """
              <div class="header">
                <div>
                  <div class="brand">$sellerName</div>
                  <div class="meta">$sellerCityState</div>
                  ${if (sellerGstin.isNotBlank()) """<div class="meta">GSTIN: $sellerGstin</div>""" else ""}
                </div>
                <div>
                  <div class="doc-title">${escapeHtml(invoice.invoiceType.uppercase(Locale.US))}</div>
                  <div class="meta">Invoice #: <strong>${escapeHtml(invoice.invoiceNumber)}</strong></div>
                  <div class="meta">Issue Date: ${escapeHtml(invoice.issueDate)} | Due: ${escapeHtml(invoice.dueDate)}</div>
                  <div class="meta">Status: ${escapeHtml(invoice.status)}</div>
                </div>
              </div>

              <div class="grid">
                <div class="box">
                  <h4>Bill To</h4>
                  <div><strong>$clientName</strong></div>
                  ${if (clientContact.isNotBlank()) """<div class="meta">Attn: $clientContact</div>""" else ""}
                  ${if (clientEmail.isNotBlank()) """<div class="meta">$clientEmail</div>""" else ""}
                  ${if (clientGstin.isNotBlank()) """<div class="meta">Client GSTIN: $clientGstin</div>""" else ""}
                </div>
                <div class="box">
                  <h4>Tax &amp; Classification</h4>
                  <div class="meta">SAC Code: 998314 (IT Design &amp; Development)</div>
                  <div class="meta">Tax Mode: ${escapeHtml(invoice.gstType)} (${invoice.gstRatePercent}%)</div>
                  <div class="meta">Currency: ${escapeHtml(currency)}</div>
                </div>
              </div>

              <table>
                <thead>
                  <tr>
                    <th>Description</th>
                    <th>SAC</th>
                    <th class="num">Amount</th>
                  </tr>
                </thead>
                <tbody>
                  <tr>
                    <td>${escapeHtml(invoice.notes.ifBlank { "Software Engineering & Consulting Services" })}</td>
                    <td>998314</td>
                    <td class="num">${escapeHtml(formatInrFromPaise(invoice.subtotalPaise, currency))}</td>
                  </tr>
                  $taxRowsHtml
                  <tr class="total-row">
                    <td colspan="2">Grand Total</td>
                    <td class="num">${escapeHtml(formatInrFromPaise(invoice.totalPaise, currency))}</td>
                  </tr>
                  <tr>
                    <td colspan="2">Amount Paid</td>
                    <td class="num">${escapeHtml(formatInrFromPaise(invoice.paidPaise, currency))}</td>
                  </tr>
                  <tr class="due-row">
                    <td colspan="2">Balance Due</td>
                    <td class="num">${escapeHtml(formatInrFromPaise(duePaise, currency))}</td>
                  </tr>
                </tbody>
              </table>

              $notesHtml
              $upiHtml

              <div class="footer">
                Generated by $sellerName via Apex Business Studio • Computer-generated invoice
              </div>
            """.trimIndent()
        )
    }

    fun buildClientStatementHtml(
        company: CompanyEntity?,
        client: ClientEntity,
        invoices: List<InvoiceEntity>,
        payments: List<PaymentEntity>,
        currency: String = company?.currency ?: "INR"
    ): String {
        val activeInvoices = invoices.filter { it.status != "Cancelled" }
        val totalBilledPaise = activeInvoices.sumOf { it.totalPaise }
        val totalPaidPaise = activeInvoices.sumOf { it.paidPaise }
        val closingBalancePaise = (totalBilledPaise - totalPaidPaise).coerceAtLeast(0L)
        val generatedDate = SimpleDateFormat("dd-MM-yyyy", Locale.US).format(Date())

        val invoiceRows = if (activeInvoices.isEmpty()) {
            """<tr><td colspan="5">No active invoices recorded for this client.</td></tr>"""
        } else {
            activeInvoices.joinToString("\n") { inv ->
                val due = (inv.totalPaise - inv.paidPaise).coerceAtLeast(0L)
                """
                <tr>
                  <td>${escapeHtml(inv.invoiceNumber)}</td>
                  <td>${escapeHtml(inv.issueDate)}</td>
                  <td>${escapeHtml(inv.dueDate)}</td>
                  <td>${escapeHtml(inv.status)}</td>
                  <td class="num">${escapeHtml(formatInrFromPaise(due, currency))}</td>
                </tr>
                """.trimIndent()
            }
        }

        val paymentRows = if (payments.isEmpty()) {
            """<tr><td colspan="4">No payments logged yet.</td></tr>"""
        } else {
            payments.joinToString("\n") { pay ->
                """
                <tr>
                  <td>${escapeHtml(pay.paymentDate)}</td>
                  <td>${escapeHtml(pay.method)}</td>
                  <td>${escapeHtml(pay.referenceNumber.ifBlank { "—" })}</td>
                  <td class="num">${escapeHtml(formatInrFromPaise(pay.amountPaise, currency))}</td>
                </tr>
                """.trimIndent()
            }
        }

        val sellerName = escapeHtml(company?.name ?: "Apex Business Studio")
        return wrapA4Document(
            title = "Statement - ${escapeHtml(client.companyName)}",
            body = """
              <div class="header">
                <div>
                  <div class="brand">$sellerName</div>
                  ${if (!company?.gstin.isNullOrBlank()) """<div class="meta">GSTIN: ${escapeHtml(company.gstin)}</div>""" else ""}
                </div>
                <div>
                  <div class="doc-title">CLIENT ACCOUNT STATEMENT</div>
                  <div class="meta">Statement Date: $generatedDate</div>
                  <div class="meta">Currency: ${escapeHtml(currency)}</div>
                </div>
              </div>

              <div class="grid">
                <div class="box">
                  <h4>Account Holder</h4>
                  <div><strong>${escapeHtml(client.companyName)}</strong></div>
                  <div class="meta">Contact: ${escapeHtml(client.contactPerson)}</div>
                  ${if (client.email.isNotBlank()) """<div class="meta">${escapeHtml(client.email)}</div>""" else ""}
                  ${if (client.gstin.isNotBlank()) """<div class="meta">GSTIN: ${escapeHtml(client.gstin)}</div>""" else ""}
                </div>
                <div class="box">
                  <h4>Account Summary</h4>
                  <div class="meta">Total Billed: <strong>${escapeHtml(formatInrFromPaise(totalBilledPaise, currency))}</strong></div>
                  <div class="meta">Total Paid: <strong>${escapeHtml(formatInrFromPaise(totalPaidPaise, currency))}</strong></div>
                  <div class="meta">Closing Balance Due: <strong>${escapeHtml(formatInrFromPaise(closingBalancePaise, currency))}</strong></div>
                </div>
              </div>

              <h3>Invoices</h3>
              <table>
                <thead>
                  <tr><th>Invoice #</th><th>Issue Date</th><th>Due Date</th><th>Status</th><th class="num">Balance Due</th></tr>
                </thead>
                <tbody>$invoiceRows</tbody>
              </table>

              <h3>Payments Received</h3>
              <table>
                <thead>
                  <tr><th>Date</th><th>Method</th><th>Reference</th><th class="num">Amount</th></tr>
                </thead>
                <tbody>$paymentRows</tbody>
              </table>

              <div class="footer">
                Generated by $sellerName via Apex Business Studio • Authoritative offline ledger statement
              </div>
            """.trimIndent()
        )
    }

    fun buildQuotationHtml(
        quotation: QuotationEntity,
        company: CompanyEntity?,
        client: ClientEntity?,
        currency: String = company?.currency ?: "INR"
    ): String {
        val kickoffPaise = (quotation.totalPaise * 40L) / 100L
        val uatPaise = (quotation.totalPaise * 40L) / 100L
        val handoverPaise = quotation.totalPaise - kickoffPaise - uatPaise
        val sellerName = escapeHtml(company?.name ?: "Apex Business Studio")
        val clientName = escapeHtml(client?.companyName ?: "Prospective Client")

        return wrapA4Document(
            title = escapeHtml(quotation.quoteNumber),
            body = """
              <div class="header">
                <div>
                  <div class="brand">$sellerName</div>
                  ${if (!company?.gstin.isNullOrBlank()) """<div class="meta">GSTIN: ${escapeHtml(company.gstin)}</div>""" else ""}
                </div>
                <div>
                  <div class="doc-title">COMMERCIAL QUOTATION</div>
                  <div class="meta">Quote #: <strong>${escapeHtml(quotation.quoteNumber)}</strong></div>
                  <div class="meta">Valid Until: ${escapeHtml(quotation.validUntil)}</div>
                  <div class="meta">Status: ${escapeHtml(quotation.status)}</div>
                </div>
              </div>

              <div class="grid">
                <div class="box">
                  <h4>Prepared For</h4>
                  <div><strong>$clientName</strong></div>
                  ${if (!client?.contactPerson.isNullOrBlank()) """<div class="meta">Attn: ${escapeHtml(client.contactPerson)}</div>""" else ""}
                </div>
                <div class="box">
                  <h4>Proposal Title</h4>
                  <div><strong>${escapeHtml(quotation.title)}</strong></div>
                  <div class="meta">Currency: ${escapeHtml(currency)}</div>
                </div>
              </div>

              <div class="notes">
                <strong>Scope &amp; Deliverables:</strong><br/>
                ${escapeHtml(quotation.scopeSummary.ifBlank { "Custom software architecture, development, QA testing, and deployment." }).replace("\n", "<br/>")}
              </div>

              <table>
                <thead>
                  <tr><th>Commercial Component</th><th class="num">Amount</th></tr>
                </thead>
                <tbody>
                  <tr><td>Base Engineering Subtotal</td><td class="num">${escapeHtml(formatInrFromPaise(quotation.subtotalPaise, currency))}</td></tr>
                  ${if (quotation.discountPaise > 0L) """<tr><td>Commercial Discount</td><td class="num">-${escapeHtml(formatInrFromPaise(quotation.discountPaise, currency))}</td></tr>""" else ""}
                  <tr><td>GST (${quotation.gstRatePercent}%)</td><td class="num">${escapeHtml(formatInrFromPaise(quotation.gstAmountPaise, currency))}</td></tr>
                  <tr class="total-row"><td>Total Contract Value</td><td class="num">${escapeHtml(formatInrFromPaise(quotation.totalPaise, currency))}</td></tr>
                </tbody>
              </table>

              <h3>Proposed Payment Milestones</h3>
              <table>
                <thead>
                  <tr><th>Milestone</th><th>Share</th><th class="num">Amount</th></tr>
                </thead>
                <tbody>
                  <tr><td>Project Kickoff &amp; Architecture Sign-off</td><td>40%</td><td class="num">${escapeHtml(formatInrFromPaise(kickoffPaise, currency))}</td></tr>
                  <tr><td>Staging Delivery &amp; UAT Sign-off</td><td>40%</td><td class="num">${escapeHtml(formatInrFromPaise(uatPaise, currency))}</td></tr>
                  <tr><td>Production Deployment &amp; Handover</td><td>20%</td><td class="num">${escapeHtml(formatInrFromPaise(handoverPaise, currency))}</td></tr>
                </tbody>
              </table>

              <div class="footer">
                Commercial proposal template generated by $sellerName via Apex Business Studio (not legal advice)
              </div>
            """.trimIndent()
        )
    }

    fun buildExecutiveReportHtml(state: ApexStudioUiState): String {
        val company = state.activeCompany
        val currency = company?.currency ?: "INR"
        val m = state.metrics
        val gst = ApexExportEngine.calculateGstSummary(state.invoices, state.expenses)
        val generatedAt = SimpleDateFormat("dd-MM-yyyy HH:mm", Locale.US).format(Date())
        val sellerName = escapeHtml(company?.name ?: "Apex Business Studio")

        return wrapA4Document(
            title = "Executive Report - $sellerName",
            body = """
              <div class="header">
                <div>
                  <div class="brand">$sellerName</div>
                  <div class="meta">FY ${escapeHtml(company?.financialYear ?: "2026-27")} • Currency: ${escapeHtml(currency)}</div>
                  ${if (!company?.gstin.isNullOrBlank()) """<div class="meta">GSTIN: ${escapeHtml(company.gstin)}</div>""" else ""}
                </div>
                <div>
                  <div class="doc-title">EXECUTIVE BUSINESS REPORT</div>
                  <div class="meta">Generated: $generatedAt</div>
                </div>
              </div>

              <h3>1. Financial Statement (Cash vs Accrual)</h3>
              <table>
                <thead><tr><th>Metric</th><th class="num">Value</th></tr></thead>
                <tbody>
                  <tr><td>Total Invoiced (Accrual)</td><td class="num">${escapeHtml(formatInrFromPaise(m.totalInvoicedPaise, currency))}</td></tr>
                  <tr><td>Cash Collected (Payments)</td><td class="num">${escapeHtml(formatInrFromPaise(m.cashReceivedPaise, currency))}</td></tr>
                  <tr><td>Outstanding Receivables</td><td class="num">${escapeHtml(formatInrFromPaise(m.outstandingReceivablesPaise, currency))}</td></tr>
                  <tr><td>Total Business Expenses</td><td class="num">${escapeHtml(formatInrFromPaise(m.totalExpensesPaise, currency))}</td></tr>
                  <tr><td>Vendor Payables Due</td><td class="num">${escapeHtml(formatInrFromPaise(m.vendorPayablesPaise, currency))}</td></tr>
                  <tr class="total-row"><td>Net Cash Surplus</td><td class="num">${escapeHtml(formatInrFromPaise(m.cashSurplusPaise, currency))}</td></tr>
                </tbody>
              </table>

              <h3>2. Indian GST Tax Summary</h3>
              <table>
                <thead><tr><th>Component</th><th class="num">Amount</th></tr></thead>
                <tbody>
                  <tr><td>Taxable Turnover</td><td class="num">${escapeHtml(formatInrFromPaise(gst.totalTaxablePaise, currency))}</td></tr>
                  <tr><td>Output CGST + SGST</td><td class="num">${escapeHtml(formatInrFromPaise(gst.totalCgstPaise + gst.totalSgstPaise, currency))}</td></tr>
                  <tr><td>Output IGST</td><td class="num">${escapeHtml(formatInrFromPaise(gst.totalIgstPaise, currency))}</td></tr>
                  <tr><td>Input Tax Credit Logged</td><td class="num">${escapeHtml(formatInrFromPaise(gst.totalInputTaxCreditPaise, currency))}</td></tr>
                  <tr class="due-row"><td>Estimated Net GST Payable</td><td class="num">${escapeHtml(formatInrFromPaise(gst.netGstPayableEstimatePaise, currency))}</td></tr>
                </tbody>
              </table>

              <h3>3. Delivery, CRM &amp; Infrastructure Health</h3>
              <table>
                <thead><tr><th>Area</th><th class="num">Live Snapshot</th></tr></thead>
                <tbody>
                  <tr><td>Clients &amp; Open Leads</td><td class="num">${m.totalClients} clients (${m.activeClients} active) • ${m.openLeads} open leads</td></tr>
                  <tr><td>Weighted Sales Pipeline</td><td class="num">${escapeHtml(formatInrFromPaise(m.weightedPipelinePaise, currency))}</td></tr>
                  <tr><td>Active / Completed Projects</td><td class="num">${m.activeProjects} active • ${m.completedProjects} completed • ${m.openBugs} open bugs</td></tr>
                  <tr><td>Monitors &amp; Incidents</td><td class="num">${m.monitorsUpCount}/${m.monitorsCount} UP • ${m.openIncidentsCount} open incidents</td></tr>
                  <tr><td>Support Desk &amp; Renewals</td><td class="num">${m.openTicketsCount} open tickets • ${m.upcomingRenewalsCount} renewals</td></tr>
                </tbody>
              </table>

              <div class="footer">
                Authoritative offline Room snapshot • Generated by Apex Business Studio
              </div>
            """.trimIndent()
        )
    }

    private fun wrapA4Document(title: String, body: String): String {
        return """
        <!DOCTYPE html>
        <html lang="en">
        <head>
          <meta charset="UTF-8" />
          <title>$title</title>
          <style>
            body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif; color: #0F172A; margin: 28px; font-size: 13px; }
            .header { display: flex; justify-content: space-between; border-bottom: 2px solid #0284C7; padding-bottom: 14px; margin-bottom: 18px; }
            .brand { font-size: 20px; font-weight: 700; color: #0F172A; }
            .doc-title { font-size: 17px; font-weight: 700; color: #0284C7; text-align: right; }
            .meta { color: #475569; font-size: 12px; margin-top: 4px; }
            .grid { display: flex; justify-content: space-between; margin-bottom: 18px; gap: 24px; }
            .box { flex: 1; background: #F8FAFC; border: 1px solid #E2E8F0; border-radius: 6px; padding: 12px; }
            .box h4 { margin: 0 0 6px 0; font-size: 11px; text-transform: uppercase; letter-spacing: 0.05em; color: #64748B; }
            h3 { margin: 18px 0 8px 0; font-size: 14px; color: #0F172A; }
            table { width: 100%; border-collapse: collapse; margin-top: 6px; }
            th { background: #0F172A; color: #FFFFFF; text-align: left; padding: 9px 10px; font-size: 12px; }
            td { padding: 9px 10px; border-bottom: 1px solid #E2E8F0; }
            .num { text-align: right; font-family: monospace; }
            .total-row td { font-weight: 700; font-size: 14px; background: #F1F5F9; border-top: 2px solid #0F172A; }
            .due-row td { font-weight: 700; color: #B45309; }
            .notes, .upi { margin-top: 14px; padding: 10px; background: #F8FAFC; border-left: 3px solid #0284C7; }
            .footer { margin-top: 28px; font-size: 11px; color: #64748B; text-align: center; border-top: 1px solid #E2E8F0; padding-top: 10px; }
          </style>
        </head>
        <body>
          $body
        </body>
        </html>
        """.trimIndent()
    }

    /**
     * Launches Android's zero-permission native Print / Save-as-PDF workflow using a transient WebView.
     */
    fun printGstInvoice(
        context: Context,
        invoice: InvoiceEntity,
        company: CompanyEntity?,
        client: ClientEntity?
    ) {
        val html = buildGstInvoiceHtml(invoice, company, client)
        val safeJobName = "Invoice_${invoice.invoiceNumber.replace('/', '_')}"
        launchHtmlPrint(context, safeJobName, html)
    }

    fun printClientStatement(
        context: Context,
        company: CompanyEntity?,
        client: ClientEntity,
        invoices: List<InvoiceEntity>,
        payments: List<PaymentEntity>
    ) {
        val html = buildClientStatementHtml(company, client, invoices, payments)
        val safeJobName = "Statement_${client.companyName.replace(Regex("[^A-Za-z0-9_-]"), "_")}"
        launchHtmlPrint(context, safeJobName, html)
    }

    fun printQuotation(
        context: Context,
        quotation: QuotationEntity,
        company: CompanyEntity?,
        client: ClientEntity?
    ) {
        val html = buildQuotationHtml(quotation, company, client)
        val safeJobName = "Quotation_${quotation.quoteNumber.replace('/', '_')}"
        launchHtmlPrint(context, safeJobName, html)
    }

    fun buildProjectStatusReportHtml(
        project: ProjectEntity,
        company: CompanyEntity?,
        client: ClientEntity?,
        tasks: List<TaskEntity>,
        milestones: List<MilestoneEntity>,
        bugs: List<BugEntity>,
        sprints: List<SprintEntity>,
        qaSummary: QaSuiteSummary,
        profitability: ProjectProfitability
    ): String {
        val currency = company?.currency ?: "INR"
        val sellerName = escapeHtml(company?.name ?: "Apex Business Studio")
        val clientName = escapeHtml(client?.companyName ?: "Client")
        val doneTasks = tasks.count { it.kanbanColumn == "Done" }
        val progressPct = if (tasks.isEmpty()) 0 else ((doneTasks * 100) / tasks.size)
        val openBugs = bugs.count { it.status !in listOf("Closed", "Duplicate") }
        val velocity = BusinessCalculations.calculateSprintVelocity(
            sprints.map { Triple(it.status, it.storyPointsPlanned, it.storyPointsCompleted) }
        )
        val generatedAt = SimpleDateFormat("dd-MM-yyyy HH:mm", Locale.US).format(Date())

        val milestoneRows = if (milestones.isEmpty()) {
            """<tr><td colspan="4">No milestones defined yet.</td></tr>"""
        } else {
            milestones.joinToString("\n") { ms ->
                val statusLabel = when {
                    ms.billedInvoiceId != null -> "Completed &amp; Billed"
                    ms.isCompleted -> "Completed"
                    else -> "In Progress"
                }
                """
                <tr>
                  <td>${escapeHtml(ms.title)}</td>
                  <td>${escapeHtml(ms.targetDate)}</td>
                  <td>$statusLabel</td>
                  <td class="num">${escapeHtml(formatInrFromPaise(ms.amountPaise, currency))}</td>
                </tr>
                """.trimIndent()
            }
        }

        return wrapA4Document(
            title = "Project Status - ${escapeHtml(project.name)}",
            body = """
              <div class="header">
                <div>
                  <div class="brand">$sellerName</div>
                  <div class="meta">Project Status &amp; Delivery Handover Report</div>
                </div>
                <div>
                  <div class="doc-title">${escapeHtml(project.status.uppercase(Locale.US))}</div>
                  <div class="meta">Generated: $generatedAt</div>
                </div>
              </div>

              <div class="grid">
                <div class="box">
                  <h4>Project Profile</h4>
                  <div><strong>${escapeHtml(project.name)}</strong></div>
                  <div class="meta">Client: $clientName</div>
                  <div class="meta">Type: ${escapeHtml(project.projectType)}</div>
                  ${if (project.techStack.isNotBlank()) """<div class="meta">Stack: ${escapeHtml(project.techStack)}</div>""" else ""}
                </div>
                <div class="box">
                  <h4>Delivery Health</h4>
                  <div class="meta">Task Completion: <strong>$progressPct% ($doneTasks / ${tasks.size})</strong></div>
                  <div class="meta">QA Pass Rate: <strong>${qaSummary.passRatePercent}% (${qaSummary.passedCount}/${qaSummary.totalCases})</strong></div>
                  <div class="meta">Sprint Velocity: <strong>${"%.1f".format(Locale.US, velocity.averageVelocityPoints)} pts/sprint</strong></div>
                  <div class="meta">Open Bugs: <strong>$openBugs</strong></div>
                </div>
              </div>

              <h3>Milestones &amp; Billing Schedule</h3>
              <table>
                <thead>
                  <tr><th>Milestone</th><th>Target Date</th><th>Status</th><th class="num">Amount</th></tr>
                </thead>
                <tbody>$milestoneRows</tbody>
              </table>

              <h3>Commercial Scope Summary</h3>
              <table>
                <thead><tr><th>Metric</th><th class="num">Value</th></tr></thead>
                <tbody>
                  <tr><td>Approved Contract Scope (incl. CRs)</td><td class="num">${escapeHtml(formatInrFromPaise(profitability.totalApprovedScopePaise, currency))}</td></tr>
                  <tr><td>Total Invoiced</td><td class="num">${escapeHtml(formatInrFromPaise(profitability.invoicedPaise, currency))}</td></tr>
                  <tr><td>Cash Collected</td><td class="num">${escapeHtml(formatInrFromPaise(profitability.cashCollectedPaise, currency))}</td></tr>
                  <tr><td>Logged Effort</td><td class="num">${"%.1f".format(Locale.US, profitability.totalLoggedHours)} hrs</td></tr>
                </tbody>
              </table>

              <div class="footer">
                Generated by $sellerName via Apex Business Studio • Live delivery ledger snapshot
              </div>
            """.trimIndent()
        )
    }

    fun printProjectStatusReport(
        context: Context,
        project: ProjectEntity,
        company: CompanyEntity?,
        client: ClientEntity?,
        tasks: List<TaskEntity>,
        milestones: List<MilestoneEntity>,
        bugs: List<BugEntity>,
        sprints: List<SprintEntity>,
        qaSummary: QaSuiteSummary,
        profitability: ProjectProfitability
    ) {
        val html = buildProjectStatusReportHtml(
            project, company, client, tasks, milestones, bugs, sprints, qaSummary, profitability
        )
        val safeJob = "Project_${project.name.replace(Regex("[^A-Za-z0-9_-]"), "_")}"
        launchHtmlPrint(context, safeJob, html)
    }

    fun buildPaymentReceiptHtml(
        payment: PaymentEntity,
        invoice: InvoiceEntity?,
        company: CompanyEntity?,
        client: ClientEntity?
    ): String {
        val currency = company?.currency ?: "INR"
        val sellerName = escapeHtml(company?.name ?: "Apex Business Studio")
        val sellerGstin = escapeHtml(company?.gstin.orEmpty())
        val clientName = escapeHtml(client?.companyName ?: "Client")
        val invNumber = escapeHtml(invoice?.invoiceNumber ?: "Invoice")
        val remainingDue = invoice?.let { (it.totalPaise - it.paidPaise).coerceAtLeast(0L) } ?: 0L
        val receiptNo = "RCPT-${payment.id.take(8).uppercase(Locale.US)}"

        return wrapA4Document(
            title = "Payment Receipt $receiptNo",
            body = """
              <div class="header">
                <div>
                  <div class="brand">$sellerName</div>
                  ${if (sellerGstin.isNotBlank()) """<div class="meta">GSTIN: $sellerGstin</div>""" else ""}
                  <div class="meta">Official Payment Acknowledgment</div>
                </div>
                <div>
                  <div class="doc-title">PAYMENT RECEIPT</div>
                  <div class="meta">Receipt #: <strong>$receiptNo</strong></div>
                  <div class="meta">Date: ${escapeHtml(payment.paymentDate)}</div>
                </div>
              </div>

              <div class="grid">
                <div class="box">
                  <h4>Received From</h4>
                  <div><strong>$clientName</strong></div>
                  ${if (!client?.contactPerson.isNullOrBlank()) """<div class="meta">Attn: ${escapeHtml(client.contactPerson)}</div>""" else ""}
                  ${if (!client?.gstin.isNullOrBlank()) """<div class="meta">GSTIN: ${escapeHtml(client.gstin)}</div>""" else ""}
                </div>
                <div class="box">
                  <h4>Settlement Details</h4>
                  <div class="meta">Payment Mode: <strong>${escapeHtml(payment.method)}</strong></div>
                  ${if (payment.referenceNumber.isNotBlank()) """<div class="meta">Transaction Ref: <strong>${escapeHtml(payment.referenceNumber)}</strong></div>""" else ""}
                  <div class="meta">Applied Against: <strong>$invNumber</strong></div>
                </div>
              </div>

              <table>
                <thead>
                  <tr><th>Description</th><th class="num">Amount</th></tr>
                </thead>
                <tbody>
                  <tr>
                    <td>Payment received towards Invoice $invNumber (${escapeHtml(payment.method)})</td>
                    <td class="num"><strong>${escapeHtml(formatInrFromPaise(payment.amountPaise, currency))}</strong></td>
                  </tr>
                  ${if (invoice != null) """
                  <tr>
                    <td>Invoice Grand Total</td>
                    <td class="num">${escapeHtml(formatInrFromPaise(invoice.totalPaise, currency))}</td>
                  </tr>
                  <tr>
                    <td>Remaining Balance Due on $invNumber</td>
                    <td class="num">${escapeHtml(formatInrFromPaise(remainingDue, currency))}</td>
                  </tr>
                  """ else ""}
                </tbody>
              </table>

              ${if (payment.notes.isNotBlank()) """<div class="box" style="margin-top:16px;"><h4>Notes</h4><div class="meta">${escapeHtml(payment.notes)}</div></div>""" else ""}

              <div class="footer">
                Thank you for your payment • Issued electronically by $sellerName via Apex Business Studio
              </div>
            """.trimIndent()
        )
    }

    fun printPaymentReceipt(
        context: Context,
        payment: PaymentEntity,
        invoice: InvoiceEntity?,
        company: CompanyEntity?,
        client: ClientEntity?
    ) {
        val html = buildPaymentReceiptHtml(payment, invoice, company, client)
        val safeJob = "Receipt_${payment.id.take(8).uppercase(Locale.US)}"
        launchHtmlPrint(context, safeJob, html)
    }

    fun buildIncidentPostmortemHtml(
        incident: IncidentEntity,
        company: CompanyEntity?,
        client: ClientEntity?,
        project: ProjectEntity?,
        monitor: MonitorEntity?
    ): String {
        val sellerName = escapeHtml(company?.name ?: "Apex Business Studio")
        val fmt = SimpleDateFormat("dd-MM-yyyy HH:mm 'UTC'", Locale.US)
        val detectedStr = fmt.format(Date(incident.detectedAt))
        val resolvedStr = incident.resolvedAt?.let { fmt.format(Date(it)) } ?: "Ongoing / Unresolved"
        val mttrText = incident.resolvedAt?.let { resolved ->
            val mins = ((resolved - incident.detectedAt).coerceAtLeast(0L) / 60_000L)
            if (mins >= 60) "${mins / 60}h ${mins % 60}m" else "${mins}m"
        } ?: "Active"

        return wrapA4Document(
            title = "Incident Postmortem - ${escapeHtml(incident.title)}",
            body = """
              <div class="header">
                <div>
                  <div class="brand">$sellerName</div>
                  <div class="meta">Site Reliability &amp; Incident Postmortem Report</div>
                </div>
                <div>
                  <div class="doc-title">${escapeHtml(incident.status.uppercase(Locale.US))}</div>
                  <div class="meta">Severity: <strong>${escapeHtml(incident.severity)}</strong></div>
                  <div class="meta">Duration / MTTR: <strong>$mttrText</strong></div>
                </div>
              </div>

              <div class="grid">
                <div class="box">
                  <h4>Affected Asset</h4>
                  <div><strong>${escapeHtml(incident.title)}</strong></div>
                  ${if (client != null) """<div class="meta">Client: ${escapeHtml(client.companyName)}</div>""" else ""}
                  ${if (project != null) """<div class="meta">Project: ${escapeHtml(project.name)}</div>""" else ""}
                  ${if (monitor != null) """<div class="meta">Monitor: ${escapeHtml(monitor.displayName)} (${escapeHtml(monitor.url)})</div>""" else ""}
                </div>
                <div class="box">
                  <h4>Timeline</h4>
                  <div class="meta">Detected: <strong>$detectedStr</strong></div>
                  <div class="meta">Resolved: <strong>$resolvedStr</strong></div>
                  <div class="meta">Incident ID: ${escapeHtml(incident.id.take(12))}</div>
                </div>
              </div>

              <h3>Observed Symptoms &amp; Impact</h3>
              <div class="box">${escapeHtml(incident.symptoms.ifBlank { "No symptoms recorded." })}</div>

              <h3 style="margin-top:16px;">Root Cause Analysis</h3>
              <div class="box">${escapeHtml(incident.rootCause.ifBlank { "Root cause pending investigation." })}</div>

              <h3 style="margin-top:16px;">Resolution &amp; Preventive Actions</h3>
              <div class="box">${escapeHtml(incident.resolutionNotes.ifBlank { "Resolution actions in progress." })}</div>

              <div class="footer">
                Generated by $sellerName SRE Ledger via Apex Business Studio • Real timestamp audit trail
              </div>
            """.trimIndent()
        )
    }

    fun printIncidentPostmortem(
        context: Context,
        incident: IncidentEntity,
        company: CompanyEntity?,
        client: ClientEntity?,
        project: ProjectEntity?,
        monitor: MonitorEntity?
    ) {
        val html = buildIncidentPostmortemHtml(incident, company, client, project, monitor)
        val safeJob = "Postmortem_${incident.id.take(8).uppercase(Locale.US)}"
        launchHtmlPrint(context, safeJob, html)
    }

    fun buildContractAgreementHtml(
        contract: ContractEntity,
        company: CompanyEntity?,
        client: ClientEntity?
    ): String {
        val currency = company?.currency ?: "INR"
        val sellerName = escapeHtml(company?.name ?: "Apex Business Studio")
        val sellerAddress = escapeHtml(listOfNotNull(company?.city?.takeIf { it.isNotBlank() }, company?.state?.takeIf { it.isNotBlank() }, company?.country?.takeIf { it.isNotBlank() }).joinToString(", "))
        val sellerGstin = escapeHtml(company?.gstin.orEmpty())
        val clientName = escapeHtml(client?.companyName ?: "Client")
        val clientContact = escapeHtml(client?.contactPerson.orEmpty())
        val clientGstin = escapeHtml(client?.gstin.orEmpty())
        val generatedOn = SimpleDateFormat("dd-MM-yyyy", Locale.US).format(Date())

        val body = """
            <div class="header">
              <div>
                <div class="brand">$sellerName</div>
                <div class="muted">$sellerAddress</div>
                ${if (sellerGstin.isNotBlank()) "<div class=\"muted\">GSTIN: $sellerGstin</div>" else ""}
              </div>
              <div class="right">
                <div class="doc-title">SERVICE CONTRACT / AMC</div>
                <div class="mono"><strong>${escapeHtml(contract.contractNumber)}</strong></div>
                <div class="muted">Status: ${escapeHtml(contract.status)} | Issued: $generatedOn</div>
              </div>
            </div>

            <div class="grid">
              <div class="card">
                <div class="label">Client / Contracting Party</div>
                <div class="val">$clientName</div>
                ${if (clientContact.isNotBlank()) "<div class=\"muted\">Attn: $clientContact</div>" else ""}
                ${if (clientGstin.isNotBlank()) "<div class=\"muted\">GSTIN: $clientGstin</div>" else ""}
              </div>
              <div class="card">
                <div class="label">Agreement Commercials</div>
                <div class="val">${escapeHtml(formatInrFromPaise(contract.contractValuePaise, currency, false))}</div>
                <div class="muted">${escapeHtml(contract.contractType)} • ${escapeHtml(contract.billingFrequency)}</div>
              </div>
            </div>

            <div class="section-title">Contract Term &amp; SLA Schedule</div>
            <table>
              <thead>
                <tr>
                  <th>Effective Start</th>
                  <th>Expiry / End Date</th>
                  <th>Included Support</th>
                  <th>Renewal Policy</th>
                </tr>
              </thead>
              <tbody>
                <tr>
                  <td class="mono">${escapeHtml(contract.startDate)}</td>
                  <td class="mono">${escapeHtml(contract.endDate)}</td>
                  <td class="mono">${contract.includedSupportHours} hrs</td>
                  <td>${escapeHtml(contract.renewalPolicy)}</td>
                </tr>
              </tbody>
            </table>

            ${if (contract.notes.isNotBlank()) """
            <div class="section-title">Scope, Deliverables &amp; Special Terms</div>
            <div class="card">${escapeHtml(contract.notes).replace("\n", "<br/>")}</div>
            """ else ""}

            <div class="grid" style="margin-top:28px;">
              <div class="card">
                <div class="label">Authorized Signatory — Provider</div>
                <div style="height:36px;"></div>
                <div class="muted">$sellerName</div>
              </div>
              <div class="card">
                <div class="label">Authorized Signatory — Client</div>
                <div style="height:36px;"></div>
                <div class="muted">$clientName</div>
              </div>
            </div>
        """.trimIndent()

        return wrapA4Document("Contract ${contract.contractNumber}", body)
    }

    fun printContractAgreement(
        context: Context,
        contract: ContractEntity,
        company: CompanyEntity?,
        client: ClientEntity?
    ) {
        val html = buildContractAgreementHtml(contract, company, client)
        val safeNum = contract.contractNumber.replace(Regex("[^A-Za-z0-9_-]"), "_")
        launchHtmlPrint(context, "Contract_$safeNum", html)
    }

    /**
     * Generates a client-ready A4 Portfolio Case Study HTML document ONLY when
     * `clientApprovedForPublic == true`. Returns null if the approval gate is not satisfied.
     */
    fun buildPortfolioCaseStudyHtml(
        item: PortfolioCaseStudyEntity,
        company: CompanyEntity?
    ): String? {
        if (!item.clientApprovedForPublic) return null
        val agencyName = escapeHtml(company?.name ?: "Apex Business Studio")
        val agencyCity = escapeHtml(listOfNotNull(company?.city?.takeIf { it.isNotBlank() }, company?.country?.takeIf { it.isNotBlank() }).joinToString(", "))
        val generatedOn = SimpleDateFormat("dd-MM-yyyy", Locale.US).format(Date())

        val body = """
            <div class="header">
              <div>
                <div class="brand">$agencyName</div>
                <div class="muted">$agencyCity</div>
              </div>
              <div class="right">
                <div class="doc-title">CLIENT CASE STUDY</div>
                <div class="muted">Client Approved • $generatedOn</div>
              </div>
            </div>

            <div class="card" style="margin-bottom:14px;">
              <div class="label">${escapeHtml(item.clientIndustry.ifBlank { "Software Engineering" })}</div>
              <div style="font-size:20px;font-weight:700;margin:4px 0;">${escapeHtml(item.projectName)}</div>
              <div class="muted">Technology Stack: <strong>${escapeHtml(item.techStack.ifBlank { "Custom Software Stack" })}</strong></div>
            </div>

            ${if (item.summary.isNotBlank()) """
            <div class="section-title">Challenge &amp; Engineering Solution</div>
            <div class="card">${escapeHtml(item.summary).replace("\n", "<br/>")}</div>
            """ else ""}

            ${if (item.outcomeMetrics.isNotBlank()) """
            <div class="section-title">Verified Outcomes &amp; Impact</div>
            <div class="card"><strong>${escapeHtml(item.outcomeMetrics).replace("\n", "<br/>")}</strong></div>
            """ else ""}

            <div class="muted" style="margin-top:24px;border-top:1px solid #e2e8f0;padding-top:10px;">
              Published by $agencyName with verified client approval.
            </div>
        """.trimIndent()

        return wrapA4Document("Case Study - ${item.projectName}", body)
    }

    fun printPortfolioCaseStudy(
        context: Context,
        item: PortfolioCaseStudyEntity,
        company: CompanyEntity?
    ): Boolean {
        val html = buildPortfolioCaseStudyHtml(item, company) ?: return false
        val safeTitle = item.projectName.replace(Regex("[^A-Za-z0-9_-]"), "_").take(36)
        launchHtmlPrint(context, "CaseStudy_$safeTitle", html)
        return true
    }

    fun printExecutiveReport(
        context: Context,
        state: ApexStudioUiState
    ) {
        val html = buildExecutiveReportHtml(state)
        val safeName = (state.activeCompany?.brandName ?: "ApexStudio").replace(Regex("[^A-Za-z0-9_-]"), "_")
        launchHtmlPrint(context, "Executive_Report_$safeName", html)
    }

    private fun launchHtmlPrint(context: Context, jobName: String, html: String) {
        val webView = WebView(context)
        webView.settings.javaScriptEnabled = false
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true
            override fun onPageFinished(view: WebView, url: String?) {
                val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
                val adapter = view.createPrintDocumentAdapter(jobName)
                printManager.print(
                    jobName,
                    adapter,
                    PrintAttributes.Builder()
                        .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                        .build()
                )
            }
        }
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
    }
}

