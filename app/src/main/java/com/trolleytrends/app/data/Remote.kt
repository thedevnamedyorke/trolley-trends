package com.trolleytrends.app.data

import android.content.Context
import com.trolleytrends.rules.Engine
import com.trolleytrends.rules.Json
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

private const val REPO = "thedevnamedyorke/trolley-trends"
private const val RAW = "https://raw.githubusercontent.com/$REPO/main/rules/"
const val DOWNLOAD_URL = "https://github.com/$REPO/releases/latest/download/trolley-trends.apk"
const val RELEASES_URL = "https://github.com/$REPO/releases/latest"

/** A supermarket the app can read, with its rules. */
data class ShopRules(
    val id: String,
    val name: String,
    val rulesVersion: Int,
    val engine: Engine,
    val json: Map<String, Any?>,
) {
    @Suppress("UNCHECKED_CAST")
    private fun obj(m: Map<String, Any?>?, k: String) = m?.get(k) as? Map<String, Any?>
    val signIn get() = obj(json, "signIn")!!
    val startUrl get() = signIn["startUrl"].toString()
    val signedInPrefix get() = obj(signIn, "signedInWhen")?.get("urlStartsWith")?.toString() ?: startUrl
    @Suppress("UNCHECKED_CAST")
    val allowedHosts get() = (signIn["allowedHosts"] as? List<Any?>)?.map { it.toString() } ?: emptyList()
    val listAcquire get() = obj(obj(json, "orderList"), "acquire")!!
    val detailAcquire get() = obj(obj(json, "orderDetail"), "acquire")!!
}

data class UkInflation(val percent: Double, val month: String, val source: String)

data class RulesSet(
    val shops: List<ShopRules>,
    val comingSoon: List<String>,
    val uk: UkInflation?,
    /** Display names for comingSoon ids, so a new shop needs only a change to index.json. */
    val comingSoonNames: Map<String, String> = emptyMap(),
)

/**
 * Loads each supermarket's rules: the newest copy downloaded from GitHub if there is one,
 * otherwise the copy bundled in the app. Rules are data, never code.
 */
class RulesRepo(private val context: Context) {
    private val dir = File(context.filesDir, "rules").apply { mkdirs() }
    private val prefs = context.getSharedPreferences("rules", Context.MODE_PRIVATE)

    /**
     * A downloaded rules version that read badly on this phone. Until a newer version
     * arrives, the app goes back to the last rules that worked (or the bundled copy), and
     * the orders already read are kept either way.
     */
    fun markBad(shopId: String, version: Int) {
        prefs.edit().putInt("bad_$shopId", version).apply()
    }

    private fun isBad(shopId: String, version: Int) = prefs.getInt("bad_$shopId", -1) == version

    fun load(): RulesSet {
        // Two copies can exist: the one bundled in the app and one downloaded from GitHub.
        // For each shop, use whichever has the higher rulesVersion.
        val bundled = runCatching { JSONObject(asset("index.json")!!) }.getOrNull()
        val cached = File(dir, "index.json").takeIf { it.exists() }?.let { runCatching { JSONObject(it.readText()) }.getOrNull() }
        val index = listOfNotNull(cached, bundled).maxByOrNull { it.optInt("indexVersion", 1) } ?: return RulesSet(emptyList(), emptyList(), null)
        fun entries(o: JSONObject?) = o?.optJSONArray("shops")?.let { a -> (0 until a.length()).map { a.getJSONObject(it) } } ?: emptyList()
        val ids = (entries(cached) + entries(bundled)).map { it.getString("shop") }.distinct()
        val shops = mutableListOf<ShopRules>()
        for (id in ids) {
            val c = entries(cached).firstOrNull { it.getString("shop") == id }
            val b = entries(bundled).firstOrNull { it.getString("shop") == id }
            var useCached = c != null && File(dir, c.getString("file")).exists() &&
                (b == null || c.optInt("rulesVersion", 1) >= b.optInt("rulesVersion", 1))
            var text: String? = null
            if (useCached && isBad(id, c!!.optInt("rulesVersion", 1))) {
                // Last known good: the previous download if there is one, else the bundled copy.
                val prev = File(dir, c.getString("file") + ".prev")
                text = prev.takeIf { it.exists() }?.readText()
                if (text == null) useCached = false
            }
            val s = (if (useCached) c else b) ?: continue
            if (!s.optBoolean("enabled", true)) continue
            if (s.optInt("minEngineVersion", 1) > Engine.VERSION) continue
            if (text == null) text = (if (useCached) File(dir, s.getString("file")).readText() else asset(s.getString("file"))) ?: continue
            val parsed = runCatching { Json.parseObject(text) }.getOrNull() ?: continue
            val engine = runCatching { Engine(parsed) }.getOrNull() ?: continue
            shops += ShopRules(id, s.getString("name"), s.optInt("rulesVersion", 1), engine, parsed)
        }
        val soon = index.optJSONArray("comingSoon")?.let { a -> (0 until a.length()).map { a.getString(it) } } ?: emptyList()
        val uk = index.optJSONObject("ukFoodInflation")?.let { UkInflation(it.getDouble("percent"), it.optString("month"), it.optString("source")) }
        val names = index.optJSONObject("comingSoonNames")?.let { o -> o.keys().asSequence().associateWith { o.getString(it) } } ?: emptyMap()
        return RulesSet(shops, soon, uk, names)
    }

    private fun asset(name: String): String? =
        runCatching { context.assets.open(name).bufferedReader().use { it.readText() } }.getOrNull()

    /** Downloads a newer index and any rules files that changed. Safe to fail: the old copy stays. */
    fun refresh(): Boolean = runCatching {
        val indexText = get(RAW + "index.json") ?: return false
        val index = JSONObject(indexText)
        val local = read("index.json")?.let { JSONObject(it) }
        val arr = index.getJSONArray("shops")
        for (i in 0 until arr.length()) {
            val s = arr.getJSONObject(i)
            val file = s.getString("file")
            val old = local?.optJSONArray("shops")?.let { la -> (0 until la.length()).map { la.getJSONObject(it) }.firstOrNull { it.optString("file") == file } }
            if (old == null || old.optInt("rulesVersion") != s.optInt("rulesVersion") || !File(dir, file).exists()) {
                val body = get(RAW + file) ?: continue
                Engine(Json.parseObject(body)) // must parse and load before it replaces anything
                // Keep the version being replaced, to fall back to if the new one reads badly.
                File(dir, file).takeIf { it.exists() }?.copyTo(File(dir, "$file.prev"), overwrite = true)
                File(dir, file).writeText(body)
            }
        }
        File(dir, "index.json").writeText(indexText)
        true
    }.getOrDefault(false)

    private fun read(name: String): String? {
        val f = File(dir, name)
        if (f.exists()) return f.readText()
        return runCatching { context.assets.open(name).bufferedReader().use { it.readText() } }.getOrNull()
    }

    fun collectorScript(): String = context.assets.open("collector.js").bufferedReader().use { it.readText() }
}

/** Fetches a small text file. Only used for the rules and the update check. */
fun get(url: String, timeoutMs: Int = 8000): String? = runCatching {
    val c = URL(url).openConnection() as HttpURLConnection
    c.connectTimeout = timeoutMs
    c.readTimeout = timeoutMs
    c.setRequestProperty("Accept", "application/json, text/plain")
    try {
        if (c.responseCode != 200) null else c.inputStream.bufferedReader().use { it.readText() }
    } finally {
        c.disconnect()
    }
}.getOrNull()

/** Checks GitHub for a newer release than the one installed. Returns the new version, or null. */
fun newerVersion(current: String): String? {
    val body = get("https://api.github.com/repos/$REPO/releases/latest") ?: return null
    val tag = runCatching { JSONObject(body).getString("tag_name") }.getOrNull()?.removePrefix("v") ?: return null
    fun parts(v: String) = v.split('.', '-').mapNotNull { it.toIntOrNull() }
    val a = parts(tag); val b = parts(current)
    for (i in 0 until maxOf(a.size, b.size)) {
        val x = a.getOrElse(i) { 0 }; val y = b.getOrElse(i) { 0 }
        if (x != y) return if (x > y) tag else null
    }
    return null
}
