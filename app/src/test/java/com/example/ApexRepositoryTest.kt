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

    @Test
    fun deletePayment_recalculatesLinkedInvoiceBalanceAndStatus() = runTest {
        repo.createCompanyWithTemplates(CompanyEntity(id = "comp-del-1", name = "Apex Vision"))

        val invoice = InvoiceEntity(
            id = "inv-del-1",
            companyId = "comp-del-1",
            clientId = "cli-1",
            invoiceNumber = "APS/2026-27/0010",
            subtotalPaise = 100000_00L,
            cgstPaise = 9000_00L,
            sgstPaise = 9000_00L,
            totalPaise = 118000_00L,
            status = "Issued",
            issueDate = "01-06-2026",
            dueDate = "15-06-2026"
        )
        repo.saveInvoice(invoice)

        val p1 = PaymentEntity(
            id = "pay-1",
            companyId = "comp-del-1",
            clientId = "cli-1",
            invoiceId = "inv-del-1",
            amountPaise = 50000_00L,
            method = "UPI",
            paymentDate = "05-06-2026"
        )
        val p2 = PaymentEntity(
            id = "pay-2",
            companyId = "comp-del-1",
            clientId = "cli-1",
            invoiceId = "inv-del-1",
            amountPaise = 68000_00L,
            method = "NEFT",
            paymentDate = "08-06-2026"
        )
        repo.recordPayment(p1)
        repo.recordPayment(p2)
        assertEquals("Paid", repo.observeInvoices("comp-del-1").first().first().status)

        repo.deletePayment(p2)
        val afterFirstDelete = repo.observeInvoices("comp-del-1").first().first()
        assertEquals("Partial", afterFirstDelete.status)
        assertEquals(50000_00L, afterFirstDelete.paidPaise)

        repo.deletePayment(p1)
        val afterSecondDelete = repo.observeInvoices("comp-del-1").first().first()
        assertEquals("Issued", afterSecondDelete.status)
        assertEquals(0L, afterSecondDelete.paidPaise)
        assertEquals(0, repo.observePayments("comp-del-1").first().size)
    }

    @Test
    fun deleteInvoice_cleansUpLineItemsChargesAndStudioMeta() = runTest {
        repo.createCompanyWithTemplates(CompanyEntity(id = "comp-del-2", name = "Apex Vision"))
        val invoice = InvoiceEntity(
            id = "inv-studio-1",
            companyId = "comp-del-2",
            clientId = "cli-1",
            invoiceNumber = "APS/2026-27/0020",
            subtotalPaise = 50000_00L,
            totalPaise = 59000_00L,
            status = "Issued",
            issueDate = "01-06-2026",
            dueDate = "15-06-2026"
        )
        repo.saveStudioInvoice(
            invoice = invoice,
            lineItems = listOf(
                InvoiceLineItemEntity(
                    companyId = "comp-del-2",
                    invoiceId = "inv-studio-1",
                    itemName = "Android Module",
                    quantity = 1.0,
                    unitPricePaise = 50000_00L,
                    taxablePaise = 50000_00L,
                    lineTotalPaise = 59000_00L
                )
            ),
            charges = listOf(
                InvoiceAdditionalChargeEntity(
                    companyId = "comp-del-2",
                    invoiceId = "inv-studio-1",
                    label = "Deployment Fee",
                    amountPaise = 1000_00L
                )
            ),
            meta = InvoiceStudioMetaEntity(
                invoiceId = "inv-studio-1",
                companyId = "comp-del-2",
                templateId = "modern_minimal"
            )
        )
        assertEquals(1, repo.observeInvoiceLineItems("comp-del-2").first().size)
        assertEquals(1, repo.observeInvoiceAdditionalCharges("comp-del-2").first().size)
        assertEquals(1, repo.observeInvoiceStudioMeta("comp-del-2").first().size)

        repo.deleteInvoice(invoice)
        assertEquals(0, repo.observeInvoices("comp-del-2").first().size)
        assertEquals(0, repo.observeInvoiceLineItems("comp-del-2").first().size)
        assertEquals(0, repo.observeInvoiceAdditionalCharges("comp-del-2").first().size)
        assertEquals(0, repo.observeInvoiceStudioMeta("comp-del-2").first().size)
    }

    @Test
    fun universalDelete_removesRecordsAcrossModulesAndArchivesCompany() = runTest {
        val comp1 = CompanyEntity(id = "comp-u1", name = "Studio One")
        val comp2 = CompanyEntity(id = "comp-u2", name = "Studio Two")
        repo.createCompanyWithTemplates(comp1)
        repo.createCompanyWithTemplates(comp2)

        val exp = ExpenseEntity(companyId = "comp-u1", category = "Cloud", vendor = "Hetzner VPS", amountPaise = 1000_00L, expenseDate = "01-06-2026")
        repo.saveExpense(exp)
        val ticket = SupportTicketEntity(companyId = "comp-u1", clientId = "cli-1", ticketNumber = "TKT-1", subject = "SSL Renewal")
        repo.saveSupportTicket(ticket)
        val note = CreditDebitNoteEntity(companyId = "comp-u1", invoiceId = "inv-1", clientId = "cli-1", noteType = "Credit Note", noteNumber = "CN-001", totalPaise = 500_00L, issueDate = "01-06-2026")
        repo.saveCreditDebitNote(note)

        repo.deleteExpense(exp)
        repo.deleteSupportTicket(ticket)
        repo.deleteCreditDebitNote(note)
        repo.archiveCompany(comp2)

        assertEquals(0, repo.observeExpenses("comp-u1").first().size)
        assertEquals(0, repo.observeSupportTickets("comp-u1").first().size)
        assertEquals(0, repo.observeCreditDebitNotes("comp-u1").first().size)
        assertEquals(1, repo.observeCompanies().first().size)
        assertEquals("comp-u1", repo.observeCompanies().first().first().id)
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

    override fun observeCompanies(): Flow<List<CompanyEntity>> = companies.map { it.filter { c -> !c.isArchived } }
    override suspend fun countCompanies(): Int = companies.value.size
    override suspend fun upsertCompany(company: CompanyEntity) = upsertById(companies, company) { it.id }
    override suspend fun archiveCompany(id: String) {
        companies.value = companies.value.map { if (it.id == id) it.copy(isArchived = true) else it }
    }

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

    private val studioLineItems = MutableStateFlow<List<InvoiceLineItemEntity>>(emptyList())
    private val studioCharges = MutableStateFlow<List<InvoiceAdditionalChargeEntity>>(emptyList())
    private val studioMeta = MutableStateFlow<List<InvoiceStudioMetaEntity>>(emptyList())
    private val bankAccounts = MutableStateFlow<List<CompanyBankAccountEntity>>(emptyList())
    private val creditDebitNotes = MutableStateFlow<List<CreditDebitNoteEntity>>(emptyList())
    private val recurringInvoices = MutableStateFlow<List<RecurringInvoiceEntity>>(emptyList())

    override fun observeInvoiceLineItems(companyId: String) = studioLineItems.map { it.filter { i -> i.companyId == companyId } }
    override suspend fun getLineItemsForInvoice(invoiceId: String) = studioLineItems.value.filter { it.invoiceId == invoiceId }
    override suspend fun upsertInvoiceLineItems(items: List<InvoiceLineItemEntity>) { items.forEach { upsertById(studioLineItems, it) { x -> x.id } } }
    override suspend fun deleteLineItemsForInvoice(invoiceId: String) { studioLineItems.value = studioLineItems.value.filterNot { it.invoiceId == invoiceId } }

    override fun observeInvoiceAdditionalCharges(companyId: String) = studioCharges.map { it.filter { c -> c.companyId == companyId } }
    override suspend fun getAdditionalChargesForInvoice(invoiceId: String) = studioCharges.value.filter { it.invoiceId == invoiceId }
    override suspend fun upsertInvoiceAdditionalCharges(charges: List<InvoiceAdditionalChargeEntity>) { charges.forEach { upsertById(studioCharges, it) { x -> x.id } } }
    override suspend fun deleteAdditionalChargesForInvoice(invoiceId: String) { studioCharges.value = studioCharges.value.filterNot { it.invoiceId == invoiceId } }

    override fun observeInvoiceStudioMeta(companyId: String) = studioMeta.map { it.filter { m -> m.companyId == companyId } }
    override suspend fun getInvoiceStudioMeta(invoiceId: String) = studioMeta.value.firstOrNull { it.invoiceId == invoiceId }
    override suspend fun upsertInvoiceStudioMeta(meta: InvoiceStudioMetaEntity) = upsertById(studioMeta, meta) { it.invoiceId }
    override suspend fun deleteInvoiceStudioMeta(invoiceId: String) { studioMeta.value = studioMeta.value.filterNot { it.invoiceId == invoiceId } }

    override suspend fun deleteDraftInvoice(invoiceId: String): Int {
        val before = invoices.value.size
        invoices.value = invoices.value.filterNot { it.id == invoiceId && it.status == "Draft" && it.paidPaise == 0L }
        return before - invoices.value.size
    }

    override fun observeCompanyBankAccounts(companyId: String) = bankAccounts.map { it.filter { b -> b.companyId == companyId } }
    override suspend fun upsertCompanyBankAccount(account: CompanyBankAccountEntity) = upsertById(bankAccounts, account) { it.id }
    override suspend fun clearDefaultBankAccounts(companyId: String) {
        bankAccounts.value = bankAccounts.value.map { if (it.companyId == companyId) it.copy(isDefault = false) else it }
    }
    override suspend fun markDefaultBankAccount(id: String, companyId: String) {
        bankAccounts.value = bankAccounts.value.map { if (it.companyId == companyId && it.id == id) it.copy(isDefault = true) else it }
    }
    override suspend fun deleteCompanyBankAccount(id: String) { bankAccounts.value = bankAccounts.value.filterNot { it.id == id } }

    override fun observeCreditDebitNotes(companyId: String) = creditDebitNotes.map { it.filter { n -> n.companyId == companyId } }
    override suspend fun upsertCreditDebitNote(note: CreditDebitNoteEntity) = upsertById(creditDebitNotes, note) { it.id }

    override fun observeRecurringInvoices(companyId: String) = recurringInvoices.map { it.filter { r -> r.companyId == companyId } }
    override suspend fun upsertRecurringInvoice(schedule: RecurringInvoiceEntity) = upsertById(recurringInvoices, schedule) { it.id }
    override suspend fun deleteRecurringInvoice(id: String) { recurringInvoices.value = recurringInvoices.value.filterNot { it.id == id } }

    override suspend fun deleteFollowUp(id: String) { followUps.value = followUps.value.filterNot { it.id == id } }
    override suspend fun deleteService(id: String) { services.value = services.value.filterNot { it.id == id } }
    override suspend fun deleteQuotation(id: String) { quotations.value = quotations.value.filterNot { it.id == id } }
    override suspend fun deleteBug(id: String) { bugs.value = bugs.value.filterNot { it.id == id } }
    override suspend fun deleteMilestone(id: String) { milestones.value = milestones.value.filterNot { it.id == id } }
    override suspend fun deleteInvoice(id: String) { invoices.value = invoices.value.filterNot { it.id == id } }
    override suspend fun deletePayment(id: String) { payments.value = payments.value.filterNot { it.id == id } }
    override suspend fun deleteExpense(id: String) { expenses.value = expenses.value.filterNot { it.id == id } }
    override suspend fun deleteRenewal(id: String) { renewals.value = renewals.value.filterNot { it.id == id } }
    override suspend fun deleteIncident(id: String) { incidents.value = incidents.value.filterNot { it.id == id } }
    override suspend fun deleteKnowledgeArticle(id: String) { knowledge.value = knowledge.value.filterNot { it.id == id } }
    override suspend fun deleteCampaign(id: String) { campaigns.value = campaigns.value.filterNot { it.id == id } }
    override suspend fun deleteContentPost(id: String) { posts.value = posts.value.filterNot { it.id == id } }
    override suspend fun deleteSupportTicket(id: String) { tickets.value = tickets.value.filterNot { it.id == id } }
    override suspend fun deleteClientContact(id: String) { contacts.value = contacts.value.filterNot { it.id == id } }
    override suspend fun deleteContract(id: String) { contracts.value = contracts.value.filterNot { it.id == id } }
    override suspend fun deleteChangeRequest(id: String) { changeRequests.value = changeRequests.value.filterNot { it.id == id } }
    override suspend fun deleteTimesheet(id: String) { timesheets.value = timesheets.value.filterNot { it.id == id } }
    override suspend fun deleteVendor(id: String) { vendors.value = vendors.value.filterNot { it.id == id } }
    override suspend fun deleteDeployment(id: String) { deployments.value = deployments.value.filterNot { it.id == id } }
    override suspend fun deleteAutomation(id: String) { automations.value = automations.value.filterNot { it.id == id } }
    override suspend fun deleteCommunicationLog(id: String) { commLogs.value = commLogs.value.filterNot { it.id == id } }
    override suspend fun deleteSprint(id: String) { sprints.value = sprints.value.filterNot { it.id == id } }
    override suspend fun deleteTestCase(id: String) { testCases.value = testCases.value.filterNot { it.id == id } }
    override suspend fun deleteServerBackup(id: String) { serverBackups.value = serverBackups.value.filterNot { it.id == id } }
    override suspend fun deleteMaintenanceWindow(id: String) { maintenanceWindows.value = maintenanceWindows.value.filterNot { it.id == id } }
    override suspend fun deletePortfolioItem(id: String) { portfolioItems.value = portfolioItems.value.filterNot { it.id == id } }
    override suspend fun deleteCreditDebitNote(id: String) { creditDebitNotes.value = creditDebitNotes.value.filterNot { it.id == id } }
}
