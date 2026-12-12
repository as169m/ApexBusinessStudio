package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.components.ApexDropdownSelector
import com.example.ui.components.ApexSurfaceCard
import com.example.ui.theme.ApexThemeMode
import com.example.ui.theme.LocalApexColors

@Composable
fun OnboardingScreen(
    onComplete: (
        companyName: String,
        brandName: String,
        gstin: String,
        city: String,
        state: String,
        currency: String,
        financialYear: String,
        invoicePrefix: String,
        upiId: String,
        backendUrl: String,
        themeMode: ApexThemeMode
    ) -> Unit
) {
    val apexColors = LocalApexColors.current
    var companyName by remember { mutableStateOf("Apex Vision Technologies") }
    var brandName by remember { mutableStateOf("Apex Vision") }
    var gstin by remember { mutableStateOf("") }
    var city by remember { mutableStateOf("Pune") }
    var state by remember { mutableStateOf("Maharashtra") }
    var currency by remember { mutableStateOf("INR") }
    var financialYear by remember { mutableStateOf("2026-27") }
    var invoicePrefix by remember { mutableStateOf("APS/2026-27/") }
    var upiId by remember { mutableStateOf("") }
    var backendUrl by remember { mutableStateOf("") }
    var selectedTheme by remember { mutableStateOf(ApexThemeMode.DARK) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(
                        apexColors.cyanAccent.copy(alpha = 0.14f),
                        MaterialTheme.colorScheme.background
                    ),
                    radius = 900f
                )
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 620.dp)
                .align(Alignment.TopCenter)
                .verticalScroll(rememberScrollState())
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Image(
                    painter = painterResource(id = R.drawable.apex_studio_icon_1797091846981),
                    contentDescription = "Apex Business Studio logo",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(16.dp))
                )
                Column {
                    Text(
                        text = "Apex Business Studio",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Build. Manage. Monitor. Grow.",
                        style = MaterialTheme.typography.titleSmall,
                        color = apexColors.cyanAccent
                    )
                }
            }

            Text(
                text = "Configure your primary business profile. All eight workspaces (CRM, Projects, Finance, Server Manager, Code Studio, Knowledge Base, Marketing & Website Monitor) share one unified offline-first Room SQLite model.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            ApexSurfaceCard {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.Business, contentDescription = null, tint = apexColors.cyanAccent)
                    Text("Business & Indian Regional Defaults", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = companyName,
                    onValueChange = { companyName = it },
                    label = { Text("Company Legal Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("onboarding_company_name")
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = brandName,
                    onValueChange = { brandName = it },
                    label = { Text("Brand Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = city,
                        onValueChange = { city = it },
                        label = { Text("City") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = state,
                        onValueChange = { state = it },
                        label = { Text("State") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ApexDropdownSelector(
                        label = "Currency",
                        options = listOf("INR", "USD", "EUR", "GBP"),
                        selected = currency,
                        onSelected = { currency = it },
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = financialYear,
                        onValueChange = { financialYear = it },
                        label = { Text("Financial Year") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = invoicePrefix,
                        onValueChange = { invoicePrefix = it },
                        label = { Text("Invoice Prefix") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = gstin,
                        onValueChange = { gstin = it },
                        label = { Text("GSTIN (Optional)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = upiId,
                    onValueChange = { upiId = it },
                    label = { Text("UPI ID for Payment Collections (Optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            ApexSurfaceCard {
                Text("Interface Theme & Optional Sync API", style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ApexThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = selectedTheme == mode,
                            onClick = { selectedTheme = mode },
                            label = { Text(mode.label, style = MaterialTheme.typography.labelLarge) },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = backendUrl,
                    onValueChange = { backendUrl = it },
                    label = { Text("Self-Hosted PHP API Base URL (Optional)") },
                    placeholder = { Text("https://api.yourdomain.com/api/v1") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = apexColors.success, modifier = Modifier.size(18.dp))
                Text(
                    text = "Includes reusable Indian Software Service Catalogue, SOP templates & live Gemini AI Assistant.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Button(
                onClick = {
                    onComplete(
                        companyName,
                        brandName,
                        gstin,
                        city,
                        state,
                        currency,
                        financialYear,
                        invoicePrefix,
                        upiId,
                        backendUrl,
                        selectedTheme
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("onboarding_launch_button"),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(Icons.Default.RocketLaunch, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text("Launch Apex Business Studio", fontWeight = FontWeight.Bold)
            }

            Spacer(Modifier.height(20.dp))
        }
    }
}
