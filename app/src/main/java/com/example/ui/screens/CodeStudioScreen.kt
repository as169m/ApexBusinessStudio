package com.example.ui.screens

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ManageSearch
import androidx.compose.material.icons.automirrored.filled.NoteAdd
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.DevKitTools
import com.example.data.network.LiveNetworkTools
import com.example.ui.components.*
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalApexColors
import com.example.viewmodel.ApexStudioUiState
import com.example.viewmodel.ApexStudioViewModel

@Composable
fun CodeStudioScreen(
    state: ApexStudioUiState,
    viewModel: ApexStudioViewModel,
    onAskAiCodeReview: (String) -> Unit,
    onBack: () -> Unit
) {
    var tab by remember { mutableIntStateOf(0) }
    var showNewFile by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<PendingDeleteTarget?>(null) }
    var selectedFileId by remember(state.codeFiles) {
        mutableStateOf(state.codeFiles.firstOrNull()?.id)
    }

    val context = LocalContext.current
    val apexColors = LocalApexColors.current
    val clipboard = LocalClipboardManager.current
    val activeFile = state.codeFiles.firstOrNull { it.id == selectedFileId } ?: state.codeFiles.firstOrNull()
    var editorText by remember(activeFile?.id) { mutableStateOf(activeFile?.content.orEmpty()) }

    // Editor ergonomics: Find & Replace + Font Size
    var showFindReplace by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceText by remember { mutableStateOf("") }
    var editorFontSp by remember { mutableIntStateOf(12) }
    var jsonValidationMsg by remember(activeFile?.id) { mutableStateOf<String?>(null) }

    // REST DevKit state
    var restMethod by remember { mutableStateOf("GET") }
    var restUrl by remember { mutableStateOf("https://httpbin.org/get") }
    var restHeaders by remember { mutableStateOf("Accept: application/json") }
    var restBody by remember { mutableStateOf("{\n  \"service\": \"apex-studio\"\n}") }

    // JWT, JSON & DevKit Pro state
    var jwtInput by remember { mutableStateOf("") }
    var jsonWorkbenchInput by remember { mutableStateOf("{\"service\":\"apex-business-api\",\"version\":1,\"healthy\":true}") }
    var jsonWorkbenchStatus by remember { mutableStateOf<String?>(null) }
    var regexPattern by remember { mutableStateOf("[A-Z]{2,4}/\\d{4}-\\d{2}/\\d{4}") }
    var regexSample by remember { mutableStateOf("Invoices: APS/2026-27/0001 and INV/2026-27/0042") }
    var regexIgnoreCase by remember { mutableStateOf(false) }
    var codecInput by remember { mutableStateOf("apex-studio-webhook-payload") }
    var codecOutput by remember { mutableStateOf("") }
    var logAnalyzerInput by remember { mutableStateOf("") }
    var cronInput by remember { mutableStateOf("0 2 * * *") }
    var sqlInput by remember { mutableStateOf("select id, invoice_number, total_paise from invoices where status != 'Cancelled' order by created_at desc limit 50") }

    Column(modifier = Modifier.fillMaxSize()) {
        ApexModuleTopBar(
            title = "Apex Code Studio",
            subtitle = "Mobile Code Editor • REST Client • JWT & JSON DevKit",
            onBack = onBack,
            actions = {
                if (tab == 0) {
                    IconButton(
                        onClick = { showFindReplace = !showFindReplace },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("code_find_replace_toggle")
                    ) {
                        Icon(Icons.Default.FindReplace, contentDescription = "Find and Replace", tint = if (showFindReplace) apexColors.cyanAccent else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(
                        onClick = { showNewFile = true },
                        modifier = Modifier.minimumInteractiveComponentSize().testTag("code_add_file_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.NoteAdd, contentDescription = "New Code File", tint = apexColors.cyanAccent)
                    }
                }
            }
        )

        ApexTabRow(
            tabs = listOf("Code Editor (${state.codeFiles.size})", "REST API Client", "DevKit Pro"),
            selectedIndex = tab,
            onSelect = { tab = it }
        )

        when (tab) {
            0 -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // File Tabs Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        state.codeFiles.forEach { file ->
                            FilterChip(
                                selected = file.id == activeFile?.id,
                                onClick = { selectedFileId = file.id },
                                label = { Text(file.fileName, style = MaterialTheme.typography.labelMedium) }
                            )
                        }
                    }

                    if (activeFile == null) {
                        ApexEmptyState(
                            icon = Icons.Default.Code,
                            title = "Workspace is empty",
                            description = "Create Kotlin, PHP, Python, TypeScript, SQL, or JSON files in your offline Room workspace.",
                            actionLabel = "Create File",
                            onAction = { showNewFile = true }
                        )
                    } else {
                        val isSensitive = DevKitTools.isSensitiveSecretFile(activeFile.fileName, activeFile.folderPath)
                        if (isSensitive) {
                            ApexSurfaceCard(accentBorder = apexColors.error, modifier = Modifier.fillMaxWidth()) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Icon(Icons.Default.Lock, contentDescription = null, tint = apexColors.error, modifier = Modifier.size(18.dp))
                                    Text(
                                        "Secret File Guard: '${activeFile.fileName}' matches a sensitive credential pattern. AI Code Review is blocked to prevent leaking secrets.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = apexColors.error
                                    )
                                }
                            }
                        }

                        if (showFindReplace) {
                            val matchCount = DevKitTools.countOccurrences(editorText, findQuery)
                            ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = findQuery,
                                        onValueChange = { findQuery = it },
                                        label = { Text("Find ($matchCount)") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f).testTag("editor_find_input")
                                    )
                                    OutlinedTextField(
                                        value = replaceText,
                                        onValueChange = { replaceText = it },
                                        label = { Text("Replace") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f).testTag("editor_replace_input")
                                    )
                                }
                                Spacer(Modifier.height(6.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = { editorText = DevKitTools.replaceFirstOccurrence(editorText, findQuery, replaceText) },
                                        enabled = matchCount > 0
                                    ) { Text("Replace Next") }
                                    Button(
                                        onClick = { editorText = DevKitTools.replaceAllOccurrences(editorText, findQuery, replaceText) },
                                        enabled = matchCount > 0
                                    ) { Text("Replace All ($matchCount)") }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${activeFile.folderPath}${activeFile.fileName}",
                                style = MaterialTheme.typography.labelMedium,
                                color = apexColors.cyanAccent
                            )
                            ApexStatusChip("${editorFontSp}sp", apexColors.textMuted)
                            IconButton(onClick = { editorFontSp = if (editorFontSp >= 15) 11 else editorFontSp + 2 }) {
                                Icon(Icons.Default.FormatSize, contentDescription = "Cycle Font Size", modifier = Modifier.size(18.dp))
                            }
                            if (activeFile.language.equals("JSON", ignoreCase = true)) {
                                TextButton(onClick = {
                                    val err = DevKitTools.validateJsonSyntax(editorText)
                                    if (err == null) {
                                        editorText = LiveNetworkTools.formatJsonIfValid(editorText)
                                        jsonValidationMsg = "Valid JSON formatted"
                                    } else {
                                        jsonValidationMsg = "Syntax Error: $err"
                                    }
                                }) {
                                    Text("Validate & Format")
                                }
                            }
                            TextButton(
                                onClick = {
                                    onAskAiCodeReview("Review this ${activeFile.language} file (${activeFile.fileName}) for bugs, security risks, and improvements:\n\n$editorText")
                                },
                                enabled = !isSensitive
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("AI Review")
                            }
                            IconButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(editorText))
                                    viewModel.showInfoToast("Copied ${activeFile.fileName}")
                                },
                                modifier = Modifier.testTag("code_copy_file")
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copy File Content", modifier = Modifier.size(18.dp))
                            }
                            IconButton(
                                onClick = {
                                    val share = Intent(Intent.ACTION_SEND).apply {
                                        type = "text/plain"
                                        putExtra(Intent.EXTRA_SUBJECT, "${activeFile.folderPath}${activeFile.fileName}")
                                        putExtra(Intent.EXTRA_TEXT, editorText)
                                    }
                                    context.startActivity(Intent.createChooser(share, "Share Code File"))
                                },
                                enabled = !isSensitive,
                                modifier = Modifier.testTag("code_share_file")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = "Share File", modifier = Modifier.size(18.dp))
                            }
                            Button(
                                onClick = { viewModel.saveCodeFile(activeFile.copy(content = editorText)) },
                                modifier = Modifier.testTag("save_code_file_button")
                            ) {
                                Text("Save")
                            }
                            ApexDeleteIconButton(
                                contentDescription = "Delete file ${activeFile.fileName}",
                                tag = "delete_code_file_${activeFile.id}",
                                onClick = {
                                    pendingDelete = PendingDeleteTarget(
                                        section = "Code File",
                                        label = "${activeFile.folderPath}${activeFile.fileName}",
                                        onConfirm = { viewModel.deleteCodeFile(activeFile) }
                                    )
                                }
                            )
                        }

                        if (!jsonValidationMsg.isNullOrBlank()) {
                            Text(
                                jsonValidationMsg.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (jsonValidationMsg!!.startsWith("Valid")) apexColors.success else apexColors.error
                            )
                        }

                        val lineCount = editorText.lines().size.coerceAtLeast(1)
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f),
                            shape = RoundedCornerShape(14.dp),
                            color = apexColors.surfaceElevated,
                            border = androidx.compose.foundation.BorderStroke(1.dp, apexColors.border)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .verticalScroll(rememberScrollState())
                                    .padding(10.dp)
                            ) {
                                Text(
                                    text = (1..lineCount).joinToString("\n"),
                                    style = TextStyle(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = editorFontSp.sp,
                                        lineHeight = (editorFontSp + 7).sp
                                    ),
                                    color = apexColors.textMuted,
                                    modifier = Modifier.padding(end = 10.dp)
                                )
                                OutlinedTextField(
                                    value = editorText,
                                    onValueChange = { editorText = it },
                                    textStyle = TextStyle(
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = editorFontSp.sp,
                                        lineHeight = (editorFontSp + 7).sp,
                                        color = MaterialTheme.colorScheme.onSurface
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 300.dp)
                                        .testTag("code_editor_textfield"),
                                    colors = OutlinedTextFieldDefaults.colors(
                                        focusedBorderColor = apexColors.cyanAccent.copy(alpha = 0.4f),
                                        unfocusedBorderColor = apexColors.border.copy(alpha = 0.2f)
                                    )
                                )
                            }
                        }
                    }
                }
            }

            1 -> {
                // Live OkHttp REST API DevKit
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Text("Live HTTP / REST API Tester (SSRF Guarded)", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            listOf(
                                "HTTPBin GET" to ("GET" to "https://httpbin.org/get"),
                                "HTTPBin POST" to ("POST" to "https://httpbin.org/post"),
                                "JSONPlaceholder" to ("GET" to "https://jsonplaceholder.typicode.com/todos/1")
                            ).forEach { (label, pair) ->
                                AssistChip(
                                    onClick = {
                                        restMethod = pair.first
                                        restUrl = pair.second
                                    },
                                    label = { Text(label) }
                                )
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ApexDropdownSelector(
                                label = "Method",
                                options = listOf("GET", "POST", "PUT", "PATCH", "DELETE"),
                                selected = restMethod,
                                onSelected = { restMethod = it },
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = restUrl,
                                onValueChange = { restUrl = it },
                                label = { Text("Endpoint URL") },
                                singleLine = true,
                                modifier = Modifier.weight(2.2f).testTag("rest_url_input")
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = restHeaders,
                            onValueChange = { restHeaders = it },
                            label = { Text("Headers (Key: Value per line)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        if (restMethod in listOf("POST", "PUT", "PATCH")) {
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(
                                value = restBody,
                                onValueChange = { restBody = it },
                                label = { Text("JSON Request Body") },
                                textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp),
                                modifier = Modifier.fillMaxWidth()
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { viewModel.executeRestCall(restMethod, restUrl, restHeaders, restBody) },
                                enabled = !state.isRestLoading && restUrl.startsWith("http"),
                                modifier = Modifier.weight(1.4f).testTag("rest_send_button")
                            ) {
                                if (state.isRestLoading) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(Modifier.width(8.dp))
                                    Text("Sending...")
                                } else {
                                    Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Send Request")
                                }
                            }
                            OutlinedButton(
                                onClick = {
                                    val curl = DevKitTools.buildCurlCommand(restMethod, restUrl, restHeaders, restBody)
                                    clipboard.setText(AnnotatedString(curl))
                                    viewModel.showInfoToast("Copied cURL command")
                                },
                                enabled = restUrl.isNotBlank(),
                                modifier = Modifier.weight(1f).testTag("rest_copy_curl_button")
                            ) {
                                Icon(Icons.Default.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Copy cURL")
                            }
                        }
                    }

                    state.restResponse?.let { resp ->
                        ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Response", style = MaterialTheme.typography.titleMedium)
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ApexStatusChip(
                                        if (resp.error != null) "ERROR" else "HTTP ${resp.statusCode}",
                                        if (resp.statusCode in 200..299) apexColors.success else apexColors.error
                                    )
                                    ApexStatusChip("${resp.durationMs}ms", apexColors.cyanAccent)
                                }
                            }
                            Spacer(Modifier.height(10.dp))
                            if (resp.error != null) {
                                Text(resp.error, color = apexColors.error, style = MaterialTheme.typography.bodySmall)
                            } else {
                                if (resp.headers.isNotEmpty()) {
                                    Text(
                                        "Headers: ${resp.headers.entries.take(5).joinToString { "${it.key}=${it.value}" }}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = apexColors.textMuted
                                    )
                                    Spacer(Modifier.height(6.dp))
                                }
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(apexColors.surfaceElevated)
                                        .padding(12.dp)
                                ) {
                                    Text(
                                        text = resp.body.ifBlank { "(Empty response body)" },
                                        style = TextStyle(
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.sp,
                                            lineHeight = 16.sp
                                        ),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                                Spacer(Modifier.height(8.dp))
                                OutlinedButton(onClick = { clipboard.setText(AnnotatedString(resp.body)) }) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Copy Response Body")
                                }
                            }
                        }
                    }
                }
            }

            2 -> {
                // Offline JWT & JSON Inspector DevKit
                val decodedJwt = remember(jwtInput) {
                    if (jwtInput.isBlank()) null else DevKitTools.decodeJwtLocally(jwtInput)
                }
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Key, contentDescription = null, tint = apexColors.cyanAccent)
                            Text("Offline JWT Token Inspector", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "Decodes Base64URL Header & Payload locally on-device. Tokens are never sent to external servers.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = jwtInput,
                            onValueChange = { jwtInput = it },
                            label = { Text("Paste JWT (or Bearer <token>)") },
                            textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp),
                            modifier = Modifier.fillMaxWidth().testTag("jwt_inspector_input"),
                            maxLines = 4
                        )
                        decodedJwt?.let { jwt ->
                            Spacer(Modifier.height(10.dp))
                            if (jwt.error != null) {
                                Text(jwt.error, style = MaterialTheme.typography.bodySmall, color = apexColors.error)
                            } else {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    ApexStatusChip("Alg: ${jwt.algorithm}", apexColors.cyanAccent)
                                    jwt.isExpired?.let { exp ->
                                        ApexStatusChip(if (exp) "Expired" else "Valid", if (exp) apexColors.error else apexColors.success)
                                    }
                                }
                                if (!jwt.expiresAtFormatted.isNullOrBlank()) {
                                    Spacer(Modifier.height(4.dp))
                                    Text("Expires: ${jwt.expiresAtFormatted}", style = MaterialTheme.typography.labelSmall, color = apexColors.textMuted)
                                }
                                Spacer(Modifier.height(8.dp))
                                Text("Header", style = MaterialTheme.typography.labelMedium, color = apexColors.violetAccent)
                                Text(jwt.headerJson, style = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp))
                                Spacer(Modifier.height(6.dp))
                                Text("Payload Claims", style = MaterialTheme.typography.labelMedium, color = apexColors.cyanAccent)
                                Text(jwt.payloadJson, style = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp))
                            }
                        }
                    }

                    ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Text("JSON Validator, Formatter & Minifier", style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = jsonWorkbenchInput,
                            onValueChange = { jsonWorkbenchInput = it },
                            label = { Text("JSON Payload") },
                            textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp)
                        )
                        if (!jsonWorkbenchStatus.isNullOrBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                jsonWorkbenchStatus.orEmpty(),
                                style = MaterialTheme.typography.labelSmall,
                                color = if (jsonWorkbenchStatus!!.startsWith("Valid")) apexColors.success else apexColors.error
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = {
                                val err = DevKitTools.validateJsonSyntax(jsonWorkbenchInput)
                                if (err == null) {
                                    jsonWorkbenchInput = LiveNetworkTools.formatJsonIfValid(jsonWorkbenchInput)
                                    jsonWorkbenchStatus = "Valid JSON — Pretty printed"
                                } else {
                                    jsonWorkbenchStatus = "Error: $err"
                                }
                            }) { Text("Format") }
                            OutlinedButton(onClick = {
                                val err = DevKitTools.validateJsonSyntax(jsonWorkbenchInput)
                                if (err == null) {
                                    jsonWorkbenchInput = DevKitTools.minifyJson(jsonWorkbenchInput)
                                    jsonWorkbenchStatus = "Valid JSON — Minified"
                                } else {
                                    jsonWorkbenchStatus = "Error: $err"
                                }
                            }) { Text("Minify") }
                            OutlinedButton(onClick = { clipboard.setText(AnnotatedString(jsonWorkbenchInput)) }) {
                                Text("Copy")
                            }
                        }
                    }

                    // Offline Regex Tester
                    val regexResult = remember(regexPattern, regexSample, regexIgnoreCase) {
                        DevKitTools.testRegex(regexPattern, regexSample, regexIgnoreCase)
                    }
                    ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.AutoMirrored.Filled.ManageSearch, contentDescription = null, tint = apexColors.violetAccent)
                            Text("Offline Regex Live Tester", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = regexPattern,
                            onValueChange = { regexPattern = it },
                            label = { Text("Regex Pattern") },
                            textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("devkit_regex_pattern")
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = regexSample,
                            onValueChange = { regexSample = it },
                            label = { Text("Test Input") },
                            textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp),
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = regexIgnoreCase, onCheckedChange = { regexIgnoreCase = it })
                            Text("Ignore Case", style = MaterialTheme.typography.bodySmall)
                            Spacer(Modifier.weight(1f))
                            ApexStatusChip(
                                if (regexResult.error != null) "Invalid" else "${regexResult.matchCount} match(es)",
                                if (regexResult.error != null) apexColors.error else apexColors.success
                            )
                        }
                        if (regexResult.error != null) {
                            Text(regexResult.error, style = MaterialTheme.typography.bodySmall, color = apexColors.error)
                        } else if (regexResult.matches.isNotEmpty()) {
                            Text(
                                regexResult.matches.joinToString("  •  "),
                                style = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp),
                                color = apexColors.cyanAccent
                            )
                        }
                    }

                    // Offline Base64 & SHA-256 Hash Utility
                    ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Fingerprint, contentDescription = null, tint = apexColors.cyanAccent)
                            Text("Base64 & SHA-256 Hash Utility", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = codecInput,
                            onValueChange = { codecInput = it },
                            label = { Text("Input String / Base64") },
                            textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp),
                            modifier = Modifier.fillMaxWidth().testTag("devkit_codec_input")
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = { codecOutput = DevKitTools.encodeBase64(codecInput) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) { Text("B64 Enc") }
                            OutlinedButton(
                                onClick = {
                                    codecOutput = DevKitTools.decodeBase64(codecInput) ?: "Invalid Base64 input"
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) { Text("B64 Dec") }
                            OutlinedButton(
                                onClick = { codecOutput = DevKitTools.sha256Hex(codecInput) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                            ) { Text("SHA-256") }
                        }
                        if (codecOutput.isNotBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                codecOutput,
                                style = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp),
                                color = apexColors.success
                            )
                            TextButton(onClick = {
                                clipboard.setText(AnnotatedString(codecOutput))
                                viewModel.showInfoToast("Copied output")
                            }) { Text("Copy Output") }
                        }
                    }

                    // Offline Error Log & Stacktrace Analyzer
                    val logSummary = remember(logAnalyzerInput) { DevKitTools.analyzeErrorLog(logAnalyzerInput) }
                    ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.BugReport, contentDescription = null, tint = apexColors.warning)
                            Text("Server & App Log Analyzer", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = logAnalyzerInput,
                            onValueChange = { logAnalyzerInput = it },
                            label = { Text("Paste Nginx, PHP, MySQL, or Kotlin stacktrace") },
                            textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp).testTag("devkit_log_input"),
                            maxLines = 6
                        )
                        if (logSummary.totalLines > 0) {
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                ApexStatusChip("${logSummary.totalLines} lines", apexColors.textMuted)
                                ApexStatusChip("${logSummary.errorCount} errors", if (logSummary.errorCount > 0) apexColors.error else apexColors.success)
                                ApexStatusChip("${logSummary.warningCount} warns", apexColors.warning)
                            }
                            logSummary.hints.forEach { hint ->
                                Spacer(Modifier.height(6.dp))
                                Text("• $hint", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    onAskAiCodeReview("Analyze these server/application error logs and suggest exact root cause and fix steps:\n\n${logAnalyzerInput.take(2000)}")
                                },
                                modifier = Modifier.testTag("devkit_explain_log_ai_button")
                            ) {
                                Icon(Icons.Default.AutoAwesome, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Explain with Apex AI")
                            }
                        }
                    }

                    // Offline Unix Cron Expression Explainer
                    val cronResult = remember(cronInput) { DevKitTools.explainCronExpression(cronInput) }
                    ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Schedule, contentDescription = null, tint = apexColors.cyanAccent)
                            Text("Unix Cron Expression Explainer", style = MaterialTheme.typography.titleMedium)
                        }
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = cronInput,
                            onValueChange = { cronInput = it },
                            label = { Text("5-Field Cron (min hour dom mon dow)") },
                            singleLine = true,
                            textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 13.sp),
                            modifier = Modifier.fillMaxWidth().testTag("devkit_cron_input")
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            listOf(
                                "Every 5m" to "*/5 * * * *",
                                "Daily 02:00" to "0 2 * * *",
                                "Weekly Sun" to "0 3 * * 0",
                                "Hourly" to "0 */1 * * *"
                            ).forEach { (label, expr) ->
                                FilterChip(
                                    selected = cronInput.trim() == expr,
                                    onClick = { cronInput = expr },
                                    label = { Text(label) }
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (cronResult.isValid) cronResult.summary else cronResult.error.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = if (cronResult.isValid) apexColors.success else apexColors.error
                        )
                    }

                    // Offline SQL Formatter & Safety Inspector
                    val sqlResult = remember(sqlInput) { DevKitTools.formatAndInspectSql(sqlInput) }
                    ApexSurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Icon(Icons.Default.Storage, contentDescription = null, tint = apexColors.violetAccent)
                                Text("SQL Formatter & Safety Check", style = MaterialTheme.typography.titleMedium)
                            }
                            ApexStatusChip(sqlResult.statementType, apexColors.cyanAccent)
                        }
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = sqlInput,
                            onValueChange = { sqlInput = it },
                            label = { Text("Paste MySQL / PostgreSQL / SQLite Query") },
                            textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 90.dp).testTag("devkit_sql_input"),
                            maxLines = 6
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = { sqlInput = sqlResult.formattedSql },
                                enabled = sqlResult.formattedSql.isNotBlank(),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                modifier = Modifier.testTag("devkit_sql_format_button")
                            ) { Text("Format SQL") }
                            OutlinedButton(
                                onClick = {
                                    clipboard.setText(AnnotatedString(sqlResult.formattedSql))
                                    viewModel.showInfoToast("Copied formatted SQL")
                                },
                                enabled = sqlResult.formattedSql.isNotBlank(),
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                            ) { Text("Copy") }
                        }
                        if (sqlResult.warnings.isNotEmpty()) {
                            Spacer(Modifier.height(8.dp))
                            sqlResult.warnings.forEach { warn ->
                                Text(
                                    "• $warn",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (warn.startsWith("CRITICAL") || warn.startsWith("DESTRUCTIVE")) apexColors.error else apexColors.warning
                                )
                            }
                        } else if (sqlResult.formattedSql.isNotBlank()) {
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "No destructive SQL risks detected.",
                                style = MaterialTheme.typography.bodySmall,
                                color = apexColors.success
                            )
                        }
                    }
                }
            }
        }
    }

    if (showNewFile) {
        var selectedTemplate by remember { mutableStateOf(DevKitTools.codeTemplates.first().title) }
        var name by remember { mutableStateOf("") }
        var folder by remember { mutableStateOf("src/") }
        var lang by remember { mutableStateOf("Kotlin") }
        var starterContent by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showNewFile = false },
            title = { Text("New Workspace File") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ApexDropdownSelector(
                        label = "Starter Template",
                        options = DevKitTools.codeTemplates.map { it.title },
                        selected = selectedTemplate,
                        onSelected = { chosen ->
                            selectedTemplate = chosen
                            val tpl = DevKitTools.codeTemplates.firstOrNull { it.title == chosen }
                            if (tpl != null) {
                                name = tpl.fileName
                                folder = tpl.folderPath
                                lang = tpl.language
                                starterContent = tpl.content
                            }
                        }
                    )
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Filename (e.g. ApiClient.kt) *") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = folder, onValueChange = { folder = it }, label = { Text("Folder Path") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    ApexDropdownSelector("Language", listOf("Kotlin", "PHP", "Python", "TypeScript", "JavaScript", "SQL", "JSON", "YAML", "Bash", "Markdown"), lang, { lang = it })
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val content = starterContent.ifBlank { "// $name\n" }
                        viewModel.createCodeFile(name, folder, lang, content)
                        showNewFile = false
                    },
                    enabled = name.isNotBlank()
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showNewFile = false }) { Text("Cancel") } }
        )
    }

    ApexDeleteConfirmDialog(target = pendingDelete, onDismiss = { pendingDelete = null })
}
