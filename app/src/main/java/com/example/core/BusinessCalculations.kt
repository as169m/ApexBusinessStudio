package com.example.core

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToLong

data class GstBreakdown(
    val taxablePaise: Long,
    val cgstPaise: Long,
    val sgstPaise: Long,
    val igstPaise: Long,
    val totalTaxPaise: Long,
    val grandTotalPaise: Long
)

data class ProjectProfitability(
    val baseContractPaise: Long,
    val approvedChangeRequestsPaise: Long,
    val totalApprovedScopePaise: Long,
    val invoicedPaise: Long,
    val cashCollectedPaise: Long,
    val directExpensesPaise: Long,
    val internalLaborCostPaise: Long,
    val totalCostPaise: Long,
    val grossCashContributionPaise: Long,
    val economicContributionPaise: Long,
    val totalLoggedHours: Double,
    val effectiveHourlyRatePaise: Long
)

data class ReceivablesAging(
    val notDuePaise: Long = 0L,
    val days1To30Paise: Long = 0L,
    val days31To60Paise: Long = 0L,
    val days61To90Paise: Long = 0L,
    val over90DaysPaise: Long = 0L
) {
    val totalPaise: Long
        get() = notDuePaise + days1To30Paise + days31To60Paise + days61To90Paise + over90DaysPaise
}

enum class ForecastScenario(val label: String, val collectionFactor: Double, val pipelineFactor: Double) {
    CONSERVATIVE("Conservative", 0.65, 0.0),
    EXPECTED("Expected", 0.85, 0.25),
    OPTIMISTIC("Optimistic", 1.0, 0.50)
}

data class CashFlowForecast(
    val scenario: ForecastScenario,
    val horizonDays: Int,
    val startingCashPaise: Long,
    val expectedCollectionsPaise: Long,
    val weightedPipelineInflowPaise: Long,
    val projectedOutflowsPaise: Long,
    val projectedEndingCashPaise: Long
)

data class QaSuiteSummary(
    val totalCases: Int = 0,
    val passedCount: Int = 0,
    val failedCount: Int = 0,
    val blockedCount: Int = 0,
    val untestedCount: Int = 0,
    val passRatePercent: Int = 0
)

data class SprintVelocitySummary(
    val completedSprintsCount: Int = 0,
    val totalPlannedPoints: Int = 0,
    val totalCompletedPoints: Int = 0,
    val averageVelocityPoints: Double = 0.0,
    val completionRatePercent: Int = 0
)

data class BackupReadinessSummary(
    val totalBackups: Int = 0,
    val verifiedCount: Int = 0,
    val restoreTestedCount: Int = 0,
    val failedCount: Int = 0,
    val hasVerifiedRestore: Boolean = false
)

enum class SlaState(val label: String) {
    ON_TRACK("SLA On Track"),
    AT_RISK("SLA At Risk"),
    BREACHED("SLA Breached"),
    MET("SLA Met")
}

data class TicketSlaSummary(
    val state: SlaState,
    val elapsedHours: Double,
    val remainingHours: Double,
    val statusText: String
)

data class IncidentReliabilitySummary(
    val totalIncidents: Int = 0,
    val openCount: Int = 0,
    val resolvedCount: Int = 0,
    val averageMttrMinutes: Long = 0L,
    val mttrFormatted: String = "N/A"
)

data class BusinessHealthScore(
    val totalScore: Int,
    val gradeLabel: String,
    val cashScore: Int,
    val deliveryScore: Int,
    val infraScore: Int,
    val supportSalesScore: Int
)

enum class RenewalState(val label: String) {
    OVERDUE("Overdue"),
    DUE_SOON("Due Soon"),
    UPCOMING("Upcoming"),
    RENEWED("Renewed")
}

data class RenewalUrgency(
    val state: RenewalState,
    val daysRemaining: Int?,
    val statusText: String
)

data class CampaignMetrics(
    val budgetUtilizationPercent: Int,
    val costPerLeadPaise: Long,
    val isOverBudget: Boolean
)

object BusinessCalculations {

    fun calculateIndianGst(
        subtotalPaise: Long,
        discountPaise: Long = 0L,
        gstRatePercent: Int = 18,
        gstType: String = "CGST+SGST",
        isExempt: Boolean = false
    ): GstBreakdown {
        val safeSubtotal = max(0L, subtotalPaise)
        val safeDiscount = discountPaise.coerceIn(0L, safeSubtotal)
        val taxable = safeSubtotal - safeDiscount
        if (isExempt || gstRatePercent <= 0) {
            return GstBreakdown(taxable, 0L, 0L, 0L, 0L, taxable)
        }
        val totalTax = (taxable * gstRatePercent) / 100L
        return if (gstType.equals("IGST", ignoreCase = true)) {
            GstBreakdown(
                taxablePaise = taxable,
                cgstPaise = 0L,
                sgstPaise = 0L,
                igstPaise = totalTax,
                totalTaxPaise = totalTax,
                grandTotalPaise = taxable + totalTax
            )
        } else {
            val cgst = totalTax / 2L
            val sgst = totalTax - cgst
            GstBreakdown(
                taxablePaise = taxable,
                cgstPaise = cgst,
                sgstPaise = sgst,
                igstPaise = 0L,
                totalTaxPaise = totalTax,
                grandTotalPaise = taxable + totalTax
            )
        }
    }

    fun calculateProjectProfitability(
        baseContractPaise: Long,
        approvedChangeRequestsPaise: Long,
        invoicedPaise: Long,
        cashCollectedPaise: Long,
        directExpensesPaise: Long,
        totalLoggedHours: Double,
        internalHourlyCostPaise: Long = 1500_00L
    ): ProjectProfitability {
        val totalScope = baseContractPaise + approvedChangeRequestsPaise
        val laborCost = (totalLoggedHours * internalHourlyCostPaise).roundToLong().coerceAtLeast(0L)
        val totalCost = directExpensesPaise + laborCost
        val grossCash = cashCollectedPaise - directExpensesPaise
        val economic = cashCollectedPaise - totalCost
        val effectiveHourly = if (totalLoggedHours > 0.0) {
            (cashCollectedPaise / totalLoggedHours).roundToLong()
        } else {
            0L
        }
        return ProjectProfitability(
            baseContractPaise = baseContractPaise,
            approvedChangeRequestsPaise = approvedChangeRequestsPaise,
            totalApprovedScopePaise = totalScope,
            invoicedPaise = invoicedPaise,
            cashCollectedPaise = cashCollectedPaise,
            directExpensesPaise = directExpensesPaise,
            internalLaborCostPaise = laborCost,
            totalCostPaise = totalCost,
            grossCashContributionPaise = grossCash,
            economicContributionPaise = economic,
            totalLoggedHours = totalLoggedHours,
            effectiveHourlyRatePaise = effectiveHourly
        )
    }

    fun calculateReceivablesAging(
        invoicesWithDueDates: List<Pair<Long, String>>,
        referenceTimeMs: Long = System.currentTimeMillis()
    ): ReceivablesAging {
        val fmt = SimpleDateFormat("dd-MM-yyyy", Locale.US)
        var notDue = 0L
        var d1To30 = 0L
        var d31To60 = 0L
        var d61To90 = 0L
        var over90 = 0L

        invoicesWithDueDates.forEach { (outstandingPaise, dueDateStr) ->
            if (outstandingPaise <= 0L) return@forEach
            val parsed = runCatching { fmt.parse(dueDateStr)?.time }.getOrNull()
            if (parsed == null || parsed >= referenceTimeMs) {
                notDue += outstandingPaise
            } else {
                val daysOverdue = ((referenceTimeMs - parsed) / (1000L * 60 * 60 * 24)).toInt()
                when {
                    daysOverdue <= 0 -> notDue += outstandingPaise
                    daysOverdue <= 30 -> d1To30 += outstandingPaise
                    daysOverdue <= 60 -> d31To60 += outstandingPaise
                    daysOverdue <= 90 -> d61To90 += outstandingPaise
                    else -> over90 += outstandingPaise
                }
            }
        }
        return ReceivablesAging(notDue, d1To30, d31To60, d61To90, over90)
    }

    fun calculateCashFlowForecast(
        scenario: ForecastScenario,
        horizonDays: Int,
        currentCashSurplusPaise: Long,
        outstandingReceivablesPaise: Long,
        weightedPipelinePaise: Long,
        upcomingRenewalsPaise: Long,
        monthlyRecurringExpensesPaise: Long
    ): CashFlowForecast {
        val months = (horizonDays / 30.0).coerceAtLeast(1.0)
        val expectedCollections = (outstandingReceivablesPaise * scenario.collectionFactor).roundToLong()
        val pipelineInflow = (weightedPipelinePaise * scenario.pipelineFactor).roundToLong()
        val outflows = upcomingRenewalsPaise + (monthlyRecurringExpensesPaise * months).roundToLong()
        val ending = currentCashSurplusPaise + expectedCollections + pipelineInflow - outflows
        return CashFlowForecast(
            scenario = scenario,
            horizonDays = horizonDays,
            startingCashPaise = currentCashSurplusPaise,
            expectedCollectionsPaise = expectedCollections,
            weightedPipelineInflowPaise = pipelineInflow,
            projectedOutflowsPaise = outflows,
            projectedEndingCashPaise = ending
        )
    }

    fun formatDurationHms(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val h = safe / 3600
        val m = (safe % 3600) / 60
        val s = safe % 60
        return String.format(Locale.US, "%02d:%02d:%02d", h, m, s)
    }

    fun calculateQaSummary(statuses: List<String>): QaSuiteSummary {
        if (statuses.isEmpty()) return QaSuiteSummary()
        val passed = statuses.count { it.equals("Passed", ignoreCase = true) }
        val failed = statuses.count { it.equals("Failed", ignoreCase = true) }
        val blocked = statuses.count { it.equals("Blocked", ignoreCase = true) }
        val untested = statuses.size - passed - failed - blocked
        val executed = passed + failed + blocked
        val passRate = if (executed > 0) ((passed * 100.0) / executed).roundToLong().toInt() else 0
        return QaSuiteSummary(
            totalCases = statuses.size,
            passedCount = passed,
            failedCount = failed,
            blockedCount = blocked,
            untestedCount = untested.coerceAtLeast(0),
            passRatePercent = passRate
        )
    }

    /**
     * Computes historical sprint velocity purely in story points from completed sprints.
     * Deliberately never converts story points to fixed hours.
     */
    fun calculateSprintVelocity(sprints: List<Triple<String, Int, Int>>): SprintVelocitySummary {
        // Triple(status, plannedPoints, completedPoints)
        val totalPlanned = sprints.sumOf { it.second.coerceAtLeast(0) }
        val totalCompleted = sprints.sumOf { it.third.coerceAtLeast(0) }
        val completedSprints = sprints.filter { it.first.equals("Completed", ignoreCase = true) }
        val avgVelocity = if (completedSprints.isNotEmpty()) {
            completedSprints.sumOf { it.third.coerceAtLeast(0) }.toDouble() / completedSprints.size
        } else {
            0.0
        }
        val completionPct = if (totalPlanned > 0) {
            ((totalCompleted * 100.0) / totalPlanned).roundToLong().toInt().coerceIn(0, 100)
        } else {
            0
        }
        return SprintVelocitySummary(
            completedSprintsCount = completedSprints.size,
            totalPlannedPoints = totalPlanned,
            totalCompletedPoints = totalCompleted,
            averageVelocityPoints = avgVelocity,
            completionRatePercent = completionPct
        )
    }

    /**
     * Evaluates backup ledger health. A backup is only considered production-ready
     * if verificationStatus == "Verified" AND restoreTested == true.
     */
    fun calculateBackupReadiness(backups: List<Pair<String, Boolean>>): BackupReadinessSummary {
        // Pair(verificationStatus, restoreTested)
        val verified = backups.count { it.first.equals("Verified", ignoreCase = true) }
        val failed = backups.count { it.first.equals("Failed", ignoreCase = true) }
        val restoreTested = backups.count { it.first.equals("Verified", ignoreCase = true) && it.second }
        return BackupReadinessSummary(
            totalBackups = backups.size,
            verifiedCount = verified,
            restoreTestedCount = restoreTested,
            failedCount = failed,
            hasVerifiedRestore = restoreTested > 0
        )
    }

    /**
     * Computes deterministic Support Ticket SLA countdown / breach state from createdAt and slaHours.
     */
    fun calculateTicketSlaStatus(
        createdAtMs: Long,
        slaHours: Int,
        ticketStatus: String,
        nowMs: Long = System.currentTimeMillis()
    ): TicketSlaSummary {
        val safeSla = slaHours.coerceAtLeast(1)
        val elapsedHours = ((nowMs - createdAtMs).coerceAtLeast(0L)) / (1000.0 * 60.0 * 60.0)
        if (ticketStatus.equals("Resolved", ignoreCase = true) || ticketStatus.equals("Closed", ignoreCase = true)) {
            return TicketSlaSummary(
                state = SlaState.MET,
                elapsedHours = elapsedHours,
                remainingHours = (safeSla - elapsedHours).coerceAtLeast(0.0),
                statusText = "Resolved (${safeSla}h SLA)"
            )
        }
        val remaining = safeSla - elapsedHours
        return when {
            remaining <= 0.0 -> {
                val overdue = -remaining
                TicketSlaSummary(
                    state = SlaState.BREACHED,
                    elapsedHours = elapsedHours,
                    remainingHours = 0.0,
                    statusText = "Breached by ${"%.1f".format(Locale.US, overdue)}h"
                )
            }
            remaining <= (safeSla * 0.25) -> {
                TicketSlaSummary(
                    state = SlaState.AT_RISK,
                    elapsedHours = elapsedHours,
                    remainingHours = remaining,
                    statusText = "${"%.1f".format(Locale.US, remaining)}h left (At Risk)"
                )
            }
            else -> {
                TicketSlaSummary(
                    state = SlaState.ON_TRACK,
                    elapsedHours = elapsedHours,
                    remainingHours = remaining,
                    statusText = "${"%.1f".format(Locale.US, remaining)}h remaining"
                )
            }
        }
    }

    /**
     * Computes deterministic Incident Reliability & Mean Time To Resolve (MTTR)
     * strictly from real recorded detectedAt and resolvedAt timestamps.
     */
    fun calculateIncidentMetrics(
        incidents: List<Triple<String, Long, Long?>>
    ): IncidentReliabilitySummary {
        // Triple(status, detectedAtMs, resolvedAtMs)
        if (incidents.isEmpty()) return IncidentReliabilitySummary()
        val resolvedDurationsMin = incidents.mapNotNull { (status, detectedAt, resolvedAt) ->
            val isResolved = status.equals("Resolved", ignoreCase = true) || status.equals("Closed", ignoreCase = true)
            if (isResolved && resolvedAt != null && resolvedAt >= detectedAt) {
                (resolvedAt - detectedAt) / 60_000L
            } else {
                null
            }
        }
        val resolvedCount = incidents.count {
            it.first.equals("Resolved", ignoreCase = true) || it.first.equals("Closed", ignoreCase = true)
        }
        val openCount = incidents.size - resolvedCount
        val avgMin = if (resolvedDurationsMin.isNotEmpty()) {
            resolvedDurationsMin.sum() / resolvedDurationsMin.size
        } else {
            0L
        }
        val formatted = when {
            resolvedDurationsMin.isEmpty() -> "N/A"
            avgMin >= 60L -> "${avgMin / 60L}h ${avgMin % 60L}m"
            else -> "${avgMin}m"
        }
        return IncidentReliabilitySummary(
            totalIncidents = incidents.size,
            openCount = openCount,
            resolvedCount = resolvedCount,
            averageMttrMinutes = avgMin,
            mttrFormatted = formatted
        )
    }

    /**
     * Computes a deterministic 0-100 operational Business Health Score across 4 equal 25-point
     * pillars strictly from live Room ledger values (zero fabricated numbers).
     */
    fun calculateBusinessHealthScore(
        totalInvoicedPaise: Long,
        cashReceivedPaise: Long,
        cashSurplusPaise: Long,
        openBugsCount: Int,
        activeProjectsCount: Int,
        monitorsTotal: Int,
        monitorsUp: Int,
        openIncidentsCount: Int,
        hasVerifiedRestoreBackup: Boolean,
        openTicketsCount: Int,
        activeContractsOrLeadsCount: Int
    ): BusinessHealthScore {
        // 1. Cash & Collections (0..25)
        val cashScore = when {
            totalInvoicedPaise <= 0L -> if (cashSurplusPaise >= 0L) 20 else 10
            else -> {
                val collectionRatio = (cashReceivedPaise.toDouble() / totalInvoicedPaise.toDouble()).coerceIn(0.0, 1.0)
                val base = (collectionRatio * 18.0).roundToLong().toInt()
                val surplusBonus = if (cashSurplusPaise >= 0L) 7 else 0
                (base + surplusBonus).coerceIn(0, 25)
            }
        }

        // 2. Delivery & Quality (0..25)
        val deliveryScore = (25 - (openBugsCount * 3).coerceAtMost(15) - if (activeProjectsCount == 0 && openBugsCount > 0) 5 else 0)
            .coerceIn(0, 25)

        // 3. Infrastructure & Backup Readiness (0..25)
        val monitorPart = if (monitorsTotal <= 0) 12 else ((monitorsUp.toDouble() / monitorsTotal.toDouble()) * 14.0).roundToLong().toInt()
        val incidentPenalty = (openIncidentsCount * 4).coerceAtMost(10)
        val backupBonus = if (hasVerifiedRestoreBackup) 11 else 5
        val infraScore = (monitorPart + backupBonus - incidentPenalty).coerceIn(0, 25)

        // 4. Support SLA & Pipeline Momentum (0..25)
        val ticketPenalty = (openTicketsCount * 3).coerceAtMost(12)
        val growthBonus = if (activeContractsOrLeadsCount > 0) 5 else 0
        val supportSalesScore = (20 + growthBonus - ticketPenalty).coerceIn(0, 25)

        val total = (cashScore + deliveryScore + infraScore + supportSalesScore).coerceIn(0, 100)
        val grade = when {
            total >= 85 -> "Excellent"
            total >= 70 -> "Healthy"
            total >= 50 -> "Needs Attention"
            else -> "Critical"
        }
        return BusinessHealthScore(
            totalScore = total,
            gradeLabel = grade,
            cashScore = cashScore,
            deliveryScore = deliveryScore,
            infraScore = infraScore,
            supportSalesScore = supportSalesScore
        )
    }

    /**
     * Evaluates days remaining and urgency status for domain/SSL/hosting/AMC renewals.
     */
    fun calculateRenewalUrgency(
        renewalDateStr: String,
        status: String,
        nowMs: Long = System.currentTimeMillis()
    ): RenewalUrgency {
        if (status.equals("Renewed", ignoreCase = true)) {
            return RenewalUrgency(
                state = RenewalState.RENEWED,
                daysRemaining = null,
                statusText = "Renewed"
            )
        }
        val fmt = SimpleDateFormat("dd-MM-yyyy", Locale.US).apply { isLenient = false }
        val dueMs = runCatching { fmt.parse(renewalDateStr.trim())?.time }.getOrNull()
            ?: return RenewalUrgency(RenewalState.UPCOMING, null, "Due $renewalDateStr")
        val dayMs = 1000L * 60L * 60L * 24L
        val diffDays = ((dueMs - nowMs) / dayMs).toInt()
        return when {
            dueMs < nowMs -> {
                val overdueDays = (((nowMs - dueMs) / dayMs).toInt()).coerceAtLeast(1)
                RenewalUrgency(
                    state = RenewalState.OVERDUE,
                    daysRemaining = -overdueDays,
                    statusText = "Overdue by ${overdueDays}d"
                )
            }
            diffDays <= 14 -> RenewalUrgency(
                state = RenewalState.DUE_SOON,
                daysRemaining = diffDays,
                statusText = if (diffDays == 0) "Due today" else "Due in ${diffDays}d"
            )
            else -> RenewalUrgency(
                state = RenewalState.UPCOMING,
                daysRemaining = diffDays,
                statusText = "In ${diffDays}d"
            )
        }
    }

    /**
     * Advances a dd-MM-yyyy renewal date by one billing cycle (Yearly / Quarterly / Monthly).
     */
    fun advanceRenewalDate(renewalDateStr: String, billingCycle: String): String {
        val fmt = SimpleDateFormat("dd-MM-yyyy", Locale.US).apply { isLenient = false }
        val parsed = runCatching { fmt.parse(renewalDateStr.trim()) }.getOrNull() ?: return renewalDateStr
        val cal = Calendar.getInstance(Locale.US).apply { time = parsed }
        when {
            billingCycle.equals("Yearly", ignoreCase = true) || billingCycle.equals("Annual", ignoreCase = true) ->
                cal.add(Calendar.YEAR, 1)
            billingCycle.equals("Quarterly", ignoreCase = true) ->
                cal.add(Calendar.MONTH, 3)
            billingCycle.equals("Monthly", ignoreCase = true) ->
                cal.add(Calendar.MONTH, 1)
            else -> return renewalDateStr
        }
        return fmt.format(cal.time)
    }

    /**
     * Computes deterministic marketing campaign utilization and cost-per-lead (CPL)
     * strictly from actual recorded spend and attributed leads.
     */
    fun calculateCampaignMetrics(
        budgetPaise: Long,
        actualSpendPaise: Long,
        leadsGenerated: Int
    ): CampaignMetrics {
        val safeBudget = budgetPaise.coerceAtLeast(0L)
        val safeSpend = actualSpendPaise.coerceAtLeast(0L)
        val safeLeads = leadsGenerated.coerceAtLeast(0)
        val utilization = if (safeBudget > 0L) {
            ((safeSpend * 100.0) / safeBudget.toDouble()).roundToLong().toInt()
        } else {
            0
        }
        val cpl = if (safeLeads > 0) safeSpend / safeLeads else 0L
        return CampaignMetrics(
            budgetUtilizationPercent = utilization,
            costPerLeadPaise = cpl,
            isOverBudget = safeBudget > 0L && safeSpend > safeBudget
        )
    }
}

