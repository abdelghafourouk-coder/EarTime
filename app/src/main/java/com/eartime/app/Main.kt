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

    fun installTime(c: Context): Long {
        val cur = p(c).getLong("install_ms", 0L)
        if (cur > 0L) return cur
        val now = System.currentTimeMillis()
        p(c).edit().putLong("install_ms", now).apply()
        return now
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

    fun rangeStartDay(c: Context): Long {
        val saved = p(c).getLong("range_start", 0L)
        if (saved > 0L) return saved
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun rangeEndDay(c: Context): Long {
        val saved = p(c).getLong("range_end", 0L)
        if (saved > 0L) return saved
        return Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    fun setRange(c: Context, startDay: Long, endDay: Long) {
        val a = minOf(startDay, endDay)
        val b = maxOf(startDay, endDay)
        p(c).edit().putLong("range_start", a).putLong("range_end", b).apply()
    }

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
        Store.installTime(this)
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
            val ratio = (points[i].valueMs / maxVal).
