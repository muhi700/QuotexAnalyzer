package com.quotex.analyzer

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import java.util.Calendar
import java.util.Locale

data class BinarySignal(
    val pair: String,
    val direction: String,
    val entryTime: String,
    val duration: String,
    val strengthLabel: String,
    val score: Int,
    val marketStatus: String,
    val noMartingale: Boolean = true
)

private fun evaluateSignal(
    pair: String,
    duration: String,
    rsi: Double,
    adx: Double,
    emaDiffPips: Double,
    leadMinutes: Int = 2
): BinarySignal {
    val cal = Calendar.getInstance().apply {
        add(Calendar.MINUTE, leadMinutes)
    }
    val entry = String.format(
        Locale.US,
        "%02d:%02d",
        cal.get(Calendar.HOUR_OF_DAY),
        cal.get(Calendar.MINUTE)
    )

    val validRsi = rsi in 0.0..100.0
    val weakMarket = !validRsi || adx < 18.0 || kotlin.math.abs(emaDiffPips) < 0.5

    if (weakMarket) {
        val score = (adx * 1.5).toInt().coerceIn(5, 42)
        return BinarySignal(
            pair = pair.uppercase().ifBlank { "USDJPY" },
            direction = "سوق غير جيد — تجنب الدخول",
            entryTime = entry,
            duration = duration,
            strengthLabel = "غير مناسبة للدخول",
            score = score,
            marketStatus = "تذبذب أو ضعف زخم (ADX < 18 أو فرق EMA ضعيف)"
        )
    }

    val bullishSetup = emaDiffPips >= 0.5 && rsi <= 65.0
    val bearishSetup = emaDiffPips <= -0.5 && rsi >= 35.0

    var score = 45
    val direction = when {
        bullishSetup && rsi <= 35.0 -> {
            score += 35
            "CALL (صعود)"
        }
        bearishSetup && rsi >= 65.0 -> {
            score += 35
            "PUT (هبوط)"
        }
        bullishSetup -> {
            score += 15
            "CALL (صعود)"
        }
        bearishSetup -> {
            score += 15
            "PUT (هبوط)"
        }
        else -> {
            score -= 25
            "سوق غير جيد — تعارض المؤشرات"
        }
    }

    score += if (adx >= 25.0) 20 else 5

    val clampedScore = score.coerceIn(0, 100)
    val isBadMarket = direction.startsWith("سوق غير جيد") || clampedScore < 55

    val finalDirection = if (isBadMarket && !direction.startsWith("سوق غير جيد")) {
        "سوق غير جيد — لا تدخل"
    } else {
        direction
    }

    val strengthLabel = when {
        isBadMarket -> "سوق غير جيد — تجنب الدخول"
        clampedScore >= 75 -> "قوية — مناسبة للدخول"
        else -> "متوسطة — راقب التأكيد"
    }

    return BinarySignal(
        pair = pair.uppercase().ifBlank { "USDJPY" },
        direction = finalDirection,
        entryTime = entry,
        duration = duration,
        strengthLabel = strengthLabel,
        score = clampedScore,
        marketStatus = if (isBadMarket) "فلتر الأمان أوقف الصفقة" else "اتجاه واضح بدون مضاعفة"
    )
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
                MaterialTheme(colorScheme = darkColorScheme()) {
                    QuotexSignalsScreen()
                }
            }
        }
    }
}

@Composable
private fun QuotexSignalsScreen() {
    val pairs = listOf("USDJPY", "EURUSD", "GBPUSD", "AUDUSD")
    val durations = listOf("1m", "5m")

    var selectedPair by remember { mutableStateOf("USDJPY") }
    var selectedDuration by remember { mutableStateOf("1m") }
    var rsiText by remember { mutableStateOf("50") }
    var adxText by remember { mutableStateOf("15") }
    var emaDiffText by remember { mutableStateOf("0") }
    var autoAnalyze by remember { mutableStateOf(true) }

    var signal by remember {
        mutableStateOf(evaluateSignal("USDJPY", "1m", 50.0, 15.0, 0.0))
    }

    fun recompute() {
        val rsi = rsiText.toDoubleOrNull() ?: -1.0
        val adx = adxText.toDoubleOrNull() ?: 0.0
        val emaDiff = emaDiffText.toDoubleOrNull() ?: 0.0
        signal = evaluateSignal(selectedPair, selectedDuration, rsi, adx, emaDiff)
    }

    LaunchedEffect(selectedPair, selectedDuration, rsiText, adxText, emaDiffText, autoAnalyze) {
        recompute()
        while (autoAnalyze) {
            delay(15_000L)
            recompute()
        }
    }

    Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "QuotexAnalyzer — تحليل تلقائي بدون مضاعفة",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                pairs.forEach { p ->
                    FilterChip(
                        selected = selectedPair == p,
                        onClick = { selectedPair = p },
                        label = { Text(p) }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                durations.forEach { d ->
                    FilterChip(
                        selected = selectedDuration == d,
                        onClick = { selectedDuration = d },
                        label = { Text("المدة $d") }
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = rsiText,
                    onValueChange = { rsiText = it },
                    label = { Text("RSI") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                OutlinedTextField(
                    value = adxText,
                    onValueChange = { adxText = it },
                    label = { Text("ADX") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
                OutlinedTextField(
                    value = emaDiffText,
                    onValueChange = { emaDiffText = it },
                    label = { Text("فرق EMA") },
                    modifier = Modifier.weight(1f),
                    singleLine = true
                )
            }

            Button(
                onClick = { autoAnalyze = !autoAnalyze },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (autoAnalyze) "التحليل التلقائي: شغال (إيقاف مؤقت)"
                    else "التحليل التلقائي: متوقف (تشغيل)"
                )
            }

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("الزوج: ${signal.pair}", fontWeight = FontWeight.Bold)
                    Text("الاتجاه: ${signal.direction}")
                    Text("الدخول: ${signal.entryTime}")
                    Text("المدة: ${signal.duration}")
                    Text("قوة الإشارة: ${signal.strengthLabel} (${signal.score}/100)")
                    Text("حالة السوق: ${signal.marketStatus}")
                    Text("النظام: دخول ثابت — من غير مضاعفة")
                }
            }
        }
    }
}
