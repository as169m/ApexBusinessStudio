package com.example.data.repository

import com.example.core.BusinessCalculations
import com.example.core.ParsedWorkspaceBackup
import com.example.data.local.*
import kotlinx.coroutines.flow.Flow
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class ApexRepository(private val dao: ApexDao) {

    fun observeCompanies(): Flow<List<CompanyEntity>> = dao.observeCompanies()
    fun observeClients(companyId: String): Flow<List<ClientEntity>> = dao.observeClients(companyId)
    fun observeLeads(companyId: String): Flow<List<LeadEntity>> = dao.observeLeads(companyId)
    fun observeFollowUps(companyId: String): Flow<List<FollowUpEntity>> = dao.observeFollowUps(companyId)
    fun observeServices(companyId: String): Flow<List<ServiceCatalogEntity>> = dao.observeServices(companyId)
    fun observeQuotations(companyId: String): Flow<List<QuotationEntity>> = dao.observeQuotations(companyId)
    fun observeProjects(companyId: String): Flow<List<ProjectEntity>> = dao.observeProjects(companyId)
    fun observeTasks(companyId: String): Flow<List<TaskEntity>> = dao.observeTasks(companyId)
    fun observeBugs(companyId: String): Flow<List<BugEntity>> = dao.observeBugs(companyId)
    fun observeMilestones(companyId: String): Flow<List<MilestoneEntity>> = dao.observeMilestones(companyId)
    fun observeInvoices(companyId: String): Flow<List<InvoiceEntity>> = dao.observeInvoices(companyId)
    fun observePayments(companyId: String): Flow<List<PaymentEntity>> = dao.observePayments(companyId)
    fun observeExpenses(companyId: String): Flow<List<ExpenseEntity>> = dao.observeExpenses(companyId)
    fun observeRenewals(companyId: String): Flow<List<RenewalEntity>> = dao.observeRenewals(companyId)
    fun observeServers(companyId: String): Flow<List<ServerEntity>> = dao.observeServers(companyId)
    fun observeMonitors(companyId: String): Flow<List<MonitorEntity>> = dao.observeMonitors(companyId)
    fun observeIncidents(companyId: String): Flow<List<IncidentEntity>> = dao.observeIncidents(companyId)
    fun observeCodeFiles(companyId: String): Flow<List<CodeFileEntity>> = dao.observeCodeFiles(companyId)
    fun observeKnowledgeArticles(companyId: String): Flow<List<KnowledgeArticleEntity>> = dao.observeKnowledgeArticles(companyId)
    fun observeCampaigns(companyId: String): Flow<List<MarketingCampaignEntity>> = dao.observeCampaigns(companyId)
    fun observeContentPosts(companyId: String): Flow<List<ContentPostEntity>> = dao.observeContentPosts(companyId)
    fun observeSupportTickets(companyId: String): Flow<List<SupportTicketEntity>> = dao.observeSupportTickets(companyId)
    fun observeActivityLogs(companyId: String): Flow<List<ActivityLogEntity>> = dao.observeActivityLogs(companyId)
    fun observeSyncQueue(companyId: String): Flow<List<SyncQueueEntity>> = dao.observeSyncQueue(companyId)
    fun observeClientContacts(companyId: String): Flow<List<ClientContactEntity>> = dao.observeClientContacts(companyId)
    fun observeContracts(companyId: String): Flow<List<ContractEntity>> = dao.observeContracts(companyId)
    fun observeChangeRequests(companyId: String): Flow<List<ChangeRequestEntity>> = dao.observeChangeRequests(companyId)
    fun observeTimesheets(companyId: String): Flow<List<TimesheetEntity>> = dao.observeTimesheets(companyId)
    fun observeVendors(companyId: String): Flow<List<VendorEntity>> = dao.observeVendors(companyId)
    fun observeDeployments(companyId: String): Flow<List<DeploymentEntity>> = dao.observeDeployments(companyId)
    fun observeAutomations(companyId: String): Flow<List<AutomationWorkflowEntity>> = dao.observeAutomations(companyId)
    fun observeCommunicationLogs(companyId: String): Flow<List<CommunicationLogEntity>> = dao.observeCommunicationLogs(companyId)
    fun observeSprints(companyId: String): Flow<List<SprintEntity>> = dao.observeSprints(companyId)
    fun observeTestCases(companyId: String): Flow<List<TestCaseEntity>> = dao.observeTestCases(companyId)
    fun observeServerBackups(companyId: String): Flow<List<ServerBackupEntity>> = dao.observeServerBackups(companyId)
    fun observeMaintenanceWindows(companyId: String): Flow<List<MaintenanceWindowEntity>> = dao.observeMaintenanceWindows(companyId)
    fun observePortfolioItems(companyId: String): Flow<List<PortfolioCaseStudyEntity>> = dao.observePortfolioItems(companyId)
    fun observeInvoiceLineItems(companyId: String): Flow<List<InvoiceLineItemEntity>> = dao.observeInvoiceLineItems(companyId)
    fun observeInvoiceAdditionalCharges(companyId: String): Flow<List<InvoiceAdditionalChargeEntity>> = dao.observeInvoiceAdditionalCharges(companyId)
    fun observeInvoiceStudioMeta(companyId: String): Flow<List<InvoiceStudioMetaEntity>> = dao.observeInvoiceStudioMeta(companyId)
    fun observeCompanyBankAccounts(companyId: String): Flow<List<CompanyBankAccountEntity>> = dao.observeCompanyBankAccounts(companyId)
    fun observeCreditDebitNotes(companyId: String): Flow<List<CreditDebitNoteEntity>> = dao.observeCreditDebitNotes(companyId)
    fun observeRecurringInvoices(companyId: String): Flow<List<RecurringInvoiceEntity>> = dao.observeRecurringInvoices(companyId)

    suspend fun createCompanyWithTemplates(company: CompanyEntity): CompanyEntity {
        dao.upsertCompany(company)
        seedReusableTemplates(company.id)
        logAndQueue(company.id, "Company", company.name, "Created business workspace", "company", company.id, "CREATE")
        return company
    }

    suspend fun updateCompany(company: CompanyEntity) {
        dao.upsertCompany(company)
        logAndQueue(company.id, "Company", company.name, "Updated business profile", "company", company.id, "UPDATE")
    }

    private suspend fun seedReusableTemplates(companyId: String) {
        val defaultServices = listOf(
            ServiceCatalogEntity(
                companyId = companyId,
                name = "Native Android Application",
                category = "Mobile Development",
                pricingModel = "Milestone-based",
                defaultRatePaise = 150000_00L,
                estimatedDuration = "8 Weeks",
                sacCode = "998314",
                gstRatePercent = 18,
                description = "Kotlin + Jetpack Compose native Android app with offline Room database & API sync.",
                deliverables = "Source code, Play Store AAB, technical documentation"
            ),
            ServiceCatalogEntity(
                companyId = companyId,
                name = "React Web Application",
                category = "Web Development",
                pricingModel = "Fixed Price",
                defaultRatePaise = 120000_00L,
                estimatedDuration = "6 Weeks",
                sacCode = "998314",
                gstRatePercent = 18,
                description = "Responsive TypeScript + React + Tailwind CSS admin dashboard or SaaS frontend.",
                deliverables = "Production bundle, Git repository, deployment guide"
            ),
            ServiceCatalogEntity(
                companyId = companyId,
                name = "PHP / MySQL REST API Backend",
                category = "Backend & APIs",
                pricingModel = "Fixed Price",
                defaultRatePaise = 75000_00L,
                estimatedDuration = "4 Weeks",
                sacCode = "998314",
                gstRatePercent = 18,
                description = "Modular procedural PHP REST API with prepared mysqli statements, JWT auth, and RBAC.",
                deliverables = "API endpoints, MySQL migrations, OpenAPI spec"
            ),
            ServiceCatalogEntity(
                companyId = companyId,
                name = "Annual Maintenance Contract (AMC)",
                category = "Maintenance",
                pricingModel = "Annual",
                defaultRatePaise = 48000_00L,
                estimatedDuration = "12 Months",
                sacCode = "998313",
                gstRatePercent = 18,
                description = "Priority bug fixes, security patches, SSL & uptime monitoring, and monthly backups.",
                deliverables = "SLA response coverage, monthly health report"
            ),
            ServiceCatalogEntity(
                companyId = companyId,
                name = "Ubuntu VPS & DevOps Setup",
                category = "Infrastructure",
                pricingModel = "Fixed Price",
                defaultRatePaise = 25000_00L,
                estimatedDuration = "1 Week",
                sacCode = "998315",
                gstRatePercent = 18,
                description = "Hardened Ubuntu VPS with Nginx, SSL, systemd services, automated backups, and firewall.",
                deliverables = "Server runbook, verified backup script, SSL auto-renewal"
            ),
            ServiceCatalogEntity(
                companyId = companyId,
                name = "UI/UX Product Design",
                category = "Design",
                pricingModel = "Fixed Price",
                defaultRatePaise = 45000_00L,
                estimatedDuration = "2 Weeks",
                sacCode = "998391",
                gstRatePercent = 18,
                description = "Wireframes, Material 3 / Web design system, and clickable interactive prototypes.",
                deliverables = "Design tokens, component library, handoff specs"
            )
        )
        dao.upsertServices(defaultServices)

        val defaultKnowledge = listOf(
            KnowledgeArticleEntity(
                companyId = companyId,
                title = "SOP: Client Onboarding & Project Kickoff",
                category = "Business Processes",
                articleType = "SOP",
                content = "1. Confirm signed quotation/SOW and collect advance invoice payment.\n2. Create Client 360 profile & link primary/billing/technical contacts.\n3. Provision Git repository, staging server, and uptime monitor.\n4. Schedule kickoff call and publish milestone timeline.",
                tags = "sop,onboarding,crm"
            ),
            KnowledgeArticleEntity(
                companyId = companyId,
                title = "SOP: Production Deployment & Rollback Verification",
                category = "DevOps",
                articleType = "SOP",
                content = "1. Run automated tests and verify build checksum.\n2. Take verified database & config backup before deployment.\n3. Validate Nginx/systemd config syntax before reload.\n4. Run post-deploy health check via Apex Website Monitor.\n5. Document rollback tag in release history.",
                tags = "sop,deployment,nginx,vps"
            ),
            KnowledgeArticleEntity(
                companyId = companyId,
                title = "Troubleshooting: Nginx 502 Bad Gateway with PHP-FPM / Uvicorn",
                category = "Troubleshooting",
                articleType = "Troubleshooting",
                content = "Root Cause: Upstream socket unreachable or worker crashed.\nDiagnostics:\n- systemctl status php8.2-fpm nginx\n- tail -n 100 /var/log/nginx/error.log\nSolution: Verify unix socket permissions in pool.d/www.conf and upstream proxy_pass port.",
                tags = "nginx,502,php,uvicorn",
                errorSignature = "502 Bad Gateway connect() to unix:/run/php/php-fpm.sock failed"
            )
        )
        dao.upsertKnowledgeArticles(defaultKnowledge)

        dao.upsertCodeFile(
            CodeFileEntity(
                companyId = companyId,
                fileName = "health_check.php",
                folderPath = "backend-php/api/v1/",
                language = "PHP",
                content = """<?php
declare(strict_types=1);

header('Content-Type: application/json; charset=utf-8');

echo json_encode([
    'success' => true,
    'message' => 'Apex Business API healthy',
    'data' => [
        'service' => 'apex-business-api',
        'version' => 'v1',
        'timestampUtc' => gmdate('c')
    ]
], JSON_PRETTY_PRINT);
"""
            )
        )
        seedDefaultAutomations(companyId)
    }

    suspend fun seedDefaultAutomations(companyId: String) {
        val templates = listOf(
            AutomationWorkflowEntity(
                companyId = companyId,
                name = "Lead Follow-up Cadence",
                triggerEvent = "lead.created",
                actionSummary = "Checks open leads without scheduled follow-ups and queues a reminder.",
                requiresApproval = false,
                isEnabled = false
            ),
            AutomationWorkflowEntity(
                companyId = companyId,
                name = "Quotation Follow-up Guard",
                triggerEvent = "quotation.sent",
                actionSummary = "Identifies Sent / Under Review quotations awaiting client sign-off.",
                requiresApproval = false,
                isEnabled = false
            ),
            AutomationWorkflowEntity(
                companyId = companyId,
                name = "Overdue Receivables Watch",
                triggerEvent = "payment.overdue",
                actionSummary = "Scans unpaid invoices and drafts follow-up tasks for receivables collection.",
                requiresApproval = true,
                isEnabled = false
            ),
            AutomationWorkflowEntity(
                companyId = companyId,
                name = "SSL & Renewal Expiry Alert",
                triggerEvent = "subscription.renewal.due",
                actionSummary = "Flags monitors with SSL < 15 days remaining and upcoming domain/VPS renewals.",
                requiresApproval = false,
                isEnabled = false
            ),
            AutomationWorkflowEntity(
                companyId = companyId,
                name = "Incident Auto-Triage",
                triggerEvent = "monitor.check.failed",
                actionSummary = "Cross-references active incidents with Knowledge Base troubleshooting SOPs.",
                requiresApproval = true,
                isEnabled = false
            )
        )
        dao.upsertAutomations(templates)
    }

    suspend fun saveClient(client: ClientEntity) {
        dao.upsertClient(client)
        logAndQueue(client.companyId, "CRM", client.companyName, "Saved client (${client.status})", "client", client.id, "UPSERT")
    }

    suspend fun deleteClient(companyId: String, clientId: String, name: String) {
        dao.deleteClient(clientId)
        logAndQueue(companyId, "CRM", name, "Removed client record", "client", clientId, "DELETE")
    }

    suspend fun saveLead(lead: LeadEntity) {
        dao.upsertLead(lead)
        logAndQueue(lead.companyId, "CRM", lead.name, "Lead stage: ${lead.stage}", "lead", lead.id, "UPSERT")
    }

    suspend fun convertLeadToClient(lead: LeadEntity, createProject: Boolean): ClientEntity? {
        if (lead.convertedClientId != null) return null
        val client = ClientEntity(
            companyId = lead.companyId,
            companyName = lead.companyName.ifBlank { lead.name },
            contactPerson = lead.name,
            email = if (lead.contactInfo.contains("@")) lead.contactInfo else "",
            mobile = if (!lead.contactInfo.contains("@")) lead.contactInfo else "",
            leadSource = lead.source,
            status = "Active",
            notes = "Converted from lead: ${lead.requirement}"
        )
        dao.upsertClient(client)
        dao.upsertLead(lead.copy(stage = "Won", probabilityPercent = 100, convertedClientId = client.id))
        logAndQueue(lead.companyId, "CRM", client.companyName, "Converted won lead to active client", "client", client.id, "CREATE")

        if (createProject) {
            val today = todayDdMmYyyy()
            val project = ProjectEntity(
                companyId = lead.companyId,
                clientId = client.id,
                name = "${client.companyName} - ${lead.interestedService}",
                projectType = lead.interestedService,
                status = "Planning",
                startDate = today,
                contractValuePaise = lead.estimatedBudgetPaise,
                description = lead.requirement
            )
            dao.upsertProject(project)
            logAndQueue(lead.companyId, "Projects", project.name, "Auto-created project from converted lead", "project", project.id, "CREATE")
        }
        return client
    }

    suspend fun saveFollowUp(followUp: FollowUpEntity) {
        dao.upsertFollowUp(followUp)
        logAndQueue(followUp.companyId, "CRM", followUp.title, "Follow-up ${followUp.status} (${followUp.dueDate})", "followup", followUp.id, "UPSERT")
    }

    suspend fun saveService(service: ServiceCatalogEntity) {
        dao.upsertService(service)
        logAndQueue(service.companyId, "CRM", service.name, "Saved service catalog item", "service", service.id, "UPSERT")
    }

    suspend fun saveQuotation(quotation: QuotationEntity) {
        dao.upsertQuotation(quotation)
        logAndQueue(quotation.companyId, "CRM", quotation.quoteNumber, "Quotation ${quotation.status}: ${quotation.title}", "quotation", quotation.id, "UPSERT")
    }

    suspend fun saveProject(project: ProjectEntity) {
        dao.upsertProject(project)
        logAndQueue(project.companyId, "Projects", project.name, "Project ${project.status}", "project", project.id, "UPSERT")
    }

    suspend fun saveTask(task: TaskEntity) {
        dao.upsertTask(task)
        logAndQueue(task.companyId, "Projects", task.title, "Task moved to ${task.kanbanColumn}", "task", task.id, "UPSERT")
    }

    suspend fun saveBug(bug: BugEntity) {
        dao.upsertBug(bug)
        logAndQueue(bug.companyId, "Projects", bug.title, "Bug ${bug.severity} (${bug.status})", "bug", bug.id, "UPSERT")
    }

    suspend fun saveMilestone(milestone: MilestoneEntity) {
        dao.upsertMilestone(milestone)
        logAndQueue(milestone.companyId, "Projects", milestone.title, "Milestone updated", "milestone", milestone.id, "UPSERT")
    }

    suspend fun saveInvoice(invoice: InvoiceEntity) {
        dao.upsertInvoice(invoice)
        logAndQueue(invoice.companyId, "Finance", invoice.invoiceNumber, "Invoice ${invoice.status}", "invoice", invoice.id, "UPSERT")
    }

    suspend fun recordPayment(payment: PaymentEntity) {
        dao.upsertPayment(payment)
        val invoice = dao.getInvoiceById(payment.invoiceId)
        if (invoice != null) {
            val newPaid = (invoice.paidPaise + payment.amountPaise).coerceAtMost(invoice.totalPaise)
            val newStatus = when {
                newPaid >= invoice.totalPaise -> "Paid"
                newPaid > 0L -> "Partial"
                else -> invoice.status
            }
            dao.upsertInvoice(invoice.copy(paidPaise = newPaid, status = newStatus))
        }
        logAndQueue(payment.companyId, "Finance", payment.method, "Recorded payment allocation", "payment", payment.id, "CREATE")
    }

    suspend fun saveExpense(expense: ExpenseEntity) {
        dao.upsertExpense(expense)
        logAndQueue(expense.companyId, "Finance", expense.category, "Recorded expense (${expense.vendor})", "expense", expense.id, "UPSERT")
    }

    suspend fun saveRenewal(renewal: RenewalEntity) {
        dao.upsertRenewal(renewal)
        logAndQueue(renewal.companyId, "Finance", renewal.itemName, "Renewal due ${renewal.renewalDate}", "renewal", renewal.id, "UPSERT")
    }

    suspend fun saveServer(server: ServerEntity) {
        dao.upsertServer(server)
        logAndQueue(server.companyId, "Infrastructure", server.displayName, "Server (${server.environment}) updated", "server", server.id, "UPSERT")
    }

    suspend fun deleteServer(companyId: String, serverId: String, name: String) {
        dao.deleteServer(serverId)
        logAndQueue(companyId, "Infrastructure", name, "Removed server from inventory", "server", serverId, "DELETE")
    }

    suspend fun saveMonitor(monitor: MonitorEntity) {
        dao.upsertMonitor(monitor)
        logAndQueue(monitor.companyId, "Monitor", monitor.displayName, "Monitor ${monitor.lastStatus}", "monitor", monitor.id, "UPSERT")
    }

    suspend fun deleteMonitor(companyId: String, monitorId: String, name: String) {
        dao.deleteMonitor(monitorId)
        logAndQueue(companyId, "Monitor", name, "Removed website monitor", "monitor", monitorId, "DELETE")
    }

    suspend fun saveIncident(incident: IncidentEntity) {
        dao.upsertIncident(incident)
        logAndQueue(incident.companyId, "Monitor", incident.title, "Incident ${incident.status}", "incident", incident.id, "UPSERT")
    }

    suspend fun saveCodeFile(file: CodeFileEntity) {
        dao.upsertCodeFile(file.copy(updatedAt = System.currentTimeMillis()))
        logAndQueue(file.companyId, "Code Studio", file.fileName, "Saved ${file.language} file", "code_file", file.id, "UPSERT")
    }

    suspend fun deleteCodeFile(companyId: String, fileId: String, name: String) {
        dao.deleteCodeFile(fileId)
        logAndQueue(companyId, "Code Studio", name, "Deleted code file", "code_file", fileId, "DELETE")
    }

    suspend fun saveKnowledgeArticle(article: KnowledgeArticleEntity) {
        dao.upsertKnowledgeArticle(article.copy(updatedAt = System.currentTimeMillis()))
        logAndQueue(article.companyId, "Knowledge", article.title, "Saved ${article.articleType}", "knowledge", article.id, "UPSERT")
    }

    suspend fun saveCampaign(campaign: MarketingCampaignEntity) {
        dao.upsertCampaign(campaign)
        logAndQueue(campaign.companyId, "Marketing", campaign.name, "Campaign ${campaign.status}", "campaign", campaign.id, "UPSERT")
    }

    suspend fun saveContentPost(post: ContentPostEntity) {
        dao.upsertContentPost(post)
        logAndQueue(post.companyId, "Marketing", post.title, "${post.platform} post (${post.status})", "content_post", post.id, "UPSERT")
    }

    suspend fun saveSupportTicket(ticket: SupportTicketEntity) {
        dao.upsertSupportTicket(ticket)
        logAndQueue(ticket.companyId, "Support", ticket.ticketNumber, "Ticket ${ticket.status}: ${ticket.subject}", "support_ticket", ticket.id, "UPSERT")
    }

    suspend fun markSyncQueueCompleted(companyId: String) {
        dao.markAllSynced(companyId)
    }

    suspend fun saveClientContact(contact: ClientContactEntity) {
        dao.upsertClientContact(contact)
        logAndQueue(contact.companyId, "CRM", contact.name, "Saved client contact (${contact.designation.ifBlank { "Contact" }})", "client_contact", contact.id, "UPSERT")
    }

    suspend fun saveContract(contract: ContractEntity) {
        dao.upsertContract(contract)
        logAndQueue(contract.companyId, "CRM", contract.contractNumber, "${contract.contractType} (${contract.status})", "contract", contract.id, "UPSERT")
    }

    suspend fun convertQuotationToProject(quotation: QuotationEntity, clientName: String): ProjectEntity {
        val project = ProjectEntity(
            companyId = quotation.companyId,
            clientId = quotation.clientId,
            name = quotation.title,
            projectType = "Custom Software",
            status = "Approved",
            startDate = todayDdMmYyyy(),
            contractValuePaise = quotation.subtotalPaise - quotation.discountPaise,
            description = "Created from approved quotation ${quotation.quoteNumber} ($clientName). ${quotation.scopeSummary}"
        )
        dao.upsertProject(project)
        dao.upsertQuotation(quotation.copy(status = "Accepted"))
        logAndQueue(quotation.companyId, "Projects", project.name, "Project onboarded from ${quotation.quoteNumber}", "project", project.id, "CREATE")
        return project
    }

    suspend fun saveChangeRequest(cr: ChangeRequestEntity) {
        dao.upsertChangeRequest(cr)
        logAndQueue(cr.companyId, "Projects", cr.crNumber, "Change Request ${cr.status}: ${cr.title}", "change_request", cr.id, "UPSERT")
    }

    suspend fun saveTimesheet(entry: TimesheetEntity) {
        dao.upsertTimesheet(entry)
        logAndQueue(entry.companyId, "Projects", entry.workCategory, "Logged ${entry.durationMinutes}m (${if (entry.isBillable) "Billable" else "Non-billable"})", "timesheet", entry.id, "CREATE")
    }

    suspend fun saveVendor(vendor: VendorEntity) {
        dao.upsertVendor(vendor)
        logAndQueue(vendor.companyId, "Finance", vendor.name, "Vendor updated (${vendor.serviceProvided})", "vendor", vendor.id, "UPSERT")
    }

    suspend fun saveDeployment(deployment: DeploymentEntity) {
        dao.upsertDeployment(deployment)
        logAndQueue(deployment.companyId, "Infrastructure", "${deployment.versionTag} (${deployment.environment})", "Deployment ${deployment.status}", "deployment", deployment.id, "CREATE")
    }

    suspend fun saveAutomation(workflow: AutomationWorkflowEntity) {
        dao.upsertAutomation(workflow)
        logAndQueue(workflow.companyId, "Automation", workflow.name, workflow.lastRunSummary, "automation", workflow.id, "UPDATE")
    }

    suspend fun saveCommunicationLog(log: CommunicationLogEntity) {
        dao.upsertCommunicationLog(log)
        logAndQueue(log.companyId, "CRM", log.subject, "${log.channel} logged (${log.loggedDate})", "communication_log", log.id, "CREATE")
    }

    suspend fun saveSprint(sprint: SprintEntity) {
        dao.upsertSprint(sprint)
        logAndQueue(sprint.companyId, "Projects", sprint.name, "Sprint ${sprint.status} (${sprint.storyPointsCompleted}/${sprint.storyPointsPlanned} pts)", "sprint", sprint.id, "UPSERT")
    }

    suspend fun saveTestCase(testCase: TestCaseEntity) {
        dao.upsertTestCase(testCase.copy(updatedAt = System.currentTimeMillis()))
        logAndQueue(testCase.companyId, "Projects", testCase.title, "QA ${testCase.status} (${testCase.moduleName})", "test_case", testCase.id, "UPSERT")
    }

    suspend fun saveServerBackup(backup: ServerBackupEntity) {
        dao.upsertServerBackup(backup)
        val restoreNote = if (backup.restoreTested) " • Restore Tested" else ""
        logAndQueue(backup.companyId, "Infrastructure", backup.backupType, "${backup.verificationStatus}$restoreNote", "server_backup", backup.id, "UPSERT")
    }

    suspend fun saveMaintenanceWindow(window: MaintenanceWindowEntity) {
        dao.upsertMaintenanceWindow(window)
        logAndQueue(window.companyId, "Monitor", window.title, "Maintenance ${window.status} (${window.startWindow})", "maintenance_window", window.id, "UPSERT")
    }

    suspend fun savePortfolioItem(item: PortfolioCaseStudyEntity) {
        dao.upsertPortfolioItem(item)
        val approval = if (item.clientApprovedForPublic) "Approved for Public" else "Internal Draft"
        logAndQueue(item.companyId, "Marketing", item.projectName, "Portfolio ($approval)", "portfolio", item.id, "UPSERT")
    }

    suspend fun recordVendorPayment(vendor: VendorEntity, amountPaise: Long): VendorEntity {
        val safeAmount = amountPaise.coerceAtLeast(0L)
        val updatedPaid = if (vendor.totalBilledPaise > 0L) {
            (vendor.totalPaidPaise + safeAmount).coerceAtMost(vendor.totalBilledPaise)
        } else {
            vendor.totalPaidPaise + safeAmount
        }
        val updated = vendor.copy(totalPaidPaise = updatedPaid)
        dao.upsertVendor(updated)
        logAndQueue(vendor.companyId, "Finance", vendor.name, "Recorded vendor payout (${formatInrFromPaise(safeAmount)})", "vendor", vendor.id, "UPDATE")
        return updated
    }

    suspend fun markRenewalCompleted(renewal: RenewalEntity): RenewalEntity {
        val updated = renewal.copy(status = "Renewed")
        dao.upsertRenewal(updated)
        logAndQueue(renewal.companyId, "Finance", renewal.itemName, "Marked renewed (${renewal.renewalDate})", "renewal", renewal.id, "UPDATE")
        return updated
    }

    /**
     * Renews a subscription/domain/hosting plan, optionally logs the payment into the authoritative
     * expenses ledger, and rolls the due date forward by one billing cycle for recurring items.
     */
    suspend fun renewAndRollForward(
        renewal: RenewalEntity,
        paymentDate: String = todayDdMmYyyy(),
        logExpense: Boolean = true
    ): RenewalEntity {
        val nextDate = BusinessCalculations.advanceRenewalDate(renewal.renewalDate, renewal.billingCycle)
        val isRecurring = nextDate != renewal.renewalDate
        val updated = renewal.copy(
            renewalDate = nextDate,
            status = if (isRecurring) "Upcoming" else "Renewed"
        )
        dao.upsertRenewal(updated)
        if (logExpense && renewal.amountPaise > 0L) {
            val expense = ExpenseEntity(
                companyId = renewal.companyId,
                projectId = renewal.projectId,
                clientId = renewal.clientId,
                category = renewal.category.ifBlank { "Hosting & Domains" },
                vendor = renewal.provider.ifBlank { renewal.itemName },
                amountPaise = renewal.amountPaise,
                taxPaise = 0L,
                expenseDate = paymentDate,
                isRecurring = isRecurring,
                billingCycle = renewal.billingCycle,
                paymentMethod = "Bank Transfer",
                notes = "Renewal paid: ${renewal.itemName}" + if (isRecurring) " (next due $nextDate)" else ""
            )
            dao.upsertExpense(expense)
            logAndQueue(
                companyId = renewal.companyId,
                module = "Finance",
                entityTitle = renewal.itemName,
                actionSummary = "Renewed & logged expense ${formatInrFromPaise(renewal.amountPaise)}; next due $nextDate",
                entityType = "renewal",
                entityId = renewal.id,
                operation = "UPDATE"
            )
        } else {
            logAndQueue(
                companyId = renewal.companyId,
                module = "Finance",
                entityTitle = renewal.itemName,
                actionSummary = "Renewed (${renewal.billingCycle}); next due $nextDate",
                entityType = "renewal",
                entityId = renewal.id,
                operation = "UPDATE"
            )
        }
        return updated
    }

    suspend fun billMilestoneToInvoice(milestone: MilestoneEntity, invoice: InvoiceEntity): MilestoneEntity {
        dao.upsertInvoice(invoice)
        val updated = milestone.copy(isCompleted = true, billedInvoiceId = invoice.id)
        dao.upsertMilestone(updated)
        logAndQueue(
            companyId = invoice.companyId,
            module = "Finance",
            entityTitle = invoice.invoiceNumber,
            actionSummary = "Issued milestone invoice for '${milestone.title}'",
            entityType = "invoice",
            entityId = invoice.id,
            operation = "CREATE"
        )
        return updated
    }

    /**
     * Voids/cancels an unpaid invoice. Protects accounting integrity by refusing to cancel
     * any invoice that already has recorded payments.
     */
    suspend fun cancelInvoice(invoice: InvoiceEntity, reason: String = ""): Boolean {
        if (invoice.paidPaise > 0L || invoice.status.equals("Cancelled", ignoreCase = true)) {
            return false
        }
        val voidNote = buildString {
            if (invoice.notes.isNotBlank()) append("${invoice.notes} | ")
            append("Voided")
            if (reason.isNotBlank()) append(": ${reason.trim()}")
        }
        val updated = invoice.copy(status = "Cancelled", notes = voidNote)
        dao.upsertInvoice(updated)
        logAndQueue(
            companyId = invoice.companyId,
            module = "Finance",
            entityTitle = invoice.invoiceNumber,
            actionSummary = "Cancelled unpaid invoice${if (reason.isNotBlank()) " (${reason.trim()})" else ""}",
            entityType = "invoice",
            entityId = invoice.id,
            operation = "UPDATE"
        )
        return true
    }

    suspend fun importWorkspaceBackup(backup: ParsedWorkspaceBackup, companyId: String): Int {
        backup.clients.forEach { dao.upsertClient(it.copy(companyId = companyId)) }
        backup.projects.forEach { dao.upsertProject(it.copy(companyId = companyId)) }
        backup.invoices.forEach { dao.upsertInvoice(it.copy(companyId = companyId)) }
        backup.expenses.forEach { dao.upsertExpense(it.copy(companyId = companyId)) }
        backup.vendors.forEach { dao.upsertVendor(it.copy(companyId = companyId)) }
        backup.renewals.forEach { dao.upsertRenewal(it.copy(companyId = companyId)) }
        backup.knowledgeArticles.forEach { dao.upsertKnowledgeArticle(it.copy(companyId = companyId)) }
        val total = backup.totalRecords
        logAndQueue(
            companyId = companyId,
            module = "Backup",
            entityTitle = backup.sourceCompanyName,
            actionSummary = "Imported $total records (${backup.clients.size} clients, ${backup.projects.size} projects, ${backup.invoices.size} invoices, ${backup.expenses.size} expenses, ${backup.vendors.size} vendors, ${backup.renewals.size} renewals, ${backup.knowledgeArticles.size} docs)",
            entityType = "backup_import",
            entityId = companyId,
            operation = "IMPORT"
        )
        return total
    }

    // ========================================================================
    // INVOICE STUDIO REPOSITORY OPERATIONS
    // ========================================================================

    suspend fun saveStudioInvoice(
        invoice: InvoiceEntity,
        lineItems: List<InvoiceLineItemEntity>,
        charges: List<InvoiceAdditionalChargeEntity>,
        meta: InvoiceStudioMetaEntity,
        isUpdate: Boolean = false
    ) {
        dao.upsertInvoice(invoice)
        dao.deleteLineItemsForInvoice(invoice.id)
        if (lineItems.isNotEmpty()) {
            dao.upsertInvoiceLineItems(lineItems.mapIndexed { idx, it -> it.copy(invoiceId = invoice.id, companyId = invoice.companyId, sortOrder = idx) })
        }
        dao.deleteAdditionalChargesForInvoice(invoice.id)
        if (charges.isNotEmpty()) {
            dao.upsertInvoiceAdditionalCharges(charges.map { it.copy(invoiceId = invoice.id, companyId = invoice.companyId) })
        }
        dao.upsertInvoiceStudioMeta(meta.copy(invoiceId = invoice.id, companyId = invoice.companyId, updatedAt = System.currentTimeMillis()))
        logAndQueue(
            companyId = invoice.companyId,
            module = "Invoice Studio",
            entityTitle = invoice.invoiceNumber,
            actionSummary = "${if (isUpdate) "Updated" else "Created"} ${invoice.status} invoice (${lineItems.size} items, tpl=${meta.templateId})",
            entityType = "invoice",
            entityId = invoice.id,
            operation = if (isUpdate) "UPDATE" else "CREATE"
        )
    }

    suspend fun issueDraftInvoice(invoice: InvoiceEntity, officialInvoiceNumber: String): InvoiceEntity {
        val updated = invoice.copy(
            invoiceNumber = if (invoice.invoiceNumber.startsWith("DRAFT-")) officialInvoiceNumber else invoice.invoiceNumber,
            status = "Issued"
        )
        dao.upsertInvoice(updated)
        val existingMeta = dao.getInvoiceStudioMeta(invoice.id)
        if (existingMeta != null) {
            dao.upsertInvoiceStudioMeta(existingMeta.copy(watermark = "NONE", updatedAt = System.currentTimeMillis()))
        }
        logAndQueue(
            companyId = updated.companyId,
            module = "Invoice Studio",
            entityTitle = updated.invoiceNumber,
            actionSummary = "Finalized & issued draft invoice",
            entityType = "invoice",
            entityId = updated.id,
            operation = "UPDATE"
        )
        return updated
    }

    suspend fun duplicateStudioInvoice(source: InvoiceEntity, newDraftNumber: String): InvoiceEntity {
        val newId = newUuid()
        val copyInvoice = source.copy(
            id = newId,
            invoiceNumber = newDraftNumber,
            paidPaise = 0L,
            status = "Draft",
            issueDate = todayDdMmYyyy(),
            createdAt = System.currentTimeMillis()
        )
        val srcItems = dao.getLineItemsForInvoice(source.id).map { it.copy(id = newUuid(), invoiceId = newId) }
        val srcCharges = dao.getAdditionalChargesForInvoice(source.id).map { it.copy(id = newUuid(), invoiceId = newId) }
        val srcMeta = (dao.getInvoiceStudioMeta(source.id) ?: InvoiceStudioMetaEntity(invoiceId = newId, companyId = source.companyId))
            .copy(invoiceId = newId, watermark = "DRAFT", revisionCount = 1, updatedAt = System.currentTimeMillis())

        saveStudioInvoice(copyInvoice, srcItems, srcCharges, srcMeta, isUpdate = false)
        return copyInvoice
    }

    suspend fun deleteDraftInvoice(invoice: InvoiceEntity): Boolean {
        if (!invoice.status.equals("Draft", ignoreCase = true) || invoice.paidPaise > 0L) return false
        val deleted = dao.deleteDraftInvoice(invoice.id)
        if (deleted > 0) {
            dao.deleteLineItemsForInvoice(invoice.id)
            dao.deleteAdditionalChargesForInvoice(invoice.id)
            dao.deleteInvoiceStudioMeta(invoice.id)
            logAndQueue(
                companyId = invoice.companyId,
                module = "Invoice Studio",
                entityTitle = invoice.invoiceNumber,
                actionSummary = "Deleted draft invoice",
                entityType = "invoice",
                entityId = invoice.id,
                operation = "DELETE"
            )
            return true
        }
        return false
    }

    suspend fun saveBankAccount(account: CompanyBankAccountEntity) {
        if (account.isDefault) {
            dao.clearDefaultBankAccounts(account.companyId)
        }
        dao.upsertCompanyBankAccount(account)
        logAndQueue(account.companyId, "Invoice Studio", account.bankName, "Saved bank account", "company_bank_account", account.id, "CREATE")
    }

    suspend fun setDefaultBankAccount(companyId: String, accountId: String) {
        dao.clearDefaultBankAccounts(companyId)
        dao.markDefaultBankAccount(accountId, companyId)
    }

    suspend fun deleteBankAccount(account: CompanyBankAccountEntity) {
        dao.deleteCompanyBankAccount(account.id)
        logAndQueue(account.companyId, "Invoice Studio", account.bankName, "Removed bank account", "company_bank_account", account.id, "DELETE")
    }

    suspend fun saveCreditDebitNote(note: CreditDebitNoteEntity) {
        dao.upsertCreditDebitNote(note)
        logAndQueue(
            companyId = note.companyId,
            module = "Invoice Studio",
            entityTitle = note.noteNumber,
            actionSummary = "Issued ${note.noteType} (${formatInrFromPaise(note.totalPaise)})",
            entityType = "credit_debit_note",
            entityId = note.id,
            operation = "CREATE"
        )
    }

    suspend fun saveRecurringInvoice(schedule: RecurringInvoiceEntity, isUpdate: Boolean = false) {
        dao.upsertRecurringInvoice(schedule)
        logAndQueue(
            companyId = schedule.companyId,
            module = "Invoice Studio",
            entityTitle = schedule.title,
            actionSummary = "${if (isUpdate) "Updated" else "Created"} ${schedule.frequency} recurring schedule",
            entityType = "recurring_invoice",
            entityId = schedule.id,
            operation = if (isUpdate) "UPDATE" else "CREATE"
        )
    }

    suspend fun deleteRecurringInvoice(schedule: RecurringInvoiceEntity) {
        dao.deleteRecurringInvoice(schedule.id)
        logAndQueue(schedule.companyId, "Invoice Studio", schedule.title, "Deleted recurring schedule", "recurring_invoice", schedule.id, "DELETE")
    }

    suspend fun archiveCompany(company: CompanyEntity) {
        dao.archiveCompany(company.id)
        logAndQueue(company.id, "Settings", company.name, "Archived company profile", "company", company.id, "DELETE")
    }

    suspend fun deleteLead(lead: LeadEntity) {
        dao.deleteLead(lead.id)
        logAndQueue(lead.companyId, "CRM", lead.name, "Deleted lead", "lead", lead.id, "DELETE")
    }

    suspend fun deleteFollowUp(followUp: FollowUpEntity) {
        dao.deleteFollowUp(followUp.id)
        logAndQueue(followUp.companyId, "CRM", followUp.title, "Deleted follow-up", "followup", followUp.id, "DELETE")
    }

    suspend fun deleteService(service: ServiceCatalogEntity) {
        dao.deleteService(service.id)
        logAndQueue(service.companyId, "CRM", service.name, "Deleted service item", "service", service.id, "DELETE")
    }

    suspend fun deleteQuotation(quotation: QuotationEntity) {
        dao.deleteQuotation(quotation.id)
        logAndQueue(quotation.companyId, "CRM", quotation.quoteNumber, "Deleted quotation", "quotation", quotation.id, "DELETE")
    }

    suspend fun deleteClientContact(contact: ClientContactEntity) {
        dao.deleteClientContact(contact.id)
        logAndQueue(contact.companyId, "CRM", contact.name, "Deleted client contact", "client_contact", contact.id, "DELETE")
    }

    suspend fun deleteContract(contract: ContractEntity) {
        dao.deleteContract(contract.id)
        logAndQueue(contract.companyId, "CRM", contract.contractNumber, "Deleted contract", "contract", contract.id, "DELETE")
    }

    suspend fun deleteCommunicationLog(log: CommunicationLogEntity) {
        dao.deleteCommunicationLog(log.id)
        logAndQueue(log.companyId, "CRM", log.summary, "Deleted communication log", "communication_log", log.id, "DELETE")
    }

    suspend fun deleteProject(project: ProjectEntity) {
        dao.deleteProject(project.id)
        logAndQueue(project.companyId, "Projects", project.name, "Deleted project", "project", project.id, "DELETE")
    }

    suspend fun deleteTask(task: TaskEntity) {
        dao.deleteTask(task.id)
        logAndQueue(task.companyId, "Projects", task.title, "Deleted task", "task", task.id, "DELETE")
    }

    suspend fun deleteBug(bug: BugEntity) {
        dao.deleteBug(bug.id)
        logAndQueue(bug.companyId, "Projects", bug.title, "Deleted bug", "bug", bug.id, "DELETE")
    }

    suspend fun deleteMilestone(milestone: MilestoneEntity) {
        dao.deleteMilestone(milestone.id)
        logAndQueue(milestone.companyId, "Projects", milestone.title, "Deleted milestone", "milestone", milestone.id, "DELETE")
    }

    suspend fun deleteChangeRequest(cr: ChangeRequestEntity) {
        dao.deleteChangeRequest(cr.id)
        logAndQueue(cr.companyId, "Projects", cr.crNumber, "Deleted change request", "change_request", cr.id, "DELETE")
    }

    suspend fun deleteTimesheet(entry: TimesheetEntity) {
        dao.deleteTimesheet(entry.id)
        logAndQueue(entry.companyId, "Projects", entry.workCategory, "Deleted timesheet entry", "timesheet", entry.id, "DELETE")
    }

    suspend fun deleteSprint(sprint: SprintEntity) {
        dao.deleteSprint(sprint.id)
        logAndQueue(sprint.companyId, "Projects", sprint.name, "Deleted sprint", "sprint", sprint.id, "DELETE")
    }

    suspend fun deleteTestCase(testCase: TestCaseEntity) {
        dao.deleteTestCase(testCase.id)
        logAndQueue(testCase.companyId, "Projects", testCase.title, "Deleted QA test case", "test_case", testCase.id, "DELETE")
    }

    suspend fun deleteInvoice(invoice: InvoiceEntity) {
        dao.deleteLineItemsForInvoice(invoice.id)
        dao.deleteAdditionalChargesForInvoice(invoice.id)
        dao.deleteInvoiceStudioMeta(invoice.id)
        dao.deleteInvoice(invoice.id)
        logAndQueue(invoice.companyId, "Finance", invoice.invoiceNumber, "Deleted invoice", "invoice", invoice.id, "DELETE")
    }

    suspend fun deletePayment(payment: PaymentEntity) {
        dao.deletePayment(payment.id)
        val linked = dao.getInvoiceById(payment.invoiceId)
        if (linked != null) {
            val newPaid = (linked.paidPaise - payment.amountPaise).coerceAtLeast(0L)
            val newStatus = when {
                linked.status.equals("Cancelled", ignoreCase = true) -> "Cancelled"
                newPaid >= linked.totalPaise && linked.totalPaise > 0L -> "Paid"
                newPaid > 0L -> "Partial"
                else -> "Issued"
            }
            dao.upsertInvoice(linked.copy(paidPaise = newPaid, status = newStatus))
        }
        logAndQueue(payment.companyId, "Finance", formatInrFromPaise(payment.amountPaise), "Deleted payment entry", "payment", payment.id, "DELETE")
    }

    suspend fun deleteExpense(expense: ExpenseEntity) {
        dao.deleteExpense(expense.id)
        logAndQueue(expense.companyId, "Finance", expense.vendor, "Deleted expense", "expense", expense.id, "DELETE")
    }

    suspend fun deleteVendor(vendor: VendorEntity) {
        dao.deleteVendor(vendor.id)
        logAndQueue(vendor.companyId, "Finance", vendor.name, "Deleted vendor", "vendor", vendor.id, "DELETE")
    }

    suspend fun deleteRenewal(renewal: RenewalEntity) {
        dao.deleteRenewal(renewal.id)
        logAndQueue(renewal.companyId, "Finance", renewal.itemName, "Deleted renewal", "renewal", renewal.id, "DELETE")
    }

    suspend fun deleteCreditDebitNote(note: CreditDebitNoteEntity) {
        dao.deleteCreditDebitNote(note.id)
        logAndQueue(note.companyId, "Invoice Studio", note.noteNumber, "Deleted ${note.noteType}", "credit_debit_note", note.id, "DELETE")
    }

    suspend fun deleteServerBackup(backup: ServerBackupEntity) {
        dao.deleteServerBackup(backup.id)
        logAndQueue(backup.companyId, "Infrastructure", backup.backupType, "Deleted server backup record", "server_backup", backup.id, "DELETE")
    }

    suspend fun deleteIncident(incident: IncidentEntity) {
        dao.deleteIncident(incident.id)
        logAndQueue(incident.companyId, "Infrastructure", incident.title, "Deleted incident", "incident", incident.id, "DELETE")
    }

    suspend fun deleteMaintenanceWindow(window: MaintenanceWindowEntity) {
        dao.deleteMaintenanceWindow(window.id)
        logAndQueue(window.companyId, "Infrastructure", window.title, "Deleted maintenance window", "maintenance_window", window.id, "DELETE")
    }

    suspend fun deleteDeployment(deployment: DeploymentEntity) {
        dao.deleteDeployment(deployment.id)
        logAndQueue(deployment.companyId, "Infrastructure", deployment.versionTag, "Deleted deployment log", "deployment", deployment.id, "DELETE")
    }

    suspend fun deleteKnowledgeArticle(article: KnowledgeArticleEntity) {
        dao.deleteKnowledgeArticle(article.id)
        logAndQueue(article.companyId, "Knowledge Base", article.title, "Deleted knowledge article", "knowledge_article", article.id, "DELETE")
    }

    suspend fun deleteCampaign(campaign: MarketingCampaignEntity) {
        dao.deleteCampaign(campaign.id)
        logAndQueue(campaign.companyId, "Marketing", campaign.name, "Deleted marketing campaign", "campaign", campaign.id, "DELETE")
    }

    suspend fun deleteContentPost(post: ContentPostEntity) {
        dao.deleteContentPost(post.id)
        logAndQueue(post.companyId, "Marketing", post.title, "Deleted content post", "content_post", post.id, "DELETE")
    }

    suspend fun deletePortfolioItem(item: PortfolioCaseStudyEntity) {
        dao.deletePortfolioItem(item.id)
        logAndQueue(item.companyId, "Marketing", item.projectName, "Deleted portfolio case study", "portfolio_case_study", item.id, "DELETE")
    }

    suspend fun deleteAutomation(workflow: AutomationWorkflowEntity) {
        dao.deleteAutomation(workflow.id)
        logAndQueue(workflow.companyId, "Automation", workflow.name, "Deleted automation rule", "automation", workflow.id, "DELETE")
    }

    suspend fun deleteSupportTicket(ticket: SupportTicketEntity) {
        dao.deleteSupportTicket(ticket.id)
        logAndQueue(ticket.companyId, "Support Desk", ticket.ticketNumber, "Deleted support ticket", "support_ticket", ticket.id, "DELETE")
    }

    private suspend fun logAndQueue(
        companyId: String,
        module: String,
        entityTitle: String,
        actionSummary: String,
        entityType: String,
        entityId: String,
        operation: String
    ) {
        dao.insertActivityLog(
            ActivityLogEntity(
                companyId = companyId,
                module = module,
                entityTitle = entityTitle,
                actionSummary = actionSummary
            )
        )
        dao.enqueueSync(
            SyncQueueEntity(
                companyId = companyId,
                entityType = entityType,
                entityId = entityId,
                operation = operation,
                payloadSummary = "$module: $entityTitle ($actionSummary)"
            )
        )
    }
}

fun todayDdMmYyyy(): String {
    return SimpleDateFormat("dd-MM-yyyy", Locale.US).format(Date())
}

fun formatInrFromPaise(paise: Long, currency: String = "INR", masked: Boolean = false): String {
    if (masked) return "••••••"
    val symbol = when (currency.uppercase(Locale.US)) {
        "INR" -> "₹"
        "USD" -> "$"
        "EUR" -> "€"
        "GBP" -> "£"
        else -> "$currency "
    }
    val negative = paise < 0
    val absPaise = kotlin.math.abs(paise)
    val rupees = absPaise / 100
    val fraction = absPaise % 100
    val formattedInt = if (currency.equals("INR", ignoreCase = true)) {
        formatIndianGrouping(rupees)
    } else {
        String.format(Locale.US, "%,d", rupees)
    }
    val prefix = if (negative) "-$symbol" else symbol
    return if (fraction == 0L) "$prefix$formattedInt" else "$prefix$formattedInt.${String.format(Locale.US, "%02d", fraction)}"
}

private fun formatIndianGrouping(value: Long): String {
    val str = value.toString()
    if (str.length <= 3) return str
    val lastThree = str.takeLast(3)
    val rest = str.dropLast(3)
    val grouped = StringBuilder()
    var count = 0
    for (i in rest.length - 1 downTo 0) {
        grouped.append(rest[i])
        count++
        if (count == 2 && i != 0) {
            grouped.append(',')
            count = 0
        }
    }
    return "${grouped.reverse()},$lastThree"
}
