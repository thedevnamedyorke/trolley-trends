package com.trolleytrends.app.data

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri

/**
 * Lets other apps read your average prices (PriceList), read-only, after you allow it.
 * Android asks you the first time an app wants them ("Allow Yorke's Kitchen to read
 * your Trolley Trends prices?"). See docs/sharing-prices.md.
 *
 * content://com.trolleytrends.prices/prices -> product, pence, times, last_bought
 */
class PriceProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri, projection: Array<out String>?, selection: String?,
        selectionArgs: Array<out String>?, sortOrder: String?,
    ): Cursor {
        val cursor = MatrixCursor(COLUMNS)
        val context = context ?: return cursor
        PriceList.from(OrderStore(context).load()).forEach {
            cursor.addRow(arrayOf<Any>(it.product, it.averagePence, it.times, it.lastBought.toString()))
        }
        return cursor
    }

    override fun getType(uri: Uri): String = "vnd.android.cursor.dir/vnd.com.trolleytrends.price"

    override fun insert(uri: Uri, values: ContentValues?): Uri? = throw UnsupportedOperationException("Read only")

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("Read only")

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int =
        throw UnsupportedOperationException("Read only")

    companion object {
        val COLUMNS = arrayOf("product", "pence", "times", "last_bought")
    }
}
