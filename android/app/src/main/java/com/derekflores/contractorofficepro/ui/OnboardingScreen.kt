package com.derekflores.contractorofficepro.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.derekflores.contractorofficepro.R
import com.derekflores.contractorofficepro.model.AppLanguage
import com.derekflores.contractorofficepro.session.Session
import kotlinx.coroutines.launch

/** First run: business name + your name, then straight into the app. */
@Composable
fun OnboardingScreen(session: Session) {
    // rememberSaveable: choosing a language recreates the screen; typed text must survive it.
    var business by rememberSaveable { mutableStateOf("") }
    var owner by rememberSaveable { mutableStateOf("") }
    val language = AppLanguageSetting.current()
    var working by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    Column(
        Modifier.fillMaxSize().statusBarsPadding().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(stringResource(R.string.org_setup_your_language), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 24.dp))
        AppLanguageButtons()
        Text(stringResource(R.string.org_setup_title), fontSize = 32.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 16.dp))
        Text(stringResource(R.string.org_setup_subtitle), fontSize = 18.sp, color = Theme.colors.muted)
        OutlinedTextField(business, { business = it }, label = { Text(stringResource(R.string.org_setup_business_name)) },
                          singleLine = true, modifier = Modifier.fillMaxWidth().testTag("business-name"))
        OutlinedTextField(owner, { owner = it }, label = { Text(stringResource(R.string.org_setup_your_name)) },
                          singleLine = true, modifier = Modifier.fillMaxWidth().testTag("owner-name"))
        if (failed) Text(stringResource(R.string.auth_error_org_setup), color = Theme.colors.danger)
        BigButton(stringResource(R.string.org_setup_continue), enabled = !working && business.isNotBlank() && owner.isNotBlank(),
                  tag = "org-continue", onClick = {
            working = true; failed = false
            scope.launch {
                failed = !session.createBusiness(business, owner, language)
                working = false
            }
        })
    }
}

@Composable
fun LanguagePicker(selected: AppLanguage, onSelect: (AppLanguage) -> Unit) {
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
        AppLanguage.entries.forEachIndexed { index, language ->
            SegmentedButton(
                selected = selected == language, onClick = { onSelect(language) },
                shape = SegmentedButtonDefaults.itemShape(index, AppLanguage.entries.size),
                colors = SegmentedButtonDefaults.colors(activeContainerColor = Theme.colors.accentSoft),
            ) { Text(stringResource(if (language == AppLanguage.EN) R.string.language_en else R.string.language_es)) }
        }
    }
}


/** Two big buttons, each in its own language. Tapping one switches every screen right away. */
@Composable
fun AppLanguageButtons() {
    val current = AppLanguageSetting.current()
    androidx.compose.foundation.layout.Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AppLanguage.entries.forEach { language ->
            ChoicePill(AppLanguageSetting.nativeName(language), current == language, { AppLanguageSetting.set(language) },
                       modifier = Modifier.weight(1f), tag = "app-language-${language.code}")
        }
    }
}
