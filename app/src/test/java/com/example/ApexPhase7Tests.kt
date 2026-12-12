package com.example

import com.example.core.ApexBackupImportEngine
import com.example.core.ApexExportEngine
import com.example.core.ApexPdfPrintEngine
import com.example.core.BackupParseResult
import com.example.core.BusinessCalculations
import com.example.data.local.*
import com.example.data.repository.ApexRepository
import com.example.viewmodel.ApexStudioUiState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApexPhase7Tests {

    @Test
    fun projectStatusReportHtml_rendersDeliveryMetricsMilestonesAndEscapesHtml() {
        val company = CompanyEntity(id = "c1", name = "Apex & Co", currency = "INR")
        val client = ClientEntity(id = "cl1", companyId = "c1", companyName = "Client <script>x</script>", contactPerson = "Dev")
        val project = ProjectEntity(
            id = "p1",
            companyId = "c1",
            clientId = "cl1",
            name = "ERP <Portal>",
            projectType = "Web Application",
            techStack = "React, PHP, MySQL",
            status = "Testing",
            contractValuePaise = 200_000_00L
        )
        val tasks = listOf(
            TaskEntity(companyId = "c1", projectId = "p1", title = "Auth", kanbanColumn = "Done", actualHours = 10.0),
            TaskEntity(companyId = "c1", projectId = "p1", title = "Billing", kanbanColumn = "In Progress", actualHours = 6.0)
        )
        val milestones = listOf(
            MilestoneEntity(
                id = "m1",
                companyId = "c1",
                projectId = "p1",
                title = "Phase 1 <b>MVP</b>",
                targetDate = "15-12-2026",
                amountPaise = 100_000_00L,
                isCompleted = true,
                billedInvoiceId = "inv-1"
            ),
            MilestoneEntity(
                id = "m2",
                companyId = "c1",
                projectId = "p1",
                title = "Phase 2 UAT",
                targetDate = "30-12-2026",
                amountPaise = 100_000_00L,
                isCompleted = false
            )
        )
        val bugs = listOf(
            BugEntity(companyId = "c1", projectId = "p1", title = "Crash", status = "Open"),
            BugEntity(companyId = "c1", projectId = "p1", title = "Typo", status = "Closed")
        )
        val sprints = listOf(
            SprintEntity(
                companyId = "c1",
                projectId = "p1",
                name = "Sprint 1",
                startDate = "01-12-2026",
                endDate = "14-12-2026",
                storyPointsPlanned = 20,
                storyPointsCompleted = 18,
                status = "Completed"
            )
        )
        val qaSummary = BusinessCalculations.calculateQaSummary(listOf("Passed", "Passed", "Failed", "Passed"))
        val profit = BusinessCalculations.calculateProjectProfitability(
            baseContractPaise = 200_000_00L,
            approvedChangeRequestsPaise = 25_000_00L,
            invoicedPaise = 118_000_00L,
            cashCollectedPaise = 118_000_00L,
            directExpensesPaise = 5_000_00L,
            totalLoggedHours = 16.0
        )

        val html = ApexPdfPrintEngine.buildProjectStatusReportHtml(
            project = project,
            company = company,
            client = client,
            tasks = tasks,
            milestones = milestones,
            bugs = bugs,
            sprints = sprints,
            qaSummary = qaSummary,
            profitability = profit
        )

        assertFalse(html.contains("<script>"))
        assertFalse(html.contains("<b>MVP</b>"))
        assertTrue(html.contains("ERP &lt;Portal&gt;"))
        assertTrue(html.contains("Client &lt;script&gt;x&lt;/script&gt;"))
        assertTrue(html.contains("50% (1 / 2)"))
        assertTrue(html.contains("75% (3/4)"))
        assertTrue(html.contains("18.0 pts/sprint"))
        assertTrue(html.contains("Open Bugs: <strong>1</strong>"))
        assertTrue(html.contains("Completed &amp; Billed"))
        assertTrue(html.contains("Phase 1 &lt;b&gt;MVP&lt;/b&gt;"))
        assertTrue(html.contains("16.0 hrs"))
    }

    @Test
    fun v4BackupRoundTrip_restoresVendorsRenewalsAndKnowledgeWithCompanyIsolation() = runTest {
        val sourceState = ApexStudioUiState(
            activeCompany = CompanyEntity(id = "comp-a", name = "Origin Labs"),
            clients = listOf(
                ClientEntity(id = "cli-1", companyId = "comp-a", companyName = "Delta Corp", contactPerson = "Mira")
            ),
            vendors = listOf(
                VendorEntity(
                    id = "ven-1",
                    companyId = "comp-a",
                    name = "CloudOps India",
                    serviceProvided = "DevOps Consulting",
                    totalBilledPaise = 40_000_00L,
                    totalPaidPaise = 20_000_00L
                )
            ),
            renewals = listOf(
                RenewalEntity(
                    id = "ren-1",
                    companyId = "comp-a",
                    itemName = "deltacorp.in",
                    category = "Domain",
                    provider = "Cloudflare",
                    amountPaise = 1_100_00L,
                    renewalDate = "31-12-2026",
                    status = "Upcoming"
                )
            ),
            knowledgeArticles = listOf(
                KnowledgeArticleEntity(
                    id = "kb-1",
                    companyId = "comp-a",
                    title = "Fix Gradle Daemon OOM",
                    category = "Android",
                    articleType = "Troubleshooting",
                    content = "Increase org.gradle.jvmargs to -Xmx4g.",
                    tags = "gradle,android",
                    errorSignature = "OutOfMemoryError: Metaspace"
                )
            )
        )

        val v4Json = ApexExportEngine.buildPortableWorkspaceJson(sourceState)
        assertTrue(v4Json.contains("\"schemaVersion\": 4"))
        assertTrue(v4Json.contains("\"containsCredentials\": false"))

        val parsedResult = ApexBackupImportEngine.parseWorkspaceBackup(v4Json, targetCompanyId = "comp-b")
        assertTrue(parsedResult is BackupParseResult.Success)
        val parsed = (parsedResult as BackupParseResult.Success).backup

        assertEquals(4, parsed.schemaVersion)
        assertEquals(4, parsed.totalRecords)
        assertEquals("comp-b", parsed.vendors.single().companyId)
        assertEquals("comp-b", parsed.renewals.single().companyId)
        assertEquals("comp-b", parsed.knowledgeArticles.single().companyId)

        val dao = InMemoryApexDao()
        val repo = ApexRepository(dao)
        val imported = repo.importWorkspaceBackup(parsed, "comp-b")

        assertEquals(4, imported)
        assertEquals(1, repo.observeClients("comp-b").first().size)
        assertEquals(1, repo.observeVendors("comp-b").first().size)
        assertEquals(1, repo.observeRenewals("comp-b").first().size)
        assertEquals(1, repo.observeKnowledgeArticles("comp-b").first().size)
        assertEquals("OutOfMemoryError: Metaspace", repo.observeKnowledgeArticles("comp-b").first().single().errorSignature)
        assertEquals(0, repo.observeVendors("comp-a").first().size)

        // Verify backward compatibility with legacy v3 backup lacking vendors/renewals/knowledgeArticles keys
        val legacyV3Json = """
            {
              "schemaVersion": 3,
              "containsCredentials": false,
              "company": { "name": "Legacy Studio" },
              "clients": [{ "id": "legacy-c1", "companyName": "Legacy Client", "contactPerson": "Raj" }],
              "projects": [],
              "invoices": [],
              "expenses": []
            }
        """.trimIndent()
        val legacyResult = ApexBackupImportEngine.parseWorkspaceBackup(legacyV3Json, targetCompanyId = "comp-c")
        assertTrue(legacyResult is BackupParseResult.Success)
        val legacyParsed = (legacyResult as BackupParseResult.Success).backup
        assertEquals(3, legacyParsed.schemaVersion)
        assertEquals(1, legacyParsed.totalRecords)
        assertTrue(legacyParsed.vendors.isEmpty())
        assertTrue(legacyParsed.renewals.isEmpty())
        assertTrue(legacyParsed.knowledgeArticles.isEmpty())
    }

    @Test
    fun billMilestoneToInvoice_locksMilestoneIdempotentlyAndPersistsInvoice() = runTest {
        val dao = InMemoryApexDao()
        val repo = ApexRepository(dao)

        val milestone = MilestoneEntity(
            id = "ms-1",
            companyId = "comp-1",
            projectId = "proj-1",
            title = "UAT Sign-off",
            targetDate = "20-12-2026",
            amountPaise = 50_000_00L,
            isCompleted = true,
            billedInvoiceId = null
        )
        repo.saveMilestone(milestone)

        val invoice = InvoiceEntity(
            id = "inv-ms-1",
            companyId = "comp-1",
            clientId = "cli-1",
            projectId = "proj-1",
            invoiceNumber = "APS/2026-27/0099",
            invoiceType = "Milestone Invoice",
            subtotalPaise = 50_000_00L,
            cgstPaise = 4_500_00L,
            sgstPaise = 4_500_00L,
            totalPaise = 59_000_00L,
            status = "Issued",
            issueDate = "12-12-2026",
            dueDate = "20-12-2026",
            notes = "Milestone billing: UAT Sign-off"
        )

        val updatedMilestone = repo.billMilestoneToInvoice(milestone, invoice)

        assertEquals("inv-ms-1", updatedMilestone.billedInvoiceId)
        assertTrue(updatedMilestone.isCompleted)
        assertEquals("inv-ms-1", repo.observeMilestones("comp-1").first().single().billedInvoiceId)
        assertEquals("APS/2026-27/0099", repo.observeInvoices("comp-1").first().single().invoiceNumber)

        val service = ServiceCatalogEntity(
            id = "svc-custom-1",
            companyId = "comp-1",
            name = "Annual Security Audit",
            category = "Cloud & DevOps",
            pricingModel = "Fixed",
            defaultRatePaise = 35_000_00L,
            estimatedDuration = "1 Week",
            sacCode = "998313",
            gstRatePercent = 18,
            description = "OWASP & VPS hardening review"
        )
        repo.saveService(service)
        assertEquals("Annual Security Audit", repo.observeServices("comp-1").first().single().name)
    }
}
