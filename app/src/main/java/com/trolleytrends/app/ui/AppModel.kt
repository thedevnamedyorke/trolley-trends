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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Screen {
    data object Onboarding : Screen
    data class Main(val tab: Int = 0) : Screen
    data object Pick : Screen
    data class Connect(val shopId: String) : Screen
    data object Scan : Screen
    data object About : Screen
    data object Orders : Screen
}

class AppModel(app: Application) : AndroidViewModel(app) {
    val store = OrderStore(app)
    val rulesRepo = RulesRepo(app)
    private val prefs = app.getSharedPreferences("app", Context.MODE_PRIVATE)

    var rules by mutableStateOf(RulesSet(emptyList(), emptyList(), null)); private set
    var orders by mutableStateOf(emptyList<Order>()); private set
    var sample by mutableStateOf(false); private set
    var trends by mutableStateOf(Trends.from(emptyList())); private set
    var update by mutableStateOf<String?>(null); private set
    var screen by mutableStateOf<Screen>(Screen.Main()); private set
    private val history = ArrayDeque<Screen>()

    val collector: String by lazy { rulesRepo.collectorScript() }

    init {
        if (!prefs.getBoolean("onboarded", false)) screen = Screen.Onboarding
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
