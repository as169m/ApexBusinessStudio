package com.example

import com.example.core.ApexExportEngine
import com.example.core.ApexPdfPrintEngine
import com.example.core.BusinessCalculations
import com.example.data.local.*
import com.example.data.repository.ApexRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApexPhase8Tests {

    @Test
    fun gstr1AndTimesheetsCsv_classifyB2bB2cExcludeCancelledAndComputeHours() {
        val b2bClient = ClientEntity(
            id = "cli-b2b",
            companyId = "c1",
            companyName = "Vertex, Infra Pvt Ltd",
            contactPerson = "Aarav",
            gstin = "27AABCV1234D1Z5"
        )
        val b2cClient = ClientEntity(
            id = "cli-b2c",
            companyId = "c1",
            companyName = "Solo Creator",
            contactPerson = "Meera",
            gstin = ""
        )
        val invoices = listOf(
            InvoiceEntity(
                id = "inv-1",
                companyId = "c1",
                clientId = "cli-b2b",
                invoiceNumber = "APS/2026-27/0001",
                subtotalPaise = 100_000_00L,
                gstType = "CGST+SGST",
                gstRatePercent = 18,
                cgstPaise = 9_000_00L,
                sgstPaise = 9_000_00L,
                totalPaise = 118_000_00L,
                status = "Issued",
                issueDate = "05-12-2026",
                dueDate = "20-12-2026"
            ),
            InvoiceEntity(
                id = "inv-2",
                companyId = "c1",
                clientId = "cli-b2c",
                invoiceNumber = "APS/2026-27/0002",
                subtotalPaise = 10_000_00L,
                gstType = "IGST",
                gstRatePercent = 18,
                igstPaise = 1_800_00L,
                totalPaise = 11_800_00L,
                status = "Paid",
                issueDate = "06-12-2026",
                dueDate = "21-12-2026"
            ),
            InvoiceEntity(
                id = "inv-void",
                companyId = "c1",
                clientId = "cli-b2b",
                invoiceNumber = "APS/2026-27/0003",
                subtotalPaise = 50_000_00L,
                totalPaise = 59_000_00L,
                status = "Cancelled",
                issueDate = "07-12-2026",
                dueDate = "22-12-2026"
            )
        )

        val gstr1 = ApexExportEngine.buildGstr1SummaryCsv(invoices, listOf(b2bClient, b2cClient))
        assertTrue(gstr1.contains("SupplyCategory,ReceiverGSTIN,ReceiverName"))
        assertTrue(gstr1.contains("B2B,27AABCV1234D1Z5,\"Vertex, Infra Pvt Ltd\",APS/2026-27/0001"))
        assertTrue(gstr1.contains("B2C,,Solo Creator,APS/2026-27/0002"))
        assertFalse("Cancelled invoice must be excluded from GSTR-1", gstr1.contains("APS/2026-27/0003"))

        val project = ProjectEntity(id = "p1", companyId = "c1", clientId = "cli-b2b", name = "ERP Mobile")
        val timesheets = listOf(
            TimesheetEntity(
                companyId = "c1",
                projectId = "p1",
                workCategory = "Development",
                description = "GST billing, PDF export",
                durationMinutes = 90,
                isBillable = true,
                workDate = "12-12-2026"
            )
        )
        val tsCsv = ApexExportEngine.buildTimesheetsCsv(timesheets, listOf(project))
        assertTrue(tsCsv.contains("WorkDate,ProjectName,WorkCategory,DurationMinutes,DurationHours,Billable,Description"))
        assertTrue(tsCsv.contains("12-12-2026,ERP Mobile,Development,90,1.50,Yes,\"GST billing, PDF export\""))
    }

    @Test
    fun paymentReceiptAndIncidentPostmortemHtml_escapeInputsAndComputeMttr() {
        val company = CompanyEntity(id = "c1", name = "Apex & Vision", gstin = "27APEX0000A1Z5", currency = "INR")
        val client = ClientEntity(id = "cl1", companyId = "c1", companyName = "Client <img src=x>", contactPerson = "Neha")
        val invoice = InvoiceEntity(
            id = "inv-1",
            companyId = "c1",
            clientId = "cl1",
            invoiceNumber = "APS/2026-27/0010",
            subtotalPaise = 10_000_00L,
            totalPaise = 11_800_00L,
            paidPaise = 6_800_00L,
            status = "Partial",
            issueDate = "01-12-2026",
            dueDate = "15-12-2026"
        )
        val payment = PaymentEntity(
            id = "pay-abcdef12",
            companyId = "c1",
            clientId = "cl1",
            invoiceId = "inv-1",
            amountPaise = 6_800_00L,
            method = "NEFT",
            referenceNumber = "UTR<script>123</script>",
            paymentDate = "10-12-2026",
            notes = "First tranche"
        )

        val receiptHtml = ApexPdfPrintEngine.buildPaymentReceiptHtml(payment, invoice, company, client)
        assertFalse(receiptHtml.contains("<script>"))
        assertFalse(receiptHtml.contains("<img src=x>"))
        assertTrue(receiptHtml.contains("PAYMENT RECEIPT"))
        assertTrue(receiptHtml.contains("RCPT-PAY-ABCD"))
        assertTrue(receiptHtml.contains("UTR&lt;script&gt;123&lt;/script&gt;"))
        assertTrue(receiptHtml.contains("APS/2026-27/0010"))
        assertTrue(receiptHtml.contains("Remaining Balance Due"))

        val detected = 1_700_000_000_000L
        val resolved = detected + (95L * 60_000L) // 1h 35m
        val incident = IncidentEntity(
            id = "inc-12345678",
            companyId = "c1",
            clientId = "cl1",
            title = "API 502 <Gateway>",
            severity = "Critical",
            status = "Resolved",
            symptoms = "502 errors on /v1/orders",
            rootCause = "PHP-FPM pool exhausted",
            resolutionNotes = "Raised pm.max_children & reloaded php8.2-fpm",
            detectedAt = detected,
            resolvedAt = resolved
        )
        val postmortemHtml = ApexPdfPrintEngine.buildIncidentPostmortemHtml(
            incident = incident,
            company = company,
            client = client,
            project = null,
            monitor = null
        )
        assertFalse(postmortemHtml.contains("<Gateway>"))
        assertTrue(postmortemHtml.contains("API 502 &lt;Gateway&gt;"))
        assertTrue(postmortemHtml.contains("1h 35m"))
        assertTrue(postmortemHtml.contains("PHP-FPM pool exhausted"))
    }

    @Test
    fun incidentMetrics_computesDeterministicMttrFromRealTimestamps() {
        val base = 1_700_000_000_000L
        val metrics = BusinessCalculations.calculateIncidentMetrics(
            listOf(
                Triple("Resolved", base, base + 30L * 60_000L),      // 30m
                Triple("Closed", base, base + 150L * 60_000L),       // 150m
                Triple("Open", base, null)
            )
        )
        assertEquals(3, metrics.totalIncidents)
        assertEquals(1, metrics.openCount)
        assertEquals(2, metrics.resolvedCount)
        assertEquals(90L, metrics.averageMttrMinutes)
        assertEquals("1h 30m", metrics.mttrFormatted)

        val empty = BusinessCalculations.calculateIncidentMetrics(emptyList())
        assertEquals("N/A", empty.mttrFormatted)
    }

    @Test
    fun cancelInvoice_voidsUnpaidInvoiceAndBlocksPartiallyPaidInvoice() = runTest {
        val dao = InMemoryApexDao()
        val repo = ApexRepository(dao)

        val unpaid = InvoiceEntity(
            id = "inv-unpaid",
            companyId = "c1",
            clientId = "cl1",
            invoiceNumber = "APS/2026-27/0101",
            subtotalPaise = 10_000_00L,
            totalPaise = 11_800_00L,
            paidPaise = 0L,
            status = "Issued",
            issueDate = "12-12-2026",
            dueDate = "26-12-2026"
        )
        val partiallyPaid = unpaid.copy(
            id = "inv-paid",
            invoiceNumber = "APS/2026-27/0102",
            paidPaise = 5_000_00L,
            status = "Partial"
        )
        repo.saveInvoice(unpaid)
        repo.saveInvoice(partiallyPaid)

        val voidedUnpaid = repo.cancelInvoice(unpaid, "Duplicate draft")
        assertTrue(voidedUnpaid)
        val storedUnpaid = repo.observeInvoices("c1").first().first { it.id == "inv-unpaid" }
        assertEquals("Cancelled", storedUnpaid.status)
        assertTrue(storedUnpaid.notes.contains("Duplicate draft"))

        val voidedPaid = repo.cancelInvoice(partiallyPaid, "Should fail")
        assertFalse("Invoice with recorded payments must not be voided", voidedPaid)
        val storedPaid = repo.observeInvoices("c1").first().first { it.id == "inv-paid" }
        assertEquals("Partial", storedPaid.status)
    }
}
