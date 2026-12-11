package app.gamenative.wow.ui

import app.gamenative.R
import org.junit.Assert.assertEquals
import org.junit.Test

class LoginTileTest {

    @Test
    fun browserLoginWinsOverSavedLogin() {
        assertEquals(R.string.fw_browser_sign_in_on_play, loginTileRes(browserLogin = true, hasSavedLogin = false))
        assertEquals(R.string.fw_browser_sign_in_on_play, loginTileRes(browserLogin = true, hasSavedLogin = true))
    }

    @Test
    fun savedLoginThenNone() {
        assertEquals(R.string.fw_login_saved_on_this_device, loginTileRes(browserLogin = false, hasSavedLogin = true))
        assertEquals(R.string.fw_no_login_saved, loginTileRes(browserLogin = false, hasSavedLogin = false))
    }
}
