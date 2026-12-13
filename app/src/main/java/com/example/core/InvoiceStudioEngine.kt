package com.example.core

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale
import kotlin.math.abs

enum class InvoicePricingMode(val label: String) {
    EXCLUSIVE("Tax-Exclusive"),
    INCLUSIVE("Tax-Inclusive")
}

enum class DiscountMode(val label: String) {
    PERCENT("%"),
    FIXED("Fixed")
}

enum class InvoiceGstMode(val label: String) {
    CGST_SGST("CGST+SGST"),
    IGST("IGST"),
    UTGST_CGST("CGST+UTGST"),
    EXEMPT("Exempt")
}

data class StudioLineItemInput(
    val id: String = "",
    val name: String,
    val description: String = "",
    val hsnSac: String = "998314",
    val quantity: Double = 1.0,
    val unit: String = "Nos",
    val unitPricePaise: Long = 0L,
    val discountMode: DiscountMode = DiscountMode.PERCENT,
    val discountValue: Double = 0.0,
    val gstRatePercent: Int = 18,
    val cessPercent: Double = 0.0
)

data class ComputedLineItem(
    val serialNumber: Int,
    val input: StudioLineItemInput,
    val grossPaise: Long,
    val itemDiscountPaise: Long,
    val netBeforeInvoiceDiscountPaise: Long,
    val allocatedInvoiceDiscountPaise: Long,
    val taxablePaise: Long,
    val cgstPaise: Long,
    val sgstPaise: Long,
    val igstPaise: Long,
    val cessPaise: Long,
    val totalTaxPaise: Long,
    val lineTotalPaise: Long
)

data class StudioChargeInput(
    val id: String = "",
    val label: String,
    val amountPaise: Long,
    val gstRatePercent: Int = 0
)

data class ComputedCharge(
    val input: StudioChargeInput,
    val taxablePaise: Long,
    val cgstPaise: Long,
    val sgstPaise: Long,
    val igstPaise: Long,
    val totalTaxPaise: Long,
    val totalPaise: Long
)

data class HsnTaxSummaryRow(
    val hsnSac: String,
    val gstRatePercent: Int,
    val taxablePaise: Long,
    val cgstPaise: Long,
    val sgstPaise: Long,
    val igstPaise: Long,
    val cessPaise: Long,
    val totalTaxPaise: Long
)

data class StudioInvoiceCalculation(
    val items: List<ComputedLineItem>,
    val charges: List<ComputedCharge>,
    val grossSubtotalPaise: Long,
    val itemDiscountsPaise: Long,
    val invoiceDiscountPaise: Long,
    val totalTaxablePaise: Long,
    val totalCgstPaise: Long,
    val totalSgstPaise: Long,
    val totalIgstPaise: Long,
    val totalCessPaise: Long,
    val totalTaxPaise: Long,
    val totalChargesTaxablePaise: Long,
    val totalChargesTaxPaise: Long,
    val totalBeforeRoundOffPaise: Long,
    val roundOffPaise: Long,
    val grandTotalPaise: Long,
    val paidPaise: Long,
    val appliedCreditsPaise: Long,
    val outstandingBalancePaise: Long,
    val taxSummaryByHsn: List<HsnTaxSummaryRow>,
    val amountInWords: String
)

object InvoiceStudioEngine {

    val SUPPORTED_UNITS: List<String> = listOf(
        "Nos", "PCS", "Hour", "Day", "Month", "Job",
        "KG", "Gram", "Litre", "Meter", "Sq.Ft", "Sq.Mtr", "Run.Ft", "Box", "Set"
    )

    val CHARGE_PRESETS: List<String> = listOf(
        "Shipping Charges", "Packaging Charges", "Transportation",
        "Labour Charges", "Installation", "Handling Charges", "Custom Charge"
    )

    val INVOICE_TYPES: List<String> = listOf(
        "GST Tax Invoice", "Non-GST Invoice", "Bill of Supply",
        "Proforma Invoice", "Export Invoice"
    )

    val INDIAN_STATES: List<String> = listOf(
        "27 - Maharashtra", "29 - Karnataka", "07 - Delhi", "24 - Gujarat",
        "33 - Tamil Nadu", "36 - Telangana", "09 - Uttar Pradesh", "19 - West Bengal",
        "08 - Rajasthan", "32 - Kerala", "06 - Haryana", "03 - Punjab",
        "23 - Madhya Pradesh", "37 - Andhra Pradesh", "10 - Bihar", "21 - Odisha",
        "30 - Goa", "04 - Chandigarh (UT)", "34 - Puducherry (UT)", "96 - Export / Outside India"
    )

    private val HUNDRED = BigDecimal(100)
    private val TWO = BigDecimal(2)

    private fun bd(value: Long): BigDecimal = BigDecimal.valueOf(value)
    private fun bd(value: Double): BigDecimal = BigDecimal.valueOf(value)
    private fun roundPaise(value: BigDecimal): Long = value.setScale(0, RoundingMode.HALF_UP).toLong()

    /**
     * Decimal-safe 13-step Invoice Studio calculation engine supporting tax-inclusive & tax-exclusive
     * pricing, item-level & proportional invoice-level discounts, multi-rate GST + Cess, taxable
     * additional charges, automatic or manual round-off, payments, and credit notes.
     */
    fun calculate(
        lineItems: List<StudioLineItemInput>,
        additionalCharges: List<StudioChargeInput> = emptyList(),
        pricingMode: InvoicePricingMode = InvoicePricingMode.EXCLUSIVE,
        gstMode: InvoiceGstMode = InvoiceGstMode.CGST_SGST,
        invoiceDiscountMode: DiscountMode = DiscountMode.PERCENT,
        invoiceDiscountValue: Double = 0.0,
        autoRoundOff: Boolean = true,
        manualRoundOffPaise: Long = 0L,
        paidPaise: Long = 0L,
        appliedCreditsPaise: Long = 0L,
        currency: String = "INR"
    ): StudioInvoiceCalculation {
        val isExempt = gstMode == InvoiceGstMode.EXEMPT

        // Step 1-3: Gross, item discount, and net per line
        data class IntermediateLine(
            val index: Int,
            val input: StudioLineItemInput,
            val gross: BigDecimal,
            val itemDiscount: BigDecimal,
            val netAfterItemDiscount: BigDecimal
        )

        val intermediates = lineItems.mapIndexed { idx, item ->
            val safeQty = bd(item.quantity.coerceAtLeast(0.0))
            val safePrice = bd(item.unitPricePaise.coerceAtLeast(0L))
            val gross = safeQty.multiply(safePrice)
            val rawDisc = when (item.discountMode) {
                DiscountMode.PERCENT -> gross.multiply(bd(item.discountValue.coerceIn(0.0, 100.0)))
                    .divide(HUNDRED, 6, RoundingMode.HALF_UP)
                DiscountMode.FIXED -> bd(item.discountValue.coerceAtLeast(0.0)).multiply(HUNDRED)
            }
            val clampedDisc = rawDisc.min(gross).max(BigDecimal.ZERO)
            val net = gross.subtract(clampedDisc).max(BigDecimal.ZERO)
            IntermediateLine(idx, item, gross, clampedDisc, net)
        }

        val totalNetBeforeInvDiscount = intermediates.fold(BigDecimal.ZERO) { acc, l -> acc.add(l.netAfterItemDiscount) }

        // Step 4: Invoice-level discount allocated proportionately across items
        val totalInvDiscountBd = when (invoiceDiscountMode) {
            DiscountMode.PERCENT -> totalNetBeforeInvDiscount
                .multiply(bd(invoiceDiscountValue.coerceIn(0.0, 100.0)))
                .divide(HUNDRED, 6, RoundingMode.HALF_UP)
            DiscountMode.FIXED -> bd(invoiceDiscountValue.coerceAtLeast(0.0)).multiply(HUNDRED)
        }.min(totalNetBeforeInvDiscount).max(BigDecimal.ZERO)

        val totalInvDiscountPaise = roundPaise(totalInvDiscountBd)
        var remainingAllocatedPaise = totalInvDiscountPaise

        // Step 5-6: Taxable base & GST/Cess components per line
        val computedItems = intermediates.mapIndexed { idx, line ->
            val allocatedDiscPaise = if (totalNetBeforeInvDiscount.compareTo(BigDecimal.ZERO) <= 0 || totalInvDiscountPaise <= 0L) {
                0L
            } else if (idx == intermediates.lastIndex) {
                remainingAllocatedPaise.coerceAtLeast(0L)
            } else {
                val share = line.netAfterItemDiscount
                    .multiply(bd(totalInvDiscountPaise))
                    .divide(totalNetBeforeInvDiscount, 6, RoundingMode.HALF_UP)
                val rounded = roundPaise(share).coerceAtMost(remainingAllocatedPaise)
                remainingAllocatedPaise -= rounded
                rounded
            }

            val netAfterAllDiscounts = line.netAfterItemDiscount.subtract(bd(allocatedDiscPaise)).max(BigDecimal.ZERO)
            val effectiveGstRate = if (isExempt) 0 else line.input.gstRatePercent.coerceIn(0, 50)
            val effectiveCessRate = if (isExempt) 0.0 else line.input.cessPercent.coerceIn(0.0, 50.0)
            val combinedRateBd = bd(effectiveGstRate.toLong()).add(bd(effectiveCessRate))

            val taxableBd: BigDecimal
            val gstTaxBd: BigDecimal
            val cessTaxBd: BigDecimal

            if (combinedRateBd.compareTo(BigDecimal.ZERO) <= 0) {
                taxableBd = netAfterAllDiscounts
                gstTaxBd = BigDecimal.ZERO
                cessTaxBd = BigDecimal.ZERO
            } else if (pricingMode == InvoicePricingMode.INCLUSIVE) {
                val divisor = BigDecimal.ONE.add(combinedRateBd.divide(HUNDRED, 8, RoundingMode.HALF_UP))
                taxableBd = netAfterAllDiscounts.divide(divisor, 6, RoundingMode.HALF_UP)
                val totalLineTax = netAfterAllDiscounts.subtract(taxableBd)
                gstTaxBd = if (effectiveGstRate > 0) {
                    totalLineTax.multiply(bd(effectiveGstRate.toLong())).divide(combinedRateBd, 6, RoundingMode.HALF_UP)
                } else BigDecimal.ZERO
                cessTaxBd = totalLineTax.subtract(gstTaxBd).max(BigDecimal.ZERO)
            } else {
                taxableBd = netAfterAllDiscounts
                gstTaxBd = taxableBd.multiply(bd(effectiveGstRate.toLong())).divide(HUNDRED, 6, RoundingMode.HALF_UP)
                cessTaxBd = taxableBd.multiply(bd(effectiveCessRate)).divide(HUNDRED, 6, RoundingMode.HALF_UP)
            }

            val taxablePaise = roundPaise(taxableBd)
            val gstPaise = roundPaise(gstTaxBd)
            val cessPaise = roundPaise(cessTaxBd)
            val (cgst, sgst, igst) = splitGst(gstPaise, gstMode)
            val totalTax = cgst + sgst + igst + cessPaise
            val lineTotal = if (pricingMode == InvoicePricingMode.INCLUSIVE && combinedRateBd.compareTo(BigDecimal.ZERO) > 0) {
                roundPaise(netAfterAllDiscounts)
            } else {
                taxablePaise + totalTax
            }

            ComputedLineItem(
                serialNumber = idx + 1,
                input = line.input,
                grossPaise = roundPaise(line.gross),
                itemDiscountPaise = roundPaise(line.itemDiscount),
                netBeforeInvoiceDiscountPaise = roundPaise(line.netAfterItemDiscount),
                allocatedInvoiceDiscountPaise = allocatedDiscPaise,
                taxablePaise = taxablePaise,
                cgstPaise = cgst,
                sgstPaise = sgst,
                igstPaise = igst,
                cessPaise = cessPaise,
                totalTaxPaise = totalTax,
                lineTotalPaise = lineTotal
            )
        }

        // Step 7: Additional charges with configurable GST treatment
        val computedCharges = additionalCharges.map { charge ->
            val amount = charge.amountPaise.coerceAtLeast(0L)
            val rate = if (isExempt) 0 else charge.gstRatePercent.coerceIn(0, 50)
            val taxPaise = if (rate > 0) {
                roundPaise(bd(amount).multiply(bd(rate.toLong())).divide(HUNDRED, 6, RoundingMode.HALF_UP))
            } else 0L
            val (cgst, sgst, igst) = splitGst(taxPaise, gstMode)
            val totalTax = cgst + sgst + igst
            ComputedCharge(
                input = charge,
                taxablePaise = amount,
                cgstPaise = cgst,
                sgstPaise = sgst,
                igstPaise = igst,
                totalTaxPaise = totalTax,
                totalPaise = amount + totalTax
            )
        }

        val grossSubtotal = computedItems.sumOf { it.grossPaise }
        val itemDiscounts = computedItems.sumOf { it.itemDiscountPaise }
        val chargesTaxable = computedCharges.sumOf { it.taxablePaise }
        val chargesTax = computedCharges.sumOf { it.totalTaxPaise }

        val totalTaxable = computedItems.sumOf { it.taxablePaise } + chargesTaxable
        val totalCgst = computedItems.sumOf { it.cgstPaise } + computedCharges.sumOf { it.cgstPaise }
        val totalSgst = computedItems.sumOf { it.sgstPaise } + computedCharges.sumOf { it.sgstPaise }
        val totalIgst = computedItems.sumOf { it.igstPaise } + computedCharges.sumOf { it.igstPaise }
        val totalCess = computedItems.sumOf { it.cessPaise }
        val totalTax = totalCgst + totalSgst + totalIgst + totalCess

        // Step 8-10: Total before rounding, round-off, grand total
        val beforeRoundOff = computedItems.sumOf { it.lineTotalPaise } + computedCharges.sumOf { it.totalPaise }
        val roundOff = if (autoRoundOff) {
            val remainder = beforeRoundOff % 100L
            when {
                remainder == 0L -> 0L
                remainder >= 50L -> 100L - remainder
                else -> -remainder
            }
        } else {
            manualRoundOffPaise
        }
        val grandTotal = (beforeRoundOff + roundOff).coerceAtLeast(0L)

        // Step 11-13: Payments, applied credit notes, outstanding balance
        val safePaid = paidPaise.coerceAtLeast(0L)
        val safeCredits = appliedCreditsPaise.coerceAtLeast(0L)
        val outstanding = (grandTotal - safePaid - safeCredits).coerceAtLeast(0L)

        // Group tax summary by HSN/SAC + GST Rate
        val taxSummary = computedItems
            .groupBy { (it.input.hsnSac.ifBlank { "998314" }) to (if (isExempt) 0 else it.input.gstRatePercent) }
            .entries
            .sortedWith(compareBy({ it.key.first }, { it.key.second }))
            .map { (key, rows) ->
                HsnTaxSummaryRow(
                    hsnSac = key.first,
                    gstRatePercent = key.second,
                    taxablePaise = rows.sumOf { it.taxablePaise },
                    cgstPaise = rows.sumOf { it.cgstPaise },
                    sgstPaise = rows.sumOf { it.sgstPaise },
                    igstPaise = rows.sumOf { it.igstPaise },
                    cessPaise = rows.sumOf { it.cessPaise },
                    totalTaxPaise = rows.sumOf { it.totalTaxPaise }
                )
            }

        return StudioInvoiceCalculation(
            items = computedItems,
            charges = computedCharges,
            grossSubtotalPaise = grossSubtotal,
            itemDiscountsPaise = itemDiscounts,
            invoiceDiscountPaise = totalInvDiscountPaise,
            totalTaxablePaise = totalTaxable,
            totalCgstPaise = totalCgst,
            totalSgstPaise = totalSgst,
            totalIgstPaise = totalIgst,
            totalCessPaise = totalCess,
            totalTaxPaise = totalTax,
            totalChargesTaxablePaise = chargesTaxable,
            totalChargesTaxPaise = chargesTax,
            totalBeforeRoundOffPaise = beforeRoundOff,
            roundOffPaise = roundOff,
            grandTotalPaise = grandTotal,
            paidPaise = safePaid,
            appliedCreditsPaise = safeCredits,
            outstandingBalancePaise = outstanding,
            taxSummaryByHsn = taxSummary,
            amountInWords = amountInWordsIndian(grandTotal, currency)
        )
    }

    private fun splitGst(gstPaise: Long, mode: InvoiceGstMode): Triple<Long, Long, Long> {
        if (gstPaise <= 0L || mode == InvoiceGstMode.EXEMPT) return Triple(0L, 0L, 0L)
        return when (mode) {
            InvoiceGstMode.IGST -> Triple(0L, 0L, gstPaise)
            InvoiceGstMode.CGST_SGST, InvoiceGstMode.UTGST_CGST -> {
                val half = roundPaise(bd(gstPaise).divide(TWO, 6, RoundingMode.HALF_UP))
                Triple(half, gstPaise - half, 0L)
            }
            InvoiceGstMode.EXEMPT -> Triple(0L, 0L, 0L)
        }
    }

    /**
     * Converts paise to Indian numbering words (Crore / Lakh / Thousand / Hundred / Paise).
     * Example: 12545050L -> "Rupees One Lakh Twenty-Five Thousand Four Hundred Fifty and Fifty Paise Only"
     */
    fun amountInWordsIndian(amountPaise: Long, currency: String = "INR"): String {
        val safe = abs(amountPaise)
        val major = safe / 100L
        val minor = (safe % 100L).toInt()
        val (majorLabel, minorLabel) = when (currency.uppercase(Locale.US)) {
            "USD" -> "Dollars" to "Cents"
            "EUR" -> "Euros" to "Cents"
            "GBP" -> "Pounds" to "Pence"
            "AED" -> "Dirhams" to "Fils"
            else -> "Rupees" to "Paise"
        }

        if (major == 0L && minor == 0) return "$majorLabel Zero Only"
        val parts = mutableListOf<String>()
        if (major > 0L) {
            parts.add("$majorLabel ${numberToIndianWords(major)}")
        }
        if (minor > 0) {
            val prefix = if (parts.isNotEmpty()) "and " else ""
            parts.add("${prefix}${twoDigitWords(minor)} $minorLabel")
        }
        return parts.joinToString(" ") + " Only"
    }

    private fun numberToIndianWords(n: Long): String {
        if (n == 0L) return "Zero"
        val words = mutableListOf<String>()
        var rem = n
        val crores = rem / 10_000_000L
        if (crores > 0) {
            words.add("${numberToIndianWords(crores)} Crore")
            rem %= 10_000_000L
        }
        val lakhs = rem / 100_000L
        if (lakhs > 0) {
            words.add("${twoDigitWords(lakhs.toInt())} Lakh")
            rem %= 100_000L
        }
        val thousands = rem / 1_000L
        if (thousands > 0) {
            words.add("${twoDigitWords(thousands.toInt())} Thousand")
            rem %= 1_000L
        }
        val hundreds = rem / 100L
        if (hundreds > 0) {
            words.add("${ONES[hundreds.toInt()]} Hundred")
            rem %= 100L
        }
        if (rem > 0) {
            words.add(twoDigitWords(rem.toInt()))
        }
        return words.joinToString(" ")
    }

    private fun twoDigitWords(n: Int): String {
        return when {
            n < 20 -> ONES[n]
            n % 10 == 0 -> TENS[n / 10]
            else -> "${TENS[n / 10]}-${ONES[n % 10]}"
        }
    }

    private val ONES = arrayOf(
        "", "One", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine",
        "Ten", "Eleven", "Twelve", "Thirteen", "Fourteen", "Fifteen", "Sixteen",
        "Seventeen", "Eighteen", "Nineteen"
    )

    private val TENS = arrayOf(
        "", "", "Twenty", "Thirty", "Forty", "Fifty", "Sixty", "Seventy", "Eighty", "Ninety"
    )

    /** Validates 15-character Indian GSTIN syntax (StateCode + PAN + EntityCode + Z + Checksum). */
    fun isValidIndianGstin(gstin: String): Boolean {
        val clean = gstin.trim().uppercase(Locale.US)
        if (clean.isEmpty()) return true // Optional when non-GST
        return Regex("^[0-9]{2}[A-Z]{5}[0-9]{4}[A-Z][1-9A-Z]Z[0-9A-Z]$").matches(clean)
    }

    /** Produces safe filename: CompanyName_Invoice_INV-2026-001_CustomerName.pdf */
    fun sanitizePdfFilename(companyName: String, invoiceNumber: String, clientName: String): String {
        fun clean(raw: String, fallback: String): String =
            raw.trim()
                .replace(Regex("[^A-Za-z0-9\\-]+"), "_")
                .trim('_')
                .ifBlank { fallback }
                .take(36)
        val c = clean(companyName, "Company")
        val inv = clean(invoiceNumber, "INV")
        val cl = clean(clientName, "Client")
        return "${c}_Invoice_${inv}_${cl}.pdf"
    }

    /** Advances a dd-MM-yyyy date by the recurring invoice frequency. */
    fun advanceRecurringDate(dateStr: String, frequency: String): String {
        val fmt = SimpleDateFormat("dd-MM-yyyy", Locale.US).apply { isLenient = false }
        val parsed = runCatching { fmt.parse(dateStr.trim()) }.getOrNull() ?: return dateStr
        val cal = Calendar.getInstance(Locale.US).apply { time = parsed }
        when (frequency.trim().lowercase(Locale.US)) {
            "weekly" -> cal.add(Calendar.DAY_OF_YEAR, 7)
            "monthly" -> cal.add(Calendar.MONTH, 1)
            "quarterly" -> cal.add(Calendar.MONTH, 3)
            "half-yearly", "half yearly" -> cal.add(Calendar.MONTH, 6)
            "yearly", "annual" -> cal.add(Calendar.YEAR, 1)
            else -> cal.add(Calendar.MONTH, 1)
        }
        return fmt.format(cal.time)
    }

    /** Computes days overdue from dd-MM-yyyy due date; <=0 means not yet overdue. */
    fun daysOverdue(dueDateStr: String, nowMs: Long = System.currentTimeMillis()): Int {
        val fmt = SimpleDateFormat("dd-MM-yyyy", Locale.US).apply { isLenient = false }
        val dueMs = runCatching { fmt.parse(dueDateStr.trim())?.time }.getOrNull() ?: return 0
        if (dueMs >= nowMs) return 0
        return (((nowMs - dueMs) / (1000L * 60L * 60L * 24L)).toInt()).coerceAtLeast(1)
    }
}
