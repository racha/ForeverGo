package app.gamenative.ui.screen.wow.auth

import android.webkit.WebView
import android.graphics.Bitmap
import android.net.http.SslError
import android.webkit.WebSettings
import androidx.compose.ui.unit.dp
import android.webkit.WebViewClient
import androidx.compose.ui.Modifier
import java.io.ByteArrayInputStream
import androidx.compose.ui.Alignment
import android.webkit.SslErrorHandler
import android.annotation.SuppressLint
import android.webkit.WebResourceError
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import android.webkit.WebResourceRequest
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.window.Dialog
import android.webkit.WebResourceResponse
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalContext
import java.util.concurrent.atomic.AtomicBoolean
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.filled.Lock
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth

import app.gamenative.R
import app.gamenative.wow.ui.theme.Fw
import app.gamenative.wow.ui.components.FwButton
import app.gamenative.wow.ui.components.FwButtonKind

/**
 * Shows Battle.net's own page and reads only its final navigation address.
 * The ST redirect contract follows Scuffle's MIT-licensed browser login implementation.
 */
@SuppressLint("SetJavaScriptEnabled") // Battle.net's sign-in page requires JavaScript.
@Composable
internal fun BattleNetWebDialog(
    url: String,
    onTicket: (ByteArray) -> Unit,
    onCancel: () -> Unit,
    onError: (String) -> Unit,
) {
    val context = LocalContext.current
    val ticketCallback by rememberUpdatedState(onTicket)
    val cancelCallback by rememberUpdatedState(onCancel)
    val errorCallback by rememberUpdatedState(onError)
    val completed = remember(url) { AtomicBoolean(false) }
    if (!BrowserAuthUrl.isInitialUrl(url)) {
        LaunchedEffect(url) {
            if (completed.compareAndSet(false, true)) errorCallback(context.getString(R.string.fw_browser_login_bad_address))
        }
        return
    }

    var origin by remember(url) { mutableStateOf(BrowserAuthUrl.displayOrigin(url) ?: "Battle.net") }
    val webView = remember(url) {
        WebView(context).apply {
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                allowFileAccess = false
                allowContentAccess = false
                @Suppress("DEPRECATION")
                allowFileAccessFromFileURLs = false
                @Suppress("DEPRECATION")
                allowUniversalAccessFromFileURLs = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                setSupportMultipleWindows(false)
                javaScriptCanOpenWindowsAutomatically = false
                cacheMode = WebSettings.LOAD_NO_CACHE
                // A fresh sign-in loops /login/password after the authenticator step in an embedded WebView; present as mobile Chrome.
                userAgentString = userAgentString.replace("; wv)", ")").replace(Regex("Version/\\S+ "), "")
                @Suppress("DEPRECATION")
                saveFormData = false
            }
            // Battle.net's login keeps its flow state in cookies; without them it bounces /login/password back to itself.
            val cookies = android.webkit.CookieManager.getInstance()
            cookies.setAcceptCookie(true)
            cookies.setAcceptThirdPartyCookies(this, true)
            webViewClient = object : WebViewClient() {
                private fun fail(view: WebView, message: String) {
                    view.stopLoading()
                    if (completed.compareAndSet(false, true)) errorCallback(message)
                }

                /** Hands over the ticket when [address] is the sign-in callback. Returns whether it was. */
                private fun takeTicket(view: WebView, address: String): Boolean {
                    val ticket = BrowserAuthUrl.ticket(address) ?: return false
                    view.stopLoading()
                    if (completed.compareAndSet(false, true)) ticketCallback(ticket) else ticket.fill(0)
                    return true
                }

                private fun navigate(view: WebView, address: String): Boolean {
                    if (completed.get()) return true
                    if (takeTicket(view, address)) return true
                    // WebView reports about:blank as a page start while it sets up; that isn't a navigation away.
                    if (address == "about:blank") return true
                    if (!BrowserAuthUrl.isNavigationUrl(address)) {
                        BattleNetBrowserLogin.note("sign-in page refused ${BrowserAuthUrl.describe(address)}")
                        fail(view, context.getString(R.string.fw_browser_login_bad_redirect))
                        return true
                    }
                    origin = BrowserAuthUrl.displayOrigin(address) ?: "Battle.net"
                    BattleNetBrowserLogin.note("sign-in page step ${trace(address)}")
                    return false
                }

                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean {
                    if (!request.isForMainFrame) return !request.url.scheme.equals("https", ignoreCase = true)
                    return navigate(view, request.url.toString())
                }

                override fun onPageStarted(view: WebView, address: String, favicon: Bitmap?) {
                    // Covers navigations for which WebView does not invoke shouldOverrideUrlLoading (e.g. POST).
                    navigate(view, address)
                }

                override fun shouldInterceptRequest(view: WebView, request: WebResourceRequest): WebResourceResponse? {
                    if (request.isForMainFrame) BattleNetBrowserLogin.note("sign-in request ${request.method} ${trace(request.url.toString())} cookies ${cookieNames(request.url.toString())}")
                    if (request.isForMainFrame && !BrowserAuthUrl.isNavigationUrl(request.url.toString())) {
                        // No network request is made to the localhost callback or another unapproved origin.
                        return WebResourceResponse("text/plain", "UTF-8", ByteArrayInputStream(ByteArray(0)))
                    }
                    return null
                }

                override fun onReceivedSslError(view: WebView, handler: SslErrorHandler, error: SslError) {
                    handler.cancel()
                    fail(view, context.getString(R.string.fw_browser_login_insecure))
                }

                override fun onReceivedError(view: WebView, request: WebResourceRequest, error: WebResourceError) {
                    if (!request.isForMainFrame || completed.get()) return
                    // The callback address (http://localhost:0/?ST=...) is not a real server, so Chromium can report
                    // it as a failed load instead of handing it to shouldOverrideUrlLoading. It carries the ticket
                    // all the same, and passes the same strict check as any other navigation.
                    if (takeTicket(view, request.url.toString())) return
                    BattleNetBrowserLogin.note("sign-in page failed at ${trace(request.url.toString())}")
                    // The error code and name only, never the URL: they are what a bug report needs.
                    fail(view, context.getString(R.string.fw_browser_login_load_failed) + " (${error.description}, code ${error.errorCode})")
                }

                override fun onReceivedHttpError(view: WebView, request: WebResourceRequest, errorResponse: WebResourceResponse) {
                    if (!request.isForMainFrame || completed.get()) return
                    if (takeTicket(view, request.url.toString())) return
                    fail(view, context.getString(R.string.fw_browser_login_page_failed) + " (HTTP ${errorResponse.statusCode})")
                }
            }
            loadUrl(url)
        }
    }
    DisposableEffect(webView) {
        onDispose {
            completed.set(true)
            webView.stopLoading()
            webView.webViewClient = WebViewClient()
            webView.removeAllViews()
            webView.destroy()
        }
    }
    val cancel = {
        if (completed.compareAndSet(false, true)) {
            webView.stopLoading()
            cancelCallback()
        }
    }
    Dialog(onDismissRequest = cancel, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = Fw.Ground) {
            Column(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxWidth().height(48.dp).background(Fw.Rail)) {
                    Row(
                        Modifier
                            .weight(1f)
                            .fillMaxWidth()
                            .padding(start = 16.dp, end = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        if (origin.startsWith("https://")) {
                            Icon(
                                imageVector = Icons.Filled.Lock,
                                contentDescription = null,
                                tint = Fw.Ok,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                        Text(
                            text = origin,
                            modifier = Modifier.weight(1f),
                            style = Fw.Data.copy(color = Fw.Bone),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        FwButton(stringResource(R.string.cancel), cancel, kind = FwButtonKind.Ghost)
                    }
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Color(0xFF1C2B36)))
                }
                AndroidView(factory = { webView }, modifier = Modifier.weight(1f).fillMaxSize())
            }
        }
    }
}

// Host, path and query parameter names only: enough to follow a redirect chain without logging tickets or codes.
private fun trace(address: String): String {
    val uri = android.net.Uri.parse(address)
    val names = runCatching { uri.queryParameterNames.joinToString(",") }.getOrDefault("").take(120)
    return "${uri.host}${uri.path.orEmpty().take(80)} [$names]"
}

private fun cookieNames(address: String): String = android.webkit.CookieManager.getInstance().getCookie(address)
    ?.split(';')?.map { it.substringBefore('=').trim() }?.filter { it.isNotEmpty() }?.joinToString(",")?.take(300) ?: "none"
