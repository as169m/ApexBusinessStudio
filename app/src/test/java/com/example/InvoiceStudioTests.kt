package com.example

import com.example.core.*
import com.example.data.local.*
import org.junit.Assert.*
import org.junit.Test

class InvoiceStudioTests {

    @Test
    fun exclusiveCgstSgstWithItemDiscountAndTaxableCharge() {
        val items = listOf(
            StudioLineItemInput(
                name = "Android App Development",
                hsnSac = "998314",
                quantity = 2.0,
                unit = "Month",
                unitPricePaise = 5_000_000L, // ₹50,000 each -> ₹1,00,000 gross
                discountMode = DiscountMode.PERCENT,
                discountValue = 10.0, // ₹10,000 discount -> ₹90,000 taxable
                gstRatePercent = 18
            )
        )
        val charges = listOf(
            StudioChargeInput(label = "Cloud Setup", amountPaise = 1_000_000L, gstRatePercent = 18) // ₹10,000 + ₹1,800 GST
        )
        val calc = InvoiceStudioEngine.calculate(
            lineItems = items,
            additionalCharges = charges,
            pricingMode = InvoicePricingMode.EXCLUSIVE,
            gstMode = InvoiceGstMode.CGST_SGST,
            autoRoundOff = true,
            currency = "INR"
        )
        assertEquals(10_000_000L, calc.grossSubtotalPaise)
        assertEquals(1_000_000L, calc.itemDiscountsPaise)
        assertEquals(10_000_000L, calc.totalTaxablePaise) // ₹90,000 + ₹10,000
        assertEquals(900_000L, calc.totalCgstPaise) // 9%
        assertEquals(900_000L, calc.totalSgstPaise) // 9%
        assertEquals(0L, calc.totalIgstPaise)
        assertEquals(1_800_000L, calc.totalTaxPaise)
        assertEquals(11_800_000L, calc.grandTotalPaise) // ₹1,18,000.00
        assertTrue(calc.amountInWords.contains("One Lakh Eighteen Thousand"))
    }

    @Test
    fun taxInclusiveIgstBackCalculationMatchesGross() {
        val items = listOf(
            StudioLineItemInput(
                name = "Annual Retainer",
                hsnSac = "998315",
                quantity = 1.0,
                unit = "Job",
                unitPricePaise = 11_800_000L, // ₹1,18,000 inclusive of 18% GST -> ₹1,00,000 taxable + ₹18,000 IGST
                gstRatePercent = 18
            )
        )
        val calc = InvoiceStudioEngine.calculate(
            lineItems = items,
            pricingMode = InvoicePricingMode.INCLUSIVE,
            gstMode = InvoiceGstMode.IGST,
            autoRoundOff = true
        )
        assertEquals(10_000_000L, calc.totalTaxablePaise)
        assertEquals(1_800_000L, calc.totalIgstPaise)
        assertEquals(0L, calc.totalCgstPaise)
        assertEquals(11_800_000L, calc.grandTotalPaise)
    }

    @Test
    fun proportionalInvoiceLevelDiscountAndAppliedCredits() {
        val items = listOf(
            StudioLineItemInput(name = "Module A", hsnSac = "998314", quantity = 1.0, unitPricePaise = 6_000_000L, gstRatePercent = 18),
            StudioLineItemInput(name = "Module B", hsnSac = "998315", quantity = 1.0, unitPricePaise = 4_000_000L, gstRatePercent = 12)
        )
        val calc = InvoiceStudioEngine.calculate(
            lineItems = items,
            gstMode = InvoiceGstMode.IGST,
            invoiceDiscountMode = DiscountMode.FIXED,
            invoiceDiscountValue = 10_000.0, // ₹10,000 split 60/40 -> ₹6,000 & ₹4,000
            paidPaise = 5_000_000L,
            appliedCreditsPaise = 1_000_000L,
            autoRoundOff = true
        )
        assertEquals(1_000_000L, calc.invoiceDiscountPaise)
        assertEquals(9_000_000L, calc.totalTaxablePaise) // ₹54,000 + ₹36,000
        assertEquals(2, calc.taxSummaryByHsn.size)
        // Tax = 18% of 54,000 (9,720) + 12% of 36,000 (4,320) = 14,040 -> Grand = 1,04,040
        assertEquals(10_404_000L, calc.grandTotalPaise)
        // Balance = 1,04,040 - 50,000 - 10,000 = 44,040
        assertEquals(4_404_000L, calc.outstandingBalancePaise)
    }

    @Test
    fun exemptModeZeroesAllTaxesAndCess() {
        val items = listOf(
            StudioLineItemInput(name = "Export Consulting", hsnSac = "998311", quantity = 1.0, unitPricePaise = 5_000_000L, gstRatePercent = 18, cessPercent = 2.0)
        )
        val calc = InvoiceStudioEngine.calculate(
            lineItems = items,
            gstMode = InvoiceGstMode.EXEMPT
        )
        assertEquals(0L, calc.totalTaxPaise)
        assertEquals(0L, calc.totalCessPaise)
        assertEquals(5_000_000L, calc.grandTotalPaise)
    }

    @Test
    fun indianAmountInWordsFormatsCroresLakhsAndPaise() {
        val words = InvoiceStudioEngine.amountInWordsIndian(1_25_45_678_50L, "INR")
        assertTrue(words.contains("One Crore Twenty-Five Lakh Forty-Five Thousand Six Hundred Seventy-Eight"))
        assertTrue(words.contains("Fifty Paise Only"))
    }

    @Test
    fun gstinValidationAndFilenameSanitization() {
        assertTrue(InvoiceStudioEngine.isValidIndianGstin("27ABCDE1234F1Z5"))
        assertFalse(InvoiceStudioEngine.isValidIndianGstin("INVALID-GSTIN"))
        val safe = InvoiceStudioEngine.sanitizePdfFilename("Apex <Studio>/Ltd", "INV/2026-27/0001", "Acme & Co.")
        assertFalse(safe.contains("/"))
        assertFalse(safe.contains("<"))
        assertTrue(safe.endsWith(".pdf"))
    }

    @Test
    fun allTenTemplatesRenderSafelyAndEscapeHtmlXss() {
        val company = CompanyEntity(name = "Apex <script>alert(1)</script> Pvt Ltd", gstin = "27ABCDE1234F1Z5", upiId = "apex@okhdfcbank")
        val client = ClientEntity(companyId = company.id, companyName = "Client <b>Corp</b>", contactPerson = "A. Sharma", gstin = "29ABCDE1234F1Z5")
        val item = StudioLineItemInput(name = "<b>Malicious</b> Service", hsnSac = "998314", quantity = 1.0, unitPricePaise = 2_500_000L, gstRatePercent = 18)
        val calc = InvoiceStudioEngine.calculate(listOf(item), gstMode = InvoiceGstMode.CGST_SGST)
        val invoice = InvoiceEntity(
            companyId = company.id,
            clientId = client.id,
            invoiceNumber = "INV/2026-27/0009",
            subtotalPaise = calc.totalTaxablePaise,
            cgstPaise = calc.totalCgstPaise,
            sgstPaise = calc.totalSgstPaise,
            totalPaise = calc.grandTotalPaise,
            issueDate = "13 Dec 2026",
            dueDate = "20 Dec 2026"
        )

        assertEquals(10, InvoiceTemplateId.entries.size)
        InvoiceTemplateId.entries.forEach { tpl ->
            val html = InvoiceStudioTemplateRenderer.buildStudioInvoiceHtml(
                invoice = invoice,
                company = company,
                client = client,
                calc = calc,
                options = InvoiceTemplateOptions(template = tpl, accentColorHex = "javascript:alert(1)")
            )
            assertTrue("Template ${tpl.id} should produce valid HTML", html.contains("<!DOCTYPE html>"))
            assertFalse("Template ${tpl.id} must escape script tags", html.contains("<script>"))
            assertFalse("Template ${tpl.id} must reject unsafe accent colors", html.contains("javascript:alert"))
            assertTrue("Template ${tpl.id} should include invoice number", html.contains("INV/2026-27/0009"))
            assertTrue("Template ${tpl.id} should include HSN summary", html.contains("998314"))
        }
    }
}
