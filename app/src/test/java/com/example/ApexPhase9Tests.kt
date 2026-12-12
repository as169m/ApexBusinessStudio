package com.example

import com.example.core.ApexExportEngine
import com.example.core.BusinessCalculations
import com.example.core.DevKitTools
import com.example.data.local.ActivityLogEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApexPhase9Tests {

    @Test
    fun businessHealthScore_scoresExcellentAndDegradesDeterministicallyOnRisk() {
        val optimal = BusinessCalculations.calculateBusinessHealthScore(
            totalInvoicedPaise = 100_000_00L,
            cashReceivedPaise = 100_000_00L,
            cashSurplusPaise = 40_000_00L,
            openBugsCount = 0,
            activeProjectsCount = 3,
            monitorsTotal = 4,
            monitorsUp = 4,
            openIncidentsCount = 0,
            hasVerifiedRestoreBackup = true,
            openTicketsCount = 0,
            activeContractsOrLeadsCount = 4
        )
        assertEquals(100, optimal.totalScore)
        assertEquals("Excellent", optimal.gradeLabel)
        assertEquals(25, optimal.cashScore)
        assertEquals(25, optimal.deliveryScore)
        assertEquals(25, optimal.infraScore)
        assertEquals(25, optimal.supportSalesScore)

        val stressed = BusinessCalculations.calculateBusinessHealthScore(
            totalInvoicedPaise = 100_000_00L,
            cashReceivedPaise = 10_000_00L,
            cashSurplusPaise = -25_000_00L,
            openBugsCount = 6,
            activeProjectsCount = 1,
            monitorsTotal = 4,
            monitorsUp = 1,
            openIncidentsCount = 3,
            hasVerifiedRestoreBackup = false,
            openTicketsCount = 5,
            activeContractsOrLeadsCount = 0
        )
        assertTrue("Stressed workspace score should be below 50, got ${stressed.totalScore}", stressed.totalScore < 50)
        assertEquals("Critical", stressed.gradeLabel)
    }

    @Test
    fun devKitTools_explainsValidCronAndRejectsMalformedExpressions() {
        val every5 = DevKitTools.explainCronExpression("*/5 * * * *")
        assertTrue(every5.isValid)
        assertEquals("Runs every 5 minutes.", every5.summary)

        val daily = DevKitTools.explainCronExpression("0 2 * * *")
        assertTrue(daily.isValid)
        assertEquals("Runs daily at 02:00.", daily.summary)

        val weekly = DevKitTools.explainCronExpression("30 3 * * 0")
        assertTrue(weekly.isValid)
        assertEquals("Runs at 03:30 on weekday(s) Sun.", weekly.summary)

        val wrongFieldCount = DevKitTools.explainCronExpression("0 2 * *")
        assertFalse(wrongFieldCount.isValid)
        assertNotNull(wrongFieldCount.error)

        val outOfRangeHour = DevKitTools.explainCronExpression("0 25 * * *")
        assertFalse(outOfRangeHour.isValid)
        assertTrue(outOfRangeHour.error!!.contains("Hour"))

        assertTrue("Starter templates should be bundled", DevKitTools.codeTemplates.size >= 5)
        assertTrue(DevKitTools.codeTemplates.any { it.language == "PHP" && it.content.contains("json_encode") })
    }

    @Test
    fun auditLogCsv_formatsUtcTimestampAndEscapesCommas() {
        val logs = listOf(
            ActivityLogEntity(
                id = "log-1",
                companyId = "c1",
                module = "Finance",
                entityTitle = "APS/2026-27/0001",
                actionSummary = "Issued invoice, GST 18%, CGST+SGST",
                timestamp = 1_700_000_000_000L
            )
        )
        val csv = ApexExportEngine.buildAuditLogCsv(logs)
        assertTrue(csv.contains("TimestampUTC,Module,EntityTitle,ActionSummary"))
        assertTrue(csv.contains(",Finance,APS/2026-27/0001,\"Issued invoice, GST 18%, CGST+SGST\""))
    }
}
