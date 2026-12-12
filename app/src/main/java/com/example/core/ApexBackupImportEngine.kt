package com.example.core

import com.example.data.local.ClientEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.InvoiceEntity
import com.example.data.local.KnowledgeArticleEntity
import com.example.data.local.ProjectEntity
import com.example.data.local.RenewalEntity
import com.example.data.local.VendorEntity
import com.example.data.local.newUuid
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types

data class ParsedWorkspaceBackup(
    val schemaVersion: Int,
    val sourceCompanyName: String,
    val clients: List<ClientEntity>,
    val projects: List<ProjectEntity>,
    val invoices: List<InvoiceEntity>,
    val expenses: List<ExpenseEntity>,
    val vendors: List<VendorEntity> = emptyList(),
    val renewals: List<RenewalEntity> = emptyList(),
    val knowledgeArticles: List<KnowledgeArticleEntity> = emptyList()
) {
    val totalRecords: Int
        get() = clients.size + projects.size + invoices.size + expenses.size +
            vendors.size + renewals.size + knowledgeArticles.size
}

sealed interface BackupParseResult {
    data class Success(val backup: ParsedWorkspaceBackup) : BackupParseResult
    data class Error(val message: String) : BackupParseResult
}

/**
 * Validates and parses credential-free portable JSON backups produced by ApexExportEngine.
 * Uses Moshi so it runs identically on Android and pure JVM unit tests.
 */
object ApexBackupImportEngine {

    private val moshi: Moshi = Moshi.Builder().build()
    private val mapType = Types.newParameterizedType(Map::class.java, String::class.java, Any::class.java)

    @Suppress("UNCHECKED_CAST")
    fun parseWorkspaceBackup(json: String, targetCompanyId: String): BackupParseResult {
        if (json.isBlank()) return BackupParseResult.Error("Backup file is empty.")
        if (targetCompanyId.isBlank()) return BackupParseResult.Error("No active company selected for restore.")

        return try {
            val adapter = moshi.adapter<Map<String, Any>>(mapType)
            val root = adapter.fromJson(json)
                ?: return BackupParseResult.Error("Could not decode JSON backup payload.")

            val schemaVersion = asInt(root["schemaVersion"]) ?: 0
            if (schemaVersion < 1) {
                return BackupParseResult.Error("Unrecognized backup format (missing schemaVersion).")
            }

            val companyMap = root["company"] as? Map<String, Any?>
            val sourceCompanyName = (companyMap?.get("name") as? String)?.ifBlank { "Imported Workspace" } ?: "Imported Workspace"

            val rawClients = (root["clients"] as? List<*>)?.filterIsInstance<Map<String, Any?>>().orEmpty()
            val rawProjects = (root["projects"] as? List<*>)?.filterIsInstance<Map<String, Any?>>().orEmpty()
            val rawInvoices = (root["invoices"] as? List<*>)?.filterIsInstance<Map<String, Any?>>().orEmpty()
            val rawExpenses = (root["expenses"] as? List<*>)?.filterIsInstance<Map<String, Any?>>().orEmpty()
            val rawVendors = (root["vendors"] as? List<*>)?.filterIsInstance<Map<String, Any?>>().orEmpty()
            val rawRenewals = (root["renewals"] as? List<*>)?.filterIsInstance<Map<String, Any?>>().orEmpty()
            val rawKnowledge = (root["knowledgeArticles"] as? List<*>)?.filterIsInstance<Map<String, Any?>>().orEmpty()

            val clients = rawClients.mapNotNull { m ->
                val name = (m["companyName"] as? String)?.trim().orEmpty()
                if (name.isEmpty()) return@mapNotNull null
                ClientEntity(
                    id = (m["id"] as? String)?.takeIf { it.isNotBlank() } ?: newUuid(),
                    companyId = targetCompanyId,
                    companyName = name,
                    contactPerson = (m["contactPerson"] as? String).orEmpty().ifBlank { name },
                    email = (m["email"] as? String).orEmpty(),
                    mobile = (m["mobile"] as? String).orEmpty(),
                    gstin = (m["gstin"] as? String).orEmpty(),
                    status = (m["status"] as? String).orEmpty().ifBlank { "Active" }
                )
            }

            val projects = rawProjects.mapNotNull { m ->
                val name = (m["name"] as? String)?.trim().orEmpty()
                val clientId = (m["clientId"] as? String)?.trim().orEmpty()
                if (name.isEmpty() || clientId.isEmpty()) return@mapNotNull null
                ProjectEntity(
                    id = (m["id"] as? String)?.takeIf { it.isNotBlank() } ?: newUuid(),
                    companyId = targetCompanyId,
                    clientId = clientId,
                    name = name,
                    status = (m["status"] as? String).orEmpty().ifBlank { "Development" },
                    contractValuePaise = asLong(m["contractValuePaise"]) ?: 0L,
                    techStack = (m["techStack"] as? String).orEmpty(),
                    startDate = (m["startDate"] as? String).orEmpty().ifBlank { "01-01-2026" }
                )
            }

            val invoices = rawInvoices.mapNotNull { m ->
                val number = (m["invoiceNumber"] as? String)?.trim().orEmpty()
                val clientId = (m["clientId"] as? String)?.trim().orEmpty()
                if (number.isEmpty() || clientId.isEmpty()) return@mapNotNull null
                InvoiceEntity(
                    id = (m["id"] as? String)?.takeIf { it.isNotBlank() } ?: newUuid(),
                    companyId = targetCompanyId,
                    clientId = clientId,
                    invoiceNumber = number,
                    subtotalPaise = asLong(m["subtotalPaise"]) ?: 0L,
                    cgstPaise = asLong(m["cgstPaise"]) ?: 0L,
                    sgstPaise = asLong(m["sgstPaise"]) ?: 0L,
                    igstPaise = asLong(m["igstPaise"]) ?: 0L,
                    totalPaise = asLong(m["totalPaise"]) ?: 0L,
                    paidPaise = asLong(m["paidPaise"]) ?: 0L,
                    status = (m["status"] as? String).orEmpty().ifBlank { "Issued" },
                    issueDate = (m["issueDate"] as? String).orEmpty().ifBlank { "01-01-2026" },
                    dueDate = (m["dueDate"] as? String).orEmpty().ifBlank { "15-01-2026" }
                )
            }

            val expenses = rawExpenses.mapNotNull { m ->
                val category = (m["category"] as? String)?.trim().orEmpty()
                if (category.isEmpty()) return@mapNotNull null
                ExpenseEntity(
                    id = (m["id"] as? String)?.takeIf { it.isNotBlank() } ?: newUuid(),
                    companyId = targetCompanyId,
                    category = category,
                    vendor = (m["vendor"] as? String).orEmpty().ifBlank { category },
                    amountPaise = asLong(m["amountPaise"]) ?: 0L,
                    taxPaise = asLong(m["taxPaise"]) ?: 0L,
                    expenseDate = (m["expenseDate"] as? String).orEmpty().ifBlank { "01-01-2026" },
                    isRecurring = (m["isRecurring"] as? Boolean) ?: false
                )
            }

            val vendors = rawVendors.mapNotNull { m ->
                val name = (m["name"] as? String)?.trim().orEmpty()
                if (name.isEmpty()) return@mapNotNull null
                VendorEntity(
                    id = (m["id"] as? String)?.takeIf { it.isNotBlank() } ?: newUuid(),
                    companyId = targetCompanyId,
                    name = name,
                    serviceProvided = (m["serviceProvided"] as? String).orEmpty().ifBlank { "Subcontractor" },
                    contactInfo = (m["contactInfo"] as? String).orEmpty(),
                    totalBilledPaise = asLong(m["totalBilledPaise"]) ?: 0L,
                    totalPaidPaise = asLong(m["totalPaidPaise"]) ?: 0L,
                    notes = (m["notes"] as? String).orEmpty()
                )
            }

            val renewals = rawRenewals.mapNotNull { m ->
                val itemName = (m["itemName"] as? String)?.trim().orEmpty()
                if (itemName.isEmpty()) return@mapNotNull null
                RenewalEntity(
                    id = (m["id"] as? String)?.takeIf { it.isNotBlank() } ?: newUuid(),
                    companyId = targetCompanyId,
                    itemName = itemName,
                    category = (m["category"] as? String).orEmpty().ifBlank { "Domain" },
                    provider = (m["provider"] as? String).orEmpty(),
                    amountPaise = asLong(m["amountPaise"]) ?: 0L,
                    renewalDate = (m["renewalDate"] as? String).orEmpty().ifBlank { "01-01-2027" },
                    billingCycle = (m["billingCycle"] as? String).orEmpty().ifBlank { "Yearly" },
                    status = (m["status"] as? String).orEmpty().ifBlank { "Upcoming" }
                )
            }

            val knowledgeArticles = rawKnowledge.mapNotNull { m ->
                val title = (m["title"] as? String)?.trim().orEmpty()
                val content = (m["content"] as? String)?.trim().orEmpty()
                if (title.isEmpty() || content.isEmpty()) return@mapNotNull null
                KnowledgeArticleEntity(
                    id = (m["id"] as? String)?.takeIf { it.isNotBlank() } ?: newUuid(),
                    companyId = targetCompanyId,
                    title = title,
                    category = (m["category"] as? String).orEmpty().ifBlank { "General" },
                    articleType = (m["articleType"] as? String).orEmpty().ifBlank { "Guide" },
                    content = content,
                    tags = (m["tags"] as? String).orEmpty(),
                    errorSignature = (m["errorSignature"] as? String).orEmpty()
                )
            }

            BackupParseResult.Success(
                ParsedWorkspaceBackup(
                    schemaVersion = schemaVersion,
                    sourceCompanyName = sourceCompanyName,
                    clients = clients,
                    projects = projects,
                    invoices = invoices,
                    expenses = expenses,
                    vendors = vendors,
                    renewals = renewals,
                    knowledgeArticles = knowledgeArticles
                )
            )
        } catch (e: Exception) {
            BackupParseResult.Error("Invalid JSON backup: ${e.message ?: "parse error"}")
        }
    }

    private fun asInt(value: Any?): Int? = when (value) {
        is Number -> value.toInt()
        is String -> value.toIntOrNull()
        else -> null
    }

    private fun asLong(value: Any?): Long? = when (value) {
        is Number -> value.toLong()
        is String -> value.toLongOrNull()
        else -> null
    }
}
