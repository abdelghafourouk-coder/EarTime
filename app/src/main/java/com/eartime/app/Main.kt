package com.eartime.app

import android.Manifest
import android.app.Activity
import android.app.DatePickerDialog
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
import android.view.GestureDetector
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.Button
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

    fun installDayStart(c: Context): Long {
        val cur = p(c).getLong("install_day_ms", 0L)
        if (cur > 0L) return cur
        val dayStart = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        p(c).edit().putLong("install_day_ms", dayStart).apply()
        return dayStart
    }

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

    fun todayStart(): Long = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun rangeStartDay(c: Context): Long {
        val saved = p(c).getLong("range_start", 0L)
        return if (saved > 0L) saved else todayStart()
    }

    fun rangeEndDay(c: Context): Long {
        val saved = p(c).getLong("range_end", 0L)
        return if (saved > 0L) saved else todayStart()
    }

    fun setRange(c: Context, startDay: Long, endDay: Long) {
        val a = minOf(startDay, endDay)
        val b = maxOf(startDay, endDay)
        p(c).edit().putLong("range_start", a).putLong("range_end", b).apply()
    }

    // "daily" | "weekly" | "monthly" | "yearly"
    fun viewMode(c: Context): String = p(c).getString("view_mode", "daily") ?: "daily"
    fun setViewMode(c: Context, mode: String) = p(c).edit().putString("view_mode", mode).apply()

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
    "headphones" -> "سماعة"
    "car" -> "سيارة"
    "phone" -> "هاتف"
    "computer" -> "كمبيوتر"
    "speaker" -> "مكبر صوت"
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
        Store.installDayStart(this)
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
            sb.append("البلوتوث مغلق")
        } else if (connected.isEmpty()) {
            sb.append("البلوتوث مفتوح بدون اتصال")
        } else {
            if (heads.isNotEmpty()) {
                sb.append("سماعات متصلة: ")
                    .append(heads.joinToString("، ") { nameOf(it) })
            } else {
                sb.append("متصل بأجهزة ليست سماعات")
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
            .setContentTitle("EarTime")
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
// مخطط تفاعلي: أعمدة أو منحنى
// ================================================================
data class ChartPoint(val label: String, val valueMs: Long, val detail: String)

class ChartView(context: Context) : View(context) {
    private var points: List<ChartPoint> = emptyList()
    private var mode: String = "bar"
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

    private var slotWidthPx: Float = dp(56f)
    private var chartLeftPx: Float = dp(16f)

    fun setData(pts: List<ChartPoint>, chartMode: String) {
        points = pts
        mode = chartMode
        selectedIndex = pts.indexOfLast { it.valueMs > 0L }.takeIf { it >= 0 } ?: (pts.size - 1)
        val availW = (resources.displayMetrics.widthPixels - dp(64f)).coerceAtLeast(dp(240f))
        slotWidthPx = if (pts.isEmpty()) dp(52f) else maxOf(dp(52f), availW / pts.size)
        requestLayout()
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val totalW = (chartLeftPx * 2f + points.size * slotWidthPx).toInt()
        val desiredH = dp(215f).toInt()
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

        val topPad = dp(36f)
        val bottomPad = dp(34f)
        val chartH = (height - topPad - bottomPad).coerceAtLeast(dp(40f))
        val maxVal = maxOf(points.maxOf { it.valueMs }, 1L).toFloat()

        for (i in 0..3) {
            val y = topPad + chartH * (i / 3f)
            canvas.drawLine(chartLeftPx, y, width - chartLeftPx, y, gridPaint)
        }

        val coords = ArrayList<Pair<Float, Float>>(points.size)
        val step = maxOf(1, (points.size / 7).coerceAtLeast(1))

        for (i in points.indices) {
            val cx = chartLeftPx + i * slotWidthPx + slotWidthPx / 2f
            val ratio = (points[i].valueMs / maxVal).coerceIn(0f, 1f)
            val cy = topPad + chartH * (1f - ratio)
            coords.add(cx to cy)

            if (mode == "bar") {
                val bw = minOf(slotWidthPx * 0.56f, dp(26f))
                val rectTop = if (points[i].valueMs == 0L) topPad + chartH - dp(2f) else cy
                val rect = RectF(cx - bw / 2f, rectTop, cx + bw / 2f, topPad + chartH)
                val paint = if (i == selectedIndex) barSelectedPaint else barPaint
                canvas.drawRoundRect(rect, dp(5f), dp(5f), paint)
            }

            if (points.size <= 7 || i % step == 0 || i == selectedIndex) {
                canvas.drawText(points[i].label, cx, height - dp(12f), labelPaint)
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

        if (selectedIndex in points.indices) {
            val pt = points[selectedIndex]
            val cx = coords[selectedIndex].first.coerceIn(dp(74f), width - dp(74f))
            val text = "${pt.label}  •  ${pt.detail}"
            val boxW = maxOf(infoTextPaint.measureText(text) + dp(22f), dp(92f))
            val boxRect = RectF(cx - boxW / 2f, dp(4f), cx + boxW / 2f, dp(27f))
            canvas.drawRoundRect(boxRect, dp(10f), dp(10f), infoBgPaint)
            canvas.drawText(text, cx, dp(20f), infoTextPaint)
        }
    }
}

// ================================================================
// دائرة نظيفة بدون كتابة داخلها
// ================================================================
data class RingStat(
    val title: String,
    val summaryValue: String,
    val fraction: Float,
    val arcColor: Int
)

class RingGaugeView(context: Context) : View(context) {
    private var stat: RingStat = RingStat("اليوم (24 ساعة)", "0 / 24 س", 0f, Color.parseColor("#16A34A"))
    private val d = resources.displayMetrics.density
    private fun dp(v: Float) = v * d

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#E2E8F0")
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.BUTT
    }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    fun setStat(s: RingStat) {
        stat = s
        arcPaint.color = s.arcColor
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(w, dp(176f).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val stroke = dp(16f)
        trackPaint.strokeWidth = stroke
        arcPaint.strokeWidth = stroke

        val radius = dp(64f)
        val cx = width / 2f
        val cy = height / 2f
        val oval = RectF(cx - radius, cy - radius, cx + radius, cy + radius)

        canvas.drawArc(oval, 0f, 360f, false, trackPaint)
        val sweep = 360f * stat.fraction.coerceIn(0f, 1f)
        if (sweep > 0f) {
            canvas.drawArc(oval, -90f, sweep, false, arcPaint)
        }
    }
}

// ================================================================
// كاروسيل الدوائر الثلاث — السحب في كامل المربع الكبير
// ================================================================
class StatsCarouselView(context: Context) : LinearLayout(context) {
    private val titleTv = TextView(context)
    private val valueTv = TextView(context)
    private val gauge = RingGaugeView(context)
    private val dotsRow = LinearLayout(context)
    private val dots = ArrayList<View>(3)
    private var items: List<RingStat> = emptyList()
    private var index = 0
    private var startX = 0f
    private var startY = 0f
    private var swiping = false

    private val d = resources.displayMetrics.density
    private fun dp(v: Int) = (v * d).toInt()

    private val gestureDetector = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onFling(
            e1: MotionEvent?,
            e2: MotionEvent,
            velocityX: Float,
            velocityY: Float
        ): Boolean {
            if (e1 == null) return false
            val dx = e2.x - e1.x
            if (Math.abs(dx) > Math.abs(e2.y - e1.y) && Math.abs(dx) > dp(24)) {
                if (dx < 0) setIndex((index + 1) % 3) else setIndex((index + 2) % 3)
                return true
            }
            return false
        }
    })

    init {
        orientation = VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(dp(8), dp(12), dp(8), dp(10))
        background = GradientDrawable().apply {
            cornerRadius = dp(14).toFloat()
            setColor(Color.parseColor("#F8FAFC"))
            setStroke(dp(1), Color.parseColor("#E2E8F0"))
        }

        titleTv.textSize = 15.5f
        titleTv.setTypeface(titleTv.typeface, Typeface.BOLD)
        titleTv.setTextColor(Color.parseColor("#0F172A"))
        titleTv.gravity = Gravity.CENTER
        addView(titleTv)

        valueTv.textSize = 14f
        valueTv.setTypeface(valueTv.typeface, Typeface.BOLD)
        valueTv.gravity = Gravity.CENTER
        valueTv.setPadding(0, dp(2), 0, dp(6))
        addView(valueTv)

        addView(gauge)

        dotsRow.orientation = HORIZONTAL
        dotsRow.gravity = Gravity.CENTER
        dotsRow.setPadding(0, dp(8), 0, dp(2))
        for (i in 0..2) {
            val dot = View(context).apply {
                layoutParams = LayoutParams(dp(10), dp(10)).apply {
                    marginStart = dp(6)
                    marginEnd = dp(6)
                }
            }
            dots.add(dot)
            dotsRow.addView(dot)
        }
        addView(dotsRow)
        updateDots()
    }

    fun setItems(list: List<RingStat>) {
        items = list
        if (index !in items.indices) index = 0
        if (items.isNotEmpty()) applyStat(items[index])
        updateDots()
    }

    fun setIndex(i: Int) {
        if (items.isEmpty()) return
        index = i.coerceIn(0, items.lastIndex)
        applyStat(items[index])
        updateDots()
    }

    private fun applyStat(s: RingStat) {
        titleTv.text = s.title
        valueTv.text = s.summaryValue
        valueTv.setTextColor(s.arcColor)
        gauge.setStat(s)
    }

    private fun updateDots() {
        for (i in dots.indices) {
            val active = i == index
            dots[i].background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor(if (active) "#0F766E" else "#CBD5E1"))
            }
        }
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        gestureDetector.onTouchEvent(ev)
        when (ev.action) {
            MotionEvent.ACTION_DOWN -> {
                startX = ev.x
                startY = ev.y
                swiping = false
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = Math.abs(ev.x - startX)
                val dy = Math.abs(ev.y - startY)
                if (dx > dp(14) && dx > dy * 1.2f) {
                    swiping = true
                    parent?.requestDisallowInterceptTouchEvent(true)
                    return true
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        return super.onInterceptTouchEvent(ev)
    }

    override fun onTouchEvent(ev: MotionEvent): Boolean {
        gestureDetector.onTouchEvent(ev)
        when (ev.action) {
            MotionEvent.ACTION_DOWN -> {
                startX = ev.x
                startY = ev.y
                parent?.requestDisallowInterceptTouchEvent(true)
                return true
            }
            MotionEvent.ACTION_UP -> {
                val dx = ev.x - startX
                if (Math.abs(dx) > dp(28)) {
                    if (dx < 0) setIndex((index + 1) % 3) else setIndex((index + 2) % 3)
                }
                swiping = false
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
            MotionEvent.ACTION_CANCEL -> {
                swiping = false
                parent?.requestDisallowInterceptTouchEvent(false)
                return true
            }
        }
        return swiping || super.onTouchEvent(ev)
    }
}

// ================================================================
// الشاشة الرئيسية
// ================================================================
class MainActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    private lateinit var statusTv: TextView
    private lateinit var devicesBox: LinearLayout
    private lateinit var fromBtn: Button
    private lateinit var toBtn: Button
    private lateinit var modeBtn: Button
    private lateinit var carousel: StatsCarouselView
    private lateinit var listTv: TextView
    private lateinit var chartView: ChartView
    private lateinit var barBtn: Button
    private lateinit var lineBtn: Button

    private var lastDevices = "__init__"
    private val dateFmt = SimpleDateFormat("yyyy/MM/dd", Locale.US)
    private val shortDayFmt = SimpleDateFormat("d/M", Locale.US)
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
        btn.textSize = 13.5f
        btn.setPadding(dp(12), dp(10), dp(12), dp(10))
    }

    private fun viewModeLabel(mode: String): String = when (mode) {
        "weekly" -> "أسبوعي"
        "monthly" -> "شهري"
        "yearly" -> "سنوي"
        else -> "يومي"
    }

    private fun openModePicker() {
        val dialog = android.app.Dialog(this, android.R.style.Theme_DeviceDefault_Light_Dialog_NoActionBar)
        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(20))
            background = GradientDrawable().apply {
                cornerRadius = dp(24).toFloat()
                setColor(Color.WHITE)
            }
        }
        sheet.addView(tv(18f, true, "#0F172A").apply {
            text = "اختر نمط العرض"
            setPadding(0, 0, 0, dp(10))
        })

        val options = listOf(
            "daily" to "يومي (ساعة بساعة)",
            "weekly" to "أسبوعي (آخر 7 أيام)",
            "monthly" to "شهري (آخر 30 يوماً)",
            "yearly" to "سنوي (آخر 12 شهراً)"
        )
        val today = Store.todayStart()
        val current = Store.viewMode(this)

        for ((key, label) in options) {
            val isSelected = key == current
            sheet.addView(Button(this).apply {
                text = if (isSelected) "✓  $label" else label
                textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                setPadding(dp(16), dp(13), dp(16), dp(13))
                background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(Color.parseColor(if (isSelected) "#ECFDF5" else "#F8FAFC"))
                    setStroke(dp(1), Color.parseColor(if (isSelected) "#0F766E" else "#E2E8F0"))
                }
                setTextColor(Color.parseColor(if (isSelected) "#0F766E" else "#0F172A"))
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
                setOnClickListener {
                    Store.setViewMode(this@MainActivity, key)
                    val start = Calendar.getInstance().apply {
                        timeInMillis = today
                        when (key) {
                            "weekly" -> add(Calendar.DAY_OF_YEAR, -6)
                            "monthly" -> add(Calendar.DAY_OF_YEAR, -29)
                            "yearly" -> add(Calendar.MONTH, -11)
                        }
                    }.timeInMillis
                    Store.setRange(this@MainActivity, start, today)
                    refresh()
                    dialog.dismiss()
                }
            })
        }

        dialog.setContentView(sheet)
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setGravity(Gravity.BOTTOM)
        dialog.window?.setLayout(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        dialog.show()
    }

    private fun pickDate(isStart: Boolean) {
        val initialMs = if (isStart) Store.rangeStartDay(this) else Store.rangeEndDay(this)
        val cal = Calendar.getInstance().apply { timeInMillis = initialMs }
        DatePickerDialog(
            this,
            { _, year, month, dayOfMonth ->
                val picked = Calendar.getInstance().apply {
                    set(year, month, dayOfMonth, 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
                val startMs = Store.rangeStartDay(this)
                val endMs = Store.rangeEndDay(this)
                if (isStart) {
                    Store.setRange(this, picked, maxOf(picked, endMs))
                } else {
                    Store.setRange(this, minOf(startMs, picked), picked)
                }
                refresh()
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).show()
    }

    private fun usageColor(hoursRatioOfDay: Float): Int = when {
        hoursRatioOfDay >= 0.16f -> Color.parseColor("#DC2626") // أعلى من ~3.8 س/يوم (أحمر)
        hoursRatioOfDay >= 0.08f -> Color.parseColor("#2563EB") // قريب من الحد (~2 س/يوم - أزرق)
        else -> Color.parseColor("#16A34A")                      // آمن (أخضر)
    }

    private fun volumeColor(avgVol: Int): Int = when {
        avgVol >= 75 -> Color.parseColor("#DC2626") // خطر (أحمر)
        avgVol >= 60 -> Color.parseColor("#2563EB") // اقتراب من الخطر (أزرق)
        else -> Color.parseColor("#16A34A")         // آمن (أخضر)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.installDayStart(this)
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(Color.parseColor("#F8FAFC"))
            setPadding(dp(16), dp(28), dp(16), dp(28))
        }

        // العنوان + الحالة
        val headerCard = card("#FFFFFF")
        headerCard.addView(tv(24f, true).apply { text = "EarTime" })
        statusTv = tv(14.5f, colorHex = "#334155").also { headerCard.addView(it) }
        devicesBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(6), 0, 0)
        }
        headerCard.addView(devicesBox)
        root.addView(headerCard)

        // بطاقة اختيار النطاق (من ← إلى) + خانة العرض العصرية + المخطط
        val chartCard = card("#FFFFFF")
        val rangeBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(Color.parseColor("#F1F5F9"))
                setStroke(dp(1), Color.parseColor("#CBD5E1"))
            }
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }
        fromBtn = Button(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { pickDate(true) }
        }
        val sepTv = tv(15f, true, "#475569").apply {
            text = " ← "
            setPadding(dp(6), 0, dp(6), 0)
        }
        toBtn = Button(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { pickDate(false) }
        }
        rangeBox.addView(fromBtn)
        rangeBox.addView(sepTv)
        rangeBox.addView(toBtn)
        chartCard.addView(rangeBox)

        val toggleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10), 0, dp(6))
        }
        barBtn = Button(this).apply {
            text = "أعمدة"
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginEnd = dp(6)
            }
            setOnClickListener {
                Store.setChartType(this@MainActivity, "bar")
                refresh()
            }
        }
        lineBtn = Button(this).apply {
            text = "منحنى"
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                marginStart = dp(6)
            }
            setOnClickListener {
                Store.setChartType(this@MainActivity, "line")
                refresh()
            }
        }
        toggleRow.addView(barBtn)
        toggleRow.addView(lineBtn)
        chartCard.addView(toggleRow)

        modeBtn = Button(this).apply {
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(Color.parseColor("#ECFDF5"))
                setStroke(dp(1), Color.parseColor("#0F766E"))
            }
            setTextColor(Color.parseColor("#0F766E"))
            textSize = 14.5f
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(4); bottomMargin = dp(6) }
            setOnClickListener { openModePicker() }
        }
        chartCard.addView(modeBtn)

        chartView = ChartView(this)
        chartCard.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            addView(chartView)
        })
        root.addView(chartCard)

        // بطاقة الدوائر الثلاث (السحب في كامل المربع الكبير)
        val statsCard = card("#FFFFFF")
        carousel = StatsCarouselView(this).also { statsCard.addView(it) }
        listTv = tv(13.5f, colorHex = "#334155").also {
            it.setLineSpacing(dp(5).toFloat(), 1f)
            it.setPadding(0, dp(10), 0, 0)
            statsCard.addView(it)
        }
        root.addView(statsCard)

        // ملاحظة وزر التفعيل
        val footer = card("#F1F5F9", "#CBD5E1")
        footer.addView(tv(11.5f, colorHex = "#64748B").apply {
            text = "يُحسب وقت اتصال السماعة بالهاتف. الألوان: أخضر (آمن)، أزرق (اقتراب من الحد)، أحمر (تجاوز الحد الموصى به)."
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

    private fun fmtHoursShort(ms: Long): String {
        val h = ms / 3_600_000.0
        return if (h < 10.0) String.format(Locale.US, "%.1f س", h) else "${h.toInt()} س"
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

        val startDay = Store.rangeStartDay(this)
        val endDay = Store.rangeEndDay(this)
        fromBtn.text = "من: ${dateFmt.format(Date(startDay))}"
        toBtn.text = "إلى: ${dateFmt.format(Date(endDay))}"
        stylePillButton(fromBtn, false)
        stylePillButton(toBtn, false)

        val viewMode = Store.viewMode(this)
        modeBtn.text = "العرض: ${viewModeLabel(viewMode)}  ▾"

        val chartType = Store.chartType(this)
        stylePillButton(barBtn, chartType == "bar")
        stylePillButton(lineBtn, chartType == "line")

        val list = Store.sessions(this)
        val dayCount = (((endDay - startDay) / 86_400_000L).toInt() + 1).coerceAtLeast(1)

        val points = ArrayList<ChartPoint>()
        val lines = StringBuilder()
        var totalMs = 0L
        var volSum = 0L
        var volCnt = 0L

        if (viewMode == "daily" && dayCount == 1) {
            val v = Store.volume(this, startDay)
            volSum = v[0]; volCnt = v[1]
            for (h in 0..23) {
                val from = startDay + h * 3_600_000L
                val to = from + 3_600_000L
                val t = Store.total(list, from, to)
                totalMs += t
                val lbl = "$h"
                points.add(ChartPoint(lbl, t, fmt(t)))
                if (t > 0L) lines.append("$lbl:00 — ${fmt(t)}\n")
            }
        } else if (dayCount <= 90) {
            for (i in 0 until dayCount) {
                val from = startDay + i * 86_400_000L
                val to = from + 86_400_000L
                val t = Store.total(list, from, to)
                val v = Store.volume(this, from)
                totalMs += t
                volSum += v[0]; volCnt += v[1]
                val lbl = shortDayFmt.format(Date(from))
                points.add(ChartPoint(lbl, t, fmt(t)))
                val volTxt = if (v[1] > 0) " • صوت ${v[0] / v[1]}%" else ""
                lines.append("${dateFmt.format(Date(from))} — ${fmt(t)}$volTxt\n")
            }
        } else {
            val cur = Calendar.getInstance().apply {
                timeInMillis = startDay
                set(Calendar.DAY_OF_MONTH, 1)
            }
            val endCal = Calendar.getInstance().apply { timeInMillis = endDay }
            while (!cur.after(endCal)) {
                val mStart = cur.timeInMillis
                val next = (cur.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
                val from = maxOf(mStart, startDay)
                val to = minOf(next.timeInMillis, endDay + 86_400_000L)
                val t = Store.total(list, from, to)
                totalMs += t
                val lbl = monthFmt.format(Date(mStart))
                points.add(ChartPoint(lbl, t, fmt(t)))
                lines.append("$lbl ${cur.get(Calendar.YEAR)} — ${fmt(t)}\n")
                cur.add(Calendar.MONTH, 1)
            }
        }

        chartView.setData(points, chartType)

        // السقف التراكمي منذ يوم التحميل (24 س لليوم الأول، 48 س للثاني، وهكذا)
        val daysSinceInstall = (((Store.todayStart() - Store.installDayStart(this)) / 86_400_000L).toInt() + 1)
            .coerceAtLeast(1)
        val capHoursSinceInstall = daysSinceInstall * 24L
        val sinceInstallMs = Store.total(list, Store.installDayStart(this), now)

        val avgRatio = (totalMs.toFloat() / (dayCount * 86_400_000L)).coerceIn(0f, 1f)
        val totalFrac = (sinceInstallMs.toFloat() / (capHoursSinceInstall * 3_600_000L)).coerceIn(0f, 1f)
        val avgVol = if (volCnt > 0) (volSum / volCnt).toInt() else 0
        val volFrac = (avgVol / 100f).coerceIn(0f, 1f)

        val dayStat = RingStat(
            title = "اليوم (24 ساعة)",
            summaryValue = "${fmtHoursShort(totalMs)} / ${dayCount * 24} س",
            fraction = avgRatio,
            arcColor = usageColor(avgRatio)
        )
        val totalStat = RingStat(
            title = "الإجمالي منذ التحميل",
            summaryValue = "${fmtHoursShort(sinceInstallMs)} من $capHoursSinceInstall س",
            fraction = totalFrac,
            arcColor = usageColor(sinceInstallMs.toFloat() / (daysSinceInstall * 86_400_000L))
        )
        val volStat = RingStat(
            title = "متوسط الصوت",
            summaryValue = if (volCnt > 0) "$avgVol% / 100%" else "— / 100%",
            fraction = volFrac,
            arcColor = volumeColor(avgVol)
        )
        carousel.setItems(listOf(dayStat, totalStat, volStat))

        val body = lines.toString().trim().ifEmpty { "لا توجد جلسات مسجلة في هذا النطاق." }
        if (listTv.text.toString() != body) listTv.text = body
    }
}
