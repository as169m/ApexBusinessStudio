package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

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
        PortfolioCaseStudyEntity::class,
        InvoiceLineItemEntity::class,
        InvoiceAdditionalChargeEntity::class,
        InvoiceStudioMetaEntity::class,
        CompanyBankAccountEntity::class,
        CreditDebitNoteEntity::class,
        RecurringInvoiceEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class ApexDatabase : RoomDatabase() {
    abstract fun apexDao(): ApexDao

    companion object {
        @Volatile
        private var INSTANCE: ApexDatabase? = null

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `invoice_line_items` (
                        `id` TEXT NOT NULL, `companyId` TEXT NOT NULL, `invoiceId` TEXT NOT NULL,
                        `sortOrder` INTEGER NOT NULL, `itemName` TEXT NOT NULL, `description` TEXT NOT NULL,
                        `hsnSac` TEXT NOT NULL, `quantity` REAL NOT NULL, `unit` TEXT NOT NULL,
                        `unitPricePaise` INTEGER NOT NULL, `discountMode` TEXT NOT NULL, `discountValue` REAL NOT NULL,
                        `gstRatePercent` INTEGER NOT NULL, `cessPercent` REAL NOT NULL,
                        `taxablePaise` INTEGER NOT NULL, `cgstPaise` INTEGER NOT NULL, `sgstPaise` INTEGER NOT NULL,
                        `igstPaise` INTEGER NOT NULL, `cessPaise` INTEGER NOT NULL, `lineTotalPaise` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_invoice_line_items_companyId` ON `invoice_line_items` (`companyId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_invoice_line_items_invoiceId` ON `invoice_line_items` (`invoiceId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `invoice_additional_charges` (
                        `id` TEXT NOT NULL, `companyId` TEXT NOT NULL, `invoiceId` TEXT NOT NULL,
                        `label` TEXT NOT NULL, `amountPaise` INTEGER NOT NULL, `gstRatePercent` INTEGER NOT NULL,
                        `taxPaise` INTEGER NOT NULL, `totalPaise` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_invoice_additional_charges_companyId` ON `invoice_additional_charges` (`companyId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_invoice_additional_charges_invoiceId` ON `invoice_additional_charges` (`invoiceId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `invoice_studio_meta` (
                        `invoiceId` TEXT NOT NULL, `companyId` TEXT NOT NULL, `templateId` TEXT NOT NULL,
                        `accentColorHex` TEXT NOT NULL, `pageSize` TEXT NOT NULL, `pricingMode` TEXT NOT NULL,
                        `placeOfSupply` TEXT NOT NULL, `poNumber` TEXT NOT NULL, `referenceNumber` TEXT NOT NULL,
                        `deliveryNote` TEXT NOT NULL, `salesperson` TEXT NOT NULL, `reverseCharge` INTEGER NOT NULL,
                        `invoiceDiscountMode` TEXT NOT NULL, `invoiceDiscountValue` REAL NOT NULL,
                        `autoRoundOff` INTEGER NOT NULL, `roundOffPaise` INTEGER NOT NULL,
                        `termsAndConditions` TEXT NOT NULL, `bankAccountId` TEXT, `watermark` TEXT NOT NULL,
                        `revisionCount` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL,
                        PRIMARY KEY(`invoiceId`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_invoice_studio_meta_companyId` ON `invoice_studio_meta` (`companyId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `company_bank_accounts` (
                        `id` TEXT NOT NULL, `companyId` TEXT NOT NULL, `accountHolderName` TEXT NOT NULL,
                        `bankName` TEXT NOT NULL, `branch` TEXT NOT NULL, `accountNumber` TEXT NOT NULL,
                        `ifscCode` TEXT NOT NULL, `swiftCode` TEXT NOT NULL, `upiId` TEXT NOT NULL,
                        `isDefault` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_company_bank_accounts_companyId` ON `company_bank_accounts` (`companyId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `credit_debit_notes` (
                        `id` TEXT NOT NULL, `companyId` TEXT NOT NULL, `invoiceId` TEXT NOT NULL,
                        `clientId` TEXT NOT NULL, `noteType` TEXT NOT NULL, `noteNumber` TEXT NOT NULL,
                        `reason` TEXT NOT NULL, `subtotalPaise` INTEGER NOT NULL, `gstRatePercent` INTEGER NOT NULL,
                        `taxPaise` INTEGER NOT NULL, `totalPaise` INTEGER NOT NULL, `refundReference` TEXT NOT NULL,
                        `status` TEXT NOT NULL, `issueDate` TEXT NOT NULL, `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_credit_debit_notes_companyId` ON `credit_debit_notes` (`companyId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_credit_debit_notes_invoiceId` ON `credit_debit_notes` (`invoiceId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_credit_debit_notes_clientId` ON `credit_debit_notes` (`clientId`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `recurring_invoices` (
                        `id` TEXT NOT NULL, `companyId` TEXT NOT NULL, `clientId` TEXT NOT NULL,
                        `title` TEXT NOT NULL, `frequency` TEXT NOT NULL, `startDate` TEXT NOT NULL,
                        `endDate` TEXT NOT NULL, `nextRunDate` TEXT NOT NULL, `amountPaise` INTEGER NOT NULL,
                        `gstRatePercent` INTEGER NOT NULL, `gstType` TEXT NOT NULL, `templateId` TEXT NOT NULL,
                        `autoIssue` INTEGER NOT NULL, `status` TEXT NOT NULL, `generatedCount` INTEGER NOT NULL,
                        `notes` TEXT NOT NULL, `createdAt` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_invoices_companyId` ON `recurring_invoices` (`companyId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_recurring_invoices_clientId` ON `recurring_invoices` (`clientId`)")
            }
        }

        fun getInstance(context: Context): ApexDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    ApexDatabase::class.java,
                    "apex_business_studio.db"
                ).addMigrations(MIGRATION_3_4)
                    .fallbackToDestructiveMigration(false)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}

