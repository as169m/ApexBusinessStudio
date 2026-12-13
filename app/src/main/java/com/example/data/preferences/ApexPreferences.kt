package com.example.data.preferences

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.ApexThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.apexDataStore by preferencesDataStore(name = "apex_studio_prefs")

data class ApexSettingsState(
    val onboardingCompleted: Boolean = false,
    val activeCompanyId: String = "",
    val themeMode: ApexThemeMode = ApexThemeMode.DARK,
    val userRole: String = "Owner",
    val backendApiUrl: String = "",
    val maskFinancials: Boolean = false,
    val defaultInvoiceTemplateId: String = "gst_professional",
    val defaultInvoiceAccentHex: String = "#2563EB"
)

class ApexPreferences(private val context: Context) {
    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val ACTIVE_COMPANY_ID = stringPreferencesKey("active_company_id")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val USER_ROLE = stringPreferencesKey("user_role")
        val BACKEND_API_URL = stringPreferencesKey("backend_api_url")
        val MASK_FINANCIALS = booleanPreferencesKey("mask_financials")
        val DEFAULT_INVOICE_TEMPLATE = stringPreferencesKey("default_invoice_template")
        val DEFAULT_INVOICE_ACCENT = stringPreferencesKey("default_invoice_accent")
    }

    val settingsFlow: Flow<ApexSettingsState> = context.apexDataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME_MODE] ?: ApexThemeMode.DARK.name
        val theme = runCatching { ApexThemeMode.valueOf(themeStr) }.getOrDefault(ApexThemeMode.DARK)
        ApexSettingsState(
            onboardingCompleted = prefs[Keys.ONBOARDING_COMPLETED] ?: false,
            activeCompanyId = prefs[Keys.ACTIVE_COMPANY_ID] ?: "",
            themeMode = theme,
            userRole = prefs[Keys.USER_ROLE] ?: "Owner",
            backendApiUrl = prefs[Keys.BACKEND_API_URL] ?: "",
            maskFinancials = prefs[Keys.MASK_FINANCIALS] ?: false,
            defaultInvoiceTemplateId = prefs[Keys.DEFAULT_INVOICE_TEMPLATE] ?: "gst_professional",
            defaultInvoiceAccentHex = prefs[Keys.DEFAULT_INVOICE_ACCENT] ?: "#2563EB"
        )
    }

    suspend fun completeOnboarding(companyId: String, themeMode: ApexThemeMode, backendUrl: String) {
        context.apexDataStore.edit { prefs ->
            prefs[Keys.ONBOARDING_COMPLETED] = true
            prefs[Keys.ACTIVE_COMPANY_ID] = companyId
            prefs[Keys.THEME_MODE] = themeMode.name
            prefs[Keys.BACKEND_API_URL] = backendUrl
        }
    }

    suspend fun setActiveCompany(companyId: String) {
        context.apexDataStore.edit { it[Keys.ACTIVE_COMPANY_ID] = companyId }
    }

    suspend fun setThemeMode(themeMode: ApexThemeMode) {
        context.apexDataStore.edit { it[Keys.THEME_MODE] = themeMode.name }
    }

    suspend fun setUserRole(role: String) {
        context.apexDataStore.edit { it[Keys.USER_ROLE] = role }
    }

    suspend fun setBackendApiUrl(url: String) {
        context.apexDataStore.edit { it[Keys.BACKEND_API_URL] = url.trim() }
    }

    suspend fun setMaskFinancials(masked: Boolean) {
        context.apexDataStore.edit { it[Keys.MASK_FINANCIALS] = masked }
    }

    suspend fun setDefaultInvoiceTemplate(templateId: String, accentHex: String) {
        context.apexDataStore.edit {
            it[Keys.DEFAULT_INVOICE_TEMPLATE] = templateId
            it[Keys.DEFAULT_INVOICE_ACCENT] = accentHex
        }
    }
}
