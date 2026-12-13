<?php
declare(strict_types=1);

namespace Apex;

use PDO;
use Throwable;

final class SyncBackupController
{
    /**
     * POST /api/v1/sync/push
     * Accepts offline queue mutations from the Android app and applies them idempotently inside a transaction.
     */
    public static function push(array $user, array $body): never
    {
        $companyId = trim((string) ($body['company_id'] ?? $body['companyId'] ?? ''));
        Auth::requireCompanyAccess($user, $companyId);

        $operations = $body['operations'] ?? [];
        if (!is_array($operations)) {
            Http::error('operations must be an array.', 422, 'VALIDATION_ERROR');
        }
        if (count($operations) > 250) {
            Http::error('Maximum 250 operations per sync batch.', 422, 'BATCH_TOO_LARGE');
        }

        $pdo = Database::pdo();
        $applied = 0;
        $skipped = 0;

        $pdo->beginTransaction();
        try {
            foreach ($operations as $op) {
                if (!is_array($op)) {
                    $skipped++;
                    continue;
                }
                $resource = trim((string) ($op['resource'] ?? ''));
                $action = strtoupper(trim((string) ($op['operation'] ?? 'UPSERT')));
                $meta = SchemaRegistry::get($resource);
                if ($meta === null) {
                    $skipped++;
                    continue;
                }
                Auth::requirePermission($user, (string) $meta['write_permission']);

                $recordId = trim((string) ($op['entity_id'] ?? $op['id'] ?? ''));
                if ($recordId === '') {
                    $recordId = Http::uuidV4();
                }
                if (!Http::isValidUuidOrId($recordId)) {
                    $skipped++;
                    continue;
                }

                if ($action === 'DELETE') {
                    if ($resource === 'invoices') {
                        $paidCheck = $pdo->prepare('SELECT paid_paise FROM invoices WHERE id = :id AND company_id = :cid LIMIT 1');
                        $paidCheck->execute([':id' => $recordId, ':cid' => $companyId]);
                        if ((int) ($paidCheck->fetchColumn() ?: 0) > 0) {
                            $skipped++;
                            continue;
                        }
                    }
                    $table = $meta['table'];
                    $del = $pdo->prepare("DELETE FROM `{$table}` WHERE id = :id AND company_id = :cid");
                    $del->execute([':id' => $recordId, ':cid' => $companyId]);
                    $applied++;
                } else {
                    $payload = is_array($op['data'] ?? null) ? $op['data'] : [];
                    CrudController::performUpsert($pdo, $meta, $companyId, $recordId, $payload);
                    $applied++;
                }
            }
            $pdo->commit();
        } catch (Throwable $e) {
            if ($pdo->inTransaction()) {
                $pdo->rollBack();
            }
            error_log('[ApexSyncPush] ' . $e->getMessage());
            Http::error('Sync push transaction failed.', 500, 'SYNC_FAILED');
        }

        Http::json([
            'ok' => true,
            'server_time_ms' => Http::nowMs(),
            'applied' => $applied,
            'skipped' => $skipped,
        ]);
    }

    /**
     * GET /api/v1/sync/pull?company_id=...&since=0
     * Returns delta records across all accessible tables modified after `since` (epoch ms).
     */
    public static function pull(array $user, string $companyId): never
    {
        Auth::requireCompanyAccess($user, $companyId);
        $since = max(0, (int) ($_GET['since'] ?? 0));
        $pdo = Database::pdo();
        $changes = [];

        foreach (SchemaRegistry::all() as $resource => $meta) {
            if ($meta['read_permission'] !== null && !in_array($meta['read_permission'], $user['permissions'], true)) {
                continue;
            }
            $table = $meta['table'];
            if ($meta['has_updated_at']) {
                $stmt = $pdo->prepare("SELECT * FROM `{$table}` WHERE company_id = :cid AND updated_at > :since ORDER BY updated_at ASC LIMIT 500");
                $stmt->execute([':cid' => $companyId, ':since' => $since]);
            } elseif ($resource === 'activity-logs') {
                $stmt = $pdo->prepare("SELECT * FROM `{$table}` WHERE company_id = :cid AND timestamp > :since ORDER BY timestamp ASC LIMIT 200");
                $stmt->execute([':cid' => $companyId, ':since' => $since]);
            } else {
                continue;
            }
            $rows = $stmt->fetchAll();
            if ($rows !== []) {
                $changes[$resource] = $rows;
            }
        }

        Http::json([
            'ok' => true,
            'company_id' => $companyId,
            'server_time_ms' => Http::nowMs(),
            'changes' => $changes,
        ]);
    }

    /**
     * POST /api/v1/backup/import?company_id=...
     * Directly imports an Apex Android schemaVersion 3 or 4 JSON backup into MySQL.
     */
    public static function importPortableBackup(array $user, string $companyId, array $body): never
    {
        Auth::requireCompanyAccess($user, $companyId);
        Auth::requirePermission($user, 'settings_manage');

        $version = (int) ($body['schemaVersion'] ?? 0);
        if ($version < 3 || $version > 4) {
            Http::error('Unsupported backup schemaVersion. Expected 3 or 4.', 422, 'INVALID_BACKUP');
        }

        $sectionMap = [
            'clients' => 'clients',
            'projects' => 'projects',
            'invoices' => 'invoices',
            'expenses' => 'expenses',
            'vendors' => 'vendors',
            'renewals' => 'renewals',
            'knowledgeArticles' => 'knowledge-articles',
        ];

        $pdo = Database::pdo();
        $importedCount = 0;

        $pdo->beginTransaction();
        try {
            foreach ($sectionMap as $jsonKey => $resource) {
                $items = $body[$jsonKey] ?? [];
                if (!is_array($items)) {
                    continue;
                }
                $meta = SchemaRegistry::get($resource);
                if ($meta === null) {
                    continue;
                }
                foreach ($items as $item) {
                    if (!is_array($item)) {
                        continue;
                    }
                    $id = trim((string) ($item['id'] ?? ''));
                    if ($id === '' || !Http::isValidUuidOrId($id)) {
                        $id = Http::uuidV4();
                    }
                    CrudController::performUpsert($pdo, $meta, $companyId, $id, $item);
                    $importedCount++;
                }
            }
            $pdo->commit();
        } catch (Throwable $e) {
            if ($pdo->inTransaction()) {
                $pdo->rollBack();
            }
            error_log('[ApexBackupImport] ' . $e->getMessage());
            Http::error('Workspace backup import failed.', 500, 'IMPORT_FAILED');
        }

        Http::json([
            'ok' => true,
            'company_id' => $companyId,
            'imported_records' => $importedCount,
        ]);
    }

    /**
     * GET /api/v1/backup/export?company_id=...
     * Exports a credential-free schemaVersion 4 JSON backup compatible with Apex Android's Import JSON feature.
     */
    public static function exportPortableBackup(array $user, string $companyId): never
    {
        Auth::requireCompanyAccess($user, $companyId);
        Auth::requirePermission($user, 'data_export');

        $pdo = Database::pdo();
        $compStmt = $pdo->prepare('SELECT id, name, brand_name, gstin, city, state, country, currency, financial_year, invoice_prefix, upi_id FROM companies WHERE id = :cid LIMIT 1');
        $compStmt->execute([':cid' => $companyId]);
        $company = $compStmt->fetch();

        $fetch = static function (string $table) use ($pdo, $companyId): array {
            $s = $pdo->prepare("SELECT * FROM `{$table}` WHERE company_id = :cid");
            $s->execute([':cid' => $companyId]);
            return $s->fetchAll();
        };

        $clients = array_map(static fn (array $r): array => [
            'id' => $r['id'],
            'companyName' => $r['company_name'],
            'contactPerson' => $r['contact_person'],
            'email' => $r['email'],
            'mobile' => $r['mobile'],
            'gstin' => $r['gstin'],
            'status' => $r['status'],
        ], $fetch('clients'));

        $projects = array_map(static fn (array $r): array => [
            'id' => $r['id'],
            'clientId' => $r['client_id'],
            'name' => $r['name'],
            'status' => $r['status'],
            'contractValuePaise' => (int) $r['contract_value_paise'],
            'techStack' => $r['tech_stack'],
        ], $fetch('projects'));

        $invoices = array_map(static fn (array $r): array => [
            'id' => $r['id'],
            'invoiceNumber' => $r['invoice_number'],
            'clientId' => $r['client_id'],
            'subtotalPaise' => (int) $r['subtotal_paise'],
            'cgstPaise' => (int) $r['cgst_paise'],
            'sgstPaise' => (int) $r['sgst_paise'],
            'igstPaise' => (int) $r['igst_paise'],
            'totalPaise' => (int) $r['total_paise'],
            'paidPaise' => (int) $r['paid_paise'],
            'status' => $r['status'],
            'issueDate' => $r['issue_date'],
            'dueDate' => $r['due_date'],
        ], $fetch('invoices'));

        $expenses = array_map(static fn (array $r): array => [
            'id' => $r['id'],
            'category' => $r['category'],
            'vendor' => $r['vendor'],
            'amountPaise' => (int) $r['amount_paise'],
            'taxPaise' => (int) $r['tax_paise'],
            'expenseDate' => $r['expense_date'],
            'isRecurring' => ((int) $r['is_recurring']) === 1,
        ], $fetch('expenses'));

        $vendors = array_map(static fn (array $r): array => [
            'id' => $r['id'],
            'name' => $r['name'],
            'serviceProvided' => $r['service_provided'],
            'contactInfo' => $r['contact_info'],
            'totalBilledPaise' => (int) $r['total_billed_paise'],
            'totalPaidPaise' => (int) $r['total_paid_paise'],
            'notes' => $r['notes'] ?? '',
        ], $fetch('vendors'));

        $renewals = array_map(static fn (array $r): array => [
            'id' => $r['id'],
            'itemName' => $r['item_name'],
            'category' => $r['category'],
            'provider' => $r['provider'],
            'amountPaise' => (int) $r['amount_paise'],
            'renewalDate' => $r['renewal_date'],
            'billingCycle' => $r['billing_cycle'],
            'status' => $r['status'],
        ], $fetch('renewals'));

        $knowledge = array_map(static fn (array $r): array => [
            'id' => $r['id'],
            'title' => $r['title'],
            'category' => $r['category'],
            'articleType' => $r['article_type'],
            'content' => $r['content'],
            'tags' => $r['tags'],
            'errorSignature' => $r['error_signature'],
        ], $fetch('knowledge_articles'));

        Http::json([
            'schemaVersion' => 4,
            'exportedAtUtc' => gmdate('Y-m-d\TH:i:s\Z'),
            'containsCredentials' => false,
            'company' => is_array($company) ? [
                'id' => $company['id'],
                'name' => $company['name'],
                'brandName' => $company['brand_name'],
                'gstin' => $company['gstin'],
                'city' => $company['city'],
                'state' => $company['state'],
                'country' => $company['country'],
                'currency' => $company['currency'],
                'financialYear' => $company['financial_year'],
                'invoicePrefix' => $company['invoice_prefix'],
                'upiId' => $company['upi_id'],
            ] : null,
            'clients' => $clients,
            'projects' => $projects,
            'invoices' => $invoices,
            'expenses' => $expenses,
            'vendors' => $vendors,
            'renewals' => $renewals,
            'knowledgeArticles' => $knowledge,
        ]);
    }

    /**
     * GET /api/v1/dashboard/summary?company_id=...
     * Authoritative SQL rollup of financial & operational KPIs.
     */
    public static function dashboardSummary(array $user, string $companyId): never
    {
        Auth::requireCompanyAccess($user, $companyId);
        Auth::requirePermission($user, 'finance_read');

        $pdo = Database::pdo();

        $inv = $pdo->prepare(
            "SELECT
                COALESCE(SUM(total_paise), 0) AS total_invoiced_paise,
                COALESCE(SUM(paid_paise), 0) AS cash_received_paise,
                COALESCE(SUM(GREATEST(total_paise - paid_paise, 0)), 0) AS outstanding_receivables_paise
             FROM invoices WHERE company_id = :cid AND status <> 'Cancelled'"
        );
        $inv->execute([':cid' => $companyId]);
        $invRow = $inv->fetch() ?: [];

        $exp = $pdo->prepare('SELECT COALESCE(SUM(amount_paise + tax_paise), 0) FROM expenses WHERE company_id = :cid');
        $exp->execute([':cid' => $companyId]);
        $totalExpenses = (int) $exp->fetchColumn();

        $scalar = static function (string $sql) use ($pdo, $companyId): int {
            $s = $pdo->prepare($sql);
            $s->execute([':cid' => $companyId]);
            return (int) $s->fetchColumn();
        };

        $cashReceived = (int) ($invRow['cash_received_paise'] ?? 0);

        Http::json([
            'ok' => true,
            'company_id' => $companyId,
            'metrics' => [
                'total_invoiced_paise' => (int) ($invRow['total_invoiced_paise'] ?? 0),
                'cash_received_paise' => $cashReceived,
                'outstanding_receivables_paise' => (int) ($invRow['outstanding_receivables_paise'] ?? 0),
                'total_expenses_paise' => $totalExpenses,
                'cash_surplus_paise' => $cashReceived - $totalExpenses,
                'total_clients' => $scalar('SELECT COUNT(*) FROM clients WHERE company_id = :cid'),
                'active_projects' => $scalar("SELECT COUNT(*) FROM projects WHERE company_id = :cid AND status NOT IN ('Completed', 'Archived')"),
                'open_tickets' => $scalar("SELECT COUNT(*) FROM support_tickets WHERE company_id = :cid AND status NOT IN ('Resolved', 'Closed')"),
                'open_incidents' => $scalar("SELECT COUNT(*) FROM incidents WHERE company_id = :cid AND status NOT IN ('Resolved', 'Closed')"),
                'monitors_total' => $scalar('SELECT COUNT(*) FROM monitors WHERE company_id = :cid'),
                'monitors_up' => $scalar("SELECT COUNT(*) FROM monitors WHERE company_id = :cid AND last_status = 'UP'"),
            ],
        ]);
    }
}
