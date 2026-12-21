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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.util.Locale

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
    val resolutions = listOf("1", "5")

    val repository = remember { MarketRepository() }

    var selectedPair by remember { mutableStateOf("USDJPY") }
    var selectedResolution by remember { mutableStateOf("5") }
    var apiKey by remember { mutableStateOf("") }
    var autoAnalyze by remember { mutableStateOf(false) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var analysis by remember { mutableStateOf<MarketAnalysis?>(null) }
    var refreshTick by remember { mutableStateOf(0) }

    suspend fun runAnalysis() {
        val token = apiKey.trim()
        if (token.isEmpty()) {
            errorMessage = "أدخل مفتاح Finnhub API Token لجلب الشموع الحية."
            return
        }
        isLoading = true
        errorMessage = null
        try {
            val result = withContext(Dispatchers.IO) {
                val candles = repository.fetchForexCandles(
                    symbolInput = selectedPair,
                    apiKey = token,
                    resolution = selectedResolution
                )
                repository.analyzeCandles(selectedPair, candles)
            }
            analysis = result
        } catch (e: Exception) {
            errorMessage = e.message ?: "تعذر جلب البيانات أو تحليلها."
        } finally {
            isLoading = false
        }
    }

    LaunchedEffect(selectedPair, selectedResolution, refreshTick) {
        if (apiKey.isNotBlank()) {
            runAnalysis()
        }
    }

    LaunchedEffect(autoAnalyze, selectedPair, selectedResolution, apiKey) {
        while (autoAnalyze) {
            runAnalysis()
            delay(30_000L)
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
                text = "QuotexAnalyzer — بيانات Finnhub الحية",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold
            )

            OutlinedTextField(
                value = apiKey,
                onValueChange = { apiKey = it },
                label = { Text("Finnhub API Token") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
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
                resolutions.forEach { r ->
                    FilterChip(
                        selected = selectedResolution == r,
                        onClick = { selectedResolution = r },
                        label = { Text("فريم ${r}m") }
                    )
                }
            }

            Button(
                onClick = { refreshTick++ },
                enabled = !isLoading,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (isLoading) "جاري التحليل..." else "تحليل الآن")
            }

            Button(
                onClick = { autoAnalyze = !autoAnalyze },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    if (autoAnalyze) "التحديث التلقائي: شغال (إيقاف)"
                    else "التحديث التلقائي: متوقف (تشغيل)"
                )
            }

            if (errorMessage != null) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer
                    )
                ) {
                    Text(
                        text = errorMessage.orEmpty(),
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }

            analysis?.let { item ->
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
                        Text("الزوج: ${item.symbol}", fontWeight = FontWeight.Bold)
                        Text("الإشارة: ${item.signal}")
                        Text("السبب: ${item.reason}")
                        Text("آخر إغلاق: ${item.lastClose}")
                        Text("توقيت الشمعة (GMT+3): ${item.lastCandleTimeGmt3}")
                        Text("RSI(14): ${String.format(Locale.US, "%.2f", item.rsi)}")
                        Text("EMA(9/21): ${String.format(Locale.US, "%.5f", item.emaFast)} / ${String.format(Locale.US, "%.5f", item.emaSlow)}")
                        Text("ADX(14): ${String.format(Locale.US, "%.2f", item.adx)}")
                        Text("النظام: دخول ثابت — بدون مضاعفة")
                    }
                }
            }
        }
    }
}
