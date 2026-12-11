package app.gamenative.ui.screen.wow

import java.io.File
import timber.log.Timber
import android.util.Base64
import android.content.Context
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.isActive
import androidx.compose.ui.Modifier
import androidx.compose.ui.Alignment
import kotlinx.coroutines.Dispatchers
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CoroutineScope
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.AlertDialog
import androidx.compose.ui.res.stringResource
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.foundation.interaction.MutableInteractionSource

import app.gamenative.R
import app.gamenative.Crypto
import app.gamenative.wow.LoginVault
import app.gamenative.wow.ui.theme.Fw
import app.gamenative.wow.product.WowProduct
import app.gamenative.wow.ui.components.fwFocus
import app.gamenative.wow.ui.components.FwButton
import app.gamenative.wow.ui.theme.ForeverywhereTheme


object BattleNetSignIn {
    data class Login(val email: String, val password: String)

    fun load(context: Context): Login? {
        migrateLegacy(context)
        return try {
            LoginVault(context).load()?.let { (email, password) -> Login(email, password) }
        } catch (e: Exception) {
            Timber.w(e, "Saved Battle.net login unreadable, clearing it")
            forget(context)
            null
        }
    }

    /** Returns false (and logs why) when the device's keystore refuses; the app keeps running. */
    fun save(context: Context, login: Login): Boolean = try {
        LoginVault(context).save(login.email, login.password)
        prefs(context).edit().clear().commit()
        true
    } catch (e: Exception) {
        Timber.e(e, "Couldn't save the Battle.net login")
        false
    }

    fun forget(context: Context) {
        LoginVault(context).clear()
        prefs(context).edit().clear().commit()
    }

    /** Moves a login saved by the original app (plain-text email, AES-CBC password) into the vault. */
    private fun migrateLegacy(context: Context) {
        val prefs = prefs(context)
        val email = prefs.getString(KEY_EMAIL, null) ?: return
        val sealed = prefs.getString(KEY_PASSWORD, null)
        runCatching { sealed?.let { String(Crypto.decrypt(Base64.decode(it, Base64.NO_WRAP))) } }
            .getOrNull()
            ?.let { LoginVault(context).save(email, it) }
        prefs.edit().clear().commit()
    }

    fun writeLoginFile(gameRoot: File, product: WowProduct, login: Login) {
        try {
            val file = File(File(gameRoot, product.flavorDir), "login.txt")
            file.parentFile?.mkdirs()
            // Keeps the media scanner out of this folder, so only the game reads login.txt.
            File(file.parentFile, ".nomedia").takeUnless { it.exists() }?.createNewFile()
            file.delete()
            file.createNewFile()
            // Owner-only where the filesystem honours it (shared storage usually doesn't).
            file.setReadable(false, false)
            file.setReadable(true, true)
            file.setWritable(false, false)
            file.setWritable(true, true)
            file.writeText("${login.email}\n${login.password}\n")
        } catch (e: Exception) {
            Timber.e(e, "Failed to write login.txt")
        }
    }

    /** Wipes login.txt from every product folder, since a shared install can hold more than one. */
    fun removeLoginFile(gameRoot: File) {
        for (product in WowProduct.entries) {
            try {
                val file = File(File(gameRoot, product.flavorDir), "login.txt")
                if (file.exists()) {
                    file.writeBytes(ByteArray(file.length().coerceAtMost(4096).toInt()))
                    file.delete()
                }
            } catch (e: Exception) {
                Timber.e(e, "Failed to remove login.txt")
            }
        }
    }

    /**
     * Wipes login.txt once the login has gone through: a large Hotfix.log means the client is past login.
     * Leaving the game wipes it too, and [MAX_LIFETIME_MS] is the last resort. It can't go sooner, because the
     * game goes back to the file after the first read, and with an authenticator that can be long after start-up
     * (#57: wiping it 20 s after the first read ended in BLZ51914400 once the code was typed).
     */
    fun startLoginWatcher(gameRoot: File, product: WowProduct) {
        CoroutineScope(Dispatchers.IO).launch {
            val hotfixLog = File(File(gameRoot, product.flavorDir), "Logs/Hotfix.log")
            hotfixLog.delete()
            val deadline = System.currentTimeMillis() + MAX_LIFETIME_MS
            while (isActive && System.currentTimeMillis() < deadline) {
                delay(1000L)
                if (hotfixLog.exists() && hotfixLog.length() > 50_000L) {
                    removeLoginFile(gameRoot)
                    return@launch
                }
            }
            removeLoginFile(gameRoot)
        }
    }

    private fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    private const val PREFS = "battle_net_login"
    private const val KEY_EMAIL = "email"
    private const val KEY_PASSWORD = "password"
    // A fresh install's first start streams game data and plays the intro before the login screen, which
    // can take over three minutes (found on device by upstream).
    private const val MAX_LIFETIME_MS = 600_000L
}

@Composable
fun BattleNetCredentialDialog(
    onDismiss: () -> Unit,
    onConfirm: (BattleNetSignIn.Login) -> Unit,
) {
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    val emailFocus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    LaunchedEffect(Unit) {
        delay(DIALOG_SETTLE_MS)
        emailFocus.requestFocus()
        keyboard?.show()
    }
    val fieldColors = OutlinedTextFieldDefaults.colors(
        focusedContainerColor = Fw.Ground,
        unfocusedContainerColor = Fw.Ground,
        disabledContainerColor = Fw.Ground,
        focusedBorderColor = Fw.Accent,
        unfocusedBorderColor = Color(0xFF2E4351),
        focusedTextColor = Fw.Bone,
        unfocusedTextColor = Fw.Bone,
        focusedLabelColor = Fw.Ash,
        unfocusedLabelColor = Fw.Ash,
        cursorColor = Fw.Accent,
    )
    ForeverywhereTheme {
        AlertDialog(
            onDismissRequest = onDismiss,
            // No screenshots, recordings or recent-apps previews of the login form.
            properties = androidx.compose.ui.window.DialogProperties(securePolicy = androidx.compose.ui.window.SecureFlagPolicy.SecureOn),
            title = { Text(stringResource(R.string.fw_battle_net_login), style = Fw.Title.copy(fontSize = 18.sp)) },
            text = {
                Column(Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.fw_saved_encrypted_on_this_device_wow_will), style = Fw.Secondary)
                    Spacer(Modifier.height(12.dp))
                    OutlinedTextField(
                        value = email,
                        onValueChange = { email = it },
                        label = { Text(stringResource(R.string.fw_email)) },
                        singleLine = true,
                        textStyle = Fw.Text,
                        colors = fieldColors,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp).focusRequester(emailFocus),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        label = { Text(stringResource(R.string.fw_password)) },
                        singleLine = true,
                        textStyle = Fw.Text,
                        colors = fieldColors,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    )
                }
            },
            confirmButton = {
                FwButton(
                    stringResource(R.string.fw_save),
                    { onConfirm(BattleNetSignIn.Login(email.trim(), password)) },
                    enabled = email.isNotBlank() && password.isNotEmpty(),
                )
            },
            dismissButton = { CredentialQuietButton(stringResource(R.string.fw_cancel), onDismiss) },
            modifier = Modifier.widthIn(max = 420.dp),
            containerColor = Fw.Dialog,
            shape = Fw.SheetShape,
            tonalElevation = 0.dp,
        )
    }
}

@Composable
private fun CredentialQuietButton(text: String, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .heightIn(min = 44.dp)
            .fwFocus(interaction, Fw.Shape, lift = false)
            .clickable(interactionSource = interaction, indication = null, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Fw.Heading.copy(fontSize = 14.sp, color = Color(0xFFE6DCCB)), maxLines = 1)
    }
}

private const val DIALOG_SETTLE_MS = 300L
