package com.example

import com.example.core.ApexBackupImportEngine
import com.example.core.ApexExportEngine
import com.example.core.ApexPdfPrintEngine
import com.example.core.BackupParseResult
import com.example.data.local.*
import com.example.data.repository.ApexRepository
import com.example.viewmodel.ApexStudioUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class ApexPhase5Tests {

    @Test
    fun gstInvoiceHtml_escapesUserStringsAndRendersTaxBreakdown() {
        val company = CompanyEntity(
            id = "comp-1",
            name = "Apex Engineering & Co",
            brandName = "Apex",
            gstin = "27AABCA1234D1Z5",
            city = "Pune",
            state = "Maharashtra",
            currency = "INR",
            upiId = "apex@okhdfcbank"
        )
        val client = ClientEntity(
            id = "cli-1",
            companyId = "comp-1",
            companyName = "Client <script>alert(1)</script> Labs",
            contactPerson = "Rohan & Priya",
            gstin = "27ZZZ9999K1Z2",
            email = "billing@client.example"
        )
        val cgstInvoice = InvoiceEntity(
            id = "inv-1",
            companyId = "comp-1",
            clientId = "cli-1",
            invoiceNumber = "APS/2026-27/0001",
            invoiceType = "GST Invoice",
            subtotalPaise = 10_000_00L,
            gstType = "CGST+SGST",
            gstRatePercent = 18,
            cgstPaise = 900_00L,
            sgstPaise = 900_00L,
            igstPaise = 0L,
            totalPaise = 11_800_00L,
            paidPaise = 5_000_00L,
            status = "Partial",
            issueDate = "01-12-2026",
            dueDate = "15-12-2026",
            notes = "Milestone 1 <img src=x onerror=alert(2)>"
        )

        val html = ApexPdfPrintEngine.buildGstInvoiceHtml(cgstInvoice, company, client)

        assertFalse("Raw script tag must never appear in HTML", html.contains("<script>"))
        assertFalse("Raw img tag in notes must be escaped", html.contains("<img src=x"))
        assertTrue(html.contains("&lt;script&gt;alert(1)&lt;/script&gt;"))
        assertTrue(html.contains("Apex Engineering &amp; Co"))
        assertTrue(html.contains("CGST (9%)"))
        assertTrue(html.contains("SGST (9%)"))
        assertTrue(html.contains("SAC Code: 998314"))
        assertTrue(html.contains("apex@okhdfcbank"))
        assertTrue(html.contains("Balance Due"))

        val igstInvoice = cgstInvoice.copy(
            gstType = "IGST",
            cgstPaise = 0L,
            sgstPaise = 0L,
            igstPaise = 1_800_00L
        )
        val igstHtml = ApexPdfPrintEngine.buildGstInvoiceHtml(igstInvoice, company, client)
        assertTrue(igstHtml.contains("IGST (18%)"))
        assertFalse(igstHtml.contains("CGST (9%)"))
    }

    @Test
    fun upiPaymentUri_buildsValidDeepLinkAndRejectsInvalidInputs() {
        val uri = ApexPdfPrintEngine.buildUpiPaymentUri(
            upiId = "apexstudio@okaxis",
            payeeName = "Apex Studio",
            amountPaise = 150_050L,
            invoiceNumber = "APS/2026-27/0042",
            currency = "INR"
        )
        assertNotNull(uri)
        assertTrue(uri!!.startsWith("upi://pay?"))
        assertTrue(uri.contains("pa=apexstudio%40okaxis"))
        assertTrue(uri.contains("am=1500.50"))
        assertTrue(uri.contains("cu=INR"))

        assertNull(
            ApexPdfPrintEngine.buildUpiPaymentUri(
                upiId = "   ",
                payeeName = "Apex Studio",
                amountPaise = 100_00L,
                invoiceNumber = "INV-1"
            )
        )
        assertNull(
            ApexPdfPrintEngine.buildUpiPaymentUri(
                upiId = "apex@upi",
                payeeName = "Apex Studio",
                amountPaise = 0L,
                invoiceNumber = "INV-1"
            )
        )
    }

    @Test
    fun backupImportEngine_roundTripsExportedWorkspaceAndRejectsMalformedJson() {
        val sourceCompany = CompanyEntity(
            id = "comp-src",
            name = "Source Software Pvt Ltd",
            brandName = "SourceSoft"
        )
        val state = ApexStudioUiState(
            activeCompany = sourceCompany,
            clients = listOf(
                ClientEntity(id = "c1", companyId = "comp-src", companyName = "Alpha FinTech", contactPerson = "Asha")
            ),
            projects = listOf(
                ProjectEntity(id = "p1", companyId = "comp-src", clientId = "c1", name = "Mobile Banking App", contractValuePaise = 500_000_00L)
            ),
            invoices = listOf(
                InvoiceEntity(
                    id = "i1",
                    companyId = "comp-src",
                    clientId = "c1",
                    invoiceNumber = "INV-101",
                    subtotalPaise = 100_000_00L,
                    totalPaise = 118_000_00L,
                    paidPaise = 50_000_00L,
                    issueDate = "01-12-2026",
                    dueDate = "15-12-2026"
                )
            ),
            expenses = listOf(
                ExpenseEntity(
                    id = "e1",
                    companyId = "comp-src",
                    category = "VPS Hosting",
                    vendor = "Hetzner",
                    amountPaise = 2_500_00L,
                    expenseDate = "01-12-2026",
                    isRecurring = true
                )
            )
        )

        val exportedJson = ApexExportEngine.buildPortableWorkspaceJson(state)
        val result = ApexBackupImportEngine.parseWorkspaceBackup(exportedJson, targetCompanyId = "comp-target")
        assertTrue("Expected successful parse", result is BackupParseResult.Success)

        val parsed = (result as BackupParseResult.Success).backup
        assertEquals(4, parsed.schemaVersion)
        assertEquals("Source Software Pvt Ltd", parsed.sourceCompanyName)
        assertEquals(4, parsed.totalRecords)
        assertEquals(1, parsed.clients.size)
        assertEquals("comp-target", parsed.clients.first().companyId)
        assertEquals("comp-target", parsed.projects.first().companyId)
        assertEquals("comp-target", parsed.invoices.first().companyId)
        assertEquals("comp-target", parsed.expenses.first().companyId)
        assertEquals(500_000_00L, parsed.projects.first().contractValuePaise)

        val malformed = ApexBackupImportEngine.parseWorkspaceBackup("{not valid json", "comp-target")
        assertTrue(malformed is BackupParseResult.Error)

        val missingSchema = ApexBackupImportEngine.parseWorkspaceBackup("""{"clients":[]}""", "comp-target")
        assertTrue(missingSchema is BackupParseResult.Error)
    }

    @Test
    fun vendorPaymentAndRenewalCompletion_updateRepositoryStateAndClampOverpay() = runTest {
        val dao = InMemoryApexDao()
        val repo = ApexRepository(dao)

        val vendor = VendorEntity(
            id = "v-1",
            companyId = "c-1",
            name = "Freelance UI Studio",
            serviceProvided = "UI/UX Designer",
            totalBilledPaise = 25_000_00L,
            totalPaidPaise = 10_000_00L
        )
        repo.saveVendor(vendor)

        // Overpaying beyond billed should clamp cleanly to totalBilledPaise
        repo.recordVendorPayment(vendor, 50_000_00L)
        val updatedVendor = repo.observeVendors("c-1").first().single()
        assertEquals(25_000_00L, updatedVendor.totalPaidPaise)

        val renewal = RenewalEntity(
            id = "r-1",
            companyId = "c-1",
            itemName = "apexstudio.in",
            category = "Domain",
            provider = "Cloudflare",
            amountPaise = 1_200_00L,
            renewalDate = "31-12-2026",
            status = "Upcoming"
        )
        repo.saveRenewal(renewal)
        repo.markRenewalCompleted(renewal)
        val updatedRenewal = repo.observeRenewals("c-1").first().single()
        assertEquals("Renewed", updatedRenewal.status)

        // Import parsed workspace backup into company c-2 and verify isolation
        val backupJson = ApexExportEngine.buildPortableWorkspaceJson(
            ApexStudioUiState(
                activeCompany = CompanyEntity(id = "c-1", name = "Origin"),
                clients = listOf(ClientEntity(id = "cli-import", companyId = "c-1", companyName = "Restored Client", contactPerson = "Dev")),
                expenses = listOf(
                    ExpenseEntity(
                        id = "exp-import",
                        companyId = "c-1",
                        category = "Domains",
                        vendor = "Namecheap",
                        amountPaise = 999_00L,
                        expenseDate = "01-12-2026"
                    )
                )
            )
        )
        val parsed = (ApexBackupImportEngine.parseWorkspaceBackup(backupJson, "c-2") as BackupParseResult.Success).backup
        val importedCount = repo.importWorkspaceBackup(parsed, "c-2")
        assertEquals(2, importedCount)
        assertEquals(1, repo.observeClients("c-2").first().size)
        assertEquals(1, repo.observeExpenses("c-2").first().size)
        assertEquals(0, repo.observeClients("c-1").first().size)
    }
}
