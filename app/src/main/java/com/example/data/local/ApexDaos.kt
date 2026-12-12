package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ApexDao {
    // Companies
    @Query("SELECT * FROM companies WHERE isArchived = 0 ORDER BY createdAt ASC")
    fun observeCompanies(): Flow<List<CompanyEntity>>

    @Query("SELECT COUNT(*) FROM companies")
    suspend fun countCompanies(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCompany(company: CompanyEntity)

    // Clients
    @Query("SELECT * FROM clients WHERE companyId = :companyId ORDER BY createdAt DESC")
    fun observeClients(companyId: String): Flow<List<ClientEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertClient(client: ClientEntity)

    @Query("DELETE FROM clients WHERE id = :id")
    suspend fun deleteClient(id: String)

    // Leads
    @Query("SELECT * FROM leads WHERE companyId = :companyId ORDER BY createdAt DESC")
    fun observeLeads(companyId: String): Flow<List<LeadEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertLead(lead: LeadEntity)

    @Query("DELETE FROM leads WHERE id = :id")
    suspend fun deleteLead(id: String)

    // Follow-ups
    @Query("SELECT * FROM followups WHERE companyId = :companyId ORDER BY dueDate ASC")
    fun observeFollowUps(companyId: String): Flow<List<FollowUpEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFollowUp(followUp: FollowUpEntity)

    // Service Catalogue
    @Query("SELECT * FROM service_catalog WHERE companyId = :companyId ORDER BY category ASC, name ASC")
    fun observeServices(companyId: String): Flow<List<ServiceCatalogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertServices(services: List<ServiceCatalogEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertService(service: ServiceCatalogEntity)

    // Quotations
    @Query("SELECT * FROM quotations WHERE companyId = :companyId ORDER BY createdAt DESC")
    fun observeQuotations(companyId: String): Flow<List<QuotationEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertQuotation(quotation: QuotationEntity)

    // Projects
    @Query("SELECT * FROM projects WHERE companyId = :companyId ORDER BY createdAt DESC")
    fun observeProjects(companyId: String): Flow<List<ProjectEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertProject(project: ProjectEntity)

    @Query("DELETE FROM projects WHERE id = :id")
    suspend fun deleteProject(id: String)

    // Tasks
    @Query("SELECT * FROM tasks WHERE companyId = :companyId ORDER BY createdAt DESC")
    fun observeTasks(companyId: String): Flow<List<TaskEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTask(task: TaskEntity)

    @Query("DELETE FROM tasks WHERE id = :id")
    suspend fun deleteTask(id: String)

    // Bugs
    @Query("SELECT * FROM bugs WHERE companyId = :companyId ORDER BY createdAt DESC")
    fun observeBugs(companyId: String): Flow<List<BugEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertBug(bug: BugEntity)

    // Milestones
    @Query("SELECT * FROM milestones WHERE companyId = :companyId ORDER BY targetDate ASC")
    fun observeMilestones(companyId: String): Flow<List<MilestoneEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMilestone(milestone: MilestoneEntity)

    // Invoices
    @Query("SELECT * FROM invoices WHERE companyId = :companyId ORDER BY createdAt DESC")
    fun observeInvoices(companyId: String): Flow<List<InvoiceEntity>>

    @Query("SELECT * FROM invoices WHERE id = :id LIMIT 1")
    suspend fun getInvoiceById(id: String): InvoiceEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertInvoice(invoice: InvoiceEntity)

    // Payments
    @Query("SELECT * FROM payments WHERE companyId = :companyId ORDER BY createdAt DESC")
    fun observePayments(companyId: String): Flow<List<PaymentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPayment(payment: PaymentEntity)

    // Expenses
    @Query("SELECT * FROM expenses WHERE companyId = :companyId ORDER BY createdAt DESC")
    fun observeExpenses(companyId: String): Flow<List<ExpenseEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertExpense(expense: ExpenseEntity)

    // Renewals
    @Query("SELECT * FROM renewals WHERE companyId = :companyId ORDER BY renewalDate ASC")
    fun observeRenewals(companyId: String): Flow<List<RenewalEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRenewal(renewal: RenewalEntity)

    // Servers
    @Query("SELECT * FROM servers WHERE companyId = :companyId ORDER BY displayName ASC")
    fun observeServers(companyId: String): Flow<List<ServerEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertServer(server: ServerEntity)

    @Query("DELETE FROM servers WHERE id = :id")
    suspend fun deleteServer(id: String)

    // Monitors
    @Query("SELECT * FROM monitors WHERE companyId = :companyId ORDER BY displayName ASC")
    fun observeMonitors(companyId: String): Flow<List<MonitorEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMonitor(monitor: MonitorEntity)

    @Query("DELETE FROM monitors WHERE id = :id")
    suspend fun deleteMonitor(id: String)

    // Incidents
    @Query("SELECT * FROM incidents WHERE companyId = :companyId ORDER BY detectedAt DESC")
    fun observeIncidents(companyId: String): Flow<List<IncidentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertIncident(incident: IncidentEntity)

    // Code Files
    @Query("SELECT * FROM code_files WHERE companyId = :companyId ORDER BY updatedAt DESC")
    fun observeCodeFiles(companyId: String): Flow<List<CodeFileEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCodeFile(file: CodeFileEntity)

    @Query("DELETE FROM code_files WHERE id = :id")
    suspend fun deleteCodeFile(id: String)

    // Knowledge Base
    @Query("SELECT * FROM knowledge_articles WHERE companyId = :companyId ORDER BY updatedAt DESC")
    fun observeKnowledgeArticles(companyId: String): Flow<List<KnowledgeArticleEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertKnowledgeArticle(article: KnowledgeArticleEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertKnowledgeArticles(articles: List<KnowledgeArticleEntity>)

    // Marketing
    @Query("SELECT * FROM marketing_campaigns WHERE companyId = :companyId ORDER BY name ASC")
    fun observeCampaigns(companyId: String): Flow<List<MarketingCampaignEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCampaign(campaign: MarketingCampaignEntity)

    @Query("SELECT * FROM content_posts WHERE companyId = :companyId ORDER BY scheduledDate ASC")
    fun observeContentPosts(companyId: String): Flow<List<ContentPostEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContentPost(post: ContentPostEntity)

    // Support Tickets
    @Query("SELECT * FROM support_tickets WHERE companyId = :companyId ORDER BY createdAt DESC")
    fun observeSupportTickets(companyId: String): Flow<List<SupportTicketEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSupportTicket(ticket: SupportTicketEntity)

    // Activity & Sync Queue
    @Query("SELECT * FROM activity_logs WHERE companyId = :companyId ORDER BY timestamp DESC LIMIT 100")
    fun observeActivityLogs(companyId: String): Flow<List<ActivityLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertActivityLog(log: ActivityLogEntity)

    @Query("SELECT * FROM sync_queue WHERE companyId = :companyId ORDER BY createdAt DESC LIMIT 100")
    fun observeSyncQueue(companyId: String): Flow<List<SyncQueueEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueueSync(op: SyncQueueEntity)

    @Query("UPDATE sync_queue SET status = 'Synced' WHERE companyId = :companyId AND status = 'Pending'")
    suspend fun markAllSynced(companyId: String)

    // Phase 2: Client Contacts
    @Query("SELECT * FROM client_contacts WHERE companyId = :companyId ORDER BY isPrimary DESC, name ASC")
    fun observeClientContacts(companyId: String): Flow<List<ClientContactEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertClientContact(contact: ClientContactEntity)

    // Phase 2: Contracts & AMC
    @Query("SELECT * FROM contracts WHERE companyId = :companyId ORDER BY createdAt DESC")
    fun observeContracts(companyId: String): Flow<List<ContractEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertContract(contract: ContractEntity)

    // Phase 2: Change Requests
    @Query("SELECT * FROM change_requests WHERE companyId = :companyId ORDER BY createdAt DESC")
    fun observeChangeRequests(companyId: String): Flow<List<ChangeRequestEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChangeRequest(cr: ChangeRequestEntity)

    // Phase 2: Timesheets
    @Query("SELECT * FROM timesheets WHERE companyId = :companyId ORDER BY createdAt DESC")
    fun observeTimesheets(companyId: String): Flow<List<TimesheetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTimesheet(entry: TimesheetEntity)

    // Phase 2: Vendors
    @Query("SELECT * FROM vendors WHERE companyId = :companyId ORDER BY name ASC")
    fun observeVendors(companyId: String): Flow<List<VendorEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVendor(vendor: VendorEntity)

    // Phase 2: Deployments
    @Query("SELECT * FROM deployments WHERE companyId = :companyId ORDER BY deployedAt DESC")
    fun observeDeployments(companyId: String): Flow<List<DeploymentEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDeployment(deployment: DeploymentEntity)

    // Phase 2: Automation Workflows
    @Query("SELECT * FROM automation_workflows WHERE companyId = :companyId ORDER BY name ASC")
    fun observeAutomations(companyId: String): Flow<List<AutomationWorkflowEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAutomation(workflow: AutomationWorkflowEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAutomations(workflows: List<AutomationWorkflowEntity>)

    // Phase 4: Communication Logs
    @Query("SELECT * FROM communication_logs WHERE companyId = :companyId ORDER BY createdAt DESC")
    fun observeCommunicationLogs(companyId: String): Flow<List<CommunicationLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCommunicationLog(log: CommunicationLogEntity)

    // Phase 4: Sprints
    @Query("SELECT * FROM sprints WHERE companyId = :companyId ORDER BY createdAt DESC")
    fun observeSprints(companyId: String): Flow<List<SprintEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSprint(sprint: SprintEntity)

    // Phase 4: QA Test Cases
    @Query("SELECT * FROM test_cases WHERE companyId = :companyId ORDER BY updatedAt DESC")
    fun observeTestCases(companyId: String): Flow<List<TestCaseEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTestCase(testCase: TestCaseEntity)

    // Phase 4: Server Backups
    @Query("SELECT * FROM server_backups WHERE companyId = :companyId ORDER BY createdAt DESC")
    fun observeServerBackups(companyId: String): Flow<List<ServerBackupEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertServerBackup(backup: ServerBackupEntity)

    // Phase 4: Maintenance Windows
    @Query("SELECT * FROM maintenance_windows WHERE companyId = :companyId ORDER BY createdAt DESC")
    fun observeMaintenanceWindows(companyId: String): Flow<List<MaintenanceWindowEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertMaintenanceWindow(window: MaintenanceWindowEntity)

    // Phase 4: Portfolio Case Studies
    @Query("SELECT * FROM portfolio_case_studies WHERE companyId = :companyId ORDER BY createdAt DESC")
    fun observePortfolioItems(companyId: String): Flow<List<PortfolioCaseStudyEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPortfolioItem(item: PortfolioCaseStudyEntity)
}
