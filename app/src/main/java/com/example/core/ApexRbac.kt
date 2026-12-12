package com.example.core

enum class ApexPermission(val label: String) {
    CRM_WRITE("Manage CRM & Leads"),
    PROJECTS_WRITE("Manage Projects & Tasks"),
    FINANCE_READ("View Financial Ledgers"),
    FINANCE_WRITE("Issue Invoices & Payments"),
    INFRA_MANAGE("Manage Servers & Monitors"),
    DEPLOYMENT_PROD("Authorize Prod Deployments"),
    KNOWLEDGE_WRITE("Edit Knowledge & SOPs"),
    MARKETING_MANAGE("Manage Marketing & Posts"),
    DATA_EXPORT("Export Reports & Backups"),
    SETTINGS_MANAGE("Manage Companies & Roles")
}

object ApexRbac {

    val allRoles: List<String> = listOf(
        "Owner",
        "Administrator",
        "Business Manager",
        "Sales Manager",
        "Project Manager",
        "Developer",
        "DevOps Engineer",
        "Accountant",
        "Marketing Manager",
        "Read-only User"
    )

    fun permissionsFor(role: String): Set<ApexPermission> = when (role) {
        "Owner", "Administrator" -> ApexPermission.entries.toSet()
        "Business Manager" -> setOf(
            ApexPermission.CRM_WRITE,
            ApexPermission.PROJECTS_WRITE,
            ApexPermission.FINANCE_READ,
            ApexPermission.FINANCE_WRITE,
            ApexPermission.KNOWLEDGE_WRITE,
            ApexPermission.MARKETING_MANAGE,
            ApexPermission.DATA_EXPORT
        )
        "Sales Manager" -> setOf(
            ApexPermission.CRM_WRITE,
            ApexPermission.FINANCE_READ,
            ApexPermission.KNOWLEDGE_WRITE,
            ApexPermission.MARKETING_MANAGE
        )
        "Project Manager" -> setOf(
            ApexPermission.CRM_WRITE,
            ApexPermission.PROJECTS_WRITE,
            ApexPermission.FINANCE_READ,
            ApexPermission.KNOWLEDGE_WRITE,
            ApexPermission.DATA_EXPORT
        )
        "Developer" -> setOf(
            ApexPermission.PROJECTS_WRITE,
            ApexPermission.KNOWLEDGE_WRITE
        )
        "DevOps Engineer" -> setOf(
            ApexPermission.PROJECTS_WRITE,
            ApexPermission.INFRA_MANAGE,
            ApexPermission.DEPLOYMENT_PROD,
            ApexPermission.KNOWLEDGE_WRITE
        )
        "Accountant" -> setOf(
            ApexPermission.FINANCE_READ,
            ApexPermission.FINANCE_WRITE,
            ApexPermission.DATA_EXPORT
        )
        "Marketing Manager" -> setOf(
            ApexPermission.CRM_WRITE,
            ApexPermission.MARKETING_MANAGE,
            ApexPermission.KNOWLEDGE_WRITE
        )
        "Read-only User" -> setOf(
            ApexPermission.FINANCE_READ
        )
        else -> setOf(ApexPermission.FINANCE_READ)
    }

    fun hasPermission(role: String, permission: ApexPermission): Boolean =
        permission in permissionsFor(role)
}
