package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.AddCircle
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.ui.components.ApexDeleteConfirmDialog
import com.example.ui.components.ApexDeleteIconButton
import com.example.ui.components.ApexDropdownSelector
import com.example.ui.components.ApexModuleTopBar
import com.example.ui.components.ApexStatusChip
import com.example.ui.components.ApexSurfaceCard
import com.example.ui.components.PendingDeleteTarget
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalApexColors
import com.example.viewmodel.ApexStudioUiState
import com.example.viewmodel.ApexStudioViewModel

@Composable
fun AutomationScreen(
    state: ApexStudioUiState,
    viewModel: ApexStudioViewModel,
    onBack: () -> Unit
) {
    val apexColors = LocalApexColors.current
    var showAddRule by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<PendingDeleteTarget?>(null) }

    LaunchedEffect(state.activeCompany?.id) {
        viewModel.ensureDefaultAutomationsIfEmpty()
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ApexModuleTopBar(
            title = "Apex Automate",
            subtitle = "${state.metrics.enabledAutomationsCount}/${state.automations.size} workflows enabled • Idempotent rule engine",
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = { showAddRule = true },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("automation_add_rule_button")
                ) {
                    Icon(Icons.Default.AddCircle, contentDescription = "Add Custom Automation Rule", tint = apexColors.cyanAccent)
                }
            }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = apexColors.cyanAccent)
                        Text(
                            "Human-in-the-Loop Automation: Sensitive financial & production workflows remain paused until explicitly enabled. Run live checks against authoritative Room records.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = { viewModel.runAllEnabledAutomations() },
                        enabled = state.metrics.enabledAutomationsCount > 0,
                        modifier = Modifier.fillMaxWidth().testTag("automation_run_all_enabled_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.PlaylistPlay, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Run All Enabled Rules (${state.metrics.enabledAutomationsCount})")
                    }
                }
            }

            items(state.automations, key = { it.id }) { wf ->
                ApexSurfaceCard(
                    accentBorder = if (wf.isEnabled) apexColors.success.copy(alpha = 0.4f) else null,
                    modifier = Modifier.fillMaxWidth().testTag("automation_card_${wf.triggerEvent}")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Icon(Icons.Default.Bolt, contentDescription = null, tint = apexColors.warning, modifier = Modifier.size(16.dp))
                                Text(wf.name, style = MaterialTheme.typography.titleMedium)
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                ApexStatusChip(wf.triggerEvent, apexColors.cyanAccent)
                                if (wf.requiresApproval) ApexStatusChip("Approval Gate", apexColors.violetAccent)
                            }
                        }
                        Switch(
                            checked = wf.isEnabled,
                            onCheckedChange = { viewModel.toggleAutomation(wf, it) },
                            modifier = Modifier.testTag("automation_switch_${wf.triggerEvent}")
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(wf.actionSummary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        "Runs: ${wf.executionCount} • Last: ${wf.lastRunSummary}",
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                        color = apexColors.textMuted
                    )
                    Spacer(Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { viewModel.runAutomationCheck(wf) },
                            modifier = Modifier.testTag("automation_run_${wf.triggerEvent}")
                        ) {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Run Live Rule Check")
                        }
                        ApexDeleteIconButton(
                            contentDescription = "Delete automation rule ${wf.name}",
                            tag = "delete_automation_${wf.id}",
                            onClick = {
                                pendingDelete = PendingDeleteTarget(
                                    section = "Automation Rule",
                                    label = wf.name,
                                    onConfirm = { viewModel.deleteAutomation(wf) }
                                )
                            }
                        )
                    }
                }
            }
        }
    }

    if (showAddRule) {
        var name by remember { mutableStateOf("") }
        var triggerEvent by remember { mutableStateOf("payment.overdue") }
        var actionSummary by remember { mutableStateOf("") }
        var requiresApproval by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { showAddRule = false },
            title = { Text("Create Custom Automation Rule") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Rule Name *") },
                        placeholder = { Text("e.g. Weekly Unverified Backup Audit") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    ApexDropdownSelector(
                        label = "Trigger Event",
                        options = listOf(
                            "lead.created",
                            "quotation.sent",
                            "payment.overdue",
                            "subscription.renewal.due",
                            "monitor.check.failed",
                            "support.sla.breached",
                            "backup.unverified",
                            "custom.audit"
                        ),
                        selected = triggerEvent,
                        onSelected = { triggerEvent = it }
                    )
                    OutlinedTextField(
                        value = actionSummary,
                        onValueChange = { actionSummary = it },
                        label = { Text("Action / Audit Summary") },
                        placeholder = { Text("Describe what this rule checks or alerts on") },
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = requiresApproval, onCheckedChange = { requiresApproval = it })
                        Text("Require human approval gate", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addCustomAutomation(name, triggerEvent, actionSummary, requiresApproval)
                        showAddRule = false
                    },
                    enabled = name.isNotBlank()
                ) { Text("Create Rule") }
            },
            dismissButton = { TextButton(onClick = { showAddRule = false }) { Text("Cancel") } }
        )
    }

    ApexDeleteConfirmDialog(target = pendingDelete, onDismiss = { pendingDelete = null })
}

