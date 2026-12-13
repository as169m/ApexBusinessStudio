package com.example.core

import android.content.Context
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import com.example.data.local.ClientEntity
import com.example.data.local.CompanyBankAccountEntity
import com.example.data.local.CompanyEntity
import com.example.data.local.CreditDebitNoteEntity
import com.example.data.local.InvoiceEntity
import com.example.data.local.InvoiceStudioMetaEntity
import com.example.data.repository.formatInrFromPaise
import java.util.Locale

enum class InvoiceTemplateId(
    val id: String,
    val displayName: String,
    val tagline: String,
    val defaultAccentHex: String,
    val headerBgHex: String,
    val isDarkHeader: Boolean = false
) {
    CLASSIC_CORPORATE("classic_corporate", "Classic Corporate", "Traditional corporate grid with navy accents & bank footer", "#1E3A8A", "#FFFFFF", false),
    MODERN_MINIMAL("modern_minimal", "Modern Minimal", "Airy white layout, hairline dividers & bold grand total", "#0F172A", "#FFFFFF", false),
    EXECUTIVE_DARK("executive_dark", "Executive Dark", "Deep navy executive header with crisp gold/custom highlights", "#D97706", "#0B1120", true),
    GST_PROFESSIONAL("gst_professional", "GST Professional", "India tax invoice with HSN/SAC, Place of Supply & tax table", "#0369A1", "#F0F9FF", false),
    FREELANCER("freelancer", "Freelancer", "Oversized INVOICE title, clean service table & UPI highlight", "#7C3AED", "#FFFFFF", false),
    CREATIVE_STUDIO("creative_studio", "Creative Studio", "Asymmetric studio color block header & contemporary type", "#2563EB", "#2563EB", true),
    INDUSTRIAL("industrial", "Industrial", "Structured bordered grid with PO #, delivery note & qty cols", "#334155", "#F1F5F9", false),
    ELEGANT_PREMIUM("elegant_premium", "Elegant Premium", "Refined serif headings with black & gold luxury rules", "#B45309", "#111827", true),
    COMPACT_BUSINESS("compact_business", "Compact Business", "Space-efficient high-density table for 20+ line items", "#059669", "#ECFDF5", false),
    MODERN_BLUE("modern_blue", "Modern Blue", "Fintech blue accent blocks, billing/shipping & due highlight", "#2563EB", "#EFF6FF", false);

    companion object {
        fun fromId(id: String?): InvoiceTemplateId =
            entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: GST_PROFESSIONAL
    }
}

data class InvoiceTemplateOptions(
    val template: InvoiceTemplateId = InvoiceTemplateId.GST_PROFESSIONAL,
    val accentColorHex: String = "#2563EB",
    val pageSize: String = "A4 Portrait", // A4 Portrait | A4 Landscape | Letter
    val fontStyle: String = "Sans", // Sans | Serif | Mono
    val watermark: String = "NONE", // NONE | DRAFT | PAID | CANCELLED | CONFIDENTIAL
    val showHsnColumn: Boolean = true,
    val showBankDetails: Boolean = true,
    val showUpiBlock: Boolean = true,
    val showTaxSummary: Boolean = true,
    val showAmountInWords: Boolean = true,
    val showSignatureStamp: Boolean = true
)

object InvoiceStudioTemplateRenderer {

    private fun esc(raw: String?): String = ApexPdfPrintEngine.escapeHtml(raw.orEmpty())

    private fun safeHex(hex: String, fallback: String): String {
        val clean = hex.trim()
        return if (Regex("^#[0-9A-Fa-f]{6}$").matches(clean)) clean else fallback
    }

    fun buildStudioInvoiceHtml(
        invoice: InvoiceEntity,
        company: CompanyEntity?,
        client: ClientEntity?,
        calc: StudioInvoiceCalculation,
        meta: InvoiceStudioMetaEntity? = null,
        bankAccount: CompanyBankAccountEntity? = null,
        options: InvoiceTemplateOptions = InvoiceTemplateOptions()
    ): String {
        val tpl = options.template
        val accent = safeHex(options.accentColorHex, tpl.defaultAccentHex)
        val currency = company?.currency ?: "INR"
        val sellerName = esc(company?.name ?: "Apex Business Studio")
        val sellerBrand = esc(company?.brandName?.takeIf { it.isNotBlank() && it != company.name })
        val sellerAddress = esc(
            listOfNotNull(
                company?.city?.takeIf { it.isNotBlank() },
                company?.state?.takeIf { it.isNotBlank() },
                company?.country?.takeIf { it.isNotBlank() }
            ).joinToString(", ")
        )
        val sellerGstin = esc(company?.gstin)
        val sellerPan = esc(company?.pan)
        val sellerContact = esc(listOfNotNull(company?.email?.takeIf { it.isNotBlank() }, company?.phone?.takeIf { it.isNotBlank() }).joinToString(" • "))
        val upiId = (bankAccount?.upiId?.takeIf { it.isNotBlank() } ?: company?.upiId.orEmpty()).trim()

        val clientName = esc(client?.companyName ?: "Customer")
        val clientContact = esc(client?.contactPerson)
        val clientAddress = esc(client?.billingAddress)
        val clientEmail = esc(client?.email)
        val clientPhone = esc(client?.mobile)
        val clientGstin = esc(client?.gstin)

        val placeOfSupply = esc(meta?.placeOfSupply?.takeIf { it.isNotBlank() } ?: (company?.state ?: "Maharashtra"))
        val poNumber = esc(meta?.poNumber)
        val refNumber = esc(meta?.referenceNumber)
        val deliveryNote = esc(meta?.deliveryNote)
        val salesperson = esc(meta?.salesperson)
        val reverseCharge = meta?.reverseCharge == true
        val terms = esc(meta?.termsAndConditions?.takeIf { it.isNotBlank() }
            ?: "1. Payment due by ${invoice.dueDate}.\n2. Please quote invoice number ${invoice.invoiceNumber} on all remittance transfers.")

        val fontFamilyCss = when {
            tpl == InvoiceTemplateId.ELEGANT_PREMIUM || options.fontStyle == "Serif" ->
                "Georgia, 'Times New Roman', serif"
            options.fontStyle == "Mono" ->
                "'JetBrains Mono', ui-monospace, SFMono-Regular, Menlo, monospace"
            else -> "-apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif"
        }

        val pageSizeCss = when (options.pageSize) {
            "A4 Landscape" -> "A4 landscape"
            "Letter" -> "letter portrait"
            else -> "A4 portrait"
        }

        val densePad = if (tpl == InvoiceTemplateId.COMPACT_BUSINESS) "5px 6px" else "8px 9px"
        val baseFontSize = if (tpl == InvoiceTemplateId.COMPACT_BUSINESS) "11px" else "12.5px"

        val watermarkText = when {
            options.watermark.equals("NONE", ignoreCase = true) || options.watermark.isBlank() -> ""
            else -> esc(options.watermark.uppercase(Locale.US))
        }
        val watermarkHtml = if (watermarkText.isNotBlank()) {
            """<div class="watermark">$watermarkText</div>"""
        } else ""

        // Template-specific header block for genuine visual distinction
        val headerHtml = when (tpl) {
            InvoiceTemplateId.EXECUTIVE_DARK -> """
                <div class="hdr-dark" style="background:#0B1120;color:#F8FAFC;padding:20px 22px;border-radius:10px;border-bottom:4px solid $accent;display:flex;justify-content:space-between;align-items:flex-start;">
                  <div>
                    <div style="font-size:21px;font-weight:700;letter-spacing:0.02em;">$sellerName</div>
                    ${if (sellerBrand.isNotBlank()) """<div style="color:$accent;font-size:11px;font-weight:600;margin-top:2px;">$sellerBrand</div>""" else ""}
                    <div style="color:#CBD5E1;font-size:11px;margin-top:6px;">$sellerAddress</div>
                    ${if (sellerGstin.isNotBlank()) """<div style="color:#94A3B8;font-size:11px;">GSTIN: $sellerGstin</div>""" else ""}
                  </div>
                  <div style="text-align:right;">
                    <div style="font-size:18px;font-weight:700;color:$accent;letter-spacing:0.08em;">${esc(invoice.invoiceType.uppercase(Locale.US))}</div>
                    <div style="font-size:13px;font-weight:600;margin-top:6px;">${esc(invoice.invoiceNumber)}</div>
                    <div style="color:#CBD5E1;font-size:11px;margin-top:3px;">Date: ${esc(invoice.issueDate)} • Due: ${esc(invoice.dueDate)}</div>
                    <div style="display:inline-block;margin-top:6px;padding:2px 8px;border-radius:999px;background:$accent;color:#0B1120;font-weight:700;font-size:10px;">${esc(invoice.status.uppercase(Locale.US))}</div>
                  </div>
                </div>
            """.trimIndent()

            InvoiceTemplateId.CREATIVE_STUDIO -> """
                <div style="display:flex;border-radius:12px;overflow:hidden;border:1px solid #E2E8F0;margin-bottom:16px;">
                  <div style="flex:1.25;background:$accent;color:#FFFFFF;padding:18px 20px;">
                    <div style="font-size:10px;text-transform:uppercase;letter-spacing:0.14em;opacity:0.85;">STUDIO BILLING</div>
                    <div style="font-size:22px;font-weight:800;margin-top:4px;">$sellerName</div>
                    <div style="font-size:11px;opacity:0.9;margin-top:6px;">$sellerAddress</div>
                    ${if (sellerGstin.isNotBlank()) """<div style="font-size:11px;opacity:0.9;">GSTIN: $sellerGstin</div>""" else ""}
                  </div>
                  <div style="flex:0.85;background:#F8FAFC;padding:18px 20px;text-align:right;">
                    <div style="font-size:15px;font-weight:800;color:#0F172A;">${esc(invoice.invoiceType)}</div>
                    <div style="font-size:14px;font-weight:700;color:$accent;margin-top:4px;">${esc(invoice.invoiceNumber)}</div>
                    <div class="meta">Issued: ${esc(invoice.issueDate)}</div>
                    <div class="meta">Due: ${esc(invoice.dueDate)}</div>
                    <div class="meta">Status: <strong>${esc(invoice.status)}</strong></div>
                  </div>
                </div>
            """.trimIndent()

            InvoiceTemplateId.FREELANCER -> """
                <div style="margin-bottom:18px;">
                  <div style="font-size:30px;font-weight:800;color:$accent;letter-spacing:-0.02em;line-height:1;">INVOICE</div>
                  <div style="display:flex;justify-content:space-between;align-items:flex-end;margin-top:10px;padding-bottom:12px;border-bottom:2px solid $accent;">
                    <div>
                      <div style="font-size:16px;font-weight:700;">$sellerName</div>
                      <div class="meta">$sellerContact</div>
                      <div class="meta">$sellerAddress ${if (sellerGstin.isNotBlank()) "• GSTIN: $sellerGstin" else ""}</div>
                    </div>
                    <div style="text-align:right;">
                      <div style="font-weight:700;font-size:13px;">${esc(invoice.invoiceNumber)}</div>
                      <div class="meta">Issued ${esc(invoice.issueDate)} • Due ${esc(invoice.dueDate)}</div>
                    </div>
                  </div>
                </div>
            """.trimIndent()

            InvoiceTemplateId.ELEGANT_PREMIUM -> """
                <div style="text-align:center;padding:18px 16px;background:#111827;color:#F9FAFB;border-bottom:3px double $accent;margin-bottom:18px;">
                  <div style="font-size:10px;letter-spacing:0.25em;color:$accent;text-transform:uppercase;">${esc(invoice.invoiceType)}</div>
                  <div style="font-size:24px;font-weight:700;margin-top:6px;letter-spacing:0.04em;">$sellerName</div>
                  <div style="font-size:11px;color:#D1D5DB;margin-top:4px;">$sellerAddress ${if (sellerGstin.isNotBlank()) " | GSTIN: $sellerGstin" else ""}</div>
                  <div style="margin-top:10px;font-size:12px;color:$accent;">${esc(invoice.invoiceNumber)} &nbsp;•&nbsp; Issued ${esc(invoice.issueDate)} &nbsp;•&nbsp; Due ${esc(invoice.dueDate)}</div>
                </div>
            """.trimIndent()

            InvoiceTemplateId.MODERN_MINIMAL -> """
                <div style="display:flex;justify-content:space-between;align-items:flex-start;padding-bottom:16px;margin-bottom:18px;border-bottom:1px solid #E2E8F0;">
                  <div>
                    <div style="font-size:20px;font-weight:600;color:#0F172A;">$sellerName</div>
                    <div class="meta">$sellerAddress</div>
                    ${if (sellerGstin.isNotBlank()) """<div class="meta">GSTIN $sellerGstin</div>""" else ""}
                  </div>
                  <div style="text-align:right;">
                    <div style="font-size:11px;text-transform:uppercase;letter-spacing:0.12em;color:#64748B;">${esc(invoice.invoiceType)}</div>
                    <div style="font-size:16px;font-weight:700;color:#0F172A;margin-top:2px;">${esc(invoice.invoiceNumber)}</div>
                    <div class="meta">${esc(invoice.issueDate)} → ${esc(invoice.dueDate)}</div>
                  </div>
                </div>
            """.trimIndent()

            InvoiceTemplateId.INDUSTRIAL -> """
                <div style="border:2px solid #1E293B;margin-bottom:14px;">
                  <div style="background:#1E293B;color:#FFFFFF;padding:8px 12px;display:flex;justify-content:space-between;font-weight:700;">
                    <span>${esc(invoice.invoiceType.uppercase(Locale.US))}</span>
                    <span>NO: ${esc(invoice.invoiceNumber)}</span>
                  </div>
                  <div style="padding:10px 12px;display:flex;justify-content:space-between;background:#F8FAFC;">
                    <div>
                      <div style="font-size:16px;font-weight:700;">$sellerName</div>
                      <div class="meta">$sellerAddress</div>
                      ${if (sellerGstin.isNotBlank()) """<div class="meta">GSTIN: $sellerGstin ${if (sellerPan.isNotBlank()) "| PAN: $sellerPan" else ""}</div>""" else ""}
                    </div>
                    <div style="text-align:right;font-size:11px;">
                      <div><strong>Invoice Date:</strong> ${esc(invoice.issueDate)}</div>
                      <div><strong>Due Date:</strong> ${esc(invoice.dueDate)}</div>
                      ${if (poNumber.isNotBlank()) """<div><strong>PO #:</strong> $poNumber</div>""" else ""}
                      ${if (deliveryNote.isNotBlank()) """<div><strong>Delivery Note:</strong> $deliveryNote</div>""" else ""}
                    </div>
                  </div>
                </div>
            """.trimIndent()

            InvoiceTemplateId.MODERN_BLUE -> """
                <div style="background:#EFF6FF;border-left:5px solid $accent;border-radius:8px;padding:16px 18px;display:flex;justify-content:space-between;margin-bottom:16px;">
                  <div>
                    <div style="font-size:20px;font-weight:800;color:#1E3A8A;">$sellerName</div>
                    <div class="meta">$sellerAddress</div>
                    ${if (sellerGstin.isNotBlank()) """<div class="meta">GSTIN: $sellerGstin</div>""" else ""}
                  </div>
                  <div style="text-align:right;">
                    <div style="font-size:15px;font-weight:800;color:$accent;">${esc(invoice.invoiceType.uppercase(Locale.US))}</div>
                    <div style="font-size:13px;font-weight:700;margin-top:4px;">${esc(invoice.invoiceNumber)}</div>
                    <div class="meta">Date: ${esc(invoice.issueDate)} | Due: ${esc(invoice.dueDate)}</div>
                  </div>
                </div>
            """.trimIndent()

            else -> """
                <div style="display:flex;justify-content:space-between;border-bottom:3px solid $accent;padding-bottom:12px;margin-bottom:16px;">
                  <div>
                    <div style="font-size:20px;font-weight:700;color:#0F172A;">$sellerName</div>
                    <div class="meta">$sellerAddress</div>
                    ${if (sellerGstin.isNotBlank()) """<div class="meta">GSTIN: <strong>$sellerGstin</strong> ${if (sellerPan.isNotBlank()) "• PAN: $sellerPan" else ""}</div>""" else ""}
                    ${if (sellerContact.isNotBlank()) """<div class="meta">$sellerContact</div>""" else ""}
                  </div>
                  <div style="text-align:right;">
                    <div style="font-size:17px;font-weight:800;color:$accent;">${esc(invoice.invoiceType.uppercase(Locale.US))}</div>
                    <div class="meta">Invoice #: <strong>${esc(invoice.invoiceNumber)}</strong></div>
                    <div class="meta">Issue Date: ${esc(invoice.issueDate)}</div>
                    <div class="meta">Due Date: ${esc(invoice.dueDate)}</div>
                    <div class="meta">Place of Supply: <strong>$placeOfSupply</strong></div>
                  </div>
                </div>
            """.trimIndent()
        }

        // Metadata bar (PO, Ref, Reverse Charge, Salesperson)
        val metaChips = buildList {
            if (placeOfSupply.isNotBlank()) add("Place of Supply: <strong>$placeOfSupply</strong>")
            if (poNumber.isNotBlank()) add("PO #: <strong>$poNumber</strong>")
            if (refNumber.isNotBlank()) add("Ref #: <strong>$refNumber</strong>")
            if (deliveryNote.isNotBlank()) add("Delivery Note: <strong>$deliveryNote</strong>")
            if (salesperson.isNotBlank()) add("Salesperson: <strong>$salesperson</strong>")
            if (reverseCharge) add("Reverse Charge: <strong>Yes</strong>")
        }
        val metaStripHtml = if (metaChips.isNotEmpty()) {
            """<div class="meta-strip">${metaChips.joinToString(" &nbsp;|&nbsp; ")}</div>"""
        } else ""

        // Line items table rows
        val hsnHead = if (options.showHsnColumn) "<th>HSN/SAC</th>" else ""
        val itemRowsHtml = if (calc.items.isEmpty()) {
            val cols = if (options.showHsnColumn) 8 else 7
            """<tr><td colspan="$cols">${esc(invoice.notes.ifBlank { "Professional Services" })}</td></tr>"""
        } else {
            calc.items.joinToString("\n") { row ->
                val qtyStr = if (row.input.quantity % 1.0 == 0.0) row.input.quantity.toInt().toString()
                else String.format(Locale.US, "%.2f", row.input.quantity)
                val descHtml = if (row.input.description.isNotBlank()) {
                    """<div class="item-desc">${esc(row.input.description)}</div>"""
                } else ""
                val hsnCell = if (options.showHsnColumn) """<td class="mono">${esc(row.input.hsnSac)}</td>""" else ""
                val taxPctLabel = if (row.input.cessPercent > 0.0) "${row.input.gstRatePercent}%+${row.input.cessPercent}%"
                else "${row.input.gstRatePercent}%"
                """
                <tr>
                  <td class="mono">${row.serialNumber}</td>
                  <td><strong>${esc(row.input.name)}</strong>$descHtml</td>
                  $hsnCell
                  <td class="num">$qtyStr ${esc(row.input.unit)}</td>
                  <td class="num">${esc(formatInrFromPaise(row.input.unitPricePaise, currency))}</td>
                  <td class="num">${if (row.itemDiscountPaise > 0L) "-${esc(formatInrFromPaise(row.itemDiscountPaise, currency))}" else "—"}</td>
                  <td class="num">$taxPctLabel</td>
                  <td class="num"><strong>${esc(formatInrFromPaise(row.lineTotalPaise, currency))}</strong></td>
                </tr>
                """.trimIndent()
            }
        }

        // Additional charges rows
        val chargesHtml = calc.charges.joinToString("\n") { ch ->
            val taxNote = if (ch.input.gstRatePercent > 0) " (incl. ${ch.input.gstRatePercent}% GST)" else ""
            """<tr><td>${esc(ch.input.label)}$taxNote</td><td class="num">${esc(formatInrFromPaise(ch.totalPaise, currency))}</td></tr>"""
        }

        // HSN / Rate grouped tax summary
        val taxSummaryHtml = if (options.showTaxSummary && calc.taxSummaryByHsn.isNotEmpty() && calc.totalTaxPaise > 0L) {
            val rows = calc.taxSummaryByHsn.joinToString("\n") { r ->
                """
                <tr>
                  <td class="mono">${esc(r.hsnSac)}</td>
                  <td class="num">${r.gstRatePercent}%</td>
                  <td class="num">${esc(formatInrFromPaise(r.taxablePaise, currency))}</td>
                  <td class="num">${esc(formatInrFromPaise(r.cgstPaise, currency))}</td>
                  <td class="num">${esc(formatInrFromPaise(r.sgstPaise, currency))}</td>
                  <td class="num">${esc(formatInrFromPaise(r.igstPaise, currency))}</td>
                  <td class="num"><strong>${esc(formatInrFromPaise(r.totalTaxPaise, currency))}</strong></td>
                </tr>
                """.trimIndent()
            }
            """
            <div class="section-title">Tax Summary (HSN / SAC Breakdown)</div>
            <table class="compact-tbl">
              <thead>
                <tr>
                  <th>HSN/SAC</th><th class="num">Rate</th><th class="num">Taxable</th>
                  <th class="num">CGST</th><th class="num">SGST/UTGST</th><th class="num">IGST</th><th class="num">Total Tax</th>
                </tr>
              </thead>
              <tbody>$rows</tbody>
            </table>
            """.trimIndent()
        } else ""

        // Amount in words
        val wordsHtml = if (options.showAmountInWords) {
            """<div class="words-box"><strong>Amount in Words:</strong> ${esc(calc.amountInWords)}</div>"""
        } else ""

        // Bank & UPI details
        val bankHtml = if (options.showBankDetails || options.showUpiBlock) {
            val bankLines = buildList {
                if (options.showBankDetails && bankAccount != null) {
                    add("<strong>Bank:</strong> ${esc(bankAccount.bankName)} (${esc(bankAccount.branch.ifBlank { "Main Branch" })})")
                    add("<strong>A/C Holder:</strong> ${esc(bankAccount.accountHolderName)}")
                    add("<strong>A/C #:</strong> <span class='mono'>${esc(bankAccount.accountNumber)}</span> &nbsp;|&nbsp; <strong>IFSC:</strong> <span class='mono'>${esc(bankAccount.ifscCode)}</span>")
                    if (bankAccount.swiftCode.isNotBlank()) add("<strong>SWIFT:</strong> <span class='mono'>${esc(bankAccount.swiftCode)}</span>")
                }
                if (options.showUpiBlock && upiId.isNotBlank()) {
                    add("<strong>UPI Pay ID:</strong> <span class='mono'>${esc(upiId)}</span> (Balance Due: ${esc(formatInrFromPaise(calc.outstandingBalancePaise, currency))})")
                }
            }
            if (bankLines.isNotEmpty()) {
                """
                <div class="box" style="margin-top:12px;">
                  <h4>Bank &amp; Payment Details</h4>
                  ${bankLines.joinToString("") { "<div class='meta'>$it</div>" }}
                </div>
                """.trimIndent()
            } else ""
        } else ""

        // Signature / Stamp footer
        val signatureHtml = if (options.showSignatureStamp) {
            """
            <div class="grid" style="margin-top:16px;">
              <div class="box" style="flex:1.4;">
                <h4>Notes &amp; Terms</h4>
                <div class="meta">${if (invoice.notes.isNotBlank()) "${esc(invoice.notes)}<br/>" else ""}${terms.replace("\n", "<br/>")}</div>
              </div>
              <div class="box" style="flex:0.8;text-align:center;">
                <h4>For $sellerName</h4>
                <div style="height:44px;"></div>
                <div style="border-top:1px dashed #94A3B8;padding-top:6px;font-size:11px;color:#475569;">Authorized Signatory &amp; Stamp</div>
              </div>
            </div>
            """.trimIndent()
        } else ""

        val tableHeadBg = when (tpl) {
            InvoiceTemplateId.MODERN_MINIMAL -> "#F1F5F9"
            InvoiceTemplateId.ELEGANT_PREMIUM -> "#111827"
            InvoiceTemplateId.INDUSTRIAL -> "#1E293B"
            else -> accent
        }
        val tableHeadText = if (tpl == InvoiceTemplateId.MODERN_MINIMAL) "#0F172A" else "#FFFFFF"

        return """
        <!DOCTYPE html>
        <html lang="en">
        <head>
          <meta charset="UTF-8" />
          <meta name="viewport" content="width=device-width, initial-scale=1.0" />
          <title>${esc(invoice.invoiceNumber)}</title>
          <style>
            @page { size: $pageSizeCss; margin: 14mm; }
            * { box-sizing: border-box; }
            body {
              font-family: $fontFamilyCss;
              color: #0F172A;
              margin: 18px;
              font-size: $baseFontSize;
              line-height: 1.42;
              background: #FFFFFF;
              position: relative;
            }
            .watermark {
              position: fixed;
              top: 38%;
              left: 50%;
              transform: translate(-50%, -50%) rotate(-32deg);
              font-size: 64px;
              font-weight: 800;
              color: rgba(100, 116, 139, 0.11);
              letter-spacing: 0.12em;
              pointer-events: none;
              z-index: 0;
            }
            .content { position: relative; z-index: 1; }
            .meta { color: #475569; font-size: 11px; margin-top: 2px; }
            .meta-strip {
              background: #F8FAFC;
              border: 1px solid #E2E8F0;
              border-radius: 6px;
              padding: 7px 10px;
              font-size: 11px;
              color: #334155;
              margin-bottom: 12px;
            }
            .grid { display: flex; justify-content: space-between; gap: 14px; margin-bottom: 14px; }
            .box { flex: 1; background: #F8FAFC; border: 1px solid #E2E8F0; border-radius: 7px; padding: 10px 12px; }
            .box h4 { margin: 0 0 5px 0; font-size: 10px; text-transform: uppercase; letter-spacing: 0.08em; color: #64748B; }
            .due-highlight {
              background: ${if (tpl == InvoiceTemplateId.MODERN_BLUE) accent else "#0F172A"};
              color: #FFFFFF;
              border-radius: 7px;
              padding: 10px 14px;
              text-align: right;
              min-width: 170px;
            }
            table { width: 100%; border-collapse: collapse; margin-top: 8px; }
            thead { display: table-header-group; }
            tr { page-break-inside: avoid; }
            th { background: $tableHeadBg; color: $tableHeadText; text-align: left; padding: $densePad; font-size: 11px; font-weight: 600; }
            td { padding: $densePad; border-bottom: 1px solid #E2E8F0; vertical-align: top; }
            .item-desc { color: #64748B; font-size: 10.5px; margin-top: 2px; }
            .num { text-align: right; font-family: ui-monospace, Menlo, monospace; white-space: nowrap; }
            .mono { font-family: ui-monospace, Menlo, monospace; }
            .totals-wrap { display: flex; justify-content: flex-end; margin-top: 12px; }
            .totals-table { width: 320px; margin-top: 0; }
            .totals-table td { padding: 5px 8px; border-bottom: 1px solid #F1F5F9; }
            .grand-row td { font-weight: 800; font-size: 14px; background: #F1F5F9; border-top: 2px solid $accent; color: #0F172A; }
            .balance-row td { font-weight: 700; color: ${if (calc.outstandingBalancePaise > 0) "#B45309" else "#15803D"}; }
            .section-title { font-size: 11px; font-weight: 700; text-transform: uppercase; letter-spacing: 0.06em; color: $accent; margin: 14px 0 4px 0; }
            .compact-tbl th, .compact-tbl td { padding: 5px 7px; font-size: 10.5px; }
            .words-box { margin-top: 10px; padding: 8px 10px; background: #F8FAFC; border-left: 3px solid $accent; font-size: 11.5px; }
            .footer { margin-top: 18px; padding-top: 8px; border-top: 1px solid #E2E8F0; text-align: center; font-size: 10px; color: #64748B; }
          </style>
        </head>
        <body>
          $watermarkHtml
          <div class="content">
            $headerHtml
            $metaStripHtml

            <div class="grid">
              <div class="box">
                <h4>Bill To</h4>
                <div style="font-size:14px;font-weight:700;">$clientName</div>
                ${if (clientContact.isNotBlank()) """<div class="meta">Attn: $clientContact</div>""" else ""}
                ${if (clientAddress.isNotBlank()) """<div class="meta">$clientAddress</div>""" else ""}
                ${if (clientEmail.isNotBlank() || clientPhone.isNotBlank()) """<div class="meta">${listOf(clientEmail, clientPhone).filter { it.isNotBlank() }.joinToString(" • ")}</div>""" else ""}
                ${if (clientGstin.isNotBlank()) """<div class="meta">GSTIN: <strong>$clientGstin</strong></div>""" else ""}
              </div>
              <div class="due-highlight">
                <div style="font-size:10px;text-transform:uppercase;letter-spacing:0.1em;opacity:0.85;">Balance Due</div>
                <div style="font-size:20px;font-weight:800;font-family:ui-monospace,monospace;margin-top:4px;">${esc(formatInrFromPaise(calc.outstandingBalancePaise, currency))}</div>
                <div style="font-size:10.5px;opacity:0.85;margin-top:4px;">Grand Total: ${esc(formatInrFromPaise(calc.grandTotalPaise, currency))}</div>
                <div style="font-size:10px;opacity:0.75;margin-top:2px;">Template: ${esc(tpl.displayName)}</div>
              </div>
            </div>

            <table>
              <thead>
                <tr>
                  <th style="width:28px;">#</th>
                  <th>Item &amp; Description</th>
                  $hsnHead
                  <th class="num">Qty</th>
                  <th class="num">Rate</th>
                  <th class="num">Disc</th>
                  <th class="num">Tax</th>
                  <th class="num">Amount</th>
                </tr>
              </thead>
              <tbody>
                $itemRowsHtml
              </tbody>
            </table>

            <div class="totals-wrap">
              <table class="totals-table">
                <tbody>
                  <tr><td>Taxable Value</td><td class="num">${esc(formatInrFromPaise(calc.totalTaxablePaise - calc.totalChargesTaxablePaise, currency))}</td></tr>
                  ${if (calc.invoiceDiscountPaise > 0L) """<tr><td>Invoice Discount</td><td class="num">-${esc(formatInrFromPaise(calc.invoiceDiscountPaise, currency))}</td></tr>""" else ""}
                  $chargesHtml
                  ${if (calc.totalCgstPaise > 0L) """<tr><td>CGST</td><td class="num">${esc(formatInrFromPaise(calc.totalCgstPaise, currency))}</td></tr>""" else ""}
                  ${if (calc.totalSgstPaise > 0L) """<tr><td>SGST / UTGST</td><td class="num">${esc(formatInrFromPaise(calc.totalSgstPaise, currency))}</td></tr>""" else ""}
                  ${if (calc.totalIgstPaise > 0L) """<tr><td>IGST</td><td class="num">${esc(formatInrFromPaise(calc.totalIgstPaise, currency))}</td></tr>""" else ""}
                  ${if (calc.totalCessPaise > 0L) """<tr><td>Cess</td><td class="num">${esc(formatInrFromPaise(calc.totalCessPaise, currency))}</td></tr>""" else ""}
                  ${if (calc.roundOffPaise != 0L) """<tr><td>Round-Off</td><td class="num">${if (calc.roundOffPaise > 0) "+" else ""}${esc(formatInrFromPaise(calc.roundOffPaise, currency))}</td></tr>""" else ""}
                  <tr class="grand-row"><td>Grand Total</td><td class="num">${esc(formatInrFromPaise(calc.grandTotalPaise, currency))}</td></tr>
                  ${if (calc.paidPaise > 0L) """<tr><td>Payments Received</td><td class="num">-${esc(formatInrFromPaise(calc.paidPaise, currency))}</td></tr>""" else ""}
                  ${if (calc.appliedCreditsPaise > 0L) """<tr><td>Credit Notes Applied</td><td class="num">-${esc(formatInrFromPaise(calc.appliedCreditsPaise, currency))}</td></tr>""" else ""}
                  <tr class="balance-row"><td>Balance Due</td><td class="num">${esc(formatInrFromPaise(calc.outstandingBalancePaise, currency))}</td></tr>
                </tbody>
              </table>
            </div>

            $wordsHtml
            $taxSummaryHtml
            $bankHtml
            $signatureHtml

            <div class="footer">
              $sellerName • Generated via Apex Invoice Studio • Template: ${esc(tpl.displayName)}
            </div>
          </div>
        </body>
        </html>
        """.trimIndent()
    }

    fun buildCreditDebitNoteHtml(
        note: CreditDebitNoteEntity,
        originalInvoice: InvoiceEntity?,
        company: CompanyEntity?,
        client: ClientEntity?
    ): String {
        val currency = company?.currency ?: "INR"
        val isCredit = note.noteType.equals("Credit Note", ignoreCase = true)
        val accent = if (isCredit) "#059669" else "#D97706"
        val sellerName = esc(company?.name ?: "Apex Business Studio")
        val clientName = esc(client?.companyName ?: "Customer")
        val words = InvoiceStudioEngine.amountInWordsIndian(note.totalPaise, currency)

        return """
        <!DOCTYPE html>
        <html lang="en">
        <head>
          <meta charset="UTF-8" />
          <title>${esc(note.noteNumber)}</title>
          <style>
            @page { size: A4 portrait; margin: 14mm; }
            body { font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif; color: #0F172A; margin: 20px; font-size: 13px; }
            .hdr { display: flex; justify-content: space-between; border-bottom: 3px solid $accent; padding-bottom: 12px; margin-bottom: 16px; }
            .box { background: #F8FAFC; border: 1px solid #E2E8F0; border-radius: 6px; padding: 12px; margin-bottom: 14px; }
            table { width: 100%; border-collapse: collapse; margin-top: 10px; }
            th { background: $accent; color: #FFF; padding: 8px 10px; text-align: left; }
            td { padding: 8px 10px; border-bottom: 1px solid #E2E8F0; }
            .num { text-align: right; font-family: monospace; }
          </style>
        </head>
        <body>
          <div class="hdr">
            <div>
              <div style="font-size:20px;font-weight:700;">$sellerName</div>
              ${if (!company?.gstin.isNullOrBlank()) "<div style='color:#475569;font-size:12px;'>GSTIN: ${esc(company?.gstin)}</div>" else ""}
            </div>
            <div style="text-align:right;">
              <div style="font-size:18px;font-weight:800;color:$accent;">${esc(note.noteType.uppercase(Locale.US))}</div>
              <div><strong>${esc(note.noteNumber)}</strong></div>
              <div style="color:#475569;font-size:12px;">Issue Date: ${esc(note.issueDate)} • Status: ${esc(note.status)}</div>
            </div>
          </div>
          <div class="box">
            <strong>Party:</strong> $clientName<br/>
            <strong>Original Invoice:</strong> ${esc(originalInvoice?.invoiceNumber ?: note.invoiceId)}<br/>
            <strong>Adjustment Reason:</strong> ${esc(note.reason.ifBlank { "Billing adjustment" })}
            ${if (note.refundReference.isNotBlank()) "<br/><strong>Refund Reference:</strong> ${esc(note.refundReference)}" else ""}
          </div>
          <table>
            <thead><tr><th>Description</th><th class="num">Amount</th></tr></thead>
            <tbody>
              <tr><td>Taxable Adjustment Value</td><td class="num">${esc(formatInrFromPaise(note.subtotalPaise, currency))}</td></tr>
              <tr><td>GST Adjustment (${note.gstRatePercent}%)</td><td class="num">${esc(formatInrFromPaise(note.taxPaise, currency))}</td></tr>
              <tr style="font-weight:700;background:#F1F5F9;"><td>Total ${esc(note.noteType)} Value</td><td class="num">${esc(formatInrFromPaise(note.totalPaise, currency))}</td></tr>
            </tbody>
          </table>
          <div class="box" style="margin-top:14px;"><strong>Amount in Words:</strong> ${esc(words)}</div>
        </body>
        </html>
        """.trimIndent()
    }

    fun printStudioInvoice(
        context: Context,
        invoice: InvoiceEntity,
        company: CompanyEntity?,
        client: ClientEntity?,
        calc: StudioInvoiceCalculation,
        meta: InvoiceStudioMetaEntity?,
        bankAccount: CompanyBankAccountEntity?,
        options: InvoiceTemplateOptions
    ) {
        val html = buildStudioInvoiceHtml(invoice, company, client, calc, meta, bankAccount, options)
        val jobName = InvoiceStudioEngine.sanitizePdfFilename(
            companyName = company?.name ?: "ApexStudio",
            invoiceNumber = invoice.invoiceNumber,
            clientName = client?.companyName ?: "Client"
        ).removeSuffix(".pdf")
        val mediaSize = when (options.pageSize) {
            "A4 Landscape" -> PrintAttributes.MediaSize.ISO_A4.asLandscape()
            "Letter" -> PrintAttributes.MediaSize.NA_LETTER
            else -> PrintAttributes.MediaSize.ISO_A4
        }
        launchPrint(context, jobName, html, mediaSize)
    }

    fun printCreditDebitNote(
        context: Context,
        note: CreditDebitNoteEntity,
        originalInvoice: InvoiceEntity?,
        company: CompanyEntity?,
        client: ClientEntity?
    ) {
        val html = buildCreditDebitNoteHtml(note, originalInvoice, company, client)
        val safeName = note.noteNumber.replace(Regex("[^A-Za-z0-9_-]"), "_")
        launchPrint(context, "Note_$safeName", html, PrintAttributes.MediaSize.ISO_A4)
    }

    private fun launchPrint(
        context: Context,
        jobName: String,
        html: String,
        mediaSize: PrintAttributes.MediaSize
    ) {
        val webView = WebView(context)
        webView.settings.javaScriptEnabled = false
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true
            override fun onPageFinished(view: WebView, url: String?) {
                val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return
                val adapter = view.createPrintDocumentAdapter(jobName)
                printManager.print(
                    jobName,
                    adapter,
                    PrintAttributes.Builder()
                        .setMediaSize(mediaSize)
                        .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                        .build()
                )
            }
        }
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
    }
}
