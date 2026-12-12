package com.example

import com.example.core.ApexExportEngine
import com.example.core.BusinessCalculations
import com.example.core.SlaState
import com.example.data.local.ClientEntity
import com.example.data.local.CompanyEntity
import com.example.data.local.InvoiceEntity
import com.example.data.local.KnowledgeArticleEntity
import com.example.data.local.ProjectEntity
import com.example.data.repository.ApexRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Locale

class ApexPhase10Tests {

    @Test
    fun clientsCsv_computesPerClientInvoicedBalanceAndProjectCountExcludingCancelled() {
        val clients = listOf(
            ClientEntity(
                id = "cl-1",
                companyId = "c1",
                companyName = "Vanguard, Systems & Co",
                contactPerson = "Rohan Kulkarni",
                clientType = "Enterprise",
                status = "Active",
                gstin = "27AABCV1234F1Z5",
                email = "rohan@vanguard.in",
                mobile = "+919876543210"
            ),
            ClientEntity(
                id = "cl-2",
                companyId = "c1",
                companyName = "Zero Billing Labs",
                contactPerson = "Neha Shah",
                clientType = "Startup",
                status = "Prospect"
            )
        )
        val projects = listOf(
            ProjectEntity(id = "p1", companyId = "c1", clientId = "cl-1", name = "Android ERP"),
            ProjectEntity(id = "p2", companyId = "c1", clientId = "cl-1", name = "Portal API")
        )
        val invoices = listOf(
            InvoiceEntity(
                id = "inv-1",
                companyId = "c1",
                clientId = "cl-1",
                invoiceNumber = "APS/2026-27/0001",
                subtotalPaise = 100_000_00L,
                totalPaise = 118_000_00L,
                paidPaise = 50_000_00L,
                status = "Partial",
                issueDate = "01-12-2026",
                dueDate = "16-12-2026"
            ),
            InvoiceEntity(
                id = "inv-2",
                companyId = "c1",
                clientId = "cl-1",
                invoiceNumber = "APS/2026-27/0002",
                subtotalPaise = 20_000_00L,
                totalPaise = 23_600_00L,
                paidPaise = 0L,
                status = "Cancelled",
                issueDate = "02-12-2026",
                dueDate = "17-12-2026"
            )
        )

        val csv = ApexExportEngine.buildClientsCsv(clients, invoices, projects)
        assertTrue(csv.contains("CompanyName,ContactPerson,ClientType,Status,GSTIN,Email,Mobile,ProjectsCount,TotalInvoicedINR,BalanceDueINR"))
        assertTrue(
            "CSV should escape comma in companyName and exclude Cancelled invoice totals",
            csv.contains("\"Vanguard, Systems & Co\",Rohan Kulkarni,Enterprise,Active,27AABCV1234F1Z5,rohan@vanguard.in,+919876543210,2,118000.00,68000.00")
        )
        assertTrue(
            "Client with zero projects/invoices should export 0,0.00,0.00",
            csv.contains("Zero Billing Labs,Neha Shah,Startup,Prospect,,,,0,0.00,0.00")
        )
        assertFalse("Cancelled invoice value must not be added to client totals", csv.contains("141600.00"))
    }

    @Test
    fun aiDraftToKnowledgeBase_persistsSearchableArticleInRepository() = runTest {
        val dao = InMemoryApexDao()
        val repo = ApexRepository(dao)

        repo.createCompanyWithTemplates(CompanyEntity(id = "c1", name = "Apex Core"))
        repo.createCompanyWithTemplates(CompanyEntity(id = "c2", name = "Other Studio"))

        val aiArticle = KnowledgeArticleEntity(
            id = "kb-ai-1",
            companyId = "c1",
            title = "AI Draft — DevOps & Logs",
            category = "DevOps & Logs",
            articleType = "Guide",
            content = "Check nginx upstream timeout and PHP-FPM max_children.",
            tags = "AI, DevOps & Logs, Nginx",
            visibility = "Company"
        )
        repo.saveKnowledgeArticle(aiArticle)

        val c1Articles = repo.observeKnowledgeArticles("c1").first()
        val c2Articles = repo.observeKnowledgeArticles("c2").first()

        val saved = c1Articles.firstOrNull { it.id == "kb-ai-1" }
        assertTrue("Saved AI article should exist in company c1", saved != null)
        assertEquals("AI Draft — DevOps & Logs", saved?.title)
        assertTrue(saved?.tags.orEmpty().contains("Nginx"))
        assertTrue("Company isolation must prevent c2 from seeing c1 AI article", c2Articles.none { it.id == "kb-ai-1" })
    }

    @Test
    fun actionCenterRiskSignals_detectsOverdueReceivablesAndSlaBreach() {
        val nowMs = SimpleDateFormat("dd-MM-yyyy", Locale.US).parse("20-12-2026")!!.time
        val tenHoursAgoMs = nowMs - (10L * 60L * 60L * 1000L)
        val sevenHoursAgoMs = nowMs - (7L * 60L * 60L * 1000L)

        val breached = BusinessCalculations.calculateTicketSlaStatus(
            createdAtMs = tenHoursAgoMs,
            slaHours = 8,
            ticketStatus = "Open",
            nowMs = nowMs
        )
        assertEquals(SlaState.BREACHED, breached.state)
        assertEquals(0.0, breached.remainingHours, 0.01)

        val atRisk = BusinessCalculations.calculateTicketSlaStatus(
            createdAtMs = sevenHoursAgoMs,
            slaHours = 8,
            ticketStatus = "In Progress",
            nowMs = nowMs
        )
        assertEquals(SlaState.AT_RISK, atRisk.state)
        assertTrue(atRisk.remainingHours > 0.0 && atRisk.remainingHours <= 2.0)

        val resolved = BusinessCalculations.calculateTicketSlaStatus(
            createdAtMs = tenHoursAgoMs,
            slaHours = 8,
            ticketStatus = "Resolved",
            nowMs = nowMs
        )
        assertEquals(SlaState.MET, resolved.state)

        val aging = BusinessCalculations.calculateReceivablesAging(
            invoicesWithDueDates = listOf(
                50_000_00L to "10-12-2026", // 10 days overdue
                30_000_00L to "25-10-2026", // 56 days overdue
                40_000_00L to "30-12-2026"  // not due yet
            ),
            referenceTimeMs = nowMs
        )
        assertEquals(40_000_00L, aging.notDuePaise)
        assertEquals(50_000_00L, aging.days1To30Paise)
        assertEquals(30_000_00L, aging.days31To60Paise)
        val overdueOnly = aging.days1To30Paise + aging.days31To60Paise + aging.days61To90Paise + aging.over90DaysPaise
        assertEquals(80_000_00L, overdueOnly)
    }
}
