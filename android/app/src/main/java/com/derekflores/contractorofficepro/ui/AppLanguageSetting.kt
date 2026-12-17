package com.derekflores.contractorofficepro.ui

import androidx.appcompat.app.AppCompatDelegate
import androidx.core.os.LocaleListCompat
import com.derekflores.contractorofficepro.model.AppLanguage
import java.util.Locale

/**
 * The language of the app's own screens (what the contractor reads). Separate from each customer's language.
 * Stored by the system per app (also editable in Android Settings → Apps → Contractor Office Pro → Language).
 */
object AppLanguageSetting {
    fun current(): AppLanguage {
        val chosen = AppCompatDelegate.getApplicationLocales()
        val tag = if (chosen.isEmpty) Locale.getDefault().language else chosen[0]?.language
        return if (tag == "es") AppLanguage.ES else AppLanguage.EN
    }

    /** Switches every screen immediately (the activity is recreated by AppCompat). */
    fun set(language: AppLanguage) {
        if (current() == language && !AppCompatDelegate.getApplicationLocales().isEmpty) return
        AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(language.code))
    }

    /** Language names are shown in their own language, so anyone can find theirs. */
    fun nativeName(language: AppLanguage) = if (language == AppLanguage.ES) "Español" else "English"
}
