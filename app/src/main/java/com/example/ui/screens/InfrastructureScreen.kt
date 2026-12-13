package com.example.ui.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.dp
import com.example.core.ApexExportEngine
import com.example.core.ApexPdfPrintEngine
import com.example.core.BusinessCalculations
import com.example.data.local.*
import com.example.ui.components.*
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalApexColors
import com.example.viewmodel.ApexStudioUiState
import com.example.viewmodel.ApexStudioViewModel
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class SshSnippetTemplate(
    val title: String,
    val category: String,
    val command: String,
    val isDestructive: Boolean = false
)

private val BUILTIN_SSH_SNIPPETS = listOf(
    SshSnippetTemplate("System Load & Uptime", "Linux Info", "uptime && free -h && df -h /"),
    SshSnippetTemplate("Nginx Config Validation", "Nginx", "sudo nginx -t"),
    SshSnippetTemplate("Nginx Reload (Graceful)", "Nginx", "sudo systemctl reload nginx", isDestructive = true),
    SshSnippetTemplate("Nginx Error Log Tail", "Logs", "tail -n 60 /var/log/nginx/error.log"),
    SshSnippetTemplate("PHP-FPM & MySQL Health", "Services", "systemctl is-active nginx php8.2-fpm mysql"),
    SshSnippetTemplate("Docker Running Containers", "Docker", "docker ps --format 'table {{.Names}}\\t{{.Status}}\\t{{.Ports}}'"),
    SshSnippetTemplate("SSL Certificate Expiry Check", "SSL", "openssl s_client -connect example.com:443 -servername example.com </dev/null 2>/dev/null | openssl x509 -noout -dates")
)

@Composable
fun InfrastructureScreen(
    state: ApexStudioUiState,
    viewModel: ApexStudioViewModel,
    initialTab: Int = 0,
    onBack: () -> Unit
) {
    var tab by remember { mutableIntStateOf(initialTab) }
    var showAddServer by remember { mutableStateOf(false) }
    var showAddMonitor by remember { mutableStateOf(false) }
    var showAddDeployment by remember { mutableStateOf(false) }
    var showAddBackup by remember { mutableStateOf(false) }
    var showAddMaintenance by remember { mutableStateOf(false) }
    var resolvingIncident by remember { mutableStateOf<IncidentEntity?>(null) }
    var pendingDelete by remember { mutableStateOf<PendingDeleteTarget?>(null) }

    val context = LocalContext.current
    val apexColors = LocalApexColors.current
    val clipboard = LocalClipboardManager.current
    val dateFmt = remember { SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.US) }
    var pendingCsvContent by remember { mutableStateOf<String?>(null) }

    val csvSaver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        val content = pendingCsvContent
        if (uri != null && content != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray()) }
            }.onSuccess {
                viewModel.showInfoToast("Exported Deployments Audit CSV")
            }.onFailure {
                viewModel.showInfoToast("Export failed: ${it.localizedMessage}")
            }
        }
        pendingCsvContent = null
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ApexModuleTopBar(
            title = when (tab) {
                0 -> "Apex Server Manager"
                2 -> "Controlled Deployments"
                4 -> "Backup Verification Ledger"
                5 -> "Planned Maintenance"
                else -> "Apex Website Monitor"
            },
            subtitle = "${state.servers.size} servers • ${state.monitors.size} monitors • ${state.serverBackups.size} backups",
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = {
                        when (tab) {
                            0 -> showAddServer = true
                            2 -> showAddDeployment = true
                            4 -> showAddBackup = true
                            5 -> showAddMaintenance = true
                            else -> showAddMonitor = true
                        }
                    },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("ops_add_button")
                ) {
                    Icon(Icons.Default.AddCircle, contentDescription = "Add Infrastructure Record", tint = apexColors.cyanAccent)
                }
            }
        )

        ApexTabRow(
            tabs = listOf(
                "Servers (${state.servers.size})",
                "Website Monitors (${state.monitors.size})",
                "Deployments (${state.deployments.size})",
                "Incidents (${state.incidents.size})",
                "Backups (${state.serverBackups.size})",
                "Maintenance (${state.maintenanceWindows.size})",
                "SSH Snippets"
            ),
            selectedIndex = tab,
            onSelect = { tab = it }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (tab) {
                0 -> {
                    item {
                        ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.Shield, contentDescription = null, tint = apexColors.cyanAccent)
                                Text(
                                    "Zero-Fabrication Policy: Server CPU/RAM/Disk telemetry displays only when reported by an authenticated monitoring endpoint. Credentials are never stored in plaintext Room tables.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    if (state.servers.isEmpty()) {
                        item {
                            ApexEmptyState(
                                icon = Icons.Default.Dns,
                                title = "No servers registered",
                                description = "Register Ubuntu VPS, shared hosting, Docker hosts, or database servers linked to clients and projects.",
                                actionLabel = "Register Server",
                                onAction = { showAddServer = true }
                            )
                        }
                    } else {
                        items(state.servers, key = { it.id }) { srv ->
                            val clientName = state.clients.firstOrNull { it.id == srv.clientId }?.companyName
                            ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(srv.displayName, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "${srv.hostname}:${srv.sshPort} • ${srv.osName}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                            color = apexColors.cyanAccent
                                        )
                                    }
                                    ApexStatusChip(
                                        srv.environment,
                                        if (srv.environment == "Production") apexColors.error else apexColors.cyanAccent
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Text(
                                    "Provider: ${srv.provider} ${if (clientName != null) "• Client: $clientName" else ""} • Telemetry: ${srv.status}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                if (srv.notes.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(srv.notes, style = MaterialTheme.typography.bodySmall, color = apexColors.textMuted)
                                }
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    val sshCmd = "ssh root@${srv.hostname} -p ${srv.sshPort}"
                                    TextButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(sshCmd))
                                            viewModel.showInfoToast("Copied: $sshCmd")
                                        },
                                        modifier = Modifier.testTag("copy_ssh_${srv.id}")
                                    ) {
                                        Icon(Icons.Default.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Copy SSH Cmd")
                                    }
                                    ApexDeleteIconButton(
                                        contentDescription = "Delete server ${srv.displayName}",
                                        tag = "delete_server_${srv.id}",
                                        onClick = {
                                            pendingDelete = PendingDeleteTarget(
                                                section = "Server",
                                                label = srv.displayName,
                                                onConfirm = { viewModel.deleteServer(srv) }
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                1 -> {
                    item {
                        val sslWarnCount = state.monitors.count { (it.sslDaysRemaining ?: 999) < 15 }
                        val isProbingAny = state.checkingMonitorIds.isNotEmpty()
                        ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = apexColors.success)
                                Text(
                                    "Real OkHttp Live Probes with SSRF Guard & X.509 SSL Expiry Inspection.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (state.monitors.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ApexStatusChip("${state.metrics.monitorsUpCount} UP", apexColors.success)
                                    ApexStatusChip("${state.metrics.monitorsDownCount} DOWN", if (state.metrics.monitorsDownCount > 0) apexColors.error else apexColors.textMuted)
                                    if (sslWarnCount > 0) {
                                        ApexStatusChip("$sslWarnCount SSL <15d", apexColors.warning)
                                    }
                                }
                                Spacer(Modifier.height(10.dp))
                                Button(
                                    onClick = { viewModel.runAllLiveMonitorChecks() },
                                    enabled = !isProbingAny,
                                    modifier = Modifier.fillMaxWidth().testTag("probe_all_monitors_button")
                                ) {
                                    if (isProbingAny) {
                                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        Spacer(Modifier.width(8.dp))
                                        Text("Probing ${state.checkingMonitorIds.size} monitor(s)...")
                                    } else {
                                        Icon(Icons.Default.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Probe All Monitors (${state.monitors.size})")
                                    }
                                }
                            }
                        }
                    }
                    if (state.monitors.isEmpty()) {
                        item {
                            ApexEmptyState(
                                icon = Icons.Default.MonitorHeart,
                                title = "No website or API monitors",
                                description = "Add any public HTTPS website or health endpoint (e.g. https://example.com) to inspect real response latency, HTTP status, and SSL expiry.",
                                actionLabel = "Add Monitor",
                                onAction = { showAddMonitor = true }
                            )
                        }
                    } else {
                        items(state.monitors, key = { it.id }) { mon ->
                            val isChecking = mon.id in state.checkingMonitorIds
                            val uptimePct = if (mon.uptimeChecksTotal == 0) "N/A"
                            else "${"%.1f".format((mon.uptimeChecksPassed.toDouble() / mon.uptimeChecksTotal) * 100)}%"

                            ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(mon.displayName, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            mon.url,
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                            color = apexColors.cyanAccent
                                        )
                                    }
                                    ApexStatusChip(mon.lastStatus, statusColorFor(mon.lastStatus))
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "HTTP: ${mon.lastHttpCode ?: "—"} • Latency: ${mon.lastResponseTimeMs?.let { "${it}ms" } ?: "—"}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        "Sampled Uptime: $uptimePct (${mon.uptimeChecksPassed}/${mon.uptimeChecksTotal})",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = apexColors.success
                                    )
                                }
                                if (mon.sslDaysRemaining != null) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "SSL Valid: ${mon.sslDaysRemaining} days remaining ${mon.sslIssuer?.let { "• Issuer: $it" } ?: ""}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (mon.sslDaysRemaining < 15) apexColors.warning else apexColors.cyanAccent
                                    )
                                }
                                if (!mon.lastError.isNullOrBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(mon.lastError, style = MaterialTheme.typography.bodySmall, color = apexColors.error)
                                }
                                Spacer(Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Button(
                                        onClick = { viewModel.runLiveMonitorCheck(mon) },
                                        enabled = !isChecking,
                                        modifier = Modifier.weight(1f).testTag("run_monitor_check_${mon.id}")
                                    ) {
                                        if (isChecking) {
                                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                            Spacer(Modifier.width(8.dp))
                                            Text("Probing endpoint...")
                                        } else {
                                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text("Run Live Check Now")
                                        }
                                    }
                                    ApexDeleteIconButton(
                                        contentDescription = "Delete monitor ${mon.displayName}",
                                        tag = "delete_monitor_${mon.id}",
                                        onClick = {
                                            pendingDelete = PendingDeleteTarget(
                                                section = "Monitor",
                                                label = mon.displayName,
                                                onConfirm = { viewModel.deleteMonitor(mon) }
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                2 -> {
                    item {
                        ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.RocketLaunch, contentDescription = null, tint = apexColors.violetAccent)
                                Text(
                                    "Controlled Release Ledger: Production deployments require pre-deploy backup verification, rollback version tracking, and explicit operator authorization.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            if (state.deployments.isNotEmpty()) {
                                Spacer(Modifier.height(10.dp))
                                OutlinedButton(
                                    onClick = {
                                        pendingCsvContent = ApexExportEngine.buildDeploymentsCsv(
                                            deployments = state.deployments,
                                            projects = state.projects,
                                            servers = state.servers
                                        )
                                        csvSaver.launch("apex_deployments_audit.csv")
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("export_deployments_csv_button")
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Export Deployments Audit CSV")
                                }
                            }
                        }
                    }
                    if (state.deployments.isEmpty()) {
                        item {
                            ApexEmptyState(
                                icon = Icons.Default.RocketLaunch,
                                title = "No deployments recorded",
                                description = "Log Staging and Production releases with git branch, version tags, rollback checkpoints, and backup verification.",
                                actionLabel = "Log Deployment",
                                onAction = { showAddDeployment = true }
                            )
                        }
                    } else {
                        items(state.deployments, key = { it.id }) { dep ->
                            val projName = state.projects.firstOrNull { it.id == dep.projectId }?.name ?: "Project"
                            val srvName = state.servers.firstOrNull { it.id == dep.serverId }?.displayName ?: "Target Server"
                            ApexSurfaceCard(
                                accentBorder = if (dep.environment == "Production") apexColors.error.copy(alpha = 0.35f) else null,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("$projName • ${dep.versionTag}", style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "Branch: ${dep.branch} • Server: $srvName",
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                            color = apexColors.cyanAccent
                                        )
                                    }
                                    ApexStatusChip(
                                        dep.environment,
                                        if (dep.environment == "Production") apexColors.error else apexColors.cyanAccent
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ApexStatusChip(
                                        if (dep.backupVerified) "Backup Verified" else "No Backup Checked",
                                        if (dep.backupVerified) apexColors.success else apexColors.warning
                                    )
                                    if (dep.rollbackVersion.isNotBlank()) {
                                        ApexStatusChip("Rollback: ${dep.rollbackVersion}", apexColors.violetAccent)
                                    }
                                }
                                Spacer(Modifier.height(6.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        "Deployed ${dateFmt.format(Date(dep.deployedAt))} • Status: ${dep.status}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = apexColors.textMuted,
                                        modifier = Modifier.weight(1f)
                                    )
                                    ApexDeleteIconButton(
                                        contentDescription = "Delete deployment ${dep.versionTag}",
                                        tag = "delete_deployment_${dep.id}",
                                        onClick = {
                                            pendingDelete = PendingDeleteTarget(
                                                section = "Deployment",
                                                label = "$projName • ${dep.versionTag}",
                                                onConfirm = { viewModel.deleteDeployment(dep) }
                                            )
                                        }
                                    )
                                }
                                if (dep.notes.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(dep.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }

                3 -> {
                    if (state.incidents.isNotEmpty()) {
                        item {
                            val rel = remember(state.incidents) {
                                BusinessCalculations.calculateIncidentMetrics(
                                    state.incidents.map { Triple(it.status, it.detectedAt, it.resolvedAt) }
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                ApexKpiCard(
                                    label = "Open / Resolved",
                                    value = "${rel.openCount} / ${rel.resolvedCount}",
                                    subtitle = "${rel.totalIncidents} total incidents",
                                    icon = Icons.Default.Warning,
                                    accentColor = if (rel.openCount > 0) apexColors.error else apexColors.success,
                                    modifier = Modifier.weight(1f)
                                )
                                ApexKpiCard(
                                    label = "Avg MTTR",
                                    value = rel.mttrFormatted,
                                    subtitle = "From real timestamps",
                                    icon = Icons.Default.Timer,
                                    accentColor = apexColors.cyanAccent,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                    if (state.incidents.isEmpty()) {
                        item {
                            ApexEmptyState(
                                icon = Icons.Default.CheckCircle,
                                title = "Zero active incidents",
                                description = "Failed website or API monitor checks automatically open traceable incidents here."
                            )
                        }
                    } else {
                        items(state.incidents, key = { it.id }) { inc ->
                            val client = inc.clientId?.let { cid -> state.clients.firstOrNull { it.id == cid } }
                            val project = inc.projectId?.let { pid -> state.projects.firstOrNull { it.id == pid } }
                            val monitor = inc.monitorId?.let { mid -> state.monitors.firstOrNull { it.id == mid } }
                            ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(inc.title, style = MaterialTheme.typography.titleMedium)
                                        Text(
                                            "Severity: ${inc.severity} • Detected ${dateFmt.format(Date(inc.detectedAt))}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = apexColors.warning
                                        )
                                    }
                                    ApexStatusChip(inc.status, statusColorFor(inc.status))
                                }
                                if (inc.symptoms.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(inc.symptoms, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                if (inc.resolutionNotes.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text("Resolution: ${inc.resolutionNotes}", style = MaterialTheme.typography.bodySmall, color = apexColors.success)
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            ApexPdfPrintEngine.printIncidentPostmortem(
                                                context = context,
                                                incident = inc,
                                                company = state.activeCompany,
                                                client = client,
                                                project = project,
                                                monitor = monitor
                                            )
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("print_postmortem_${inc.id}")
                                    ) {
                                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Postmortem PDF")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val text = buildString {
                                                appendLine("INCIDENT POSTMORTEM: ${inc.title}")
                                                appendLine("Status: ${inc.status} | Severity: ${inc.severity}")
                                                appendLine("Detected: ${dateFmt.format(Date(inc.detectedAt))}")
                                                if (inc.resolvedAt != null) appendLine("Resolved: ${dateFmt.format(Date(inc.resolvedAt))}")
                                                if (inc.symptoms.isNotBlank()) appendLine("Symptoms: ${inc.symptoms}")
                                                if (inc.rootCause.isNotBlank()) appendLine("Root Cause: ${inc.rootCause}")
                                                if (inc.resolutionNotes.isNotBlank()) appendLine("Resolution: ${inc.resolutionNotes}")
                                            }
                                            val share = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_SUBJECT, "Postmortem: ${inc.title}")
                                                putExtra(Intent.EXTRA_TEXT, text)
                                            }
                                            context.startActivity(Intent.createChooser(share, "Share Incident Postmortem"))
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("share_postmortem_${inc.id}")
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    }
                                    if (inc.status != "Resolved" && inc.status != "Closed") {
                                        Button(
                                            onClick = { resolvingIncident = inc },
                                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                                        ) {
                                            Text("Resolve")
                                        }
                                    }
                                    Spacer(Modifier.weight(1f))
                                    ApexDeleteIconButton(
                                        contentDescription = "Delete incident ${inc.title}",
                                        tag = "delete_incident_${inc.id}",
                                        onClick = {
                                            pendingDelete = PendingDeleteTarget(
                                                section = "Incident",
                                                label = inc.title,
                                                onConfirm = { viewModel.deleteIncident(inc) }
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                4 -> {
                    val readiness = BusinessCalculations.calculateBackupReadiness(
                        state.serverBackups.map { it.verificationStatus to it.restoreTested }
                    )
                    item {
                        ApexSurfaceCard(
                            accentBorder = if (readiness.hasVerifiedRestore) apexColors.success.copy(alpha = 0.45f) else apexColors.warning.copy(alpha = 0.5f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.Backup, contentDescription = null, tint = if (readiness.hasVerifiedRestore) apexColors.success else apexColors.warning)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "Backup Integrity Policy: ${readiness.verifiedCount} verified • ${readiness.restoreTestedCount} restore-tested",
                                        style = MaterialTheme.typography.titleSmall
                                    )
                                    Text(
                                        "A backup is never considered production-ready simply because a file exists. Confirm SHA-256 checksum verification and a restore drill.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    if (state.serverBackups.isEmpty()) {
                        item {
                            ApexEmptyState(
                                icon = Icons.Default.Backup,
                                title = "No server backups logged",
                                description = "Track MySQL dumps, app archives, and VPS snapshots with checksum verification and restore drill records.",
                                actionLabel = "Log Server Backup",
                                onAction = { showAddBackup = true }
                            )
                        }
                    } else {
                        items(state.serverBackups, key = { it.id }) { b ->
                            val srvName = state.servers.firstOrNull { it.id == b.serverId }?.displayName ?: "Server"
                            val verifyColor = when (b.verificationStatus) {
                                "Verified" -> apexColors.success
                                "Failed" -> apexColors.error
                                else -> apexColors.warning
                            }
                            ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("$srvName • ${b.backupType}", style = MaterialTheme.typography.titleMedium)
                                        Text("${b.destination} • ${"%.1f".format(b.sizeMb)} MB", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    ApexStatusChip(b.verificationStatus, verifyColor)
                                }
                                if (b.checksumSha256.isNotBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        "SHA-256: ${b.checksumSha256}",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                        color = apexColors.cyanAccent
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    ApexStatusChip(
                                        if (b.restoreTested) "Restore Drill Passed" else "Restore Untested",
                                        if (b.restoreTested) apexColors.success else apexColors.textMuted
                                    )
                                    Text(dateFmt.format(Date(b.createdAt)), style = MaterialTheme.typography.labelSmall, color = apexColors.textMuted)
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    if (b.verificationStatus != "Verified") {
                                        Button(
                                            onClick = { viewModel.updateBackupVerification(b, "Verified", false) }
                                        ) { Text("Verify Checksum") }
                                    } else if (!b.restoreTested) {
                                        Button(
                                            onClick = { viewModel.updateBackupVerification(b, "Verified", true) }
                                        ) { Text("Confirm Restore Tested") }
                                    }
                                    if (b.verificationStatus != "Failed") {
                                        OutlinedButton(
                                            onClick = { viewModel.updateBackupVerification(b, "Failed", false) }
                                        ) { Text("Mark Failed") }
                                    }
                                    Spacer(Modifier.weight(1f))
                                    ApexDeleteIconButton(
                                        contentDescription = "Delete backup ${b.backupType}",
                                        tag = "delete_backup_${b.id}",
                                        onClick = {
                                            pendingDelete = PendingDeleteTarget(
                                                section = "Server Backup",
                                                label = "$srvName • ${b.backupType}",
                                                onConfirm = { viewModel.deleteServerBackup(b) }
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                5 -> {
                    if (state.maintenanceWindows.isEmpty()) {
                        item {
                            ApexEmptyState(
                                icon = Icons.Default.BuildCircle,
                                title = "No maintenance windows scheduled",
                                description = "Schedule planned server upgrades or migrations so monitor alert suppression and client notice are tracked transparently.",
                                actionLabel = "Schedule Maintenance",
                                onAction = { showAddMaintenance = true }
                            )
                        }
                    } else {
                        items(state.maintenanceWindows, key = { it.id }) { win ->
                            val monName = state.monitors.firstOrNull { it.id == win.monitorId }?.displayName ?: "Monitor"
                            ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(win.title, style = MaterialTheme.typography.titleMedium)
                                        Text("$monName • ${win.startWindow} -> ${win.endWindow}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                    }
                                    ApexStatusChip(win.status, statusColorFor(win.status))
                                }
                                Spacer(Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ApexStatusChip(
                                        if (win.suppressAlerts) "Alerts Suppressed" else "Alerts Active",
                                        if (win.suppressAlerts) apexColors.violetAccent else apexColors.warning
                                    )
                                }
                                if (win.reason.isNotBlank()) {
                                    Spacer(Modifier.height(6.dp))
                                    Text(win.reason, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Spacer(Modifier.height(8.dp))
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    OutlinedButton(
                                        onClick = {
                                            val advisory = ApexExportEngine.buildMaintenanceAdvisoryText(
                                                window = win,
                                                monitorName = monName,
                                                companyName = state.activeCompany?.name ?: "Apex Business Studio"
                                            )
                                            val share = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(Intent.EXTRA_SUBJECT, "Planned Maintenance: ${win.title}")
                                                putExtra(Intent.EXTRA_TEXT, advisory)
                                            }
                                            context.startActivity(Intent.createChooser(share, "Share Maintenance Advisory"))
                                        },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("share_maintenance_${win.id}")
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Notice")
                                    }
                                    if (win.status != "Completed") {
                                        if (win.status == "Scheduled") {
                                            OutlinedButton(
                                                onClick = { viewModel.updateMaintenanceWindowStatus(win, "Active") },
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                            ) { Text("Start") }
                                        }
                                        Button(
                                            onClick = { viewModel.updateMaintenanceWindowStatus(win, "Completed") },
                                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                        ) { Text("Complete") }
                                    }
                                    Spacer(Modifier.weight(1f))
                                    ApexDeleteIconButton(
                                        contentDescription = "Delete maintenance window ${win.title}",
                                        tag = "delete_maintenance_${win.id}",
                                        onClick = {
                                            pendingDelete = PendingDeleteTarget(
                                                section = "Maintenance Window",
                                                label = win.title,
                                                onConfirm = { viewModel.deleteMaintenanceWindow(win) }
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                6 -> {
                    items(BUILTIN_SSH_SNIPPETS) { snip ->
                        ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(snip.title, style = MaterialTheme.typography.titleSmall)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    ApexStatusChip(snip.category, apexColors.cyanAccent)
                                    if (snip.isDestructive) {
                                        ApexStatusChip("Review Required", apexColors.warning)
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = snip.command,
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = { clipboard.setText(AnnotatedString(snip.command)) }
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Copy Command")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddServer) {
        AddServerDialog(
            clients = state.clients,
            onDismiss = { showAddServer = false },
            onSave = { name, host, ip, port, prov, os, env, cid, notes ->
                viewModel.addServer(name, host, ip, port, prov, os, env, cid, null, notes)
                showAddServer = false
            }
        )
    }

    if (showAddMonitor) {
        AddMonitorDialog(
            clients = state.clients,
            onDismiss = { showAddMonitor = false },
            onSave = { name, url, type, interval, expected, cid ->
                viewModel.addMonitor(name, url, type, interval, expected, cid, null)
                showAddMonitor = false
            }
        )
    }

    if (showAddDeployment) {
        AddDeploymentDialog(
            projects = state.projects,
            servers = state.servers,
            onDismiss = { showAddDeployment = false },
            onSave = { pid, sid, env, branch, ver, backup, rollback, notes ->
                viewModel.recordDeployment(pid, sid, env, branch, ver, backup, rollback, notes)
                showAddDeployment = false
            }
        )
    }

    if (showAddBackup) {
        var selectedServer by remember { mutableStateOf(state.servers.firstOrNull()?.displayName ?: "") }
        var backupType by remember { mutableStateOf("MySQL Dump") }
        var destination by remember { mutableStateOf("Offsite S3 / Encrypted Snapshot") }
        var sizeMb by remember { mutableStateOf("245") }
        var checksum by remember { mutableStateOf("") }
        var notes by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddBackup = false },
            title = { Text("Log Server Backup") },
            text = {
                if (state.servers.isEmpty()) {
                    Text("Register a server in the Servers tab before logging backups.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ApexDropdownSelector("Server *", state.servers.map { it.displayName }, selectedServer, { selectedServer = it })
                        ApexDropdownSelector("Backup Type", listOf("MySQL Dump", "Application Archive", "Nginx & Config", "Full VPS Snapshot"), backupType, { backupType = it })
                        OutlinedTextField(value = destination, onValueChange = { destination = it }, label = { Text("Storage Destination") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = sizeMb, onValueChange = { sizeMb = it }, label = { Text("Archive Size (MB)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = checksum, onValueChange = { checksum = it }, label = { Text("SHA-256 Checksum") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes") }, modifier = Modifier.fillMaxWidth())
                    }
                }
            },
            confirmButton = {
                if (state.servers.isNotEmpty()) {
                    Button(
                        onClick = {
                            val sid = state.servers.firstOrNull { it.displayName == selectedServer }?.id.orEmpty()
                            viewModel.addServerBackup(sid, backupType, destination, sizeMb.toDoubleOrNull() ?: 0.0, checksum, notes)
                            showAddBackup = false
                        },
                        enabled = selectedServer.isNotBlank()
                    ) { Text("Log Backup") }
                }
            },
            dismissButton = { TextButton(onClick = { showAddBackup = false }) { Text("Cancel") } }
        )
    }

    if (showAddMaintenance) {
        var selectedMonitor by remember { mutableStateOf(state.monitors.firstOrNull()?.displayName ?: "") }
        var title by remember { mutableStateOf("") }
        var startWindow by remember { mutableStateOf("") }
        var endWindow by remember { mutableStateOf("") }
        var reason by remember { mutableStateOf("") }
        var suppressAlerts by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { showAddMaintenance = false },
            title = { Text("Schedule Maintenance Window") },
            text = {
                if (state.monitors.isEmpty()) {
                    Text("Add a website or API monitor first to schedule a maintenance window.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ApexDropdownSelector("Target Monitor *", state.monitors.map { it.displayName }, selectedMonitor, { selectedMonitor = it })
                        OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Window Title *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(value = startWindow, onValueChange = { startWindow = it }, label = { Text("Start (DD-MM HH:mm)") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(value = endWindow, onValueChange = { endWindow = it }, label = { Text("End (DD-MM HH:mm)") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                        OutlinedTextField(value = reason, onValueChange = { reason = it }, label = { Text("Upgrade / Migration Reason") }, modifier = Modifier.fillMaxWidth())
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = suppressAlerts, onCheckedChange = { suppressAlerts = it })
                            Text("Suppress downtime alerts during window", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                if (state.monitors.isNotEmpty()) {
                    Button(
                        onClick = {
                            val mid = state.monitors.firstOrNull { it.displayName == selectedMonitor }?.id.orEmpty()
                            viewModel.addMaintenanceWindow(mid, title, startWindow, endWindow, reason, suppressAlerts)
                            showAddMaintenance = false
                        },
                        enabled = title.isNotBlank() && selectedMonitor.isNotBlank()
                    ) { Text("Schedule") }
                }
            },
            dismissButton = { TextButton(onClick = { showAddMaintenance = false }) { Text("Cancel") } }
        )
    }

    resolvingIncident?.let { inc ->
        var notes by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { resolvingIncident = null },
            title = { Text("Resolve Incident") },
            text = {
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Root Cause & Resolution Notes *") },
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.resolveIncident(inc, notes)
                        resolvingIncident = null
                    },
                    enabled = notes.isNotBlank()
                ) { Text("Mark Resolved") }
            },
            dismissButton = { TextButton(onClick = { resolvingIncident = null }) { Text("Cancel") } }
        )
    }

    ApexDeleteConfirmDialog(target = pendingDelete, onDismiss = { pendingDelete = null })
}

@Composable
fun AddDeploymentDialog(
    projects: List<ProjectEntity>,
    servers: List<ServerEntity>,
    onDismiss: () -> Unit,
    onSave: (String, String?, String, String, String, Boolean, String, String) -> Unit
) {
    var selectedProject by remember { mutableStateOf(projects.firstOrNull()?.name ?: "") }
    var selectedServer by remember { mutableStateOf(servers.firstOrNull()?.displayName ?: "Unassigned") }
    var environment by remember { mutableStateOf("Staging") }
    var branch by remember { mutableStateOf("main") }
    var versionTag by remember { mutableStateOf("v1.0.0") }
    var rollbackVersion by remember { mutableStateOf("v0.9.9") }
    var backupVerified by remember { mutableStateOf(false) }
    var prodAuthorized by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }

    val apexColors = LocalApexColors.current
    val isProd = environment == "Production"
    val canSubmit = projects.isNotEmpty() &&
        selectedProject.isNotBlank() &&
        versionTag.isNotBlank() &&
        (!isProd || (backupVerified && prodAuthorized))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Record Controlled Deployment") },
        text = {
            if (projects.isEmpty()) {
                Text("Create a project in Project Manager before recording a deployment.")
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ApexDropdownSelector("Project *", projects.map { it.name }, selectedProject, { selectedProject = it })
                    if (servers.isNotEmpty()) {
                        ApexDropdownSelector("Target Server", listOf("Unassigned") + servers.map { it.displayName }, selectedServer, { selectedServer = it })
                    }
                    ApexDropdownSelector("Environment", listOf("Development", "Staging", "Production"), environment, {
                        environment = it
                        prodAuthorized = false
                    })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = branch, onValueChange = { branch = it }, label = { Text("Git Branch") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = versionTag, onValueChange = { versionTag = it }, label = { Text("Release Tag *") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    OutlinedTextField(value = rollbackVersion, onValueChange = { rollbackVersion = it }, label = { Text("Rollback Tag / Snapshot") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = backupVerified, onCheckedChange = { backupVerified = it })
                        Text("Pre-deploy database & config backup verified", style = MaterialTheme.typography.bodySmall)
                    }
                    if (isProd) {
                        Surface(
                            color = apexColors.error.copy(alpha = 0.12f),
                            shape = MaterialTheme.shapes.medium
                        ) {
                            Row(
                                modifier = Modifier.padding(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = prodAuthorized, onCheckedChange = { prodAuthorized = it })
                                Text(
                                    "Production Gate: I authorize this production release and confirm backup + rollback readiness.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = apexColors.error
                                )
                            }
                        }
                    }
                    OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Release / Migration Notes") }, modifier = Modifier.fillMaxWidth())
                }
            }
        },
        confirmButton = {
            if (projects.isNotEmpty()) {
                Button(
                    onClick = {
                        val pid = projects.firstOrNull { it.name == selectedProject }?.id.orEmpty()
                        val sid = servers.firstOrNull { it.displayName == selectedServer }?.id
                        onSave(pid, sid, environment, branch, versionTag, backupVerified, rollbackVersion, notes)
                    },
                    enabled = canSubmit
                ) { Text(if (isProd) "Authorize & Log Release" else "Log Release") }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun AddServerDialog(
    clients: List<ClientEntity>,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Int, String, String, String, String?, String) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("") }
    var ip by remember { mutableStateOf("") }
    var port by remember { mutableStateOf("22") }
    var provider by remember { mutableStateOf("Ubuntu VPS") }
    var os by remember { mutableStateOf("Ubuntu 24.04 LTS") }
    var env by remember { mutableStateOf("Production") }
    var selectedClient by remember { mutableStateOf("Internal") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Register Infrastructure Server") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Display Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Hostname / FQDN *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = ip, onValueChange = { ip = it }, label = { Text("IP Address") }, singleLine = true, modifier = Modifier.weight(2f))
                    OutlinedTextField(value = port, onValueChange = { port = it }, label = { Text("SSH Port") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                ApexDropdownSelector("Environment", listOf("Production", "Staging", "Testing", "Development"), env, { env = it })
                ApexDropdownSelector("Type / Provider", listOf("Ubuntu VPS", "Debian Server", "Shared Hosting (cPanel)", "Docker Host", "Database Server", "Cloud VM"), provider, { provider = it })
                if (clients.isNotEmpty()) {
                    ApexDropdownSelector("Client", listOf("Internal") + clients.map { it.companyName }, selectedClient, { selectedClient = it })
                }
                OutlinedTextField(value = notes, onValueChange = { notes = it }, label = { Text("Notes / Vault Reference") }, modifier = Modifier.fillMaxWidth())
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cid = clients.firstOrNull { it.companyName == selectedClient }?.id
                    onSave(name, host, ip, port.toIntOrNull() ?: 22, provider, os, env, cid, notes)
                },
                enabled = name.isNotBlank() && host.isNotBlank()
            ) { Text("Register") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun AddMonitorDialog(
    clients: List<ClientEntity>,
    onDismiss: () -> Unit,
    onSave: (String, String, String, Int, Int, String?) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("https://") }
    var type by remember { mutableStateOf("HTTPS Website") }
    var interval by remember { mutableStateOf("5") }
    var expected by remember { mutableStateOf("200") }
    var selectedClient by remember { mutableStateOf("Internal") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Live Website / API Monitor") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Monitor Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Public HTTPS URL *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                ApexDropdownSelector("Monitor Type", listOf("HTTPS Website", "REST API Health", "SSL Certificate"), type, { type = it })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = interval, onValueChange = { interval = it }, label = { Text("Interval (min)") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = expected, onValueChange = { expected = it }, label = { Text("Expected HTTP") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                if (clients.isNotEmpty()) {
                    ApexDropdownSelector("Associated Client", listOf("Internal") + clients.map { it.companyName }, selectedClient, { selectedClient = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cid = clients.firstOrNull { it.companyName == selectedClient }?.id
                    onSave(name, url, type, interval.toIntOrNull() ?: 5, expected.toIntOrNull() ?: 200, cid)
                },
                enabled = name.isNotBlank() && url.startsWith("http")
            ) { Text("Save & Probe") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
