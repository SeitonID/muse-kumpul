package id.seiton.musehub.engine

import android.annotation.SuppressLint
import android.app.DownloadManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.URLUtil
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebStorage
import android.webkit.WebView
import android.webkit.WebViewClient
import id.seiton.musehub.data.HubRepository
import id.seiton.musehub.model.CookieItem
import id.seiton.musehub.model.TokenInfo
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.io.ByteArrayInputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

data class PromptReplyResult(
    val ok: Boolean,
    val content: String = "",
    val error: String = "",
)

/**
 * Single recycled embedded WebView host for ALL Muse accounts.
 *
 * Eliminates desktop "browser window pile-up":
 * - Always keeps exactly 1 WebView instance in RAM (~120-180 MB flat regardless of account count).
 * - Snapshots outgoing account cookies back to Cookie Vault before swapping to the next account.
 * - Blocks third-party ad/analytics trackers via TrackerBlocker.
 */
class SingleWebViewHost(
    private val context: Context,
    private val repository: HubRepository,
    private val onLoginStateChanged: (accountId: String, loggedIn: Boolean) -> Unit,
    private val onTokenQuotaFound: (accountId: String, token: TokenInfo) -> Unit = { _, _ -> },
    private val onStatusNotice: (String) -> Unit = {},
) {
    companion object {
        const val MUSE_URL = "https://muse.ai"
        private const val DESKTOP_LIKE_UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    }

    private val mainHandler = Handler(Looper.getMainLooper())
    private val switchMutex = Mutex()
    private val pendingReplies = ConcurrentHashMap<String, CompletableDeferred<PromptReplyResult>>()
    private var pageLoadSignal: CompletableDeferred<Unit>? = null

    @Volatile
    var activeAccountId: String? = null
        private set

    private var webView: WebView? = null
    var onFileChooserRequested: ((ValueCallback<Array<Uri>>, Intent) -> Unit)? = null

    inner class JsBridge {
        @JavascriptInterface
        fun onDiscussionReply(requestId: String, ok: Boolean, content: String, error: String) {
            val deferred = pendingReplies.remove(requestId) ?: return
            deferred.complete(PromptReplyResult(ok = ok, content = content, error = error))
        }

        @JavascriptInterface
        fun onTokenQuota(jsonStr: String) {
            val accId = activeAccountId ?: return
            try {
                val o = JSONObject(jsonStr)
                val info = TokenInfo(
                    tier = o.optString("plan", "").ifBlank { "Free" },
                    plan = o.optString("plan", ""),
                    remainingPct = if (o.has("remainingPct") && !o.isNull("remainingPct")) o.optInt("remainingPct") else null,
                    usedPct = if (o.has("usedPct") && !o.isNull("usedPct")) o.optInt("usedPct") else null,
                    resetText = o.optString("resetText", ""),
                    additionalText = o.optString("additionalText", ""),
                    unlimited = o.optBoolean("unlimited", false),
                )
                onTokenQuotaFound(accId, info)
            } catch (_: Exception) {}
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    fun getOrCreateWebView(): WebView {
        webView?.let { return it }
        val wv = WebView(context).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.databaseEnabled = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.mixedContentMode = WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE
            settings.userAgentString = DESKTOP_LIKE_UA
            CookieManager.getInstance().setAcceptCookie(true)
            CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
            addJavascriptInterface(JsBridge(), "MuseAndroidBridge")
            webChromeClient = object : WebChromeClient() {
                override fun onShowFileChooser(
                    webView: WebView?,
                    filePathCallback: ValueCallback<Array<Uri>>?,
                    fileChooserParams: FileChooserParams?,
                ): Boolean {
                    val cb = filePathCallback ?: return false
                    val handler = onFileChooserRequested
                    if (handler == null) {
                        cb.onReceiveValue(null)
                        return false
                    }
                    val intent = try {
                        fileChooserParams?.createIntent() ?: Intent(Intent.ACTION_GET_CONTENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "*/*"
                        }
                    } catch (_: Exception) {
                        Intent(Intent.ACTION_GET_CONTENT).apply {
                            addCategory(Intent.CATEGORY_OPENABLE)
                            type = "*/*"
                        }
                    }
                    handler(cb, intent)
                    return true
                }
            }
            setDownloadListener { url, userAgent, contentDisposition, mimeType, _ ->
                try {
                    val dm = context.getSystemService(Context.DOWNLOAD_SERVICE) as? DownloadManager
                    if (dm != null && (url.startsWith("http://") || url.startsWith("https://"))) {
                        val fileName = URLUtil.guessFileName(url, contentDisposition, mimeType)
                        val req = DownloadManager.Request(Uri.parse(url)).apply {
                            setMimeType(mimeType)
                            val cookie = CookieManager.getInstance().getCookie(url)
                            if (!cookie.isNullOrBlank()) addRequestHeader("Cookie", cookie)
                            addRequestHeader("User-Agent", userAgent)
                            setTitle(fileName)
                            setDescription("Mengunduh dari Muse Hub")
                            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
                            setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, fileName)
                        }
                        dm.enqueue(req)
                        onStatusNotice("Mengunduh $fileName ke folder Downloads...")
                    } else {
                        onStatusNotice("Format download ini tidak didukung DownloadManager.")
                    }
                } catch (e: Exception) {
                    onStatusNotice("Download gagal: ${e.message}")
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldInterceptRequest(
                    view: WebView?,
                    request: WebResourceRequest?,
                ): WebResourceResponse? {
                    val url = request?.url?.toString()
                    if (TrackerBlocker.shouldBlockUrl(url)) {
                        return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                    }
                    return super.shouldInterceptRequest(view, request)
                }

                override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                    super.onPageStarted(view, url, favicon)
                }

                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    view?.evaluateJavascript(MuseBridgeJs.SCRIPT, null)
                    val accId = activeAccountId
                    if (accId != null && !url.isNullOrBlank()) {
                        val low = url.lowercase()
                        val loggedIn = !low.contains("login") && !low.contains("signin") && !low.contains("/auth")
                        onLoginStateChanged(accId, loggedIn)
                    }
                    pageLoadSignal?.complete(Unit)
                }
            }
        }
        webView = wv
        return wv
    }

    private fun snapshotActiveCookiesLocked() {
        val currentId = activeAccountId ?: return
        val cm = CookieManager.getInstance()
        val domains = listOf("https://muse.ai", "https://accountscenter.meta.com", "https://meta.com")
        val existing = repository.loadAccountCookies(currentId).associateBy { "${it.name}|${it.domain}" }.toMutableMap()
        for (origin in domains) {
            val raw = cm.getCookie(origin) ?: continue
            val dom = when {
                origin.contains("muse.ai") -> ".muse.ai"
                else -> ".meta.com"
            }
            for (pair in raw.split(";")) {
                val eq = pair.indexOf('=')
                if (eq <= 0) continue
                val k = pair.substring(0, eq).trim()
                val v = pair.substring(eq + 1).trim()
                if (k.isNotEmpty()) {
                    existing["$k|$dom"] = CookieItem(name = k, value = v, domain = dom, path = "/")
                }
            }
        }
        if (existing.isNotEmpty()) {
            repository.saveAccountCookies(currentId, existing.values.toList())
        }
    }

    /**
     * Switches the single embedded WebView to [accountId] by flushing & saving current cookies,
     * clearing WebView storage, injecting target account cookies, and loading https://muse.ai.
     */
    suspend fun switchToAccount(accountId: String, waitForLoadMs: Long = 15_000L): Boolean =
        switchMutex.withLock {
            withContext(Dispatchers.Main) {
                val wv = getOrCreateWebView()
                if (activeAccountId == accountId && wv.url?.contains("muse.ai") == true) {
                    return@withContext true
                }
                snapshotActiveCookiesLocked()

                val cm = CookieManager.getInstance()
                val cleared = CompletableDeferred<Unit>()
                cm.removeAllCookies { cleared.complete(Unit) }
                withTimeoutOrNull(3000L) { cleared.await() }
                WebStorage.getInstance().deleteAllData()

                val targetCookies = repository.loadAccountCookies(accountId)
                for (c in targetCookies) {
                    val cleanDom = c.domain.trimStart('.')
                    val url = "https://$cleanDom${c.path.ifBlank { "/" }}"
                    val sb = StringBuilder("${c.name}=${c.value}; Domain=${c.domain}; Path=${c.path.ifBlank { "/" }}")
                    if (c.secure) sb.append("; Secure")
                    if (c.httpOnly) sb.append("; HttpOnly")
                    cm.setCookie(url, sb.toString())
                }
                cm.flush()

                activeAccountId = accountId
                val loadDone = CompletableDeferred<Unit>()
                pageLoadSignal = loadDone
                wv.loadUrl(MUSE_URL)
                withTimeoutOrNull(waitForLoadMs) { loadDone.await() }
                true
            }
        }

    suspend fun sendPromptToAccount(
        accountId: String,
        prompt: String,
        timeoutMs: Long = 75_000L,
    ): PromptReplyResult {
        switchToAccount(accountId)
        val requestId = "req-" + UUID.randomUUID().toString().replace("-", "").take(8)
        val deferred = CompletableDeferred<PromptReplyResult>()
        pendingReplies[requestId] = deferred

        val jsCall = buildString {
            append(MuseBridgeJs.SCRIPT)
            append("\nwindow.__museSendPrompt(")
            append(JSONObject.quote(requestId))
            append(", ")
            append(JSONObject.quote(prompt))
            append(", ")
            append(timeoutMs)
            append(");")
        }

        mainHandler.post {
            val wv = getOrCreateWebView()
            wv.evaluateJavascript(jsCall, null)
        }

        val result = withTimeoutOrNull(timeoutMs + 3_000L) { deferred.await() }
        pendingReplies.remove(requestId)
        return result ?: PromptReplyResult(
            ok = false,
            error = "Timeout menunggu balasan dari WebView Muse.",
        )
    }

    suspend fun requestTokenCheck(accountId: String) {
        switchToAccount(accountId)
        mainHandler.post {
            val wv = getOrCreateWebView()
            wv.evaluateJavascript("${MuseBridgeJs.SCRIPT}\nif (window.__museRequestTokenCheck) window.__museRequestTokenCheck();", null)
        }
    }

    fun goBack() {
        mainHandler.post {
            val wv = webView ?: return@post
            if (wv.canGoBack()) wv.goBack()
        }
    }

    fun reload() {
        mainHandler.post {
            webView?.reload()
        }
    }

    fun destroy() {
        try {
            snapshotActiveCookiesLocked()
        } catch (_: Exception) {}
        webView?.destroy()
        webView = null
    }
}
