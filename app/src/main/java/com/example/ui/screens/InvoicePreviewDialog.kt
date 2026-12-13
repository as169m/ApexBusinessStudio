package com.example.ui.screens

import android.content.Intent
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.core.*
import com.example.data.local.*
import com.example.data.repository.formatInrFromPaise

val INVOICE_STUDIO_ACCENT_SWATCHES = listOf(
    "#2563EB" to "Fintech Blue",
    "#0F172A" to "Executive Slate",
    "#059669" to "Emerald",
    "#7C3AED" to "Studio Violet",
    "#D97706" to "Gold Amber",
    "#0369A1" to "Corporate Cyan",
    "#DC2626" to "Crimson"
)

fun parseHexColor(hex: String, fallback: Color = Color(0xFF2563EB)): Color {
    return runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(fallback)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InvoicePreviewDialog(
    invoice: InvoiceEntity,
    company: CompanyEntity?,
    client: ClientEntity?,
    calc: StudioInvoiceCalculation,
    meta: InvoiceStudioMetaEntity?,
    bankAccount: CompanyBankAccountEntity?,
    initialOptions: InvoiceTemplateOptions,
    onSetDefaultTemplate: (String, String) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    var options by remember(initialOptions) { mutableStateOf(initialOptions) }
    var showCustomizeBar by remember { mutableStateOf(true) }

    val html = remember(invoice, company, client, calc, meta, bankAccount, options) {
        InvoiceStudioTemplateRenderer.buildStudioInvoiceHtml(
            invoice = invoice,
            company = company,
            client = client,
            calc = calc,
            meta = meta,
            bankAccount = bankAccount,
            options = options
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            color = MaterialTheme.colorScheme.background
        ) {
            Column(modifier = Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing)) {
                TopAppBar(
                    title = {
                        Column {
                            Text(invoice.invoiceNumber, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${options.template.displayName} • ${options.pageSize}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onDismiss, modifier = Modifier.testTag("preview_close_btn")) {
                            Icon(Icons.Default.Close, contentDescription = "Close Preview")
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { showCustomizeBar = !showCustomizeBar },
                            modifier = Modifier.testTag("preview_toggle_customize")
                        ) {
                            Icon(Icons.Default.Tune, contentDescription = "Toggle Template Controls")
                        }
                        IconButton(
                            onClick = {
                                val currency = company?.currency ?: "INR"
                                val shareText = buildString {
                                    append("${invoice.invoiceType} ${invoice.invoiceNumber}\n")
                                    append("From: ${company?.name ?: "Apex Studio"}\n")
                                    append("To: ${client?.companyName ?: "Client"}\n")
                                    append("Grand Total: ${formatInrFromPaise(calc.grandTotalPaise, currency)}\n")
                                    append("Balance Due: ${formatInrFromPaise(calc.outstandingBalancePaise, currency)}\n")
                                    append("Due Date: ${invoice.dueDate}")
                                    val upi = bankAccount?.upiId?.ifBlank { company?.upiId.orEmpty() } ?: company?.upiId.orEmpty()
                                    if (upi.isNotBlank() && calc.outstandingBalancePaise > 0L) {
                                        val link = ApexPdfPrintEngine.buildUpiPaymentUri(
                                            upiId = upi,
                                            payeeName = company?.name ?: "Apex Studio",
                                            amountPaise = calc.outstandingBalancePaise,
                                            invoiceNumber = invoice.invoiceNumber,
                                            currency = currency
                                        )
                                        if (link != null) append("\nPay via UPI: $link")
                                    }
                                }
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "text/plain"
                                    putExtra(Intent.EXTRA_SUBJECT, "${invoice.invoiceType} ${invoice.invoiceNumber}")
                                    putExtra(Intent.EXTRA_TEXT, shareText)
                                }
                                context.startActivity(Intent.createChooser(intent, "Share Invoice"))
                            },
                            modifier = Modifier.testTag("preview_share_btn")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = "Share Invoice")
                        }
                    }
                )

                if (showCustomizeBar) {
                    Surface(tonalElevation = 2.dp, modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(InvoiceTemplateId.entries) { tpl ->
                                    FilterChip(
                                        selected = options.template == tpl,
                                        onClick = { options = options.copy(template = tpl) },
                                        label = { Text(tpl.displayName, style = MaterialTheme.typography.labelSmall) },
                                        modifier = Modifier.testTag("preview_tpl_${tpl.id}")
                                    )
                                }
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    INVOICE_STUDIO_ACCENT_SWATCHES.forEach { (hex, label) ->
                                        val selected = options.accentColorHex.equals(hex, true)
                                        Box(
                                            modifier = Modifier
                                                .size(26.dp)
                                                .clip(CircleShape)
                                                .background(parseHexColor(hex))
                                                .border(
                                                    width = if (selected) 2.5.dp else 1.dp,
                                                    color = if (selected) MaterialTheme.colorScheme.onSurface else Color.White.copy(alpha = 0.4f),
                                                    shape = CircleShape
                                                )
                                                .clickable { options = options.copy(accentColorHex = hex) }
                                                .testTag("preview_color_$label")
                                        )
                                    }
                                }
                                TextButton(
                                    onClick = { onSetDefaultTemplate(options.template.id, options.accentColorHex) },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                ) {
                                    Text("Set Default", style = MaterialTheme.typography.labelSmall)
                                }
                            }
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                item {
                                    FilterChip(
                                        selected = options.showHsnColumn,
                                        onClick = { options = options.copy(showHsnColumn = !options.showHsnColumn) },
                                        label = { Text("HSN/SAC", style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                                item {
                                    FilterChip(
                                        selected = options.showTaxSummary,
                                        onClick = { options = options.copy(showTaxSummary = !options.showTaxSummary) },
                                        label = { Text("Tax Table", style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                                item {
                                    FilterChip(
                                        selected = options.showAmountInWords,
                                        onClick = { options = options.copy(showAmountInWords = !options.showAmountInWords) },
                                        label = { Text("Words", style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                                item {
                                    FilterChip(
                                        selected = options.showBankDetails,
                                        onClick = { options = options.copy(showBankDetails = !options.showBankDetails) },
                                        label = { Text("Bank", style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                                item {
                                    FilterChip(
                                        selected = options.showUpiBlock,
                                        onClick = { options = options.copy(showUpiBlock = !options.showUpiBlock) },
                                        label = { Text("UPI", style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                                item {
                                    FilterChip(
                                        selected = options.showSignatureStamp,
                                        onClick = { options = options.copy(showSignatureStamp = !options.showSignatureStamp) },
                                        label = { Text("Sign/Stamp", style = MaterialTheme.typography.labelSmall) }
                                    )
                                }
                            }
                        }
                    }
                }

                // Live zoomable WebView Preview (JS disabled for security)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(8.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                ) {
                    AndroidView(
                        modifier = Modifier.fillMaxSize(),
                        factory = { ctx ->
                            WebView(ctx).apply {
                                settings.javaScriptEnabled = false
                                settings.builtInZoomControls = true
                                settings.displayZoomControls = false
                                settings.loadWithOverviewMode = true
                                settings.useWideViewPort = true
                                webViewClient = object : WebViewClient() {
                                    override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean = true
                                }
                            }
                        },
                        update = { webView ->
                            webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
                        }
                    )
                }

                Surface(tonalElevation = 4.dp, modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                val nextSize = when (options.pageSize) {
                                    "A4 Portrait" -> "A4 Landscape"
                                    "A4 Landscape" -> "Letter"
                                    else -> "A4 Portrait"
                                }
                                options = options.copy(pageSize = nextSize)
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.AspectRatio, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(options.pageSize, maxLines = 1)
                        }
                        Button(
                            onClick = {
                                InvoiceStudioTemplateRenderer.printStudioInvoice(
                                    context = context,
                                    invoice = invoice,
                                    company = company,
                                    client = client,
                                    calc = calc,
                                    meta = meta,
                                    bankAccount = bankAccount,
                                    options = options
                                )
                            },
                            modifier = Modifier.weight(1.3f).testTag("preview_print_pdf_btn")
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Download / Print PDF")
                        }
                    }
                }
            }
        }
    }
}
