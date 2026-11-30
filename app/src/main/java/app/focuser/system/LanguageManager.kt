package app.focuser.system

import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList

/** Supported UI languages. Adding one: values-xx/strings.xml, an entry here, a row in locales_config.xml. */
enum class AppLanguage(val tag: String, val nativeName: String) {
    ENGLISH("en", "English"),
    ITALIAN("it", "Italiano"),
    ;

    companion object {
        /** Maps a BCP-47 tag (or null/blank) to a language; unknown or empty means English. */
        fun fromTag(tag: String?): AppLanguage {
            val lang = tag?.substringBefore('-')?.substringBefore('_')?.lowercase()
            return entries.firstOrNull { it.tag == lang } ?: ENGLISH
        }
    }
}

/** Reads and writes the per-app language; the system persists it (not DataStore). */
class LanguageManager(private val context: Context) {
    private val localeManager get() = context.getSystemService(LocaleManager::class.java)

    fun current(): AppLanguage {
        val locales = localeManager.applicationLocales
        return if (locales.isEmpty) AppLanguage.ENGLISH else AppLanguage.fromTag(locales[0].toLanguageTag())
    }

    fun set(language: AppLanguage) {
        localeManager.applicationLocales = LocaleList.forLanguageTags(language.tag)
    }
}
