package com.quotex.analyzer

import android.app.Activity
import android.os.Bundle
import android.graphics.Color
import android.view.Gravity
import android.widget.*

class MainActivity : Activity() {
    private val bg = Color.rgb(11, 18, 32)
    private val panel = Color.rgb(23, 36, 56)
    private val muted = Color.rgb(156, 163, 175)
    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(22), dp(18), dp(18))
            setBackgroundColor(bg)
            layoutDirection = LinearLayout.LayoutDirection.RTL
        }
        val scroll = ScrollView(this).apply { addView(root) }

        root.addView(label("QUOTEX ANALYZER", 24, Color.WHITE, true))
        root.addView(label("محلل السوق | OTC والسوق العادي", 14, muted))
        space(root, 18)
        root.addView(card("حالة الاتصال", "لم يتم ربط مصدر أسعار مباشر بعد", "#FBBF24"))
        space(root, 12)
        root.addView(card("السوق", "OTC + السوق العادي", "#FFFFFF"))
        space(root, 12)
        root.addView(card("الأزواج", "فحص جميع الأزواج المتاحة تلقائياً", "#FFFFFF"))
        space(root, 12)
        root.addView(card("توقيت الإشارة", "قبل الدخول بـ 30 ثانية", "#FFFFFF"))
        space(root, 12)
        root.addView(card("الدخول", "مع بداية شمعة جديدة | مدة الصفقة 1m", "#FFFFFF"))
        space(root, 20)
        root.addView(label("آخر إشارة", 18, Color.WHITE, true))
        space(root, 8)
        root.addView(card("NO TRADE", "بانتظار بيانات سوق موثوقة. لن نعرض إشارات وهمية.", "#FBBF24"))
        space(root, 18)
        root.addView(label("المؤشرات", 18, Color.WHITE, true))
        root.addView(label("RSI: --       MACD: --       ADX: --       EMA: --", 14, muted))
        space(root, 20)
        root.addView(label("تنبيه: هذا الإصدار واجهة أولية. تفعيل الإشارات يتطلب ربط مزود بيانات حي والتحقق من تحديث الأسعار.", 13, muted))
        setContentView(scroll)
    }

    private fun label(text: String, size: Int, color: Int, bold: Boolean = false): TextView = TextView(this).apply {
        this.text = text
        textSize = size.toFloat()
        setTextColor(color)
        if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
        gravity = Gravity.RIGHT
        setPadding(dp(2), dp(5), dp(2), dp(5))
    }

    private fun card(title: String, body: String, bodyColor: String): LinearLayout {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setBackgroundColor(panel)
        }
        box.addView(label(title, 13, muted, true))
        val c = try { Color.parseColor(bodyColor) } catch (_: Exception) { Color.WHITE }
        box.addView(label(body, 17, c, true))
        return box
    }
    private fun space(root: LinearLayout, h: Int) {
        root.addView(Space(this), LinearLayout.LayoutParams(1, dp(h)))
    }
}
