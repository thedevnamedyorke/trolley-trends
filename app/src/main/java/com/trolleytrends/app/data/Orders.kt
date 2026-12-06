package com.trolleytrends.app.data

import android.content.Context
import com.trolleytrends.rules.Model
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate

/** One line on a receipt. Money in pence. */
data class Line(
    val name: String,
    val quantity: Double,
    val paidPence: Long,
    val savedPence: Long?,
    val promo: String?,
)

/** One shop, online or in store. */
data class Order(
    val shop: String,
    val orderId: String,
    val date: LocalDate,
    val status: String, // delivered, booked, other
    val channel: String, // online, instore
    val totalPence: Long,
    val savedPence: Long?,
    val lines: List<Line>,
    /** Left out of the trends by the user, e.g. a one-off party shop. Kept, so it can be put back. */
    val excluded: Boolean = false,
) {
    val key get() = "$shop/$orderId"

    fun toJson(): JSONObject = JSONObject()
        .put("shop", shop).put("orderId", orderId).put("date", date.toString())
        .put("status", status).put("channel", channel).put("totalPence", totalPence)
        .put("savedPence", savedPence ?: JSONObject.NULL)
        .put("excluded", excluded)
        .put("lines", JSONArray().apply {
            lines.forEach {
                put(JSONObject().put("name", it.name).put("quantity", it.quantity).put("paidPence", it.paidPence)
                    .put("savedPence", it.savedPence ?: JSONObject.NULL).put("promo", it.promo ?: JSONObject.NULL))
            }
        })

    companion object {
        fun fromJson(o: JSONObject): Order {
            val arr = o.getJSONArray("lines")
            return Order(
                shop = o.getString("shop"),
                orderId = o.getString("orderId"),
                date = LocalDate.parse(o.getString("date")),
                status = o.getString("status"),
                channel = o.optString("channel", "online"),
                totalPence = o.getLong("totalPence"),
                savedPence = if (o.isNull("savedPence")) null else o.getLong("savedPence"),
                excluded = o.optBoolean("excluded", false),
                lines = (0 until arr.length()).map { i ->
                    val l = arr.getJSONObject(i)
                    Line(
                        l.getString("name"), l.getDouble("quantity"), l.getLong("paidPence"),
                        if (l.isNull("savedPence")) null else l.getLong("savedPence"),
                        if (l.isNull("promo")) null else l.getString("promo"),
                    )
                },
            )
        }

        /** Turns what the rules engine read into a stored order. */
        fun fromEngine(shopName: String, o: Model.Order): Order = Order(
            shop = shopName,
            orderId = o.orderId(),
            date = o.date(),
            status = o.status() ?: "delivered",
            channel = "online",
            totalPence = o.totalPence() ?: o.items().sumOf { it.paidPence() },
            savedPence = o.savedPence(),
            lines = o.items().map { Line(it.name(), it.quantity().toDouble(), it.paidPence(), it.savedPence(), it.promo()) },
        )
    }
}

/** Keeps orders in a file in the app's private storage. Nothing leaves the phone. */
class OrderStore(context: Context, name: String = "orders.json") {
    private val file = File(context.filesDir, name)

    @Synchronized
    fun load(): List<Order> = runCatching {
        if (!file.exists()) return emptyList()
        val arr = JSONArray(file.readText())
        (0 until arr.length()).map { Order.fromJson(arr.getJSONObject(it)) }
    }.getOrDefault(emptyList())

    @Synchronized
    fun save(orders: List<Order>) {
        val arr = JSONArray()
        orders.sortedByDescending { it.date }.forEach { arr.put(it.toJson()) }
        val tmp = File(file.parentFile, file.name + ".tmp")
        tmp.writeText(arr.toString())
        tmp.renameTo(file)
    }

    /** Adds or replaces orders by shop and order id. */
    @Synchronized
    fun upsert(newOrders: List<Order>): List<Order> {
        val map = LinkedHashMap<String, Order>()
        load().forEach { map[it.key] = it }
        // A re-read keeps the user's choice to leave an order out.
        newOrders.forEach { map[it.key] = it.copy(excluded = it.excluded || map[it.key]?.excluded == true) }
        val all = map.values.toList()
        save(all)
        return all
    }

    @Synchronized
    fun setExcluded(key: String, excluded: Boolean): List<Order> {
        val all = load().map { if (it.key == key) it.copy(excluded = excluded) else it }
        save(all)
        return all
    }

    @Synchronized
    fun delete(key: String): List<Order> {
        val left = load().filter { it.key != key }
        save(left)
        return left
    }

    @Synchronized
    fun removeShop(shop: String): List<Order> {
        val left = load().filter { it.shop != shop }
        save(left)
        return left
    }

    fun clear() {
        file.delete()
    }
}
