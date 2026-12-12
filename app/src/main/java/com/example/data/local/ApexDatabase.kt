package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        CompanyEntity::class,
        ClientEntity::class,
        LeadEntity::class,
        FollowUpEntity::class,
        ServiceCatalogEntity::class,
        QuotationEntity::class,
        ProjectEntity::class,
        TaskEntity::class,
        BugEntity::class,
        MilestoneEntity::class,
        InvoiceEntity::class,
        PaymentEntity::class,
        ExpenseEntity::class,
        RenewalEntity::class,
        ServerEntity::class,
        MonitorEntity::class,
        IncidentEntity::class,
        CodeFileEntity::class,
        KnowledgeArticleEntity::class,
        MarketingCampaignEntity::class,
        ContentPostEntity::class,
        SupportTicketEntity::class,
        ActivityLogEntity::class,
        SyncQueueEntity::class,
        ClientContactEntity::class,
        ContractEntity::class,
        ChangeRequestEntity::class,
        TimesheetEntity::class,
        VendorEntity::class,
        DeploymentEntity::class,
        AutomationWorkflowEntity::class,
        CommunicationLogEntity::class,
        SprintEntity::class,
        TestCaseEntity::class,
        ServerBackupEntity::class,
        MaintenanceWindowEntity::class,
        PortfolioCaseStudyEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class ApexDatabase : RoomDatabase() {
    abstract fun apexDao(): ApexDao

    companion object {
        @Volatile
        private var INSTANCE: ApexDatabase? = null

        fun getInstance(context: Context): ApexDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ApexDatabase::class.java,
                    "apex_business_studio.db"
                ).fallbackToDestructiveMigration(false)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
