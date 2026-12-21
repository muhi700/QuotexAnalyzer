package com.quotex.analyzer

import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.IOException
import kotlin.math.abs
import kotlin.math.max

data class Candle(
    val open: Double,
    val high: Double,
    val low: Double,
    val close: Double,
    val timestamp: Long
)

data class MarketAnalysis(
    val pair: String,
    val duration: String,
    val direction: String,
    val strengthLabel: String,
    val score: Int,
    val marketStatus: String,
    val rsi: Double,
    val adx: Double,
    val emaDiff: Double,
    val lastCandleTime: Long,
    val isLive: Boolean
)

class MarketRepository(
    private val client: OkHttpClient = OkHttpClient()
) {
    fun toFinnhubSymbol(pair: String): String = when (pair.uppercase()) {
        "USDJPY" -> "OANDA:USD_JPY"
        "EURUSD" -> "OANDA:EUR_USD"
        "GBPUSD" -> "OANDA:GBP_USD"
        "AUDUSD" -> "OANDA:AUD_USD"
        else -> "OANDA:USD_JPY"
    }

    fun toResolution(duration: String): String = when (duration) {
        "5m" -> "5"
        else -> "1"
    }

    @Throws(IOException::class)
    fun fetchForexCandles(
        symbol: String,
        resolution: String,
        fromUnixSec: Long,
        toUnixSec: Long,
        apiKey: String
    ): List<Candle> {
        val url =
            "https://finnhub.io/api/v1/forex/candle?symbol=$symbol&resolution=$resolution&from=$fromUnixSec&to=$toUnixSec&token=$apiKey"
        val request = Request.Builder().url(url).build()

        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}")
            }
            val body = response.body?.string().orEmpty()
            val json = JSONObject(body)
            val status = json.optString("s")
            if (status != "ok") {
                throw IOException("Finnhub status: $status")
            }

            val closes = json.getJSONArray("c")
            val highs = json.getJSONArray("h")
            val lows = json.getJSONArray("l")
            val opens = json.getJSONArray("o")
            val times = json.getJSONArray("t")

            val candles = mutableListOf<Candle>()
            for (i in 0 until closes.length()) {
                candles.add(
                    Candle(
                        open = opens.getDouble(i),
                        high = highs.getDouble(i),
                        low = lows.getDouble(i),
                        close = closes.getDouble(i),
                        timestamp = times.getLong(i)
                    )
                )
            }
            return candles
        }
    }

    fun analyzeCandles(
        pair: String,
        duration: String,
        candles: List<Candle>
    ): MarketAnalysis {
        if (candles.size < 25) {
            return MarketAnalysis(
                pair = pair,
                duration = duration,
                direction = "سوق غير جيد — بيانات غير كافية",
                strengthLabel = "تجنب الدخول",
                score = 10,
                marketStatus = "عدد الشموع المستلمة أقل من المطلوب",
                rsi = 0.0,
                adx = 0.0,
                emaDiff = 0.0,
                lastCandleTime = candles.lastOrNull()?.timestamp ?: 0L,
                isLive = false
            )
        }

        val closes = candles.map { it.close }
        val rsi = computeRsi(closes, 14)
        val emaFast = computeEma(closes, 9)
        val emaSlow = computeEma(closes, 21)
        val emaDiff = emaFast - emaSlow
        val adx = computeApproxAdx(candles, 14)

        val minDiff = if (pair.uppercase().contains("JPY")) 0.03 else 0.0003
        val weakMarket = adx < 18.0 || abs(emaDiff) < minDiff

        if (weakMarket) {
            return MarketAnalysis(
                pair = pair,
                duration = duration,
                direction = "سوق غير جيد — تجنب الدخول",
                strengthLabel = "غير مناسبة للدخول",
                score = (adx * 1.5).toInt().coerceIn(10, 42),
                marketStatus = "ضعف زخم أو تذبذب حقيقي",
                rsi = rsi,
                adx = adx,
                emaDiff = emaDiff,
                lastCandleTime = candles.last().timestamp,
                isLive = true
            )
        }

        val bullish = emaDiff >= minDiff && rsi <= 65.0
        val bearish = emaDiff <= -minDiff && rsi >= 35.0

        var score = 50
        val direction = when {
            bullish && rsi <= 38.0 -> {
                score += 30
                "CALL (صعود)"
            }
            bearish && rsi >= 62.0 -> {
                score += 30
                "PUT (هبوط)"
            }
            bullish -> {
                score += 12
                "CALL (صعود)"
            }
            bearish -> {
                score += 12
                "PUT (هبوط)"
            }
            else -> {
                score -= 25
                "سوق غير جيد — تعارض المؤشرات"
            }
        }

        score += if (adx >= 25.0) 15 else 5
        val clamped = score.coerceIn(0, 100)

        val finalDir = if (clamped < 55 && !direction.startsWith("سوق غير جيد")) {
            "سوق غير جيد — لا تدخل"
        } else {
            direction
        }

        return MarketAnalysis(
            pair = pair,
            duration = duration,
            direction = finalDir,
            strengthLabel = if (finalDir.startsWith("سوق غير جيد")) "تجنب الدخول" else if (clamped >= 75) "قوية" else "متوسطة",
            score = clamped,
            marketStatus = if (finalDir.startsWith("سوق غير جيد")) "فلتر الأمان أوقف الصفقة" else "بيانات حية — دخول ثابت بدون مضاعفة",
            rsi = rsi,
            adx = adx,
            emaDiff = emaDiff,
            lastCandleTime = candles.last().timestamp,
            isLive = true
        )
    }

    private fun computeEma(values: List<Double>, period: Int): Double {
        val k = 2.0 / (period + 1.0)
        var ema = values.first()
        for (i in 1 until values.size) {
            ema = values[i] * k + ema * (1.0 - k)
        }
        return ema
    }

    private fun computeRsi(values: List<Double>, period: Int): Double {
        if (values.size <= period) return 50.0
        var gains = 0.0
        var losses = 0.0
        for (i in (values.size - period) until values.size) {
            val diff = values[i] - values[i - 1]
            if (diff > 0) gains += diff else losses += abs(diff)
        }
        if (losses == 0.0) return 100.0
        val rs = gains / losses
        return 100.0 - (100.0 / (1.0 + rs))
    }

    private fun computeApproxAdx(candles: List<Candle>, period: Int): Double {
        if (candles.size <= period + 1) return 0.0
        var trSum = 0.0
        var dmPlusSum = 0.0
        var dmMinusSum = 0.0

        for (i in (candles.size - period) until candles.size) {
            val curr = candles[i]
            val prev = candles[i - 1]
            val tr = max(
                curr.high - curr.low,
                max(abs(curr.high - prev.close), abs(curr.low - prev.close))
            )
            val upMove = curr.high - prev.high
            val downMove = prev.low - curr.low
            val dmPlus = if (upMove > downMove && upMove > 0) upMove else 0.0
            val dmMinus = if (downMove > upMove && downMove > 0) downMove else 0.0

            trSum += tr
            dmPlusSum += dmPlus
            dmMinusSum += dmMinus
        }

        if (trSum == 0.0) return 0.0
        val diPlus = (dmPlusSum / trSum) * 100.0
        val diMinus = (dmMinusSum / trSum) * 100.0
        val sum = diPlus + diMinus
        if (sum == 0.0) return 0.0
        return (abs(diPlus - diMinus) / sum) * 100.0
    }
}
