package com.derekflores.contractorofficepro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.derekflores.contractorofficepro.BuildConfig
import com.derekflores.contractorofficepro.R
import com.derekflores.contractorofficepro.model.AppLanguage
import com.derekflores.contractorofficepro.sync.SyncEngine
import com.derekflores.contractorofficepro.util.nilIfBlank
import kotlinx.coroutines.launch
import java.math.BigDecimal
import java.math.RoundingMode

@Composable
fun SettingsScreen(biggerText: Boolean, onBiggerText: (Boolean) -> Unit) {
    val ws = LocalWorkspace.current
    val orgs by ws.repo.store.organizations.rows.collectAsState()
    val org = orgs[ws.repo.orgId]
    val status by ws.sync.status.collectAsState()
    val pending by ws.sync.pendingCount.collectAsState()
    val scope = rememberCoroutineScope()

    var name by remember(org?.id) { mutableStateOf(org?.name.orEmpty()) }
    var cslb by remember(org?.id) { mutableStateOf(org?.cslbLicense.orEmpty()) }
    var phone by remember(org?.id) { mutableStateOf(org?.phone.orEmpty()) }
    var email by remember(org?.id) { mutableStateOf(org?.email.orEmpty()) }
    var address by remember(org?.id) { mutableStateOf(org?.address.orEmpty()) }
    var tax by remember(org?.id) { mutableStateOf(org?.taxRate?.multiply(BigDecimal(100))?.stripTrailingZeros()?.toPlainString().orEmpty()) }
    var language by remember(org?.id) { mutableStateOf(AppLanguage.of(org?.defaultLanguage)) }
    // "7.25" or "7,25", 0–25 %, stored as a fraction.
    val taxRate = tax.trim().replace("%", "").replace(",", ".").let { if (it.isEmpty()) BigDecimal.ZERO else it.toBigDecimalOrNull() }
        ?.takeIf { it >= BigDecimal.ZERO && it <= BigDecimal(25) }?.divide(BigDecimal(100))?.setScale(5, RoundingMode.HALF_UP)
    val changed = org != null && (name != org.name || cslb != org.cslbLicense.orEmpty() || phone != org.phone.orEmpty() ||
        email != org.email.orEmpty() || address != org.address.orEmpty() || language.code != org.defaultLanguage ||
        (taxRate != null && taxRate.compareTo(org.taxRate) != 0))

    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = TabBarClearance),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        LargeTitle(stringResource(R.string.settings_title))
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Grouped(stringResource(R.string.settings_section_business), stringResource(R.string.business_cslb_hint) + " " +
                    stringResource(R.string.business_customer_language_hint)) {
                FormField(name, { name = it }, stringResource(R.string.business_field_name)); RowDivider()
                FormField(cslb, { cslb = it }, stringResource(R.string.business_field_cslb)); RowDivider()
                FormField(phone, { phone = it }, stringResource(R.string.business_field_phone), KeyboardType.Phone); RowDivider()
                FormField(email, { email = it }, stringResource(R.string.business_field_email), KeyboardType.Email); RowDivider()
                FormField(address, { address = it }, stringResource(R.string.business_field_address), singleLine = false); RowDivider()
                LabeledField(stringResource(R.string.business_field_tax), tax, { tax = it }, KeyboardType.Decimal); RowDivider()
                PickerRow(stringResource(R.string.business_field_customer_language), language, AppLanguage.entries,
                          { stringResource(if (it == AppLanguage.ES) R.string.language_es else R.string.language_en) }, { language = it })
            }
            if (taxRate == null) Text(stringResource(R.string.business_error_tax), color = Theme.colors.danger, modifier = Modifier.padding(horizontal = 8.dp))
            if (changed) BigButton(stringResource(R.string.common_save), enabled = name.isNotBlank() && taxRate != null, onClick = {
                ws.repo.saveOrganization {
                    it.copy(name = name.trim(), cslbLicense = cslb.nilIfBlank(), phone = phone.nilIfBlank(),
                            email = email.trim().lowercase().nilIfBlank(), address = address.nilIfBlank(),
                            taxRate = taxRate ?: it.taxRate, defaultLanguage = language.code)
                }
            })
            Grouped(stringResource(R.string.settings_section_display), stringResource(R.string.app_language_hint)) {
                PickerRow(stringResource(R.string.app_language), AppLanguageSetting.current(), AppLanguage.entries,
                          { AppLanguageSetting.nativeName(it) }, { AppLanguageSetting.set(it) }, tag = "settings-app-language")
                RowDivider()
                ToggleRow(stringResource(R.string.settings_bigger_text), biggerText, onBiggerText, hint = stringResource(R.string.settings_bigger_text_hint))
            }
            Grouped(stringResource(R.string.settings_section_sync)) {
                ListRow(chevron = false) {
                    Text(stringResource(when (status) {
                        SyncEngine.Status.SYNCING -> R.string.sync_status_syncing
                        SyncEngine.Status.OFFLINE -> R.string.sync_status_offline
                        SyncEngine.Status.FAILED -> R.string.sync_status_failed
                        SyncEngine.Status.IDLE -> if (pending == 0) R.string.sync_status_up_to_date else R.string.sync_status_never
                    }), fontSize = 17.sp, modifier = Modifier.weight(1f))
                }
                if (pending > 0) { RowDivider(); ListRow(chevron = false) {
                    Text(pluralStringResource(R.plurals.sync_pending, pending, pending), color = Theme.colors.muted) } }
                RowDivider()
                ListRow({ scope.launch { ws.sync.syncNow() } }, chevron = false) {
                    Text(stringResource(R.string.settings_sync_now), color = Theme.colors.accent, fontSize = 17.sp)
                }
            }
            Grouped(stringResource(R.string.settings_section_about)) {
                LabeledRow(stringResource(R.string.settings_account), stringResource(R.string.settings_account_anonymous)); RowDivider()
                LabeledRow(stringResource(R.string.settings_version), "${BuildConfig.VERSION_NAME} (Android)")
            }
        }
    }
}

@Composable
private fun field(label: String, value: String, keyboard: KeyboardType = KeyboardType.Text, onChange: (String) -> Unit) {
    OutlinedTextField(value, onChange, label = { Text(label) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                      keyboardOptions = KeyboardOptions(keyboardType = keyboard))
}
