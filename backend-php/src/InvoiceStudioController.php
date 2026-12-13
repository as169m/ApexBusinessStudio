<?php
declare(strict_types=1);

namespace Apex;

use PDO;

/**
 * Server-authoritative Invoice Studio engine & workflow controller:
 * - Deterministic paise calculation (exclusive/inclusive, discounts, GST+Cess, round-off, Indian words)
 * - Atomic company-scoped invoice numbering (SELECT ... FOR UPDATE on company_sequences)
 * - Draft -> Issued lifecycle & one-click duplication
 * - 10 built-in template metadata catalog
 * - 5-bucket Receivables Aging & GST HSN/SAC summary reports
 */
final class InvoiceStudioController
{
    public static function listTemplates(): never
    {
        $templates = [
            ['id' => 'classic_corporate', 'name' => 'Classic Corporate', 'default_accent' => '#1E3A8A', 'style' => 'Traditional corporate grid'],
            ['id' => 'modern_minimal', 'name' => 'Modern Minimal', 'default_accent' => '#0F172A', 'style' => 'Airy minimal whitespace'],
            ['id' => 'executive_dark', 'name' => 'Executive Dark', 'default_accent' => '#D97706', 'style' => 'Deep navy header with gold highlights'],
            ['id' => 'gst_professional', 'name' => 'GST Professional', 'default_accent' => '#0369A1', 'style' => 'India GST tax invoice with HSN/SAC table'],
            ['id' => 'freelancer', 'name' => 'Freelancer', 'default_accent' => '#7C3AED', 'style' => 'Oversized title & UPI highlight'],
            ['id' => 'creative_studio', 'name' => 'Creative Studio', 'default_accent' => '#2563EB', 'style' => 'Asymmetric studio color block header'],
            ['id' => 'industrial', 'name' => 'Industrial', 'default_accent' => '#334155', 'style' => 'Structured bordered grid with PO & delivery note'],
            ['id' => 'elegant_premium', 'name' => 'Elegant Premium', 'default_accent' => '#B45309', 'style' => 'Refined serif black & gold rules'],
            ['id' => 'compact_business', 'name' => 'Compact Business', 'default_accent' => '#059669', 'style' => 'High-density layout for 20+ items'],
            ['id' => 'modern_blue', 'name' => 'Modern Blue', 'default_accent' => '#2563EB', 'style' => 'Fintech blue accent blocks & due badge'],
        ];
        Http::json(['ok' => true, 'templates' => $templates]);
    }

    /** @param array<string, mixed> $body */
    public static function calculateEndpoint(array $user, array $body): never
    {
        Auth::requirePermission($user, 'finance_read');
        $result = self::computeCalculation($body);
        Http::json(['ok' => true, 'calculation' => $result]);
    }

    /**
     * Server-authoritative invoice math matching Android's InvoiceStudioEngine.
     * @param array<string, mixed> $input
     * @return array<string, mixed>
     */
    public static function computeCalculation(array $input): array
    {
        $items = is_array($input['items'] ?? null) ? $input['items'] : [];
        $charges = is_array($input['charges'] ?? null) ? $input['charges'] : [];
        $pricingMode = strtoupper((string) ($input['pricing_mode'] ?? 'EXCLUSIVE'));
        $gstMode = strtoupper((string) ($input['gst_mode'] ?? 'CGST+SGST'));
        $invDiscMode = strtoupper((string) ($input['invoice_discount_mode'] ?? 'FIXED'));
        $invDiscVal = max(0.0, (float) ($input['invoice_discount_value'] ?? 0.0));
        $autoRound = filter_var($input['auto_round_off'] ?? true, FILTER_VALIDATE_BOOLEAN);
        $manualRound = (int) ($input['manual_round_off_paise'] ?? 0);
        $paidPaise = max(0, (int) ($input['paid_paise'] ?? 0));
        $creditsPaise = max(0, (int) ($input['applied_credits_paise'] ?? 0));
        $currency = (string) ($input['currency'] ?? 'INR');

        $isExempt = ($gstMode === 'EXEMPT' || $gstMode === 'NON-GST');
        $isIgst = ($gstMode === 'IGST');

        $staged = [];
        $grossSubtotal = 0;
        $itemDiscountsTotal = 0;
        $totalNetBeforeInvDisc = 0;

        foreach ($items as $idx => $raw) {
            if (!is_array($raw)) {
                continue;
            }
            $qty = max(0.0, (float) ($raw['quantity'] ?? 1.0));
            $unitPrice = max(0, (int) ($raw['unit_price_paise'] ?? 0));
            $gstRate = $isExempt ? 0 : max(0, min(28, (int) ($raw['gst_rate_percent'] ?? 18)));
            $cessRate = $isExempt ? 0.0 : max(0.0, min(100.0, (float) ($raw['cess_percent'] ?? 0.0)));
            $discMode = strtoupper((string) ($raw['discount_mode'] ?? 'PERCENT'));
            $discVal = max(0.0, (float) ($raw['discount_value'] ?? 0.0));

            $gross = (int) round($qty * $unitPrice);
            if ($discMode === 'PERCENT') {
                $pct = min(100.0, $discVal);
                $itemDisc = (int) round($gross * ($pct / 100.0));
            } else {
                $itemDisc = min($gross, (int) round($discVal * 100.0));
            }
            $netAfterItemDisc = max(0, $gross - $itemDisc);

            $grossSubtotal += $gross;
            $itemDiscountsTotal += $itemDisc;
            $totalNetBeforeInvDisc += $netAfterItemDisc;

            $staged[] = [
                'serial' => $idx + 1,
                'raw' => $raw,
                'gross' => $gross,
                'item_disc' => $itemDisc,
                'net_before_inv' => $netAfterItemDisc,
                'gst_rate' => $gstRate,
                'cess_rate' => $cessRate,
            ];
        }

        if ($invDiscMode === 'PERCENT') {
            $invoiceDiscountTotal = (int) round($totalNetBeforeInvDisc * (min(100.0, $invDiscVal) / 100.0));
        } else {
            $invoiceDiscountTotal = min($totalNetBeforeInvDisc, (int) round($invDiscVal * 100.0));
        }

        $computedItems = [];
        $hsnMap = [];
        $allocatedSum = 0;
        $totalTaxable = 0;
        $totalCgst = 0;
        $totalSgst = 0;
        $totalIgst = 0;
        $totalCess = 0;
        $itemCount = count($staged);

        foreach ($staged as $i => $row) {
            if ($invoiceDiscountTotal === 0 || $totalNetBeforeInvDisc === 0) {
                $alloc = 0;
            } elseif ($i === $itemCount - 1) {
                $alloc = max(0, $invoiceDiscountTotal - $allocatedSum);
            } else {
                $alloc = (int) round($invoiceDiscountTotal * ($row['net_before_inv'] / $totalNetBeforeInvDisc));
                $allocatedSum += $alloc;
            }
            $afterDisc = max(0, $row['net_before_inv'] - $alloc);
            $combinedRate = $row['gst_rate'] + $row['cess_rate'];

            if ($pricingMode === 'INCLUSIVE' && $combinedRate > 0.0) {
                $taxable = (int) round($afterDisc / (1.0 + ($combinedRate / 100.0)));
            } else {
                $taxable = $afterDisc;
            }

            if ($isExempt || $row['gst_rate'] === 0) {
                $cgst = 0; $sgst = 0; $igst = 0;
            } elseif ($isIgst) {
                $cgst = 0; $sgst = 0;
                $igst = (int) round($taxable * ($row['gst_rate'] / 100.0));
            } else {
                $totalGst = (int) round($taxable * ($row['gst_rate'] / 100.0));
                $cgst = intdiv($totalGst, 2);
                $sgst = $totalGst - $cgst;
                $igst = 0;
            }
            $cess = ($isExempt || $row['cess_rate'] <= 0.0) ? 0 : (int) round($taxable * ($row['cess_rate'] / 100.0));
            $lineTax = $cgst + $sgst + $igst + $cess;
            $lineTotal = $taxable + $lineTax;

            $totalTaxable += $taxable;
            $totalCgst += $cgst;
            $totalSgst += $sgst;
            $totalIgst += $igst;
            $totalCess += $cess;

            $hsn = trim((string) ($row['raw']['hsn_sac'] ?? '998314')) ?: '998314';
            $hsnKey = $hsn . '|' . $row['gst_rate'];
            if (!isset($hsnMap[$hsnKey])) {
                $hsnMap[$hsnKey] = [
                    'hsn_sac' => $hsn,
                    'gst_rate_percent' => $row['gst_rate'],
                    'taxable_paise' => 0,
                    'cgst_paise' => 0,
                    'sgst_paise' => 0,
                    'igst_paise' => 0,
                    'cess_paise' => 0,
                    'total_tax_paise' => 0,
                ];
            }
            $hsnMap[$hsnKey]['taxable_paise'] += $taxable;
            $hsnMap[$hsnKey]['cgst_paise'] += $cgst;
            $hsnMap[$hsnKey]['sgst_paise'] += $sgst;
            $hsnMap[$hsnKey]['igst_paise'] += $igst;
            $hsnMap[$hsnKey]['cess_paise'] += $cess;
            $hsnMap[$hsnKey]['total_tax_paise'] += $lineTax;

            $computedItems[] = [
                'serial' => $row['serial'],
                'item_name' => trim((string) ($row['raw']['item_name'] ?? 'Item')),
                'hsn_sac' => $hsn,
                'gross_paise' => $row['gross'],
                'item_discount_paise' => $row['item_disc'],
                'allocated_invoice_discount_paise' => $alloc,
                'taxable_paise' => $taxable,
                'cgst_paise' => $cgst,
                'sgst_paise' => $sgst,
                'igst_paise' => $igst,
                'cess_paise' => $cess,
                'line_total_paise' => $lineTotal,
            ];
        }

        $chargesTaxable = 0;
        $chargesTax = 0;
        $computedCharges = [];
        foreach ($charges as $ch) {
            if (!is_array($ch)) {
                continue;
            }
            $amt = max(0, (int) ($ch['amount_paise'] ?? 0));
            $rate = $isExempt ? 0 : max(0, min(28, (int) ($ch['gst_rate_percent'] ?? 0)));
            if ($rate === 0) {
                $cCgst = 0; $cSgst = 0; $cIgst = 0;
            } elseif ($isIgst) {
                $cCgst = 0; $cSgst = 0;
                $cIgst = (int) round($amt * ($rate / 100.0));
            } else {
                $t = (int) round($amt * ($rate / 100.0));
                $cCgst = intdiv($t, 2);
                $cSgst = $t - $cCgst;
                $cIgst = 0;
            }
            $cTax = $cCgst + $cSgst + $cIgst;
            $chargesTaxable += $amt;
            $chargesTax += $cTax;
            $totalTaxable += $amt;
            $totalCgst += $cCgst;
            $totalSgst += $cSgst;
            $totalIgst += $cIgst;

            $computedCharges[] = [
                'label' => trim((string) ($ch['label'] ?? 'Charge')),
                'amount_paise' => $amt,
                'gst_rate_percent' => $rate,
                'tax_paise' => $cTax,
                'total_paise' => $amt + $cTax,
            ];
        }

        $totalTax = $totalCgst + $totalSgst + $totalIgst + $totalCess;
        $beforeRound = $totalTaxable + $totalTax;
        if ($autoRound) {
            $rounded = (int) (round($beforeRound / 100.0) * 100);
            $roundOff = $rounded - $beforeRound;
        } else {
            $roundOff = max(-1000, min(1000, $manualRound));
        }
        $grandTotal = max(0, $beforeRound + $roundOff);
        $outstanding = max(0, $grandTotal - $paidPaise - $creditsPaise);

        return [
            'gross_subtotal_paise' => $grossSubtotal,
            'item_discounts_paise' => $itemDiscountsTotal,
            'invoice_discount_paise' => $invoiceDiscountTotal,
            'total_taxable_paise' => $totalTaxable,
            'total_cgst_paise' => $totalCgst,
            'total_sgst_paise' => $totalSgst,
            'total_igst_paise' => $totalIgst,
            'total_cess_paise' => $totalCess,
            'total_tax_paise' => $totalTax,
            'charges_taxable_paise' => $chargesTaxable,
            'charges_tax_paise' => $chargesTax,
            'round_off_paise' => $roundOff,
            'grand_total_paise' => $grandTotal,
            'outstanding_balance_paise' => $outstanding,
            'amount_in_words' => self::amountInWordsIndian($grandTotal, $currency),
            'items' => $computedItems,
            'charges' => $computedCharges,
            'tax_summary_by_hsn' => array_values($hsnMap),
        ];
    }

    /**
     * Atomically assigns an official sequential invoice number using SELECT ... FOR UPDATE
     * and transitions a Draft invoice to Issued.
     */
    public static function issueInvoice(array $user, string $companyId, string $invoiceId): never
    {
        Auth::requireCompanyAccess($user, $companyId);
        Auth::requirePermission($user, 'finance_write');
        if (!Http::isValidUuidOrId($invoiceId)) {
            Http::error('Invalid invoice ID.', 422, 'INVALID_ID');
        }

        $pdo = Database::pdo();
        $pdo->beginTransaction();
        try {
            $invStmt = $pdo->prepare('SELECT * FROM invoices WHERE id = :id AND company_id = :cid FOR UPDATE');
            $invStmt->execute([':id' => $invoiceId, ':cid' => $companyId]);
            $invoice = $invStmt->fetch();
            if (!is_array($invoice)) {
                $pdo->rollBack();
                Http::error('Invoice not found.', 404, 'NOT_FOUND');
            }
            if (strcasecmp((string) $invoice['status'], 'Draft') !== 0) {
                $pdo->rollBack();
                Http::json(['ok' => true, 'invoice' => $invoice, 'message' => 'Invoice is already issued.']);
            }

            $officialNumber = self::nextSequenceNumber($pdo, $companyId, 'INVOICE');
            $now = Http::nowMs();

            $upd = $pdo->prepare(
                "UPDATE invoices SET invoice_number = :num, status = 'Issued', updated_at = :now
                 WHERE id = :id AND company_id = :cid"
            );
            $upd->execute([':num' => $officialNumber, ':now' => $now, ':id' => $invoiceId, ':cid' => $companyId]);

            $metaUpd = $pdo->prepare(
                "UPDATE invoice_studio_meta SET watermark = 'NONE', updated_at = :now
                 WHERE invoice_id = :id AND company_id = :cid"
            );
            $metaUpd->execute([':now' => $now, ':id' => $invoiceId, ':cid' => $companyId]);

            CrudController::writeAuditLog($pdo, $companyId, 'Invoice Studio', $officialNumber, 'Issued draft invoice');
            $pdo->commit();

            $invoice['invoice_number'] = $officialNumber;
            $invoice['status'] = 'Issued';
            $invoice['updated_at'] = $now;
            Http::json(['ok' => true, 'invoice' => $invoice]);
        } catch (\Throwable $e) {
            if ($pdo->inTransaction()) {
                $pdo->rollBack();
            }
            throw $e;
        }
    }

    /**
     * Clones an existing invoice along with all its line items, additional charges, and studio metadata into a Draft.
     */
    public static function duplicateInvoice(array $user, string $companyId, string $invoiceId): never
    {
        Auth::requireCompanyAccess($user, $companyId);
        Auth::requirePermission($user, 'finance_write');
        if (!Http::isValidUuidOrId($invoiceId)) {
            Http::error('Invalid invoice ID.', 422, 'INVALID_ID');
        }

        $pdo = Database::pdo();
        $pdo->beginTransaction();
        try {
            $sel = $pdo->prepare('SELECT * FROM invoices WHERE id = :id AND company_id = :cid LIMIT 1');
            $sel->execute([':id' => $invoiceId, ':cid' => $companyId]);
            $orig = $sel->fetch();
            if (!is_array($orig)) {
                $pdo->rollBack();
                Http::error('Source invoice not found.', 404, 'NOT_FOUND');
            }

            $newId = Http::uuidV4();
            $now = Http::nowMs();
            $draftNum = 'DRAFT-' . substr(strtoupper(bin2hex(random_bytes(3))), 0, 6);

            $ins = $pdo->prepare(
                "INSERT INTO invoices (
                    id, company_id, client_id, project_id, invoice_number, invoice_type, sac_code,
                    subtotal_paise, gst_type, gst_rate_percent, cgst_paise, sgst_paise, igst_paise,
                    total_paise, paid_paise, status, issue_date, due_date, notes, created_at, updated_at
                 ) VALUES (
                    :id, :cid, :client_id, :project_id, :num, :itype, :sac,
                    :sub, :gtype, :grate, :cgst, :sgst, :igst,
                    :tot, 0, 'Draft', :idate, :ddate, :notes, :now, :now
                 )"
            );
            $ins->execute([
                ':id' => $newId,
                ':cid' => $companyId,
                ':client_id' => $orig['client_id'],
                ':project_id' => $orig['project_id'],
                ':num' => $draftNum,
                ':itype' => $orig['invoice_type'],
                ':sac' => $orig['sac_code'],
                ':sub' => $orig['subtotal_paise'],
                ':gtype' => $orig['gst_type'],
                ':grate' => $orig['gst_rate_percent'],
                ':cgst' => $orig['cgst_paise'],
                ':sgst' => $orig['sgst_paise'],
                ':igst' => $orig['igst_paise'],
                ':tot' => $orig['total_paise'],
                ':idate' => date('d M Y'),
                ':ddate' => $orig['due_date'],
                ':notes' => $orig['notes'],
                ':now' => $now,
            ]);

            $itemsStmt = $pdo->prepare('SELECT * FROM invoice_line_items WHERE invoice_id = :id AND company_id = :cid');
            $itemsStmt->execute([':id' => $invoiceId, ':cid' => $companyId]);
            foreach ($itemsStmt->fetchAll() as $line) {
                $liIns = $pdo->prepare(
                    'INSERT INTO invoice_line_items (
                        id, company_id, invoice_id, sort_order, item_name, description, hsn_sac,
                        quantity, unit, unit_price_paise, discount_mode, discount_value, gst_rate_percent,
                        cess_percent, taxable_paise, cgst_paise, sgst_paise, igst_paise, cess_paise,
                        line_total_paise, updated_at
                     ) VALUES (
                        :id, :cid, :inv_id, :so, :name, :desc, :hsn,
                        :qty, :unit, :price, :dm, :dv, :gst,
                        :cess, :taxable, :cgst, :sgst, :igst, :cess_p,
                        :ltot, :now
                     )'
                );
                $liIns->execute([
                    ':id' => Http::uuidV4(), ':cid' => $companyId, ':inv_id' => $newId,
                    ':so' => $line['sort_order'], ':name' => $line['item_name'], ':desc' => $line['description'],
                    ':hsn' => $line['hsn_sac'], ':qty' => $line['quantity'], ':unit' => $line['unit'],
                    ':price' => $line['unit_price_paise'], ':dm' => $line['discount_mode'], ':dv' => $line['discount_value'],
                    ':gst' => $line['gst_rate_percent'], ':cess' => $line['cess_percent'],
                    ':taxable' => $line['taxable_paise'], ':cgst' => $line['cgst_paise'], ':sgst' => $line['sgst_paise'],
                    ':igst' => $line['igst_paise'], ':cess_p' => $line['cess_paise'], ':ltot' => $line['line_total_paise'],
                    ':now' => $now,
                ]);
            }

            $chargesStmt = $pdo->prepare('SELECT * FROM invoice_additional_charges WHERE invoice_id = :id AND company_id = :cid');
            $chargesStmt->execute([':id' => $invoiceId, ':cid' => $companyId]);
            foreach ($chargesStmt->fetchAll() as $ch) {
                $chIns = $pdo->prepare(
                    'INSERT INTO invoice_additional_charges (
                        id, company_id, invoice_id, label, amount_paise, gst_rate_percent, tax_paise, total_paise, updated_at
                     ) VALUES (:id, :cid, :inv_id, :label, :amt, :gst, :tax, :tot, :now)'
                );
                $chIns->execute([
                    ':id' => Http::uuidV4(), ':cid' => $companyId, ':inv_id' => $newId,
                    ':label' => $ch['label'], ':amt' => $ch['amount_paise'], ':gst' => $ch['gst_rate_percent'],
                    ':tax' => $ch['tax_paise'], ':tot' => $ch['total_paise'], ':now' => $now,
                ]);
            }

            $metaSel = $pdo->prepare('SELECT * FROM invoice_studio_meta WHERE invoice_id = :id AND company_id = :cid LIMIT 1');
            $metaSel->execute([':id' => $invoiceId, ':cid' => $companyId]);
            $meta = $metaSel->fetch();
            if (is_array($meta)) {
                $mIns = $pdo->prepare(
                    "INSERT INTO invoice_studio_meta (
                        id, invoice_id, company_id, template_id, accent_color_hex, page_size, pricing_mode,
                        place_of_supply, po_number, reference_number, delivery_note, salesperson, reverse_charge,
                        invoice_discount_mode, invoice_discount_value, auto_round_off, round_off_paise,
                        terms_and_conditions, bank_account_id, watermark, revision_count, updated_at
                     ) VALUES (
                        :id, :inv_id, :cid, :tpl, :acc, :ps, :pm,
                        :pos, :po, :ref, :dn, :sp, :rc,
                        :idm, :idv, :aro, :rop,
                        :terms, :bank, 'DRAFT', 1, :now
                     )"
                );
                $mIns->execute([
                    ':id' => $newId, ':inv_id' => $newId, ':cid' => $companyId,
                    ':tpl' => $meta['template_id'], ':acc' => $meta['accent_color_hex'], ':ps' => $meta['page_size'],
                    ':pm' => $meta['pricing_mode'], ':pos' => $meta['place_of_supply'], ':po' => $meta['po_number'],
                    ':ref' => $meta['reference_number'], ':dn' => $meta['delivery_note'], ':sp' => $meta['salesperson'],
                    ':rc' => $meta['reverse_charge'], ':idm' => $meta['invoice_discount_mode'],
                    ':idv' => $meta['invoice_discount_value'], ':aro' => $meta['auto_round_off'],
                    ':rop' => $meta['round_off_paise'], ':terms' => $meta['terms_and_conditions'],
                    ':bank' => $meta['bank_account_id'], ':now' => $now,
                ]);
            }

            CrudController::writeAuditLog($pdo, $companyId, 'Invoice Studio', $draftNum, "Duplicated from {$orig['invoice_number']}");
            $pdo->commit();
            Http::json(['ok' => true, 'invoice_id' => $newId, 'invoice_number' => $draftNum, 'status' => 'Draft'], 201);
        } catch (\Throwable $e) {
            if ($pdo->inTransaction()) {
                $pdo->rollBack();
            }
            throw $e;
        }
    }

    public static function agingReport(array $user, string $companyId): never
    {
        Auth::requireCompanyAccess($user, $companyId);
        Auth::requirePermission($user, 'finance_read');

        $pdo = Database::pdo();
        $stmt = $pdo->prepare(
            "SELECT i.id, i.invoice_number, i.due_date, i.total_paise, i.paid_paise,
                    COALESCE((SELECT SUM(c.total_paise) FROM credit_debit_notes c
                              WHERE c.invoice_id = i.id AND c.note_type = 'Credit Note' AND c.status != 'Cancelled'), 0) AS credits_paise
             FROM invoices i
             WHERE i.company_id = :cid AND i.status NOT IN ('Draft', 'Cancelled')"
        );
        $stmt->execute([':cid' => $companyId]);

        $buckets = ['not_due' => 0, 'days_1_30' => 0, 'days_31_60' => 0, 'days_61_90' => 0, 'days_90_plus' => 0];
        $nowTs = time();
        foreach ($stmt->fetchAll() as $row) {
            $due = max(0, (int) $row['total_paise'] - (int) $row['paid_paise'] - (int) $row['credits_paise']);
            if ($due <= 0) {
                continue;
            }
            $dueTs = strtotime((string) $row['due_date']) ?: $nowTs;
            $daysOverdue = (int) floor(($nowTs - $dueTs) / 86400);
            if ($daysOverdue <= 0) {
                $buckets['not_due'] += $due;
            } elseif ($daysOverdue <= 30) {
                $buckets['days_1_30'] += $due;
            } elseif ($daysOverdue <= 60) {
                $buckets['days_31_60'] += $due;
            } elseif ($daysOverdue <= 90) {
                $buckets['days_61_90'] += $due;
            } else {
                $buckets['days_90_plus'] += $due;
            }
        }
        Http::json(['ok' => true, 'company_id' => $companyId, 'aging_paise' => $buckets]);
    }

    public static function gstHsnSummary(array $user, string $companyId): never
    {
        Auth::requireCompanyAccess($user, $companyId);
        Auth::requirePermission($user, 'finance_read');

        $pdo = Database::pdo();
        $stmt = $pdo->prepare(
            "SELECT li.hsn_sac, li.gst_rate_percent,
                    SUM(li.taxable_paise) AS taxable_paise,
                    SUM(li.cgst_paise) AS cgst_paise,
                    SUM(li.sgst_paise) AS sgst_paise,
                    SUM(li.igst_paise) AS igst_paise,
                    SUM(li.cess_paise) AS cess_paise
             FROM invoice_line_items li
             INNER JOIN invoices i ON i.id = li.invoice_id
             WHERE li.company_id = :cid AND i.status NOT IN ('Draft', 'Cancelled')
             GROUP BY li.hsn_sac, li.gst_rate_percent
             ORDER BY li.hsn_sac ASC, li.gst_rate_percent ASC"
        );
        $stmt->execute([':cid' => $companyId]);
        Http::json(['ok' => true, 'company_id' => $companyId, 'hsn_summary' => $stmt->fetchAll()]);
    }

    /**
     * Atomically increments and returns the next company-scoped sequence number inside an active transaction.
     */
    public static function nextSequenceNumber(PDO $pdo, string $companyId, string $docType = 'INVOICE'): string
    {
        $now = Http::nowMs();
        $seqStmt = $pdo->prepare(
            'SELECT prefix, last_number FROM company_sequences WHERE company_id = :cid AND doc_type = :dt FOR UPDATE'
        );
        $seqStmt->execute([':cid' => $companyId, ':dt' => $docType]);
        $row = $seqStmt->fetch();

        if (!is_array($row)) {
            $compStmt = $pdo->prepare('SELECT invoice_prefix FROM companies WHERE id = :cid LIMIT 1');
            $compStmt->execute([':cid' => $companyId]);
            $prefix = (string) ($compStmt->fetchColumn() ?: 'INV/2026-27/');
            $countStmt = $pdo->prepare("SELECT COUNT(*) FROM invoices WHERE company_id = :cid AND status != 'Draft'");
            $countStmt->execute([':cid' => $companyId]);
            $next = ((int) $countStmt->fetchColumn()) + 1;

            $ins = $pdo->prepare(
                'INSERT INTO company_sequences (company_id, doc_type, prefix, last_number, updated_at)
                 VALUES (:cid, :dt, :prefix, :num, :now)'
            );
            $ins->execute([':cid' => $companyId, ':dt' => $docType, ':prefix' => $prefix, ':num' => $next, ':now' => $now]);
            return $prefix . str_pad((string) $next, 4, '0', STR_PAD_LEFT);
        }

        $next = ((int) $row['last_number']) + 1;
        $upd = $pdo->prepare(
            'UPDATE company_sequences SET last_number = :num, updated_at = :now WHERE company_id = :cid AND doc_type = :dt'
        );
        $upd->execute([':num' => $next, ':now' => $now, ':cid' => $companyId, ':dt' => $docType]);
        return (string) $row['prefix'] . str_pad((string) $next, 4, '0', STR_PAD_LEFT);
    }

    public static function amountInWordsIndian(int $paise, string $currency = 'INR'): string
    {
        $abs = abs($paise);
        $major = intdiv($abs, 100);
        $minor = $abs % 100;
        $majorUnit = strtoupper($currency) === 'USD' ? 'Dollars' : (strtoupper($currency) === 'EUR' ? 'Euros' : 'Rupees');
        $minorUnit = strtoupper($currency) === 'INR' ? 'Paise' : 'Cents';

        $majorWords = $major === 0 ? 'Zero' : self::indianIntegerToWords($major);
        if ($minor > 0) {
            return "{$majorUnit} {$majorWords} and " . self::indianIntegerToWords($minor) . " {$minorUnit} Only";
        }
        return "{$majorUnit} {$majorWords} Only";
    }

    private static function indianIntegerToWords(int $n): string
    {
        $ones = ['', 'One', 'Two', 'Three', 'Four', 'Five', 'Six', 'Seven', 'Eight', 'Nine', 'Ten',
            'Eleven', 'Twelve', 'Thirteen', 'Fourteen', 'Fifteen', 'Sixteen', 'Seventeen', 'Eighteen', 'Nineteen'];
        $tens = ['', '', 'Twenty', 'Thirty', 'Forty', 'Fifty', 'Sixty', 'Seventy', 'Eighty', 'Ninety'];

        $twoDigits = static function (int $v) use ($ones, $tens): string {
            if ($v < 20) {
                return $ones[$v];
            }
            $t = $tens[intdiv($v, 10)];
            $o = $ones[$v % 10];
            return $o !== '' ? "{$t} {$o}" : $t;
        };

        $parts = [];
        $crore = intdiv($n, 10000000);
        if ($crore > 0) {
            $parts[] = self::indianIntegerToWords($crore) . ' Crore';
            $n %= 10000000;
        }
        $lakh = intdiv($n, 100000);
        if ($lakh > 0) {
            $parts[] = $twoDigits($lakh) . ' Lakh';
            $n %= 100000;
        }
        $thousand = intdiv($n, 1000);
        if ($thousand > 0) {
            $parts[] = $twoDigits($thousand) . ' Thousand';
            $n %= 1000;
        }
        $hundred = intdiv($n, 100);
        if ($hundred > 0) {
            $parts[] = $ones[$hundred] . ' Hundred';
            $n %= 100;
        }
        if ($n > 0) {
            $parts[] = $twoDigits($n);
        }
        return trim(implode(' ', $parts));
    }
}
