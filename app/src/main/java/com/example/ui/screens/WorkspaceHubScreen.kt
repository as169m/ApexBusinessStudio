package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.BusinessCalculations
import com.example.ui.components.ApexModuleTopBar
import com.example.ui.components.ApexStatusChip
import com.example.ui.components.ApexSurfaceCard
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalApexColors
import com.example.viewmodel.ApexStudioUiState

private data class WorkspaceTile(
    val route: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accent: Color
)

@Composable
fun WorkspaceHubScreen(
    state: ApexStudioUiState,
    onNavigateRoute: (String) -> Unit
) {
    val apexColors = LocalApexColors.current
    val m = state.metrics
    var filterQuery by remember { mutableStateOf("") }

    val backupReadiness = remember(state.serverBackups) {
        BusinessCalculations.calculateBackupReadiness(
            state.serverBackups.map { it.verificationStatus to it.restoreTested }
        )
    }
    val health = remember(m, backupReadiness) {
        BusinessCalculations.calculateBusinessHealthScore(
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
    }
    val healthColor = when {
        health.totalScore >= 85 -> apexColors.success
        health.totalScore >= 70 -> apexColors.cyanAccent
        health.totalScore >= 50 -> apexColors.warning
        else -> apexColors.error
    }

    val tiles = listOf(
        WorkspaceTile("clients", "Apex CRM", "${m.totalClients} clients • ${m.openLeads} leads", Icons.Default.People, apexColors.cyanAccent),
        WorkspaceTile("projects", "Project Manager", "${m.activeProjects} active • ${m.openTasks} tasks", Icons.Default.Workspaces, apexColors.violetAccent),
        WorkspaceTile("invoice_studio", "Invoice Studio", "10 PDF templates • Wizard • Recurring", Icons.Default.Description, Color(0xFF2563EB)),
        WorkspaceTile("business_hub", "Business Hub", "${state.invoices.size} invoices • GST ledger", Icons.Default.AccountBalanceWallet, apexColors.success),
        WorkspaceTile("server_manager", "Server Manager", "${m.serversCount} servers • SSH library", Icons.Default.Dns, Color(0xFF38BDF8)),
        WorkspaceTile("website_monitor", "Website Monitor", "${m.monitorsUpCount}/${m.monitorsCount} UP • SSL probes", Icons.Default.MonitorHeart, if (m.monitorsDownCount > 0) apexColors.error else apexColors.success),
        WorkspaceTile("code_studio", "Code Studio", "${state.codeFiles.size} files • REST DevKit", Icons.Default.Code, Color(0xFFA78BFA)),
        WorkspaceTile("knowledge_base", "Knowledge Base", "${state.knowledgeArticles.size} guides & SOPs", Icons.AutoMirrored.Filled.MenuBook, Color(0xFF2DD4BF)),
        WorkspaceTile("marketing", "Marketing Studio", "${m.activeCampaignsCount} campaigns • Calendar", Icons.Default.Campaign, apexColors.warning),
        WorkspaceTile("ai_assistant", "Apex AI Assistant", "Live Gemini Business Intelligence", Icons.Default.AutoAwesome, apexColors.violetAccent),
        WorkspaceTile("automation", "Apex Automate", "${m.enabledAutomationsCount} active rules • Guards", Icons.Default.Bolt, apexColors.warning),
        WorkspaceTile("support_desk", "Support Desk", "${m.openTicketsCount} open client tickets", Icons.Default.SupportAgent, Color(0xFFF472B6)),
        WorkspaceTile("reports", "Reports & Analytics", "Profitability & Sync Diagnostics", Icons.Default.BarChart, apexColors.cyanAccent),
        WorkspaceTile("settings", "Company & Settings", "Multi-company • Roles • Themes", Icons.Default.Settings, Color(0xFF94A3B8))
    )

    val filteredTiles = tiles.filter {
        filterQuery.isBlank() ||
            it.title.contains(filterQuery, ignoreCase = true) ||
            it.subtitle.contains(filterQuery, ignoreCase = true)
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ApexModuleTopBar(
            title = "Workspaces",
            subtitle = "Unified Business OS • ${state.activeCompany?.name ?: "Apex Studio"}"
        )

        LazyVerticalGrid(
            columns = GridCells.Adaptive(minSize = 160.dp),
            contentPadding = PaddingValues(16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                ApexSurfaceCard(
                    onClick = { onNavigateRoute("reports") },
                    accentBorder = healthColor.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth().testTag("workspace_health_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Operational Health Score", style = MaterialTheme.typography.titleMedium)
                            Text(
                                "4-pillar live ledger score • Tap for full reports",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                "${health.totalScore}/100",
                                style = MaterialTheme.typography.headlineSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = healthColor
                            )
                            ApexStatusChip(health.gradeLabel, healthColor)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(
                        progress = { health.totalScore / 100f },
                        modifier = Modifier.fillMaxWidth(),
                        color = healthColor,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Cash ${health.cashScore}/25", style = MaterialTheme.typography.labelSmall, color = apexColors.textMuted)
                        Text("Delivery ${health.deliveryScore}/25", style = MaterialTheme.typography.labelSmall, color = apexColors.textMuted)
                        Text("Infra ${health.infraScore}/25", style = MaterialTheme.typography.labelSmall, color = apexColors.textMuted)
                        Text("SLA ${health.supportSalesScore}/25", style = MaterialTheme.typography.labelSmall, color = apexColors.textMuted)
                    }
                }
            }

            item(span = { GridItemSpan(maxLineSpan) }) {
                OutlinedTextField(
                    value = filterQuery,
                    onValueChange = { filterQuery = it },
                    placeholder = { Text("Quick-filter workspaces (CRM, GST, Code, Servers)...") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("workspace_filter_input")
                )
            }

            items(filteredTiles, key = { it.route }) { tile ->
                ApexSurfaceCard(
                    onClick = { onNavigateRoute(tile.route) },
                    accentBorder = tile.accent.copy(alpha = 0.30f),
                    modifier = Modifier.fillMaxWidth().testTag("workspace_tile_${tile.route}")
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(tile.accent.copy(alpha = 0.16f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = tile.icon,
                            contentDescription = tile.title,
                            tint = tile.accent,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        text = tile.title,
                        style = MaterialTheme.typography.titleMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = tile.subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}
