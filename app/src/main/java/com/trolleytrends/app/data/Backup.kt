package com.trolleytrends.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream

/**
 * One small compressed file with every order, receipt and setting. A year of weekly
 * shops is well under 200 KB. Restoring merges into what's already on the phone.
 */
object Backup {
    const val FILE_NAME = "trolley-trends-backup.json.gz"

    fun write(out: OutputStream, orders: List<Order>, settings: Map<String, Any>) {
        val root = JSONObject()
            .put("format", "trolley-trends-backup")
            .put("version", 1)
            .put("createdAt", System.currentTimeMillis())
            .put("settings", JSONObject(settings))
            .put("orders", JSONArray().apply { orders.forEach { put(it.toJson()) } })
        GZIPOutputStream(out).use { it.write(root.toString().toByteArray(Charsets.UTF_8)) }
    }

    data class Restored(val orders: List<Order>, val settings: JSONObject)

    fun read(input: InputStream): Restored {
        val text = GZIPInputStream(input).use { it.readBytes().toString(Charsets.UTF_8) }
        val root = JSONObject(text)
        require(root.optString("format") == "trolley-trends-backup") { "That isn't a Trolley Trends backup." }
        val arr = root.getJSONArray("orders")
        return Restored((0 until arr.length()).map { Order.fromJson(arr.getJSONObject(it)) }, root.optJSONObject("settings") ?: JSONObject())
    }
}
