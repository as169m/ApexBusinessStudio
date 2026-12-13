-- Apex Business Studio — Complete MySQL 8.0 / MariaDB 10.6+ Schema
-- Mirrors all Room v3 entities plus secure token authentication & multi-company isolation.
-- Import directly in phpMyAdmin or via: mysql -u USER -p DB_NAME < sql/schema.sql

SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 0;

-- ============================================================================
-- 1. AUTHENTICATION, RBAC & LOGIN RATE LIMITING
-- ============================================================================

CREATE TABLE IF NOT EXISTS users (
    id VARCHAR(36) NOT NULL,
    full_name VARCHAR(150) NOT NULL,
    email VARCHAR(190) NOT NULL,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(64) NOT NULL DEFAULT 'Super Admin',
    is_active TINYINT(1) NOT NULL DEFAULT 1,
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uq_users_email (email)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS api_tokens (
    id VARCHAR(36) NOT NULL,
    user_id VARCHAR(36) NOT NULL,
    token_hash CHAR(64) NOT NULL,
    device_name VARCHAR(120) NOT NULL DEFAULT 'Android App',
    expires_at BIGINT NOT NULL,
    revoked_at BIGINT NULL,
    created_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uq_api_tokens_hash (token_hash),
    KEY idx_api_tokens_user (user_id),
    CONSTRAINT fk_api_tokens_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS login_attempts (
    id BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,
    email VARCHAR(190) NOT NULL,
    ip_address VARCHAR(64) NOT NULL,
    attempted_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_login_attempts_lookup (email, ip_address, attempted_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- 2. MULTI-COMPANY CORE
-- ============================================================================

CREATE TABLE IF NOT EXISTS companies (
    id VARCHAR(36) NOT NULL,
    owner_user_id VARCHAR(36) NULL,
    name VARCHAR(180) NOT NULL,
    brand_name VARCHAR(180) NOT NULL DEFAULT '',
    gstin VARCHAR(32) NOT NULL DEFAULT '',
    pan VARCHAR(32) NOT NULL DEFAULT '',
    email VARCHAR(190) NOT NULL DEFAULT '',
    phone VARCHAR(40) NOT NULL DEFAULT '',
    city VARCHAR(80) NOT NULL DEFAULT 'Pune',
    state VARCHAR(80) NOT NULL DEFAULT 'Maharashtra',
    country VARCHAR(80) NOT NULL DEFAULT 'India',
    currency VARCHAR(12) NOT NULL DEFAULT 'INR',
    financial_year VARCHAR(16) NOT NULL DEFAULT '2026-27',
    invoice_prefix VARCHAR(40) NOT NULL DEFAULT 'APS/2026-27/',
    quotation_prefix VARCHAR(40) NOT NULL DEFAULT 'QTN/2026-27/',
    upi_id VARCHAR(120) NOT NULL DEFAULT '',
    default_payment_terms_days INT NOT NULL DEFAULT 15,
    is_archived TINYINT(1) NOT NULL DEFAULT 0,
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_companies_owner (owner_user_id),
    CONSTRAINT fk_companies_owner FOREIGN KEY (owner_user_id) REFERENCES users (id) ON DELETE SET NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- 3. CRM, SALES PIPELINE, CONTRACTS & SERVICES
-- ============================================================================

CREATE TABLE IF NOT EXISTS clients (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    company_name VARCHAR(180) NOT NULL,
    contact_person VARCHAR(150) NOT NULL DEFAULT '',
    client_type VARCHAR(60) NOT NULL DEFAULT 'Small Business',
    email VARCHAR(190) NOT NULL DEFAULT '',
    mobile VARCHAR(40) NOT NULL DEFAULT '',
    whatsapp VARCHAR(40) NOT NULL DEFAULT '',
    website VARCHAR(255) NOT NULL DEFAULT '',
    billing_address TEXT NULL,
    gstin VARCHAR(32) NOT NULL DEFAULT '',
    industry VARCHAR(80) NOT NULL DEFAULT 'Technology',
    lead_source VARCHAR(80) NOT NULL DEFAULT 'Manual',
    status VARCHAR(40) NOT NULL DEFAULT 'Active',
    preferred_channel VARCHAR(40) NOT NULL DEFAULT 'WhatsApp',
    tags VARCHAR(255) NOT NULL DEFAULT '',
    notes TEXT NULL,
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_clients_company (company_id, updated_at),
    CONSTRAINT fk_clients_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS client_contacts (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    client_id VARCHAR(36) NOT NULL,
    full_name VARCHAR(150) NOT NULL,
    designation VARCHAR(120) NOT NULL DEFAULT 'Decision Maker',
    email VARCHAR(190) NOT NULL DEFAULT '',
    phone VARCHAR(40) NOT NULL DEFAULT '',
    whatsapp VARCHAR(40) NOT NULL DEFAULT '',
    is_primary TINYINT(1) NOT NULL DEFAULT 0,
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_client_contacts_company (company_id, client_id),
    CONSTRAINT fk_client_contacts_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS leads (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    name VARCHAR(150) NOT NULL,
    company_name VARCHAR(180) NOT NULL DEFAULT '',
    contact_info VARCHAR(190) NOT NULL DEFAULT '',
    requirement TEXT NULL,
    interested_service VARCHAR(150) NOT NULL DEFAULT 'Native Android Application',
    estimated_budget_paise BIGINT NOT NULL DEFAULT 0,
    probability_percent INT NOT NULL DEFAULT 40,
    stage VARCHAR(40) NOT NULL DEFAULT 'New Lead',
    source VARCHAR(60) NOT NULL DEFAULT 'Referral',
    priority VARCHAR(32) NOT NULL DEFAULT 'Medium',
    next_follow_up_date VARCHAR(32) NOT NULL DEFAULT '',
    notes TEXT NULL,
    converted_client_id VARCHAR(36) NULL,
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_leads_company (company_id, stage),
    CONSTRAINT fk_leads_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS followups (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    client_id VARCHAR(36) NULL,
    lead_id VARCHAR(36) NULL,
    project_id VARCHAR(36) NULL,
    title VARCHAR(200) NOT NULL,
    due_date VARCHAR(32) NOT NULL DEFAULT '',
    channel VARCHAR(40) NOT NULL DEFAULT 'Phone',
    status VARCHAR(40) NOT NULL DEFAULT 'Pending',
    notes TEXT NULL,
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_followups_company (company_id, status),
    CONSTRAINT fk_followups_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS service_catalog (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    name VARCHAR(180) NOT NULL,
    category VARCHAR(80) NOT NULL DEFAULT 'Software Development',
    pricing_model VARCHAR(60) NOT NULL DEFAULT 'Fixed Price',
    default_rate_paise BIGINT NOT NULL DEFAULT 0,
    estimated_duration VARCHAR(60) NOT NULL DEFAULT '4 Weeks',
    sac_code VARCHAR(24) NOT NULL DEFAULT '998314',
    gst_rate_percent INT NOT NULL DEFAULT 18,
    description TEXT NULL,
    deliverables TEXT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_service_catalog_company (company_id),
    CONSTRAINT fk_service_catalog_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS quotations (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    client_id VARCHAR(36) NOT NULL,
    quote_number VARCHAR(64) NOT NULL,
    title VARCHAR(200) NOT NULL,
    subtotal_paise BIGINT NOT NULL DEFAULT 0,
    discount_paise BIGINT NOT NULL DEFAULT 0,
    gst_rate_percent INT NOT NULL DEFAULT 18,
    gst_amount_paise BIGINT NOT NULL DEFAULT 0,
    total_paise BIGINT NOT NULL DEFAULT 0,
    status VARCHAR(40) NOT NULL DEFAULT 'Draft',
    valid_until VARCHAR(32) NOT NULL DEFAULT '',
    version INT NOT NULL DEFAULT 1,
    scope_summary TEXT NULL,
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_quotations_company (company_id, client_id),
    CONSTRAINT fk_quotations_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS contracts (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    client_id VARCHAR(36) NOT NULL,
    project_id VARCHAR(36) NULL,
    contract_number VARCHAR(64) NOT NULL,
    contract_type VARCHAR(100) NOT NULL DEFAULT 'Annual Maintenance Contract',
    start_date VARCHAR(32) NOT NULL DEFAULT '',
    end_date VARCHAR(32) NOT NULL DEFAULT '',
    contract_value_paise BIGINT NOT NULL DEFAULT 0,
    billing_frequency VARCHAR(40) NOT NULL DEFAULT 'Annual',
    included_support_hours INT NOT NULL DEFAULT 24,
    renewal_policy VARCHAR(60) NOT NULL DEFAULT 'Manual Approval',
    status VARCHAR(40) NOT NULL DEFAULT 'Active',
    notes TEXT NULL,
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_contracts_company (company_id, client_id),
    CONSTRAINT fk_contracts_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS communication_logs (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    client_id VARCHAR(36) NOT NULL,
    project_id VARCHAR(36) NULL,
    channel VARCHAR(40) NOT NULL DEFAULT 'Call',
    direction VARCHAR(32) NOT NULL DEFAULT 'Outbound',
    summary VARCHAR(255) NOT NULL,
    details TEXT NULL,
    next_action VARCHAR(255) NOT NULL DEFAULT '',
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_comm_logs_company (company_id, client_id),
    CONSTRAINT fk_comm_logs_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- 4. PROJECTS, AGILE SPRINTS, QA, TASKS, BUGS, MILESTONES & TIMESHEETS
-- ============================================================================

CREATE TABLE IF NOT EXISTS projects (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    client_id VARCHAR(36) NOT NULL,
    name VARCHAR(200) NOT NULL,
    project_type VARCHAR(80) NOT NULL DEFAULT 'Mobile Application',
    tech_stack VARCHAR(255) NOT NULL DEFAULT '',
    status VARCHAR(40) NOT NULL DEFAULT 'Development',
    priority VARCHAR(32) NOT NULL DEFAULT 'High',
    start_date VARCHAR(32) NOT NULL DEFAULT '',
    target_date VARCHAR(32) NOT NULL DEFAULT '',
    contract_value_paise BIGINT NOT NULL DEFAULT 0,
    estimated_cost_paise BIGINT NOT NULL DEFAULT 0,
    billing_model VARCHAR(60) NOT NULL DEFAULT 'Milestone-based',
    repository_url VARCHAR(255) NOT NULL DEFAULT '',
    description TEXT NULL,
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_projects_company (company_id, client_id),
    CONSTRAINT fk_projects_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS tasks (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    project_id VARCHAR(36) NOT NULL,
    title VARCHAR(220) NOT NULL,
    task_type VARCHAR(50) NOT NULL DEFAULT 'Feature',
    kanban_column VARCHAR(40) NOT NULL DEFAULT 'To Do',
    priority VARCHAR(32) NOT NULL DEFAULT 'Medium',
    assignee VARCHAR(120) NOT NULL DEFAULT 'Owner',
    estimated_hours DOUBLE NOT NULL DEFAULT 4.0,
    actual_hours DOUBLE NOT NULL DEFAULT 0.0,
    due_date VARCHAR(32) NOT NULL DEFAULT '',
    notes TEXT NULL,
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_tasks_company_project (company_id, project_id),
    CONSTRAINT fk_tasks_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS bugs (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    project_id VARCHAR(36) NOT NULL,
    title VARCHAR(220) NOT NULL,
    module_name VARCHAR(100) NOT NULL DEFAULT 'Core',
    severity VARCHAR(32) NOT NULL DEFAULT 'Medium',
    status VARCHAR(40) NOT NULL DEFAULT 'New',
    environment VARCHAR(40) NOT NULL DEFAULT 'Production',
    steps_to_reproduce TEXT NULL,
    assignee VARCHAR(120) NOT NULL DEFAULT 'Owner',
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_bugs_company_project (company_id, project_id),
    CONSTRAINT fk_bugs_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS milestones (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    project_id VARCHAR(36) NOT NULL,
    title VARCHAR(200) NOT NULL,
    target_date VARCHAR(32) NOT NULL DEFAULT '',
    amount_paise BIGINT NOT NULL DEFAULT 0,
    client_approved TINYINT(1) NOT NULL DEFAULT 0,
    is_completed TINYINT(1) NOT NULL DEFAULT 0,
    billed_invoice_id VARCHAR(36) NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_milestones_company_project (company_id, project_id),
    CONSTRAINT fk_milestones_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS change_requests (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    project_id VARCHAR(36) NOT NULL,
    title VARCHAR(200) NOT NULL,
    description TEXT NULL,
    additional_cost_paise BIGINT NOT NULL DEFAULT 0,
    extra_days INT NOT NULL DEFAULT 0,
    status VARCHAR(40) NOT NULL DEFAULT 'Proposed',
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_change_requests_company (company_id, project_id),
    CONSTRAINT fk_change_requests_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS timesheets (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    project_id VARCHAR(36) NOT NULL,
    task_id VARCHAR(36) NULL,
    work_category VARCHAR(60) NOT NULL DEFAULT 'Development',
    description TEXT NULL,
    duration_minutes INT NOT NULL DEFAULT 0,
    is_billable TINYINT(1) NOT NULL DEFAULT 1,
    work_date VARCHAR(32) NOT NULL DEFAULT '',
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_timesheets_company (company_id, project_id),
    CONSTRAINT fk_timesheets_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS sprints (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    project_id VARCHAR(36) NOT NULL,
    name VARCHAR(150) NOT NULL,
    goal TEXT NULL,
    start_date VARCHAR(32) NOT NULL DEFAULT '',
    end_date VARCHAR(32) NOT NULL DEFAULT '',
    story_points_planned INT NOT NULL DEFAULT 0,
    story_points_completed INT NOT NULL DEFAULT 0,
    status VARCHAR(40) NOT NULL DEFAULT 'Planned',
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_sprints_company_project (company_id, project_id),
    CONSTRAINT fk_sprints_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS test_cases (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    project_id VARCHAR(36) NOT NULL,
    title VARCHAR(220) NOT NULL,
    module_name VARCHAR(100) NOT NULL DEFAULT 'Core',
    expected_result TEXT NULL,
    status VARCHAR(40) NOT NULL DEFAULT 'Untested',
    last_executed_by VARCHAR(100) NOT NULL DEFAULT '',
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_test_cases_company_project (company_id, project_id),
    CONSTRAINT fk_test_cases_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- 5. FINANCE: GST INVOICES, PAYMENTS, EXPENSES, VENDORS & RENEWALS
-- ============================================================================

CREATE TABLE IF NOT EXISTS invoices (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    client_id VARCHAR(36) NOT NULL,
    project_id VARCHAR(36) NULL,
    invoice_number VARCHAR(64) NOT NULL,
    invoice_type VARCHAR(40) NOT NULL DEFAULT 'GST Invoice',
    subtotal_paise BIGINT NOT NULL DEFAULT 0,
    gst_type VARCHAR(32) NOT NULL DEFAULT 'CGST+SGST',
    gst_rate_percent INT NOT NULL DEFAULT 18,
    cgst_paise BIGINT NOT NULL DEFAULT 0,
    sgst_paise BIGINT NOT NULL DEFAULT 0,
    igst_paise BIGINT NOT NULL DEFAULT 0,
    total_paise BIGINT NOT NULL DEFAULT 0,
    paid_paise BIGINT NOT NULL DEFAULT 0,
    status VARCHAR(40) NOT NULL DEFAULT 'Issued',
    issue_date VARCHAR(32) NOT NULL DEFAULT '',
    due_date VARCHAR(32) NOT NULL DEFAULT '',
    sac_code VARCHAR(24) NOT NULL DEFAULT '998314',
    notes TEXT NULL,
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_invoices_company (company_id, status),
    KEY idx_invoices_client (company_id, client_id),
    CONSTRAINT fk_invoices_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS payments (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    client_id VARCHAR(36) NOT NULL,
    invoice_id VARCHAR(36) NOT NULL,
    amount_paise BIGINT NOT NULL DEFAULT 0,
    method VARCHAR(40) NOT NULL DEFAULT 'UPI',
    reference_number VARCHAR(120) NOT NULL DEFAULT '',
    payment_date VARCHAR(32) NOT NULL DEFAULT '',
    notes TEXT NULL,
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_payments_company (company_id, invoice_id),
    CONSTRAINT fk_payments_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS expenses (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    project_id VARCHAR(36) NULL,
    client_id VARCHAR(36) NULL,
    category VARCHAR(80) NOT NULL DEFAULT 'VPS Hosting',
    vendor VARCHAR(150) NOT NULL DEFAULT '',
    amount_paise BIGINT NOT NULL DEFAULT 0,
    tax_paise BIGINT NOT NULL DEFAULT 0,
    expense_date VARCHAR(32) NOT NULL DEFAULT '',
    is_recurring TINYINT(1) NOT NULL DEFAULT 0,
    billing_cycle VARCHAR(40) NOT NULL DEFAULT 'One-time',
    payment_method VARCHAR(40) NOT NULL DEFAULT 'UPI',
    notes TEXT NULL,
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_expenses_company (company_id, expense_date),
    CONSTRAINT fk_expenses_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS vendors (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    name VARCHAR(160) NOT NULL,
    service_provided VARCHAR(160) NOT NULL DEFAULT 'Freelance Development',
    contact_info VARCHAR(190) NOT NULL DEFAULT '',
    total_billed_paise BIGINT NOT NULL DEFAULT 0,
    total_paid_paise BIGINT NOT NULL DEFAULT 0,
    notes TEXT NULL,
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_vendors_company (company_id),
    CONSTRAINT fk_vendors_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS renewals (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    client_id VARCHAR(36) NULL,
    project_id VARCHAR(36) NULL,
    item_name VARCHAR(200) NOT NULL,
    category VARCHAR(60) NOT NULL DEFAULT 'Domain',
    provider VARCHAR(120) NOT NULL DEFAULT '',
    amount_paise BIGINT NOT NULL DEFAULT 0,
    renewal_date VARCHAR(32) NOT NULL DEFAULT '',
    billing_cycle VARCHAR(40) NOT NULL DEFAULT 'Yearly',
    auto_renew TINYINT(1) NOT NULL DEFAULT 1,
    status VARCHAR(40) NOT NULL DEFAULT 'Upcoming',
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_renewals_company (company_id, status),
    CONSTRAINT fk_renewals_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- 6. INFRASTRUCTURE, DEVOPS, CODE STUDIO & KNOWLEDGE BASE
-- ============================================================================

CREATE TABLE IF NOT EXISTS servers (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    client_id VARCHAR(36) NULL,
    project_id VARCHAR(36) NULL,
    display_name VARCHAR(160) NOT NULL,
    hostname VARCHAR(190) NOT NULL,
    ip_address VARCHAR(64) NOT NULL DEFAULT '',
    ssh_port INT NOT NULL DEFAULT 22,
    provider VARCHAR(80) NOT NULL DEFAULT 'Ubuntu VPS',
    os_name VARCHAR(80) NOT NULL DEFAULT 'Ubuntu 24.04 LTS',
    environment VARCHAR(40) NOT NULL DEFAULT 'Production',
    status VARCHAR(40) NOT NULL DEFAULT 'Not Verified',
    notes TEXT NULL,
    last_checked_at BIGINT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_servers_company (company_id),
    CONSTRAINT fk_servers_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS server_backups (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    server_id VARCHAR(36) NOT NULL,
    backup_type VARCHAR(80) NOT NULL DEFAULT 'MySQL Dump',
    destination VARCHAR(180) NOT NULL DEFAULT 'Offsite S3 / VPS Snapshot',
    size_mb DOUBLE NOT NULL DEFAULT 0.0,
    checksum_sha256 VARCHAR(128) NOT NULL DEFAULT '',
    verification_status VARCHAR(40) NOT NULL DEFAULT 'Unverified',
    restore_tested TINYINT(1) NOT NULL DEFAULT 0,
    notes TEXT NULL,
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_server_backups_company (company_id, server_id),
    CONSTRAINT fk_server_backups_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS monitors (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    client_id VARCHAR(36) NULL,
    project_id VARCHAR(36) NULL,
    display_name VARCHAR(160) NOT NULL,
    url VARCHAR(500) NOT NULL,
    monitor_type VARCHAR(60) NOT NULL DEFAULT 'HTTPS Website',
    interval_minutes INT NOT NULL DEFAULT 5,
    expected_status_code INT NOT NULL DEFAULT 200,
    last_status VARCHAR(40) NOT NULL DEFAULT 'Not Checked',
    last_http_code INT NULL,
    last_response_time_ms BIGINT NULL,
    last_checked_at BIGINT NULL,
    ssl_days_remaining INT NULL,
    ssl_issuer VARCHAR(180) NULL,
    last_error TEXT NULL,
    uptime_checks_total INT NOT NULL DEFAULT 0,
    uptime_checks_passed INT NOT NULL DEFAULT 0,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_monitors_company (company_id),
    CONSTRAINT fk_monitors_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS incidents (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    monitor_id VARCHAR(36) NULL,
    client_id VARCHAR(36) NULL,
    project_id VARCHAR(36) NULL,
    title VARCHAR(220) NOT NULL,
    severity VARCHAR(32) NOT NULL DEFAULT 'High',
    status VARCHAR(40) NOT NULL DEFAULT 'Open',
    symptoms TEXT NULL,
    root_cause TEXT NULL,
    resolution_notes TEXT NULL,
    detected_at BIGINT NOT NULL,
    resolved_at BIGINT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_incidents_company (company_id, status),
    CONSTRAINT fk_incidents_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS maintenance_windows (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    monitor_id VARCHAR(36) NOT NULL,
    title VARCHAR(200) NOT NULL,
    start_window VARCHAR(64) NOT NULL,
    end_window VARCHAR(64) NOT NULL,
    reason TEXT NULL,
    suppress_alerts TINYINT(1) NOT NULL DEFAULT 1,
    status VARCHAR(40) NOT NULL DEFAULT 'Scheduled',
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_maintenance_company (company_id),
    CONSTRAINT fk_maintenance_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS deployments (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    project_id VARCHAR(36) NOT NULL,
    server_id VARCHAR(36) NULL,
    environment VARCHAR(40) NOT NULL DEFAULT 'Staging',
    branch VARCHAR(120) NOT NULL DEFAULT 'main',
    version_tag VARCHAR(80) NOT NULL,
    backup_verified TINYINT(1) NOT NULL DEFAULT 0,
    rollback_version VARCHAR(80) NOT NULL DEFAULT '',
    status VARCHAR(40) NOT NULL DEFAULT 'Completed',
    notes TEXT NULL,
    deployed_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_deployments_company (company_id, project_id),
    CONSTRAINT fk_deployments_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS code_files (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    project_id VARCHAR(36) NULL,
    file_name VARCHAR(180) NOT NULL,
    folder_path VARCHAR(255) NOT NULL DEFAULT 'src/',
    language VARCHAR(40) NOT NULL DEFAULT 'Kotlin',
    content MEDIUMTEXT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_code_files_company (company_id),
    CONSTRAINT fk_code_files_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS knowledge_articles (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    project_id VARCHAR(36) NULL,
    client_id VARCHAR(36) NULL,
    title VARCHAR(220) NOT NULL,
    category VARCHAR(80) NOT NULL DEFAULT 'Android',
    article_type VARCHAR(40) NOT NULL DEFAULT 'Guide',
    content MEDIUMTEXT NULL,
    tags VARCHAR(255) NOT NULL DEFAULT '',
    error_signature VARCHAR(255) NOT NULL DEFAULT '',
    visibility VARCHAR(40) NOT NULL DEFAULT 'Company',
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_kb_company (company_id, article_type),
    CONSTRAINT fk_kb_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- 7. MARKETING, PORTFOLIO, SUPPORT, AUTOMATIONS & AUDIT LOGS
-- ============================================================================

CREATE TABLE IF NOT EXISTS marketing_campaigns (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    name VARCHAR(200) NOT NULL,
    channel VARCHAR(60) NOT NULL DEFAULT 'LinkedIn',
    objective VARCHAR(80) NOT NULL DEFAULT 'Lead Generation',
    target_audience VARCHAR(180) NOT NULL DEFAULT 'Startups & SMEs',
    budget_paise BIGINT NOT NULL DEFAULT 0,
    actual_spend_paise BIGINT NOT NULL DEFAULT 0,
    leads_generated INT NOT NULL DEFAULT 0,
    status VARCHAR(40) NOT NULL DEFAULT 'Planned',
    start_date VARCHAR(32) NOT NULL DEFAULT '',
    end_date VARCHAR(32) NOT NULL DEFAULT '',
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_campaigns_company (company_id),
    CONSTRAINT fk_campaigns_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS content_posts (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    campaign_id VARCHAR(36) NULL,
    title VARCHAR(220) NOT NULL,
    platform VARCHAR(40) NOT NULL DEFAULT 'LinkedIn',
    content_type VARCHAR(40) NOT NULL DEFAULT 'Carousel',
    scheduled_date VARCHAR(32) NOT NULL DEFAULT '',
    status VARCHAR(40) NOT NULL DEFAULT 'Idea',
    caption TEXT NULL,
    hashtags VARCHAR(255) NOT NULL DEFAULT '',
    cta VARCHAR(160) NOT NULL DEFAULT '',
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_content_posts_company (company_id),
    CONSTRAINT fk_content_posts_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS portfolio_case_studies (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    project_id VARCHAR(36) NULL,
    project_name VARCHAR(200) NOT NULL,
    client_industry VARCHAR(80) NOT NULL DEFAULT 'Technology',
    tech_stack VARCHAR(255) NOT NULL DEFAULT '',
    summary TEXT NULL,
    outcome_metrics TEXT NULL,
    client_approved_for_public TINYINT(1) NOT NULL DEFAULT 0,
    published_status VARCHAR(40) NOT NULL DEFAULT 'Draft',
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_portfolio_company (company_id),
    CONSTRAINT fk_portfolio_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS support_tickets (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    client_id VARCHAR(36) NOT NULL,
    project_id VARCHAR(36) NULL,
    ticket_number VARCHAR(64) NOT NULL,
    subject VARCHAR(220) NOT NULL,
    description TEXT NULL,
    category VARCHAR(60) NOT NULL DEFAULT 'Technical Support',
    priority VARCHAR(32) NOT NULL DEFAULT 'Medium',
    status VARCHAR(40) NOT NULL DEFAULT 'New',
    sla_hours INT NOT NULL DEFAULT 24,
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_support_tickets_company (company_id, status),
    CONSTRAINT fk_support_tickets_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS automation_workflows (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    name VARCHAR(180) NOT NULL,
    trigger_event VARCHAR(80) NOT NULL,
    action_summary TEXT NULL,
    is_enabled TINYINT(1) NOT NULL DEFAULT 0,
    requires_approval TINYINT(1) NOT NULL DEFAULT 1,
    execution_count INT NOT NULL DEFAULT 0,
    last_run_summary VARCHAR(255) NOT NULL DEFAULT 'Never run',
    last_run_at BIGINT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_automations_company (company_id),
    CONSTRAINT fk_automations_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS activity_logs (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    module VARCHAR(60) NOT NULL,
    entity_title VARCHAR(200) NOT NULL,
    action_summary TEXT NULL,
    timestamp BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_activity_logs_company (company_id, timestamp),
    CONSTRAINT fk_activity_logs_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ============================================================================
-- 8. INVOICE STUDIO (MULTI-LINE GST, TEMPLATES, BANKS, NOTES, RECURRING)
-- ============================================================================

CREATE TABLE IF NOT EXISTS company_sequences (
    company_id VARCHAR(36) NOT NULL,
    doc_type VARCHAR(32) NOT NULL DEFAULT 'INVOICE',
    prefix VARCHAR(64) NOT NULL DEFAULT 'INV/2026-27/',
    last_number INT NOT NULL DEFAULT 0,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (company_id, doc_type),
    CONSTRAINT fk_sequences_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS invoice_line_items (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    invoice_id VARCHAR(36) NOT NULL,
    sort_order INT NOT NULL DEFAULT 0,
    item_name VARCHAR(220) NOT NULL,
    description TEXT NULL,
    hsn_sac VARCHAR(32) NOT NULL DEFAULT '998314',
    quantity DOUBLE NOT NULL DEFAULT 1.0,
    unit VARCHAR(32) NOT NULL DEFAULT 'Nos',
    unit_price_paise BIGINT NOT NULL DEFAULT 0,
    discount_mode VARCHAR(16) NOT NULL DEFAULT 'PERCENT',
    discount_value DOUBLE NOT NULL DEFAULT 0.0,
    gst_rate_percent INT NOT NULL DEFAULT 18,
    cess_percent DOUBLE NOT NULL DEFAULT 0.0,
    taxable_paise BIGINT NOT NULL DEFAULT 0,
    cgst_paise BIGINT NOT NULL DEFAULT 0,
    sgst_paise BIGINT NOT NULL DEFAULT 0,
    igst_paise BIGINT NOT NULL DEFAULT 0,
    cess_paise BIGINT NOT NULL DEFAULT 0,
    line_total_paise BIGINT NOT NULL DEFAULT 0,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_line_items_invoice (company_id, invoice_id, sort_order),
    CONSTRAINT fk_line_items_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE,
    CONSTRAINT fk_line_items_invoice FOREIGN KEY (invoice_id) REFERENCES invoices (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS invoice_additional_charges (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    invoice_id VARCHAR(36) NOT NULL,
    label VARCHAR(160) NOT NULL,
    amount_paise BIGINT NOT NULL DEFAULT 0,
    gst_rate_percent INT NOT NULL DEFAULT 0,
    tax_paise BIGINT NOT NULL DEFAULT 0,
    total_paise BIGINT NOT NULL DEFAULT 0,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_charges_invoice (company_id, invoice_id),
    CONSTRAINT fk_charges_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE,
    CONSTRAINT fk_charges_invoice FOREIGN KEY (invoice_id) REFERENCES invoices (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS invoice_studio_meta (
    id VARCHAR(36) NOT NULL,
    invoice_id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    template_id VARCHAR(48) NOT NULL DEFAULT 'gst_professional',
    accent_color_hex VARCHAR(16) NOT NULL DEFAULT '#2563EB',
    page_size VARCHAR(32) NOT NULL DEFAULT 'A4 Portrait',
    pricing_mode VARCHAR(24) NOT NULL DEFAULT 'EXCLUSIVE',
    place_of_supply VARCHAR(80) NOT NULL DEFAULT '',
    po_number VARCHAR(80) NOT NULL DEFAULT '',
    reference_number VARCHAR(80) NOT NULL DEFAULT '',
    delivery_note VARCHAR(120) NOT NULL DEFAULT '',
    salesperson VARCHAR(120) NOT NULL DEFAULT '',
    reverse_charge TINYINT(1) NOT NULL DEFAULT 0,
    invoice_discount_mode VARCHAR(16) NOT NULL DEFAULT 'FIXED',
    invoice_discount_value DOUBLE NOT NULL DEFAULT 0.0,
    auto_round_off TINYINT(1) NOT NULL DEFAULT 1,
    round_off_paise BIGINT NOT NULL DEFAULT 0,
    terms_and_conditions TEXT NULL,
    bank_account_id VARCHAR(36) NULL,
    watermark VARCHAR(32) NOT NULL DEFAULT 'NONE',
    revision_count INT NOT NULL DEFAULT 1,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uq_studio_meta_invoice (invoice_id),
    KEY idx_studio_meta_company (company_id),
    CONSTRAINT fk_studio_meta_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE,
    CONSTRAINT fk_studio_meta_invoice FOREIGN KEY (invoice_id) REFERENCES invoices (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS company_bank_accounts (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    account_holder_name VARCHAR(160) NOT NULL,
    bank_name VARCHAR(160) NOT NULL,
    branch VARCHAR(160) NOT NULL DEFAULT '',
    account_number VARCHAR(64) NOT NULL,
    ifsc_code VARCHAR(32) NOT NULL DEFAULT '',
    swift_code VARCHAR(32) NOT NULL DEFAULT '',
    upi_id VARCHAR(120) NOT NULL DEFAULT '',
    is_default TINYINT(1) NOT NULL DEFAULT 0,
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_bank_accounts_company (company_id),
    CONSTRAINT fk_bank_accounts_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS credit_debit_notes (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    invoice_id VARCHAR(36) NOT NULL,
    client_id VARCHAR(36) NOT NULL,
    note_type VARCHAR(24) NOT NULL DEFAULT 'Credit Note',
    note_number VARCHAR(64) NOT NULL,
    reason TEXT NULL,
    subtotal_paise BIGINT NOT NULL DEFAULT 0,
    gst_rate_percent INT NOT NULL DEFAULT 18,
    tax_paise BIGINT NOT NULL DEFAULT 0,
    total_paise BIGINT NOT NULL DEFAULT 0,
    refund_reference VARCHAR(120) NOT NULL DEFAULT '',
    status VARCHAR(32) NOT NULL DEFAULT 'Applied',
    issue_date VARCHAR(32) NOT NULL DEFAULT '',
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_cdn_company_invoice (company_id, invoice_id),
    CONSTRAINT fk_cdn_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE,
    CONSTRAINT fk_cdn_invoice FOREIGN KEY (invoice_id) REFERENCES invoices (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS recurring_invoices (
    id VARCHAR(36) NOT NULL,
    company_id VARCHAR(36) NOT NULL,
    client_id VARCHAR(36) NOT NULL,
    title VARCHAR(200) NOT NULL,
    frequency VARCHAR(32) NOT NULL DEFAULT 'Monthly',
    start_date VARCHAR(32) NOT NULL DEFAULT '',
    end_date VARCHAR(32) NOT NULL DEFAULT '',
    next_run_date VARCHAR(32) NOT NULL DEFAULT '',
    amount_paise BIGINT NOT NULL DEFAULT 0,
    gst_rate_percent INT NOT NULL DEFAULT 18,
    gst_type VARCHAR(32) NOT NULL DEFAULT 'CGST+SGST',
    template_id VARCHAR(48) NOT NULL DEFAULT 'gst_professional',
    auto_issue TINYINT(1) NOT NULL DEFAULT 0,
    status VARCHAR(32) NOT NULL DEFAULT 'Active',
    generated_count INT NOT NULL DEFAULT 0,
    notes TEXT NULL,
    created_at BIGINT NOT NULL,
    updated_at BIGINT NOT NULL,
    PRIMARY KEY (id),
    KEY idx_recurring_company_status (company_id, status, next_run_date),
    CONSTRAINT fk_recurring_company FOREIGN KEY (company_id) REFERENCES companies (id) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

SET FOREIGN_KEY_CHECKS = 1;
