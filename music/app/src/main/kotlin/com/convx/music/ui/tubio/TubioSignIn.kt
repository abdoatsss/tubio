/**
 * Tubio Music (C) 2026
 * Licensed under GPL-3.0 | See git history for contributors
 */

package com.convx.music.ui.tubio

import android.annotation.SuppressLint
import android.net.Uri
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.datastore.preferences.core.edit
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.convx.music.constants.DataSyncIdKey
import com.convx.music.constants.InnerTubeCookieKey
import com.convx.music.constants.VisitorDataKey
import com.convx.music.utils.dataStore
import com.music.innertube.YouTube
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val SESSION_COOKIES = setOf("SAPISID", "APISID", "SID", "__Secure-1PSID", "__Secure-3PSID", "__Secure-3PAPISID")

private fun String.hasAccountSession(): Boolean =
    split(';').any { it.trim().substringBefore('=') in SESSION_COOKIES }

/** Google sign-in for YouTube Music; stores the session the Convx engine already reads. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun SignInScreen(onDone: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var web by remember { mutableStateOf<WebView?>(null) }

    BackHandler(enabled = web?.canGoBack() == true) { web?.goBack() }

    Column(Modifier.fillMaxSize().background(LocalTubioColors.current.canvas)) {
        TText(
            "Sign in to YouTube Music. Use the arrows to move and OK to type; Back leaves.",
            tubioText(13f),
            Modifier.padding(horizontal = 24.dp, vertical = 10.dp),
            color = LocalTubioColors.current.textSecondary,
        )
        AndroidView(
            modifier = Modifier.fillMaxWidth().weight(1f),
            factory = { viewContext ->
                WebView(viewContext).apply {
                    var visitorData = ""
                    var dataSyncId = ""
                    var done = false
                    isFocusable = true
                    isFocusableInTouchMode = true
                    settings.javaScriptEnabled = true
                    settings.domStorageEnabled = true
                    // Google refuses sign-in from pages that identify as an embedded WebView.
                    settings.userAgentString = settings.userAgentString.replace("; wv", "")
                    if (WebViewFeature.isFeatureSupported(WebViewFeature.REQUESTED_WITH_HEADER_ALLOW_LIST)) {
                        WebSettingsCompat.setRequestedWithHeaderOriginAllowList(settings, emptySet())
                    }
                    addJavascriptInterface(
                        object {
                            @JavascriptInterface
                            fun visitor(value: String?) {
                                if (!value.isNullOrBlank() && value != "undefined") visitorData = Uri.decode(value)
                            }

                            @JavascriptInterface
                            fun dataSync(value: String?) {
                                if (!value.isNullOrBlank() && value != "undefined") dataSyncId = Uri.decode(value)
                            }
                        },
                        "Tubio",
                    )
                    webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView, url: String?) {
                            if (url?.startsWith("https://music.youtube.com") != true) return
                            view.evaluateJavascript(
                                "Tubio.visitor(window.yt&&yt.config_.VISITOR_DATA);Tubio.dataSync(window.yt&&yt.config_.DATASYNC_ID)",
                                null,
                            )
                            val cookie = CookieManager.getInstance().getCookie(url) ?: return
                            if (done || !cookie.hasAccountSession()) return
                            done = true
                            scope.launch {
                                var waited = 0
                                while (visitorData.isBlank() && waited < 5_000) {
                                    delay(100)
                                    waited += 100
                                }
                                if (visitorData.isBlank()) {
                                    done = false
                                    return@launch
                                }
                                context.dataStore.edit {
                                    it[InnerTubeCookieKey] = cookie
                                    it[VisitorDataKey] = visitorData
                                    it[DataSyncIdKey] = dataSyncId
                                }
                                YouTube.cookie = cookie
                                YouTube.visitorData = visitorData
                                YouTube.dataSyncId = dataSyncId.ifBlank { null }
                                onDone()
                            }
                        }
                    }
                    web = this
                    loadUrl("https://accounts.google.com/ServiceLogin?continue=https%3A%2F%2Fmusic.youtube.com")
                    requestFocus()
                }
            },
            onRelease = { it.destroy() },
        )
    }
}
