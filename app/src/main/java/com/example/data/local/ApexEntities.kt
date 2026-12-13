package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

fun newUuid(): String = UUID.randomUUID().toString()

@Entity(tableName = "companies")
data class CompanyEntity(
    @PrimaryKey val id: String = newUuid(),
    val name: String,
    val brandName: String = name,
    val gstin: String = "",
    val pan: String = "",
    val email: String = "",
    val phone: String = "",
    val city: String = "Pune",
    val state: String = "Maharashtra",
    val country: String = "India",
    val currency: String = "INR",
    val financialYear: String = "2026-27",
    val invoicePrefix: String = "APS/2026-27/",
    val quotationPrefix: String = "QTN/2026-27/",
    val upiId: String = "",
    val defaultPaymentTermsDays: Int = 15,
    val isArchived: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "clients",
    indices = [Index("companyId")]
)
data class ClientEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val companyName: String,
    val contactPerson: String,
    val clientType: String = "Small Business",
    val email: String = "",
    val mobile: String = "",
    val whatsapp: String = "",
    val website: String = "",
    val billingAddress: String = "",
    val gstin: String = "",
    val industry: String = "Technology",
    val leadSource: String = "Manual",
    val status: String = "Active",
    val preferredChannel: String = "WhatsApp",
    val tags: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "leads",
    indices = [Index("companyId")]
)
data class LeadEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val name: String,
    val companyName: String = "",
    val contactInfo: String = "",
    val requirement: String = "",
    val interestedService: String = "Native Android Application",
    val estimatedBudgetPaise: Long = 0L,
    val probabilityPercent: Int = 40,
    val stage: String = "New Lead",
    val source: String = "Referral",
    val priority: String = "Medium",
    val nextFollowUpDate: String = "",
    val notes: String = "",
    val convertedClientId: String? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "followups",
    indices = [Index("companyId"), Index("clientId")]
)
data class FollowUpEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val clientId: String? = null,
    val leadId: String? = null,
    val projectId: String? = null,
    val title: String,
    val dueDate: String,
    val channel: String = "Phone",
    val status: String = "Pending",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "service_catalog",
    indices = [Index("companyId")]
)
data class ServiceCatalogEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val name: String,
    val category: String,
    val pricingModel: String = "Fixed Price",
    val defaultRatePaise: Long = 0L,
    val estimatedDuration: String = "4 Weeks",
    val sacCode: String = "998314",
    val gstRatePercent: Int = 18,
    val description: String = "",
    val deliverables: String = ""
)

@Entity(
    tableName = "quotations",
    indices = [Index("companyId"), Index("clientId")]
)
data class QuotationEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val clientId: String,
    val quoteNumber: String,
    val title: String,
    val subtotalPaise: Long,
    val discountPaise: Long = 0L,
    val gstRatePercent: Int = 18,
    val gstAmountPaise: Long,
    val totalPaise: Long,
    val status: String = "Draft",
    val validUntil: String = "",
    val version: Int = 1,
    val scopeSummary: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "projects",
    indices = [Index("companyId"), Index("clientId")]
)
data class ProjectEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val clientId: String,
    val name: String,
    val projectType: String = "Mobile Application",
    val techStack: String = "Kotlin, Jetpack Compose, PHP, MySQL",
    val status: String = "Development",
    val priority: String = "High",
    val startDate: String = "",
    val targetDate: String = "",
    val contractValuePaise: Long = 0L,
    val estimatedCostPaise: Long = 0L,
    val billingModel: String = "Milestone-based",
    val repositoryUrl: String = "",
    val description: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "tasks",
    indices = [Index("companyId"), Index("projectId")]
)
data class TaskEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val projectId: String,
    val title: String,
    val taskType: String = "Feature",
    val kanbanColumn: String = "To Do",
    val priority: String = "Medium",
    val assignee: String = "Owner",
    val estimatedHours: Double = 4.0,
    val actualHours: Double = 0.0,
    val dueDate: String = "",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "bugs",
    indices = [Index("companyId"), Index("projectId")]
)
data class BugEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val projectId: String,
    val title: String,
    val moduleName: String = "Core",
    val severity: String = "Medium",
    val status: String = "New",
    val environment: String = "Production",
    val stepsToReproduce: String = "",
    val assignee: String = "Owner",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "milestones",
    indices = [Index("companyId"), Index("projectId")]
)
data class MilestoneEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val projectId: String,
    val title: String,
    val targetDate: String = "",
    val amountPaise: Long = 0L,
    val clientApproved: Boolean = false,
    val isCompleted: Boolean = false,
    val billedInvoiceId: String? = null
)

@Entity(
    tableName = "invoices",
    indices = [Index("companyId"), Index("clientId")]
)
data class InvoiceEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val clientId: String,
    val projectId: String? = null,
    val invoiceNumber: String,
    val invoiceType: String = "GST Invoice",
    val subtotalPaise: Long,
    val gstType: String = "CGST+SGST",
    val gstRatePercent: Int = 18,
    val cgstPaise: Long = 0L,
    val sgstPaise: Long = 0L,
    val igstPaise: Long = 0L,
    val totalPaise: Long,
    val paidPaise: Long = 0L,
    val status: String = "Issued",
    val issueDate: String,
    val dueDate: String,
    val sacCode: String = "998314",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "payments",
    indices = [Index("companyId"), Index("invoiceId")]
)
data class PaymentEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val clientId: String,
    val invoiceId: String,
    val amountPaise: Long,
    val method: String = "UPI",
    val referenceNumber: String = "",
    val paymentDate: String,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "expenses",
    indices = [Index("companyId"), Index("projectId")]
)
data class ExpenseEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val projectId: String? = null,
    val clientId: String? = null,
    val category: String = "VPS Hosting",
    val vendor: String = "",
    val amountPaise: Long,
    val taxPaise: Long = 0L,
    val expenseDate: String,
    val isRecurring: Boolean = false,
    val billingCycle: String = "One-time",
    val paymentMethod: String = "UPI",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "renewals",
    indices = [Index("companyId")]
)
data class RenewalEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val clientId: String? = null,
    val projectId: String? = null,
    val itemName: String,
    val category: String = "Domain",
    val provider: String = "",
    val amountPaise: Long = 0L,
    val renewalDate: String,
    val billingCycle: String = "Yearly",
    val autoRenew: Boolean = true,
    val status: String = "Upcoming"
)

@Entity(
    tableName = "servers",
    indices = [Index("companyId")]
)
data class ServerEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val clientId: String? = null,
    val projectId: String? = null,
    val displayName: String,
    val hostname: String,
    val ipAddress: String = "",
    val sshPort: Int = 22,
    val provider: String = "Ubuntu VPS",
    val osName: String = "Ubuntu 24.04 LTS",
    val environment: String = "Production",
    val status: String = "Not Verified",
    val notes: String = "",
    val lastCheckedAt: Long? = null
)

@Entity(
    tableName = "monitors",
    indices = [Index("companyId")]
)
data class MonitorEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val clientId: String? = null,
    val projectId: String? = null,
    val displayName: String,
    val url: String,
    val monitorType: String = "HTTPS Website",
    val intervalMinutes: Int = 5,
    val expectedStatusCode: Int = 200,
    val lastStatus: String = "Not Checked",
    val lastHttpCode: Int? = null,
    val lastResponseTimeMs: Long? = null,
    val lastCheckedAt: Long? = null,
    val sslDaysRemaining: Int? = null,
    val sslIssuer: String? = null,
    val lastError: String? = null,
    val uptimeChecksTotal: Int = 0,
    val uptimeChecksPassed: Int = 0
)

@Entity(
    tableName = "incidents",
    indices = [Index("companyId"), Index("monitorId")]
)
data class IncidentEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val monitorId: String? = null,
    val clientId: String? = null,
    val projectId: String? = null,
    val title: String,
    val severity: String = "High",
    val status: String = "Open",
    val symptoms: String = "",
    val rootCause: String = "",
    val resolutionNotes: String = "",
    val detectedAt: Long = System.currentTimeMillis(),
    val resolvedAt: Long? = null
)

@Entity(
    tableName = "code_files",
    indices = [Index("companyId")]
)
data class CodeFileEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val projectId: String? = null,
    val fileName: String,
    val folderPath: String = "src/",
    val language: String = "Kotlin",
    val content: String = "",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "knowledge_articles",
    indices = [Index("companyId")]
)
data class KnowledgeArticleEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val projectId: String? = null,
    val clientId: String? = null,
    val title: String,
    val category: String = "Android",
    val articleType: String = "Guide",
    val content: String,
    val tags: String = "",
    val errorSignature: String = "",
    val visibility: String = "Company",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "marketing_campaigns",
    indices = [Index("companyId")]
)
data class MarketingCampaignEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val name: String,
    val channel: String = "LinkedIn",
    val objective: String = "Lead Generation",
    val targetAudience: String = "Startups & SMEs",
    val budgetPaise: Long = 0L,
    val actualSpendPaise: Long = 0L,
    val leadsGenerated: Int = 0,
    val status: String = "Planned",
    val startDate: String = "",
    val endDate: String = ""
)

@Entity(
    tableName = "content_posts",
    indices = [Index("companyId")]
)
data class ContentPostEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val campaignId: String? = null,
    val title: String,
    val platform: String = "LinkedIn",
    val contentType: String = "Carousel",
    val scheduledDate: String = "",
    val status: String = "Draft",
    val caption: String = "",
    val hashtags: String = ""
)

@Entity(
    tableName = "support_tickets",
    indices = [Index("companyId"), Index("clientId")]
)
data class SupportTicketEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val clientId: String,
    val projectId: String? = null,
    val ticketNumber: String,
    val subject: String,
    val description: String = "",
    val category: String = "Technical Support",
    val priority: String = "Medium",
    val status: String = "New",
    val slaHours: Int = 24,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "activity_logs",
    indices = [Index("companyId")]
)
data class ActivityLogEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val module: String,
    val entityTitle: String,
    val actionSummary: String,
    val timestamp: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "sync_queue",
    indices = [Index("companyId")]
)
data class SyncQueueEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val entityType: String,
    val entityId: String,
    val operation: String,
    val payloadSummary: String,
    val status: String = "Pending",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "client_contacts",
    indices = [Index("companyId"), Index("clientId")]
)
data class ClientContactEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val clientId: String,
    val name: String,
    val designation: String = "",
    val department: String = "",
    val email: String = "",
    val mobile: String = "",
    val whatsapp: String = "",
    val isPrimary: Boolean = false,
    val isBilling: Boolean = false,
    val isTechnical: Boolean = false,
    val isDecisionMaker: Boolean = false,
    val notes: String = ""
)

@Entity(
    tableName = "contracts",
    indices = [Index("companyId"), Index("clientId")]
)
data class ContractEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val clientId: String,
    val projectId: String? = null,
    val contractNumber: String,
    val contractType: String = "Annual Maintenance Contract",
    val startDate: String,
    val endDate: String,
    val contractValuePaise: Long = 0L,
    val billingFrequency: String = "Annual",
    val includedSupportHours: Int = 24,
    val renewalPolicy: String = "Manual Approval",
    val status: String = "Active",
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "change_requests",
    indices = [Index("companyId"), Index("projectId")]
)
data class ChangeRequestEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val projectId: String,
    val crNumber: String,
    val title: String,
    val reason: String = "",
    val impactAnalysis: String = "",
    val additionalHours: Double = 0.0,
    val additionalCostPaise: Long = 0L,
    val status: String = "Requested",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "timesheets",
    indices = [Index("companyId"), Index("projectId")]
)
data class TimesheetEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val projectId: String,
    val taskId: String? = null,
    val workCategory: String = "Development",
    val description: String = "",
    val durationMinutes: Int,
    val isBillable: Boolean = true,
    val workDate: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "vendors",
    indices = [Index("companyId")]
)
data class VendorEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val name: String,
    val serviceProvided: String = "Freelance Development",
    val contactInfo: String = "",
    val totalBilledPaise: Long = 0L,
    val totalPaidPaise: Long = 0L,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "deployments",
    indices = [Index("companyId"), Index("projectId")]
)
data class DeploymentEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val projectId: String,
    val serverId: String? = null,
    val environment: String = "Staging",
    val branch: String = "main",
    val versionTag: String,
    val backupVerified: Boolean = false,
    val rollbackVersion: String = "",
    val status: String = "Completed",
    val notes: String = "",
    val deployedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "automation_workflows",
    indices = [Index("companyId")]
)
data class AutomationWorkflowEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val name: String,
    val triggerEvent: String,
    val actionSummary: String,
    val requiresApproval: Boolean = true,
    val isEnabled: Boolean = false,
    val executionCount: Int = 0,
    val lastRunSummary: String = "Never run",
    val lastRunAt: Long? = null
)

// Phase 4 Entities: Client Communication Timeline, Sprints, QA Tests, Backups, Maintenance & Portfolio

@Entity(
    tableName = "communication_logs",
    indices = [Index("companyId"), Index("clientId")]
)
data class CommunicationLogEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val clientId: String,
    val projectId: String? = null,
    val channel: String = "Phone Call",
    val subject: String,
    val summary: String,
    val loggedBy: String = "Owner",
    val loggedDate: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "sprints",
    indices = [Index("companyId"), Index("projectId")]
)
data class SprintEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val projectId: String,
    val name: String,
    val goal: String = "",
    val startDate: String,
    val endDate: String,
    val storyPointsPlanned: Int = 0,
    val storyPointsCompleted: Int = 0,
    val status: String = "Planned",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "test_cases",
    indices = [Index("companyId"), Index("projectId")]
)
data class TestCaseEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val projectId: String,
    val moduleName: String = "Core",
    val title: String,
    val expectedResult: String = "",
    val status: String = "Untested",
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "server_backups",
    indices = [Index("companyId"), Index("serverId")]
)
data class ServerBackupEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val serverId: String,
    val backupType: String = "MySQL Dump",
    val destination: String = "Offsite S3 / VPS Snapshot",
    val sizeMb: Double = 0.0,
    val checksumSha256: String = "",
    val verificationStatus: String = "Unverified",
    val restoreTested: Boolean = false,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "maintenance_windows",
    indices = [Index("companyId"), Index("monitorId")]
)
data class MaintenanceWindowEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val monitorId: String,
    val title: String,
    val startWindow: String,
    val endWindow: String,
    val reason: String = "",
    val suppressAlerts: Boolean = true,
    val status: String = "Scheduled",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "portfolio_case_studies",
    indices = [Index("companyId")]
)
data class PortfolioCaseStudyEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val projectId: String? = null,
    val projectName: String,
    val clientIndustry: String = "Technology",
    val techStack: String = "",
    val summary: String = "",
    val outcomeMetrics: String = "",
    val clientApprovedForPublic: Boolean = false,
    val publishedStatus: String = "Draft",
    val createdAt: Long = System.currentTimeMillis()
)

// ============================================================================
// INVOICE STUDIO ENTITIES (Room v4)
// ============================================================================

@Entity(
    tableName = "invoice_line_items",
    indices = [Index("companyId"), Index("invoiceId")]
)
data class InvoiceLineItemEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val invoiceId: String,
    val sortOrder: Int = 0,
    val itemName: String,
    val description: String = "",
    val hsnSac: String = "998314",
    val quantity: Double = 1.0,
    val unit: String = "Nos",
    val unitPricePaise: Long = 0L,
    val discountMode: String = "PERCENT",
    val discountValue: Double = 0.0,
    val gstRatePercent: Int = 18,
    val cessPercent: Double = 0.0,
    val taxablePaise: Long = 0L,
    val cgstPaise: Long = 0L,
    val sgstPaise: Long = 0L,
    val igstPaise: Long = 0L,
    val cessPaise: Long = 0L,
    val lineTotalPaise: Long = 0L
)

@Entity(
    tableName = "invoice_additional_charges",
    indices = [Index("companyId"), Index("invoiceId")]
)
data class InvoiceAdditionalChargeEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val invoiceId: String,
    val label: String,
    val amountPaise: Long = 0L,
    val gstRatePercent: Int = 0,
    val taxPaise: Long = 0L,
    val totalPaise: Long = 0L
)

@Entity(
    tableName = "invoice_studio_meta",
    indices = [Index("companyId")]
)
data class InvoiceStudioMetaEntity(
    @PrimaryKey val invoiceId: String,
    val companyId: String,
    val templateId: String = "gst_professional",
    val accentColorHex: String = "#2563EB",
    val pageSize: String = "A4 Portrait",
    val pricingMode: String = "EXCLUSIVE",
    val placeOfSupply: String = "27 - Maharashtra",
    val poNumber: String = "",
    val referenceNumber: String = "",
    val deliveryNote: String = "",
    val salesperson: String = "",
    val reverseCharge: Boolean = false,
    val invoiceDiscountMode: String = "PERCENT",
    val invoiceDiscountValue: Double = 0.0,
    val autoRoundOff: Boolean = true,
    val roundOffPaise: Long = 0L,
    val termsAndConditions: String = "",
    val bankAccountId: String? = null,
    val watermark: String = "NONE",
    val revisionCount: Int = 1,
    val updatedAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "company_bank_accounts",
    indices = [Index("companyId")]
)
data class CompanyBankAccountEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val accountHolderName: String,
    val bankName: String,
    val branch: String = "",
    val accountNumber: String,
    val ifscCode: String = "",
    val swiftCode: String = "",
    val upiId: String = "",
    val isDefault: Boolean = false,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "credit_debit_notes",
    indices = [Index("companyId"), Index("invoiceId"), Index("clientId")]
)
data class CreditDebitNoteEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val invoiceId: String,
    val clientId: String,
    val noteType: String = "Credit Note", // Credit Note | Debit Note
    val noteNumber: String,
    val reason: String = "",
    val subtotalPaise: Long = 0L,
    val gstRatePercent: Int = 18,
    val taxPaise: Long = 0L,
    val totalPaise: Long = 0L,
    val refundReference: String = "",
    val status: String = "Issued", // Issued | Applied | Void
    val issueDate: String,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "recurring_invoices",
    indices = [Index("companyId"), Index("clientId")]
)
data class RecurringInvoiceEntity(
    @PrimaryKey val id: String = newUuid(),
    val companyId: String,
    val clientId: String,
    val title: String,
    val frequency: String = "Monthly", // Weekly | Monthly | Quarterly | Half-Yearly | Yearly
    val startDate: String,
    val endDate: String = "",
    val nextRunDate: String,
    val amountPaise: Long = 0L,
    val gstRatePercent: Int = 18,
    val gstType: String = "CGST+SGST",
    val templateId: String = "gst_professional",
    val autoIssue: Boolean = false,
    val status: String = "Active", // Active | Paused | Completed
    val generatedCount: Int = 0,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)



