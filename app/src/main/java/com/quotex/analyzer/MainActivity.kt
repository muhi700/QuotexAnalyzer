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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import java.time.LocalTime
import java.time.format.DateTimeFormatter

data class BinarySignal(
    val pair: String,
    val direction: String,
    val entryTime: String,
    val duration: String,
    val strengthLabel: String,
    val score: Int,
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
    val now = LocalTime.now()
    val entry = now.plusMinutes(leadMinutes.toLong()).format(DateTimeFormatter.ofPattern("HH:mm"))

    var score = 40
    val direction = when {
        rsi <= 32.0 && emaDiffPips >= 0.0 -> {
            score += 30
            "CALL (شراء)"
        }
        rsi >= 68.0 && emaDiffPips <= 0.0 -> {
            score += 30
            "PUT (بيع)"
        }
        emaDiffPips > 0.0 -> {
            score += 10
            "CALL (شراء)"
        }
        else -> {
            score += 10
            "PUT (بيع)"
        }
    }

    if (adx >= 25.0) score += 20 else if (adx < 18.0) score -= 15
    val clampedScore = score.coerceIn(0, 100)

    val strengthLabel = when {
        clampedScore >= 75 -> "قوية — مناسبة للدخول"
        clampedScore >= 55 -> "متوسطة — راقب التأكيد"
        else -> "ضعيفة — تجنب الدخول"
    }

    return BinarySignal(
        pair = pair.uppercase().ifBlank { "USDJPY" },
        direction = direction,
        entryTime = entry,
        duration = duration,
        strengthLabel = strengthLabel,
        score = clampedScore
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
    var rsiText by remember { mutableStateOf("28") }
    var adxText by remember { mutableStateOf("29") }
    var emaDiffText by remember { mutableStateOf("4") }

    var signal by remember {
        mutableStateOf(evaluateSignal("USDJPY", "1m", 28.0, 29.0, 4.0))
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
                text = "QuotexAnalyzer — إشارات بدون مضاعفة",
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
                onClick = {
                    val rsi = rsiText.toDoubleOrNull() ?: 50.0
                    val adx = adxText.toDoubleOrNull() ?: 20.0
                    val emaDiff = emaDiffText.toDoubleOrNull() ?: 0.0
                    signal = evaluateSignal(selectedPair, selectedDuration, rsi, adx, emaDiff)
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("توليد إشارة الدخول القادمة")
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
                    Text("النظام: دخول ثابت — من غير مضاعفة")
                }
            }
        }
    }
}
