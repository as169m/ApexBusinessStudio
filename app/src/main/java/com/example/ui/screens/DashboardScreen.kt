package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.automirrored.filled.TrendingUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.BusinessCalculations
import com.example.core.SlaState
import com.example.data.repository.formatInrFromPaise
import com.example.ui.components.*
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalApexColors
import com.example.viewmodel.ApexStudioUiState
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun DashboardScreen(
    state: ApexStudioUiState,
    onOpenCompanySwitcher: () -> Unit,
    onOpenSearchPalette: () -> Unit,
    onNavigateRoute: (String) -> Unit,
    onToggleMaskFinancials: (Boolean) -> Unit,
    onStopTimer: () -> Unit = {}
) {
    val apexColors = LocalApexColors.current
    val company = state.activeCompany
    val currency = company?.currency ?: "INR"
    val masked = state.settings.maskFinancials
    val m = state.metrics

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(
                        apexColors.cyanAccent.copy(alpha = 0.08f),
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.background
                    )
                )
            ),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Executive Top Bar with Company Switcher + Search/Command Palette
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(onClick = onOpenCompanySwitcher)
                        .padding(vertical = 4.dp)
                        .testTag("company_switcher_button"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.linearGradient(listOf(apexColors.cyanAccent, apexColors.violetAccent))
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = (company?.brandName?.take(2) ?: "AP").uppercase(),
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = company?.name ?: "Apex Business Studio",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onBackground,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Icon(
                                Icons.Default.KeyboardArrowDown,
                                contentDescription = "Switch Company",
                                tint = apexColors.cyanAccent,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                        Text(
                            text = "${state.settings.userRole} • FY ${company?.financialYear ?: "2026-27"} • ${currency}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                IconButton(
                    onClick = { onToggleMaskFinancials(!masked) },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("toggle_privacy_button")
                ) {
                    Icon(
                        imageVector = if (masked) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                        contentDescription = if (masked) "Show financial figures" else "Mask financial figures",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                IconButton(
                    onClick = onOpenSearchPalette,
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("command_palette_button")
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "Universal Search & Command Palette",
                        tint = apexColors.cyanAccent
                    )
                }
            }
        }

        // Live Active Work Timer Banner (if running)
        state.activeTimer?.let { timer ->
            item {
                ApexSurfaceCard(
                    accentBorder = apexColors.cyanAccent,
                    modifier = Modifier.fillMaxWidth().testTag("dashboard_active_timer_banner")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "LIVE TIMER • ${timer.projectName}",
                                style = MaterialTheme.typography.labelMedium,
                                color = apexColors.cyanAccent
                            )
                            Text(
                                text = BusinessCalculations.formatDurationHms(timer.elapsedSeconds),
                                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "${timer.workCategory} • ${timer.description}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Button(onClick = onStopTimer) {
                            Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Stop & Save")
                        }
                    }
                }
            }
        }

        // Daily Business Briefing & Apex AI Hero Card
        val backupReadiness = BusinessCalculations.calculateBackupReadiness(
            state.serverBackups.map { it.verificationStatus to it.restoreTested }
        )
        val healthScore = BusinessCalculations.calculateBusinessHealthScore(
            totalInvoicedPaise = m.totalInvoicedPaise,
            cashReceivedPaise = m.cashReceivedPaise,
            cashSurplusPaise = m.cashSurplusPaise,
            openBugsCount = m.openBugs,
            activeProjectsCount = m.activeProjects,
            monitorsTotal = m.monitorsCount,
            monitorsUp = m.monitorsUpCount,
            openIncidentsCount = m.openIncidentsCount,
            hasVerifiedRestoreBackup = backupReadiness.hasVerifiedRestore,
            openTicketsCount = m.openTicketsCount,
            activeContractsOrLeadsCount = m.activeContractsCount + m.openLeads
        )
        val healthAccent = when {
            healthScore.totalScore >= 85 -> apexColors.success
            healthScore.totalScore >= 70 -> apexColors.cyanAccent
            healthScore.totalScore >= 50 -> apexColors.warning
            else -> apexColors.error
        }

        item {
            ApexSurfaceCard(
                onClick = { onNavigateRoute("ai_assistant") },
                accentBorder = apexColors.violetAccent.copy(alpha = 0.45f),
                modifier = Modifier.fillMaxWidth().testTag("dashboard_ai_briefing_card")
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(38.dp)
                                .clip(CircleShape)
                                .background(apexColors.violetAccent.copy(alpha = 0.2f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Default.AutoAwesome,
                                contentDescription = "Apex AI Assistant",
                                tint = apexColors.violetAccent
                            )
                        }
                        Column {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = "Apex AI Executive Briefing",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                ApexStatusChip("Health ${healthScore.totalScore}", healthAccent)
                            }
                            Text(
                                text = "${m.pendingFollowUps} follow-ups • ${m.openBugs} open bugs • ${m.openIncidentsCount} active incidents",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Icon(
                        Icons.Default.ChevronRight,
                        contentDescription = "Open AI Assistant",
                        tint = apexColors.cyanAccent
                    )
                }
            }
        }

        // Live Action Center (only rendered when real operational items need attention)
        val unverifiedBackupsCount = state.serverBackups.count { it.verificationStatus != "Verified" }
        val slaAlertTicketsCount = state.supportTickets.count { tkt ->
            if (tkt.status in listOf("Resolved", "Closed")) false else {
                val sla = BusinessCalculations.calculateTicketSlaStatus(tkt.createdAt, tkt.slaHours, tkt.status)
                sla.state == SlaState.BREACHED || sla.state == SlaState.AT_RISK
            }
        }
        val overdueReceivablesPaise = (m.receivablesAging.totalPaise - m.receivablesAging.notDuePaise).coerceAtLeast(0L)
        val hasActionItems = m.monitorsDownCount > 0 ||
            m.openIncidentsCount > 0 ||
            slaAlertTicketsCount > 0 ||
            m.outstandingReceivablesPaise > 0 ||
            m.upcomingRenewalsCount > 0 ||
            unverifiedBackupsCount > 0

        if (hasActionItems) {
            item {
                ApexSurfaceCard(
                    accentBorder = if (m.monitorsDownCount > 0 || m.openIncidentsCount > 0 || slaAlertTicketsCount > 0) {
                        apexColors.error.copy(alpha = 0.5f)
                    } else {
                        apexColors.warning.copy(alpha = 0.45f)
                    },
                    modifier = Modifier.fillMaxWidth().testTag("dashboard_live_action_center")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                Icons.Default.NotificationImportant,
                                contentDescription = null,
                                tint = if (m.monitorsDownCount > 0 || m.openIncidentsCount > 0) apexColors.error else apexColors.warning,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = "Live Action Center",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        ApexStatusChip("Needs Attention", apexColors.warning)
                    }
                    Spacer(Modifier.height(8.dp))
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        if (m.monitorsDownCount > 0 || m.openIncidentsCount > 0) {
                            ActionCenterRow(
                                label = "${m.monitorsDownCount} monitor(s) DOWN • ${m.openIncidentsCount} open incident(s)",
                                actionLabel = "Inspect",
                                accent = apexColors.error,
                                testTag = "action_center_monitors",
                                onClick = { onNavigateRoute("website_monitor") }
                            )
                        }
                        if (slaAlertTicketsCount > 0) {
                            ActionCenterRow(
                                label = "$slaAlertTicketsCount support ticket(s) SLA breached or at risk",
                                actionLabel = "Respond",
                                accent = apexColors.error,
                                testTag = "action_center_sla",
                                onClick = { onNavigateRoute("support_desk") }
                            )
                        }
                        if (m.outstandingReceivablesPaise > 0) {
                            val overdueSuffix = if (overdueReceivablesPaise > 0L) {
                                " (${formatInrFromPaise(overdueReceivablesPaise, currency, masked)} overdue)"
                            } else ""
                            ActionCenterRow(
                                label = "Unpaid receivables: ${formatInrFromPaise(m.outstandingReceivablesPaise, currency, masked)}$overdueSuffix",
                                actionLabel = "Collect",
                                accent = if (overdueReceivablesPaise > 0L) apexColors.error else apexColors.warning,
                                testTag = "action_center_receivables",
                                onClick = { onNavigateRoute("business_hub") }
                            )
                        }
                        if (m.upcomingRenewalsCount > 0) {
                            ActionCenterRow(
                                label = "${m.upcomingRenewalsCount} upcoming domain/hosting renewal(s)",
                                actionLabel = "Review",
                                accent = apexColors.cyanAccent,
                                testTag = "action_center_renewals",
                                onClick = { onNavigateRoute("business_hub") }
                            )
                        }
                        if (unverifiedBackupsCount > 0) {
                            ActionCenterRow(
                                label = "$unverifiedBackupsCount server backup(s) pending verification",
                                actionLabel = "Verify",
                                accent = apexColors.violetAccent,
                                testTag = "action_center_backups",
                                onClick = { onNavigateRoute("server_manager") }
                            )
                        }
                    }
                }
            }
        }

        // Finance Snapshot (Cash vs Invoiced clearly separated)
        item {
            ApexSectionHeader(
                title = "Finance & Cash Flow",
                subtitle = "Authoritative Room ledger • Cash vs Invoiced",
                actionLabel = "Business Hub",
                onAction = { onNavigateRoute("business_hub") }
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ApexKpiCard(
                    label = "Cash Received",
                    value = formatInrFromPaise(m.cashReceivedPaise, currency, masked),
                    subtitle = "Invoiced: ${formatInrFromPaise(m.totalInvoicedPaise, currency, masked)}",
                    icon = Icons.Default.AccountBalanceWallet,
                    accentColor = apexColors.success,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigateRoute("business_hub") }
                )
                ApexKpiCard(
                    label = "Receivables",
                    value = formatInrFromPaise(m.outstandingReceivablesPaise, currency, masked),
                    subtitle = "Surplus: ${formatInrFromPaise(m.cashSurplusPaise, currency, masked)}",
                    icon = Icons.AutoMirrored.Filled.ReceiptLong,
                    accentColor = if (m.outstandingReceivablesPaise > 0) apexColors.warning else apexColors.cyanAccent,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigateRoute("business_hub") }
                )
            }
        }

        // Financial Distribution Canvas Chart
        item {
            ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                Text(
                    text = "Financial Breakdown (Actual Recorded)",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(Modifier.height(10.dp))
                ApexFinanceBarChart(
                    bars = listOf(
                        Triple("Invoiced Revenue (${formatInrFromPaise(m.totalInvoicedPaise, currency, masked)})", m.totalInvoicedPaise, apexColors.cyanAccent),
                        Triple("Cash Collected (${formatInrFromPaise(m.cashReceivedPaise, currency, masked)})", m.cashReceivedPaise, apexColors.success),
                        Triple("Business Expenses (${formatInrFromPaise(m.totalExpensesPaise, currency, masked)})", m.totalExpensesPaise, apexColors.error),
                        Triple("Weighted Sales Pipeline (${formatInrFromPaise(m.weightedPipelinePaise, currency, masked)})", m.weightedPipelinePaise, apexColors.violetAccent)
                    )
                )
            }
        }

        // Sales & Projects Grid
        item {
            ApexSectionHeader(
                title = "Sales & Delivery",
                subtitle = "CRM pipeline and active engineering",
                actionLabel = "CRM",
                onAction = { onNavigateRoute("clients") }
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ApexKpiCard(
                    label = "Weighted Pipeline",
                    value = formatInrFromPaise(m.weightedPipelinePaise, currency, masked),
                    subtitle = "${m.openLeads} open leads • ${m.pendingQuotations} quotes",
                    icon = Icons.AutoMirrored.Filled.TrendingUp,
                    accentColor = apexColors.violetAccent,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigateRoute("clients") }
                )
                ApexKpiCard(
                    label = "Active Projects",
                    value = "${m.activeProjects}",
                    subtitle = "${m.openTasks} tasks • ${m.openBugs} open bugs",
                    icon = Icons.Default.Workspaces,
                    accentColor = apexColors.cyanAccent,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigateRoute("projects") }
                )
            }
        }

        // Infrastructure, Website Monitor & Marketing Row
        item {
            ApexSectionHeader(
                title = "Infrastructure & Growth",
                subtitle = "Live website probes, servers & campaigns",
                actionLabel = "Monitor",
                onAction = { onNavigateRoute("website_monitor") }
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ApexKpiCard(
                    label = "Web Monitors",
                    value = "${m.monitorsUpCount}/${m.monitorsCount} UP",
                    subtitle = "${m.serversCount} servers • ${m.openIncidentsCount} incidents",
                    icon = Icons.Default.MonitorHeart,
                    accentColor = if (m.monitorsDownCount > 0) apexColors.error else apexColors.success,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigateRoute("website_monitor") }
                )
                ApexKpiCard(
                    label = "Marketing & Ops",
                    value = "${m.activeCampaignsCount} active",
                    subtitle = "${m.scheduledPostsCount} posts • ${m.upcomingRenewalsCount} renewals",
                    icon = Icons.Default.Campaign,
                    accentColor = apexColors.warning,
                    modifier = Modifier.weight(1f),
                    onClick = { onNavigateRoute("marketing") }
                )
            }
        }

        // Unified Activity Timeline
        item {
            ApexSectionHeader(
                title = "Unified Activity Timeline",
                subtitle = "${m.pendingSyncCount} local changes queued for backend sync"
            )
        }

        if (state.activityLogs.isEmpty()) {
            item {
                ApexEmptyState(
                    icon = Icons.Default.Timeline,
                    title = "No business activity recorded yet",
                    description = "Tap the center + Add button to create your first client, project, invoice, server, or website monitor."
                )
            }
        } else {
            items(state.activityLogs.take(8), key = { it.id }) { log ->
                val timeStr = remember(log.timestamp) {
                    SimpleDateFormat("dd MMM, HH:mm", Locale.US).format(Date(log.timestamp))
                }
                ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                ApexStatusChip(log.module, apexColors.cyanAccent)
                                Text(
                                    text = log.entityTitle,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = log.actionSummary,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Text(
                            text = timeStr,
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                            color = apexColors.textMuted
                        )
                    }
                }
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun ActionCenterRow(
    label: String,
    actionLabel: String,
    accent: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(accent.copy(alpha = 0.08f))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag(testTag),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "$actionLabel →",
            style = MaterialTheme.typography.labelMedium,
            color = accent,
            fontWeight = FontWeight.SemiBold
        )
    }
}

