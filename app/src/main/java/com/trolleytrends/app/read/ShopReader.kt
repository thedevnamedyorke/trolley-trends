package com.trolleytrends.app.read

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import com.trolleytrends.app.data.Order
import com.trolleytrends.app.data.OrderStore
import com.trolleytrends.app.data.ShopRules
import com.trolleytrends.rules.Model
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate

sealed interface ReadState {
    data object SigningIn : ReadState
    data class Reading(
        val phase: String,
        val done: Int = 0,
        val total: Int = 0,
        val items: Int = 0,
        val spentPence: Long = 0,
        val savedPence: Long = 0,
        val recent: List<Order> = emptyList(),
    ) : ReadState
    data class Done(val newOrders: Int, val items: Int, val problems: Int) : ReadState
    data class Failed(val message: String, val signedOut: Boolean = false) : ReadState
}

/**
 * Drives one supermarket's site in a WebView: the user signs in there, then the collector
 * script fetches raw order pages and the rules engine reads them. All on the phone.
 */
@SuppressLint("SetJavaScriptEnabled")
class ShopReader(
    context: Context,
    private val shop: ShopRules,
    private val collector: String,
    private val store: OrderStore,
    /** True for a quiet refresh: nobody is watching, so a sign-in page means "signed out". */
    private val quiet: Boolean = false,
    private val onSaved: (List<Order>) -> Unit,
) {
    private val main = Handler(Looper.getMainLooper())
    private val today = LocalDate.now()
    private val _state = MutableStateFlow<ReadState>(ReadState.SigningIn)
    val state: StateFlow<ReadState> = _state
    private val _url = MutableStateFlow("")
    val url: StateFlow<String> = _url
    private val _loading = MutableStateFlow(0)
    /** Page load progress, 0 to 100, for the loading bar. */
    val loading: StateFlow<Int> = _loading

    private val origins = shop.allowedHosts.map { "https://$it" }.toSet()
    private var docStart = false
    private var pendingList = false
    private var lastMessage = 0L

    private val refs = LinkedHashMap<String, Model.OrderRef>()
    private val read = mutableListOf<Order>()
    private val unsaved = mutableListOf<Order>()
    private var problems = 0
    private var background = false

    val webView: WebView = WebView(context).apply {
        settings.javaScriptEnabled = true
        settings.domStorageEnabled = true
        // Some sites refuse anything that says it's an embedded browser.
        settings.userAgentString = settings.userAgentString.replace("; wv", "")
        CookieManager.getInstance().setAcceptCookie(true)
        CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
        webChromeClient = object : android.webkit.WebChromeClient() {
            override fun onProgressChanged(view: WebView, newProgress: Int) { _loading.value = newProgress }
        }
        webViewClient = object : WebViewClient() {
            override fun onPageStarted(view: WebView, url: String, favicon: android.graphics.Bitmap?) {
                _url.value = url
                if (!docStart && allowed(url)) view.evaluateJavascript(collector, null)
            }

            override fun onPageFinished(view: WebView, url: String) {
                _url.value = url
                if (!docStart && allowed(url)) view.evaluateJavascript(collector, null)
                if (_state.value is ReadState.SigningIn && url.startsWith(shop.signedInPrefix)) start()
                else if (pendingList && url.startsWith(openUrl() ?: "")) {
                    pendingList = false
                    main.postDelayed({ runList() }, 800)
                }
            }
        }
    }

    init {
        // The collector goes in before the site's own scripts, so it can keep a copy of the
        // site's API responses. Messages back are only accepted from the shop's own pages.
        if (WebViewFeature.isFeatureSupported(WebViewFeature.DOCUMENT_START_SCRIPT)) {
            WebViewCompat.addDocumentStartJavaScript(webView, collector, origins)
            docStart = true
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.WEB_MESSAGE_LISTENER)) {
            WebViewCompat.addWebMessageListener(webView, "TrolleyBridge", origins) { _, message, _, _, _ ->
                message.data?.let { onMessage(it) }
            }
        } else {
            webView.addJavascriptInterface(object {
                @JavascriptInterface
                fun post(json: String) = main.post { if (allowed(webView.url ?: "")) onMessage(json) }
            }, "TrolleyBridge")
        }
        webView.loadUrl(shop.startUrl)
        if (quiet) {
            // If we haven't reached the orders page by now, the shop has asked for a sign-in.
            main.postDelayed({
                if (_state.value is ReadState.SigningIn) {
                    _state.value = ReadState.Failed("You've been signed out of ${shop.name}.", signedOut = true)
                }
            }, 30_000)
        }
    }

    val shopName get() = shop.name
    val shopId get() = shop.id

    private fun allowed(url: String) = runCatching { java.net.URI(url).host }.getOrNull()?.let { h -> shop.allowedHosts.any { it == h } } == true

    private fun openUrl() = shop.listAcquire["open"]?.toString()

    /** Starts reading. Called automatically once the user lands on their orders page. */
    fun start() {
        if (_state.value is ReadState.Reading) return
        refs.clear(); read.clear(); unsaved.clear(); problems = 0
        _state.value = ReadState.Reading("Finding your orders")
        lastMessage = System.currentTimeMillis()
        watchdog()
        val open = openUrl()
        if (shop.listAcquire["strategy"] == "capture" && open != null && webView.url?.startsWith(open) != true) {
            pendingList = true
            webView.loadUrl(open)
        } else {
            main.postDelayed({ runList() }, 500)
        }
    }

    private fun runList() {
        call("TrolleyCollector.listPages(${JSONObject(shop.listAcquire)})")
    }

    private fun call(js: String) {
        // Make sure the collector is there even if document-start injection isn't available.
        webView.evaluateJavascript("$collector;\n$js", null)
    }

    /** The app went to the background (screen off, another app). Reading may pause there. */
    fun onBackground() { background = true }

    /** Back in front: wake the page up and give it time to carry on before calling it stuck. */
    fun onForeground() {
        background = false
        webView.onResume()
        webView.resumeTimers()
        lastMessage = System.currentTimeMillis()
    }

    private fun watchdog() {
        main.postDelayed({
            val s = _state.value
            if (s is ReadState.Reading) {
                if (!background && System.currentTimeMillis() - lastMessage > 90_000) {
                    finish(fail = "The site stopped answering. Check you're still signed in and try again.")
                } else watchdog()
            }
        }, 5_000)
    }

    private fun onMessage(json: String) {
        lastMessage = System.currentTimeMillis()
        val m = runCatching { JSONObject(json) }.getOrNull() ?: return
        val s = _state.value as? ReadState.Reading ?: return
        when (m.optString("type")) {
            "listPage" -> runCatching { shop.engine.readOrderList(m.getString("raw"), today) }
                .onSuccess { list -> list.forEach { refs[it.orderId()] = it } }
                .onFailure { problems++ }
            "listError" -> finish(fail = "Couldn't find your orders on ${shop.name}. Are you signed in?")
            "listDone" -> {
                val known = store.load().filter { it.shop == shop.name }.associateBy { it.orderId }
                val todo = refs.values.filter { r -> known[r.orderId()]?.let { it.status == "booked" || r.status() == "booked" } ?: true }
                if (refs.isEmpty()) finish(fail = "No orders found on ${shop.name}.")
                else if (todo.isEmpty()) finish()
                else {
                    _state.value = s.copy(phase = "Reading your orders", total = todo.size)
                    val ids = JSONArray(todo.map { it.orderId() })
                    call("TrolleyCollector.details(${JSONObject(shop.detailAcquire)}, $ids)")
                }
            }
            "detail" -> {
                val id = m.getString("orderId")
                val res = runCatching { shop.engine.readOrder(m.getString("raw"), refs[id], today) }.getOrNull()
                val o = res?.order()
                if (res == null || o == null || o.date() == null || o.items().isEmpty()) {
                    problems++
                } else {
                    if (!res.ok()) problems++
                    val order = Order.fromEngine(shop.name, o)
                    read += order
                    unsaved += order
                    // Save as we go, so an interrupted read picks up where it stopped.
                    if (unsaved.size >= 5) saveNow()
                    _state.value = s.copy(
                        items = s.items + order.lines.size,
                        spentPence = s.spentPence + order.totalPence,
                        savedPence = s.savedPence + (order.savedPence ?: 0),
                        recent = (listOf(order) + s.recent).take(4),
                    )
                }
            }
            "detailError" -> problems++
            "progress" -> (_state.value as? ReadState.Reading)?.let { _state.value = it.copy(done = m.optInt("done"), total = m.optInt("total")) }
            "detailsDone" -> finish()
        }
    }

    private fun saveNow() {
        if (unsaved.isEmpty()) return
        val batch = unsaved.toList()
        unsaved.clear()
        onSaved(store.upsert(batch))
    }

    private fun finish(fail: String? = null) {
        saveNow()
        CookieManager.getInstance().flush()
        _state.value = when {
            fail != null && read.isEmpty() -> ReadState.Failed(fail)
            fail != null -> ReadState.Failed("$fail ${read.size} orders were saved; try again to read the rest.")
            else -> ReadState.Done(read.size, read.sumOf { it.lines.size }, problems)
        }
    }

    fun retry() {
        _state.value = ReadState.SigningIn
        webView.loadUrl(shop.startUrl)
    }

    fun destroy() {
        main.removeCallbacksAndMessages(null)
        webView.stopLoading()
        webView.destroy()
    }
}
