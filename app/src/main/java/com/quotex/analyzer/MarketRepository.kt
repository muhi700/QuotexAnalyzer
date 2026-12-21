package com.quotex.analyzer

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import java.io.IOException

data class Candle(
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val timestamp: Long
)

class MarketRepository(
    private val client: OkHttpClient = OkHttpClient()
) {
    @Throws(IOException::class)
    fun fetchCandles(url: String): List<Candle> {
        val request = Request.Builder().url(url).build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("فشل الجلب: ${response.code}")
            }
            val body = response.body?.string().orEmpty()
            return parseCandles(body)
        }
    }

    private fun parseCandles(rawJson: String): List<Candle> {
        val array = JSONArray(rawJson)
        val result = mutableListOf<Candle>()
        for (i in 0 until array.length()) {
            val item = array.getJSONObject(i)
            result.add(
                Candle(
                    open = item.getDouble("open"),
                    high = item.getDouble("high"),
                    low = item.getDouble("low"),
                    close = item.getDouble("close"),
                    timestamp = item.optLong("timestamp", 0L)
                )
            )
        }
        return result
    }
}
