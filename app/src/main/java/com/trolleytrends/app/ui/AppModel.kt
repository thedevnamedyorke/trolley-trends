package com.trolleytrends.app.ui

import android.app.Application
import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.trolleytrends.app.BuildConfig
import com.trolleytrends.app.data.Order
import com.trolleytrends.app.data.OrderStore
import com.trolleytrends.app.data.RulesRepo
import com.trolleytrends.app.data.RulesSet
import com.trolleytrends.app.data.SampleData
import com.trolleytrends.app.data.Trends
import com.trolleytrends.app.data.newerVersion
import com.trolleytrends.app.read.ReadState
import com.trolleytrends.app.read.ShopReader
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

sealed interface Screen {
    data object Onboarding : Screen
    data class Main(val tab: Int = 0) : Screen
    data object Pick : Screen
    data class Connect(val shopId: String) : Screen
    data object Scan : Screen
    data object About : Screen
    data object Orders : Screen
    data object Review : Screen
}

sealed interface UpdateState {
    data object Idle : UpdateState
    data object NeedsPermission : UpdateState
    data class Downloading(val percent: Int) : UpdateState
    data class Failed(val message: String) : UpdateState
}

/** A quiet refresh in progress, shown as a small strip. */
data class Refreshing(val shop: String, val done: Int, val total: Int)

/** A quiet refresh that didn't work, shown as a dismissible banner. */
data class RefreshProblem(val shopId: String, val shop: String, val message: String, val signedOut: Boolean)

class AppModel(app: Application) : AndroidViewModel(app) {
    val store = OrderStore(app)
    val rulesRepo = RulesRepo(app)
    private val prefs = app.getSharedPreferences("app", Context.MODE_PRIVATE)

    var rules by mutableStateOf(RulesSet(emptyList(), emptyList(), null)); private set
    var orders by mutableStateOf(emptyList<Order>()); private set
    var sample by mutableStateOf(false); private set
    var trends by mutableStateOf(Trends.from(emptyList())); private set
    var update by mutableStateOf<String?>(null); private set
    var updateState by mutableStateOf<UpdateState>(UpdateState.Idle); private set
    var screen by mutableStateOf<Screen>(Screen.Main()); private set

    // ---- settings
    /** Hours between quiet refreshes; 0 means off. */
    var refreshHours by mutableStateOf(prefs.getInt("refreshHours", 48)); private set
    var showRefreshProblems by mutableStateOf(prefs.getBoolean("showRefreshProblems", true)); private set
    fun setRefreshEvery(hours: Int) { refreshHours = hours; prefs.edit().putInt("refreshHours", hours).apply() }
    /** Monthly food budget in pence; 0 means none set. */
    var budgetPence by mutableStateOf(prefs.getLong("budgetPence", 0L)); private set
    fun setBudget(pence: Long) {
        budgetPence = pence.coerceAtLeast(0); prefs.edit().putLong("budgetPence", budgetPence).apply()
        runCatching { com.trolleytrends.app.widget.SpendWidget.refresh(getApplication()) }
    }

    var backupMessage by mutableStateOf<String?>(null); private set

    fun backupTo(uri: android.net.Uri) {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            backupMessage = withContext(Dispatchers.IO) {
                runCatching {
                    ctx.contentResolver.openOutputStream(uri, "wt")!!.use { out ->
                        com.trolleytrends.app.data.Backup.write(out, store.load(), mapOf(
                            "refreshHours" to refreshHours, "showRefreshProblems" to showRefreshProblems, "budgetPence" to budgetPence,
                        ))
                    }
                    "Backed up ${orders.size} orders and receipts."
                }.getOrElse { "The backup couldn't be saved there. Try another place." }
            }
        }
    }

    fun restoreFrom(uri: android.net.Uri) {
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openInputStream(uri)!!.use { com.trolleytrends.app.data.Backup.read(it) } }
            }
            result.onSuccess { r ->
                val all = withContext(Dispatchers.IO) { store.upsert(r.orders) }
                if (r.settings.has("refreshHours")) setRefreshEvery(r.settings.getInt("refreshHours"))
                if (r.settings.has("showRefreshProblems")) setShowProblems(r.settings.getBoolean("showRefreshProblems"))
                if (r.settings.has("budgetPence")) setBudget(r.settings.getLong("budgetPence"))
                sample = false
                applyOrders(all)
                backupMessage = "Restored ${r.orders.size} orders and receipts."
            }.onFailure { backupMessage = it.message?.takeIf { m -> m.startsWith("That") } ?: "That file couldn't be read as a backup." }
        }
    }

    fun setShowProblems(on: Boolean) { showRefreshProblems = on; prefs.edit().putBoolean("showRefreshProblems", on).apply(); if (!on) problems = emptyList() }

    // ---- quiet refresh
    var refreshing by mutableStateOf<Refreshing?>(null); private set
    var problems by mutableStateOf(emptyList<RefreshProblem>()); private set
    var quietWebView by mutableStateOf<android.webkit.WebView?>(null); private set
    private val history = ArrayDeque<Screen>()

    val collector: String by lazy { rulesRepo.collectorScript() }

    init {
        if (!prefs.getBoolean("onboarded", false)) screen = Screen.Onboarding
        // Any update downloaded last time has been installed (or abandoned): clear it out.
        com.trolleytrends.app.data.Updater.cleanup(app)
        viewModelScope.launch {
            val (r, o) = withContext(Dispatchers.IO) { rulesRepo.load() to store.load() }
            rules = r
            applyOrders(o)
        }
        checkOnline()
    }

    private var lastCheck = 0L

    /** Looks for newer reading rules and a newer app version. Runs on every open, at most hourly. */
    fun checkOnline(force: Boolean = false) {
        val now = System.currentTimeMillis()
        if (!force && now - lastCheck < 60 * 60 * 1000) return
        lastCheck = now
        viewModelScope.launch {
            withContext(Dispatchers.IO) { if (rulesRepo.refresh()) rulesRepo.load() else null }?.let { rules = it }
            withContext(Dispatchers.IO) { newerVersion(BuildConfig.VERSION_NAME) }?.let { update = it }
        }
    }

    private fun applyOrders(o: List<Order>) {
        orders = o
        trends = Trends.from(if (sample) SampleData.orders("Sainsbury's") else o)
        runCatching { com.trolleytrends.app.widget.SpendWidget.refresh(getApplication()) }
    }

    fun go(s: Screen) { history.addLast(screen); screen = s }
    fun back(): Boolean {
        val prev = history.removeLastOrNull() ?: return false
        screen = prev; return true
    }
    fun home(tab: Int = 0) { history.clear(); screen = Screen.Main(tab) }

    fun finishOnboarding(next: Screen) {
        prefs.edit().putBoolean("onboarded", true).apply()
        history.clear(); screen = Screen.Main(); go(next)
    }

    fun useSample(on: Boolean) { sample = on; applyOrders(orders) }

    fun saved(all: List<Order>) { if (sample) sample = false; applyOrders(all) }

    fun addReceipt(o: Order) {
        viewModelScope.launch {
            val all = withContext(Dispatchers.IO) { store.upsert(listOf(o)) }
            sample = false
            applyOrders(all)
        }
    }

    /** Downloads the new version into the app's cache and opens Android's installer. */
    fun installUpdate() {
        val ctx = getApplication<Application>()
        if (updateState is UpdateState.Downloading) return
        if (!com.trolleytrends.app.data.Updater.canInstall(ctx)) {
            updateState = UpdateState.NeedsPermission
            return
        }
        updateState = UpdateState.Downloading(0)
        viewModelScope.launch {
            val apk = withContext(Dispatchers.IO) {
                runCatching { com.trolleytrends.app.data.Updater.download(ctx) { p -> viewModelScope.launch { updateState = UpdateState.Downloading(p) } } }
            }
            apk.onSuccess {
                updateState = UpdateState.Idle
                com.trolleytrends.app.data.Updater.install(ctx, it)
            }.onFailure { updateState = UpdateState.Failed("The download didn't finish. Check your connection and try again.") }
        }
    }

    fun openInstallPermission() {
        com.trolleytrends.app.data.Updater.openInstallPermission(getApplication())
        updateState = UpdateState.Idle
    }

    /** After a read: if most orders failed, stop using this rules version on this phone. */
    fun judgeRead(shopId: String, newOrders: Int, problems: Int) {
        if (problems >= 3 && problems > newOrders) {
            rules.shops.firstOrNull { it.id == shopId }?.let { rulesRepo.markBad(shopId, it.rulesVersion) }
            viewModelScope.launch { rules = withContext(Dispatchers.IO) { rulesRepo.load() } }
        }
    }

    /** True for a few seconds after a refresh that went fine, to show a tick. */
    var justRefreshed by mutableStateOf(false); private set

    /** When orders were last brought up to date (0 if never). */
    fun lastRefreshed(): Long = rules.shops.maxOfOrNull { prefs.getLong("last_${it.id}", 0) } ?: 0

    /** True when at least one shop is connected online, so there's something to refresh. */
    fun canRefresh(): Boolean = !sample && orders.any { it.channel == "online" }

    fun markRefreshed(shopId: String) {
        prefs.edit().putLong("last_$shopId", System.currentTimeMillis()).apply()
        problems = problems.filter { it.shopId != shopId }
    }

    fun dismissProblem(p: RefreshProblem) { problems = problems - p }

    /**
     * Called whenever the app comes to the front. Refreshes each connected shop whose last
     * refresh is older than the chosen gap, one at a time, out of sight. Never interrupts:
     * progress is a small strip and a failure is a banner the user can ignore.
     */
    fun autoRefresh() = refresh(force = false)

    /** "Update now" from the sync icon: every connected shop, whenever it was last done. */
    fun refreshNow() = refresh(force = true)

    private fun refresh(force: Boolean) {
        if ((refreshHours <= 0 && !force) || refreshing != null || sample) return
        val now = System.currentTimeMillis()
        val gap = if (force) 0L else refreshHours * 3_600_000L
        val connected = orders.filter { it.channel == "online" }.map { it.shop }.distinct()
        val due = rules.shops.filter { r ->
            r.name in connected &&
                now - prefs.getLong("last_${r.id}", 0) > gap &&
                // After a failed attempt, wait a while rather than retrying on every open.
                (force || now - prefs.getLong("tried_${r.id}", 0) > minOf(gap, 6 * 3_600_000L)) &&
                (screen as? Screen.Connect)?.shopId != r.id
        }
        if (due.isEmpty()) return
        viewModelScope.launch {
            for (r in due) {
                prefs.edit().putLong("tried_${r.id}", System.currentTimeMillis()).apply()
                refreshing = Refreshing(r.name, 0, 0)
                val reader = ShopReader(getApplication(), r, collector, store, quiet = true) { all -> applyOrders(all) }
                quietWebView = reader.webView
                val progress = launch {
                    reader.state.collect { s -> if (s is ReadState.Reading) refreshing = Refreshing(r.name, s.done, s.total) }
                }
                val end = withTimeoutOrNull(15 * 60_000L) { reader.state.first { it is ReadState.Done || it is ReadState.Failed } }
                progress.cancel()
                when (end) {
                    is ReadState.Done -> { markRefreshed(r.id); judgeRead(r.id, end.newOrders, end.problems) }
                    is ReadState.Failed -> if (showRefreshProblems) {
                        problems = problems.filter { it.shopId != r.id } + RefreshProblem(r.id, r.name, end.message, end.signedOut)
                    }
                    else -> if (showRefreshProblems) problems = problems.filter { it.shopId != r.id } + RefreshProblem(r.id, r.name, "It took too long.", false)
                }
                quietWebView = null
                reader.destroy()
            }
            refreshing = null
            if (problems.isEmpty()) {
                justRefreshed = true
                kotlinx.coroutines.delay(3_000)
                justRefreshed = false
            }
        }
    }

    fun setExcluded(key: String, excluded: Boolean) {
        viewModelScope.launch { applyOrders(withContext(Dispatchers.IO) { store.setExcluded(key, excluded) }) }
    }

    fun deleteOrder(key: String) {
        viewModelScope.launch { applyOrders(withContext(Dispatchers.IO) { store.delete(key) }) }
    }

    fun removeShop(name: String) {
        viewModelScope.launch { applyOrders(withContext(Dispatchers.IO) { store.removeShop(name) }) }
    }

    fun forgetEverything() {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { store.clear() }
            android.webkit.CookieManager.getInstance().removeAllCookies(null)
            sample = false
            applyOrders(emptyList())
        }
    }
}
