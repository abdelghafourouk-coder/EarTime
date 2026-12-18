package com.eartime.app

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothClass
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.text.InputType
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// ================================================================
// التخزين الدائم
// ================================================================
object Store {
    private fun p(c: Context) = c.getSharedPreferences("eartime", Context.MODE_PRIVATE)
    private fun sessionsFile(c: Context) = File(c.filesDir, "sessions.csv")

    fun openStart(c: Context): Long = p(c).getLong("open_start", 0L)
    fun openDevice(c: Context): String = p(c).getString("open_device", "") ?: ""

    fun start(c: Context, device: String) {
        if (openStart(c) == 0L) {
            p(c).edit()
                .putLong("open_start", System.currentTimeMillis())
                .putString("open_device", device)
                .apply()
        }
    }

    fun end(c: Context, at: Long = System.currentTimeMillis()) {
        val s = openStart(c)
        if (s == 0L) return
        if (at > s) {
            try { sessionsFile(c).appendText("$s,$at\n") } catch (_: Exception) {}
        }
        p(c).edit().remove("open_start").remove("open_device").apply()
    }

    fun heartbeat(c: Context) = p(c).edit().putLong("last_alive", System.currentTimeMillis()).apply()
    fun lastAlive(c: Context): Long = p(c).getLong("last_alive", 0L)

    fun sessions(c: Context): List<LongArray> {
        val out = ArrayList<LongArray>()
        try {
            val f = sessionsFile(c)
            if (f.exists()) {
                f.forEachLine { line ->
                    val parts = line.split(",")
                    if (parts.size == 2) {
                        val a = parts[0].toLongOrNull()
                        val b = parts[1].toLongOrNull()
                        if (a != null && b != null) out.add(longArrayOf(a, b))
                    }
                }
            }
        } catch (_: Exception) {}
        val open = openStart(c)
        if (open > 0) out.add(longArrayOf(open, System.currentTimeMillis()))
        return out
    }

    fun total(list: List<LongArray>, from: Long, to: Long): Long {
        var sum = 0L
        for (s in list) {
            val a = maxOf(s[0], from)
            val b = minOf(s[1], to)
            if (b > a) sum += b - a
        }
        return sum
    }

    private val dayFmt get() = SimpleDateFormat("yyyyMMdd", Locale.US)
    fun dayKey(ms: Long): String = dayFmt.format(Date(ms))

    fun addVolume(c: Context, percent: Int) {
        val key = "vol_" + dayKey(System.currentTimeMillis())
        val cur = (p(c).getString(key, "0,0") ?: "0,0").split(",")
        val sum = (cur.getOrNull(0)?.toLongOrNull() ?: 0L) + percent
        val cnt = (cur.getOrNull(1)?.toLongOrNull() ?: 0L) + 1
        p(c).edit().putString(key, "$sum,$cnt").apply()
    }

    fun volume(c: Context, dayStartMs: Long): LongArray {
        val cur = (p(c).getString("vol_" + dayKey(dayStartMs), "0,0") ?: "0,0").split(",")
        return longArrayOf(cur.getOrNull(0)?.toLongOrNull() ?: 0L, cur.getOrNull(1)?.toLongOrNull() ?: 0L)
    }

    fun setStatus(c: Context, text: String, devices: String) =
        p(c).edit().putString("status_text", text).putString("devices", devices).apply()

    fun statusText(c: Context): String = p(c).getString("status_text", "") ?: ""
    fun devices(c: Context): String = p(c).getString("devices", "") ?: ""

    fun force(c: Context, address: String): Int = p(c).getInt("force_$address", -1)
    fun setForce(c: Context, address: String, v: Int) = p(c).edit().putInt("force_$address", v).apply()

    // modes: "day" | "week" | "month" | "year" | "custom"
    fun viewMode(c: Context): String = p(c).getString("view_mode", "week") ?: "week"
    fun setViewMode(c: Context, m: String) = p(c).edit().putString("view_mode", m).apply()

    fun customDays(c: Context): Int = p(c).getInt("custom_days", 14)
    fun setCustomDays(c: Context, d: Int) = p(c).edit().putInt("custom_days", d).apply()

    // charts: "bar" | "line"
    fun chartType(c: Context): String = p(c).getString("chart_type", "bar") ?: "bar"
    fun setChartType(c: Context, t: String) = p(c).edit().putString("chart_type", t).apply()
}

// ================================================================
// تصنيف الأجهزة
// ================================================================
fun categoryOf(c: Context, d: BluetoothDevice): String {
    val f = Store.force(c, d.address)
    if (f == 1) return "headphones"
    if (f == 0) return "other"
    val bc: BluetoothClass = try { d.bluetoothClass } catch (_: SecurityException) { null } ?: return "other"
    when (bc.deviceClass) {
        BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET,
        BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES,
        BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO -> return "headphones"
        BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO,
        BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE -> return "car"
    }
    return when (bc.majorDeviceClass) {
        BluetoothClass.Device.Major.PHONE -> "phone"
        BluetoothClass.Device.Major.COMPUTER -> "computer"
        BluetoothClass.Device.Major.AUDIO_VIDEO -> "speaker"
        else -> "other"
    }
}

fun catLabel(cat: String): String = when (cat) {
    "headphones" -> "سماعة 🎧"
    "car" -> "سيارة 🚗"
    "phone" -> "هاتف 📱"
    "computer" -> "كمبيوتر 💻"
    "speaker" -> "مكبر صوت 🔈"
    else -> "جهاز آخر"
}

// ================================================================
// الخدمة الخلفية
// ================================================================
class TrackerService : Service() {
    private val connected = HashMap<String, BluetoothDevice>()
    private var btOn = true
    private val handler = Handler(Looper.getMainLooper())
    private var statusLine = "بانتظار البلوتوث"

    private val sampler = object : Runnable {
        override fun run() {
            Store.heartbeat(this@TrackerService)
            sampleVolume()
            handler.postDelayed(this, 30_000)
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val st = intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)
                    if (st == BluetoothAdapter.STATE_OFF || st == BluetoothAdapter.STATE_TURNING_OFF) {
                        btOn = false
                        connected.clear()
                    } else if (st == BluetoothAdapter.STATE_ON) {
                        btOn = true
                    }
                }
                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    getDevice(intent)?.let { connected[it.address] = it }
                }
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    getDevice(intent)?.let { connected.remove(it.address) }
                }
            }
            update()
        }
    }

    private fun getDevice(intent: Intent): BluetoothDevice? =
        if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }

    private fun nameOf(d: BluetoothDevice): String =
        try { d.name ?: "جهاز" } catch (_: SecurityException) { "جهاز" }

    override fun onCreate() {
        super.onCreate()
        val open = Store.openStart(this)
        if (open > 0) Store.end(this, maxOf(open, Store.lastAlive(this)))

        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("eartime", "تتبع السماعة", NotificationManager.IMPORTANCE_LOW)
        )
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(receiver, filter, Context.RECEIVER_EXPORTED)
        } else {
            registerReceiver(receiver, filter)
        }
        handler.post(sampler)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        try {
            val n = buildNotification()
            if (Build.VERSION.SDK_INT >= 29) {
                startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
            } else {
                startForeground(1, n)
            }
        } catch (_: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == "RECHECK") update() else syncExisting()
        return START_STICKY
    }

    private fun syncExisting() {
        val adapter = try {
            (getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
        } catch (_: Exception) { null }
        if (adapter == null) { update(); return }
        btOn = adapter.isEnabled
        if (!btOn) { connected.clear(); update(); return }
        syncProfile(adapter, BluetoothProfile.A2DP)
        syncProfile(adapter, BluetoothProfile.HEADSET)
        update()
    }

    private fun syncProfile(adapter: BluetoothAdapter, profileId: Int) {
        try {
            adapter.getProfileProxy(this, object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                    try {
                        for (d in proxy.connectedDevices) connected[d.address] = d
                    } catch (_: SecurityException) {}
                    adapter.closeProfileProxy(profile, proxy)
                    update()
                }
                override fun onServiceDisconnected(profile: Int) {}
            }, profileId)
        } catch (_: Exception) {}
    }

    private fun headphones(): List<BluetoothDevice> =
        connected.values.filter { categoryOf(this, it) == "headphones" }

    private fun sampleVolume() {
        if (!btOn || headphones().isEmpty()) return
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (am.isMusicActive) {
                val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                if (max > 0) {
                    val pct = am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / max
                    Store.addVolume(this, pct)
                }
            }
        } catch (_: Exception) {}
    }

    private fun update() {
        val heads = headphones()
        val others = connected.values.filter { categoryOf(this, it) != "headphones" }

        if (btOn && heads.isNotEmpty()) Store.start(this, nameOf(heads[0])) else Store.end(this)

        val sb = StringBuilder()
        if (!btOn) {
            sb.append("🔴 البلوتوث مغلق")
        } else if (connected.isEmpty()) {
            sb.append("🟡 البلوتوث مفتوح بدون أي اتصال")
        } else {
            if (heads.isNotEmpty()) {
                sb.append("🎧 سماعات متصلة: ")
                    .append(heads.joinToString("، ") { nameOf(it) })
            } else {
                sb.append("🔵 متصل بأجهزة ليست سماعات")
            }
            if (others.isNotEmpty()) {
                sb.append("\nأجهزة أخرى: ")
                    .append(others.joinToString("، ") { nameOf(it) + " (" + catLabel(categoryOf(this, it)) + ")" })
            }
        }
        statusLine = sb.toString()

        val devs = connected.values.joinToString("\n") {
            it.address + "|" + nameOf(it).replace("|", " ") + "|" + categoryOf(this, it)
        }
        Store.setStatus(this, statusLine, devs)
        getSystemService(NotificationManager::class.java).notify(1, buildNotification())
    }

    private fun buildNotification(): Notification =
        Notification.Builder(this, "eartime")
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("تتبع ساعات السماعة")
            .setContentText(statusLine.lines().first())
            .setOngoing(true)
            .build()

    override fun onDestroy() {
        handler.removeCallbacks(sampler)
        try { unregisterReceiver(receiver) } catch (_: Exception) {}
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        try {
            context.startForegroundService(Intent(context, TrackerService::class.java))
        } catch (_: Exception) {}
    }
}

// ================================================================
// مخطط تفاعلي: أعمدة أو منحنى مع تحديد نقطة عند اللمس
// ================================================================
data class ChartPoint(val label: String, val valueMs: Long, val detail: String)

class ChartView(context: Context) : View(context) {
    private var points: List<ChartPoint> = emptyList()
    private var mode: String = "bar" // "bar" | "line"
    private var selectedIndex: Int = -1

    private val d = resources.displayMetrics.density
    private fun dp(v: Float) = v * d

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E2E8F0")
        strokeWidth = dp(1f)
    }
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0F766E")
    }
    private val barSelectedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#115E59")
    }
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0F766E")
        style = Paint.Style.STROKE
        strokeWidth = dp(2.8f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#260F766E")
        style = Paint.Style.FILL
    }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0F766E")
    }
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#475569")
        textSize = dp(10.5f)
        textAlign = Paint.Align.CENTER
    }
    private val infoBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0F172A")
    }
    private val infoTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        textSize = dp(11.5f)
        textAlign = Paint.Align.CENTER
    }

    private var slotWidthPx: Float = dp(44f)
    private var chartLeftPx: Float = dp(12f)

    fun setData(pts: List<ChartPoint>, chartMode: String) {
        points = pts
        mode = chartMode
        selectedIndex = pts.indexOfLast { it.valueMs > 0L }.takeIf { it >= 0 } ?: (pts.size - 1)
        val minW = maxOf(resources.displayMetrics.widthPixels - dp(56f), pts.size * dp(38f))
        slotWidthPx = if (pts.isEmpty()) dp(40f) else maxOf(dp(36f), minW / pts.size)
        requestLayout()
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val totalW = (chartLeftPx * 2f + points.size * slotWidthPx).toInt()
        val desiredH = dp(220f).toInt()
        setMeasuredDimension(maxOf(totalW, MeasureSpec.getSize(widthMeasureSpec)), desiredH)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_UP) {
            if (points.isNotEmpty()) {
                val idx = ((event.x - chartLeftPx) / slotWidthPx).toInt()
                if (idx in points.indices) {
                    selectedIndex = idx
                    invalidate()
                    return true
                }
            }
        }
        return super.onTouchEvent(event)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (points.isEmpty()) return

        val topPad = dp(34f)
        val bottomPad = dp(30f)
        val chartH = (height - topPad - bottomPad).coerceAtLeast(dp(40f))
        val maxVal = maxOf(points.maxOf { it.valueMs }, 1L).toFloat()

        // خطوط أفقية مرجعية
        for (i in 0..3) {
            val y = topPad + chartH * (i / 3f)
            canvas.drawLine(chartLeftPx, y, width - chartLeftPx, y, gridPaint)
        }

        val coords = ArrayList<Pair<Float, Float>>(points.size)
        for (i in points.indices) {
            val cx = chartLeftPx + i * slotWidthPx + slotWidthPx / 2f
            val ratio = (points[i].valueMs / maxVal).coerceIn(0f, 1f)
            val cy = topPad + chartH * (1f - ratio)
            coords.add(cx to cy)

            if (mode == "bar") {
                val bw = minOf(slotWidthPx * 0.62f, dp(26f))
                val rectTop = if (points[i].valueMs == 0L) topPad + chartH - dp(2f) else cy
                val rect = RectF(cx - bw / 2f, rectTop, cx + bw / 2f, topPad + chartH)
                val paint = if (i == selectedIndex) barSelectedPaint else barPaint
                canvas.drawRoundRect(rect, dp(5f), dp(5f), paint)
            }

            val showLabel = points.size <= 14 || i % 3 == 0 || i == selectedIndex
            if (showLabel) {
                canvas.drawText(points[i].label, cx, height - dp(10f), labelPaint)
            }
        }

        if (mode == "line" && coords.size >= 2) {
            val linePath = Path()
            val fillPath = Path()
            linePath.moveTo(coords[0].first, coords[0].second)
            fillPath.moveTo(coords[0].first, topPad + chartH)
            fillPath.lineTo(coords[0].first, coords[0].second)

            for (i in 1 until coords.size) {
                val prev = coords[i - 1]
                val curr = coords[i]
                val midX = (prev.first + curr.first) / 2f
                linePath.cubicTo(midX, prev.second, midX, curr.second, curr.first, curr.second)
                fillPath.cubicTo(midX, prev.second, midX, curr.second, curr.first, curr.second)
            }
            fillPath.lineTo(coords.last().first, topPad + chartH)
            fillPath.close()

            canvas.drawPath(fillPath, fillPaint)
            canvas.drawPath(linePath, linePaint)

            for (i in coords.indices) {
                val r = if (i == selectedIndex) dp(5.5f) else dp(3f)
                canvas.drawCircle(coords[i].first, coords[i].second, r, dotPaint)
            }
        }

        // شارة توضيحية للعنصر المحدد
        if (selectedIndex in points.indices) {
            val pt = points[selectedIndex]
            val cx = coords[selectedIndex].first.coerceIn(dp(64f), width - dp(64f))
            val text = "${pt.label}: ${pt.detail}"
            val boxW = maxOf(infoTextPaint.measureText(text) + dp(20f), dp(80f))
            val boxRect = RectF(cx - boxW / 2f, dp(4f), cx + boxW / 2f, dp(26f))
            canvas.drawRoundRect(boxRect, dp(10f), dp(10f), infoBgPaint)
            canvas.drawText(text, cx, dp(19f), infoTextPaint)
        }
    }
}

// ================================================================
// الشاشة الرئيسية
// ================================================================
class MainActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var statusTv: TextView
    private lateinit var devicesBox: LinearLayout
    private lateinit var periodTv: TextView
    private lateinit var summaryTv: TextView
    private lateinit var listTv: TextView
    private lateinit var periodEt: EditText
    private lateinit var chartView: ChartView
    private lateinit var chartScroll: HorizontalScrollView
    private lateinit var barBtn: Button
    private lateinit var lineBtn: Button
    private val modeButtons = LinkedHashMap<String, Button>()

    private var lastDevices = "__init__"
    private val dayFmt = SimpleDateFormat("EEE d/M", Locale("ar"))
    private val monthFmt = SimpleDateFormat("MMM", Locale("ar"))

    private val tick = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 2000)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun card(bgHex: String = "#FFFFFF", borderHex: String = "#E2E8F0"): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(Color.parseColor(bgHex))
                setStroke(dp(1), Color.parseColor(borderHex))
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }

    private fun tv(size: Float, bold: Boolean = false, colorHex: String = "#0F172A"): TextView =
        TextView(this).apply {
            textSize = size
            setTextColor(Color.parseColor(colorHex))
            if (bold) setTypeface(typeface, Typeface.BOLD)
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            setPadding(0, dp(3), 0, dp(3))
        }

    private fun stylePillButton(btn: Button, active: Boolean) {
        btn.background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(Color.parseColor(if (active) "#0F766E" else "#F1F5F9"))
            setStroke(dp(1), Color.parseColor(if (active) "#0F766E" else "#CBD5E1"))
        }
        btn.setTextColor(Color.parseColor(if (active) "#FFFFFF" else "#0F172A"))
        btn.textSize = 13f
        btn.setPadding(dp(14), dp(8), dp(14), dp(8))
        (btn.layoutParams as? LinearLayout.LayoutParams)?.let {
            it.marginEnd = dp(6)
            btn.layoutParams = it
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F8FAFC"))
            setPadding(dp(16), dp(28), dp(16), dp(28))
        }

        // العنوان + الحالة
        val headerCard = card("#FFFFFF")
        headerCard.addView(tv(24f, true).apply { text = "ساعات السماعة" })
        statusTv = tv(14.5f, colorHex = "#334155").also { headerCard.addView(it) }
        devicesBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(6), 0, 0)
        }
        headerCard.addView(devicesBox)
        root.addView(headerCard)

        // بطاقة المخطط والتحكم
        val chartCard = card("#FFFFFF")
        val modeRow = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val modes = listOf(
            "day" to "اليوم (24 ساعة)",
            "week" to "الأسبوع (7 أيام)",
            "month" to "الشهر (30 يوم)",
            "year" to "السنة (12 شهر)"
        )
        for ((key, label) in modes) {
            val b = Button(this).apply {
                text = label
                setOnClickListener {
                    Store.setViewMode(this@MainActivity, key)
                    refresh()
                }
            }
            modeButtons[key] = b
            modeRow.addView(b)
        }
        chartCard.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(modeRow)
        })

        // تبديل أعمدة / منحنى + مدة مخصصة
        val toggleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(10), 0, dp(8))
        }
        barBtn = Button(this).apply {
            text = "▮ أعمدة"
            setOnClickListener {
                Store.setChartType(this@MainActivity, "bar")
                refresh()
            }
        }
        lineBtn = Button(this).apply {
            text = "📈 منحنى"
            setOnClickListener {
                Store.setChartType(this@MainActivity, "line")
                refresh()
            }
        }
        toggleRow.addView(barBtn)
        toggleRow.addView(lineBtn)

        periodEt = EditText(this).apply {
            hint = "أيام"
            textDirection = View.TEXT_DIRECTION_LTR
            textAlignment = View.TEXT_ALIGNMENT_CENTER
            inputType = InputType.TYPE_CLASS_NUMBER
            setBackgroundColor(Color.parseColor("#F1F5F9"))
            setPadding(dp(8), dp(6), dp(8), dp(6))
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            }
        }
        val customBtn = Button(this).apply {
            text = "مخصص"
            setOnClickListener {
                val n = periodEt.text.toString().trim().toIntOrNull()
                if (n != null && n in 1..365) {
                    Store.setCustomDays(this@MainActivity, n)
                    Store.setViewMode(this@MainActivity, "custom")
                    refresh()
                }
            }
        }
        toggleRow.addView(periodEt)
        toggleRow.addView(customBtn)
        chartCard.addView(toggleRow)

        periodTv = tv(14f, true, "#0F766E").also { chartCard.addView(it) }
        chartView = ChartView(this)
        chartScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(chartView)
        }
        chartCard.addView(chartScroll)
        root.addView(chartCard)

        // بطاقة الملخص والتفاصيل
        val statsCard = card("#FFFFFF")
        summaryTv = tv(17f, true, "#0F172A").also { statsCard.addView(it) }
        listTv = tv(13.5f, colorHex = "#334155").also {
            it.setLineSpacing(dp(5).toFloat(), 1f)
            statsCard.addView(it)
        }
        root.addView(statsCard)

        // ملاحظة وزر التفعيل
        val footer = card("#F1F5F9", "#CBD5E1")
        footer.addView(tv(11.5f, colorHex = "#64748B").apply {
            text = "يُحسب وقت اتصال السماعة بالهاتف، ومتوسط الصوت = نسبة مستوى الوسائط أثناء التشغيل الفعلي."
        })
        footer.addView(Button(this).apply {
            text = "تفعيل / تحديث التتبع"
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#0F766E"))
            }
            setTextColor(Color.WHITE)
            setOnClickListener { ensurePermissionsAndStart("RECHECK") }
        })
        root.addView(footer)

        setContentView(ScrollView(this).apply { addView(root) })
        ensurePermissionsAndStart()
    }

    private fun ensurePermissionsAndStart(action: String? = null) {
        val needed = ArrayList<String>()
        if (Build.VERSION.SDK_INT >= 31) needed.add(Manifest.permission.BLUETOOTH_CONNECT)
        if (Build.VERSION.SDK_INT >= 33) needed.add(Manifest.permission.POST_NOTIFICATIONS)
        val missing = needed.filter {
            checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) startTracking(action) else requestPermissions(missing.toTypedArray(), 1)
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        startTracking()
    }

    private fun startTracking(action: String? = null) {
        if (Build.VERSION.SDK_INT >= 31 &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) return
        try {
            val i = Intent(this, TrackerService::class.java)
            if (action != null) i.action = action
            startForegroundService(i)
        } catch (_: Exception) {}
    }

    override fun onResume() {
        super.onResume()
        handler.post(tick)
    }

    override fun onPause() {
        handler.removeCallbacks(tick)
        super.onPause()
    }

    private fun fmt(ms: Long): String {
        if (ms < 60_000) return "${ms / 1000} ث"
        val m = ms / 60_000
        return "${m / 60} س ${m % 60} د"
    }

    private fun rebuildDevices(devs: String) {
        devicesBox.removeAllViews()
        if (devs.isBlank()) {
            devicesBox.addView(tv(13f, colorHex = "#64748B").apply { text = "لا توجد أجهزة متصلة حالياً" })
            return
        }
        for (line in devs.split("\n")) {
            val p = line.split("|")
            if (p.size < 3) continue
            val address = p[0]
            val cat = p[2]
            devicesBox.addView(Button(this).apply {
                text = "${p[1]} — ${catLabel(cat)} (تبديل التصنيف)"
                setOnClickListener {
                    Store.setForce(this@MainActivity, address, if (cat == "headphones") 0 else 1)
                    startTracking("RECHECK")
                }
            })
        }
    }

    private fun refresh() {
        val open = Store.openStart(this)
        val now = System.currentTimeMillis()
        var st = Store.statusText(this).ifBlank { "جارٍ التحقق من البلوتوث…" }
        if (open > 0) st += "\nمدة الجلسة الحالية: ${fmt(now - open)}"
        statusTv.text = st

        val devs = Store.devices(this)
        if (devs != lastDevices) {
            lastDevices = devs
            rebuildDevices(devs)
        }

        val viewMode = Store.viewMode(this)
        val chartType = Store.chartType(this)
        for ((k, b) in modeButtons) stylePillButton(b, k == viewMode)
        stylePillButton(barBtn, chartType == "bar")
        stylePillButton(lineBtn, chartType == "line")

        val list = Store.sessions(this)
        val todayCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val todayStart = todayCal.timeInMillis

        val points = ArrayList<ChartPoint>()
        val lines = StringBuilder()
        var totalMs = 0L
        var volSum = 0L
        var volCnt = 0L
        var divisorDays = 1

        when (viewMode) {
            "day" -> {
                periodTv.text = "العرض: اليوم (عمود لكل ساعة)"
                divisorDays = 1
                val v = Store.volume(this, todayStart)
                volSum = v[0]; volCnt = v[1]
                for (h in 0..23) {
                    val c = Calendar.getInstance().apply {
                        timeInMillis = todayStart
                        set(Calendar.HOUR_OF_DAY, h)
                    }
                    val from = c.timeInMillis
                    val to = from + 3_600_000L
                    val t = Store.total(list, from, to)
                    totalMs += t
                    val lbl = String.format(Locale.US, "%02d", h)
                    points.add(ChartPoint(lbl, t, fmt(t)))
                    if (t > 0L) lines.append("$lbl:00 — ${fmt(t)}\n")
                }
            }
            "year" -> {
                periodTv.text = "العرض: السنة (عمود لكل شهر)"
                val year = todayCal.get(Calendar.YEAR)
                divisorDays = maxOf(1, todayCal.get(Calendar.DAY_OF_YEAR))
                for (m in 0..11) {
                    val startC = Calendar.getInstance().apply {
                        set(year, m, 1, 0, 0, 0); set(Calendar.MILLISECOND, 0)
                    }
                    val endC = (startC.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
                    val t = Store.total(list, startC.timeInMillis, endC.timeInMillis)
                    totalMs += t
                    val lbl = monthFmt.format(Date(startC.timeInMillis))
                    points.add(ChartPoint(lbl, t, fmt(t)))
                    lines.append("$lbl — ${fmt(t)}\n")
                }
            }
            else -> {
                val days = if (viewMode == "month") 30 else if (viewMode == "custom") Store.customDays(this) else 7
                divisorDays = days
                periodTv.text = if (viewMode == "month") "العرض: آخر 30 يوم (عمود لكل يوم)"
                else if (viewMode == "custom") "العرض: آخر $days يوم"
                else "العرض: آخر 7 أيام (عمود لكل يوم)"

                for (i in (days - 1) downTo 0) {
                    val c = Calendar.getInstance().apply {
                        timeInMillis = todayStart
                        add(Calendar.DAY_OF_YEAR, -i)
                    }
                    val from = c.timeInMillis
                    val to = from + 86_400_000L
                    val t = Store.total(list, from, to)
                    val v = Store.volume(this, from)
                    totalMs += t
                    volSum += v[0]; volCnt += v[1]
                    val lbl = dayFmt.format(Date(from))
                    points.add(ChartPoint(lbl, t, fmt(t)))
                    val volTxt = if (v[1] > 0) " • 🔊 ${v[0] / v[1]}%" else ""
                    lines.append("$lbl — ${fmt(t)}$volTxt\n")
                }
            }
        }

        chartView.setData(points, chartType)

        val avgVol = if (volCnt > 0) "${volSum / volCnt}%" else "—"
        summaryTv.text = "الإجمالي: ${fmt(totalMs)}  |  المتوسط اليومي: ${fmt(totalMs / divisorDays)}  |  الصوت: $avgVol"
        val body = lines.toString().trim().ifEmpty { "لا توجد جلسات مسجلة في هذه المدة." }
        if (listTv.text.toString() != body) listTv.text = body
    }
}
