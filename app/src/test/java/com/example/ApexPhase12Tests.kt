package com.example

import com.example.core.ApexExportEngine
import com.example.core.ApexPdfPrintEngine
import com.example.core.BusinessCalculations
import com.example.core.DevKitTools
import com.example.data.local.CompanyEntity
import com.example.data.local.DeploymentEntity
import com.example.data.local.MaintenanceWindowEntity
import com.example.data.local.PortfolioCaseStudyEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.ServerEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApexPhase12Tests {

    @Test
    fun campaignMetrics_computesBudgetUtilizationCplAndOverBudgetFlag() {
        val healthy = BusinessCalculations.calculateCampaignMetrics(
            budgetPaise = 20_000_00L,
            actualSpendPaise = 12_000_00L,
            leadsGenerated = 15
        )
        assertEquals(60, healthy.budgetUtilizationPercent)
        assertEquals(800_00L, healthy.costPerLeadPaise)
        assertFalse(healthy.isOverBudget)

        val overBudget = BusinessCalculations.calculateCampaignMetrics(
            budgetPaise = 10_000_00L,
            actualSpendPaise = 12_500_00L,
            leadsGenerated = 0
        )
        assertEquals(125, overBudget.budgetUtilizationPercent)
        assertEquals(0L, overBudget.costPerLeadPaise)
        assertTrue(overBudget.isOverBudget)
    }

    @Test
    fun portfolioCaseStudyPdfHtml_enforcesClientApprovalGateAndEscapesHtml() {
        val company = CompanyEntity(id = "c1", name = "Apex & Labs", city = "Pune", country = "India")
        val unapproved = PortfolioCaseStudyEntity(
            companyId = "c1",
            projectName = "Confidential ERP",
            clientIndustry = "Manufacturing",
            techStack = "Kotlin, MySQL",
            summary = "Internal rollout",
            outcomeMetrics = "40% faster billing",
            clientApprovedForPublic = false
        )
        assertNull(
            "Unapproved portfolio item must never generate a public Case Study PDF",
            ApexPdfPrintEngine.buildPortfolioCaseStudyHtml(unapproved, company)
        )

        val approved = unapproved.copy(
            projectName = "Swift <Retail> POS",
            summary = "Built offline POS <script>alert(1)</script>",
            clientApprovedForPublic = true
        )
        val html = ApexPdfPrintEngine.buildPortfolioCaseStudyHtml(approved, company)
        assertNotNull(html)
        assertFalse(html!!.contains("<script>"))
        assertTrue(html.contains("Swift &lt;Retail&gt; POS"))
        assertTrue(html.contains("40% faster billing"))
        assertTrue(html.contains("CLIENT CASE STUDY"))
    }

    @Test
    fun deploymentsCsvAndMaintenanceAdvisory_formatAuditAndClientNotice() {
        val projects = listOf(ProjectEntity(id = "p1", companyId = "c1", clientId = "cl1", name = "FinTech, Portal"))
        val servers = listOf(ServerEntity(id = "s1", companyId = "c1", displayName = "Prod VPS 01", hostname = "10.0.0.5"))
        val deployments = listOf(
            DeploymentEntity(
                id = "d1",
                companyId = "c1",
                projectId = "p1",
                serverId = "s1",
                environment = "Production",
                branch = "release/v2.4",
                versionTag = "v2.4.1",
                backupVerified = true,
                rollbackVersion = "v2.4.0",
                status = "Completed",
                notes = "Zero-downtime deploy, DB migrated",
                deployedAt = 1_700_000_000_000L
            )
        )

        val csv = ApexExportEngine.buildDeploymentsCsv(deployments, projects, servers)
        assertTrue(csv.contains("DeployedAtUTC,ProjectName,ServerName,Environment,Branch,VersionTag,BackupVerified,RollbackVersion,Status,Notes"))
        assertTrue(csv.contains(",\"FinTech, Portal\",Prod VPS 01,Production,release/v2.4,v2.4.1,Yes,v2.4.0,Completed,\"Zero-downtime deploy, DB migrated\""))

        val window = MaintenanceWindowEntity(
            companyId = "c1",
            monitorId = "m1",
            title = "MySQL 8.4 Minor Upgrade",
            startWindow = "15-12-2026 02:00 IST",
            endWindow = "15-12-2026 03:00 IST",
            reason = "Security patch & index optimization",
            suppressAlerts = true,
            status = "Scheduled"
        )
        val notice = ApexExportEngine.buildMaintenanceAdvisoryText(window, "Production API", "Apex Studio")
        assertTrue(notice.contains("PLANNED MAINTENANCE ADVISORY — Apex Studio"))
        assertTrue(notice.contains("Affected Service: Production API"))
        assertTrue(notice.contains("15-12-2026 02:00 IST to 15-12-2026 03:00 IST"))
        assertTrue(notice.contains("Temporarily suppressed"))
    }

    @Test
    fun devKitSqlInspector_formatsClausesAndFlagsUnsafeProductionStatements() {
        val safeSelect = DevKitTools.formatAndInspectSql(
            "select id, total_paise from invoices where status = 'Paid' order by created_at desc limit 20"
        )
        assertEquals("SELECT", safeSelect.statementType)
        assertTrue(safeSelect.formattedSql.contains("SELECT id, total_paise\nFROM invoices\nWHERE status = 'Paid'\nORDER BY created_at desc\nLIMIT 20"))
        assertTrue("Safe bounded SELECT should produce zero warnings", safeSelect.warnings.isEmpty())

        val unsafeDelete = DevKitTools.formatAndInspectSql("delete from clients")
        assertEquals("DELETE", unsafeDelete.statementType)
        assertTrue(unsafeDelete.warnings.any { it.contains("CRITICAL") && it.contains("no WHERE clause") })

        val dropStmt = DevKitTools.formatAndInspectSql("drop table invoices;")
        assertEquals("DESTRUCTIVE DDL", dropStmt.statementType)
        assertTrue(dropStmt.warnings.any { it.contains("DESTRUCTIVE") })

        val selectStar = DevKitTools.formatAndInspectSql("select * from projects")
        assertTrue(selectStar.warnings.any { it.contains("SELECT *") })
        assertTrue(selectStar.warnings.any { it.contains("LIMIT") })
    }
}
