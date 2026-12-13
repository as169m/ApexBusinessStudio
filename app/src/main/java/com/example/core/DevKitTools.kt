package com.example.core

import com.squareup.moshi.JsonReader
import com.squareup.moshi.Moshi
import okio.Buffer
import java.io.ByteArrayOutputStream
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DecodedJwt(
    val headerJson: String,
    val payloadJson: String,
    val algorithm: String,
    val subject: String?,
    val expiresAtFormatted: String?,
    val isExpired: Boolean?,
    val error: String? = null
)

data class RegexTestResult(
    val matchCount: Int = 0,
    val matches: List<String> = emptyList(),
    val error: String? = null
)

data class LogAnalysisSummary(
    val totalLines: Int = 0,
    val errorCount: Int = 0,
    val warningCount: Int = 0,
    val topErrorLines: List<String> = emptyList(),
    val hints: List<String> = emptyList()
)

object DevKitTools {

    private val moshi: Moshi = Moshi.Builder().build()
    private val anyAdapter = moshi.adapter(Any::class.java)
    private val prettyAdapter = moshi.adapter(Any::class.java).indent("  ")
    @Suppress("UNCHECKED_CAST")
    private val mapAdapter = moshi.adapter(Map::class.java)

    private val SENSITIVE_FILE_PATTERNS = listOf(
        ".env", ".pem", ".key", ".p12", ".jks", ".keystore", "id_rsa", "id_ed25519", "secrets", "credentials"
    )

    fun isSensitiveSecretFile(fileName: String, folderPath: String = ""): Boolean {
        val combined = "${folderPath.lowercase(Locale.US)}/${fileName.lowercase(Locale.US)}"
        return SENSITIVE_FILE_PATTERNS.any { pattern -> combined.contains(pattern) }
    }

    fun countOccurrences(content: String, query: String): Int {
        if (query.isEmpty()) return 0
        var count = 0
        var idx = 0
        while (true) {
            val found = content.indexOf(query, startIndex = idx, ignoreCase = true)
            if (found < 0) break
            count++
            idx = found + query.length
        }
        return count
    }

    fun replaceFirstOccurrence(content: String, query: String, replacement: String): String {
        if (query.isEmpty()) return content
        val idx = content.indexOf(query, ignoreCase = true)
        if (idx < 0) return content
        return content.substring(0, idx) + replacement + content.substring(idx + query.length)
    }

    fun replaceAllOccurrences(content: String, query: String, replacement: String): String {
        if (query.isEmpty()) return content
        val regex = Regex(Regex.escape(query), RegexOption.IGNORE_CASE)
        return regex.replace(content, Regex.escapeReplacement(replacement))
    }

    fun validateJsonSyntax(input: String): String? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return "Empty JSON input."
        if (!trimmed.startsWith("{") && !trimmed.startsWith("[")) {
            return "JSON must start with '{' or '['."
        }
        return try {
            val reader = JsonReader.of(Buffer().writeUtf8(trimmed))
            reader.readJsonValue()
            if (reader.peek() != JsonReader.Token.END_DOCUMENT) {
                "Trailing content after JSON root value."
            } else {
                null
            }
        } catch (e: Exception) {
            e.localizedMessage ?: "Invalid JSON syntax."
        }
    }

    fun minifyJson(input: String): String = rewriteJson(input, indent = "")

    fun prettyPrintJson(input: String): String = rewriteJson(input, indent = "  ")

    private fun rewriteJson(input: String, indent: String): String {
        val trimmed = input.trim()
        return try {
            val reader = JsonReader.of(Buffer().writeUtf8(trimmed))
            val outBuffer = Buffer()
            val writer = com.squareup.moshi.JsonWriter.of(outBuffer)
            writer.indent = indent
            copyJsonToken(reader, writer)
            writer.flush()
            outBuffer.readUtf8()
        } catch (_: Exception) {
            input
        }
    }

    private fun copyJsonToken(reader: JsonReader, writer: com.squareup.moshi.JsonWriter) {
        when (reader.peek()) {
            JsonReader.Token.BEGIN_OBJECT -> {
                reader.beginObject()
                writer.beginObject()
                while (reader.hasNext()) {
                    writer.name(reader.nextName())
                    copyJsonToken(reader, writer)
                }
                reader.endObject()
                writer.endObject()
            }
            JsonReader.Token.BEGIN_ARRAY -> {
                reader.beginArray()
                writer.beginArray()
                while (reader.hasNext()) {
                    copyJsonToken(reader, writer)
                }
                reader.endArray()
                writer.endArray()
            }
            JsonReader.Token.STRING -> writer.value(reader.nextString())
            JsonReader.Token.NUMBER -> {
                val raw = reader.nextString()
                val asLong = raw.toLongOrNull()
                if (asLong != null) writer.value(asLong) else writer.value(raw.toDouble())
            }
            JsonReader.Token.BOOLEAN -> writer.value(reader.nextBoolean())
            JsonReader.Token.NULL -> {
                reader.nextNull<Any>()
                writer.nullValue()
            }
            else -> reader.skipValue()
        }
    }

    /**
     * Pure local Base64URL JWT inspector (never transmits tokens over the network).
     */
    fun decodeJwtLocally(rawToken: String, nowEpochSeconds: Long = System.currentTimeMillis() / 1000L): DecodedJwt {
        val clean = rawToken.trim().removePrefix("Bearer ").trim()
        val parts = clean.split(".")
        if (parts.size < 2) {
            return DecodedJwt("", "", "Unknown", null, null, null, "JWT must have at least Header and Payload segments separated by '.'")
        }
        return try {
            val headerRaw = decodeBase64Url(parts[0])
            val payloadRaw = decodeBase64Url(parts[1])
            val headerMap = mapAdapter.fromJson(headerRaw) ?: error("Invalid JWT header JSON")
            val payloadMap = mapAdapter.fromJson(payloadRaw) ?: error("Invalid JWT payload JSON")

            val alg = headerMap["alg"]?.toString() ?: "Unknown"
            val sub = payloadMap["sub"]?.toString()
            val expNum = (payloadMap["exp"] as? Number)?.toLong() ?: -1L
            val isExpired = if (expNum > 0L) expNum < nowEpochSeconds else null
            val expFormatted = if (expNum > 0L) {
                SimpleDateFormat("dd-MM-yyyy HH:mm:ss 'UTC'", Locale.US).format(Date(expNum * 1000L))
            } else null

            DecodedJwt(
                headerJson = prettyPrintJson(headerRaw),
                payloadJson = prettyPrintJson(payloadRaw),
                algorithm = alg,
                subject = sub,
                expiresAtFormatted = expFormatted,
                isExpired = isExpired
            )
        } catch (e: Exception) {
            DecodedJwt("", "", "Unknown", null, null, null, "Failed to decode JWT: ${e.localizedMessage ?: "Malformed Base64URL/JSON"}")
        }
    }

    private fun decodeBase64Url(segment: String): String {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
        val normalized = segment.replace('-', '+').replace('_', '/').filter { it != '=' }
        val out = ByteArrayOutputStream()
        var buffer = 0
        var bits = 0
        for (ch in normalized) {
            val v = alphabet.indexOf(ch)
            require(v >= 0) { "Invalid Base64URL character: $ch" }
            buffer = (buffer shl 6) or v
            bits += 6
            if (bits >= 8) {
                bits -= 8
                out.write((buffer shr bits) and 0xFF)
            }
        }
        return String(out.toByteArray(), StandardCharsets.UTF_8)
    }

    /**
     * Builds a safe single-quoted cURL command from the REST DevKit inputs.
     */
    fun buildCurlCommand(
        method: String,
        url: String,
        headersRaw: String = "",
        body: String = ""
    ): String {
        val cleanMethod = method.trim().uppercase(Locale.US).ifEmpty { "GET" }
        val cleanUrl = url.trim().replace("'", "'\"'\"'")
        val sb = StringBuilder("curl -X $cleanMethod '$cleanUrl'")
        headersRaw.lines()
            .map { it.trim() }
            .filter { it.contains(":") }
            .forEach { line ->
                val escaped = line.replace("'", "'\"'\"'")
                sb.append(" \\\n  -H '$escaped'")
            }
        if (cleanMethod in listOf("POST", "PUT", "PATCH") && body.isNotBlank()) {
            val escapedBody = body.trim().replace("'", "'\"'\"'")
            sb.append(" \\\n  -d '$escapedBody'")
        }
        return sb.toString()
    }

    /**
     * Evaluates a regex pattern safely on-device without crashing on invalid patterns.
     */
    fun testRegex(pattern: String, sampleText: String, ignoreCase: Boolean = false): RegexTestResult {
        if (pattern.isEmpty()) return RegexTestResult(error = "Enter a regular expression pattern.")
        return try {
            val opts = if (ignoreCase) setOf(RegexOption.IGNORE_CASE) else emptySet()
            val regex = Regex(pattern, opts)
            val found = regex.findAll(sampleText).map { it.value }.take(50).toList()
            RegexTestResult(matchCount = found.size, matches = found)
        } catch (e: Exception) {
            RegexTestResult(error = "Invalid regex: ${e.message ?: "syntax error"}")
        }
    }

    /**
     * Pure JVM + Android Base64 encoder/decoder (zero android.util.Base64 dependency).
     */
    fun encodeBase64(input: String): String {
        val alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/"
        val bytes = input.toByteArray(StandardCharsets.UTF_8)
        val out = StringBuilder()
        var i = 0
        while (i < bytes.size) {
            val b0 = bytes[i].toInt() and 0xFF
            val has1 = i + 1 < bytes.size
            val has2 = i + 2 < bytes.size
            val b1 = if (has1) bytes[i + 1].toInt() and 0xFF else 0
            val b2 = if (has2) bytes[i + 2].toInt() and 0xFF else 0

            val triple = (b0 shl 16) or (b1 shl 8) or b2
            out.append(alphabet[(triple shr 18) and 0x3F])
            out.append(alphabet[(triple shr 12) and 0x3F])
            out.append(if (has1) alphabet[(triple shr 6) and 0x3F] else '=')
            out.append(if (has2) alphabet[triple and 0x3F] else '=')
            i += 3
        }
        return out.toString()
    }

    fun decodeBase64(encoded: String): String? {
        return try {
            val clean = encoded.trim().filter { !it.isWhitespace() }
            if (clean.isEmpty()) return ""
            decodeBase64Url(clean)
        } catch (_: Exception) {
            null
        }
    }

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(StandardCharsets.UTF_8))
        return digest.joinToString("") { "%02x".format(Locale.US, it) }
    }

    /**
     * Deterministic offline log & stacktrace analyzer for Nginx, PHP, MySQL, Kotlin, and Node logs.
     */
    fun analyzeErrorLog(rawLog: String): LogAnalysisSummary {
        if (rawLog.isBlank()) return LogAnalysisSummary()
        val lines = rawLog.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val errorLines = lines.filter { line ->
            val l = line.lowercase(Locale.US)
            l.contains("error") || l.contains("exception") || l.contains("fatal") ||
                l.contains("502 bad gateway") || l.contains("504 gateway") || l.contains("refused")
        }
        val warningLines = lines.filter { line ->
            val l = line.lowercase(Locale.US)
            (l.contains("warn") || l.contains("deprecated") || l.contains("timeout")) && line !in errorLines
        }
        val joined = rawLog.lowercase(Locale.US)
        val hints = mutableListOf<String>()
        if (joined.contains("502 bad gateway") || joined.contains("connection refused") || joined.contains("php-fpm")) {
            hints += "Upstream service unreachable: check `systemctl status php8.2-fpm` or upstream container port binding."
        }
        if (joined.contains("outofmemoryerror") || joined.contains("allowed memory size")) {
            hints += "Memory exhaustion detected: inspect heap/PHP memory_limit and recent large batch queries."
        }
        if (joined.contains("sqlstate") || joined.contains("mysql") || joined.contains("deadlock")) {
            hints += "Database error detected: check connection pool limits, missing indexes, or credentials."
        }
        if (joined.contains("ssl") || joined.contains("certificate") || joined.contains("x509")) {
            hints += "TLS/SSL issue detected: verify certificate chain expiry and Nginx ssl_certificate paths."
        }
        if (joined.contains("nullpointerexception") || joined.contains("cannot read propert")) {
            hints += "Null dereference detected: guard optional API/DB fields before property access."
        }
        if (hints.isEmpty() && errorLines.isNotEmpty()) {
            hints += "Inspect the first error frame above or tap 'Explain with Apex AI' for deeper root-cause analysis."
        }

        return LogAnalysisSummary(
            totalLines = lines.size,
            errorCount = errorLines.size,
            warningCount = warningLines.size,
            topErrorLines = errorLines.distinct().take(5),
            hints = hints
        )
    }

    val codeTemplates: List<CodeFileTemplate> = listOf(
        CodeFileTemplate(
            title = "Blank File",
            fileName = "Main.kt",
            folderPath = "src/",
            language = "Kotlin",
            content = "// New file\n"
        ),
        CodeFileTemplate(
            title = "PHP 8 REST Endpoint",
            fileName = "health.php",
            folderPath = "api/v1/",
            language = "PHP",
            content = """<?php
declare(strict_types=1);
header('Content-Type: application/json; charset=utf-8');

echo json_encode([
    'status' => 'ok',
    'service' => 'apex-api',
    'timestamp_utc' => gmdate('c'),
], JSON_PRETTY_PRINT);
"""
        ),
        CodeFileTemplate(
            title = "Nginx Reverse Proxy + TLS",
            fileName = "app.nginx.conf",
            folderPath = "infra/nginx/",
            language = "Bash",
            content = """server {
    listen 443 ssl http2;
    server_name api.example.com;

    ssl_certificate /etc/letsencrypt/live/api.example.com/fullchain.pem;
    ssl_certificate_key /etc/letsencrypt/live/api.example.com/privkey.pem;

    location / {
        proxy_pass http://127.0.0.1:8080;
        proxy_set_header Host ${'$'}host;
        proxy_set_header X-Real-IP ${'$'}remote_addr;
        proxy_set_header X-Forwarded-Proto https;
    }
}
"""
        ),
        CodeFileTemplate(
            title = "Kotlin Compose Screen",
            fileName = "FeatureScreen.kt",
            folderPath = "app/src/main/java/",
            language = "Kotlin",
            content = """import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun FeatureScreen(title: String) {
    Column(modifier = Modifier.fillMaxSize().padding(16.dp)) {
        Text(text = title, style = MaterialTheme.typography.headlineSmall)
    }
}
"""
        ),
        CodeFileTemplate(
            title = "MySQL Daily Backup Script",
            fileName = "backup_mysql.sh",
            folderPath = "scripts/",
            language = "Bash",
            content = """#!/usr/bin/env bash
set -euo pipefail
STAMP=${'$'}(date -u +"%Y%m%d_%H%M%S")
OUT="/var/backups/db_${'$'}{STAMP}.sql.gz"
mysqldump --single-transaction --quick "${'$'}{DB_NAME}" | gzip > "${'$'}{OUT}"
sha256sum "${'$'}{OUT}" > "${'$'}{OUT}.sha256"
echo "Backup verified: ${'$'}{OUT}"
"""
        )
    )

    /**
     * Parses and explains standard 5-field Unix cron expressions (`min hour dom mon dow`).
     */
    fun explainCronExpression(expression: String): CronExplanation {
        val parts = expression.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (parts.size != 5) {
            return CronExplanation(
                isValid = false,
                summary = "",
                error = "Standard Unix cron requires exactly 5 fields: minute hour day-of-month month day-of-week."
            )
        }
        val ranges = listOf(
            "Minute" to (0..59),
            "Hour" to (0..23),
            "Day of month" to (1..31),
            "Month" to (1..12),
            "Day of week" to (0..7)
        )
        parts.forEachIndexed { idx, token ->
            val (fieldName, range) = ranges[idx]
            if (!isValidCronToken(token, range)) {
                return CronExplanation(
                    isValid = false,
                    summary = "",
                    error = "Invalid $fieldName field '$token' (expected ${range.first}-${range.last}, *, or */step)."
                )
            }
        }
        val (min, hour, dom, mon, dow) = parts
        val summary = when {
            expression.trim() == "* * * * *" -> "Runs every minute."
            min.startsWith("*/") && hour == "*" && dom == "*" && mon == "*" && dow == "*" ->
                "Runs every ${min.removePrefix("*/")} minutes."
            min == "0" && hour.startsWith("*/") && dom == "*" && mon == "*" && dow == "*" ->
                "Runs every ${hour.removePrefix("*/")} hours on the hour."
            dom == "*" && mon == "*" && dow == "*" && min.all { it.isDigit() } && hour.all { it.isDigit() } ->
                "Runs daily at ${hour.padStart(2, '0')}:${min.padStart(2, '0')}."
            dom == "*" && mon == "*" && dow != "*" && min.all { it.isDigit() } && hour.all { it.isDigit() } ->
                "Runs at ${hour.padStart(2, '0')}:${min.padStart(2, '0')} on weekday(s) ${describeDow(dow)}."
            else ->
                "Runs at minute $min, hour $hour, day-of-month $dom, month $mon, day-of-week ${describeDow(dow)}."
        }
        return CronExplanation(isValid = true, summary = summary)
    }

    private fun isValidCronToken(token: String, range: IntRange): Boolean {
        return token.split(",").all { part ->
            when {
                part == "*" -> true
                part.startsWith("*/") -> {
                    val step = part.removePrefix("*/").toIntOrNull()
                    step != null && step > 0 && step <= range.last
                }
                part.contains("-") -> {
                    val bounds = part.split("-")
                    if (bounds.size != 2) false else {
                        val a = bounds[0].toIntOrNull()
                        val b = bounds[1].toIntOrNull()
                        a != null && b != null && a in range && b in range && a <= b
                    }
                }
                else -> {
                    val num = part.toIntOrNull()
                    num != null && num in range
                }
            }
        }
    }

    private fun describeDow(dow: String): String {
        val names = mapOf(
            "0" to "Sun", "1" to "Mon", "2" to "Tue", "3" to "Wed",
            "4" to "Thu", "5" to "Fri", "6" to "Sat", "7" to "Sun"
        )
        return names[dow] ?: dow
    }

    /**
     * Offline SQL query formatter and production safety inspector.
     * Uppercases major clauses, breaks clauses onto structured lines, and flags high-risk statements.
     */
    fun formatAndInspectSql(rawSql: String): SqlInspectionResult {
        val trimmed = rawSql.trim()
        if (trimmed.isEmpty()) {
            return SqlInspectionResult(formattedSql = "", statementType = "Empty", warnings = emptyList())
        }
        val normalizedSpace = trimmed.replace(Regex("\\s+"), " ")
        val upper = normalizedSpace.uppercase(Locale.US)
        val stmtType = when {
            upper.startsWith("SELECT") || upper.startsWith("WITH") -> "SELECT"
            upper.startsWith("INSERT") -> "INSERT"
            upper.startsWith("UPDATE") -> "UPDATE"
            upper.startsWith("DELETE") -> "DELETE"
            upper.startsWith("CREATE") -> "DDL (CREATE)"
            upper.startsWith("ALTER") -> "DDL (ALTER)"
            upper.startsWith("DROP") || upper.startsWith("TRUNCATE") -> "DESTRUCTIVE DDL"
            else -> "SQL"
        }

        val warnings = mutableListOf<String>()
        val hasWhere = Regex("\\bWHERE\\b").containsMatchIn(upper)
        if ((stmtType == "DELETE" || stmtType == "UPDATE") && !hasWhere) {
            warnings += "CRITICAL: $stmtType statement has no WHERE clause and will affect EVERY row."
        }
        if (Regex("\\b(DROP\\s+TABLE|DROP\\s+DATABASE|TRUNCATE)\\b").containsMatchIn(upper)) {
            warnings += "DESTRUCTIVE: DROP/TRUNCATE detected — verify a restore-tested backup before running."
        }
        if (Regex("\\bSELECT\\s+\\*").containsMatchIn(upper)) {
            warnings += "Performance: Avoid SELECT * in production APIs; project explicit columns."
        }
        if (stmtType == "SELECT" && !Regex("\\bLIMIT\\b").containsMatchIn(upper)) {
            warnings += "Hint: Consider adding LIMIT when querying large production tables."
        }

        var formatted = normalizedSpace
        val newlineClauses = listOf(
            "LEFT OUTER JOIN", "RIGHT OUTER JOIN", "INNER JOIN", "LEFT JOIN", "RIGHT JOIN",
            "FULL JOIN", "CROSS JOIN", "JOIN",
            "FROM", "WHERE", "GROUP BY", "HAVING", "ORDER BY", "LIMIT", "OFFSET",
            "SET", "VALUES", "UNION ALL", "UNION"
        )
        newlineClauses.forEach { clause ->
            val regex = Regex("(?i)\\s+\\b${clause.replace(" ", "\\s+")}\\b")
            formatted = formatted.replace(regex, "\n$clause")
        }
        // Uppercase leading keywords cleanly
        listOf("SELECT", "INSERT INTO", "UPDATE", "DELETE FROM", "DELETE", "CREATE TABLE", "ALTER TABLE", "DROP TABLE", "AND", "OR").forEach { kw ->
            val regex = Regex("(?i)\\b${kw.replace(" ", "\\s+")}\\b")
            formatted = formatted.replace(regex, kw)
        }

        return SqlInspectionResult(
            formattedSql = formatted.trim(),
            statementType = stmtType,
            warnings = warnings
        )
    }
}

data class CodeFileTemplate(
    val title: String,
    val fileName: String,
    val folderPath: String,
    val language: String,
    val content: String
)

data class CronExplanation(
    val isValid: Boolean,
    val summary: String,
    val error: String? = null
)

data class SqlInspectionResult(
    val formattedSql: String,
    val statementType: String,
    val warnings: List<String> = emptyList()
)


