<?php
declare(strict_types=1);

namespace Apex;

/**
 * Strict allowlist of all 35 company-scoped REST resources, their MySQL tables,
 * permitted columns with types, and RBAC write permissions.
 * Prevents any untrusted table or column name from ever reaching SQL.
 */
final class SchemaRegistry
{
    /**
     * @return array<string, array{
     *   table: string,
     *   module: string,
     *   write_permission: string,
     *   read_permission: ?string,
     *   has_created_at: bool,
     *   has_updated_at: bool,
     *   title_column: string,
     *   columns: array<string, string>
     * }>
     */
    public static function all(): array
    {
        return [
            'clients' => [
                'table' => 'clients',
                'module' => 'CRM',
                'write_permission' => 'crm_write',
                'read_permission' => null,
                'has_created_at' => true,
                'has_updated_at' => true,
                'title_column' => 'company_name',
                'columns' => [
                    'company_name' => 'string', 'contact_person' => 'string', 'client_type' => 'string',
                    'email' => 'string', 'mobile' => 'string', 'whatsapp' => 'string',
                    'website' => 'string', 'billing_address' => 'string', 'gstin' => 'string',
                    'industry' => 'string', 'lead_source' => 'string', 'status' => 'string',
                    'preferred_channel' => 'string', 'tags' => 'string', 'notes' => 'string',
                ],
            ],
            'client-contacts' => [
                'table' => 'client_contacts',
                'module' => 'CRM',
                'write_permission' => 'crm_write',
                'read_permission' => null,
                'has_created_at' => true,
                'has_updated_at' => true,
                'title_column' => 'full_name',
                'columns' => [
                    'client_id' => 'string', 'full_name' => 'string', 'designation' => 'string',
                    'email' => 'string', 'phone' => 'string', 'whatsapp' => 'string', 'is_primary' => 'bool',
                ],
            ],
            'leads' => [
                'table' => 'leads',
                'module' => 'CRM',
                'write_permission' => 'crm_write',
                'read_permission' => null,
                'has_created_at' => true,
                'has_updated_at' => true,
                'title_column' => 'name',
                'columns' => [
                    'name' => 'string', 'company_name' => 'string', 'contact_info' => 'string',
                    'requirement' => 'string', 'interested_service' => 'string', 'estimated_budget_paise' => 'int',
                    'probability_percent' => 'int', 'stage' => 'string', 'source' => 'string',
                    'priority' => 'string', 'next_follow_up_date' => 'string', 'notes' => 'string',
                    'converted_client_id' => 'nullable_string',
                ],
            ],
            'followups' => [
                'table' => 'followups',
                'module' => 'CRM',
                'write_permission' => 'crm_write',
                'read_permission' => null,
                'has_created_at' => true,
                'has_updated_at' => true,
                'title_column' => 'title',
                'columns' => [
                    'client_id' => 'nullable_string', 'lead_id' => 'nullable_string', 'project_id' => 'nullable_string',
                    'title' => 'string', 'due_date' => 'string', 'channel' => 'string',
                    'status' => 'string', 'notes' => 'string',
                ],
            ],
            'services' => [
                'table' => 'service_catalog',
                'module' => 'CRM',
                'write_permission' => 'crm_write',
                'read_permission' => null,
                'has_created_at' => false,
                'has_updated_at' => true,
                'title_column' => 'name',
                'columns' => [
                    'name' => 'string', 'category' => 'string', 'pricing_model' => 'string',
                    'default_rate_paise' => 'int', 'estimated_duration' => 'string', 'sac_code' => 'string',
                    'gst_rate_percent' => 'int', 'description' => 'string', 'deliverables' => 'string',
                ],
            ],
            'quotations' => [
                'table' => 'quotations',
                'module' => 'CRM',
                'write_permission' => 'crm_write',
                'read_permission' => 'finance_read',
                'has_created_at' => true,
                'has_updated_at' => true,
                'title_column' => 'quote_number',
                'columns' => [
                    'client_id' => 'string', 'quote_number' => 'string', 'title' => 'string',
                    'subtotal_paise' => 'int', 'discount_paise' => 'int', 'gst_rate_percent' => 'int',
                    'gst_amount_paise' => 'int', 'total_paise' => 'int', 'status' => 'string',
                    'valid_until' => 'string', 'version' => 'int', 'scope_summary' => 'string',
                ],
            ],
            'contracts' => [
                'table' => 'contracts',
                'module' => 'CRM',
                'write_permission' => 'crm_write',
                'read_permission' => 'finance_read',
                'has_created_at' => true,
                'has_updated_at' => true,
                'title_column' => 'contract_number',
                'columns' => [
                    'client_id' => 'string', 'project_id' => 'nullable_string', 'contract_number' => 'string',
                    'contract_type' => 'string', 'start_date' => 'string', 'end_date' => 'string',
                    'contract_value_paise' => 'int', 'billing_frequency' => 'string', 'included_support_hours' => 'int',
                    'renewal_policy' => 'string', 'status' => 'string', 'notes' => 'string',
                ],
            ],
            'communication-logs' => [
                'table' => 'communication_logs',
                'module' => 'CRM',
                'write_permission' => 'crm_write',
                'read_permission' => null,
                'has_created_at' => true,
                'has_updated_at' => true,
                'title_column' => 'summary',
                'columns' => [
                    'client_id' => 'string', 'project_id' => 'nullable_string', 'channel' => 'string',
                    'direction' => 'string', 'summary' => 'string', 'details' => 'string', 'next_action' => 'string',
                ],
            ],
            'projects' => [
                'table' => 'projects',
                'module' => 'Projects',
                'write_permission' => 'projects_write',
                'read_permission' => null,
                'has_created_at' => true,
                'has_updated_at' => true,
                'title_column' => 'name',
                'columns' => [
                    'client_id' => 'string', 'name' => 'string', 'project_type' => 'string',
                    'tech_stack' => 'string', 'status' => 'string', 'priority' => 'string',
                    'start_date' => 'string', 'target_date' => 'string', 'contract_value_paise' => 'int',
                    'estimated_cost_paise' => 'int', 'billing_model' => 'string', 'repository_url' => 'string',
                    'description' => 'string',
                ],
            ],
            'tasks' => [
                'table' => 'tasks',
                'module' => 'Projects',
                'write_permission' => 'projects_write',
                'read_permission' => null,
                'has_created_at' => true,
                'has_updated_at' => true,
                'title_column' => 'title',
                'columns' => [
                    'project_id' => 'string', 'title' => 'string', 'task_type' => 'string',
                    'kanban_column' => 'string', 'priority' => 'string', 'assignee' => 'string',
                    'estimated_hours' => 'float', 'actual_hours' => 'float', 'due_date' => 'string', 'notes' => 'string',
                ],
            ],
            'bugs' => [
                'table' => 'bugs',
                'module' => 'Projects',
                'write_permission' => 'projects_write',
                'read_permission' => null,
                'has_created_at' => true,
                'has_updated_at' => true,
                'title_column' => 'title',
                'columns' => [
                    'project_id' => 'string', 'title' => 'string', 'module_name' => 'string',
                    'severity' => 'string', 'status' => 'string', 'environment' => 'string',
                    'steps_to_reproduce' => 'string', 'assignee' => 'string',
                ],
            ],
            'milestones' => [
                'table' => 'milestones',
                'module' => 'Projects',
                'write_permission' => 'projects_write',
                'read_permission' => null,
                'has_created_at' => false,
                'has_updated_at' => true,
                'title_column' => 'title',
                'columns' => [
                    'project_id' => 'string', 'title' => 'string', 'target_date' => 'string',
                    'amount_paise' => 'int', 'client_approved' => 'bool', 'is_completed' => 'bool',
                    'billed_invoice_id' => 'nullable_string',
                ],
            ],
            'change-requests' => [
                'table' => 'change_requests',
                'module' => 'Projects',
                'write_permission' => 'projects_write',
                'read_permission' => null,
                'has_created_at' => true,
                'has_updated_at' => true,
                'title_column' => 'title',
                'columns' => [
                    'project_id' => 'string', 'title' => 'string', 'description' => 'string',
                    'additional_cost_paise' => 'int', 'extra_days' => 'int', 'status' => 'string',
                ],
            ],
            'timesheets' => [
                'table' => 'timesheets',
                'module' => 'Projects',
                'write_permission' => 'projects_write',
                'read_permission' => null,
                'has_created_at' => true,
                'has_updated_at' => true,
                'title_column' => 'work_category',
                'columns' => [
                    'project_id' => 'string', 'task_id' => 'nullable_string', 'work_category' => 'string',
                    'description' => 'string', 'duration_minutes' => 'int', 'is_billable' => 'bool', 'work_date' => 'string',
                ],
            ],
            'sprints' => [
                'table' => 'sprints',
                'module' => 'Projects',
                'write_permission' => 'projects_write',
                'read_permission' => null,
                'has_created_at' => true,
                'has_updated_at' => true,
                'title_column' => 'name',
                'columns' => [
                    'project_id' => 'string', 'name' => 'string', 'goal' => 'string',
                    'start_date' => 'string', 'end_date' => 'string', 'story_points_planned' => 'int',
                    'story_points_completed' => 'int', 'status' => 'string',
                ],
            ],
            'test-cases' => [
                'table' => 'test_cases',
                'module' => 'Projects',
                'write_permission' => 'projects_write',
                'read_permission' => null,
                'has_created_at' => false,
                'has_updated_at' => true,
                'title_column' => 'title',
                'columns' => [
                    'project_id' => 'string', 'title' => 'string', 'module_name' => 'string',
                    'expected_result' => 'string', 'status' => 'string', 'last_executed_by' => 'string',
                ],
            ],
            'invoices' => [
                'table' => 'invoices',
                'module' => 'Finance',
                'write_permission' => 'finance_write',
                'read_permission' => 'finance_read',
                'has_created_at' => true,
                'has_updated_at' => true,
                'title_column' => 'invoice_number',
                'columns' => [
                    'client_id' => 'string', 'project_id' => 'nullable_string', 'invoice_number' => 'string',
                    'invoice_type' => 'string', 'subtotal_paise' => 'int', 'gst_type' => 'string',
                    'gst_rate_percent' => 'int', 'cgst_paise' => 'int', 'sgst_paise' => 'int',
                    'igst_paise' => 'int', 'total_paise' => 'int', 'paid_paise' => 'int',
                    'status' => 'string', 'issue_date' => 'string', 'due_date' => 'string',
                    'sac_code' => 'string', 'notes' => 'string',
                ],
            ],
            'payments' => [
                'table' => 'payments',
                'module' => 'Finance',
                'write_permission' => 'finance_write',
                'read_permission' => 'finance_read',
                'has_created_at' => true,
                'has_updated_at' => true,
                'title_column' => 'reference_number',
                'columns' => [
                    'client_id' => 'string', 'invoice_id' => 'string', 'amount_paise' => 'int',
                    'method' => 'string', 'reference_number' => 'string', 'payment_date' => 'string', 'notes' => 'string',
                ],
            ],
            'expenses' => [
                'table' => 'expenses',
                'module' => 'Finance',
                'write_permission' => 'finance_write',
                'read_permission' => 'finance_read',
                'has_created_at' => true,
                'has_updated_at' => true,
                'title_column' => 'category',
                'columns' => [
                    'project_id' => 'nullable_string', 'client_id' => 'nullable_string', 'category' => 'string',
                    'vendor' => 'string', 'amount_paise' => 'int', 'tax_paise' => 'int',
                    'expense_date' => 'string', 'is_recurring' => 'bool', 'billing_cycle' => 'string',
                    'payment_method' => 'string', 'notes' => 'string',
                ],
            ],
            'vendors' => [
                'table' => 'vendors',
                'module' => 'Finance',
                'write_permission' => 'finance_write',
                'read_permission' => 'finance_read',
                'has_created_at' => true,
                'has_updated_at' => true,
                'title_column' => 'name',
                'columns' => [
                    'name' => 'string', 'service_provided' => 'string', 'contact_info' => 'string',
                    'total_billed_paise' => 'int', 'total_paid_paise' => 'int', 'notes' => 'string',
                ],
            ],
            'renewals' => [
                'table' => 'renewals',
                'module' => 'Finance',
                'write_permission' => 'finance_write',
                'read_permission' => 'finance_read',
                'has_created_at' => false,
                'has_updated_at' => true,
                'title_column' => 'item_name',
                'columns' => [
                    'client_id' => 'nullable_string', 'project_id' => 'nullable_string', 'item_name' => 'string',
                    'category' => 'string', 'provider' => 'string', 'amount_paise' => 'int',
                    'renewal_date' => 'string', 'billing_cycle' => 'string', 'auto_renew' => 'bool', 'status' => 'string',
                ],
            ],
            'servers' => [
                'table' => 'servers',
                'module' => 'Infrastructure',
                'write_permission' => 'infra_write',
                'read_permission' => null,
                'has_created_at' => false,
                'has_updated_at' => true,
                'title_column' => 'display_name',
                'columns' => [
                    'client_id' => 'nullable_string', 'project_id' => 'nullable_string', 'display_name' => 'string',
                    'hostname' => 'string', 'ip_address' => 'string', 'ssh_port' => 'int',
                    'provider' => 'string', 'os_name' => 'string', 'environment' => 'string',
                    'status' => 'string', 'notes' => 'string', 'last_checked_at' => 'nullable_int',
                ],
            ],
            'server-backups' => [
                'table' => 'server_backups',
                'module' => 'Infrastructure',
                'write_permission' => 'infra_write',
                'read_permission' => null,
                'has_created_at' => true,
                'has_updated_at' => true,
                'title_column' => 'backup_type',
                'columns' => [
                    'server_id' => 'string', 'backup_type' => 'string', 'destination' => 'string',
                    'size_mb' => 'float', 'checksum_sha256' => 'string', 'verification_status' => 'string',
                    'restore_tested' => 'bool', 'notes' => 'string',
                ],
            ],
            'monitors' => [
                'table' => 'monitors',
                'module' => 'Infrastructure',
                'write_permission' => 'infra_write',
                'read_permission' => null,
                'has_created_at' => false,
                'has_updated_at' => true,
                'title_column' => 'display_name',
                'columns' => [
                    'client_id' => 'nullable_string', 'project_id' => 'nullable_string', 'display_name' => 'string',
                    'url' => 'string', 'monitor_type' => 'string', 'interval_minutes' => 'int',
                    'expected_status_code' => 'int', 'last_status' => 'string', 'last_http_code' => 'nullable_int',
                    'last_response_time_ms' => 'nullable_int', 'last_checked_at' => 'nullable_int',
                    'ssl_days_remaining' => 'nullable_int', 'ssl_issuer' => 'nullable_string',
                    'last_error' => 'nullable_string', 'uptime_checks_total' => 'int', 'uptime_checks_passed' => 'int',
                ],
            ],
            'incidents' => [
                'table' => 'incidents',
                'module' => 'Infrastructure',
                'write_permission' => 'infra_write',
                'read_permission' => null,
                'has_created_at' => false,
                'has_updated_at' => true,
                'title_column' => 'title',
                'columns' => [
                    'monitor_id' => 'nullable_string', 'client_id' => 'nullable_string', 'project_id' => 'nullable_string',
                    'title' => 'string', 'severity' => 'string', 'status' => 'string',
                    'symptoms' => 'string', 'root_cause' => 'string', 'resolution_notes' => 'string',
                    'detected_at' => 'int', 'resolved_at' => 'nullable_int',
                ],
            ],
            'maintenance-windows' => [
                'table' => 'maintenance_windows',
                'module' => 'Infrastructure',
                'write_permission' => 'infra_write',
                'read_permission' => null,
                'has_created_at' => true,
                'has_updated_at' => true,
                'title_column' => 'title',
                'columns' => [
                    'monitor_id' => 'string', 'title' => 'string', 'start_window' => 'string',
                    'end_window' => 'string', 'reason' => 'string', 'suppress_alerts' => 'bool', 'status' => 'string',
                ],
            ],
            'deployments' => [
                'table' => 'deployments',
                'module' => 'Infrastructure',
                'write_permission' => 'infra_write',
                'read_permission' => null,
                'has_created_at' => false,
                'has_updated_at' => true,
                'title_column' => 'version_tag',
                'columns' => [
                    'project_id' => 'string', 'server_id' => 'nullable_string', 'environment' => 'string',
                    'branch' => 'string', 'version_tag' => 'string', 'backup_verified' => 'bool',
                    'rollback_version' => 'string', 'status' => 'string', 'notes' => 'string', 'deployed_at' => 'int',
                ],
            ],
            'code-files' => [
                'table' => 'code_files',
                'module' => 'Code Studio',
                'write_permission' => 'projects_write',
                'read_permission' => null,
                'has_created_at' => false,
                'has_updated_at' => true,
                'title_column' => 'file_name',
                'columns' => [
                    'project_id' => 'nullable_string', 'file_name' => 'string', 'folder_path' => 'string',
                    'language' => 'string', 'content' => 'string',
                ],
            ],
            'knowledge-articles' => [
                'table' => 'knowledge_articles',
                'module' => 'Knowledge Base',
                'write_permission' => 'projects_write',
                'read_permission' => null,
                'has_created_at' => false,
                'has_updated_at' => true,
                'title_column' => 'title',
                'columns' => [
                    'project_id' => 'nullable_string', 'client_id' => 'nullable_string', 'title' => 'string',
                    'category' => 'string', 'article_type' => 'string', 'content' => 'string',
                    'tags' => 'string', 'error_signature' => 'string', 'visibility' => 'string',
                ],
            ],
            'campaigns' => [
                'table' => 'marketing_campaigns',
                'module' => 'Marketing',
                'write_permission' => 'crm_write',
                'read_permission' => null,
                'has_created_at' => false,
                'has_updated_at' => true,
                'title_column' => 'name',
                'columns' => [
                    'name' => 'string', 'channel' => 'string', 'objective' => 'string',
                    'target_audience' => 'string', 'budget_paise' => 'int', 'actual_spend_paise' => 'int',
                    'leads_generated' => 'int', 'status' => 'string', 'start_date' => 'string', 'end_date' => 'string',
                ],
            ],
            'content-posts' => [
                'table' => 'content_posts',
                'module' => 'Marketing',
                'write_permission' => 'crm_write',
                'read_permission' => null,
                'has_created_at' => true,
                'has_updated_at' => true,
                'title_column' => 'title',
                'columns' => [
                    'campaign_id' => 'nullable_string', 'title' => 'string', 'platform' => 'string',
                    'content_type' => 'string', 'scheduled_date' => 'string', 'status' => 'string',
                    'caption' => 'string', 'hashtags' => 'string', 'cta' => 'string',
                ],
            ],
            'portfolio' => [
                'table' => 'portfolio_case_studies',
                'module' => 'Marketing',
                'write_permission' => 'crm_write',
                'read_permission' => null,
                'has_created_at' => true,
                'has_updated_at' => true,
                'title_column' => 'project_name',
                'columns' => [
                    'project_id' => 'nullable_string', 'project_name' => 'string', 'client_industry' => 'string',
                    'tech_stack' => 'string', 'summary' => 'string', 'outcome_metrics' => 'string',
                    'client_approved_for_public' => 'bool', 'published_status' => 'string',
                ],
            ],
            'support-tickets' => [
                'table' => 'support_tickets',
                'module' => 'Support',
                'write_permission' => 'crm_write',
                'read_permission' => null,
                'has_created_at' => true,
                'has_updated_at' => true,
                'title_column' => 'ticket_number',
                'columns' => [
                    'client_id' => 'string', 'project_id' => 'nullable_string', 'ticket_number' => 'string',
                    'subject' => 'string', 'description' => 'string', 'category' => 'string',
                    'priority' => 'string', 'status' => 'string', 'sla_hours' => 'int',
                ],
            ],
            'automations' => [
                'table' => 'automation_workflows',
                'module' => 'Automation',
                'write_permission' => 'settings_manage',
                'read_permission' => null,
                'has_created_at' => false,
                'has_updated_at' => true,
                'title_column' => 'name',
                'columns' => [
                    'name' => 'string', 'trigger_event' => 'string', 'action_summary' => 'string',
                    'is_enabled' => 'bool', 'requires_approval' => 'bool', 'execution_count' => 'int',
                    'last_run_summary' => 'string', 'last_run_at' => 'nullable_int',
                ],
            ],
            'activity-logs' => [
                'table' => 'activity_logs',
                'module' => 'Audit',
                'write_permission' => 'settings_manage',
                'read_permission' => null,
                'has_created_at' => false,
                'has_updated_at' => false,
                'title_column' => 'entity_title',
                'columns' => [
                    'module' => 'string', 'entity_title' => 'string', 'action_summary' => 'string', 'timestamp' => 'int',
                ],
            ],
        ];
    }

    /** @return ?array<string, mixed> */
    public static function get(string $resource): ?array
    {
        $all = self::all();
        return $all[$resource] ?? null;
    }

    public static function camelToSnake(string $key): string
    {
        return strtolower((string) preg_replace('/([a-z])([A-Z])/', '$1_$2', $key));
    }

    /** @param mixed $value */
    public static function castValue(mixed $value, string $type): mixed
    {
        return match ($type) {
            'int' => (int) $value,
            'nullable_int' => ($value === null || $value === '') ? null : (int) $value,
            'float' => (float) $value,
            'bool' => filter_var($value, FILTER_VALIDATE_BOOLEAN) ? 1 : 0,
            'nullable_string' => ($value === null || trim((string) $value) === '') ? null : trim((string) $value),
            default => trim((string) ($value ?? '')),
        };
    }
}
