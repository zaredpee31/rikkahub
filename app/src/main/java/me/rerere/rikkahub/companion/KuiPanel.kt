package me.rerere.rikkahub.companion

import android.annotation.SuppressLint
import android.content.Intent
import android.net.Uri
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import kotlinx.serialization.json.*
import java.util.UUID

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun KuiPanel(close: () -> Unit) {
    val scope = rememberCoroutineScope()
    val dismiss = rememberUpdatedState(close)
    val current = remember { mutableStateOf<WebView?>(null) }
    DisposableEffect(Unit) {
        onDispose {
            current.value?.apply {
                removeJavascriptInterface("Kui")
                stopLoading()
                destroy()
            }
            current.value = null
        }
    }
    Dialog(onDismissRequest = {
        val page = current.value
        if (page == null) dismiss.value.invoke() else page.evaluateJavascript("window.kuiBack ? window.kuiBack() : window.Kui.close()", null)
    }, properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false)) {
        val shape = RoundedCornerShape(20.dp)
        BoxWithConstraints(Modifier.widthIn(max = 454.dp).padding(12.dp)) {
            // The room is a 390 × 620 SVG. Short windows scroll instead of shrinking the controls.
            val panel = Modifier.fillMaxWidth().height(maxWidth * (620f / 390f))
                .clip(shape).border(1.dp, Color(0xFFAC91AB), shape)
            AndroidView(modifier = panel, factory = { ctx ->
                val page = WebView(ctx)
                page.setBackgroundColor(0xFFFFF9FA.toInt())
                current.value = page
                var allowed = emptySet<String>()
                page.settings.apply {
                    javaScriptEnabled = true
                    allowFileAccess = false
                    allowContentAccess = false
                    blockNetworkLoads = true
                    javaScriptCanOpenWindowsAutomatically = false
                }
                page.webViewClient = object : WebViewClient() {
                    override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest): Boolean = true
                }
                page.addJavascriptInterface(object {
                    @JavascriptInterface fun close() {
                        scope.launch { if (current.value === page) dismiss.value.invoke() }
                    }
                    @JavascriptInterface fun openGift(address: String) {
                        scope.launch {
                            if (current.value !== page || address !in allowed) return@launch
                            val link = Uri.parse(address)
                            if (link.scheme != "https" || link.host.isNullOrBlank() || link.userInfo != null) return@launch
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, link).addCategory(Intent.CATEGORY_BROWSABLE).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                                .onFailure { page.evaluateJavascript("notify('没有找到能打开作品的应用')", null) }
                        }
                    }
                    @JavascriptInterface fun post(raw: String) {
                        scope.launch {
                            val req = runCatching { Json.parseToJsonElement(raw).jsonObject }.getOrNull() ?: return@launch
                            val serial = req["serial"]?.jsonPrimitive?.intOrNull ?: return@launch
                            val body = buildJsonObject {
                                for (k in listOf("cmd", "rev", "who", "price")) req[k]?.let { put(k, it) }
                                put("id", UUID.randomUUID().toString())
                            }
                            val res = try {
                                StashApi.call("POST", "kui", body)
                            } catch (cancel: CancellationException) {
                                throw cancel
                            } catch (_: Exception) {
                                buildJsonObject { put("error", "未确认小葵的状态，请刷新后再操作") }
                            }
                            if (current.value !== page) return@launch
                            allowed = res["state"]?.jsonObject?.get("gifts")?.jsonArray.orEmpty().mapNotNull { item ->
                                val gift = item.jsonObject
                                if (gift["opened"]?.jsonPrimitive?.booleanOrNull == true) gift["url"]?.jsonPrimitive?.contentOrNull else null
                            }.toSet()
                            val json = android.util.Base64.encodeToString(res.toString().toByteArray(), android.util.Base64.NO_WRAP)
                            page.evaluateJavascript("window.kuiResponse(JSON.parse(new TextDecoder().decode(Uint8Array.from(atob('$json'),c=>c.charCodeAt(0)))), $serial)", null)
                        }
                    }
                }, "Kui")
                page.loadDataWithBaseURL("https://appassets.androidplatform.net/kui/", ctx.assets.open("kui/index.html").bufferedReader().use { it.readText() }, "text/html", "UTF-8", null)
                page
            })
        }
    }
}
