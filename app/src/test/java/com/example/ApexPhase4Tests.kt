package com.example

import com.example.core.ApexExportEngine
import com.example.core.BusinessCalculations
import com.example.data.local.*
import com.example.data.repository.ApexRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test

class ApexPhase4Tests {

    @Test
    fun qaSuiteSummary_computesPassRateAcrossExecutedCasesOnly() {
        val summary = BusinessCalculations.calculateQaSummary(
            listOf("Passed", "Passed", "Passed", "Failed", "Untested", "Untested")
        )
        assertEquals(6, summary.totalCases)
        assertEquals(3, summary.passedCount)
        assertEquals(1, summary.failedCount)
        assertEquals(0, summary.blockedCount)
        assertEquals(2, summary.untestedCount)
        assertEquals(75, summary.passRatePercent)
    }

    @Test
    fun sprintVelocity_averagesCompletedSprintsInStoryPoints() {
        val velocity = BusinessCalculations.calculateSprintVelocity(
            listOf(
                Triple("Completed", 20, 18),
                Triple("Completed", 24, 22),
                Triple("Active", 20, 6)
            )
        )
        assertEquals(2, velocity.completedSprintsCount)
        assertEquals(64, velocity.totalPlannedPoints)
        assertEquals(46, velocity.totalCompletedPoints)
        assertEquals(20.0, velocity.averageVelocityPoints, 0.01)
        assertEquals(72, velocity.completionRatePercent)
    }

    @Test
    fun backupReadiness_requiresBothVerifiedStatusAndRestoreTest() {
        val unverifiedOnly = BusinessCalculations.calculateBackupReadiness(
            listOf("Unverified" to false, "Verified" to false)
        )
        assertEquals(1, unverifiedOnly.verifiedCount)
        assertEquals(0, unverifiedOnly.restoreTestedCount)
        assertFalse(unverifiedOnly.hasVerifiedRestore)

        val ready = BusinessCalculations.calculateBackupReadiness(
            listOf("Verified" to true, "Failed" to false)
        )
        assertEquals(1, ready.verifiedCount)
        assertEquals(1, ready.restoreTestedCount)
        assertEquals(1, ready.failedCount)
        assertTrue(ready.hasVerifiedRestore)
    }

    @Test
    fun portfolioCaseStudyExport_enforcesClientPublicApprovalGate() {
        val unapproved = PortfolioCaseStudyEntity(
            companyId = "comp-1",
            projectName = "Retail Billing ERP",
            clientIndustry = "Retail",
            techStack = "Kotlin, PHP, MySQL",
            summary = "Offline POS + GST invoicing",
            outcomeMetrics = "40% faster checkout",
            clientApprovedForPublic = false
        )
        assertNull(ApexExportEngine.buildPortfolioCaseStudyMarkdown(unapproved, "Apex Vision"))

        val approved = unapproved.copy(clientApprovedForPublic = true, publishedStatus = "Approved")
        val md = ApexExportEngine.buildPortfolioCaseStudyMarkdown(approved, "Apex Vision")
        assertNotNull(md)
        assertTrue(md!!.contains("Retail Billing ERP"))
        assertTrue(md.contains("Client-approved public portfolio summary"))
    }

    @Test
    fun proposalSowMarkdown_includesMilestonesAndTemplateNotice() {
        val quote = QuotationEntity(
            companyId = "comp-1",
            clientId = "cli-1",
            quoteNumber = "QTN/2026-27/0007",
            title = "Android Field Sales App",
            subtotalPaise = 100000_00L,
            discountPaise = 0L,
            gstRatePercent = 18,
            gstAmountPaise = 18000_00L,
            totalPaise = 118000_00L,
            validUntil = "31-12-2026",
            scopeSummary = "Offline Room sync + GST invoices"
        )
        val sow = ApexExportEngine.buildProposalSowMarkdown(quote, "Deccan Interiors", "Apex Vision", "INR")
        assertTrue(sow.contains("Template Notice"))
        assertTrue(sow.contains("QTN/2026-27/0007"))
        assertTrue(sow.contains("40% Project Kickoff"))
        assertTrue(sow.contains("Change Request (CR)"))
    }

    @Test
    fun communicationLogsAndMaintenanceWindows_respectMultiCompanyIsolation() = runTest {
        val dao = InMemoryApexDao()
        val repo = ApexRepository(dao)

        repo.saveCommunicationLog(
            CommunicationLogEntity(
                companyId = "comp-a",
                clientId = "cli-a",
                channel = "Client Approval",
                subject = "UAT Sign-off",
                summary = "Approved for production release",
                loggedDate = "12-12-2026"
            )
        )
        repo.saveCommunicationLog(
            CommunicationLogEntity(
                companyId = "comp-b",
                clientId = "cli-b",
                channel = "Phone Call",
                subject = "AMC Renewal",
                summary = "Discussed annual support",
                loggedDate = "12-12-2026"
            )
        )
        repo.saveMaintenanceWindow(
            MaintenanceWindowEntity(
                companyId = "comp-a",
                monitorId = "mon-1",
                title = "Ubuntu Kernel Patch",
                startWindow = "15-12 02:00",
                endWindow = "15-12 03:00",
                suppressAlerts = true
            )
        )

        assertEquals(1, repo.observeCommunicationLogs("comp-a").first().size)
        assertEquals("UAT Sign-off", repo.observeCommunicationLogs("comp-a").first().first().subject)
        assertEquals(1, repo.observeCommunicationLogs("comp-b").first().size)
        assertEquals(1, repo.observeMaintenanceWindows("comp-a").first().size)
        assertEquals(0, repo.observeMaintenanceWindows("comp-b").first().size)
    }
}
