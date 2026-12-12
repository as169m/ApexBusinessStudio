package com.example

import com.example.core.ApexExportEngine
import com.example.core.ApexPdfPrintEngine
import com.example.core.BusinessCalculations
import com.example.core.RenewalState
import com.example.data.local.ClientEntity
import com.example.data.local.CompanyEntity
import com.example.data.local.ContractEntity
import com.example.data.local.RenewalEntity
import com.example.data.local.ServerBackupEntity
import com.example.data.local.SupportTicketEntity
import com.example.data.repository.ApexRepository
import com.example.viewmodel.ApexStudioUiState
import com.example.viewmodel.evaluateAutomationRule
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

class ApexPhase11Tests {

    @Test
    fun renewalUrgencyAndRollover_advancesRecurringDateAndLogsExpense() = runTest {
        val nowMs = SimpleDateFormat("dd-MM-yyyy", Locale.US).parse("12-12-2026")!!.time

        val overdue = BusinessCalculations.calculateRenewalUrgency("05-12-2026", "Upcoming", nowMs)
        assertEquals(RenewalState.OVERDUE, overdue.state)
        assertEquals("Overdue by 7d", overdue.statusText)

        val dueSoon = BusinessCalculations.calculateRenewalUrgency("20-12-2026", "Upcoming", nowMs)
        assertEquals(RenewalState.DUE_SOON, dueSoon.state)
        assertEquals("Due in 8d", dueSoon.statusText)

        val upcoming = BusinessCalculations.calculateRenewalUrgency("15-02-2027", "Upcoming", nowMs)
        assertEquals(RenewalState.UPCOMING, upcoming.state)

        val renewed = BusinessCalculations.calculateRenewalUrgency("05-12-2026", "Renewed", nowMs)
        assertEquals(RenewalState.RENEWED, renewed.state)

        assertEquals("15-12-2027", BusinessCalculations.advanceRenewalDate("15-12-2026", "Yearly"))
        assertEquals("15-03-2027", BusinessCalculations.advanceRenewalDate("15-12-2026", "Quarterly"))
        assertEquals("15-01-2027", BusinessCalculations.advanceRenewalDate("15-12-2026", "Monthly"))
        assertEquals("15-12-2026", BusinessCalculations.advanceRenewalDate("15-12-2026", "One-time"))

        val dao = InMemoryApexDao()
        val repo = ApexRepository(dao)
        val ren = RenewalEntity(
            id = "ren-1",
            companyId = "c1",
            itemName = "apexstudio.in Domain",
            category = "Domain",
            provider = "Cloudflare",
            amountPaise = 1_200_00L,
            renewalDate = "15-12-2026",
            billingCycle = "Yearly",
            status = "Upcoming"
        )
        repo.saveRenewal(ren)

        val rolled = repo.renewAndRollForward(ren, paymentDate = "12-12-2026", logExpense = true)
        assertEquals("15-12-2027", rolled.renewalDate)
        assertEquals("Upcoming", rolled.status)

        val expenses = repo.observeExpenses("c1").first()
        assertEquals(1, expenses.size)
        assertEquals(1_200_00L, expenses.first().amountPaise)
        assertEquals("Cloudflare", expenses.first().vendor)
        assertTrue(expenses.first().notes.contains("15-12-2027"))
    }

    @Test
    fun contractAgreementHtml_escapesHtmlAndRendersSlaSchedule() {
        val company = CompanyEntity(id = "c1", name = "Apex <Studio> Pvt Ltd", city = "Pune", state = "Maharashtra", gstin = "27AABCA1234Z1Z5")
        val client = ClientEntity(id = "cl1", companyId = "c1", companyName = "Orbit & Co <script>alert(1)</script>", contactPerson = "Kiran")
        val contract = ContractEntity(
            id = "cnt-1",
            companyId = "c1",
            clientId = "cl1",
            contractNumber = "AMC/2026-27/004",
            contractType = "Annual Maintenance Contract",
            startDate = "01-01-2027",
            endDate = "31-12-2027",
            contractValuePaise = 180_000_00L,
            billingFrequency = "Quarterly",
            includedSupportHours = 48,
            renewalPolicy = "Manual Approval",
            status = "Active",
            notes = "Includes 99.9% uptime SLA & monthly security patching."
        )

        val html = ApexPdfPrintEngine.buildContractAgreementHtml(contract, company, client)
        assertFalse(html.contains("<script>"))
        assertTrue(html.contains("Orbit &amp; Co &lt;script&gt;alert(1)&lt;/script&gt;"))
        assertTrue(html.contains("AMC/2026-27/004"))
        assertTrue(html.contains("48 hrs"))
        assertTrue(html.contains("01-01-2027"))
        assertTrue(html.contains("31-12-2027"))
        assertTrue(html.contains("Authorized Signatory"))
    }

    @Test
    fun supportTicketsCsvAndAutomationRules_reportLiveSlaAndBackupReadiness() {
        val nowMs = SimpleDateFormat("dd-MM-yyyy", Locale.US).parse("20-12-2026")!!.time
        val tenHoursAgo = nowMs - (10L * 60L * 60L * 1000L)
        val sevenHoursAgo = nowMs - (7L * 60L * 60L * 1000L)

        val clients = listOf(ClientEntity(id = "cl1", companyId = "c1", companyName = "Nova, Logistics", contactPerson = "Dev"))
        val tickets = listOf(
            SupportTicketEntity(
                id = "t1",
                companyId = "c1",
                clientId = "cl1",
                ticketNumber = "TKT-101",
                subject = "Checkout timeout, 504 error",
                category = "Production Bug",
                priority = "Critical",
                status = "Open",
                slaHours = 8,
                createdAt = tenHoursAgo
            ),
            SupportTicketEntity(
                id = "t2",
                companyId = "c1",
                clientId = "cl1",
                ticketNumber = "TKT-102",
                subject = "Invoice PDF logo alignment",
                category = "Technical Support",
                priority = "Medium",
                status = "In Progress",
                slaHours = 8,
                createdAt = sevenHoursAgo
            )
        )

        val csv = ApexExportEngine.buildSupportTicketsCsv(tickets, clients, nowMs)
        assertTrue(csv.contains("TicketNumber,ClientName,Subject,Category,Priority,Status,SlaHours,SlaState,SlaDetail,CreatedAtUTC"))
        assertTrue(csv.contains("TKT-101,\"Nova, Logistics\",\"Checkout timeout, 504 error\",Production Bug,Critical,Open,8,SLA Breached"))
        assertTrue(csv.contains("TKT-102,\"Nova, Logistics\",Invoice PDF logo alignment,Technical Support,Medium,In Progress,8,SLA At Risk"))

        val stateNoRestore = ApexStudioUiState(
            supportTickets = tickets,
            serverBackups = listOf(
                ServerBackupEntity(
                    companyId = "c1",
                    serverId = "s1",
                    backupType = "Database",
                    destination = "S3",
                    verificationStatus = "Failed",
                    restoreTested = false
                )
            )
        )
        val slaMsg = evaluateAutomationRule("support.sla.breached", stateNoRestore, nowMs)
        assertTrue(slaMsg.contains("1 breached"))
        assertTrue(slaMsg.contains("1 at risk"))

        val backupWarn = evaluateAutomationRule("backup.unverified", stateNoRestore, nowMs)
        assertTrue(backupWarn.contains("Action Required: 0 restore-tested backups"))

        val stateReady = stateNoRestore.copy(
            serverBackups = listOf(
                ServerBackupEntity(
                    companyId = "c1",
                    serverId = "s1",
                    backupType = "Full Snapshot",
                    destination = "S3",
                    verificationStatus = "Verified",
                    restoreTested = true
                )
            )
        )
        val backupOk = evaluateAutomationRule("backup.unverified", stateReady, nowMs)
        assertTrue(backupOk.contains("Backup Readiness OK: 1/1 restore-tested"))
    }
}
