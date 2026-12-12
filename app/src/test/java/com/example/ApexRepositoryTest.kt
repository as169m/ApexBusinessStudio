package com.example

import com.example.data.local.*
import com.example.data.repository.ApexRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class ApexRepositoryTest {

    private lateinit var dao: InMemoryApexDao
    private lateinit var repo: ApexRepository

    @Before
    fun setUp() {
        dao = InMemoryApexDao()
        repo = ApexRepository(dao)
    }

    @Test
    fun multiCompanyIsolation_preventsCrossCompanyDataLeakage() = runTest {
        repo.createCompanyWithTemplates(CompanyEntity(id = "comp-a", name = "Alpha Labs"))
        repo.createCompanyWithTemplates(CompanyEntity(id = "comp-b", name = "Beta Systems"))

        repo.saveClient(ClientEntity(companyId = "comp-a", companyName = "Client Alpha", contactPerson = "Aarav"))
        repo.saveClient(ClientEntity(companyId = "comp-b", companyName = "Client Beta", contactPerson = "Diya"))

        val clientsA = repo.observeClients("comp-a").first()
        val clientsB = repo.observeClients("comp-b").first()

        assertEquals(1, clientsA.size)
        assertEquals("Client Alpha", clientsA.first().companyName)
        assertEquals(1, clientsB.size)
        assertEquals("Client Beta", clientsB.first().companyName)
    }

    @Test
    fun leadConversion_isIdempotentAndPreventsDuplicateClients() = runTest {
        repo.createCompanyWithTemplates(CompanyEntity(id = "comp-1", name = "Apex Vision"))

        val lead = LeadEntity(
            companyId = "comp-1",
            name = "Rohan Kulkarni",
            companyName = "Kulkarni Logistics",
            contactInfo = "rohan@kulkarni.in",
            interestedService = "Native Android Application",
            estimatedBudgetPaise = 250000_00L
        )
        repo.saveLead(lead)

        val firstConvert = repo.convertLeadToClient(lead, createProject = true)
        assertNotNull(firstConvert)

        val updatedLead = repo.observeLeads("comp-1").first().first()
        assertEquals("Won", updatedLead.stage)
        assertNotNull(updatedLead.convertedClientId)

        val secondConvert = repo.convertLeadToClient(updatedLead, createProject = true)
        assertNull(secondConvert)
        assertEquals(1, repo.observeClients("comp-1").first().size)
        assertEquals(1, repo.observeProjects("comp-1").first().size)
    }

    @Test
    fun paymentAllocation_transitionsInvoiceStatusAndClampsOverpayment() = runTest {
        repo.createCompanyWithTemplates(CompanyEntity(id = "comp-2", name = "Apex Vision"))

        val invoice = InvoiceEntity(
            id = "inv-1",
            companyId = "comp-2",
            clientId = "cli-1",
            invoiceNumber = "APS/2026-27/0001",
            subtotalPaise = 100000_00L,
            cgstPaise = 9000_00L,
            sgstPaise = 9000_00L,
            totalPaise = 118000_00L,
            status = "Issued",
            issueDate = "01-06-2026",
            dueDate = "15-06-2026"
        )
        repo.saveInvoice(invoice)

        repo.recordPayment(
            PaymentEntity(
                companyId = "comp-2",
                clientId = "cli-1",
                invoiceId = "inv-1",
                amountPaise = 50000_00L,
                method = "UPI",
                paymentDate = "05-06-2026"
            )
        )
        val afterPartial = repo.observeInvoices("comp-2").first().first()
        assertEquals("Partial", afterPartial.status)
        assertEquals(50000_00L, afterPartial.paidPaise)

        repo.recordPayment(
            PaymentEntity(
                companyId = "comp-2",
                clientId = "cli-1",
                invoiceId = "inv-1",
                amountPaise = 90000_00L,
                method = "NEFT",
                paymentDate = "10-06-2026"
            )
        )
        val afterPaid = repo.observeInvoices("comp-2").first().first()
        assertEquals("Paid", afterPaid.status)
        assertEquals(118000_00L, afterPaid.paidPaise)
    }

    @Test
    fun quotationOnboarding_createsProjectWithNetScopeAndMarksAccepted() = runTest {
        repo.createCompanyWithTemplates(CompanyEntity(id = "comp-3", name = "Apex Vision"))

        val quote = QuotationEntity(
            companyId = "comp-3",
            clientId = "cli-99",
            quoteNumber = "QTN/2026-27/0001",
            title = "B2B Inventory Portal",
            subtotalPaise = 150000_00L,
            discountPaise = 10000_00L,
            gstRatePercent = 18,
            gstAmountPaise = 25200_00L,
            totalPaise = 165200_00L,
            status = "Sent",
            scopeSummary = "React + PHP API"
        )
        repo.saveQuotation(quote)

        val project = repo.convertQuotationToProject(quote, "Acme Traders")
        assertEquals("B2B Inventory Portal", project.name)
        assertEquals(140000_00L, project.contractValuePaise)

        val savedQuote = repo.observeQuotations("comp-3").first().first()
        assertEquals("Accepted", savedQuote.status)
    }
}

internal class InMemoryApexDao : ApexDao {
    private val companies = MutableStateFlow<List<CompanyEntity>>(emptyList())
    private val clients = MutableStateFlow<List<ClientEntity>>(emptyList())
    private val leads = MutableStateFlow<List<LeadEntity>>(emptyList())
    private val followUps = MutableStateFlow<List<FollowUpEntity>>(emptyList())
    private val services = MutableStateFlow<List<ServiceCatalogEntity>>(emptyList())
    private val quotations = MutableStateFlow<List<QuotationEntity>>(emptyList())
    private val projects = MutableStateFlow<List<ProjectEntity>>(emptyList())
    private val tasks = MutableStateFlow<List<TaskEntity>>(emptyList())
    private val bugs = MutableStateFlow<List<BugEntity>>(emptyList())
    private val milestones = MutableStateFlow<List<MilestoneEntity>>(emptyList())
    private val invoices = MutableStateFlow<List<InvoiceEntity>>(emptyList())
    private val payments = MutableStateFlow<List<PaymentEntity>>(emptyList())
    private val expenses = MutableStateFlow<List<ExpenseEntity>>(emptyList())
    private val renewals = MutableStateFlow<List<RenewalEntity>>(emptyList())
    private val servers = MutableStateFlow<List<ServerEntity>>(emptyList())
    private val monitors = MutableStateFlow<List<MonitorEntity>>(emptyList())
    private val incidents = MutableStateFlow<List<IncidentEntity>>(emptyList())
    private val codeFiles = MutableStateFlow<List<CodeFileEntity>>(emptyList())
    private val knowledge = MutableStateFlow<List<KnowledgeArticleEntity>>(emptyList())
    private val campaigns = MutableStateFlow<List<MarketingCampaignEntity>>(emptyList())
    private val posts = MutableStateFlow<List<ContentPostEntity>>(emptyList())
    private val tickets = MutableStateFlow<List<SupportTicketEntity>>(emptyList())
    private val logs = MutableStateFlow<List<ActivityLogEntity>>(emptyList())
    private val syncQueue = MutableStateFlow<List<SyncQueueEntity>>(emptyList())
    private val contacts = MutableStateFlow<List<ClientContactEntity>>(emptyList())
    private val contracts = MutableStateFlow<List<ContractEntity>>(emptyList())
    private val changeRequests = MutableStateFlow<List<ChangeRequestEntity>>(emptyList())
    private val timesheets = MutableStateFlow<List<TimesheetEntity>>(emptyList())
    private val vendors = MutableStateFlow<List<VendorEntity>>(emptyList())
    private val deployments = MutableStateFlow<List<DeploymentEntity>>(emptyList())
    private val automations = MutableStateFlow<List<AutomationWorkflowEntity>>(emptyList())
    private val commLogs = MutableStateFlow<List<CommunicationLogEntity>>(emptyList())
    private val sprints = MutableStateFlow<List<SprintEntity>>(emptyList())
    private val testCases = MutableStateFlow<List<TestCaseEntity>>(emptyList())
    private val serverBackups = MutableStateFlow<List<ServerBackupEntity>>(emptyList())
    private val maintenanceWindows = MutableStateFlow<List<MaintenanceWindowEntity>>(emptyList())
    private val portfolioItems = MutableStateFlow<List<PortfolioCaseStudyEntity>>(emptyList())

    private fun <T> upsertById(flow: MutableStateFlow<List<T>>, item: T, idOf: (T) -> String) {
        flow.value = flow.value.filterNot { idOf(it) == idOf(item) } + item
    }

    override fun observeCompanies(): Flow<List<CompanyEntity>> = companies
    override suspend fun countCompanies(): Int = companies.value.size
    override suspend fun upsertCompany(company: CompanyEntity) = upsertById(companies, company) { it.id }

    override fun observeClients(companyId: String) = clients.map { it.filter { c -> c.companyId == companyId } }
    override suspend fun upsertClient(client: ClientEntity) = upsertById(clients, client) { it.id }
    override suspend fun deleteClient(clientId: String) { clients.value = clients.value.filterNot { it.id == clientId } }

    override fun observeLeads(companyId: String) = leads.map { it.filter { l -> l.companyId == companyId } }
    override suspend fun upsertLead(lead: LeadEntity) = upsertById(leads, lead) { it.id }
    override suspend fun deleteLead(leadId: String) { leads.value = leads.value.filterNot { it.id == leadId } }

    override fun observeFollowUps(companyId: String) = followUps.map { it.filter { f -> f.companyId == companyId } }
    override suspend fun upsertFollowUp(followUp: FollowUpEntity) = upsertById(followUps, followUp) { it.id }

    override fun observeServices(companyId: String) = services.map { it.filter { s -> s.companyId == companyId } }
    override suspend fun upsertService(service: ServiceCatalogEntity) = upsertById(services, service) { it.id }
    override suspend fun upsertServices(items: List<ServiceCatalogEntity>) { items.forEach { upsertService(it) } }

    override fun observeQuotations(companyId: String) = quotations.map { it.filter { q -> q.companyId == companyId } }
    override suspend fun upsertQuotation(quotation: QuotationEntity) = upsertById(quotations, quotation) { it.id }

    override fun observeProjects(companyId: String) = projects.map { it.filter { p -> p.companyId == companyId } }
    override suspend fun upsertProject(project: ProjectEntity) = upsertById(projects, project) { it.id }
    override suspend fun deleteProject(id: String) { projects.value = projects.value.filterNot { it.id == id } }

    override fun observeTasks(companyId: String) = tasks.map { it.filter { t -> t.companyId == companyId } }
    override suspend fun upsertTask(task: TaskEntity) = upsertById(tasks, task) { it.id }
    override suspend fun deleteTask(id: String) { tasks.value = tasks.value.filterNot { it.id == id } }

    override fun observeBugs(companyId: String) = bugs.map { it.filter { b -> b.companyId == companyId } }
    override suspend fun upsertBug(bug: BugEntity) = upsertById(bugs, bug) { it.id }

    override fun observeMilestones(companyId: String) = milestones.map { it.filter { m -> m.companyId == companyId } }
    override suspend fun upsertMilestone(milestone: MilestoneEntity) = upsertById(milestones, milestone) { it.id }

    override fun observeInvoices(companyId: String) = invoices.map { it.filter { i -> i.companyId == companyId } }
    override suspend fun getInvoiceById(id: String) = invoices.value.firstOrNull { it.id == id }
    override suspend fun upsertInvoice(invoice: InvoiceEntity) = upsertById(invoices, invoice) { it.id }

    override fun observePayments(companyId: String) = payments.map { it.filter { p -> p.companyId == companyId } }
    override suspend fun upsertPayment(payment: PaymentEntity) = upsertById(payments, payment) { it.id }

    override fun observeExpenses(companyId: String) = expenses.map { it.filter { e -> e.companyId == companyId } }
    override suspend fun upsertExpense(expense: ExpenseEntity) = upsertById(expenses, expense) { it.id }

    override fun observeRenewals(companyId: String) = renewals.map { it.filter { r -> r.companyId == companyId } }
    override suspend fun upsertRenewal(renewal: RenewalEntity) = upsertById(renewals, renewal) { it.id }

    override fun observeServers(companyId: String) = servers.map { it.filter { s -> s.companyId == companyId } }
    override suspend fun upsertServer(server: ServerEntity) = upsertById(servers, server) { it.id }
    override suspend fun deleteServer(serverId: String) { servers.value = servers.value.filterNot { it.id == serverId } }

    override fun observeMonitors(companyId: String) = monitors.map { it.filter { m -> m.companyId == companyId } }
    override suspend fun upsertMonitor(monitor: MonitorEntity) = upsertById(monitors, monitor) { it.id }
    override suspend fun deleteMonitor(monitorId: String) { monitors.value = monitors.value.filterNot { it.id == monitorId } }

    override fun observeIncidents(companyId: String) = incidents.map { it.filter { i -> i.companyId == companyId } }
    override suspend fun upsertIncident(incident: IncidentEntity) = upsertById(incidents, incident) { it.id }

    override fun observeCodeFiles(companyId: String) = codeFiles.map { it.filter { f -> f.companyId == companyId } }
    override suspend fun upsertCodeFile(file: CodeFileEntity) = upsertById(codeFiles, file) { it.id }
    override suspend fun deleteCodeFile(fileId: String) { codeFiles.value = codeFiles.value.filterNot { it.id == fileId } }

    override fun observeKnowledgeArticles(companyId: String) = knowledge.map { it.filter { k -> k.companyId == companyId } }
    override suspend fun upsertKnowledgeArticle(article: KnowledgeArticleEntity) = upsertById(knowledge, article) { it.id }
    override suspend fun upsertKnowledgeArticles(articles: List<KnowledgeArticleEntity>) { articles.forEach { upsertKnowledgeArticle(it) } }

    override fun observeCampaigns(companyId: String) = campaigns.map { it.filter { c -> c.companyId == companyId } }
    override suspend fun upsertCampaign(campaign: MarketingCampaignEntity) = upsertById(campaigns, campaign) { it.id }

    override fun observeContentPosts(companyId: String) = posts.map { it.filter { p -> p.companyId == companyId } }
    override suspend fun upsertContentPost(post: ContentPostEntity) = upsertById(posts, post) { it.id }

    override fun observeSupportTickets(companyId: String) = tickets.map { it.filter { t -> t.companyId == companyId } }
    override suspend fun upsertSupportTicket(ticket: SupportTicketEntity) = upsertById(tickets, ticket) { it.id }

    override fun observeActivityLogs(companyId: String) = logs.map { it.filter { l -> l.companyId == companyId } }
    override suspend fun insertActivityLog(log: ActivityLogEntity) = upsertById(logs, log) { it.id }

    override fun observeSyncQueue(companyId: String) = syncQueue.map { it.filter { s -> s.companyId == companyId } }
    override suspend fun enqueueSync(item: SyncQueueEntity) = upsertById(syncQueue, item) { it.id }
    override suspend fun markAllSynced(companyId: String) {
        syncQueue.value = syncQueue.value.map { if (it.companyId == companyId) it.copy(status = "Synced") else it }
    }

    override fun observeClientContacts(companyId: String) = contacts.map { it.filter { c -> c.companyId == companyId } }
    override suspend fun upsertClientContact(contact: ClientContactEntity) = upsertById(contacts, contact) { it.id }

    override fun observeContracts(companyId: String) = contracts.map { it.filter { c -> c.companyId == companyId } }
    override suspend fun upsertContract(contract: ContractEntity) = upsertById(contracts, contract) { it.id }

    override fun observeChangeRequests(companyId: String) = changeRequests.map { it.filter { c -> c.companyId == companyId } }
    override suspend fun upsertChangeRequest(cr: ChangeRequestEntity) = upsertById(changeRequests, cr) { it.id }

    override fun observeTimesheets(companyId: String) = timesheets.map { it.filter { t -> t.companyId == companyId } }
    override suspend fun upsertTimesheet(entry: TimesheetEntity) = upsertById(timesheets, entry) { it.id }

    override fun observeVendors(companyId: String) = vendors.map { it.filter { v -> v.companyId == companyId } }
    override suspend fun upsertVendor(vendor: VendorEntity) = upsertById(vendors, vendor) { it.id }

    override fun observeDeployments(companyId: String) = deployments.map { it.filter { d -> d.companyId == companyId } }
    override suspend fun upsertDeployment(deployment: DeploymentEntity) = upsertById(deployments, deployment) { it.id }

    override fun observeAutomations(companyId: String) = automations.map { it.filter { a -> a.companyId == companyId } }
    override suspend fun upsertAutomation(workflow: AutomationWorkflowEntity) = upsertById(automations, workflow) { it.id }
    override suspend fun upsertAutomations(workflows: List<AutomationWorkflowEntity>) { workflows.forEach { upsertAutomation(it) } }

    override fun observeCommunicationLogs(companyId: String) = commLogs.map { it.filter { c -> c.companyId == companyId } }
    override suspend fun upsertCommunicationLog(log: CommunicationLogEntity) = upsertById(commLogs, log) { it.id }

    override fun observeSprints(companyId: String) = sprints.map { it.filter { s -> s.companyId == companyId } }
    override suspend fun upsertSprint(sprint: SprintEntity) = upsertById(sprints, sprint) { it.id }

    override fun observeTestCases(companyId: String) = testCases.map { it.filter { t -> t.companyId == companyId } }
    override suspend fun upsertTestCase(testCase: TestCaseEntity) = upsertById(testCases, testCase) { it.id }

    override fun observeServerBackups(companyId: String) = serverBackups.map { it.filter { b -> b.companyId == companyId } }
    override suspend fun upsertServerBackup(backup: ServerBackupEntity) = upsertById(serverBackups, backup) { it.id }

    override fun observeMaintenanceWindows(companyId: String) = maintenanceWindows.map { it.filter { w -> w.companyId == companyId } }
    override suspend fun upsertMaintenanceWindow(window: MaintenanceWindowEntity) = upsertById(maintenanceWindows, window) { it.id }

    override fun observePortfolioItems(companyId: String) = portfolioItems.map { it.filter { p -> p.companyId == companyId } }
    override suspend fun upsertPortfolioItem(item: PortfolioCaseStudyEntity) = upsertById(portfolioItems, item) { it.id }
}
