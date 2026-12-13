package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.MenuBook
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
import com.example.data.local.MarketingCampaignEntity
import com.example.data.repository.formatInrFromPaise
import com.example.ui.components.*
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalApexColors
import com.example.viewmodel.ApexStudioUiState
import com.example.viewmodel.ApexStudioViewModel

@Composable
fun KnowledgeBaseScreen(
    state: ApexStudioUiState,
    viewModel: ApexStudioViewModel,
    onBack: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    var filterType by remember { mutableStateOf("All") }
    var showAddArticle by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<PendingDeleteTarget?>(null) }

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val apexColors = LocalApexColors.current
    val filtered = state.knowledgeArticles.filter { art ->
        val matchesType = filterType == "All" || art.articleType == filterType
        val matchesQuery = query.isBlank() ||
            art.title.contains(query, true) ||
            art.content.contains(query, true) ||
            art.tags.contains(query, true) ||
            art.errorSignature.contains(query, true)
        matchesType && matchesQuery
    }

    Column(modifier = Modifier.fillMaxSize()) {
        ApexModuleTopBar(
            title = "Apex Knowledge Base",
            subtitle = "${state.knowledgeArticles.size} articles, SOPs & troubleshooting guides",
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = { showAddArticle = true },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("kb_add_button")
                ) {
                    Icon(Icons.Default.AddCircle, contentDescription = "Add Knowledge Article", tint = apexColors.cyanAccent)
                }
            }
        )

        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text("Search docs, tags, or error messages...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .testTag("kb_search_input")
        )

        val types = listOf("All", "Guide", "SOP", "Troubleshooting", "Snippet")
        ApexTabRow(
            tabs = types,
            selectedIndex = types.indexOf(filterType).coerceAtLeast(0),
            onSelect = { filterType = types[it] }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (filtered.isEmpty()) {
                item {
                    ApexEmptyState(
                        icon = Icons.AutoMirrored.Filled.MenuBook,
                        title = "No matching articles",
                        description = "Capture internal technical guides, Gradle/Nginx error fixes, code snippets, and reusable SOPs.",
                        actionLabel = "New Article",
                        onAction = { showAddArticle = true }
                    )
                }
            } else {
                items(filtered, key = { it.id }) { art ->
                    ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(art.title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                            ApexStatusChip(art.articleType, apexColors.cyanAccent)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("${art.category} • Visibility: ${art.visibility}", style = MaterialTheme.typography.labelSmall, color = apexColors.textMuted)
                        if (art.errorSignature.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "Error: ${art.errorSignature}",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                color = apexColors.warning
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(art.content, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (art.tags.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text("Tags: ${art.tags}", style = MaterialTheme.typography.labelSmall, color = apexColors.cyanAccent)
                        }
                        Spacer(Modifier.height(6.dp))
                        val articlePayload = buildString {
                            appendLine("# ${art.title}")
                            appendLine("${art.category} • ${art.articleType}")
                            if (art.errorSignature.isNotBlank()) appendLine("Error Signature: ${art.errorSignature}")
                            appendLine()
                            appendLine(art.content)
                            if (art.tags.isNotBlank()) appendLine("\nTags: ${art.tags}")
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            TextButton(
                                onClick = { clipboard.setText(AnnotatedString(articlePayload)) },
                                modifier = Modifier.testTag("kb_copy_${art.id}")
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Copy")
                            }
                            TextButton(
                                onClick = {
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "SOP / Guide: ${art.title}")
                                        putExtra(Intent.EXTRA_TEXT, articlePayload)
                                    }
                                    context.startActivity(Intent.createChooser(share, "Share Knowledge Article"))
                                },
                                modifier = Modifier.testTag("kb_share_${art.id}")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Share")
                            }
                            ApexDeleteIconButton(
                                contentDescription = "Delete article ${art.title}",
                                tag = "delete_kb_${art.id}",
                                onClick = {
                                    pendingDelete = PendingDeleteTarget(
                                        section = "Knowledge Article",
                                        label = art.title,
                                        onConfirm = { viewModel.deleteKnowledgeArticle(art) }
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showAddArticle) {
        var title by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("Android") }
        var type by remember { mutableStateOf("Guide") }
        var content by remember { mutableStateOf("") }
        var tags by remember { mutableStateOf("") }
        var errorSig by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddArticle = false },
            title = { Text("New Knowledge Entry") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Title *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ApexDropdownSelector("Category", listOf("Android", "Kotlin", "React", "PHP", "MySQL", "Python", "DevOps", "Nginx", "Troubleshooting", "Business Processes"), category, { category = it }, Modifier.weight(1f))
                        ApexDropdownSelector("Type", listOf("Guide", "SOP", "Troubleshooting", "Snippet"), type, { type = it }, Modifier.weight(1f))
                    }
                    if (type == "Troubleshooting") {
                        OutlinedTextField(value = errorSig, onValueChange = { errorSig = it }, label = { Text("Error Signature") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    OutlinedTextField(value = content, onValueChange = { content = it }, label = { Text("Markdown / Steps / Solution *") }, modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp))
                    OutlinedTextField(value = tags, onValueChange = { tags = it }, label = { Text("Tags (comma separated)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addKnowledgeArticle(title, category, type, content, tags, errorSig)
                        showAddArticle = false
                    },
                    enabled = title.isNotBlank() && content.isNotBlank()
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAddArticle = false }) { Text("Cancel") } }
        )
    }

    ApexDeleteConfirmDialog(target = pendingDelete, onDismiss = { pendingDelete = null })
}

@Composable
fun MarketingStudioScreen(
    state: ApexStudioUiState,
    viewModel: ApexStudioViewModel,
    onAskAiContentDraft: (String) -> Unit,
    onBack: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    var showAddCampaign by remember { mutableStateOf(false) }
    var showAddPost by remember { mutableStateOf(false) }
    var showAddPortfolio by remember { mutableStateOf(false) }
    var editingCampaign by remember { mutableStateOf<MarketingCampaignEntity?>(null) }
    var pendingDelete by remember { mutableStateOf<PendingDeleteTarget?>(null) }

    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val apexColors = LocalApexColors.current
    val currency = state.activeCompany?.currency ?: "INR"
    val masked = state.settings.maskFinancials

    Column(modifier = Modifier.fillMaxSize()) {
        ApexModuleTopBar(
            title = "Apex Marketing Studio",
            subtitle = "${state.campaigns.size} campaigns • ${state.contentPosts.size} posts • ${state.portfolioItems.size} case studies",
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = {
                        when (tab) {
                            0 -> showAddPost = true
                            1 -> showAddCampaign = true
                            else -> showAddPortfolio = true
                        }
                    },
                    modifier = Modifier.minimumInteractiveComponentSize().testTag("marketing_add_button")
                ) {
                    Icon(Icons.Default.AddCircle, contentDescription = "Add Marketing Item", tint = apexColors.cyanAccent)
                }
            }
        )

        ApexTabRow(
            tabs = listOf(
                "Content (${state.contentPosts.size})",
                "Campaigns (${state.campaigns.size})",
                "Portfolio (${state.portfolioItems.size})"
            ),
            selectedIndex = tab,
            onSelect = { tab = it }
        )

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                ApexSurfaceCard(
                    onClick = {
                        onAskAiContentDraft("Prepare a 7-day LinkedIn & Instagram content plan for ${state.activeCompany?.name ?: "our software agency"} promoting Android, React, and website maintenance services for Indian SMEs.")
                    },
                    accentBorder = apexColors.violetAccent.copy(alpha = 0.45f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.weight(1f)) {
                            Icon(Icons.Default.AutoAwesome, contentDescription = null, tint = apexColors.violetAccent)
                            Column {
                                Text("Generate Post Package with Apex AI", style = MaterialTheme.typography.titleSmall)
                                Text("Captions, carousels, CTAs & bilingual EN/HI/MR copy", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        Icon(Icons.Default.ChevronRight, contentDescription = null, tint = apexColors.cyanAccent)
                    }
                }
            }

            if (tab == 0) {
                if (state.contentPosts.isEmpty()) {
                    item {
                        ApexEmptyState(
                            icon = Icons.Default.CalendarMonth,
                            title = "Content calendar is empty",
                            description = "Plan Instagram reels, LinkedIn carousels, case studies, and service promotions without fabricating engagement stats.",
                            actionLabel = "Schedule Post",
                            onAction = { showAddPost = true }
                        )
                    }
                } else {
                    items(state.contentPosts, key = { it.id }) { post ->
                        ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(post.title, style = MaterialTheme.typography.titleMedium)
                                    Text("${post.platform} • ${post.contentType} • ${post.scheduledDate}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                ApexStatusChip(post.status, statusColorFor(post.status))
                            }
                            if (post.caption.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(post.caption, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (post.hashtags.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text(post.hashtags, style = MaterialTheme.typography.labelSmall, color = apexColors.cyanAccent)
                            }
                            Spacer(Modifier.height(8.dp))
                            val postPayload = buildString {
                                appendLine(post.title)
                                if (post.caption.isNotBlank()) {
                                    appendLine()
                                    appendLine(post.caption)
                                }
                                if (post.hashtags.isNotBlank()) {
                                    appendLine()
                                    appendLine(post.hashtags)
                                }
                            }.trim()
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                TextButton(
                                    onClick = { clipboard.setText(AnnotatedString(postPayload)) },
                                    modifier = Modifier.testTag("post_copy_${post.id}")
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Copy")
                                }
                                TextButton(
                                    onClick = {
                                        val share = Intent(Intent.ACTION_SEND).apply {
                                            type = "text/plain"
                                            putExtra(Intent.EXTRA_SUBJECT, "${post.platform} Post: ${post.title}")
                                            putExtra(Intent.EXTRA_TEXT, postPayload)
                                        }
                                        context.startActivity(Intent.createChooser(share, "Share Content Post"))
                                    },
                                    modifier = Modifier.testTag("post_share_${post.id}")
                                ) {
                                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Share")
                                }
                                if (post.status != "Published") {
                                    Spacer(Modifier.weight(1f))
                                    OutlinedButton(
                                        onClick = { viewModel.updateContentPostStatus(post, "Published") },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                                    ) {
                                        Text("Published")
                                    }
                                } else {
                                    Spacer(Modifier.weight(1f))
                                }
                                ApexDeleteIconButton(
                                    contentDescription = "Delete post ${post.title}",
                                    tag = "delete_post_${post.id}",
                                    onClick = {
                                        pendingDelete = PendingDeleteTarget(
                                            section = "Content Post",
                                            label = post.title,
                                            onConfirm = { viewModel.deleteContentPost(post) }
                                        )
                                    }
                                )
                            }
                        }
                    }
                }
            } else if (tab == 1) {
                if (state.campaigns.isEmpty()) {
                    item {
                        ApexEmptyState(
                            icon = Icons.Default.Campaign,
                            title = "No marketing campaigns",
                            description = "Track organic social, referral, SEO, and paid ad campaigns with transparent budgets and lead attribution.",
                            actionLabel = "New Campaign",
                            onAction = { showAddCampaign = true }
                        )
                    }
                } else {
                    items(state.campaigns, key = { it.id }) { camp ->
                        val cMetrics = remember(camp.budgetPaise, camp.actualSpendPaise, camp.leadsGenerated) {
                            BusinessCalculations.calculateCampaignMetrics(camp.budgetPaise, camp.actualSpendPaise, camp.leadsGenerated)
                        }
                        val progress = (cMetrics.budgetUtilizationPercent / 100f).coerceIn(0f, 1f)
                        ApexSurfaceCard(
                            accentBorder = if (cMetrics.isOverBudget) apexColors.warning.copy(alpha = 0.5f) else null,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(camp.name, style = MaterialTheme.typography.titleMedium)
                                    Text("${camp.channel} • Audience: ${camp.targetAudience}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                ApexStatusChip(camp.status, statusColorFor(camp.status))
                            }
                            Spacer(Modifier.height(8.dp))
                            LinearProgressIndicator(
                                progress = { progress },
                                modifier = Modifier.fillMaxWidth(),
                                color = if (cMetrics.isOverBudget) apexColors.warning else apexColors.cyanAccent,
                                trackColor = MaterialTheme.colorScheme.surfaceVariant
                            )
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    "Spend: ${formatInrFromPaise(camp.actualSpendPaise, currency, masked)} / ${formatInrFromPaise(camp.budgetPaise, currency, masked)}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = if (cMetrics.isOverBudget) apexColors.warning else apexColors.cyanAccent
                                )
                                Text(
                                    "${camp.leadsGenerated} leads • CPL ${if (camp.leadsGenerated > 0) formatInrFromPaise(cMetrics.costPerLeadPaise, currency, masked) else "—"}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMonoFontFamily),
                                    color = apexColors.success
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Start: ${camp.startDate} • ${cMetrics.budgetUtilizationPercent}% utilized",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = apexColors.textMuted,
                                    modifier = Modifier.weight(1f)
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedButton(
                                        onClick = { editingCampaign = camp },
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("edit_campaign_${camp.id}")
                                    ) {
                                        Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Update Metrics")
                                    }
                                    ApexDeleteIconButton(
                                        contentDescription = "Delete campaign ${camp.name}",
                                        tag = "delete_campaign_${camp.id}",
                                        onClick = {
                                            pendingDelete = PendingDeleteTarget(
                                                section = "Marketing Campaign",
                                                label = camp.name,
                                                onConfirm = { viewModel.deleteCampaign(camp) }
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                item {
                    ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = apexColors.cyanAccent)
                            Text(
                                "Client Approval Gate: Portfolio case studies remain internal drafts and cannot be shared publicly until written client approval is toggled ON.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
                if (state.portfolioItems.isEmpty()) {
                    item {
                        ApexEmptyState(
                            icon = Icons.Default.CollectionsBookmark,
                            title = "No portfolio case studies yet",
                            description = "Document delivered software projects, tech stacks, and verified outcomes to build approved agency case studies.",
                            actionLabel = "Add Case Study",
                            onAction = { showAddPortfolio = true }
                        )
                    }
                } else {
                    items(state.portfolioItems, key = { it.id }) { item ->
                        ApexSurfaceCard(
                            accentBorder = if (item.clientApprovedForPublic) apexColors.success.copy(alpha = 0.45f) else null,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(item.projectName, style = MaterialTheme.typography.titleMedium)
                                    Text("${item.clientIndustry} • ${item.techStack.ifBlank { "Custom Software" }}", style = MaterialTheme.typography.bodySmall, color = apexColors.cyanAccent)
                                }
                                ApexStatusChip(
                                    if (item.clientApprovedForPublic) "Approved Public" else "Internal Draft",
                                    if (item.clientApprovedForPublic) apexColors.success else apexColors.warning
                                )
                            }
                            if (item.summary.isNotBlank()) {
                                Spacer(Modifier.height(6.dp))
                                Text(item.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            if (item.outcomeMetrics.isNotBlank()) {
                                Spacer(Modifier.height(4.dp))
                                Text("Outcomes: ${item.outcomeMetrics}", style = MaterialTheme.typography.labelSmall, color = apexColors.success)
                            }
                            Spacer(Modifier.height(8.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Switch(
                                        checked = item.clientApprovedForPublic,
                                        onCheckedChange = { viewModel.togglePortfolioPublicApproval(item, it) }
                                    )
                                    Text("Client Approved", style = MaterialTheme.typography.labelMedium)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    OutlinedButton(
                                        onClick = {
                                            ApexPdfPrintEngine.printPortfolioCaseStudy(
                                                context = context,
                                                item = item,
                                                company = state.activeCompany
                                            )
                                        },
                                        enabled = item.clientApprovedForPublic,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("print_case_study_${item.id}")
                                    ) {
                                        Icon(Icons.Default.Print, contentDescription = "Print Case Study PDF", modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("PDF")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val md = ApexExportEngine.buildPortfolioCaseStudyMarkdown(
                                                item = item,
                                                companyName = state.activeCompany?.name ?: "Apex Business Studio"
                                            )
                                            if (md != null) {
                                                val share = Intent(Intent.ACTION_SEND).apply {
                                                    type = "text/plain"
                                                    putExtra(Intent.EXTRA_SUBJECT, "Case Study: ${item.projectName}")
                                                    putExtra(Intent.EXTRA_TEXT, md)
                                                }
                                                context.startActivity(Intent.createChooser(share, "Share Case Study"))
                                            }
                                        },
                                        enabled = item.clientApprovedForPublic,
                                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                        modifier = Modifier.testTag("share_case_study_${item.id}")
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Share")
                                    }
                                    ApexDeleteIconButton(
                                        contentDescription = "Delete case study ${item.projectName}",
                                        tag = "delete_portfolio_${item.id}",
                                        onClick = {
                                            pendingDelete = PendingDeleteTarget(
                                                section = "Portfolio Case Study",
                                                label = item.projectName,
                                                onConfirm = { viewModel.deletePortfolioItem(item) }
                                            )
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddCampaign) {
        var name by remember { mutableStateOf("") }
        var channel by remember { mutableStateOf("LinkedIn") }
        var audience by remember { mutableStateOf("Interior Contractors & SMEs") }
        var budget by remember { mutableStateOf("15000") }
        AlertDialog(
            onDismissRequest = { showAddCampaign = false },
            title = { Text("New Marketing Campaign") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Campaign Name *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    ApexDropdownSelector("Channel", listOf("LinkedIn", "Instagram", "WhatsApp Business", "SEO / Blog", "Paid Ads", "Referral"), channel, { channel = it })
                    OutlinedTextField(value = audience, onValueChange = { audience = it }, label = { Text("Target Audience") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = budget, onValueChange = { budget = it }, label = { Text("Budget") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addCampaign(name, channel, audience, budget.toDoubleOrNull() ?: 0.0)
                        showAddCampaign = false
                    },
                    enabled = name.isNotBlank()
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showAddCampaign = false }) { Text("Cancel") } }
        )
    }

    if (showAddPost) {
        var title by remember { mutableStateOf("") }
        var platform by remember { mutableStateOf("LinkedIn") }
        var type by remember { mutableStateOf("Carousel") }
        var date by remember { mutableStateOf("") }
        var caption by remember { mutableStateOf("") }
        var tags by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddPost = false },
            title = { Text("Schedule Content Post") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Post Topic / Title *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        ApexDropdownSelector("Platform", listOf("LinkedIn", "Instagram", "Facebook", "YouTube", "X", "Blog"), platform, { platform = it }, Modifier.weight(1f))
                        ApexDropdownSelector("Format", listOf("Carousel", "Image Post", "Reel", "Case Study", "Article"), type, { type = it }, Modifier.weight(1f))
                    }
                    OutlinedTextField(value = date, onValueChange = { date = it }, label = { Text("Schedule Date (DD-MM-YYYY)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = caption, onValueChange = { caption = it }, label = { Text("Caption Draft") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = tags, onValueChange = { tags = it }, label = { Text("Hashtags") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addContentPost(title, platform, type, date, caption, tags)
                        showAddPost = false
                    },
                    enabled = title.isNotBlank()
                ) { Text("Schedule") }
            },
            dismissButton = { TextButton(onClick = { showAddPost = false }) { Text("Cancel") } }
        )
    }

    if (showAddPortfolio) {
        var selectedProjectName by remember { mutableStateOf("Custom Entry") }
        var projectName by remember { mutableStateOf("") }
        var industry by remember { mutableStateOf("Retail & B2B") }
        var techStack by remember { mutableStateOf("Kotlin, Jetpack Compose, PHP, MySQL") }
        var summary by remember { mutableStateOf("") }
        var outcomes by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddPortfolio = false },
            title = { Text("New Portfolio Case Study") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.projects.isNotEmpty()) {
                        ApexDropdownSelector(
                            label = "Link Existing Project",
                            options = listOf("Custom Entry") + state.projects.map { it.name },
                            selected = selectedProjectName,
                            onSelected = { chosen ->
                                selectedProjectName = chosen
                                val proj = state.projects.firstOrNull { it.name == chosen }
                                if (proj != null) {
                                    projectName = proj.name
                                    if (proj.techStack.isNotBlank()) techStack = proj.techStack
                                }
                            }
                        )
                    }
                    OutlinedTextField(value = projectName, onValueChange = { projectName = it }, label = { Text("Case Study / Project Title *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = industry, onValueChange = { industry = it }, label = { Text("Client Industry") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = techStack, onValueChange = { techStack = it }, label = { Text("Tech Stack") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = summary, onValueChange = { summary = it }, label = { Text("Problem & Solution Summary") }, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = outcomes, onValueChange = { outcomes = it }, label = { Text("Verified Outcome Metrics") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val pid = state.projects.firstOrNull { it.name == selectedProjectName }?.id
                        viewModel.addPortfolioCaseStudy(pid, projectName, industry, techStack, summary, outcomes)
                        showAddPortfolio = false
                    },
                    enabled = projectName.isNotBlank()
                ) { Text("Save Draft") }
            },
            dismissButton = { TextButton(onClick = { showAddPortfolio = false }) { Text("Cancel") } }
        )
    }

    editingCampaign?.let { camp ->
        var status by remember(camp.id) { mutableStateOf(camp.status) }
        var spendText by remember(camp.id) { mutableStateOf(String.format(java.util.Locale.US, "%.2f", camp.actualSpendPaise / 100.0)) }
        var leadsText by remember(camp.id) { mutableStateOf(camp.leadsGenerated.toString()) }

        AlertDialog(
            onDismissRequest = { editingCampaign = null },
            title = { Text("Update Campaign Performance") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(camp.name, style = MaterialTheme.typography.titleSmall, color = apexColors.cyanAccent)
                    ApexDropdownSelector(
                        label = "Campaign Status",
                        options = listOf("Planned", "Active", "Paused", "Completed"),
                        selected = status,
                        onSelected = { status = it }
                    )
                    OutlinedTextField(
                        value = spendText,
                        onValueChange = { spendText = it },
                        label = { Text("Actual Spend ($currency)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = leadsText,
                        onValueChange = { leadsText = it },
                        label = { Text("Attributed Leads Generated") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateCampaignPerformance(
                            campaign = camp,
                            status = status,
                            actualSpendRupees = spendText.toDoubleOrNull() ?: (camp.actualSpendPaise / 100.0),
                            leadsGenerated = leadsText.toIntOrNull() ?: camp.leadsGenerated
                        )
                        editingCampaign = null
                    }
                ) { Text("Save Metrics") }
            },
            dismissButton = { TextButton(onClick = { editingCampaign = null }) { Text("Cancel") } }
        )
    }

    ApexDeleteConfirmDialog(target = pendingDelete, onDismiss = { pendingDelete = null })
}
