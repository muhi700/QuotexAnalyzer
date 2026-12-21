package com.quotex.analyzer

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

data class Candle(
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val timestamp: Long
)

data class MarketAnalysis(
    val symbol: String,
    val lastClose: Double,
    val lastCandleTimeGmt3: String,
    val rsi: Double,
    val emaFast: Double,
    val emaSlow: Double,
    val emaDiff: Double,
    val adx: Double,
    val signal: String,
    val reason: String
)

class MarketRepository(
    private val client: OkHttpClient = OkHttpClient()
) {
    fun normalizeForexSymbol(rawInput: String): String {
        val cleaned = rawInput.trim().uppercase(Locale.US)
            .replace("/", "")
            .replace("-", "")
            .replace("_", "")
            .replace(":", "")
        if (cleaned.startsWith("OANDA")) {
            val pair = cleaned.removePrefix("OANDA")
            return if (pair.length == 6) {
                "OANDA:${pair.substring(0, 3)}_${pair.substring(3, 6)}"
            } else {
                rawInput.trim()
            }
        }
        return if (cleaned.length == 6) {
            "OANDA:${cleaned.substring(0, 3)}_${cleaned.substring(3, 6)}"
        } else {
            rawInput.trim()
        }
    }

    fun fetchForexCandles(
        symbolInput: String,
        apiKey: String,
        resolution: String = "5",
        lookbackSeconds: Long = 60 * 60 * 12
    ): List<Candle> {
        val token = apiKey.trim()
        require(token.isNotEmpty()) { "أدخل مفتاح Finnhub API Token أولاً." }

        val symbol = normalizeForexSymbol(symbolInput)
        val toSec = System.currentTimeMillis() / 1000L
        val fromSec = max(0L, toSec - lookbackSeconds)

        val url = "https://finnhub.io/api/v1/forex/candle" +
            "?symbol=$symbol&resolution=$resolution&from=$fromSec&to=$toSec&token=$token"

        val request = Request.Builder().url(url).get().build()

        client.newCall(request).execute().use { response ->
            val body = response.body?.string().orEmpty()
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}:${body.take(160)}")
            }

            val json = JSONObject(body)
            val status = json.optString("s", "")
            if (status != "ok") {
                val errMsg = json.optString("error", status.ifEmpty { "no_data" })
                throw IOException("Finnhub status: $errMsg")
            }

            val closes = json.optJSONArray("c") ?: throw IOException("Missing close array")
            val highs = json.optJSONArray("h") ?: throw IOException("Missing high array")
            val lows = json.optJSONArray("l") ?: throw IOException("Missing low array")
            val opens = json.optJSONArray("o") ?: throw IOException("Missing open array")
            val times = json.optJSONArray("t") ?: throw IOException("Missing timestamp array")

            val count = minOf(closes.length(), highs.length(), lows.length(), opens.length(), times.length())
            if (count == 0) {
                throw IOException("لا توجد شموع متاحة لهذا الزوج.")
            }

            val candles = ArrayList<Candle>(count)
            for (i in 0 until count) {
                candles.add(
                    Candle(
                        open = opens.optDouble(i, 0.0),
                        high = highs.optDouble(i, 0.0),
                        low = lows.optDouble(i, 0.0),
                        close = closes.optDouble(i, 0.0),
                        timestamp = times.optLong(i, 0L)
                    )
                )
            }
            return candles
        }
    }

    fun analyzeCandles(symbolInput: String, candles: List<Candle>): MarketAnalysis {
        val symbol = normalizeForexSymbol(symbolInput)
        require(candles.size >= 25) { "عدد الشموع غير كافٍ للتحليل (${candles.size})." }

        val closes = candles.map { it.close }
        val rsi = calculateRsi(closes, 14)
        val emaFast = calculateEma(closes, 9)
        val emaSlow = calculateEma(closes, 21)
        val emaDiff = emaFast - emaSlow
        val adx = calculateApproximateAdx(candles, 14)

        val last = candles.last()
        val timeFormatted = formatGmt3(last.timestamp)

        val (signal, reason) = when {
            adx < 18.0 -> "NO TRADE" to "السوق ضعيف (ADX < 18)"
            rsi <= 30.0 && emaDiff >= -0.0005 -> "CALL" to "تشبع بيعي مع دعم EMA"
            rsi >= 70.0 && emaDiff <= 0.0005 -> "PUT" to "تشبع شرائي مع ضغط EMA"
            else -> "WAIT" to "لا يوجد توافق واضح للدخول"
        }

        return MarketAnalysis(
            symbol = symbol,
            lastClose = last.close,
            lastCandleTimeGmt3 = timeFormatted,
            rsi = rsi,
            emaFast = emaFast,
            emaSlow = emaSlow,
            emaDiff = emaDiff,
            adx = adx,
            signal = signal,
            reason = reason
        )
    }

    private fun calculateEma(values: List<Double>, period: Int): Double {
        val k = 2.0 / (period + 1)
        var ema = values.first()
        for (i in 1 until values.size) {
            ema = values[i] * k + ema * (1.0 - k)
        }
        return ema
    }

    private fun calculateRsi(closes: List<Double>, period: Int): Double {
        if
