<?php
declare(strict_types=1);

namespace Apex;

use PDO;

final class CrudController
{
    public static function listCompanies(array $user): never
    {
        $pdo = Database::pdo();
        $role = (string) ($user['role'] ?? '');
        if ($role === 'Super Admin' || $role === 'Company Admin') {
            $stmt = $pdo->query('SELECT * FROM companies WHERE is_archived = 0 ORDER BY created_at DESC');
            $rows = $stmt->fetchAll();
        } else {
            $stmt = $pdo->prepare(
                "SELECT c.* FROM companies c
                 LEFT JOIN users u ON u.id = c.owner_user_id
                 WHERE c.is_archived = 0
                   AND (c.owner_user_id IS NULL OR c.owner_user_id = :uid OR u.role IN ('Super Admin', 'Company Admin'))
                 ORDER BY c.created_at DESC"
            );
            $stmt->execute([':uid' => (string) $user['id']]);
            $rows = $stmt->fetchAll();
        }
        Http::json(['ok' => true, 'data' => $rows]);
    }

    public static function createCompany(array $user, array $body): never
    {
        Auth::requirePermission($user, 'settings_manage');
        $name = trim((string) ($body['name'] ?? ''));
        if ($name === '') {
            Http::error('Company name is required.', 422, 'VALIDATION_ERROR');
        }

        $pdo = Database::pdo();
        $now = Http::nowMs();
        $id = isset($body['id']) && Http::isValidUuidOrId((string) $body['id'])
            ? (string) $body['id']
            : Http::uuidV4();

        $stmt = $pdo->prepare(
            'INSERT INTO companies (
                id, owner_user_id, name, brand_name, gstin, pan, email, phone,
                city, state, country, currency, financial_year, invoice_prefix,
                quotation_prefix, upi_id, default_payment_terms_days, is_archived, created_at, updated_at
             ) VALUES (
                :id, :owner_user_id, :name, :brand_name, :gstin, :pan, :email, :phone,
                :city, :state, :country, :currency, :financial_year, :invoice_prefix,
                :quotation_prefix, :upi_id, :default_payment_terms_days, 0, :created_at, :updated_at
             ) ON DUPLICATE KEY UPDATE
                name = VALUES(name), brand_name = VALUES(brand_name), gstin = VALUES(gstin),
                pan = VALUES(pan), email = VALUES(email), phone = VALUES(phone),
                city = VALUES(city), state = VALUES(state), country = VALUES(country),
                currency = VALUES(currency), financial_year = VALUES(financial_year),
                invoice_prefix = VALUES(invoice_prefix), quotation_prefix = VALUES(quotation_prefix),
                upi_id = VALUES(upi_id), default_payment_terms_days = VALUES(default_payment_terms_days),
                updated_at = VALUES(updated_at)'
        );
        $stmt->execute([
            ':id' => $id,
            ':owner_user_id' => (string) $user['id'],
            ':name' => $name,
            ':brand_name' => trim((string) ($body['brand_name'] ?? $body['brandName'] ?? $name)),
            ':gstin' => trim((string) ($body['gstin'] ?? '')),
            ':pan' => trim((string) ($body['pan'] ?? '')),
            ':email' => trim((string) ($body['email'] ?? '')),
            ':phone' => trim((string) ($body['phone'] ?? '')),
            ':city' => trim((string) ($body['city'] ?? 'Pune')),
            ':state' => trim((string) ($body['state'] ?? 'Maharashtra')),
            ':country' => trim((string) ($body['country'] ?? 'India')),
            ':currency' => trim((string) ($body['currency'] ?? 'INR')),
            ':financial_year' => trim((string) ($body['financial_year'] ?? $body['financialYear'] ?? '2026-27')),
            ':invoice_prefix' => trim((string) ($body['invoice_prefix'] ?? $body['invoicePrefix'] ?? 'APS/2026-27/')),
            ':quotation_prefix' => trim((string) ($body['quotation_prefix'] ?? $body['quotationPrefix'] ?? 'QTN/2026-27/')),
            ':upi_id' => trim((string) ($body['upi_id'] ?? $body['upiId'] ?? '')),
            ':default_payment_terms_days' => (int) ($body['default_payment_terms_days'] ?? $body['defaultPaymentTermsDays'] ?? 15),
            ':created_at' => $now,
            ':updated_at' => $now,
        ]);

        $sel = $pdo->prepare('SELECT * FROM companies WHERE id = :id');
        $sel->execute([':id' => $id]);
        Http::json(['ok' => true, 'data' => $sel->fetch()], 201);
    }

    public static function listResource(array $user, string $resource, string $companyId): never
    {
        $meta = SchemaRegistry::get($resource);
        if ($meta === null) {
            Http::error('Unknown API resource.', 404, 'NOT_FOUND');
        }
        Auth::requireCompanyAccess($user, $companyId);
        if ($meta['read_permission'] !== null) {
            Auth::requirePermission($user, (string) $meta['read_permission']);
        }

        $limit = max(1, min(500, (int) ($_GET['limit'] ?? 200)));
        $offset = max(0, (int) ($_GET['offset'] ?? 0));
        $orderCol = $meta['has_updated_at'] ? 'updated_at' : ($resource === 'activity-logs' ? 'timestamp' : 'id');
        $table = $meta['table'];

        $pdo = Database::pdo();
        $stmt = $pdo->prepare(
            "SELECT * FROM `{$table}` WHERE company_id = :cid ORDER BY `{$orderCol}` DESC LIMIT :lim OFFSET :off"
        );
        $stmt->bindValue(':cid', $companyId, PDO::PARAM_STR);
        $stmt->bindValue(':lim', $limit, PDO::PARAM_INT);
        $stmt->bindValue(':off', $offset, PDO::PARAM_INT);
        $stmt->execute();

        Http::json([
            'ok' => true,
            'resource' => $resource,
            'company_id' => $companyId,
            'count' => $stmt->rowCount(),
            'data' => $stmt->fetchAll(),
        ]);
    }

    public static function getResource(array $user, string $resource, string $companyId, string $id): never
    {
        $meta = SchemaRegistry::get($resource);
        if ($meta === null) {
            Http::error('Unknown API resource.', 404, 'NOT_FOUND');
        }
        Auth::requireCompanyAccess($user, $companyId);
        if ($meta['read_permission'] !== null) {
            Auth::requirePermission($user, (string) $meta['read_permission']);
        }
        if (!Http::isValidUuidOrId($id)) {
            Http::error('Invalid record ID.', 422, 'INVALID_ID');
        }

        $table = $meta['table'];
        $pdo = Database::pdo();
        $stmt = $pdo->prepare("SELECT * FROM `{$table}` WHERE id = :id AND company_id = :cid LIMIT 1");
        $stmt->execute([':id' => $id, ':cid' => $companyId]);
        $row = $stmt->fetch();
        if (!is_array($row)) {
            Http::error('Record not found.', 404, 'NOT_FOUND');
        }
        Http::json(['ok' => true, 'data' => $row]);
    }

    public static function upsertResource(array $user, string $resource, string $companyId, array $body, ?string $pathId = null): never
    {
        $meta = SchemaRegistry::get($resource);
        if ($meta === null) {
            Http::error('Unknown API resource.', 404, 'NOT_FOUND');
        }
        Auth::requireCompanyAccess($user, $companyId);
        Auth::requirePermission($user, (string) $meta['write_permission']);

        $id = $pathId ?? (string) ($body['id'] ?? '');
        if ($id === '') {
            $id = Http::uuidV4();
        } elseif (!Http::isValidUuidOrId($id)) {
            Http::error('Invalid record ID.', 422, 'INVALID_ID');
        }

        $pdo = Database::pdo();
        $saved = self::performUpsert($pdo, $meta, $companyId, $id, $body);
        Http::json(['ok' => true, 'data' => $saved], $pathId === null ? 201 : 200);
    }

    public static function deleteResource(array $user, string $resource, string $companyId, string $id): never
    {
        $meta = SchemaRegistry::get($resource);
        if ($meta === null) {
            Http::error('Unknown API resource.', 404, 'NOT_FOUND');
        }
        Auth::requireCompanyAccess($user, $companyId);
        Auth::requirePermission($user, (string) $meta['write_permission']);
        if (!Http::isValidUuidOrId($id)) {
            Http::error('Invalid record ID.', 422, 'INVALID_ID');
        }

        $pdo = Database::pdo();
        // Accounting integrity guard: block deleting invoices that already have recorded payments
        if ($resource === 'invoices') {
            $check = $pdo->prepare('SELECT paid_paise FROM invoices WHERE id = :id AND company_id = :cid LIMIT 1');
            $check->execute([':id' => $id, ':cid' => $companyId]);
            $paid = (int) ($check->fetchColumn() ?: 0);
            if ($paid > 0) {
                Http::error('Cannot delete an invoice with recorded payments. Issue a credit note instead.', 409, 'ACCOUNTING_GUARD');
            }
        }

        $table = $meta['table'];
        $stmt = $pdo->prepare("DELETE FROM `{$table}` WHERE id = :id AND company_id = :cid");
        $stmt->execute([':id' => $id, ':cid' => $companyId]);
        if ($stmt->rowCount() === 0) {
            Http::error('Record not found.', 404, 'NOT_FOUND');
        }

        self::writeAuditLog($pdo, $companyId, (string) $meta['module'], $id, "Deleted $resource record");
        Http::json(['ok' => true, 'deleted_id' => $id]);
    }

    /**
     * Reusable strictly-parameterized upsert helper shared by REST CRUD, Sync Push, and Backup Import.
     * Prevents cross-company ID collisions and supports strict-mode MySQL partial updates cleanly.
     * @param array<string, mixed> $meta
     * @param array<string, mixed> $rawBody
     * @return array<string, mixed>
     */
    public static function performUpsert(PDO $pdo, array $meta, string $companyId, string $id, array $rawBody): array
    {
        $table = (string) $meta['table'];

        // Normalize camelCase keys from Android JSON to snake_case MySQL columns
        $normalized = [];
        foreach ($rawBody as $k => $v) {
            $normalized[SchemaRegistry::camelToSnake((string) $k)] = $v;
        }

        // Check existing ownership to prevent cross-company primary-key collision
        $ownerCheck = $pdo->prepare("SELECT company_id FROM `{$table}` WHERE id = :id LIMIT 1");
        $ownerCheck->execute([':id' => $id]);
        $existingCompanyId = $ownerCheck->fetchColumn();
        if ($existingCompanyId !== false && (string) $existingCompanyId !== $companyId) {
            if ($pdo->inTransaction()) {
                $pdo->rollBack();
            }
            Http::error('Record ID belongs to a different company profile.', 409, 'COMPANY_SCOPE_CONFLICT');
        }

        // Accounting integrity guard on invoice cancellation
        if ($table === 'invoices' && isset($normalized['status']) && strcasecmp((string) $normalized['status'], 'Cancelled') === 0) {
            $existingPaidStmt = $pdo->prepare('SELECT paid_paise FROM invoices WHERE id = :id AND company_id = :cid LIMIT 1');
            $existingPaidStmt->execute([':id' => $id, ':cid' => $companyId]);
            $existingPaid = (int) ($existingPaidStmt->fetchColumn() ?: 0);
            if ($existingPaid > 0) {
                if ($pdo->inTransaction()) {
                    $pdo->rollBack();
                }
                Http::error('Cannot cancel an invoice with recorded payments.', 409, 'ACCOUNTING_GUARD');
            }
        }

        $now = Http::nowMs();
        $fieldValues = [];
        foreach ($meta['columns'] as $colName => $colType) {
            if (array_key_exists($colName, $normalized)) {
                $fieldValues[$colName] = SchemaRegistry::castValue($normalized[$colName], $colType);
            }
        }

        if ($existingCompanyId !== false) {
            // Existing record in same company -> clean parameterized UPDATE (supports partial PATCH/PUT in strict SQL mode)
            $setParts = [];
            $params = [':id' => $id, ':company_id' => $companyId];
            foreach ($fieldValues as $colName => $val) {
                $setParts[] = "`{$colName}` = :{$colName}";
                $params[':' . $colName] = $val;
            }
            if ($meta['has_updated_at']) {
                $setParts[] = '`updated_at` = :updated_at';
                $params[':updated_at'] = $now;
            }
            if ($setParts !== []) {
                $sql = "UPDATE `{$table}` SET " . implode(', ', $setParts) . ' WHERE id = :id AND company_id = :company_id';
                $stmt = $pdo->prepare($sql);
                $stmt->execute($params);
            }
        } else {
            // New record -> clean parameterized INSERT with required timestamp defaults
            $cols = ['id', 'company_id'];
            $params = [':id' => $id, ':company_id' => $companyId];
            foreach ($fieldValues as $colName => $val) {
                $cols[] = $colName;
                $params[':' . $colName] = $val;
            }
            if ($meta['has_created_at']) {
                $cols[] = 'created_at';
                $params[':created_at'] = isset($normalized['created_at']) ? (int) $normalized['created_at'] : $now;
            }
            if ($meta['has_updated_at']) {
                $cols[] = 'updated_at';
                $params[':updated_at'] = $now;
            }
            if ($table === 'incidents' && !in_array('detected_at', $cols, true)) {
                $cols[] = 'detected_at';
                $params[':detected_at'] = $now;
            }
            if ($table === 'deployments' && !in_array('deployed_at', $cols, true)) {
                $cols[] = 'deployed_at';
                $params[':deployed_at'] = $now;
            }
            if ($table === 'activity_logs' && !in_array('timestamp', $cols, true)) {
                $cols[] = 'timestamp';
                $params[':timestamp'] = $now;
            }

            $colSql = implode(', ', array_map(static fn (string $c): string => "`{$c}`", $cols));
            $valSql = implode(', ', array_map(static fn (string $c): string => ':' . $c, $cols));
            $sql = "INSERT INTO `{$table}` ({$colSql}) VALUES ({$valSql})";
            $stmt = $pdo->prepare($sql);
            $stmt->execute($params);
        }

        // Record audit log for business entity mutations (skip recursive log on activity_logs)
        if ($table !== 'activity_logs') {
            $titleCol = (string) $meta['title_column'];
            $entityTitle = (string) ($fieldValues[$titleCol] ?? $id);
            self::writeAuditLog($pdo, $companyId, (string) $meta['module'], $entityTitle, "Saved {$table} record");
        }

        $sel = $pdo->prepare("SELECT * FROM `{$table}` WHERE id = :id AND company_id = :cid LIMIT 1");
        $sel->execute([':id' => $id, ':cid' => $companyId]);
        $saved = $sel->fetch();
        return is_array($saved) ? $saved : ['id' => $id, 'company_id' => $companyId];
    }

    public static function writeAuditLog(PDO $pdo, string $companyId, string $module, string $entityTitle, string $summary): void
    {
        $stmt = $pdo->prepare(
            'INSERT INTO activity_logs (id, company_id, module, entity_title, action_summary, timestamp)
             VALUES (:id, :cid, :mod, :title, :summary, :ts)'
        );
        $stmt->execute([
            ':id' => Http::uuidV4(),
            ':cid' => $companyId,
            ':mod' => substr($module, 0, 60),
            ':title' => substr($entityTitle, 0, 200),
            ':summary' => substr($summary, 0, 500),
            ':ts' => Http::nowMs(),
        ]);
    }
}
