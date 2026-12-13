#!/usr/bin/env php
<?php
declare(strict_types=1);

/**
 * CLI-only Cron Job: Generates due recurring invoices and advances next_run_date.
 * Recommended crontab (daily at 02:00 AM):
 *   0 2 * * * /usr/bin/php /path/to/backend-php/cron/generate_recurring.php >> /var/log/apex_recurring.log 2>&1
 */
if (PHP_SAPI !== 'cli') {
    http_response_code(403);
    exit('CLI only.');
}

require_once __DIR__ . '/../src/Env.php';
require_once __DIR__ . '/../src/Http.php';
require_once __DIR__ . '/../src/Database.php';
require_once __DIR__ . '/../src/CrudController.php';
require_once __DIR__ . '/../src/InvoiceStudioController.php';

use Apex\CrudController;
use Apex\Database;
use Apex\Env;
use Apex\Http;
use Apex\InvoiceStudioController;

Env::load(__DIR__ . '/../.env');
date_default_timezone_set(Env::get('APP_TIMEZONE', 'Asia/Kolkata'));

$pdo = Database::pdo();
$todayTs = strtotime('today');
$now = Http::nowMs();

$stmt = $pdo->query("SELECT * FROM recurring_invoices WHERE status = 'Active'");
$schedules = $stmt->fetchAll();
$generated = 0;

foreach ($schedules as $sch) {
    $nextTs = strtotime((string) $sch['next_run_date']);
    if ($nextTs === false || $nextTs > $todayTs) {
        continue;
    }
    if (!empty($sch['end_date'])) {
        $endTs = strtotime((string) $sch['end_date']);
        if ($endTs !== false && $todayTs > $endTs) {
            continue;
        }
    }

    $pdo->beginTransaction();
    try {
        $cid = (string) $sch['company_id'];
        $autoIssue = (int) $sch['auto_issue'] === 1;
        $invId = Http::uuidV4();
        $invNum = $autoIssue
            ? InvoiceStudioController::nextSequenceNumber($pdo, $cid, 'INVOICE')
            : 'DRAFT-' . substr(strtoupper(bin2hex(random_bytes(3))), 0, 6);

        $calc = InvoiceStudioController::computeCalculation([
            'gst_mode' => (string) $sch['gst_type'],
            'items' => [[
                'item_name' => (string) $sch['title'],
                'hsn_sac' => '998314',
                'quantity' => 1.0,
                'unit_price_paise' => (int) $sch['amount_paise'],
                'gst_rate_percent' => (int) $sch['gst_rate_percent'],
            ]],
        ]);

        $ins = $pdo->prepare(
            'INSERT INTO invoices (
                id, company_id, client_id, invoice_number, invoice_type, sac_code,
                subtotal_paise, gst_type, gst_rate_percent, cgst_paise, sgst_paise, igst_paise,
                total_paise, paid_paise, status, issue_date, due_date, notes, created_at, updated_at
             ) VALUES (
                :id, :cid, :client_id, :num, :itype, :sac,
                :sub, :gtype, :grate, :cgst, :sgst, :igst,
                :tot, 0, :st, :idate, :ddate, :notes, :now, :now
             )'
        );
        $ins->execute([
            ':id' => $invId,
            ':cid' => $cid,
            ':client_id' => (string) $sch['client_id'],
            ':num' => $invNum,
            ':itype' => strcasecmp((string) $sch['gst_type'], 'Exempt') === 0 ? 'Non-GST Invoice' : 'GST Tax Invoice',
            ':sac' => '998314',
            ':sub' => $calc['total_taxable_paise'],
            ':gtype' => (string) $sch['gst_type'],
            ':grate' => (int) $sch['gst_rate_percent'],
            ':cgst' => $calc['total_cgst_paise'],
            ':sgst' => $calc['total_sgst_paise'],
            ':igst' => $calc['total_igst_paise'],
            ':tot' => $calc['grand_total_paise'],
            ':st' => $autoIssue ? 'Issued' : 'Draft',
            ':idate' => date('d M Y'),
            ':ddate' => date('d M Y', strtotime('+7 days')),
            ':notes' => (string) ($sch['notes'] ?? ''),
            ':now' => $now,
        ]);

        $li = $pdo->prepare(
            'INSERT INTO invoice_line_items (
                id, company_id, invoice_id, sort_order, item_name, description, hsn_sac,
                quantity, unit, unit_price_paise, discount_mode, discount_value, gst_rate_percent,
                cess_percent, taxable_paise, cgst_paise, sgst_paise, igst_paise, cess_paise,
                line_total_paise, updated_at
             ) VALUES (
                :id, :cid, :inv_id, 0, :name, :desc, :hsn,
                1.0, :unit, :price, :dm, 0.0, :gst,
                0.0, :taxable, :cgst, :sgst, :igst, 0, :ltot, :now
             )'
        );
        $li->execute([
            ':id' => Http::uuidV4(), ':cid' => $cid, ':inv_id' => $invId,
            ':name' => (string) $sch['title'],
            ':desc' => 'Recurring (' . $sch['frequency'] . ') • Cycle ' . (((int) $sch['generated_count']) + 1),
            ':hsn' => '998314', ':unit' => 'Month', ':price' => (int) $sch['amount_paise'],
            ':dm' => 'PERCENT', ':gst' => (int) $sch['gst_rate_percent'],
            ':taxable' => $calc['total_taxable_paise'], ':cgst' => $calc['total_cgst_paise'],
            ':sgst' => $calc['total_sgst_paise'], ':igst' => $calc['total_igst_paise'],
            ':ltot' => $calc['grand_total_paise'], ':now' => $now,
        ]);

        $meta = $pdo->prepare(
            'INSERT INTO invoice_studio_meta (
                id, invoice_id, company_id, template_id, watermark, updated_at
             ) VALUES (:id, :inv_id, :cid, :tpl, :wm, :now)'
        );
        $meta->execute([
            ':id' => $invId, ':inv_id' => $invId, ':cid' => $cid,
            ':tpl' => (string) $sch['template_id'], ':wm' => $autoIssue ? 'NONE' : 'DRAFT', ':now' => $now,
        ]);

        $freqMap = [
            'Weekly' => '+7 days',
            'Quarterly' => '+3 months',
            'Yearly' => '+1 year',
        ];
        $delta = $freqMap[(string) $sch['frequency']] ?? '+1 month';
        $nextRunDate = date('d M Y', strtotime($delta, $nextTs));

        $upd = $pdo->prepare(
            'UPDATE recurring_invoices SET next_run_date = :next, generated_count = generated_count + 1, updated_at = :now WHERE id = :id'
        );
        $upd->execute([':next' => $nextRunDate, ':now' => $now, ':id' => (string) $sch['id']]);

        CrudController::writeAuditLog($pdo, $cid, 'Invoice Studio', $invNum, 'Auto-generated from recurring schedule');
        $pdo->commit();
        $generated++;
        echo '[' . date('Y-m-d H:i:s') . "] Generated {$invNum} (next run: {$nextRunDate})\n";
    } catch (\Throwable $e) {
        if ($pdo->inTransaction()) {
            $pdo->rollBack();
        }
        fwrite(STDERR, '[ERROR] Schedule ' . $sch['id'] . ': ' . $e->getMessage() . "\n");
    }
}

echo '[' . date('Y-m-d H:i:s') . "] Done. Generated {$generated} recurring invoice(s).\n";
