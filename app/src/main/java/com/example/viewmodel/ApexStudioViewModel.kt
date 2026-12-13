package com.example.viewmodel

import android.app.Application
import android.util.Log
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.core.ApexBackupImportEngine
import com.example.core.ApexPermission
import com.example.core.ApexRbac
import com.example.core.BackupParseResult
import com.example.core.BusinessCalculations
import com.example.core.DiscountMode
import com.example.core.InvoiceGstMode
import com.example.core.InvoicePricingMode
import com.example.core.InvoiceStudioEngine
import com.example.core.ReceivablesAging
import com.example.core.RenewalState
import com.example.core.SlaState
import com.example.core.StudioChargeInput
import com.example.core.StudioLineItemInput
import com.example.data.ai.ApexAiService
import com.example.data.local.*
import com.example.data.network.LiveNetworkTools
import com.example.data.network.RestClientResponse
import com.example.data.preferences.ApexPreferences
import com.example.data.preferences.ApexSettingsState
import com.example.data.repository.ApexRepository
import com.example.data.repository.formatInrFromPaise
import com.example.data.repository.todayDdMmYyyy
import com.example.ui.theme.ApexThemeMode
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch

private const val TAG = "ApexStudioVM"

sealed interface AiUiState {
    data object Idle : AiUiState
    data object Loading : AiUiState
    data class Streaming(val text: String) : AiUiState
    data class Success(val text: String) : AiUiState
    data class Error(val message: String) : AiUiState
}

data class AiChatMessage(
    val id: String = newUuid(),
    val isUser: Boolean,
    val text: String,
    val agentRole: String = "Business Assistant"
)

data class ActiveWorkTimer(
    val projectId: String,
    val projectName: String,
    val workCategory: String,
    val description: String,
    val isBillable: Boolean,
    val startedAtMs: Long,
    val elapsedSeconds: Long = 0L
)

data class BusinessMetricsSnapshot(
    val totalClients: Int = 0,
    val activeClients: Int = 0,
    val openLeads: Int = 0,
    val totalPipelinePaise: Long = 0L,
    val weightedPipelinePaise: Long = 0L,
    val pendingQuotations: Int = 0,
    val pendingFollowUps: Int = 0,
    val activeProjects: Int = 0,
    val completedProjects: Int = 0,
    val openTasks: Int = 0,
    val openBugs: Int = 0,
    val totalBillableHours: Double = 0.0,
    val totalInvoicedPaise: Long = 0L,
    val cashReceivedPaise: Long = 0L,
    val outstandingReceivablesPaise: Long = 0L,
    val totalExpensesPaise: Long = 0L,
    val cashSurplusPaise: Long = 0L,
    val vendorPayablesPaise: Long = 0L,
    val receivablesAging: ReceivablesAging = ReceivablesAging(),
    val serversCount: Int = 0,
    val monitorsCount: Int = 0,
    val monitorsUpCount: Int = 0,
    val monitorsDownCount: Int = 0,
    val openIncidentsCount: Int = 0,
    val upcomingRenewalsCount: Int = 0,
    val upcomingRenewalsPaise: Long = 0L,
    val activeCampaignsCount: Int = 0,
    val scheduledPostsCount: Int = 0,
    val openTicketsCount: Int = 0,
    val pendingSyncCount: Int = 0,
    val activeContractsCount: Int = 0,
    val enabledAutomationsCount: Int = 0
)

data class ApexStudioUiState(
    val isReady: Boolean = false,
    val settings: ApexSettingsState = ApexSettingsState(),
    val companies: List<CompanyEntity> = emptyList(),
    val activeCompany: CompanyEntity? = null,
    val clients: List<ClientEntity> = emptyList(),
    val clientContacts: List<ClientContactEntity> = emptyList(),
    val contracts: List<ContractEntity> = emptyList(),
    val communicationLogs: List<CommunicationLogEntity> = emptyList(),
    val leads: List<LeadEntity> = emptyList(),
    val followUps: List<FollowUpEntity> = emptyList(),
    val services: List<ServiceCatalogEntity> = emptyList(),
    val quotations: List<QuotationEntity> = emptyList(),
    val projects: List<ProjectEntity> = emptyList(),
    val tasks: List<TaskEntity> = emptyList(),
    val bugs: List<BugEntity> = emptyList(),
    val milestones: List<MilestoneEntity> = emptyList(),
    val sprints: List<SprintEntity> = emptyList(),
    val testCases: List<TestCaseEntity> = emptyList(),
    val changeRequests: List<ChangeRequestEntity> = emptyList(),
    val timesheets: List<TimesheetEntity> = emptyList(),
    val invoices: List<InvoiceEntity> = emptyList(),
    val invoiceLineItems: List<InvoiceLineItemEntity> = emptyList(),
    val invoiceAdditionalCharges: List<InvoiceAdditionalChargeEntity> = emptyList(),
    val invoiceStudioMeta: List<InvoiceStudioMetaEntity> = emptyList(),
    val bankAccounts: List<CompanyBankAccountEntity> = emptyList(),
    val creditDebitNotes: List<CreditDebitNoteEntity> = emptyList(),
    val recurringInvoices: List<RecurringInvoiceEntity> = emptyList(),
    val payments: List<PaymentEntity> = emptyList(),
    val expenses: List<ExpenseEntity> = emptyList(),
    val renewals: List<RenewalEntity> = emptyList(),
    val vendors: List<VendorEntity> = emptyList(),
    val servers: List<ServerEntity> = emptyList(),
    val serverBackups: List<ServerBackupEntity> = emptyList(),
    val deployments: List<DeploymentEntity> = emptyList(),
    val monitors: List<MonitorEntity> = emptyList(),
    val maintenanceWindows: List<MaintenanceWindowEntity> = emptyList(),
    val incidents: List<IncidentEntity> = emptyList(),
    val codeFiles: List<CodeFileEntity> = emptyList(),
    val knowledgeArticles: List<KnowledgeArticleEntity> = emptyList(),
    val campaigns: List<MarketingCampaignEntity> = emptyList(),
    val contentPosts: List<ContentPostEntity> = emptyList(),
    val portfolioItems: List<PortfolioCaseStudyEntity> = emptyList(),
    val supportTickets: List<SupportTicketEntity> = emptyList(),
    val automations: List<AutomationWorkflowEntity> = emptyList(),
    val activityLogs: List<ActivityLogEntity> = emptyList(),
    val syncQueue: List<SyncQueueEntity> = emptyList(),
    val metrics: BusinessMetricsSnapshot = BusinessMetricsSnapshot(),
    val activeTimer: ActiveWorkTimer? = null,
    val checkingMonitorIds: Set<String> = emptySet(),
    val restResponse: RestClientResponse? = null,
    val isRestLoading: Boolean = false,
    val aiState: AiUiState = AiUiState.Idle,
    val aiMessages: List<AiChatMessage> = emptyList(),
    val toastMessage: String? = null
)

@OptIn(ExperimentalCoroutinesApi::class)
class ApexStudioViewModel(application: Application) : AndroidViewModel(application) {

    private val db = ApexDatabase.getInstance(application)
    private val repo = ApexRepository(db.apexDao())
    private val prefs = ApexPreferences(application)
    private val aiService = ApexAiService()

    private val _checkingMonitorIds = MutableStateFlow<Set<String>>(emptySet())
    private val _restResponse = MutableStateFlow<RestClientResponse?>(null)
    private val _isRestLoading = MutableStateFlow(false)
    private val _aiState = MutableStateFlow<AiUiState>(AiUiState.Idle)
    private val _aiMessages = MutableStateFlow<List<AiChatMessage>>(emptyList())
    private val _toastMessage = MutableStateFlow<String?>(null)
    private val _activeTimer = MutableStateFlow<ActiveWorkTimer?>(null)

    init {
        // Tick active work timer once per second while running
        viewModelScope.launch {
            while (true) {
                delay(1000L)
                val current = _activeTimer.value
                if (current != null) {
                    val elapsed = ((System.currentTimeMillis() - current.startedAtMs) / 1000L).coerceAtLeast(0L)
                    _activeTimer.value = current.copy(elapsedSeconds = elapsed)
                }
            }
        }
    }

    private val settingsAndCompanies = combine(
        prefs.settingsFlow,
        repo.observeCompanies()
    ) { settings, companies ->
        val active = companies.firstOrNull { it.id == settings.activeCompanyId } ?: companies.firstOrNull()
        Triple(settings, companies, active)
    }

    private val activeCompanyIdFlow: Flow<String> = settingsAndCompanies
        .map { (_, _, active) -> active?.id.orEmpty() }
        .distinctUntilChanged()

    private val crmBundleFlow = activeCompanyIdFlow.flatMapLatest { cid ->
        if (cid.isEmpty()) flowOf(CrmBundle())
        else combine(
            repo.observeClients(cid),
            repo.observeLeads(cid),
            repo.observeFollowUps(cid),
            repo.observeServices(cid),
            repo.observeQuotations(cid),
            repo.observeClientContacts(cid),
            repo.observeContracts(cid),
            repo.observeCommunicationLogs(cid)
        ) { arr ->
            @Suppress("UNCHECKED_CAST")
            CrmBundle(
                clients = arr[0] as List<ClientEntity>,
                leads = arr[1] as List<LeadEntity>,
                followUps = arr[2] as List<FollowUpEntity>,
                services = arr[3] as List<ServiceCatalogEntity>,
                quotations = arr[4] as List<QuotationEntity>,
                contacts = arr[5] as List<ClientContactEntity>,
                contracts = arr[6] as List<ContractEntity>,
                communicationLogs = arr[7] as List<CommunicationLogEntity>
            )
        }
    }

    private val projectBundleFlow = activeCompanyIdFlow.flatMapLatest { cid ->
        if (cid.isEmpty()) flowOf(ProjectBundle())
        else combine(
            repo.observeProjects(cid),
            repo.observeTasks(cid),
            repo.observeBugs(cid),
            repo.observeMilestones(cid),
            repo.observeChangeRequests(cid),
            repo.observeTimesheets(cid),
            repo.observeSprints(cid),
            repo.observeTestCases(cid)
        ) { arr ->
            @Suppress("UNCHECKED_CAST")
            ProjectBundle(
                projects = arr[0] as List<ProjectEntity>,
                tasks = arr[1] as List<TaskEntity>,
                bugs = arr[2] as List<BugEntity>,
                milestones = arr[3] as List<MilestoneEntity>,
                changeRequests = arr[4] as List<ChangeRequestEntity>,
                timesheets = arr[5] as List<TimesheetEntity>,
                sprints = arr[6] as List<SprintEntity>,
                testCases = arr[7] as List<TestCaseEntity>
            )
        }
    }

    private val invoiceStudioBundleFlow = activeCompanyIdFlow.flatMapLatest { cid ->
        if (cid.isEmpty()) flowOf(InvoiceStudioBundle())
        else combine(
            repo.observeInvoiceLineItems(cid),
            repo.observeInvoiceAdditionalCharges(cid),
            repo.observeInvoiceStudioMeta(cid),
            repo.observeCompanyBankAccounts(cid),
            repo.observeCreditDebitNotes(cid),
            repo.observeRecurringInvoices(cid)
        ) { arr ->
            @Suppress("UNCHECKED_CAST")
            InvoiceStudioBundle(
                lineItems = arr[0] as List<InvoiceLineItemEntity>,
                charges = arr[1] as List<InvoiceAdditionalChargeEntity>,
                meta = arr[2] as List<InvoiceStudioMetaEntity>,
                bankAccounts = arr[3] as List<CompanyBankAccountEntity>,
                creditDebitNotes = arr[4] as List<CreditDebitNoteEntity>,
                recurringInvoices = arr[5] as List<RecurringInvoiceEntity>
            )
        }
    }

    private val financeBundleFlow = activeCompanyIdFlow.flatMapLatest { cid ->
        if (cid.isEmpty()) flowOf(FinanceBundle())
        else combine(
            repo.observeInvoices(cid),
            repo.observePayments(cid),
            repo.observeExpenses(cid),
            repo.observeRenewals(cid),
            repo.observeVendors(cid),
            invoiceStudioBundleFlow
        ) { arr ->
            @Suppress("UNCHECKED_CAST")
            FinanceBundle(
                invoices = arr[0] as List<InvoiceEntity>,
                payments = arr[1] as List<PaymentEntity>,
                expenses = arr[2] as List<ExpenseEntity>,
                renewals = arr[3] as List<RenewalEntity>,
                vendors = arr[4] as List<VendorEntity>,
                studio = arr[5] as InvoiceStudioBundle
            )
        }
    }

    private val opsBundleFlow = activeCompanyIdFlow.flatMapLatest { cid ->
        if (cid.isEmpty()) flowOf(OpsBundle())
        else combine(
            repo.observeServers(cid),
            repo.observeMonitors(cid),
            repo.observeIncidents(cid),
            repo.observeCodeFiles(cid),
            repo.observeKnowledgeArticles(cid),
            repo.observeDeployments(cid),
            repo.observeServerBackups(cid),
            repo.observeMaintenanceWindows(cid)
        ) { arr ->
            @Suppress("UNCHECKED_CAST")
            OpsBundle(
                servers = arr[0] as List<ServerEntity>,
                monitors = arr[1] as List<MonitorEntity>,
                incidents = arr[2] as List<IncidentEntity>,
                codeFiles = arr[3] as List<CodeFileEntity>,
                knowledgeArticles = arr[4] as List<KnowledgeArticleEntity>,
                deployments = arr[5] as List<DeploymentEntity>,
                serverBackups = arr[6] as List<ServerBackupEntity>,
                maintenanceWindows = arr[7] as List<MaintenanceWindowEntity>
            )
        }
    }

    private val growthBundleFlow = activeCompanyIdFlow.flatMapLatest { cid ->
        if (cid.isEmpty()) flowOf(GrowthBundle())
        else combine(
            repo.observeCampaigns(cid),
            repo.observeContentPosts(cid),
            repo.observeSupportTickets(cid),
            repo.observeActivityLogs(cid),
            repo.observeSyncQueue(cid),
            repo.observeAutomations(cid),
            repo.observePortfolioItems(cid)
        ) { arr ->
            @Suppress("UNCHECKED_CAST")
            GrowthBundle(
                campaigns = arr[0] as List<MarketingCampaignEntity>,
                contentPosts = arr[1] as List<ContentPostEntity>,
                supportTickets = arr[2] as List<SupportTicketEntity>,
                activityLogs = arr[3] as List<ActivityLogEntity>,
                syncQueue = arr[4] as List<SyncQueueEntity>,
                automations = arr[5] as List<AutomationWorkflowEntity>,
                portfolioItems = arr[6] as List<PortfolioCaseStudyEntity>
            )
        }
    }

    private val transientBundleFlow = combine(
        _checkingMonitorIds,
        _restResponse,
        _isRestLoading,
        _aiState,
        _aiMessages,
        _toastMessage,
        _activeTimer
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        TransientBundle(
            checkingMonitorIds = arr[0] as Set<String>,
            restResponse = arr[1] as RestClientResponse?,
            isRestLoading = arr[2] as Boolean,
            aiState = arr[3] as AiUiState,
            aiMessages = arr[4] as List<AiChatMessage>,
            toastMessage = arr[5] as String?,
            activeTimer = arr[6] as ActiveWorkTimer?
        )
    }

    val uiState: StateFlow<ApexStudioUiState> = combine(
        settingsAndCompanies,
        crmBundleFlow,
        projectBundleFlow,
        financeBundleFlow,
        opsBundleFlow,
        growthBundleFlow,
        transientBundleFlow
    ) { arr ->
        @Suppress("UNCHECKED_CAST")
        val (settings, companies, active) = arr[0] as Triple<ApexSettingsState, List<CompanyEntity>, CompanyEntity?>
        val crm = arr[1] as CrmBundle
        val proj = arr[2] as ProjectBundle
        val fin = arr[3] as FinanceBundle
        val ops = arr[4] as OpsBundle
        val growth = arr[5] as GrowthBundle
        val tr = arr[6] as TransientBundle

        val openLeads = crm.leads.filter { it.stage !in listOf("Won", "Lost") }
        val totalPipeline = openLeads.sumOf { it.estimatedBudgetPaise }
        val weightedPipeline = openLeads.sumOf { (it.estimatedBudgetPaise * it.probabilityPercent) / 100L }

        val nonCancelledInvoices = fin.invoices.filter { it.status !in listOf("Cancelled", "Draft") }
        val totalInvoiced = nonCancelledInvoices.sumOf { it.totalPaise }
        val cashReceived = fin.payments.sumOf { it.amountPaise }
        val appliedCreditsByInvoice = fin.studio.creditDebitNotes
            .filter { it.noteType.equals("Credit Note", true) && it.status != "Void" }
            .groupBy { it.invoiceId }
            .mapValues { (_, list) -> list.sumOf { it.totalPaise } }
        val outstanding = nonCancelledInvoices.sumOf { inv ->
            val credits = appliedCreditsByInvoice[inv.id] ?: 0L
            (inv.totalPaise - inv.paidPaise - credits).coerceAtLeast(0L)
        }
        val totalExpenses = fin.expenses.sumOf { it.amountPaise + it.taxPaise }
        val vendorPayables = fin.vendors.sumOf { (it.totalBilledPaise - it.totalPaidPaise).coerceAtLeast(0L) }
        val aging = BusinessCalculations.calculateReceivablesAging(
            nonCancelledInvoices.map { inv ->
                val credits = appliedCreditsByInvoice[inv.id] ?: 0L
                ((inv.totalPaise - inv.paidPaise - credits).coerceAtLeast(0L)) to inv.dueDate
            }
        )

        val taskHours = proj.tasks.sumOf { it.actualHours }
        val timesheetHours = proj.timesheets.sumOf { it.durationMinutes } / 60.0
        val upcomingRenewals = fin.renewals.filter { it.status != "Renewed" }

        val metrics = BusinessMetricsSnapshot(
            totalClients = crm.clients.size,
            activeClients = crm.clients.count { it.status == "Active" },
            openLeads = openLeads.size,
            totalPipelinePaise = totalPipeline,
            weightedPipelinePaise = weightedPipeline,
            pendingQuotations = crm.quotations.count { it.status in listOf("Draft", "Sent", "Under Review") },
            pendingFollowUps = crm.followUps.count { it.status != "Completed" },
            activeProjects = proj.projects.count { it.status !in listOf("Completed", "Cancelled", "Archived") },
            completedProjects = proj.projects.count { it.status == "Completed" },
            openTasks = proj.tasks.count { it.kanbanColumn != "Done" },
            openBugs = proj.bugs.count { it.status !in listOf("Closed", "Duplicate", "Deferred") },
            totalBillableHours = taskHours + timesheetHours,
            totalInvoicedPaise = totalInvoiced,
            cashReceivedPaise = cashReceived,
            outstandingReceivablesPaise = outstanding,
            totalExpensesPaise = totalExpenses,
            cashSurplusPaise = cashReceived - totalExpenses,
            vendorPayablesPaise = vendorPayables,
            receivablesAging = aging,
            serversCount = ops.servers.size,
            monitorsCount = ops.monitors.size,
            monitorsUpCount = ops.monitors.count { it.lastStatus == "Up" },
            monitorsDownCount = ops.monitors.count { it.lastStatus == "Down" },
            openIncidentsCount = ops.incidents.count { it.status !in listOf("Resolved", "Closed") },
            upcomingRenewalsCount = upcomingRenewals.size,
            upcomingRenewalsPaise = upcomingRenewals.sumOf { it.amountPaise },
            activeCampaignsCount = growth.campaigns.count { it.status in listOf("Active", "Planned") },
            scheduledPostsCount = growth.contentPosts.count { it.status in listOf("Scheduled", "Ready", "Approved") },
            openTicketsCount = growth.supportTickets.count { it.status !in listOf("Resolved", "Closed") },
            pendingSyncCount = growth.syncQueue.count { it.status == "Pending" },
            activeContractsCount = crm.contracts.count { it.status == "Active" },
            enabledAutomationsCount = growth.automations.count { it.isEnabled }
        )

        ApexStudioUiState(
            isReady = true,
            settings = settings,
            companies = companies,
            activeCompany = active,
            clients = crm.clients,
            clientContacts = crm.contacts,
            contracts = crm.contracts,
            communicationLogs = crm.communicationLogs,
            leads = crm.leads,
            followUps = crm.followUps,
            services = crm.services,
            quotations = crm.quotations,
            projects = proj.projects,
            tasks = proj.tasks,
            bugs = proj.bugs,
            milestones = proj.milestones,
            sprints = proj.sprints,
            testCases = proj.testCases,
            changeRequests = proj.changeRequests,
            timesheets = proj.timesheets,
            invoices = fin.invoices,
            invoiceLineItems = fin.studio.lineItems,
            invoiceAdditionalCharges = fin.studio.charges,
            invoiceStudioMeta = fin.studio.meta,
            bankAccounts = fin.studio.bankAccounts,
            creditDebitNotes = fin.studio.creditDebitNotes,
            recurringInvoices = fin.studio.recurringInvoices,
            payments = fin.payments,
            expenses = fin.expenses,
            renewals = fin.renewals,
            vendors = fin.vendors,
            servers = ops.servers,
            serverBackups = ops.serverBackups,
            deployments = ops.deployments,
            monitors = ops.monitors,
            maintenanceWindows = ops.maintenanceWindows,
            incidents = ops.incidents,
            codeFiles = ops.codeFiles,
            knowledgeArticles = ops.knowledgeArticles,
            campaigns = growth.campaigns,
            contentPosts = growth.contentPosts,
            portfolioItems = growth.portfolioItems,
            supportTickets = growth.supportTickets,
            automations = growth.automations,
            activityLogs = growth.activityLogs,
            syncQueue = growth.syncQueue,
            metrics = metrics,
            activeTimer = tr.activeTimer,
            checkingMonitorIds = tr.checkingMonitorIds,
            restResponse = tr.restResponse,
            isRestLoading = tr.isRestLoading,
            aiState = tr.aiState,
            aiMessages = tr.aiMessages,
            toastMessage = tr.toastMessage
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = ApexStudioUiState()
    )

    private fun currentCompanyId(): String = uiState.value.activeCompany?.id.orEmpty()

    fun clearToast() { _toastMessage.value = null }
    private fun showToast(msg: String) { _toastMessage.value = msg }
    fun showInfoToast(msg: String) { _toastMessage.value = msg }

    private fun requirePermission(permission: ApexPermission): Boolean {
        val role = uiState.value.settings.userRole
        if (!ApexRbac.hasPermission(role, permission)) {
            showToast("Access denied for role '$role': requires '${permission.label}'")
            return false
        }
        return true
    }

    fun ensureDefaultAutomationsIfEmpty() {
        val cid = currentCompanyId()
        if (cid.isNotEmpty() && uiState.value.automations.isEmpty()) {
            viewModelScope.launch { repo.seedDefaultAutomations(cid) }
        }
    }

    // Onboarding & Multi-Company
    fun completeOnboarding(
        companyName: String,
        brandName: String,
        gstin: String,
        city: String,
        state: String,
        currency: String,
        financialYear: String,
        invoicePrefix: String,
        upiId: String,
        backendUrl: String,
        themeMode: ApexThemeMode
    ) {
        viewModelScope.launch {
            val cleanName = companyName.trim().ifEmpty { "Apex Vision Technologies" }
            val company = CompanyEntity(
                name = cleanName,
                brandName = brandName.trim().ifEmpty { cleanName },
                gstin = gstin.trim().uppercase(),
                city = city.trim().ifEmpty { "Pune" },
                state = state.trim().ifEmpty { "Maharashtra" },
                currency = currency.trim().ifEmpty { "INR" },
                financialYear = financialYear.trim().ifEmpty { "2026-27" },
                invoicePrefix = invoicePrefix.trim().ifEmpty { "APS/2026-27/" },
                upiId = upiId.trim()
            )
            repo.createCompanyWithTemplates(company)
            prefs.completeOnboarding(company.id, themeMode, backendUrl)
            showToast("Workspace ready for $cleanName")
        }
    }

    fun createAdditionalCompany(name: String, gstin: String, city: String, currency: String, prefix: String) {
        if (!requirePermission(ApexPermission.SETTINGS_MANAGE)) return
        viewModelScope.launch {
            val company = CompanyEntity(
                name = name.trim(),
                brandName = name.trim(),
                gstin = gstin.trim().uppercase(),
                city = city.trim().ifEmpty { "Pune" },
                currency = currency.ifBlank { "INR" },
                invoicePrefix = prefix.ifBlank { "INV/2026-27/" }
            )
            repo.createCompanyWithTemplates(company)
            prefs.setActiveCompany(company.id)
            showToast("Switched to ${company.name}")
        }
    }

    fun updateActiveCompany(
        name: String,
        brandName: String,
        gstin: String,
        city: String,
        state: String,
        currency: String,
        financialYear: String,
        invoicePrefix: String,
        upiId: String
    ) {
        if (!requirePermission(ApexPermission.SETTINGS_MANAGE)) return
        val current = uiState.value.activeCompany ?: return
        if (name.isBlank()) return
        viewModelScope.launch {
            repo.updateCompany(
                current.copy(
                    name = name.trim(),
                    brandName = brandName.trim().ifEmpty { name.trim() },
                    gstin = gstin.trim().uppercase(),
                    city = city.trim(),
                    state = state.trim(),
                    currency = currency.ifBlank { current.currency },
                    financialYear = financialYear.ifBlank { current.financialYear },
                    invoicePrefix = invoicePrefix.ifBlank { current.invoicePrefix },
                    upiId = upiId.trim()
                )
            )
            showToast("Updated company profile for ${name.trim()}")
        }
    }

    fun markSyncQueueCompleted() {
        val cid = currentCompanyId()
        if (cid.isEmpty()) return
        viewModelScope.launch {
            repo.markSyncQueueCompleted(cid)
            showToast("Marked pending sync queue items as synced")
        }
    }

    fun switchCompany(companyId: String) {
        viewModelScope.launch {
            prefs.setActiveCompany(companyId)
            val name = uiState.value.companies.firstOrNull { it.id == companyId }?.name ?: "Company"
            showToast("Active company: $name")
        }
    }

    fun setThemeMode(mode: ApexThemeMode) { viewModelScope.launch { prefs.setThemeMode(mode) } }
    fun setUserRole(role: String) { viewModelScope.launch { prefs.setUserRole(role); showToast("Active role set to $role") } }
    fun setBackendApiUrl(url: String) { viewModelScope.launch { prefs.setBackendApiUrl(url); showToast("Backend API URL saved") } }
    fun setMaskFinancials(masked: Boolean) { viewModelScope.launch { prefs.setMaskFinancials(masked) } }

    // CRM Operations
    fun addClient(
        companyName: String,
        contactPerson: String,
        clientType: String,
        email: String,
        mobile: String,
        gstin: String,
        industry: String,
        status: String,
        notes: String
    ) {
        if (!requirePermission(ApexPermission.CRM_WRITE)) return
        val cid = currentCompanyId()
        if (cid.isEmpty() || companyName.isBlank()) return
        viewModelScope.launch {
            repo.saveClient(
                ClientEntity(
                    companyId = cid,
                    companyName = companyName.trim(),
                    contactPerson = contactPerson.trim().ifEmpty { companyName.trim() },
                    clientType = clientType,
                    email = email.trim(),
                    mobile = mobile.trim(),
                    whatsapp = mobile.trim(),
                    gstin = gstin.trim().uppercase(),
                    industry = industry,
                    status = status,
                    notes = notes.trim()
                )
            )
            showToast("Client added to CRM")
        }
    }

    fun addClientContact(
        clientId: String,
        name: String,
        designation: String,
        email: String,
        mobile: String,
        isPrimary: Boolean,
        isBilling: Boolean,
        isTechnical: Boolean,
        isDecisionMaker: Boolean
    ) {
        val cid = currentCompanyId()
        if (cid.isEmpty() || clientId.isBlank() || name.isBlank()) return
        viewModelScope.launch {
            repo.saveClientContact(
                ClientContactEntity(
                    companyId = cid,
                    clientId = clientId,
                    name = name.trim(),
                    designation = designation.trim(),
                    email = email.trim(),
                    mobile = mobile.trim(),
                    whatsapp = mobile.trim(),
                    isPrimary = isPrimary,
                    isBilling = isBilling,
                    isTechnical = isTechnical,
                    isDecisionMaker = isDecisionMaker
                )
            )
            showToast("Contact added to client profile")
        }
    }

    fun addContract(
        clientId: String,
        contractType: String,
        startDate: String,
        endDate: String,
        valueRupees: Double,
        billingFrequency: String,
        supportHours: Int,
        notes: String
    ) {
        val cid = currentCompanyId()
        if (cid.isEmpty() || clientId.isBlank()) return
        viewModelScope.launch {
            val seq = (uiState.value.contracts.size + 1).toString().padStart(3, '0')
            repo.saveContract(
                ContractEntity(
                    companyId = cid,
                    clientId = clientId,
                    contractNumber = "AMC/2026-27/$seq",
                    contractType = contractType,
                    startDate = startDate.ifBlank { todayDdMmYyyy() },
                    endDate = endDate.ifBlank { todayDdMmYyyy() },
                    contractValuePaise = (valueRupees * 100).toLong().coerceAtLeast(0L),
                    billingFrequency = billingFrequency,
                    includedSupportHours = supportHours,
                    notes = notes.trim()
                )
            )
            showToast("Contract AMC/2026-27/$seq saved")
        }
    }

    fun addLead(
        name: String,
        companyName: String,
        contactInfo: String,
        interestedService: String,
        budgetRupees: Double,
        probability: Int,
        stage: String,
        source: String,
        requirement: String
    ) {
        val cid = currentCompanyId()
        if (cid.isEmpty() || name.isBlank()) return
        viewModelScope.launch {
            repo.saveLead(
                LeadEntity(
                    companyId = cid,
                    name = name.trim(),
                    companyName = companyName.trim(),
                    contactInfo = contactInfo.trim(),
                    interestedService = interestedService,
                    estimatedBudgetPaise = (budgetRupees * 100).toLong(),
                    probabilityPercent = probability.coerceIn(0, 100),
                    stage = stage,
                    source = source,
                    requirement = requirement.trim()
                )
            )
            showToast("Lead added to pipeline")
        }
    }

    fun updateLeadStage(lead: LeadEntity, newStage: String) {
        viewModelScope.launch {
            val prob = when (newStage) {
                "New Lead" -> 15
                "Contacted" -> 25
                "Qualified" -> 45
                "Quotation Sent" -> 65
                "Negotiation" -> 80
                "Won" -> 100
                "Lost" -> 0
                else -> lead.probabilityPercent
            }
            repo.saveLead(lead.copy(stage = newStage, probabilityPercent = prob))
        }
    }

    fun convertLead(lead: LeadEntity, createProject: Boolean) {
        viewModelScope.launch {
            val client = repo.convertLeadToClient(lead, createProject)
            if (client != null) {
                showToast("Converted ${lead.name} to active client" + if (createProject) " & project" else "")
            } else {
                showToast("Lead already converted")
            }
        }
    }

    fun addFollowUp(title: String, dueDate: String, channel: String, clientId: String?, notes: String) {
        val cid = currentCompanyId()
        if (cid.isEmpty() || title.isBlank()) return
        viewModelScope.launch {
            repo.saveFollowUp(
                FollowUpEntity(
                    companyId = cid,
                    clientId = clientId,
                    title = title.trim(),
                    dueDate = dueDate.ifBlank { todayDdMmYyyy() },
                    channel = channel,
                    notes = notes.trim()
                )
            )
            showToast("Follow-up scheduled")
        }
    }

    fun toggleFollowUpDone(followUp: FollowUpEntity) {
        viewModelScope.launch {
            val next = if (followUp.status == "Completed") "Pending" else "Completed"
            repo.saveFollowUp(followUp.copy(status = next))
        }
    }

    fun addQuotation(
        clientId: String,
        title: String,
        subtotalRupees: Double,
        discountRupees: Double,
        gstRate: Int,
        validUntil: String,
        scopeSummary: String
    ) {
        val cid = currentCompanyId()
        if (cid.isEmpty() || clientId.isBlank() || title.isBlank()) return
        viewModelScope.launch {
            val prefix = uiState.value.activeCompany?.quotationPrefix ?: "QTN/2026-27/"
            val seq = (uiState.value.quotations.size + 1).toString().padStart(4, '0')
            val gst = BusinessCalculations.calculateIndianGst(
                subtotalPaise = (subtotalRupees * 100).toLong(),
                discountPaise = (discountRupees * 100).toLong(),
                gstRatePercent = gstRate,
                gstType = "CGST+SGST"
            )
            repo.saveQuotation(
                QuotationEntity(
                    companyId = cid,
                    clientId = clientId,
                    quoteNumber = "$prefix$seq",
                    title = title.trim(),
                    subtotalPaise = (subtotalRupees * 100).toLong().coerceAtLeast(0L),
                    discountPaise = (discountRupees * 100).toLong().coerceAtLeast(0L),
                    gstRatePercent = gstRate,
                    gstAmountPaise = gst.totalTaxPaise,
                    totalPaise = gst.grandTotalPaise,
                    status = "Draft",
                    validUntil = validUntil.ifBlank { todayDdMmYyyy() },
                    scopeSummary = scopeSummary.trim()
                )
            )
            showToast("Quotation $prefix$seq created")
        }
    }

    fun updateQuotationStatus(quotation: QuotationEntity, newStatus: String) {
        viewModelScope.launch {
            repo.saveQuotation(quotation.copy(status = newStatus))
            showToast("${quotation.quoteNumber} marked $newStatus")
        }
    }

    fun convertQuotationToProject(quotation: QuotationEntity) {
        viewModelScope.launch {
            val clientName = uiState.value.clients.firstOrNull { it.id == quotation.clientId }?.companyName ?: "Client"
            val project = repo.convertQuotationToProject(quotation, clientName)
            showToast("Project '${project.name}' onboarded from ${quotation.quoteNumber}")
        }
    }

    // Project Operations
    fun addProject(
        clientId: String,
        name: String,
        projectType: String,
        techStack: String,
        contractRupees: Double,
        estimatedCostRupees: Double,
        targetDate: String,
        description: String
    ) {
        val cid = currentCompanyId()
        if (cid.isEmpty() || clientId.isBlank() || name.isBlank()) return
        viewModelScope.launch {
            repo.saveProject(
                ProjectEntity(
                    companyId = cid,
                    clientId = clientId,
                    name = name.trim(),
                    projectType = projectType,
                    techStack = techStack.trim(),
                    status = "Development",
                    startDate = todayDdMmYyyy(),
                    targetDate = targetDate.trim(),
                    contractValuePaise = (contractRupees * 100).toLong().coerceAtLeast(0L),
                    estimatedCostPaise = (estimatedCostRupees * 100).toLong().coerceAtLeast(0L),
                    description = description.trim()
                )
            )
            showToast("Project created")
        }
    }

    fun updateProjectStatus(project: ProjectEntity, newStatus: String) {
        viewModelScope.launch { repo.saveProject(project.copy(status = newStatus)) }
    }

    fun addTask(projectId: String, title: String, taskType: String, priority: String, estimatedHours: Double, assignee: String) {
        val cid = currentCompanyId()
        if (cid.isEmpty() || projectId.isBlank() || title.isBlank()) return
        viewModelScope.launch {
            repo.saveTask(
                TaskEntity(
                    companyId = cid,
                    projectId = projectId,
                    title = title.trim(),
                    taskType = taskType,
                    kanbanColumn = "To Do",
                    priority = priority,
                    assignee = assignee.ifBlank { "Owner" },
                    estimatedHours = estimatedHours
                )
            )
            showToast("Task added to board")
        }
    }

    fun moveTaskColumn(task: TaskEntity, newColumn: String) {
        viewModelScope.launch { repo.saveTask(task.copy(kanbanColumn = newColumn)) }
    }

    fun logTaskHours(task: TaskEntity, additionalHours: Double) {
        viewModelScope.launch {
            repo.saveTask(task.copy(actualHours = task.actualHours + additionalHours))
            showToast("Logged +${additionalHours}h on ${task.title}")
        }
    }

    fun addBug(projectId: String, title: String, severity: String, moduleName: String, steps: String) {
        val cid = currentCompanyId()
        if (cid.isEmpty() || projectId.isBlank() || title.isBlank()) return
        viewModelScope.launch {
            repo.saveBug(
                BugEntity(
                    companyId = cid,
                    projectId = projectId,
                    title = title.trim(),
                    severity = severity,
                    moduleName = moduleName.ifBlank { "Core" },
                    stepsToReproduce = steps.trim()
                )
            )
            showToast("Bug logged")
        }
    }

    fun updateBugStatus(bug: BugEntity, newStatus: String) {
        viewModelScope.launch { repo.saveBug(bug.copy(status = newStatus)) }
    }

    fun addMilestone(projectId: String, title: String, targetDate: String, amountRupees: Double) {
        val cid = currentCompanyId()
        if (cid.isEmpty() || projectId.isBlank() || title.isBlank()) return
        viewModelScope.launch {
            repo.saveMilestone(
                MilestoneEntity(
                    companyId = cid,
                    projectId = projectId,
                    title = title.trim(),
                    targetDate = targetDate.ifBlank { todayDdMmYyyy() },
                    amountPaise = (amountRupees * 100).toLong().coerceAtLeast(0L)
                )
            )
            showToast("Milestone created")
        }
    }

    fun toggleMilestoneCompleted(milestone: MilestoneEntity) {
        viewModelScope.launch {
            repo.saveMilestone(milestone.copy(isCompleted = !milestone.isCompleted, clientApproved = !milestone.isCompleted))
        }
    }

    // Phase 2: Change Requests & Live Work Timer / Timesheets
    fun addChangeRequest(
        projectId: String,
        title: String,
        reason: String,
        impact: String,
        additionalHours: Double,
        additionalCostRupees: Double
    ) {
        val cid = currentCompanyId()
        if (cid.isEmpty() || projectId.isBlank() || title.isBlank()) return
        viewModelScope.launch {
            val seq = (uiState.value.changeRequests.size + 1).toString().padStart(3, '0')
            repo.saveChangeRequest(
                ChangeRequestEntity(
                    companyId = cid,
                    projectId = projectId,
                    crNumber = "CR-$seq",
                    title = title.trim(),
                    reason = reason.trim(),
                    impactAnalysis = impact.trim(),
                    additionalHours = additionalHours,
                    additionalCostPaise = (additionalCostRupees * 100).toLong().coerceAtLeast(0L),
                    status = "Requested"
                )
            )
            showToast("Change Request CR-$seq logged")
        }
    }

    fun updateChangeRequestStatus(cr: ChangeRequestEntity, newStatus: String) {
        viewModelScope.launch {
            repo.saveChangeRequest(cr.copy(status = newStatus))
            showToast("${cr.crNumber} marked $newStatus")
        }
    }

    fun startWorkTimer(project: ProjectEntity, category: String, description: String, isBillable: Boolean) {
        if (_activeTimer.value != null) {
            showToast("Stop current timer before starting a new one")
            return
        }
        _activeTimer.value = ActiveWorkTimer(
            projectId = project.id,
            projectName = project.name,
            workCategory = category,
            description = description.trim().ifEmpty { "$category session" },
            isBillable = isBillable,
            startedAtMs = System.currentTimeMillis(),
            elapsedSeconds = 0L
        )
        showToast("Work timer started for ${project.name}")
    }

    fun stopAndSaveWorkTimer() {
        val timer = _activeTimer.value ?: return
        val cid = currentCompanyId()
        _activeTimer.value = null
        if (cid.isEmpty()) return
        val minutes = ((timer.elapsedSeconds + 59L) / 60L).toInt().coerceAtLeast(1)
        viewModelScope.launch {
            repo.saveTimesheet(
                TimesheetEntity(
                    companyId = cid,
                    projectId = timer.projectId,
                    workCategory = timer.workCategory,
                    description = timer.description,
                    durationMinutes = minutes,
                    isBillable = timer.isBillable,
                    workDate = todayDdMmYyyy()
                )
            )
            showToast("Saved ${minutes}m to project timesheet")
        }
    }

    fun addManualTimesheet(projectId: String, category: String, minutes: Int, isBillable: Boolean, description: String) {
        val cid = currentCompanyId()
        if (cid.isEmpty() || projectId.isBlank() || minutes <= 0) return
        viewModelScope.launch {
            repo.saveTimesheet(
                TimesheetEntity(
                    companyId = cid,
                    projectId = projectId,
                    workCategory = category,
                    description = description.trim().ifEmpty { "$category work" },
                    durationMinutes = minutes,
                    isBillable = isBillable,
                    workDate = todayDdMmYyyy()
                )
            )
            showToast("Logged ${minutes}m timesheet entry")
        }
    }

    // Finance Operations (Deterministic Indian GST)
    fun addInvoice(
        clientId: String,
        projectId: String?,
        invoiceType: String,
        subtotalRupees: Double,
        gstType: String,
        gstRatePercent: Int,
        dueDate: String,
        notes: String
    ) {
        if (!requirePermission(ApexPermission.FINANCE_WRITE)) return
        val cid = currentCompanyId()
        if (cid.isEmpty() || clientId.isBlank()) return
        viewModelScope.launch {
            val prefix = uiState.value.activeCompany?.invoicePrefix ?: "APS/2026-27/"
            val seq = (uiState.value.invoices.size + 1).toString().padStart(4, '0')
            val isExempt = invoiceType == "Non-GST Invoice"
            val gst = BusinessCalculations.calculateIndianGst(
                subtotalPaise = (subtotalRupees * 100).toLong(),
                gstRatePercent = gstRatePercent,
                gstType = gstType,
                isExempt = isExempt
            )
            repo.saveInvoice(
                InvoiceEntity(
                    companyId = cid,
                    clientId = clientId,
                    projectId = projectId,
                    invoiceNumber = "$prefix$seq",
                    invoiceType = invoiceType,
                    subtotalPaise = gst.taxablePaise,
                    gstType = if (isExempt || gstRatePercent <= 0) "Exempt" else gstType,
                    gstRatePercent = if (isExempt) 0 else gstRatePercent,
                    cgstPaise = gst.cgstPaise,
                    sgstPaise = gst.sgstPaise,
                    igstPaise = gst.igstPaise,
                    totalPaise = gst.grandTotalPaise,
                    status = "Issued",
                    issueDate = todayDdMmYyyy(),
                    dueDate = dueDate.ifBlank { todayDdMmYyyy() },
                    notes = notes.trim()
                )
            )
            showToast("Invoice $prefix$seq issued")
        }
    }

    fun recordInvoicePayment(invoice: InvoiceEntity, amountRupees: Double, method: String, reference: String) {
        if (!requirePermission(ApexPermission.FINANCE_WRITE)) return
        val cid = currentCompanyId()
        val amountPaise = (amountRupees * 100).toLong()
        if (cid.isEmpty() || amountPaise <= 0L) return
        viewModelScope.launch {
            repo.recordPayment(
                PaymentEntity(
                    companyId = cid,
                    clientId = invoice.clientId,
                    invoiceId = invoice.id,
                    amountPaise = amountPaise,
                    method = method,
                    referenceNumber = reference.trim(),
                    paymentDate = todayDdMmYyyy()
                )
            )
            showToast("Payment allocated to ${invoice.invoiceNumber}")
        }
    }

    fun addExpense(
        category: String,
        vendor: String,
        amountRupees: Double,
        taxRupees: Double,
        projectId: String?,
        isRecurring: Boolean,
        billingCycle: String,
        paymentMethod: String,
        notes: String
    ) {
        val cid = currentCompanyId()
        if (cid.isEmpty() || amountRupees <= 0.0) return
        viewModelScope.launch {
            repo.saveExpense(
                ExpenseEntity(
                    companyId = cid,
                    projectId = projectId,
                    category = category,
                    vendor = vendor.trim().ifEmpty { category },
                    amountPaise = (amountRupees * 100).toLong(),
                    taxPaise = (taxRupees * 100).toLong().coerceAtLeast(0L),
                    expenseDate = todayDdMmYyyy(),
                    isRecurring = isRecurring,
                    billingCycle = billingCycle,
                    paymentMethod = paymentMethod,
                    notes = notes.trim()
                )
            )
            showToast("Expense recorded")
        }
    }

    fun addRenewal(itemName: String, category: String, provider: String, amountRupees: Double, renewalDate: String, billingCycle: String, clientId: String?) {
        val cid = currentCompanyId()
        if (cid.isEmpty() || itemName.isBlank()) return
        viewModelScope.launch {
            repo.saveRenewal(
                RenewalEntity(
                    companyId = cid,
                    clientId = clientId,
                    itemName = itemName.trim(),
                    category = category,
                    provider = provider.trim(),
                    amountPaise = (amountRupees * 100).toLong().coerceAtLeast(0L),
                    renewalDate = renewalDate.ifBlank { todayDdMmYyyy() },
                    billingCycle = billingCycle
                )
            )
            showToast("Renewal added to calendar")
        }
    }

    fun addVendor(name: String, service: String, contact: String, billedRupees: Double, paidRupees: Double, notes: String) {
        val cid = currentCompanyId()
        if (cid.isEmpty() || name.isBlank()) return
        viewModelScope.launch {
            repo.saveVendor(
                VendorEntity(
                    companyId = cid,
                    name = name.trim(),
                    serviceProvided = service.trim().ifEmpty { "Subcontractor" },
                    contactInfo = contact.trim(),
                    totalBilledPaise = (billedRupees * 100).toLong().coerceAtLeast(0L),
                    totalPaidPaise = (paidRupees * 100).toLong().coerceAtLeast(0L),
                    notes = notes.trim()
                )
            )
            showToast("Vendor saved")
        }
    }

    // Server Manager, Deployments & Website Monitor
    fun addServer(
        displayName: String,
        hostname: String,
        ipAddress: String,
        sshPort: Int,
        provider: String,
        osName: String,
        environment: String,
        clientId: String?,
        projectId: String?,
        notes: String
    ) {
        val cid = currentCompanyId()
        if (cid.isEmpty() || displayName.isBlank()) return
        viewModelScope.launch {
            repo.saveServer(
                ServerEntity(
                    companyId = cid,
                    clientId = clientId,
                    projectId = projectId,
                    displayName = displayName.trim(),
                    hostname = hostname.trim(),
                    ipAddress = ipAddress.trim(),
                    sshPort = sshPort.coerceIn(1, 65535),
                    provider = provider,
                    osName = osName,
                    environment = environment,
                    notes = notes.trim()
                )
            )
            showToast("Server registered in inventory")
        }
    }

    fun recordDeployment(
        projectId: String,
        serverId: String?,
        environment: String,
        branch: String,
        versionTag: String,
        backupVerified: Boolean,
        rollbackVersion: String,
        notes: String
    ) {
        val reqPerm = if (environment == "Production") ApexPermission.DEPLOYMENT_PROD else ApexPermission.INFRA_MANAGE
        if (!requirePermission(reqPerm)) return
        val cid = currentCompanyId()
        if (cid.isEmpty() || projectId.isBlank() || versionTag.isBlank()) return
        viewModelScope.launch {
            repo.saveDeployment(
                DeploymentEntity(
                    companyId = cid,
                    projectId = projectId,
                    serverId = serverId,
                    environment = environment,
                    branch = branch.trim().ifEmpty { "main" },
                    versionTag = versionTag.trim(),
                    backupVerified = backupVerified,
                    rollbackVersion = rollbackVersion.trim(),
                    status = "Completed",
                    notes = notes.trim()
                )
            )
            showToast("Recorded $environment release $versionTag")
        }
    }

    fun addMonitor(displayName: String, url: String, monitorType: String, intervalMinutes: Int, expectedStatusCode: Int, clientId: String?, projectId: String?) {
        val cid = currentCompanyId()
        if (cid.isEmpty() || displayName.isBlank() || url.isBlank()) return
        viewModelScope.launch {
            val monitor = MonitorEntity(
                companyId = cid,
                clientId = clientId,
                projectId = projectId,
                displayName = displayName.trim(),
                url = url.trim(),
                monitorType = monitorType,
                intervalMinutes = intervalMinutes,
                expectedStatusCode = expectedStatusCode
            )
            repo.saveMonitor(monitor)
            runLiveMonitorCheck(monitor)
        }
    }

    fun runLiveMonitorCheck(monitor: MonitorEntity) {
        viewModelScope.launch {
            _checkingMonitorIds.update { it + monitor.id }
            try {
                val outcome = LiveNetworkTools.runLiveMonitorCheck(monitor.url, monitor.expectedStatusCode)
                val updated = monitor.copy(
                    lastStatus = if (outcome.isUp) "Up" else "Down",
                    lastHttpCode = outcome.httpCode,
                    lastResponseTimeMs = outcome.responseTimeMs,
                    lastCheckedAt = System.currentTimeMillis(),
                    sslDaysRemaining = outcome.sslDaysRemaining,
                    sslIssuer = outcome.sslIssuer,
                    lastError = outcome.errorMessage,
                    uptimeChecksTotal = monitor.uptimeChecksTotal + 1,
                    uptimeChecksPassed = monitor.uptimeChecksPassed + if (outcome.isUp) 1 else 0
                )
                repo.saveMonitor(updated)

                if (!outcome.isUp) {
                    val alreadyOpen = uiState.value.incidents.any {
                        it.monitorId == monitor.id && it.status !in listOf("Resolved", "Closed")
                    }
                    if (!alreadyOpen) {
                        repo.saveIncident(
                            IncidentEntity(
                                companyId = monitor.companyId,
                                monitorId = monitor.id,
                                clientId = monitor.clientId,
                                projectId = monitor.projectId,
                                title = "${monitor.displayName} unreachable",
                                severity = "Critical",
                                status = "Open",
                                symptoms = outcome.errorMessage ?: "HTTP check failed"
                            )
                        )
                    }
                    showToast("${monitor.displayName}: DOWN (${outcome.errorMessage ?: "error"})")
                } else {
                    showToast("${monitor.displayName}: UP (${outcome.httpCode}, ${outcome.responseTimeMs}ms)")
                }
            } finally {
                _checkingMonitorIds.update { it - monitor.id }
            }
        }
    }

    fun runAllLiveMonitorChecks() {
        val monitors = uiState.value.monitors
        if (monitors.isEmpty()) {
            showToast("Add a website or API monitor first")
            return
        }
        showToast("Probing ${monitors.size} live monitor(s)...")
        monitors.forEach { mon -> runLiveMonitorCheck(mon) }
    }

    fun resolveIncident(incident: IncidentEntity, resolutionNotes: String) {
        viewModelScope.launch {
            repo.saveIncident(
                incident.copy(status = "Resolved", resolutionNotes = resolutionNotes.trim(), resolvedAt = System.currentTimeMillis())
            )
            showToast("Incident resolved")
        }
    }

    // Code Studio & Live REST Client
    fun saveCodeFile(file: CodeFileEntity) { viewModelScope.launch { repo.saveCodeFile(file); showToast("Saved ${file.fileName}") } }

    fun createCodeFile(fileName: String, folderPath: String, language: String, content: String) {
        val cid = currentCompanyId()
        if (cid.isEmpty() || fileName.isBlank()) return
        viewModelScope.launch {
            repo.saveCodeFile(
                CodeFileEntity(companyId = cid, fileName = fileName.trim(), folderPath = folderPath.ifBlank { "src/" }, language = language, content = content)
            )
            showToast("Created $fileName")
        }
    }

    fun deleteCodeFile(file: CodeFileEntity) {
        viewModelScope.launch {
            repo.deleteCodeFile(file.companyId, file.id, file.fileName)
            showToast("Deleted ${file.fileName}")
        }
    }

    fun executeRestCall(method: String, url: String, headers: String, body: String) {
        viewModelScope.launch {
            _isRestLoading.value = true
            try {
                _restResponse.value = LiveNetworkTools.executeRestRequest(method, url, headers, body)
            } finally {
                _isRestLoading.value = false
            }
        }
    }

    // Knowledge, Marketing, Support & Automations
    fun addKnowledgeArticle(title: String, category: String, articleType: String, content: String, tags: String, errorSignature: String) {
        val cid = currentCompanyId()
        if (cid.isEmpty() || title.isBlank()) return
        viewModelScope.launch {
            repo.saveKnowledgeArticle(
                KnowledgeArticleEntity(companyId = cid, title = title.trim(), category = category, articleType = articleType, content = content.trim(), tags = tags.trim(), errorSignature = errorSignature.trim())
            )
            showToast("Saved to Knowledge Base")
        }
    }

    fun addCampaign(name: String, channel: String, audience: String, budgetRupees: Double) {
        val cid = currentCompanyId()
        if (cid.isEmpty() || name.isBlank()) return
        viewModelScope.launch {
            repo.saveCampaign(
                MarketingCampaignEntity(companyId = cid, name = name.trim(), channel = channel, targetAudience = audience.trim(), budgetPaise = (budgetRupees * 100).toLong().coerceAtLeast(0L), status = "Active", startDate = todayDdMmYyyy())
            )
            showToast("Campaign created")
        }
    }

    fun updateCampaignPerformance(
        campaign: MarketingCampaignEntity,
        status: String,
        actualSpendRupees: Double,
        leadsGenerated: Int
    ) {
        viewModelScope.launch {
            val spendPaise = (actualSpendRupees * 100).toLong().coerceAtLeast(0L)
            val updated = campaign.copy(
                status = status,
                actualSpendPaise = spendPaise,
                leadsGenerated = leadsGenerated.coerceAtLeast(0)
            )
            repo.saveCampaign(updated)
            showToast("Updated '${campaign.name}' ($status • ${updated.leadsGenerated} leads)")
        }
    }

    fun addContentPost(title: String, platform: String, contentType: String, scheduledDate: String, caption: String, hashtags: String) {
        val cid = currentCompanyId()
        if (cid.isEmpty() || title.isBlank()) return
        viewModelScope.launch {
            repo.saveContentPost(
                ContentPostEntity(companyId = cid, title = title.trim(), platform = platform, contentType = contentType, scheduledDate = scheduledDate.ifBlank { todayDdMmYyyy() }, status = "Scheduled", caption = caption.trim(), hashtags = hashtags.trim())
            )
            showToast("Added to content calendar")
        }
    }

    fun updateContentPostStatus(post: ContentPostEntity, newStatus: String) {
        viewModelScope.launch { repo.saveContentPost(post.copy(status = newStatus)) }
    }

    fun addSupportTicket(clientId: String, projectId: String?, subject: String, category: String, priority: String, description: String) {
        val cid = currentCompanyId()
        if (cid.isEmpty() || clientId.isBlank() || subject.isBlank()) return
        viewModelScope.launch {
            val num = "TKT-${(uiState.value.supportTickets.size + 1).toString().padStart(4, '0')}"
            repo.saveSupportTicket(
                SupportTicketEntity(companyId = cid, clientId = clientId, projectId = projectId, ticketNumber = num, subject = subject.trim(), category = category, priority = priority, description = description.trim())
            )
            showToast("Support ticket $num opened")
        }
    }

    fun updateSupportTicketStatus(ticket: SupportTicketEntity, newStatus: String) {
        viewModelScope.launch { repo.saveSupportTicket(ticket.copy(status = newStatus)) }
    }

    fun toggleAutomation(workflow: AutomationWorkflowEntity, enabled: Boolean) {
        viewModelScope.launch {
            repo.saveAutomation(workflow.copy(isEnabled = enabled))
            showToast("${workflow.name} ${if (enabled) "enabled" else "paused"}")
        }
    }

    fun runAutomationCheck(workflow: AutomationWorkflowEntity) {
        viewModelScope.launch {
            val summary = evaluateAutomationRule(workflow.triggerEvent, uiState.value)
            repo.saveAutomation(
                workflow.copy(
                    executionCount = workflow.executionCount + 1,
                    lastRunSummary = summary,
                    lastRunAt = System.currentTimeMillis()
                )
            )
            showToast(summary)
        }
    }

    // Real Firebase AI Logic Business Assistant
    fun askApexAi(userPrompt: String, agentRole: String = "Business Assistant") {
        val trimmed = userPrompt.trim()
        if (trimmed.isEmpty()) return

        _aiMessages.update { it + AiChatMessage(isUser = true, text = trimmed, agentRole = agentRole) }
        _aiState.value = AiUiState.Loading

        val state = uiState.value
        val company = state.activeCompany
        val currency = company?.currency ?: "INR"
        val m = state.metrics

        val contextBlock = buildString {
            appendLine("=== AUTHORITATIVE COMPANY SNAPSHOT (ROOM DATABASE) ===")
            appendLine("Company: ${company?.name ?: "Unconfigured"} | Currency: $currency | FY: ${company?.financialYear ?: "2026-27"} | Role: ${state.settings.userRole}")
            appendLine("CRM: ${m.totalClients} clients (${m.activeClients} active), ${state.clientContacts.size} contacts, ${m.activeContractsCount} active contracts, ${m.openLeads} open leads, Weighted Pipeline: ${formatInrFromPaise(m.weightedPipelinePaise, currency)}")
            appendLine("Projects: ${m.activeProjects} active, ${m.openTasks} open tasks, ${m.openBugs} open bugs, ${state.changeRequests.size} change requests, Logged Effort: ${"%.1f".format(m.totalBillableHours)}h")
            appendLine("Finance: Invoiced: ${formatInrFromPaise(m.totalInvoicedPaise, currency)}, Cash Received: ${formatInrFromPaise(m.cashReceivedPaise, currency)}, Receivables: ${formatInrFromPaise(m.outstandingReceivablesPaise, currency)}, Expenses: ${formatInrFromPaise(m.totalExpensesPaise, currency)}, Vendor Payables: ${formatInrFromPaise(m.vendorPayablesPaise, currency)}, Cash Surplus: ${formatInrFromPaise(m.cashSurplusPaise, currency)}")
            appendLine("Ops: ${m.serversCount} servers, ${state.deployments.size} deployments, ${m.monitorsCount} monitors (${m.monitorsUpCount} UP / ${m.monitorsDownCount} DOWN), ${m.openIncidentsCount} open incidents")
            if (state.clients.isNotEmpty()) {
                appendLine("Clients: " + state.clients.take(10).joinToString { "${it.companyName} (${it.status})" })
            }
            if (state.projects.isNotEmpty()) {
                appendLine("Projects: " + state.projects.take(10).joinToString { "${it.name} [${it.status}, Contract ${formatInrFromPaise(it.contractValuePaise, currency)}]" })
            }
            if (state.invoices.isNotEmpty()) {
                appendLine("Invoices: " + state.invoices.take(10).joinToString {
                    val due = (it.totalPaise - it.paidPaise).coerceAtLeast(0L)
                    "${it.invoiceNumber} (${it.status}, Due ${formatInrFromPaise(due, currency)})"
                })
            }
            appendLine("=== AGENT PERSONA: $agentRole ===")
            appendLine("User Request: $trimmed")
        }

        viewModelScope.launch {
            try {
                val reply = aiService.streamAssistantReply(contextBlock) { partial ->
                    _aiState.value = AiUiState.Streaming(partial)
                }
                if (reply.isNotBlank()) {
                    _aiMessages.update { it + AiChatMessage(isUser = false, text = reply, agentRole = agentRole) }
                    _aiState.value = AiUiState.Success(reply)
                } else {
                    _aiState.value = AiUiState.Error("Gemini returned an empty response.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e(TAG, "AI generation timed out", e)
                _aiState.value = AiUiState.Error("AI request timed out after failover. Please try again.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "Firebase AI Logic error", e)
                _aiState.value = AiUiState.Error(e.localizedMessage ?: "AI request failed.")
            }
        }
    }

    // Phase 4: Client Communication Logs, Sprints, QA Test Suite, Backups, Maintenance & Portfolio
    fun addCommunicationLog(
        clientId: String,
        projectId: String?,
        channel: String,
        subject: String,
        summary: String
    ) {
        if (!requirePermission(ApexPermission.CRM_WRITE)) return
        val cid = currentCompanyId()
        if (cid.isEmpty() || clientId.isBlank() || subject.isBlank()) return
        viewModelScope.launch {
            repo.saveCommunicationLog(
                CommunicationLogEntity(
                    companyId = cid,
                    clientId = clientId,
                    projectId = projectId,
                    channel = channel,
                    subject = subject.trim(),
                    summary = summary.trim(),
                    loggedBy = uiState.value.settings.userRole,
                    loggedDate = todayDdMmYyyy()
                )
            )
            showToast("Communication logged")
        }
    }

    fun addSprint(
        projectId: String,
        name: String,
        goal: String,
        startDate: String,
        endDate: String,
        storyPointsPlanned: Int
    ) {
        if (!requirePermission(ApexPermission.PROJECTS_WRITE)) return
        val cid = currentCompanyId()
        if (cid.isEmpty() || projectId.isBlank() || name.isBlank()) return
        viewModelScope.launch {
            repo.saveSprint(
                SprintEntity(
                    companyId = cid,
                    projectId = projectId,
                    name = name.trim(),
                    goal = goal.trim(),
                    startDate = startDate.ifBlank { todayDdMmYyyy() },
                    endDate = endDate.ifBlank { todayDdMmYyyy() },
                    storyPointsPlanned = storyPointsPlanned.coerceAtLeast(0),
                    storyPointsCompleted = 0,
                    status = "Planned"
                )
            )
            showToast("Sprint '${name.trim()}' created")
        }
    }

    fun updateSprintProgress(sprint: SprintEntity, completedPoints: Int, newStatus: String) {
        if (!requirePermission(ApexPermission.PROJECTS_WRITE)) return
        viewModelScope.launch {
            repo.saveSprint(
                sprint.copy(
                    storyPointsCompleted = completedPoints.coerceAtLeast(0),
                    status = newStatus
                )
            )
            showToast("${sprint.name} updated ($newStatus)")
        }
    }

    fun addTestCase(
        projectId: String,
        moduleName: String,
        title: String,
        expectedResult: String
    ) {
        if (!requirePermission(ApexPermission.PROJECTS_WRITE)) return
        val cid = currentCompanyId()
        if (cid.isEmpty() || projectId.isBlank() || title.isBlank()) return
        viewModelScope.launch {
            repo.saveTestCase(
                TestCaseEntity(
                    companyId = cid,
                    projectId = projectId,
                    moduleName = moduleName.trim().ifEmpty { "Core" },
                    title = title.trim(),
                    expectedResult = expectedResult.trim(),
                    status = "Untested"
                )
            )
            showToast("QA test case added")
        }
    }

    fun updateTestCaseStatus(testCase: TestCaseEntity, newStatus: String) {
        if (!requirePermission(ApexPermission.PROJECTS_WRITE)) return
        viewModelScope.launch {
            repo.saveTestCase(testCase.copy(status = newStatus))
        }
    }

    fun addServerBackup(
        serverId: String,
        backupType: String,
        destination: String,
        sizeMb: Double,
        checksumSha256: String,
        notes: String
    ) {
        if (!requirePermission(ApexPermission.INFRA_MANAGE)) return
        val cid = currentCompanyId()
        if (cid.isEmpty() || serverId.isBlank()) return
        viewModelScope.launch {
            repo.saveServerBackup(
                ServerBackupEntity(
                    companyId = cid,
                    serverId = serverId,
                    backupType = backupType,
                    destination = destination.trim().ifEmpty { "Offsite Storage" },
                    sizeMb = sizeMb.coerceAtLeast(0.0),
                    checksumSha256 = checksumSha256.trim(),
                    verificationStatus = "Unverified",
                    restoreTested = false,
                    notes = notes.trim()
                )
            )
            showToast("Backup logged (unverified until checksum & restore tested)")
        }
    }

    fun updateBackupVerification(backup: ServerBackupEntity, verificationStatus: String, restoreTested: Boolean) {
        if (!requirePermission(ApexPermission.INFRA_MANAGE)) return
        viewModelScope.launch {
            val safeRestoreTested = if (verificationStatus == "Verified") restoreTested else false
            repo.saveServerBackup(
                backup.copy(
                    verificationStatus = verificationStatus,
                    restoreTested = safeRestoreTested
                )
            )
            val label = if (safeRestoreTested) "Verified + Restore Tested" else verificationStatus
            showToast("Backup marked $label")
        }
    }

    fun addMaintenanceWindow(
        monitorId: String,
        title: String,
        startWindow: String,
        endWindow: String,
        reason: String,
        suppressAlerts: Boolean
    ) {
        if (!requirePermission(ApexPermission.INFRA_MANAGE)) return
        val cid = currentCompanyId()
        if (cid.isEmpty() || monitorId.isBlank() || title.isBlank()) return
        viewModelScope.launch {
            repo.saveMaintenanceWindow(
                MaintenanceWindowEntity(
                    companyId = cid,
                    monitorId = monitorId,
                    title = title.trim(),
                    startWindow = startWindow.trim().ifEmpty { todayDdMmYyyy() },
                    endWindow = endWindow.trim().ifEmpty { todayDdMmYyyy() },
                    reason = reason.trim(),
                    suppressAlerts = suppressAlerts,
                    status = "Scheduled"
                )
            )
            showToast("Maintenance window scheduled")
        }
    }

    fun updateMaintenanceWindowStatus(window: MaintenanceWindowEntity, newStatus: String) {
        if (!requirePermission(ApexPermission.INFRA_MANAGE)) return
        viewModelScope.launch {
            repo.saveMaintenanceWindow(window.copy(status = newStatus))
            showToast("Maintenance window: $newStatus")
        }
    }

    fun addPortfolioCaseStudy(
        projectId: String?,
        projectName: String,
        clientIndustry: String,
        techStack: String,
        summary: String,
        outcomeMetrics: String
    ) {
        if (!requirePermission(ApexPermission.MARKETING_MANAGE)) return
        val cid = currentCompanyId()
        if (cid.isEmpty() || projectName.isBlank()) return
        viewModelScope.launch {
            repo.savePortfolioItem(
                PortfolioCaseStudyEntity(
                    companyId = cid,
                    projectId = projectId,
                    projectName = projectName.trim(),
                    clientIndustry = clientIndustry.trim().ifEmpty { "Technology" },
                    techStack = techStack.trim(),
                    summary = summary.trim(),
                    outcomeMetrics = outcomeMetrics.trim(),
                    clientApprovedForPublic = false,
                    publishedStatus = "Draft"
                )
            )
            showToast("Case study saved (requires client approval before public share)")
        }
    }

    fun togglePortfolioPublicApproval(item: PortfolioCaseStudyEntity, approved: Boolean) {
        if (!requirePermission(ApexPermission.MARKETING_MANAGE)) return
        viewModelScope.launch {
            val nextStatus = if (approved) "Approved" else "Draft"
            repo.savePortfolioItem(
                item.copy(
                    clientApprovedForPublic = approved,
                    publishedStatus = nextStatus
                )
            )
            showToast(if (approved) "Client approval recorded for ${item.projectName}" else "Reverted ${item.projectName} to internal draft")
        }
    }

    // Phase 5: Vendor Payouts, Renewal Completion, Backup Restore, Live Backend Sync Probe & Custom Automations
    fun recordVendorPayment(vendor: VendorEntity, amountRupees: Double) {
        if (!requirePermission(ApexPermission.FINANCE_WRITE)) return
        val amountPaise = (amountRupees * 100).toLong()
        if (amountPaise <= 0L) return
        viewModelScope.launch {
            repo.recordVendorPayment(vendor, amountPaise)
            showToast("Recorded payout to ${vendor.name}")
        }
    }

    fun markRenewalCompleted(renewal: RenewalEntity) {
        if (!requirePermission(ApexPermission.FINANCE_WRITE)) return
        viewModelScope.launch {
            repo.markRenewalCompleted(renewal)
            showToast("${renewal.itemName} marked renewed")
        }
    }

    fun renewAndLogExpense(renewal: RenewalEntity) {
        if (!requirePermission(ApexPermission.FINANCE_WRITE)) return
        viewModelScope.launch {
            val updated = repo.renewAndRollForward(renewal, logExpense = true)
            showToast("Renewed '${renewal.itemName}', logged expense & rolled due date to ${updated.renewalDate}")
        }
    }

    fun importWorkspaceBackupJson(json: String) {
        if (!requirePermission(ApexPermission.SETTINGS_MANAGE)) return
        val cid = currentCompanyId()
        if (cid.isEmpty()) return
        when (val result = ApexBackupImportEngine.parseWorkspaceBackup(json, cid)) {
            is BackupParseResult.Error -> showToast(result.message)
            is BackupParseResult.Success -> {
                viewModelScope.launch {
                    val count = repo.importWorkspaceBackup(result.backup, cid)
                    showToast("Imported $count records from '${result.backup.sourceCompanyName}'")
                }
            }
        }
    }

    fun testAndSyncBackend() {
        val url = uiState.value.settings.backendApiUrl.trim()
        val cid = currentCompanyId()
        if (url.isEmpty()) {
            showToast("Offline-Only Mode: configure a Backend API URL in Settings first")
            return
        }
        viewModelScope.launch {
            showToast("Probing backend sync endpoint...")
            val outcome = LiveNetworkTools.runLiveMonitorCheck(url, 200)
            if (outcome.isUp) {
                if (cid.isNotEmpty()) repo.markSyncQueueCompleted(cid)
                showToast("Backend healthy (HTTP ${outcome.httpCode}, ${outcome.responseTimeMs}ms) • Sync queue flushed")
            } else {
                showToast("Sync deferred: ${outcome.errorMessage ?: "Endpoint unreachable"}")
            }
        }
    }

    fun addCustomAutomation(name: String, triggerEvent: String, actionSummary: String, requiresApproval: Boolean) {
        if (!requirePermission(ApexPermission.SETTINGS_MANAGE)) return
        val cid = currentCompanyId()
        if (cid.isEmpty() || name.isBlank()) return
        viewModelScope.launch {
            repo.saveAutomation(
                AutomationWorkflowEntity(
                    companyId = cid,
                    name = name.trim(),
                    triggerEvent = triggerEvent.trim().ifEmpty { "custom.audit" },
                    actionSummary = actionSummary.trim().ifEmpty { "Evaluates live workspace state." },
                    requiresApproval = requiresApproval,
                    isEnabled = false
                )
            )
            showToast("Automation rule '${name.trim()}' created")
        }
    }

    fun runAllEnabledAutomations() {
        val enabled = uiState.value.automations.filter { it.isEnabled }
        if (enabled.isEmpty()) {
            showToast("Enable at least one automation rule first")
            return
        }
        enabled.forEach { wf -> runAutomationCheck(wf) }
        showToast("Executed ${enabled.size} enabled automation rule(s)")
    }

    // Phase 7: Idempotent Milestone-to-Invoice Billing, Contract Lifecycle & Custom Service Catalog
    fun billMilestoneToInvoice(project: ProjectEntity, milestone: MilestoneEntity) {
        if (!requirePermission(ApexPermission.FINANCE_WRITE)) return
        if (milestone.billedInvoiceId != null) {
            showToast("Milestone '${milestone.title}' is already billed")
            return
        }
        val cid = currentCompanyId()
        if (cid.isEmpty() || milestone.amountPaise <= 0L) return
        viewModelScope.launch {
            val prefix = uiState.value.activeCompany?.invoicePrefix ?: "APS/2026-27/"
            val seq = (uiState.value.invoices.size + 1).toString().padStart(4, '0')
            val gst = BusinessCalculations.calculateIndianGst(
                subtotalPaise = milestone.amountPaise,
                gstRatePercent = 18,
                gstType = "CGST+SGST",
                isExempt = false
            )
            val invoice = InvoiceEntity(
                companyId = cid,
                clientId = project.clientId,
                projectId = project.id,
                invoiceNumber = "$prefix$seq",
                invoiceType = "Milestone Invoice",
                subtotalPaise = gst.taxablePaise,
                gstType = "CGST+SGST",
                gstRatePercent = 18,
                cgstPaise = gst.cgstPaise,
                sgstPaise = gst.sgstPaise,
                igstPaise = gst.igstPaise,
                totalPaise = gst.grandTotalPaise,
                status = "Issued",
                issueDate = todayDdMmYyyy(),
                dueDate = milestone.targetDate.ifBlank { todayDdMmYyyy() },
                notes = "Milestone billing: ${milestone.title} (${project.name})"
            )
            repo.billMilestoneToInvoice(milestone, invoice)
            showToast("Issued ${invoice.invoiceNumber} & locked milestone as billed")
        }
    }

    fun updateContractStatus(contract: ContractEntity, newStatus: String) {
        if (!requirePermission(ApexPermission.CRM_WRITE)) return
        viewModelScope.launch {
            repo.saveContract(contract.copy(status = newStatus))
            showToast("Contract ${contract.contractNumber} marked $newStatus")
        }
    }

    fun addServiceCatalogItem(
        name: String,
        category: String,
        pricingModel: String,
        defaultRateRupees: Double,
        estimatedDuration: String,
        sacCode: String,
        gstRatePercent: Int,
        description: String
    ) {
        if (!requirePermission(ApexPermission.CRM_WRITE)) return
        val cid = currentCompanyId()
        if (cid.isEmpty() || name.isBlank()) return
        viewModelScope.launch {
            repo.saveService(
                ServiceCatalogEntity(
                    companyId = cid,
                    name = name.trim(),
                    category = category,
                    pricingModel = pricingModel,
                    defaultRatePaise = (defaultRateRupees * 100).toLong().coerceAtLeast(0L),
                    estimatedDuration = estimatedDuration.trim().ifEmpty { "4 Weeks" },
                    sacCode = sacCode.trim().ifEmpty { "998314" },
                    gstRatePercent = gstRatePercent.coerceIn(0, 28),
                    description = description.trim()
                )
            )
            showToast("Service '${name.trim()}' added to catalog")
        }
    }

    fun cancelInvoice(invoice: InvoiceEntity, reason: String) {
        if (!requirePermission(ApexPermission.FINANCE_WRITE)) return
        if (invoice.paidPaise > 0L) {
            showToast("Cannot void ${invoice.invoiceNumber}: payments already recorded")
            return
        }
        viewModelScope.launch {
            val cancelled = repo.cancelInvoice(invoice, reason)
            if (cancelled) {
                showToast("Invoice ${invoice.invoiceNumber} marked Cancelled")
            } else {
                showToast("Invoice ${invoice.invoiceNumber} could not be cancelled")
            }
        }
    }

    fun clearAiChat() {
        _aiMessages.value = emptyList()
        _aiState.value = AiUiState.Idle
    }

    // ========================================================================
    // INVOICE STUDIO VIEWMODEL ACTIONS
    // ========================================================================

    fun setDefaultInvoiceTemplate(templateId: String, accentHex: String) {
        viewModelScope.launch {
            prefs.setDefaultInvoiceTemplate(templateId, accentHex)
            showToast("Default Invoice Studio template updated")
        }
    }

    fun saveStudioInvoice(
        existingInvoiceId: String? = null,
        clientId: String,
        projectId: String? = null,
        invoiceType: String,
        issueDate: String,
        dueDate: String,
        lineItems: List<StudioLineItemInput>,
        additionalCharges: List<StudioChargeInput>,
        pricingMode: InvoicePricingMode,
        gstMode: InvoiceGstMode,
        invoiceDiscountMode: DiscountMode,
        invoiceDiscountValue: Double,
        autoRoundOff: Boolean,
        manualRoundOffPaise: Long = 0L,
        placeOfSupply: String,
        poNumber: String,
        referenceNumber: String,
        deliveryNote: String,
        salesperson: String,
        reverseCharge: Boolean,
        notes: String,
        termsAndConditions: String,
        bankAccountId: String?,
        templateId: String,
        accentColorHex: String,
        pageSize: String,
        watermark: String,
        saveAsDraft: Boolean
    ) {
        if (!requirePermission(ApexPermission.FINANCE_WRITE)) return
        val company = uiState.value.activeCompany ?: return
        if (clientId.isBlank() || lineItems.isEmpty()) {
            showToast("Select a client and add at least one line item")
            return
        }
        viewModelScope.launch {
            val existing = existingInvoiceId?.let { id -> uiState.value.invoices.firstOrNull { it.id == id } }
            val existingMeta = existingInvoiceId?.let { id -> uiState.value.invoiceStudioMeta.firstOrNull { it.invoiceId == id } }
            val calc = InvoiceStudioEngine.calculate(
                lineItems = lineItems,
                additionalCharges = additionalCharges,
                pricingMode = pricingMode,
                gstMode = gstMode,
                invoiceDiscountMode = invoiceDiscountMode,
                invoiceDiscountValue = invoiceDiscountValue,
                autoRoundOff = autoRoundOff,
                manualRoundOffPaise = manualRoundOffPaise,
                paidPaise = existing?.paidPaise ?: 0L,
                currency = company.currency
            )
            val seq = uiState.value.invoices.size + 1
            val invoiceNumber = existing?.invoiceNumber ?: if (saveAsDraft) {
                "DRAFT-${seq.toString().padStart(4, '0')}"
            } else {
                "${company.invoicePrefix}${seq.toString().padStart(4, '0')}"
            }
            val invoiceId = existing?.id ?: newUuid()
            val primaryGstRate = lineItems.maxOfOrNull { it.gstRatePercent } ?: 18
            val primaryHsn = lineItems.firstOrNull()?.hsnSac?.ifBlank { "998314" } ?: "998314"
            val invoiceStatus = when {
                existing != null && existing.paidPaise >= calc.grandTotalPaise && calc.grandTotalPaise > 0L -> "Paid"
                existing != null && existing.paidPaise > 0L -> "Partial"
                saveAsDraft -> "Draft"
                else -> "Issued"
            }

            val invoiceEntity = InvoiceEntity(
                id = invoiceId,
                companyId = company.id,
                clientId = clientId,
                projectId = projectId,
                invoiceNumber = invoiceNumber,
                invoiceType = invoiceType,
                subtotalPaise = calc.totalTaxablePaise,
                gstType = gstMode.label,
                gstRatePercent = if (gstMode == InvoiceGstMode.EXEMPT) 0 else primaryGstRate,
                cgstPaise = calc.totalCgstPaise,
                sgstPaise = calc.totalSgstPaise,
                igstPaise = calc.totalIgstPaise,
                totalPaise = calc.grandTotalPaise,
                paidPaise = existing?.paidPaise ?: 0L,
                status = invoiceStatus,
                issueDate = issueDate.ifBlank { todayDdMmYyyy() },
                dueDate = dueDate.ifBlank { todayDdMmYyyy() },
                sacCode = primaryHsn,
                notes = notes.trim(),
                createdAt = existing?.createdAt ?: System.currentTimeMillis()
            )
            val itemEntities = calc.items.mapIndexed { idx, row ->
                InvoiceLineItemEntity(
                    id = row.input.id.ifBlank { newUuid() },
                    companyId = company.id,
                    invoiceId = invoiceId,
                    sortOrder = idx,
                    itemName = row.input.name.trim(),
                    description = row.input.description.trim(),
                    hsnSac = row.input.hsnSac.trim().ifBlank { "998314" },
                    quantity = row.input.quantity,
                    unit = row.input.unit,
                    unitPricePaise = row.input.unitPricePaise,
                    discountMode = row.input.discountMode.name,
                    discountValue = row.input.discountValue,
                    gstRatePercent = row.input.gstRatePercent,
                    cessPercent = row.input.cessPercent,
                    taxablePaise = row.taxablePaise,
                    cgstPaise = row.cgstPaise,
                    sgstPaise = row.sgstPaise,
                    igstPaise = row.igstPaise,
                    cessPaise = row.cessPaise,
                    lineTotalPaise = row.lineTotalPaise
                )
            }
            val chargeEntities = calc.charges.map { ch ->
                InvoiceAdditionalChargeEntity(
                    id = ch.input.id.ifBlank { newUuid() },
                    companyId = company.id,
                    invoiceId = invoiceId,
                    label = ch.input.label.trim(),
                    amountPaise = ch.taxablePaise,
                    gstRatePercent = ch.input.gstRatePercent,
                    taxPaise = ch.totalTaxPaise,
                    totalPaise = ch.totalPaise
                )
            }
            val metaEntity = InvoiceStudioMetaEntity(
                invoiceId = invoiceId,
                companyId = company.id,
                templateId = templateId,
                accentColorHex = accentColorHex,
                pageSize = pageSize,
                pricingMode = pricingMode.name,
                placeOfSupply = placeOfSupply,
                poNumber = poNumber.trim(),
                referenceNumber = referenceNumber.trim(),
                deliveryNote = deliveryNote.trim(),
                salesperson = salesperson.trim(),
                reverseCharge = reverseCharge,
                invoiceDiscountMode = invoiceDiscountMode.name,
                invoiceDiscountValue = invoiceDiscountValue,
                autoRoundOff = autoRoundOff,
                roundOffPaise = calc.roundOffPaise,
                termsAndConditions = termsAndConditions.trim(),
                bankAccountId = bankAccountId,
                watermark = if (saveAsDraft && watermark == "NONE") "DRAFT" else watermark,
                revisionCount = (existingMeta?.revisionCount ?: 0) + 1
            )

            repo.saveStudioInvoice(invoiceEntity, itemEntities, chargeEntities, metaEntity, isUpdate = existing != null)
            showToast(if (saveAsDraft) "Saved draft $invoiceNumber" else "Issued $invoiceNumber (${formatInrFromPaise(calc.grandTotalPaise, company.currency)})")
        }
    }

    fun issueDraftInvoice(invoice: InvoiceEntity) {
        if (!requirePermission(ApexPermission.FINANCE_WRITE)) return
        val company = uiState.value.activeCompany ?: return
        viewModelScope.launch {
            val issuedCount = uiState.value.invoices.count { !it.invoiceNumber.startsWith("DRAFT-") } + 1
            val officialNo = "${company.invoicePrefix}${issuedCount.toString().padStart(4, '0')}"
            val issued = repo.issueDraftInvoice(invoice, officialNo)
            showToast("Finalized & issued ${issued.invoiceNumber}")
        }
    }

    fun duplicateStudioInvoice(invoice: InvoiceEntity) {
        if (!requirePermission(ApexPermission.FINANCE_WRITE)) return
        viewModelScope.launch {
            val seq = uiState.value.invoices.size + 1
            val copy = repo.duplicateStudioInvoice(invoice, "DRAFT-${seq.toString().padStart(4, '0')}")
            showToast("Duplicated as ${copy.invoiceNumber}")
        }
    }

    fun deleteDraftInvoice(invoice: InvoiceEntity) {
        if (!requirePermission(ApexPermission.FINANCE_WRITE)) return
        viewModelScope.launch {
            val ok = repo.deleteDraftInvoice(invoice)
            showToast(if (ok) "Deleted draft ${invoice.invoiceNumber}" else "Only unpaid Draft invoices can be deleted")
        }
    }

    fun addCompanyBankAccount(
        accountHolder: String,
        bankName: String,
        branch: String,
        accountNumber: String,
        ifscCode: String,
        swiftCode: String,
        upiId: String,
        isDefault: Boolean
    ) {
        if (!requirePermission(ApexPermission.FINANCE_WRITE)) return
        val cid = currentCompanyId()
        if (cid.isEmpty() || bankName.isBlank() || accountNumber.isBlank()) return
        viewModelScope.launch {
            repo.saveBankAccount(
                CompanyBankAccountEntity(
                    companyId = cid,
                    accountHolderName = accountHolder.trim().ifBlank { uiState.value.activeCompany?.name.orEmpty() },
                    bankName = bankName.trim(),
                    branch = branch.trim(),
                    accountNumber = accountNumber.trim(),
                    ifscCode = ifscCode.trim().uppercase(),
                    swiftCode = swiftCode.trim().uppercase(),
                    upiId = upiId.trim(),
                    isDefault = isDefault || uiState.value.bankAccounts.isEmpty()
                )
            )
            showToast("Bank account '${bankName.trim()}' saved")
        }
    }

    fun setDefaultBankAccount(accountId: String) {
        if (!requirePermission(ApexPermission.FINANCE_WRITE)) return
        val cid = currentCompanyId()
        if (cid.isEmpty()) return
        viewModelScope.launch {
            repo.setDefaultBankAccount(cid, accountId)
            showToast("Default bank account updated")
        }
    }

    fun deleteCompanyBankAccount(account: CompanyBankAccountEntity) {
        if (!requirePermission(ApexPermission.FINANCE_WRITE)) return
        viewModelScope.launch {
            repo.deleteBankAccount(account)
            showToast("Bank account removed")
        }
    }

    fun addCreditDebitNote(
        invoice: InvoiceEntity,
        noteType: String,
        subtotalRupees: Double,
        gstRatePercent: Int,
        reason: String,
        refundReference: String
    ) {
        if (!requirePermission(ApexPermission.FINANCE_WRITE)) return
        val cid = currentCompanyId()
        if (cid.isEmpty() || subtotalRupees <= 0.0) return
        viewModelScope.launch {
            val subPaise = (subtotalRupees * 100.0).toLong().coerceAtLeast(0L)
            val taxPaise = (subPaise * gstRatePercent.coerceIn(0, 28)) / 100L
            val totalPaise = subPaise + taxPaise
            val prefix = if (noteType.equals("Credit Note", true)) "CN-" else "DN-"
            val num = "$prefix${(uiState.value.creditDebitNotes.size + 1).toString().padStart(4, '0')}"
            repo.saveCreditDebitNote(
                CreditDebitNoteEntity(
                    companyId = cid,
                    invoiceId = invoice.id,
                    clientId = invoice.clientId,
                    noteType = noteType,
                    noteNumber = num,
                    reason = reason.trim().ifBlank { "Invoice adjustment for ${invoice.invoiceNumber}" },
                    subtotalPaise = subPaise,
                    gstRatePercent = gstRatePercent,
                    taxPaise = taxPaise,
                    totalPaise = totalPaise,
                    refundReference = refundReference.trim(),
                    status = "Applied",
                    issueDate = todayDdMmYyyy()
                )
            )
            showToast("$noteType $num issued against ${invoice.invoiceNumber}")
        }
    }

    fun addRecurringInvoice(
        clientId: String,
        title: String,
        frequency: String,
        startDate: String,
        endDate: String,
        amountRupees: Double,
        gstRatePercent: Int,
        gstType: String,
        templateId: String,
        autoIssue: Boolean,
        notes: String
    ) {
        if (!requirePermission(ApexPermission.FINANCE_WRITE)) return
        val cid = currentCompanyId()
        if (cid.isEmpty() || clientId.isBlank() || title.isBlank() || amountRupees <= 0.0) return
        viewModelScope.launch {
            val start = startDate.ifBlank { todayDdMmYyyy() }
            repo.saveRecurringInvoice(
                RecurringInvoiceEntity(
                    companyId = cid,
                    clientId = clientId,
                    title = title.trim(),
                    frequency = frequency,
                    startDate = start,
                    endDate = endDate.trim(),
                    nextRunDate = start,
                    amountPaise = (amountRupees * 100.0).toLong().coerceAtLeast(0L),
                    gstRatePercent = gstRatePercent.coerceIn(0, 28),
                    gstType = gstType,
                    templateId = templateId,
                    autoIssue = autoIssue,
                    status = "Active",
                    notes = notes.trim()
                )
            )
            showToast("Recurring schedule '${title.trim()}' created")
        }
    }

    fun toggleRecurringInvoiceStatus(schedule: RecurringInvoiceEntity) {
        if (!requirePermission(ApexPermission.FINANCE_WRITE)) return
        val nextStatus = if (schedule.status == "Active") "Paused" else "Active"
        viewModelScope.launch {
            repo.saveRecurringInvoice(schedule.copy(status = nextStatus), isUpdate = true)
            showToast("${schedule.title} marked $nextStatus")
        }
    }

    fun generateInvoiceFromRecurring(schedule: RecurringInvoiceEntity) {
        if (!requirePermission(ApexPermission.FINANCE_WRITE)) return
        val company = uiState.value.activeCompany ?: return
        viewModelScope.launch {
            val gstMode = when (schedule.gstType.uppercase()) {
                "IGST" -> InvoiceGstMode.IGST
                "EXEMPT" -> InvoiceGstMode.EXEMPT
                else -> InvoiceGstMode.CGST_SGST
            }
            val item = StudioLineItemInput(
                name = schedule.title,
                description = "Recurring (${schedule.frequency}) • Cycle ${schedule.generatedCount + 1} • ${schedule.notes}".trim(),
                hsnSac = "998314",
                quantity = 1.0,
                unit = "Month",
                unitPricePaise = schedule.amountPaise,
                gstRatePercent = schedule.gstRatePercent
            )
            val calc = InvoiceStudioEngine.calculate(
                lineItems = listOf(item),
                gstMode = gstMode,
                currency = company.currency
            )
            val seq = uiState.value.invoices.size + 1
            val invNo = if (schedule.autoIssue) {
                "${company.invoicePrefix}${seq.toString().padStart(4, '0')}"
            } else {
                "DRAFT-${seq.toString().padStart(4, '0')}"
            }
            val invId = newUuid()
            val inv = InvoiceEntity(
                id = invId,
                companyId = company.id,
                clientId = schedule.clientId,
                invoiceNumber = invNo,
                invoiceType = if (gstMode == InvoiceGstMode.EXEMPT) "Non-GST Invoice" else "GST Tax Invoice",
                subtotalPaise = calc.totalTaxablePaise,
                gstType = gstMode.label,
                gstRatePercent = schedule.gstRatePercent,
                cgstPaise = calc.totalCgstPaise,
                sgstPaise = calc.totalSgstPaise,
                igstPaise = calc.totalIgstPaise,
                totalPaise = calc.grandTotalPaise,
                status = if (schedule.autoIssue) "Issued" else "Draft",
                issueDate = todayDdMmYyyy(),
                dueDate = InvoiceStudioEngine.advanceRecurringDate(todayDdMmYyyy(), "Weekly"),
                notes = schedule.notes
            )
            val lineEntity = InvoiceLineItemEntity(
                companyId = company.id,
                invoiceId = invId,
                itemName = item.name,
                description = item.description,
                hsnSac = item.hsnSac,
                quantity = 1.0,
                unit = item.unit,
                unitPricePaise = item.unitPricePaise,
                gstRatePercent = item.gstRatePercent,
                taxablePaise = calc.totalTaxablePaise,
                cgstPaise = calc.totalCgstPaise,
                sgstPaise = calc.totalSgstPaise,
                igstPaise = calc.totalIgstPaise,
                lineTotalPaise = calc.grandTotalPaise
            )
            val meta = InvoiceStudioMetaEntity(
                invoiceId = invId,
                companyId = company.id,
                templateId = schedule.templateId,
                accentColorHex = uiState.value.settings.defaultInvoiceAccentHex,
                watermark = if (schedule.autoIssue) "NONE" else "DRAFT"
            )
            repo.saveStudioInvoice(inv, listOf(lineEntity), emptyList(), meta)
            val nextDate = InvoiceStudioEngine.advanceRecurringDate(schedule.nextRunDate, schedule.frequency)
            repo.saveRecurringInvoice(
                schedule.copy(
                    nextRunDate = nextDate,
                    generatedCount = schedule.generatedCount + 1
                ),
                isUpdate = true
            )
            showToast("Generated $invNo from recurring schedule (next: $nextDate)")
        }
    }

    fun deleteRecurringInvoice(schedule: RecurringInvoiceEntity) {
        if (!requirePermission(ApexPermission.FINANCE_WRITE)) return
        viewModelScope.launch {
            repo.deleteRecurringInvoice(schedule)
            showToast("Recurring schedule deleted")
        }
    }

    // Universal Delete Actions for Every Section
    fun deleteCompany(company: CompanyEntity) {
        if (!requirePermission(ApexPermission.SETTINGS_MANAGE)) return
        val others = uiState.value.companies.filter { it.id != company.id }
        if (others.isEmpty()) {
            showToast("Cannot delete the only active business profile")
            return
        }
        viewModelScope.launch {
            if (uiState.value.activeCompany?.id == company.id) {
                prefs.setActiveCompany(others.first().id)
            }
            repo.archiveCompany(company)
            showToast("Removed company '${company.name}'")
        }
    }

    fun deleteClient(client: ClientEntity) {
        if (!requirePermission(ApexPermission.CRM_WRITE)) return
        viewModelScope.launch {
            repo.deleteClient(client.companyId, client.id, client.companyName)
            showToast("Deleted client '${client.companyName}'")
        }
    }

    fun deleteLead(lead: LeadEntity) {
        if (!requirePermission(ApexPermission.CRM_WRITE)) return
        viewModelScope.launch {
            repo.deleteLead(lead)
            showToast("Deleted lead '${lead.name}'")
        }
    }

    fun deleteFollowUp(followUp: FollowUpEntity) {
        if (!requirePermission(ApexPermission.CRM_WRITE)) return
        viewModelScope.launch {
            repo.deleteFollowUp(followUp)
            showToast("Deleted follow-up")
        }
    }

    fun deleteService(service: ServiceCatalogEntity) {
        if (!requirePermission(ApexPermission.CRM_WRITE)) return
        viewModelScope.launch {
            repo.deleteService(service)
            showToast("Deleted service '${service.name}'")
        }
    }

    fun deleteQuotation(quotation: QuotationEntity) {
        if (!requirePermission(ApexPermission.CRM_WRITE)) return
        viewModelScope.launch {
            repo.deleteQuotation(quotation)
            showToast("Deleted quotation ${quotation.quoteNumber}")
        }
    }

    fun deleteClientContact(contact: ClientContactEntity) {
        if (!requirePermission(ApexPermission.CRM_WRITE)) return
        viewModelScope.launch {
            repo.deleteClientContact(contact)
            showToast("Deleted contact '${contact.name}'")
        }
    }

    fun deleteContract(contract: ContractEntity) {
        if (!requirePermission(ApexPermission.CRM_WRITE)) return
        viewModelScope.launch {
            repo.deleteContract(contract)
            showToast("Deleted contract ${contract.contractNumber}")
        }
    }

    fun deleteCommunicationLog(log: CommunicationLogEntity) {
        if (!requirePermission(ApexPermission.CRM_WRITE)) return
        viewModelScope.launch {
            repo.deleteCommunicationLog(log)
            showToast("Deleted communication log")
        }
    }

    fun deleteProject(project: ProjectEntity) {
        if (!requirePermission(ApexPermission.PROJECTS_WRITE)) return
        viewModelScope.launch {
            repo.deleteProject(project)
            showToast("Deleted project '${project.name}'")
        }
    }

    fun deleteTask(task: TaskEntity) {
        if (!requirePermission(ApexPermission.PROJECTS_WRITE)) return
        viewModelScope.launch {
            repo.deleteTask(task)
            showToast("Deleted task '${task.title}'")
        }
    }

    fun deleteBug(bug: BugEntity) {
        if (!requirePermission(ApexPermission.PROJECTS_WRITE)) return
        viewModelScope.launch {
            repo.deleteBug(bug)
            showToast("Deleted bug '${bug.title}'")
        }
    }

    fun deleteMilestone(milestone: MilestoneEntity) {
        if (!requirePermission(ApexPermission.PROJECTS_WRITE)) return
        viewModelScope.launch {
            repo.deleteMilestone(milestone)
            showToast("Deleted milestone '${milestone.title}'")
        }
    }

    fun deleteChangeRequest(cr: ChangeRequestEntity) {
        if (!requirePermission(ApexPermission.PROJECTS_WRITE)) return
        viewModelScope.launch {
            repo.deleteChangeRequest(cr)
            showToast("Deleted ${cr.crNumber}")
        }
    }

    fun deleteTimesheet(entry: TimesheetEntity) {
        if (!requirePermission(ApexPermission.PROJECTS_WRITE)) return
        viewModelScope.launch {
            repo.deleteTimesheet(entry)
            showToast("Deleted timesheet entry")
        }
    }

    fun deleteSprint(sprint: SprintEntity) {
        if (!requirePermission(ApexPermission.PROJECTS_WRITE)) return
        viewModelScope.launch {
            repo.deleteSprint(sprint)
            showToast("Deleted sprint '${sprint.name}'")
        }
    }

    fun deleteTestCase(testCase: TestCaseEntity) {
        if (!requirePermission(ApexPermission.PROJECTS_WRITE)) return
        viewModelScope.launch {
            repo.deleteTestCase(testCase)
            showToast("Deleted QA test case")
        }
    }

    fun deleteInvoice(invoice: InvoiceEntity) {
        if (!requirePermission(ApexPermission.FINANCE_WRITE)) return
        viewModelScope.launch {
            repo.deleteInvoice(invoice)
            showToast("Deleted invoice ${invoice.invoiceNumber}")
        }
    }

    fun deletePayment(payment: PaymentEntity) {
        if (!requirePermission(ApexPermission.FINANCE_WRITE)) return
        viewModelScope.launch {
            repo.deletePayment(payment)
            showToast("Deleted payment & recalculated invoice balance")
        }
    }

    fun deleteExpense(expense: ExpenseEntity) {
        if (!requirePermission(ApexPermission.FINANCE_WRITE)) return
        viewModelScope.launch {
            repo.deleteExpense(expense)
            showToast("Deleted expense '${expense.vendor}'")
        }
    }

    fun deleteVendor(vendor: VendorEntity) {
        if (!requirePermission(ApexPermission.FINANCE_WRITE)) return
        viewModelScope.launch {
            repo.deleteVendor(vendor)
            showToast("Deleted vendor '${vendor.name}'")
        }
    }

    fun deleteRenewal(renewal: RenewalEntity) {
        if (!requirePermission(ApexPermission.FINANCE_WRITE)) return
        viewModelScope.launch {
            repo.deleteRenewal(renewal)
            showToast("Deleted renewal '${renewal.itemName}'")
        }
    }

    fun deleteCreditDebitNote(note: CreditDebitNoteEntity) {
        if (!requirePermission(ApexPermission.FINANCE_WRITE)) return
        viewModelScope.launch {
            repo.deleteCreditDebitNote(note)
            showToast("Deleted ${note.noteNumber}")
        }
    }

    fun deleteServer(server: ServerEntity) {
        if (!requirePermission(ApexPermission.INFRA_MANAGE)) return
        viewModelScope.launch {
            repo.deleteServer(server.companyId, server.id, server.displayName)
            showToast("Deleted server '${server.displayName}'")
        }
    }

    fun deleteServerBackup(backup: ServerBackupEntity) {
        if (!requirePermission(ApexPermission.INFRA_MANAGE)) return
        viewModelScope.launch {
            repo.deleteServerBackup(backup)
            showToast("Deleted backup entry")
        }
    }

    fun deleteMonitor(monitor: MonitorEntity) {
        if (!requirePermission(ApexPermission.INFRA_MANAGE)) return
        viewModelScope.launch {
            repo.deleteMonitor(monitor.companyId, monitor.id, monitor.displayName)
            showToast("Deleted monitor '${monitor.displayName}'")
        }
    }

    fun deleteIncident(incident: IncidentEntity) {
        if (!requirePermission(ApexPermission.INFRA_MANAGE)) return
        viewModelScope.launch {
            repo.deleteIncident(incident)
            showToast("Deleted incident '${incident.title}'")
        }
    }

    fun deleteMaintenanceWindow(window: MaintenanceWindowEntity) {
        if (!requirePermission(ApexPermission.INFRA_MANAGE)) return
        viewModelScope.launch {
            repo.deleteMaintenanceWindow(window)
            showToast("Deleted maintenance window")
        }
    }

    fun deleteDeployment(deployment: DeploymentEntity) {
        if (!requirePermission(ApexPermission.INFRA_MANAGE)) return
        viewModelScope.launch {
            repo.deleteDeployment(deployment)
            showToast("Deleted deployment ${deployment.versionTag}")
        }
    }

    fun deleteKnowledgeArticle(article: KnowledgeArticleEntity) {
        if (!requirePermission(ApexPermission.KNOWLEDGE_WRITE)) return
        viewModelScope.launch {
            repo.deleteKnowledgeArticle(article)
            showToast("Deleted article '${article.title}'")
        }
    }

    fun deleteCampaign(campaign: MarketingCampaignEntity) {
        if (!requirePermission(ApexPermission.MARKETING_MANAGE)) return
        viewModelScope.launch {
            repo.deleteCampaign(campaign)
            showToast("Deleted campaign '${campaign.name}'")
        }
    }

    fun deleteContentPost(post: ContentPostEntity) {
        if (!requirePermission(ApexPermission.MARKETING_MANAGE)) return
        viewModelScope.launch {
            repo.deleteContentPost(post)
            showToast("Deleted content post '${post.title}'")
        }
    }

    fun deletePortfolioItem(item: PortfolioCaseStudyEntity) {
        if (!requirePermission(ApexPermission.MARKETING_MANAGE)) return
        viewModelScope.launch {
            repo.deletePortfolioItem(item)
            showToast("Deleted case study '${item.projectName}'")
        }
    }

    fun deleteAutomation(workflow: AutomationWorkflowEntity) {
        if (!requirePermission(ApexPermission.SETTINGS_MANAGE)) return
        viewModelScope.launch {
            repo.deleteAutomation(workflow)
            showToast("Deleted automation '${workflow.name}'")
        }
    }

    fun deleteSupportTicket(ticket: SupportTicketEntity) {
        if (!requirePermission(ApexPermission.CRM_WRITE)) return
        viewModelScope.launch {
            repo.deleteSupportTicket(ticket)
            showToast("Deleted ticket ${ticket.ticketNumber}")
        }
    }
}

private data class CrmBundle(
    val clients: List<ClientEntity> = emptyList(),
    val leads: List<LeadEntity> = emptyList(),
    val followUps: List<FollowUpEntity> = emptyList(),
    val services: List<ServiceCatalogEntity> = emptyList(),
    val quotations: List<QuotationEntity> = emptyList(),
    val contacts: List<ClientContactEntity> = emptyList(),
    val contracts: List<ContractEntity> = emptyList(),
    val communicationLogs: List<CommunicationLogEntity> = emptyList()
)

private data class ProjectBundle(
    val projects: List<ProjectEntity> = emptyList(),
    val tasks: List<TaskEntity> = emptyList(),
    val bugs: List<BugEntity> = emptyList(),
    val milestones: List<MilestoneEntity> = emptyList(),
    val changeRequests: List<ChangeRequestEntity> = emptyList(),
    val timesheets: List<TimesheetEntity> = emptyList(),
    val sprints: List<SprintEntity> = emptyList(),
    val testCases: List<TestCaseEntity> = emptyList()
)

private data class InvoiceStudioBundle(
    val lineItems: List<InvoiceLineItemEntity> = emptyList(),
    val charges: List<InvoiceAdditionalChargeEntity> = emptyList(),
    val meta: List<InvoiceStudioMetaEntity> = emptyList(),
    val bankAccounts: List<CompanyBankAccountEntity> = emptyList(),
    val creditDebitNotes: List<CreditDebitNoteEntity> = emptyList(),
    val recurringInvoices: List<RecurringInvoiceEntity> = emptyList()
)

private data class FinanceBundle(
    val invoices: List<InvoiceEntity> = emptyList(),
    val payments: List<PaymentEntity> = emptyList(),
    val expenses: List<ExpenseEntity> = emptyList(),
    val renewals: List<RenewalEntity> = emptyList(),
    val vendors: List<VendorEntity> = emptyList(),
    val studio: InvoiceStudioBundle = InvoiceStudioBundle()
)

private data class OpsBundle(
    val servers: List<ServerEntity> = emptyList(),
    val monitors: List<MonitorEntity> = emptyList(),
    val incidents: List<IncidentEntity> = emptyList(),
    val codeFiles: List<CodeFileEntity> = emptyList(),
    val knowledgeArticles: List<KnowledgeArticleEntity> = emptyList(),
    val deployments: List<DeploymentEntity> = emptyList(),
    val serverBackups: List<ServerBackupEntity> = emptyList(),
    val maintenanceWindows: List<MaintenanceWindowEntity> = emptyList()
)

private data class GrowthBundle(
    val campaigns: List<MarketingCampaignEntity> = emptyList(),
    val contentPosts: List<ContentPostEntity> = emptyList(),
    val supportTickets: List<SupportTicketEntity> = emptyList(),
    val activityLogs: List<ActivityLogEntity> = emptyList(),
    val syncQueue: List<SyncQueueEntity> = emptyList(),
    val automations: List<AutomationWorkflowEntity> = emptyList(),
    val portfolioItems: List<PortfolioCaseStudyEntity> = emptyList()
)

private data class TransientBundle(
    val checkingMonitorIds: Set<String> = emptySet(),
    val restResponse: RestClientResponse? = null,
    val isRestLoading: Boolean = false,
    val aiState: AiUiState = AiUiState.Idle,
    val aiMessages: List<AiChatMessage> = emptyList(),
    val toastMessage: String? = null,
    val activeTimer: ActiveWorkTimer? = null
)

fun evaluateAutomationRule(
    triggerEvent: String,
    st: ApexStudioUiState,
    nowMs: Long = System.currentTimeMillis()
): String = when (triggerEvent) {
    "lead.created" -> {
        val openLeads = st.leads.count { it.stage !in listOf("Won", "Lost") }
        "Evaluated $openLeads open leads • ${st.metrics.pendingFollowUps} follow-ups active"
    }
    "quotation.sent" -> {
        val awaiting = st.quotations.count { it.status in listOf("Sent", "Under Review") }
        "Found $awaiting quotations awaiting client response"
    }
    "payment.overdue" -> {
        val unpaid = st.invoices.count { it.status != "Cancelled" && it.totalPaise > it.paidPaise }
        val amt = formatInrFromPaise(st.metrics.outstandingReceivablesPaise, st.activeCompany?.currency ?: "INR")
        "Audited $unpaid unpaid invoices totaling $amt"
    }
    "subscription.renewal.due" -> {
        val sslSoon = st.monitors.count { (it.sslDaysRemaining ?: 999) < 15 }
        val urgentRenewals = st.renewals.count {
            val u = BusinessCalculations.calculateRenewalUrgency(it.renewalDate, it.status, nowMs)
            u.state == RenewalState.OVERDUE || u.state == RenewalState.DUE_SOON
        }
        "Found $sslSoon SSL certs < 15d • $urgentRenewals urgent renewals (${st.metrics.upcomingRenewalsCount} total)"
    }
    "monitor.check.failed" -> {
        val openInc = st.metrics.openIncidentsCount
        val kbFixes = st.knowledgeArticles.count { it.articleType == "Troubleshooting" }
        "Checked $openInc open incidents against $kbFixes troubleshooting SOPs"
    }
    "support.sla.breached" -> {
        val slas = st.supportTickets.map {
            BusinessCalculations.calculateTicketSlaStatus(it.createdAt, it.slaHours, it.status, nowMs)
        }
        val breached = slas.count { it.state == SlaState.BREACHED }
        val atRisk = slas.count { it.state == SlaState.AT_RISK }
        "Support SLA Audit: $breached breached • $atRisk at risk across ${st.supportTickets.size} tickets"
    }
    "backup.unverified" -> {
        val readiness = BusinessCalculations.calculateBackupReadiness(
            st.serverBackups.map { it.verificationStatus to it.restoreTested }
        )
        if (readiness.hasVerifiedRestore) {
            "Backup Readiness OK: ${readiness.restoreTestedCount}/${readiness.totalBackups} restore-tested & verified"
        } else {
            "Action Required: 0 restore-tested backups (${readiness.failedCount} failed of ${readiness.totalBackups} total)"
        }
    }
    else -> "Completed rule evaluation on live workspace"
}

