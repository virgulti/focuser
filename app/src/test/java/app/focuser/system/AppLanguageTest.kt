package app.focuser.system

import org.junit.Assert.assertEquals
import org.junit.Test

class AppLanguageTest {
    @Test fun mapsTags() {
        assertEquals(AppLanguage.ITALIAN, AppLanguage.fromTag("it"))
        assertEquals(AppLanguage.ITALIAN, AppLanguage.fromTag("it-IT"))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("en-GB"))
    }

    @Test fun unknownOrEmptyIsEnglish() {
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag(null))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag(""))
        assertEquals(AppLanguage.ENGLISH, AppLanguage.fromTag("fr"))
    }
}
