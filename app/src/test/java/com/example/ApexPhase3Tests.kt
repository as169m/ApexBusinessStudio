package com.example

import com.example.core.ApexExportEngine
import com.example.core.ApexPermission
import com.example.core.ApexRbac
import com.example.core.DevKitTools
import com.example.data.local.ClientEntity
import com.example.data.local.CompanyEntity
import com.example.data.local.ExpenseEntity
import com.example.data.local.InvoiceEntity
import com.example.viewmodel.ApexStudioUiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ApexPhase3Tests {

    @Test
    fun rbac_enforcesLeastPrivilegeAcrossRoles() {
        assertTrue(ApexRbac.hasPermission("Owner", ApexPermission.SETTINGS_MANAGE))
        assertTrue(ApexRbac.hasPermission("Owner", ApexPermission.DEPLOYMENT_PROD))

        assertTrue(ApexRbac.hasPermission("Developer", ApexPermission.PROJECTS_WRITE))
        assertFalse(ApexRbac.hasPermission("Developer", ApexPermission.FINANCE_WRITE))
        assertFalse(ApexRbac.hasPermission("Developer", ApexPermission.DEPLOYMENT_PROD))

        assertTrue(ApexRbac.hasPermission("DevOps Engineer", ApexPermission.DEPLOYMENT_PROD))
        assertFalse(ApexRbac.hasPermission("DevOps Engineer", ApexPermission.FINANCE_WRITE))

        assertTrue(ApexRbac.hasPermission("Accountant", ApexPermission.FINANCE_WRITE))
        assertTrue(ApexRbac.hasPermission("Accountant", ApexPermission.DATA_EXPORT))
        assertFalse(ApexRbac.hasPermission("Accountant", ApexPermission.INFRA_MANAGE))

        assertTrue(ApexRbac.hasPermission("Read-only User", ApexPermission.FINANCE_READ))
        assertFalse(ApexRbac.hasPermission("Read-only User", ApexPermission.CRM_WRITE))
        assertFalse(ApexRbac.hasPermission("Read-only User", ApexPermission.FINANCE_WRITE))
        assertFalse(ApexRbac.hasPermission("Read-only User", ApexPermission.DATA_EXPORT))
    }

    @Test
    fun exportEngine_calculatesGstSummaryExcludingCancelledInvoices() {
        val invoices = listOf(
            InvoiceEntity(
                companyId = "c1", clientId = "cl1", invoiceNumber = "INV/001",
                subtotalPaise = 100000_00L, cgstPaise = 9000_00L, sgstPaise = 9000_00L, totalPaise = 118000_00L,
                status = "Issued", issueDate = "01-06-2026", dueDate = "15-06-2026"
            ),
            InvoiceEntity(
                companyId = "c1", clientId = "cl2", invoiceNumber = "INV/002",
                subtotalPaise = 50000_00L, igstPaise = 9000_00L, totalPaise = 59000_00L,
                gstType = "IGST", status = "Paid", issueDate = "02-06-2026", dueDate = "16-06-2026"
            ),
            InvoiceEntity(
                companyId = "c1", clientId = "cl3", invoiceNumber = "INV/003",
                subtotalPaise = 99999_00L, igstPaise = 18000_00L, totalPaise = 117999_00L,
                status = "Cancelled", issueDate = "03-06-2026", dueDate = "17-06-2026"
            )
        )
        val expenses = listOf(
            ExpenseEntity(
                companyId = "c1", category = "VPS Hosting", vendor = "DigitalOcean",
                amountPaise = 10000_00L, taxPaise = 1800_00L, expenseDate = "05-06-2026"
            )
        )

        val summary = ApexExportEngine.calculateGstSummary(invoices, expenses)
        assertEquals(150000_00L, summary.totalTaxablePaise)
        assertEquals(9000_00L, summary.totalCgstPaise)
        assertEquals(9000_00L, summary.totalSgstPaise)
        assertEquals(9000_00L, summary.totalIgstPaise)
        assertEquals(27000_00L, summary.totalOutputGstPaise)
        assertEquals(1800_00L, summary.totalInputTaxCreditPaise)
        assertEquals(25200_00L, summary.netGstPayableEstimatePaise)
    }

    @Test
    fun exportEngine_escapesCsvAndBuildsPortableBackupWithoutCredentials() {
        assertEquals("\"Acme, \"\"India\"\" Pvt Ltd\"", ApexExportEngine.escapeCsvField("Acme, \"India\" Pvt Ltd"))
        assertEquals("SimpleName", ApexExportEngine.escapeCsvField("SimpleName"))

        val client = ClientEntity(id = "cl1", companyId = "c1", companyName = "Acme, Tech", contactPerson = "Aarav", gstin = "27AABCU9603R1ZM")
        val invoice = InvoiceEntity(
            companyId = "c1", clientId = "cl1", invoiceNumber = "APS/001",
            subtotalPaise = 10000_00L, cgstPaise = 900_00L, sgstPaise = 900_00L, totalPaise = 11800_00L,
            paidPaise = 5000_00L, status = "Partial", issueDate = "01-06-2026", dueDate = "15-06-2026"
        )
        val csv = ApexExportEngine.buildInvoicesCsv(listOf(invoice), listOf(client))
        assertTrue(csv.contains("InvoiceNumber,Type,IssueDate"))
        assertTrue(csv.contains("\"Acme, Tech\""))
        assertTrue(csv.contains("11800.00,5000.00,6800.00,Partial"))

        val state = ApexStudioUiState(
            activeCompany = CompanyEntity(id = "c1", name = "Apex Vision", gstin = "27TEST0000A1Z5"),
            clients = listOf(client),
            invoices = listOf(invoice)
        )
        val json = ApexExportEngine.buildPortableWorkspaceJson(state)
        assertTrue(json.contains("\"containsCredentials\": false"))
        assertTrue(json.contains("\"schemaVersion\": 4"))
        assertTrue(json.contains("\"Apex Vision\""))
    }

    @Test
    fun devKitTools_detectsSecretFilesAndFindReplaceWorks() {
        assertTrue(DevKitTools.isSensitiveSecretFile(".env"))
        assertTrue(DevKitTools.isSensitiveSecretFile(".env.production"))
        assertTrue(DevKitTools.isSensitiveSecretFile("id_rsa", ".ssh/"))
        assertTrue(DevKitTools.isSensitiveSecretFile("release.jks"))
        assertFalse(DevKitTools.isSensitiveSecretFile("MainActivity.kt", "src/main/"))
        assertFalse(DevKitTools.isSensitiveSecretFile("health_check.php", "api/v1/"))

        val src = "val api = 'v1'; val backupApi = 'v1';"
        assertEquals(2, DevKitTools.countOccurrences(src, "v1"))
        assertEquals("val api = 'v2'; val backupApi = 'v1';", DevKitTools.replaceFirstOccurrence(src, "v1", "v2"))
        assertEquals("val api = 'v2'; val backupApi = 'v2';", DevKitTools.replaceAllOccurrences(src, "v1", "v2"))
    }

    @Test
    fun devKitTools_decodesJwtLocallyAndValidatesJson() {
        // Header: {"alg":"HS256","typ":"JWT"} -> eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9
        // Payload: {"sub":"user_42","role":"Owner","exp":1893456000} -> eyJzdWIiOiJ1c2VyXzQyIiwicm9sZSI6Ik93bmVyIiwiZXhwIjoxODkzNDU2MDAwfQ
        val sampleJwt = "Bearer eyJhbGciOiJIUzI1NiIsInR5cCI6IkpXVCJ9.eyJzdWIiOiJ1c2VyXzQyIiwicm9sZSI6Ik93bmVyIiwiZXhwIjoxODkzNDU2MDAwfQ.signature"
        val decodedValid = DevKitTools.decodeJwtLocally(sampleJwt, nowEpochSeconds = 1700000000L)
        assertNull(decodedValid.error)
        assertEquals("HS256", decodedValid.algorithm)
        assertEquals("user_42", decodedValid.subject)
        assertEquals(false, decodedValid.isExpired)

        val decodedExpired = DevKitTools.decodeJwtLocally(sampleJwt, nowEpochSeconds = 1999999999L)
        assertEquals(true, decodedExpired.isExpired)

        val malformed = DevKitTools.decodeJwtLocally("not-a-jwt")
        assertNotNull(malformed.error)

        assertNull(DevKitTools.validateJsonSyntax("{\"ok\": true}"))
        assertNotNull(DevKitTools.validateJsonSyntax("{invalid}"))
        assertEquals("{\"a\":1,\"b\":2}", DevKitTools.minifyJson("{ \"a\": 1, \n \"b\": 2 }"))
    }
}
