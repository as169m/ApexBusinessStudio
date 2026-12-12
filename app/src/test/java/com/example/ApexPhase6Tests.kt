package com.example

import com.example.core.ApexPdfPrintEngine
import com.example.core.BusinessCalculations
import com.example.core.DevKitTools
import com.example.core.SlaState
import com.example.data.local.*
import com.example.viewmodel.ApexStudioUiState
import org.junit.Assert.*
import org.junit.Test

class ApexPhase6Tests {

    @Test
    fun clientStatementAndQuotationAndExecutiveHtml_renderAccurateDataAndEscapeHtml() {
        val company = CompanyEntity(
            id = "c1",
            name = "Apex & Sons Labs",
            brandName = "Apex",
            gstin = "27AABCA1234D1Z5",
            currency = "INR"
        )
        val client = ClientEntity(
            id = "cli1",
            companyId = "c1",
            companyName = "FinTech <b>Holdings</b>",
            contactPerson = "Aarav",
            email = "ap@fintech.example"
        )
        val invoices = listOf(
            InvoiceEntity(
                id = "i1",
                companyId = "c1",
                clientId = "cli1",
                invoiceNumber = "APS/2026-27/0001",
                subtotalPaise = 100_000_00L,
                totalPaise = 118_000_00L,
                paidPaise = 50_000_00L,
                status = "Partial",
                issueDate = "01-12-2026",
                dueDate = "15-12-2026"
            ),
            InvoiceEntity(
                id = "i2",
                companyId = "c1",
                clientId = "cli1",
                invoiceNumber = "APS/2026-27/0002",
                subtotalPaise = 50_000_00L,
                totalPaise = 59_000_00L,
                paidPaise = 0L,
                status = "Cancelled",
                issueDate = "02-12-2026",
                dueDate = "16-12-2026"
            )
        )
        val payments = listOf(
            PaymentEntity(
                id = "p1",
                companyId = "c1",
                clientId = "cli1",
                invoiceId = "i1",
                amountPaise = 50_000_00L,
                method = "NEFT",
                referenceNumber = "UTR998877",
                paymentDate = "05-12-2026"
            )
        )

        val stmtHtml = ApexPdfPrintEngine.buildClientStatementHtml(company, client, invoices, payments)
        assertTrue(stmtHtml.contains("CLIENT ACCOUNT STATEMENT"))
        assertTrue(stmtHtml.contains("FinTech &lt;b&gt;Holdings&lt;/b&gt;"))
        assertFalse(stmtHtml.contains("APS/2026-27/0002")) // Cancelled invoice excluded
        assertTrue(stmtHtml.contains("UTR998877"))

        val quote = QuotationEntity(
            id = "q1",
            companyId = "c1",
            clientId = "cli1",
            quoteNumber = "QTN/2026-27/0005",
            title = "Android & Backend ERP <script>x</script>",
            subtotalPaise = 200_000_00L,
            discountPaise = 0L,
            gstRatePercent = 18,
            gstAmountPaise = 36_000_00L,
            totalPaise = 236_000_00L,
            status = "Sent",
            validUntil = "31-12-2026",
            scopeSummary = "Full Jetpack Compose app + PHP API"
        )
        val quoteHtml = ApexPdfPrintEngine.buildQuotationHtml(quote, company, client)
        assertTrue(quoteHtml.contains("COMMERCIAL QUOTATION"))
        assertTrue(quoteHtml.contains("40%"))
        assertTrue(quoteHtml.contains("20%"))
        assertFalse(quoteHtml.contains("<script>x</script>"))

        val execHtml = ApexPdfPrintEngine.buildExecutiveReportHtml(
            ApexStudioUiState(activeCompany = company, clients = listOf(client), invoices = invoices)
        )
        assertTrue(execHtml.contains("EXECUTIVE BUSINESS REPORT"))
        assertTrue(execHtml.contains("Indian GST Tax Summary"))
        assertTrue(execHtml.contains("Apex &amp; Sons Labs"))
    }

    @Test
    fun ticketSlaStatus_classifiesOnTrackAtRiskBreachedAndMetDeterministically() {
        val base = 1_700_000_000_000L
        val hourMs = 3_600_000L

        val onTrack = BusinessCalculations.calculateTicketSlaStatus(
            createdAtMs = base,
            slaHours = 24,
            ticketStatus = "Open",
            nowMs = base + 6 * hourMs
        )
        assertEquals(SlaState.ON_TRACK, onTrack.state)
        assertEquals(18.0, onTrack.remainingHours, 0.01)

        val atRisk = BusinessCalculations.calculateTicketSlaStatus(
            createdAtMs = base,
            slaHours = 24,
            ticketStatus = "In Progress",
            nowMs = base + 20 * hourMs // 4h left <= 25% of 24h (6h)
        )
        assertEquals(SlaState.AT_RISK, atRisk.state)
        assertTrue(atRisk.statusText.contains("At Risk"))

        val breached = BusinessCalculations.calculateTicketSlaStatus(
            createdAtMs = base,
            slaHours = 12,
            ticketStatus = "Open",
            nowMs = base + 15 * hourMs
        )
        assertEquals(SlaState.BREACHED, breached.state)
        assertEquals(0.0, breached.remainingHours, 0.001)
        assertTrue(breached.statusText.contains("Breached by 3.0h"))

        val met = BusinessCalculations.calculateTicketSlaStatus(
            createdAtMs = base,
            slaHours = 12,
            ticketStatus = "Resolved",
            nowMs = base + 4 * hourMs
        )
        assertEquals(SlaState.MET, met.state)
    }

    @Test
    fun devKitPro_curlRegexBase64Sha256AndLogAnalyzer_workDeterministically() {
        // cURL builder
        val curl = DevKitTools.buildCurlCommand(
            method = "POST",
            url = "https://api.example.com/v1/invoices",
            headersRaw = "Authorization: Bearer tok\nContent-Type: application/json",
            body = "{\"amount\":500}"
        )
        assertTrue(curl.startsWith("curl -X POST 'https://api.example.com/v1/invoices'"))
        assertTrue(curl.contains("-H 'Authorization: Bearer tok'"))
        assertTrue(curl.contains("-d '{\"amount\":500}'"))

        // Regex tester (valid + invalid)
        val regexOk = DevKitTools.testRegex("[A-Z]{3}/\\d{4}", "Order APS/2026 and INV/2027")
        assertNull(regexOk.error)
        assertEquals(2, regexOk.matchCount)
        assertEquals(listOf("APS/2026", "INV/2027"), regexOk.matches)

        val regexBad = DevKitTools.testRegex("[unclosed", "test")
        assertNotNull(regexBad.error)

        // Base64 & SHA-256
        val b64 = DevKitTools.encodeBase64("Apex Business Studio")
        assertEquals("QXBleCBCdXNpbmVzcyBTdHVkaW8=", b64)
        assertEquals("Apex Business Studio", DevKitTools.decodeBase64(b64))
        assertEquals(
            "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824",
            DevKitTools.sha256Hex("hello")
        )

        // Error Log Analyzer
        val log = """
            2026/12/12 10:01:02 [warn] 123#0: upstream timeout approaching
            2026/12/12 10:01:05 [error] 123#0: connect() failed (111: Connection refused) while connecting to php-fpm
            SQLSTATE[HY000] [2002] Connection refused in /var/www/api/db.php
        """.trimIndent()
        val summary = DevKitTools.analyzeErrorLog(log)
        assertEquals(3, summary.totalLines)
        assertEquals(2, summary.errorCount)
        assertEquals(1, summary.warningCount)
        assertTrue(summary.hints.any { it.contains("php8.2-fpm") })
        assertTrue(summary.hints.any { it.contains("Database error") })
    }
}
