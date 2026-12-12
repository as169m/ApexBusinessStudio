package com.example

import com.example.core.BusinessCalculations
import com.example.core.ForecastScenario
import com.example.data.network.LiveNetworkTools
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ApexBusinessTests {

    @Test
    fun indianGst_cgstSgstEvenAndOddPaiseSplit() {
        val even = BusinessCalculations.calculateIndianGst(
            subtotalPaise = 10000_00L,
            gstRatePercent = 18,
            gstType = "CGST+SGST"
        )
        assertEquals(10000_00L, even.taxablePaise)
        assertEquals(900_00L, even.cgstPaise)
        assertEquals(900_00L, even.sgstPaise)
        assertEquals(0L, even.igstPaise)
        assertEquals(1800_00L, even.totalTaxPaise)
        assertEquals(11800_00L, even.grandTotalPaise)

        // Odd total tax paise: 555 * 18 / 100 = 99 paise -> CGST 49, SGST 50 (sum = 99)
        val odd = BusinessCalculations.calculateIndianGst(
            subtotalPaise = 555L,
            gstRatePercent = 18,
            gstType = "CGST+SGST"
        )
        assertEquals(99L, odd.totalTaxPaise)
        assertEquals(49L, odd.cgstPaise)
        assertEquals(50L, odd.sgstPaise)
        assertEquals(odd.totalTaxPaise, odd.cgstPaise + odd.sgstPaise)
        assertEquals(654L, odd.grandTotalPaise)
    }

    @Test
    fun indianGst_igstDiscountCappingAndExempt() {
        val igst = BusinessCalculations.calculateIndianGst(
            subtotalPaise = 50000_00L,
            discountPaise = 10000_00L,
            gstRatePercent = 18,
            gstType = "IGST"
        )
        assertEquals(40000_00L, igst.taxablePaise)
        assertEquals(0L, igst.cgstPaise)
        assertEquals(0L, igst.sgstPaise)
        assertEquals(7200_00L, igst.igstPaise)
        assertEquals(47200_00L, igst.grandTotalPaise)

        val capped = BusinessCalculations.calculateIndianGst(
            subtotalPaise = 1000_00L,
            discountPaise = 9999_00L,
            gstRatePercent = 18
        )
        assertEquals(0L, capped.taxablePaise)
        assertEquals(0L, capped.grandTotalPaise)

        val exempt = BusinessCalculations.calculateIndianGst(
            subtotalPaise = 25000_00L,
            gstRatePercent = 18,
            isExempt = true
        )
        assertEquals(0L, exempt.totalTaxPaise)
        assertEquals(25000_00L, exempt.grandTotalPaise)
    }

    @Test
    fun projectProfitability_computesScopeLaborAndRealizedRate() {
        val prof = BusinessCalculations.calculateProjectProfitability(
            baseContractPaise = 200000_00L,
            approvedChangeRequestsPaise = 50000_00L,
            invoicedPaise = 200000_00L,
            cashCollectedPaise = 150000_00L,
            directExpensesPaise = 20000_00L,
            totalLoggedHours = 50.0,
            internalHourlyCostPaise = 1500_00L
        )
        assertEquals(250000_00L, prof.totalApprovedScopePaise)
        assertEquals(75000_00L, prof.internalLaborCostPaise)
        assertEquals(95000_00L, prof.totalCostPaise)
        assertEquals(130000_00L, prof.grossCashContributionPaise)
        assertEquals(55000_00L, prof.economicContributionPaise)
        assertEquals(3000_00L, prof.effectiveHourlyRatePaise)
    }

    @Test
    fun receivablesAging_partitionsAllFiveBucketsDeterministically() {
        val fmt = SimpleDateFormat("dd-MM-yyyy", Locale.US)
        val refMs = fmt.parse("15-06-2026")!!.time
        val dayMs = 24L * 60L * 60L * 1000L

        val invoices = listOf(
            1000_00L to fmt.format(Date(refMs + 10 * dayMs)),  // Not due
            2000_00L to fmt.format(Date(refMs - 15 * dayMs)),  // 1-30 days
            3000_00L to fmt.format(Date(refMs - 45 * dayMs)),  // 31-60 days
            4000_00L to fmt.format(Date(refMs - 75 * dayMs)),  // 61-90 days
            5000_00L to fmt.format(Date(refMs - 120 * dayMs))  // 90+ days
        )
        val aging = BusinessCalculations.calculateReceivablesAging(invoices, referenceTimeMs = refMs)
        assertEquals(1000_00L, aging.notDuePaise)
        assertEquals(2000_00L, aging.days1To30Paise)
        assertEquals(3000_00L, aging.days31To60Paise)
        assertEquals(4000_00L, aging.days61To90Paise)
        assertEquals(5000_00L, aging.over90DaysPaise)
        assertEquals(15000_00L, aging.totalPaise)
    }

    @Test
    fun cashFlowForecast_ordersConservativeExpectedOptimistic() {
        val conservative = BusinessCalculations.calculateCashFlowForecast(
            scenario = ForecastScenario.CONSERVATIVE,
            horizonDays = 30,
            currentCashSurplusPaise = 100000_00L,
            outstandingReceivablesPaise = 100000_00L,
            weightedPipelinePaise = 80000_00L,
            upcomingRenewalsPaise = 10000_00L,
            monthlyRecurringExpensesPaise = 20000_00L
        )
        val expected = BusinessCalculations.calculateCashFlowForecast(
            scenario = ForecastScenario.EXPECTED,
            horizonDays = 30,
            currentCashSurplusPaise = 100000_00L,
            outstandingReceivablesPaise = 100000_00L,
            weightedPipelinePaise = 80000_00L,
            upcomingRenewalsPaise = 10000_00L,
            monthlyRecurringExpensesPaise = 20000_00L
        )
        val optimistic = BusinessCalculations.calculateCashFlowForecast(
            scenario = ForecastScenario.OPTIMISTIC,
            horizonDays = 30,
            currentCashSurplusPaise = 100000_00L,
            outstandingReceivablesPaise = 100000_00L,
            weightedPipelinePaise = 80000_00L,
            upcomingRenewalsPaise = 10000_00L,
            monthlyRecurringExpensesPaise = 20000_00L
        )

        assertEquals(135000_00L, conservative.projectedEndingCashPaise)
        assertEquals(175000_00L, expected.projectedEndingCashPaise)
        assertEquals(210000_00L, optimistic.projectedEndingCashPaise)
        assertTrue(conservative.projectedEndingCashPaise < expected.projectedEndingCashPaise)
        assertTrue(expected.projectedEndingCashPaise < optimistic.projectedEndingCashPaise)
    }

    @Test
    fun durationFormatter_formatsHoursMinutesSeconds() {
        assertEquals("00:00:00", BusinessCalculations.formatDurationHms(0))
        assertEquals("01:02:05", BusinessCalculations.formatDurationHms(3725))
    }

    @Test
    fun ssrfGuard_blocksLocalhostPrivateIpsAndUnsupportedSchemes() {
        val blockedUrls = listOf(
            "http://localhost:8080/health",
            "http://127.0.0.1/admin",
            "http://169.254.169.254/latest/meta-data/",
            "http://10.0.0.1/internal",
            "http://192.168.1.10/router",
            "http://service.internal/api",
            "http://printer.local/status",
            "file:///etc/passwd",
            "ftp://example.com/file"
        )
        blockedUrls.forEach { url ->
            val err = LiveNetworkTools.validatePublicHttpUrl(url)
            assertNotNull("Expected SSRF guard to block $url", err)
        }
    }
}
