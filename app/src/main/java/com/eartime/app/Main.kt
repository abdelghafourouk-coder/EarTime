package com.eartime.app

import android.Manifest
import android.app.Activity
import android.app.DatePickerDialog
import android.app.Dialog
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
import android.content.res.Configuration
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

// ================================================================
// نظام الثيم واللغة
// ================================================================
data class AppPalette(
    val bg: Int,
    val card: Int,
    val soft: Int,
    val border: Int,
    val text: Int,
    val muted: Int,
    val accent: Int,
    val accentSoft: Int,
    val bubbleBg: Int,
    val bubbleText: Int,
    val track: Int,
    val isDark: Boolean
)

object ThemeManager {
    fun resolve(context: Context, mode: String): AppPalette {
        val dark = when (mode) {
            "dark" -> true
            "light" -> false
            else -> (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
                Configuration.UI_MODE_NIGHT_YES
        }
        return if (dark) {
            AppPalette(
                bg = Color.parseColor("#0B1120"),
                card = Color.parseColor("#111827"),
                soft = Color.parseColor("#1E293B"),
                border = Color.parseColor("#334155"),
                text = Color.parseColor("#F8FAFC"),
                muted = Color.parseColor("#94A3B8"),
                accent = Color.parseColor("#14B8A6"),
                accentSoft = Color.parseColor("#134E4A"),
                bubbleBg = Color.parseColor("#F8FAFC"),
                bubbleText = Color.parseColor("#0F172A"),
                track = Color.parseColor("#334155"),
                isDark = true
            )
        } else {
            AppPalette(
                bg = Color.parseColor("#F8FAFC"),
                card = Color.parseColor("#FFFFFF"),
                soft = Color.parseColor("#F1F5F9"),
                border = Color.parseColor("#E2E8F0"),
                text = Color.parseColor("#0F172A"),
                muted = Color.parseColor("#475569"),
                accent = Color.parseColor("#0F766E"),
                accentSoft = Color.parseColor("#ECFDF5"),
                bubbleBg = Color.parseColor("#0F172A"),
                bubbleText = Color.parseColor("#FFFFFF"),
                track = Color.parseColor("#E2E8F0"),
                isDark = false
            )
        }
    }
}

object Strings {
    fun isEn(lang: String) = lang == "en"
    fun appTitle(lang: String) = "EarTime"
    fun btOff(lang: String) = if (isEn(lang)) "Bluetooth is off" else "البلوتوث مغلق"
    fun btIdle(lang: String) = if (isEn(lang)) "Bluetooth on, no connection" else "البلوتوث مفتوح بدون اتصال"
    fun btPermissionDenied(lang: String) = if (isEn(lang)) {
        "Bluetooth permission denied. Grant BLUETOOTH_CONNECT in app settings to track sessions."
    } else {
        "تم رفض إذن البلوتوث. فعّل إذن الأجهزة القريبة من إعدادات التطبيق لتسجيل الجلسات."
    }
    fun noDevices(lang: String) = if (isEn(lang)) "No connected devices" else "لا توجد أجهزة متصلة حالياً"
    fun activeSession(lang: String) = if (isEn(lang)) "Current session" else "مدة الجلسة الحالية"
    fun fromLabel(lang: String) = if (isEn(lang)) "From" else "من"
    fun toLabel(lang: String) = if (isEn(lang)) "To" else "إلى"
    fun bars(lang: String) = if (isEn(lang)) "Bars" else "أعمدة"
    fun line(lang: String) = if (isEn(lang)) "Line" else "منحنى"
    fun chartCaption(lang: String) = if (isEn(lang)) "Connected Time" else "وقت الاتصال"
    fun viewPrefix(lang: String) = if (isEn(lang)) "View" else "العرض"
    fun pickViewTitle(lang: String) = if (isEn(lang)) "Choose view mode" else "اختر نمط العرض"
    fun modeName(lang: String, mode: String) = when (mode) {
        "weekly" -> if (isEn(lang)) "Weekly (7d)" else "أسبوعي"
        "monthly" -> if (isEn(lang)) "Monthly (30d)" else "شهري"
        "yearly" -> if (isEn(lang)) "Yearly (12m)" else "سنوي"
        else -> if (isEn(lang)) "Daily (24h)" else "يومي"
    }
    fun ringRangeTitle(lang: String, viewMode: String, dayCount: Int, anchoredToToday: Boolean): String {
        val hours = dayCount * 24
        return if (isEn(lang)) {
            if (!anchoredToToday) {
                "Range (${hours}h)"
            } else when {
                viewMode == "daily" && dayCount == 1 -> "Today (24h)"
                viewMode == "weekly" || dayCount == 7 -> "Week (${hours}h)"
                viewMode == "monthly" || dayCount == 30 -> "Month (${hours}h)"
                viewMode == "yearly" || dayCount == 365 -> "Year (${hours}h)"
                else -> "Range (${hours}h)"
            }
        } else {
            if (!anchoredToToday) {
                "الفترة ($hours ساعة)"
            } else when {
                viewMode == "daily" && dayCount == 1 -> "اليوم (24 ساعة)"
                viewMode == "weekly" || dayCount == 7 -> "أسبوع ($hours ساعة)"
                viewMode == "monthly" || dayCount == 30 -> "شهر ($hours ساعة)"
                viewMode == "yearly" || dayCount == 365 -> "سنة ($hours ساعة)"
                else -> "الفترة ($hours ساعة)"
            }
        }
    }
    fun ringTotalTitle(lang: String) = if (isEn(lang)) "Total Since Install" else "الإجمالي منذ التحميل"
    fun ringVolTitle(lang: String) = if (isEn(lang)) "Average Volume" else "متوسط الصوت"
    fun pageRings(lang: String) = if (isEn(lang)) "Home" else "الرئيسية"
    fun pageAnalytics(lang: String) = if (isEn(lang)) "Audit" else "التحليل"
    fun pageSettings(lang: String) = if (isEn(lang)) "Settings" else "الإعدادات"
    fun comparisonsTitle(lang: String) = if (isEn(lang)) "Period Comparisons" else "مقارنات الفترات"
    fun extremesTitle(lang: String) = if (isEn(lang)) "Best & Worst Days" else "أفضل وأسوأ يوم"
    fun languageTitle(lang: String) = if (isEn(lang)) "Language" else "اللغة"
    fun themeTitle(lang: String) = if (isEn(lang)) "Theme" else "المظهر"
    fun themeAuto(lang: String) = if (isEn(lang)) "Auto" else "تلقائي"
    fun themeLight(lang: String) = if (isEn(lang)) "Light" else "فاتح"
    fun themeDark(lang: String) = if (isEn(lang)) "Dark" else "داكن"
    fun backupTitle(lang: String) = if (isEn(lang)) "Backup & Background" else "النسخ الاحتياطي والعمل بالخلفية"
    fun exportBackupBtn(lang: String) = if (isEn(lang)) "Export Backup Text" else "تصدير نسخة احتياطية (نص)"
    fun batteryOptBtn(lang: String) = if (isEn(lang)) "Allow Background Activity" else "السماح بالعمل في الخلفية"
    fun shareBackupChooser(lang: String) = if (isEn(lang)) "Save backup to" else "حفظ النسخة الاحتياطية في"
    fun noBackupData(lang: String) = if (isEn(lang)) "No saved sessions yet" else "لا توجد سجلات محفوظة بعد"
    fun enableTracking(lang: String) = if (isEn(lang)) "Enable / Refresh Tracking" else "تفعيل / تحديث التتبع"
    fun legendSafe(lang: String) = if (isEn(lang)) "Safe usage" else "إستعمال امن"
    fun legendWarn(lang: String) = if (isEn(lang)) "Warning: approaching limit (take a break)" else "إحذر إقتربت من الحد (خذ راحة)"
    fun legendDanger(lang: String) = if (isEn(lang)) "Exceeded max limit (stop immediately)" else "لقد تجاوزت الحد الاقصى (توقف فورا)"
}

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
        val dayStart = todayStart()
        p(c).edit().putLong("install_day_ms", dayStart).apply()
        return dayStart
    }

    fun activeTrackingStartDay(c: Context): Long =
        p(c).getLong("active_tracking_start_day", 0L)

    fun ensureActiveTrackingStartDay(c: Context, dayStart: Long = todayStart()) {
        val cur = activeTrackingStartDay(c)
        if (cur == 0L || dayStart < cur) {
            p(c).edit().putLong("active_tracking_start_day", dayStart).apply()
        }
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

    fun addActiveListeningMs(c: Context, deltaMs: Long) {
        if (deltaMs <= 0L) return
        val now = System.currentTimeMillis()
        ensureActiveTrackingStartDay(c, dayStartFor(now))
        val key = "active_ms_" + dayKey(now)
        val cur = p(c).getLong(key, 0L)
        p(c).edit().putLong(key, cur + deltaMs).apply()
    }

    fun activeListeningMs(c: Context, dayStartMs: Long): Long =
        p(c).getLong("active_ms_" + dayKey(dayStartMs), 0L)

    fun hasActiveListeningRecord(c: Context, dayStartMs: Long): Boolean =
        p(c).contains("active_ms_" + dayKey(dayStartMs))

    fun rawActiveListeningRangeMs(c: Context, startDay: Long, endDay: Long): Long {
        if (endDay < startDay) return 0L
        val days = (((endDay - startDay) / 86_400_000L).toInt() + 1).coerceAtLeast(1)
        var sum = 0L
        for (i in 0 until days) {
            sum += activeListeningMs(c, startDay + i * 86_400_000L)
        }
        return sum
    }

    /**
     * يحدد القيمة المعتمدة ليوم واحد:
     * - إن وُجد سجل استماع فعلي لهذا اليوم يُستعمل (مقيداً بوقت الاتصال).
     * - إن كان اليوم قبل بدء تتبع الاستماع الفعلي يُعوّض بوقت الاتصال.
     * - إن كان اليوم بعد بدء تتبع الاستماع الفعلي بلا سجل يُرجع 0 (وليس وقت الاتصال).
     */
    fun effectiveDayMs(
        c: Context,
        sessionsList: List<LongArray>,
        dayStart: Long,
        nowMs: Long
    ): Long {
        val connMs = total(sessionsList, dayStart, minOf(dayStart + 86_400_000L, nowMs))
        val trackingStart = activeTrackingStartDay(c)
        return when {
            hasActiveListeningRecord(c, dayStart) -> activeListeningMs(c, dayStart).coerceAtMost(connMs)
            trackingStart > 0L && dayStart < trackingStart -> connMs
            trackingStart == 0L -> connMs
            else -> 0L
        }
    }

    fun effectiveRangeMs(
        c: Context,
        sessionsList: List<LongArray>,
        startDay: Long,
        endDay: Long,
        nowMs: Long
    ): Long {
        if (endDay < startDay) return 0L
        val days = (((endDay - startDay) / 86_400_000L).toInt() + 1).coerceAtLeast(1)
        var sum = 0L
        for (i in 0 until days) {
            sum += effectiveDayMs(c, sessionsList, startDay + i * 86_400_000L, nowMs)
        }
        return sum
    }

    fun exportBackupText(c: Context): String {
        val prefs = p(c)
        val sb = StringBuilder()
        sb.appendLine("# EarTime Backup")
        sb.appendLine("install_day_ms=${installDayStart(c)}")
        sb.appendLine("active_tracking_start_day=${activeTrackingStartDay(c)}")
        sb.appendLine("lang=${lang(c)}")
        sb.appendLine("theme_mode=${themeMode(c)}")
        sb.appendLine("[sessions]")
        val f = sessionsFile(c)
        if (f.exists()) {
            f.forEachLine { line ->
                if (line.isNotBlank()) sb.appendLine(line.trim())
            }
        }
        sb.appendLine("[volumes]")
        for ((k, v) in prefs.all.toSortedMap()) {
            if (k.startsWith("vol_")) sb.appendLine("$k=$v")
        }
        sb.appendLine("[active_listening]")
        for ((k, v) in prefs.all.toSortedMap()) {
            if (k.startsWith("active_ms_")) sb.appendLine("$k=$v")
        }
        return sb.toString()
    }

    fun setStatus(c: Context, text: String, devices: String) =
        p(c).edit().putString("status_text", text).putString("devices", devices).apply()

    fun statusText(c: Context): String = p(c).getString("status_text", "") ?: ""
    fun devices(c: Context): String = p(c).getString("devices", "") ?: ""

    fun force(c: Context, address: String): Int = p(c).getInt("force_$address", -1)
    fun setForce(c: Context, address: String, v: Int) = p(c).edit().putInt("force_$address", v).apply()

    fun dayStartFor(ms: Long): Long = Calendar.getInstance().apply {
        timeInMillis = ms
        set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    fun todayStart(): Long = dayStartFor(System.currentTimeMillis())

    fun isRangeAnchoredToToday(c: Context): Boolean =
        p(c).getBoolean("range_anchored_to_today", true)

    fun computedStartForMode(today: Long, mode: String): Long = Calendar.getInstance().apply {
        timeInMillis = today
        when (mode) {
            "weekly" -> add(Calendar.DAY_OF_YEAR, -6)
            "monthly" -> add(Calendar.DAY_OF_YEAR, -29)
            "yearly" -> add(Calendar.MONTH, -11)
        }
    }.timeInMillis

    fun rangeStartDay(c: Context): Long {
        val today = todayStart()
        val raw = if (isRangeAnchoredToToday(c)) {
            computedStartForMode(today, viewMode(c))
        } else {
            val saved = p(c).getLong("range_start", 0L)
            if (saved > 0L) saved else today
        }
        return minOf(raw, today)
    }

    fun rangeEndDay(c: Context): Long {
        val today = todayStart()
        val raw = if (isRangeAnchoredToToday(c)) {
            today
        } else {
            val saved = p(c).getLong("range_end", 0L)
            if (saved > 0L) saved else today
        }
        return minOf(raw, today)
    }

    fun setRange(c: Context, startDay: Long, endDay: Long, anchoredToToday: Boolean = false) {
        val today = todayStart()
        val a = minOf(minOf(startDay, endDay), today)
        val b = minOf(maxOf(startDay, endDay), today)
        p(c).edit()
            .putLong("range_start", a)
            .putLong("range_end", b)
            .putBoolean("range_anchored_to_today", anchoredToToday)
            .apply()
    }

    fun viewMode(c: Context): String = p(c).getString("view_mode", "daily") ?: "daily"
    fun setViewMode(c: Context, mode: String) = p(c).edit().putString("view_mode", mode).apply()

    fun chartType(c: Context): String = p(c).getString("chart_type", "bar") ?: "bar"
    fun setChartType(c: Context, t: String) = p(c).edit().putString("chart_type", t).apply()

    fun lang(c: Context): String = p(c).getString("lang", "ar") ?: "ar"
    fun setLang(c: Context, l: String) = p(c).edit().putString("lang", l).apply()

    fun themeMode(c: Context): String = p(c).getString("theme_mode", "auto") ?: "auto"
    fun setThemeMode(c: Context, m: String) = p(c).edit().putString("theme_mode", m).apply()

    fun currentPage(c: Context): Int = p(c).getInt("current_page", 0).coerceIn(0, 2)
    fun setCurrentPage(c: Context, idx: Int) = p(c).edit().putInt("current_page", idx.coerceIn(0, 2)).apply()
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

fun catLabel(cat: String, lang: String = "ar"): String = when (cat) {
    "headphones" -> if (lang == "en") "Headphones" else "سماعة"
    "car" -> if (lang == "en") "Car" else "سيارة"
    "phone" -> if (lang == "en") "Phone" else "هاتف"
    "computer" -> if (lang == "en") "PC" else "كمبيوتر"
    "speaker" -> if (lang == "en") "Speaker" else "مكبر صوت"
    else -> if (lang == "en") "Other" else "جهاز آخر"
}

// ================================================================
// الخدمة الخلفية
// ================================================================
class TrackerService : Service() {
    private val connected = HashMap<String, BluetoothDevice>()
    private var btOn = true
    private val handler = Handler(Looper.getMainLooper())
    private var statusLine = "بانتظار البلوتوث"
    private var lastSampleMs = 0L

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
        try { d.name ?: "Device" } catch (_: SecurityException) { "Device" }

    override fun onCreate() {
        super.onCreate()
        Store.installDayStart(this)
        val open = Store.openStart(this)
        if (open > 0) Store.end(this, maxOf(open, Store.lastAlive(this)))

        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("eartime", "EarTime Tracker", NotificationManager.IMPORTANCE_LOW)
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
        val now = System.currentTimeMillis()
        val delta = if (lastSampleMs > 0L) (now - lastSampleMs).coerceAtMost(60_000L) else 30_000L
        lastSampleMs = now
        if (!btOn || headphones().isEmpty()) return
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (am.isMusicActive) {
                Store.addActiveListeningMs(this, delta)
                val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                if (max > 0) {
                    val pct = am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / max
                    Store.addVolume(this, pct)
                }
            }
        } catch (_: Exception) {}
    }

    private fun update() {
        val lang = Store.lang(this)
        val heads = headphones()
        val others = connected.values.filter { categoryOf(this, it) != "headphones" }

        if (btOn && heads.isNotEmpty()) Store.start(this, nameOf(heads[0])) else Store.end(this)

        val sb = StringBuilder()
        if (!btOn) {
            sb.append(Strings.btOff(lang))
        } else if (connected.isEmpty()) {
            sb.append(Strings.btIdle(lang))
        } else {
            if (heads.isNotEmpty()) {
                val prefix = if (lang == "en") "Connected: " else "سماعات متصلة: "
                sb.append(prefix).append(heads.joinToString(", ") { nameOf(it) })
            } else {
                sb.append(if (lang == "en") "Connected to non-headphones" else "متصل بأجهزة ليست سماعات")
            }
            if (others.isNotEmpty()) {
                val p2 = if (lang == "en") "\nOther: " else "\nأجهزة أخرى: "
                sb.append(p2).append(others.joinToString(", ") {
                    nameOf(it) + " (" + catLabel(categoryOf(this, it), lang) + ")"
                })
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
    private var palette: AppPalette = ThemeManager.resolve(context, "auto")

    private val d = resources.displayMetrics.density
    private fun dp(v: Float) = v * d

    private val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { strokeWidth = dp(1f) }
    private val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val barSelectedPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(2.8f)
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val dotPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = dp(10.5f)
        textAlign = Paint.Align.CENTER
    }
    private val infoBgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val infoTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = dp(11.5f)
        textAlign = Paint.Align.CENTER
    }

    private var slotWidthPx: Float = dp(56f)
    private var chartLeftPx: Float = dp(16f)

    fun applyPalette(p: AppPalette) {
        palette = p
        gridPaint.color = p.border
        barPaint.color = p.accent
        barSelectedPaint.color = if (p.isDark) Color.parseColor("#2DD4BF") else Color.parseColor("#115E59")
        linePaint.color = p.accent
        fillPaint.color = if (p.isDark) Color.parseColor("#3314B8A6") else Color.parseColor("#260F766E")
        dotPaint.color = p.accent
        labelPaint.color = p.muted
        infoBgPaint.color = p.bubbleBg
        infoTextPaint.color = p.bubbleText
        invalidate()
    }

    fun setData(pts: List<ChartPoint>, chartMode: String) {
        points = pts
        mode = chartMode
        if (pts.isEmpty()) {
            selectedIndex = -1
        } else if (selectedIndex !in pts.indices) {
            selectedIndex = pts.size - 1
        }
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
        if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_MOVE || event.action == MotionEvent.ACTION_UP) {
            if (points.isNotEmpty()) {
                val idx = ((event.x - chartLeftPx) / slotWidthPx).toInt()
                if (idx in points.indices) {
                    if (selectedIndex != idx) {
                        selectedIndex = idx
                        invalidate()
                    }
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

            canvas.drawText(points[i].label, cx, height - dp(12f), labelPaint)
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
            val targetX = coords[selectedIndex].first
            val text = pt.detail
            val boxW = maxOf(infoTextPaint.measureText(text) + dp(24f), dp(64f))
            val minCx = boxW / 2f + dp(6f)
            val maxCx = (width - boxW / 2f - dp(6f)).coerceAtLeast(minCx)
            val cx = targetX.coerceIn(minCx, maxCx)
            val boxRect = RectF(cx - boxW / 2f, dp(4f), cx + boxW / 2f, dp(27f))
            canvas.drawRoundRect(boxRect, dp(10f), dp(10f), infoBgPaint)
            val fm = infoTextPaint.fontMetrics
            val textY = boxRect.centerY() - (fm.ascent + fm.descent) / 2f
            canvas.drawText(text, cx, textY, infoTextPaint)
        }
    }
}

// ================================================================
// دائرة نظيفة بدون كتابة داخلها + دائرة صغيرة لدليل الألوان
// ================================================================
data class RingStat(
    val title: String,
    val summaryValue: String,
    val fraction: Float,
    val arcColor: Int
)

class RingGaugeView(context: Context) : View(context) {
    private var stat: RingStat = RingStat("", "", 0f, Color.parseColor("#16A34A"))
    private var trackColor: Int = Color.parseColor("#E2E8F0")
    private val d = resources.displayMetrics.density
    private fun dp(v: Float) = v * d

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.BUTT
    }
    private val arcPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }

    fun setTrackColor(c: Int) {
        trackColor = c
        trackPaint.color = c
        invalidate()
    }

    fun setStat(s: RingStat) {
        stat = s
        arcPaint.color = s.arcColor
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        setMeasuredDimension(w, dp(180f).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val stroke = dp(16f)
        trackPaint.color = trackColor
        trackPaint.strokeWidth = stroke
        arcPaint.strokeWidth = stroke

        val radius = dp(66f)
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

class MiniRingBadgeView(context: Context, private val ringColor: Int) : View(context) {
    private val d = resources.displayMetrics.density
    private fun dp(v: Float) = v * d
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = dp(3.5f)
        color = ringColor
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val size = dp(20f).toInt()
        setMeasuredDimension(size, size)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val pad = dp(3f)
        canvas.drawOval(RectF(pad, pad, width - pad, height - pad), paint)
    }
}

// ================================================================
// بيانات التحليل الصارم والمقارنات
// ================================================================
data class ComparisonRow(val label: String, val value: String, val color: Int)

data class AnalyticsSummary(
    val safetyScore: Int,
    val verdictCode: String,
    val verdictColor: Int,
    val connectedText: String,
    val activeListeningText: String,
    val activeRatioText: String,
    val doseRatioText: String,
    val volDeltaText: String,
    val avgDailyText: String,
    val burnRateText: String,
    val peakLabel: String,
    val overDaysText: String,
    val comparisons: List<ComparisonRow>,
    val showExtremes: Boolean,
    val bestDayText: String,
    val worstDayText: String,
    val harshReport: String
)

// ================================================================
// الشاشة الرئيسية: 3 صفحات كاملة مستقلة + سحب حيّ متوافق مع RTL/LTR
// ================================================================
class MainActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())

    private lateinit var shell: LinearLayout
    private lateinit var pagerViewport: FrameLayout
    private lateinit var page1Scroll: ScrollView
    private lateinit var page2Scroll: ScrollView
    private lateinit var page3Scroll: ScrollView
    private lateinit var pages: List<ScrollView>

    // عناصر الصفحة 1
    private lateinit var chartCard: LinearLayout
    private lateinit var ringsCard: LinearLayout
    private lateinit var chartScrollView: HorizontalScrollView
    private lateinit var statusTv: TextView
    private lateinit var devicesBox: LinearLayout
    private lateinit var fromBtn: Button
    private lateinit var toBtn: Button
    private lateinit var barBtn: Button
    private lateinit var lineBtn: Button
    private lateinit var modeBtn: Button
    private lateinit var chartView: ChartView
    private lateinit var ringTitleTv: TextView
    private lateinit var ringValueTv: TextView
    private lateinit var ringGauge: RingGaugeView
    private val ringBtns = ArrayList<Button>(3)

    // عناصر الصفحة 2 (التحليل)
    private lateinit var scoreTv: TextView
    private lateinit var verdictBadgeTv: TextView
    private lateinit var auditMetricsBox: LinearLayout
    private lateinit var comparisonsBox: LinearLayout
    private lateinit var extremesHeaderTv: TextView
    private lateinit var extremesBox: LinearLayout
    private lateinit var harshReportTv: TextView

    // عناصر الصفحة 3 (الإعدادات: لغة + مظهر + نسخ احتياطي + بطارية)
    private lateinit var langArBtn: Button
    private lateinit var langEnBtn: Button
    private lateinit var themeAutoBtn: Button
    private lateinit var themeLightBtn: Button
    private lateinit var themeDarkBtn: Button
    private lateinit var exportBackupBtn: Button
    private lateinit var batteryOptBtn: Button

    // شريط النقاط الثلاث السفلي (مفهرس حسب الصفحة 0، 1، 2)
    private val dotViews = arrayOfNulls<View>(3)
    private val dotLabels = arrayOfNulls<TextView>(3)

    private var currentPage = 0
    private var isAnimatingPage = false
    private var ringIndex = 0
    private var ringItems: List<RingStat> = emptyList()
    private var lastDevices = "__init__"
    private var lastChartRangeKey = ""
    private var permissionDenied = false

    private val dateFmt = SimpleDateFormat("yyyy/MM/dd", Locale.US)
    private val shortDayFmt = SimpleDateFormat("d/M", Locale.US)
    private val monthFmt = SimpleDateFormat("MMM", Locale.US)

    private val touchSlop by lazy { ViewConfiguration.get(this).scaledTouchSlop }
    private var swipeStartX = 0f
    private var swipeStartY = 0f
    private var downTimeMs = 0L
    private var isDraggingPage = false
    private var dragTargetPage = -1
    private var blockPageSwipe = false
    private var ringSwipeActive = false
    private var ringSwipeTriggered = false
    private val tempRect = Rect()

    private val tick = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 2000)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun card(p: AppPalette, bg: Int = p.card, border: Int = p.border): LinearLayout =
        LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                cornerRadius = dp(16).toFloat()
                setColor(bg)
                setStroke(dp(1), border)
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }

    private fun tv(size: Float, bold: Boolean = false, color: Int = Color.BLACK): TextView =
        TextView(this).apply {
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            setPadding(0, dp(3), 0, dp(3))
        }

    private fun stylePillButton(btn: Button, active: Boolean, p: AppPalette) {
        btn.background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(if (active) p.accent else p.soft)
            setStroke(dp(1), if (active) p.accent else p.border)
        }
        btn.setTextColor(if (active) Color.WHITE else p.text)
        btn.textSize = 13f
        btn.setPadding(dp(10), dp(10), dp(10), dp(10))
    }

    private fun isInsideView(view: View?, rawX: Float, rawY: Float): Boolean {
        if (view == null || view.visibility != View.VISIBLE) return false
        return if (view.getGlobalVisibleRect(tempRect)) {
            tempRect.contains(rawX.toInt(), rawY.toInt())
        } else false
    }

    private fun selectRing(idx: Int) {
        if (ringItems.isEmpty()) return
        ringIndex = ((idx % ringItems.size) + ringItems.size) % ringItems.size
        applyRing(ringItems[ringIndex])
        styleRingButtons(ThemeManager.resolve(this, Store.themeMode(this)))
    }

    private fun clearPressedRecursive(view: View) {
        view.isPressed = false
        if (view is ViewGroup) {
            for (i in 0 until view.childCount) {
                clearPressedRecursive(view.getChildAt(i))
            }
        }
    }

    private fun cancelInnerTouchState() {
        if (::pagerViewport.isInitialized) {
            val cancelEv = MotionEvent.obtain(
                downTimeMs,
                SystemClock.uptimeMillis(),
                MotionEvent.ACTION_CANCEL,
                swipeStartX,
                swipeStartY,
                0
            )
            pagerViewport.dispatchTouchEvent(cancelEv)
            cancelEv.recycle()
            clearPressedRecursive(pagerViewport)
        }
    }

    private fun targetPageForDelta(dx: Float): Int {
        val step = if (dx < 0f) 1 else -1
        return (currentPage + step + 3) % 3
    }

    private fun resetDragPages() {
        pages.forEachIndexed { idx, pg ->
            pg.animate().cancel()
            pg.visibility = if (idx == currentPage) View.VISIBLE else View.GONE
            pg.translationX = 0f
            pg.alpha = if (idx == currentPage) 1f else 0f
        }
        isDraggingPage = false
        dragTargetPage = -1
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        val lang = Store.lang(this)
        val widthPx = pagerViewport.width.takeIf { it > 0 }?.toFloat()
            ?: resources.displayMetrics.widthPixels.toFloat()

        when (ev.action) {
            MotionEvent.ACTION_DOWN -> {
                swipeStartX = ev.x
                swipeStartY = ev.y
                downTimeMs = ev.downTime
                isDraggingPage = false
                dragTargetPage = -1
                ringSwipeTriggered = false
                val inChart = currentPage == 0 && isInsideView(if (::chartCard.isInitialized) chartCard else null, ev.rawX, ev.rawY)
                val inRings = currentPage == 0 && isInsideView(if (::ringsCard.isInitialized) ringsCard else null, ev.rawX, ev.rawY)
                blockPageSwipe = inChart || inRings
                ringSwipeActive = inRings
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = ev.x - swipeStartX
                val dy = ev.y - swipeStartY

                if (ringSwipeActive && !ringSwipeTriggered && ringItems.isNotEmpty()) {
                    if (Math.abs(dx) > dp(42) && Math.abs(dx) > Math.abs(dy) * 1.3f) {
                        ringSwipeTriggered = true
                        cancelInnerTouchState()
                        selectRing(if (dx < 0) ringIndex + 1 else ringIndex - 1)
                    }
                }

                if (!blockPageSwipe && !isAnimatingPage && !isDraggingPage &&
                    Math.abs(dx) > touchSlop * 1.4f && Math.abs(dx) > Math.abs(dy) * 1.6f
                ) {
                    isDraggingPage = true
                    dragTargetPage = targetPageForDelta(dx)
                    cancelInnerTouchState()
                    val incoming = pages[dragTargetPage]
                    incoming.visibility = View.VISIBLE
                    incoming.alpha = 1f
                    incoming.bringToFront()
                }

                if (isDraggingPage && dragTargetPage in pages.indices) {
                    val current = pages[currentPage]
                    val incoming = pages[dragTargetPage]
                    val clampedDx = dx.coerceIn(-widthPx, widthPx)
                    current.translationX = clampedDx
                    val incomingOffset = if (clampedDx < 0f) clampedDx + widthPx else clampedDx - widthPx
                    incoming.translationX = incomingOffset
                    return true
                }
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                if (isDraggingPage && dragTargetPage in pages.indices) {
                    val dx = ev.x - swipeStartX
                    val commit = Math.abs(dx) > widthPx * 0.24f
                    val current = pages[currentPage]
                    val incoming = pages[dragTargetPage]
                    val nextPage = dragTargetPage

                    isAnimatingPage = true
                    val interp = DecelerateInterpolator(2.2f)
                    val dur = 190L

                    if (commit) {
                        val exitX = if (dx < 0f) -widthPx else widthPx
                        current.animate()
                            .translationX(exitX)
                            .setDuration(dur)
                            .setInterpolator(interp)
                            .withEndAction {
                                current.visibility = View.GONE
                                current.translationX = 0f
                            }
                            .start()
                        incoming.animate()
                            .translationX(0f)
                            .setDuration(dur)
                            .setInterpolator(interp)
                            .withEndAction {
                                currentPage = nextPage
                                Store.setCurrentPage(this, currentPage)
                                isDraggingPage = false
                                dragTargetPage = -1
                                isAnimatingPage = false
                                clearPressedRecursive(pagerViewport)
                                updateBottomDots(ThemeManager.resolve(this, Store.themeMode(this)), lang)
                            }
                            .start()
                    } else {
                        val cancelIncomingX = if (dx < 0f) widthPx else -widthPx
                        current.animate()
                            .translationX(0f)
                            .setDuration(dur)
                            .setInterpolator(interp)
                            .start()
                        incoming.animate()
                            .translationX(cancelIncomingX)
                            .setDuration(dur)
                            .setInterpolator(interp)
                            .withEndAction {
                                incoming.visibility = View.GONE
                                incoming.translationX = 0f
                                isDraggingPage = false
                                dragTargetPage = -1
                                isAnimatingPage = false
                                clearPressedRecursive(pagerViewport)
                            }
                            .start()
                    }
                    blockPageSwipe = false
                    ringSwipeActive = false
                    ringSwipeTriggered = false
                    return true
                }

                blockPageSwipe = false
                ringSwipeActive = false
                ringSwipeTriggered = false
            }
        }
        return super.dispatchTouchEvent(ev)
    }

    private fun goToPage(idx: Int, animated: Boolean = true) {
        val target = idx.coerceIn(0, 2)
        val lang = Store.lang(this)
        val palette = ThemeManager.resolve(this, Store.themeMode(this))

        if (target == currentPage && !animated) {
            resetDragPages()
            updateBottomDots(palette, lang)
            return
        }

        if (target == currentPage || isAnimatingPage) {
            updateBottomDots(palette, lang)
            return
        }

        val prev = currentPage
        currentPage = target
        Store.setCurrentPage(this, currentPage)
        updateBottomDots(palette, lang)

        val oldPage = pages[prev]
        val newPage = pages[target]
        val widthPx = pagerViewport.width.takeIf { it > 0 }?.toFloat()
            ?: resources.displayMetrics.widthPixels.toFloat()

        val movingForward = target > prev
        val enterX = if (movingForward) widthPx else -widthPx
        val exitX = -enterX

        isAnimatingPage = true
        oldPage.animate().cancel()
        newPage.animate().cancel()
        clearPressedRecursive(pagerViewport)

        newPage.visibility = View.VISIBLE
        newPage.translationX = enterX
        newPage.alpha = 1f
        newPage.bringToFront()

        val interp = DecelerateInterpolator(2.2f)
        val dur = 210L

        oldPage.animate()
            .translationX(exitX)
            .setDuration(dur)
            .setInterpolator(interp)
            .withEndAction {
                oldPage.visibility = View.GONE
                oldPage.translationX = 0f
            }
            .start()

        newPage.animate()
            .translationX(0f)
            .setDuration(dur)
            .setInterpolator(interp)
            .withEndAction {
                isAnimatingPage = false
            }
            .start()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.installDayStart(this)
        currentPage = Store.currentPage(this)
        buildAppShell()
        ensurePermissionsAndStart()
    }

    private fun buildAppShell() {
        val lang = Store.lang(this)
        val themeMode = Store.themeMode(this)
        val p = ThemeManager.resolve(this, themeMode)

        window.decorView.layoutDirection =
            if (lang == "en") View.LAYOUT_DIRECTION_LTR else View.LAYOUT_DIRECTION_RTL

        shell = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(p.bg)
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        }

        pagerViewport = FrameLayout(this).apply {
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        }

        page1Scroll = buildPage1(lang, p)
        page2Scroll = buildPage2(lang, p)
        page3Scroll = buildPage3(lang, p)
        pages = listOf(page1Scroll, page2Scroll, page3Scroll)

        pages.forEachIndexed { idx, pg ->
            pg.layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            )
            pg.visibility = if (idx == currentPage) View.VISIBLE else View.GONE
            pg.translationX = 0f
            pg.alpha = if (idx == currentPage) 1f else 0f
            pagerViewport.addView(pg)
        }

        shell.addView(pagerViewport)
        shell.addView(buildBottomDotsBar(lang, p))

        setContentView(shell)
        isAnimatingPage = false
        isDraggingPage = false
        lastChartRangeKey = ""
        updateBottomDots(p, lang)
        refresh()
    }

    private fun buildPage1(lang: String, p: AppPalette): ScrollView {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(22), dp(16), dp(16))
        }

        val headerCard = card(p)
        headerCard.addView(tv(24f, true, p.text).apply { text = Strings.appTitle(lang) })
        statusTv = tv(14f, color = p.muted).also { headerCard.addView(it) }
        devicesBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(6), 0, 0)
        }
        headerCard.addView(devicesBox)
        root.addView(headerCard)

        chartCard = card(p)
        val rangeBox = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(p.soft)
                setStroke(dp(1), p.border)
            }
            setPadding(dp(8), dp(6), dp(8), dp(6))
        }
        fromBtn = Button(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { pickDate(true) }
        }
        val sepTv = tv(15f, true, p.muted).apply {
            text = if (lang == "en") " → " else " ← "
            setPadding(dp(6), 0, dp(6), 0)
        }
        toBtn = Button(this).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            setOnClickListener { pickDate(false) }
        }
        rangeBox.addView(fromBtn); rangeBox.addView(sepTv); rangeBox.addView(toBtn)
        chartCard.addView(rangeBox)

        val toggleRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, dp(10), 0, dp(6))
        }
        barBtn = Button(this).apply {
            text = Strings.bars(lang)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
            setOnClickListener { Store.setChartType(this@MainActivity, "bar"); refresh() }
        }
        lineBtn = Button(this).apply {
            text = Strings.line(lang)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6) }
            setOnClickListener { Store.setChartType(this@MainActivity, "line"); refresh() }
        }
        toggleRow.addView(barBtn); toggleRow.addView(lineBtn)
        chartCard.addView(toggleRow)

        modeBtn = Button(this).apply {
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            setPadding(dp(16), dp(12), dp(16), dp(12))
            background = GradientDrawable().apply {
                cornerRadius = dp(14).toFloat()
                setColor(p.accentSoft)
                setStroke(dp(1), p.accent)
            }
            setTextColor(p.accent)
            textSize = 14.5f
            setTypeface(typeface, Typeface.BOLD)
            layoutParams = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
                .apply { topMargin = dp(4); bottomMargin = dp(6) }
            setOnClickListener { openModePicker() }
        }
        chartCard.addView(modeBtn)

        chartCard.addView(tv(13f, true, p.muted).apply {
            text = Strings.chartCaption(lang)
            setPadding(dp(4), dp(6), dp(4), dp(2))
        })

        chartView = ChartView(this).apply { applyPalette(p) }
        chartScrollView = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            addView(chartView)
        }
        chartCard.addView(chartScrollView)
        root.addView(chartCard)

        ringsCard = card(p)
        ringTitleTv = tv(17f, true, p.text).apply {
            gravity = Gravity.CENTER
            textAlignment = View.TEXT_ALIGNMENT_CENTER
        }
        ringValueTv = tv(15f, true, p.accent).apply {
            gravity = Gravity.CENTER
            textAlignment = View.TEXT_ALIGNMENT_CENTER
        }
        ringGauge = RingGaugeView(this).apply { setTrackColor(p.track) }

        ringsCard.addView(ringTitleTv)
        ringsCard.addView(ringValueTv)
        ringsCard.addView(ringGauge)

        val ringRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, dp(6), 0, 0)
        }
        ringBtns.clear()
        val ringNames = if (lang == "en") listOf("Range", "Total", "Volume") else listOf("الفترة", "الإجمالي", "الصوت")
        for (i in 0..2) {
            val b = Button(this).apply {
                text = ringNames[i]
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply {
                    marginStart = dp(3); marginEnd = dp(3)
                }
                setOnClickListener { selectRing(i) }
            }
            ringBtns.add(b)
            ringRow.addView(b)
        }
        ringsCard.addView(ringRow)
        root.addView(ringsCard)

        val footer = card(p, bg = p.soft, border = p.border)
        val legendItems = listOf(
            Color.parseColor("#16A34A") to Strings.legendSafe(lang),
            Color.parseColor("#2563EB") to Strings.legendWarn(lang),
            Color.parseColor("#DC2626") to Strings.legendDanger(lang)
        )
        val legendBox = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(2), 0, dp(10))
        }
        for ((col, label) in legendItems) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(4), 0, dp(4))
            }
            row.addView(MiniRingBadgeView(this, col).apply {
                layoutParams = LinearLayout.LayoutParams(dp(20), dp(20)).apply {
                    marginEnd = dp(10)
                }
            })
            row.addView(tv(12.5f, false, p.text).apply {
                text = label
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            legendBox.addView(row)
        }
        footer.addView(legendBox)

        footer.addView(Button(this).apply {
            text = Strings.enableTracking(lang)
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(p.accent)
            }
            setTextColor(Color.WHITE)
            setOnClickListener { ensurePermissionsAndStart("RECHECK") }
        })
        root.addView(footer)

        return ScrollView(this).apply { addView(root) }
    }

    private fun buildPage2(lang: String, p: AppPalette): ScrollView {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(20))
        }
        val mainCard = card(p)
        mainCard.addView(tv(22f, true, p.text).apply {
            text = Strings.pageAnalytics(lang)
            setPadding(0, 0, 0, dp(10))
        })

        val headRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 0, 0, dp(14))
        }
        scoreTv = tv(28f, true, p.text).apply {
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        verdictBadgeTv = TextView(this).apply {
            textSize = 12.5f
            setTypeface(typeface, Typeface.BOLD)
            setPadding(dp(14), dp(6), dp(14), dp(6))
        }
        headRow.addView(scoreTv)
        headRow.addView(verdictBadgeTv)
        mainCard.addView(headRow)

        auditMetricsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        mainCard.addView(auditMetricsBox)

        mainCard.addView(tv(15f, true, p.text).apply {
            text = Strings.comparisonsTitle(lang)
            setPadding(0, dp(8), 0, dp(8))
        })
        comparisonsBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        mainCard.addView(comparisonsBox)

        extremesHeaderTv = tv(15f, true, p.text).apply {
            text = Strings.extremesTitle(lang)
            setPadding(0, dp(8), 0, dp(8))
        }
        mainCard.addView(extremesHeaderTv)
        extremesBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        mainCard.addView(extremesBox)

        harshReportTv = tv(13.5f, false, p.text).apply {
            setPadding(dp(14), dp(12), dp(14), dp(12))
            setLineSpacing(dp(5).toFloat(), 1f)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(10) }
        }
        mainCard.addView(harshReportTv)
        root.addView(mainCard)
        return ScrollView(this).apply { addView(root) }
    }

    private fun buildPage3(lang: String, p: AppPalette): ScrollView {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(24), dp(16), dp(20))
        }
        val mainCard = card(p)
        mainCard.addView(tv(22f, true, p.text).apply {
            text = Strings.pageSettings(lang)
            setPadding(0, 0, 0, dp(16))
        })

        mainCard.addView(tv(15f, true, p.text).apply {
            text = Strings.languageTitle(lang)
            setPadding(0, 0, 0, dp(8))
        })
        val langRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(20))
        }
        langArBtn = Button(this).apply {
            text = "العربية"
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(6) }
            setOnClickListener { switchLanguage("ar") }
        }
        langEnBtn = Button(this).apply {
            text = "English"
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(6) }
            setOnClickListener { switchLanguage("en") }
        }
        langRow.addView(langArBtn); langRow.addView(langEnBtn)
        mainCard.addView(langRow)

        mainCard.addView(tv(15f, true, p.text).apply {
            text = Strings.themeTitle(lang)
            setPadding(0, 0, 0, dp(8))
        })
        val themeRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 0, 0, dp(20))
        }
        themeAutoBtn = Button(this).apply {
            text = Strings.themeAuto(lang)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = dp(4) }
            setOnClickListener { applyTheme("auto") }
        }
        themeLightBtn = Button(this).apply {
            text = Strings.themeLight(lang)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(4); marginEnd = dp(4) }
            setOnClickListener { applyTheme("light") }
        }
        themeDarkBtn = Button(this).apply {
            text = Strings.themeDark(lang)
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginStart = dp(4) }
            setOnClickListener { applyTheme("dark") }
        }
        themeRow.addView(themeAutoBtn); themeRow.addView(themeLightBtn); themeRow.addView(themeDarkBtn)
        mainCard.addView(themeRow)

        mainCard.addView(tv(15f, true, p.text).apply {
            text = Strings.backupTitle(lang)
            setPadding(0, 0, 0, dp(8))
        })
        exportBackupBtn = Button(this).apply {
            text = Strings.exportBackupBtn(lang)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
            setOnClickListener { exportBackup() }
        }
        batteryOptBtn = Button(this).apply {
            text = Strings.batteryOptBtn(lang)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
            setOnClickListener { openBatteryOptimizationSettings() }
        }
        mainCard.addView(exportBackupBtn)
        mainCard.addView(batteryOptBtn)

        root.addView(mainCard)
        return ScrollView(this).apply { addView(root) }
    }

    private fun switchLanguage(newLang: String) {
        Store.setLang(this, newLang)
        val currentDevs = Store.devices(this)
        val fallbackStatus = if (permissionDenied) {
            Strings.btPermissionDenied(newLang)
        } else if (currentDevs.isBlank()) {
            Strings.btIdle(newLang)
        } else {
            val prefix = if (newLang == "en") "Connected: " else "سماعات متصلة: "
            val names = currentDevs.split("\n").mapNotNull { it.split("|").getOrNull(1) }
            if (names.isEmpty()) Strings.btIdle(newLang) else prefix + names.joinToString(", ")
        }
        Store.setStatus(this, fallbackStatus, currentDevs)
        lastDevices = "__init__"
        buildAppShell()
        startTracking("RECHECK")
    }

    private fun exportBackup() {
        val lang = Store.lang(this)
        val text = Store.exportBackupText(this)
        if (Store.sessions(this).isEmpty()) {
            Toast.makeText(this, Strings.noBackupData(lang), Toast.LENGTH_SHORT).show()
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "EarTime Backup")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        try {
            startActivity(Intent.createChooser(intent, Strings.shareBackupChooser(lang)))
        } catch (_: Exception) {}
    }

    private fun openBatteryOptimizationSettings() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                    data = Uri.parse("package:$packageName")
                }
                startActivity(intent)
                return
            }
        } catch (_: Exception) {}
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.parse("package:$packageName")
            })
        } catch (_: Exception) {}
    }

    private fun applyTheme(mode: String) {
        Store.setThemeMode(this, mode)
        lastDevices = "__init__"
        buildAppShell()
    }

    private fun buildBottomDotsBar(lang: String, p: AppPalette): LinearLayout {
        dotViews.fill(null)
        dotLabels.fill(null)
        val titles = listOf(Strings.pageRings(lang), Strings.pageAnalytics(lang), Strings.pageSettings(lang))
        val order = listOf(0, 1, 2)

        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            setBackgroundColor(p.card)
            setPadding(dp(8), dp(10), dp(8), dp(14))
            for (pageIdx in order) {
                val item = LinearLayout(this@MainActivity).apply {
                    orientation = LinearLayout.VERTICAL
                    gravity = Gravity.CENTER
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                    setOnClickListener { goToPage(pageIdx, animated = true) }
                }
                val dot = View(this@MainActivity).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(10), dp(10)).apply { bottomMargin = dp(4) }
                }
                val lbl = TextView(this@MainActivity).apply {
                    text = titles[pageIdx]
                    textSize = 11.5f
                    gravity = Gravity.CENTER
                    textAlignment = View.TEXT_ALIGNMENT_CENTER
                    maxLines = 1
                }
                item.addView(dot)
                item.addView(lbl)
                dotViews[pageIdx] = dot
                dotLabels[pageIdx] = lbl
                addView(item)
            }
        }
    }

    private fun updateBottomDots(p: AppPalette, lang: String) {
        val titles = listOf(Strings.pageRings(lang), Strings.pageAnalytics(lang), Strings.pageSettings(lang))
        for (i in 0..2) {
            val active = i == currentPage
            dotViews[i]?.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(if (active) p.accent else p.border)
            }
            dotLabels[i]?.apply {
                text = titles[i]
                setTextColor(if (active) p.accent else p.muted)
                setTypeface(typeface, if (active) Typeface.BOLD else Typeface.NORMAL)
            }
        }
    }

    private fun applyRing(s: RingStat) {
        ringTitleTv.text = s.title
        ringValueTv.text = s.summaryValue
        ringValueTv.setTextColor(s.arcColor)
        ringGauge.setStat(s)
    }

    private fun styleRingButtons(p: AppPalette) {
        ringBtns.forEachIndexed { idx, b -> stylePillButton(b, idx == ringIndex, p) }
    }

    private fun openModePicker() {
        val lang = Store.lang(this)
        val p = ThemeManager.resolve(this, Store.themeMode(this))
        val dialog = Dialog(this, android.R.style.Theme_DeviceDefault_Light_Dialog_NoActionBar)
        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(20))
            background = GradientDrawable().apply {
                cornerRadius = dp(24).toFloat()
                setColor(p.card)
                setStroke(dp(1), p.border)
            }
        }
        sheet.addView(tv(18f, true, p.text).apply {
            text = Strings.pickViewTitle(lang)
            setPadding(0, 0, 0, dp(10))
        })

        val options = listOf("daily", "weekly", "monthly", "yearly")
        val today = Store.todayStart()
        val current = Store.viewMode(this)

        for (key in options) {
            val isSelected = key == current
            val label = Strings.modeName(lang, key)
            sheet.addView(Button(this).apply {
                text = if (isSelected) "✓  $label" else label
                textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                setPadding(dp(16), dp(13), dp(16), dp(13))
                background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(if (isSelected) p.accentSoft else p.soft)
                    setStroke(dp(1), if (isSelected) p.accent else p.border)
                }
                setTextColor(if (isSelected) p.accent else p.text)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
                setOnClickListener {
                    Store.setViewMode(this@MainActivity, key)
                    val start = Store.computedStartForMode(today, key)
                    Store.setRange(this@MainActivity, start, today, anchoredToToday = true)
                    lastChartRangeKey = ""
                    refresh()
                    dialog.dismiss()
                }
            })
        }

        dialog.setContentView(sheet)
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setGravity(Gravity.BOTTOM)
        dialog.window?.setLayout(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        dialog.show()
    }

    private fun pickDate(isStart: Boolean) {
        val today = Store.todayStart()
        val maxEndOfToday = today + 86_400_000L - 1L
        val initialMs = minOf(if (isStart) Store.rangeStartDay(this) else Store.rangeEndDay(this), today)
        val cal = Calendar.getInstance().apply { timeInMillis = initialMs }
        DatePickerDialog(
            this,
            { _, year, month, dayOfMonth ->
                val picked = Calendar.getInstance().apply {
                    set(year, month, dayOfMonth, 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis.coerceAtMost(today)
                val startMs = Store.rangeStartDay(this)
                val endMs = Store.rangeEndDay(this)
                if (isStart) Store.setRange(this, picked, maxOf(picked, endMs), anchoredToToday = false)
                else Store.setRange(this, minOf(startMs, picked), picked, anchoredToToday = false)
                lastChartRangeKey = ""
                refresh()
            },
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        ).apply {
            datePicker.maxDate = maxEndOfToday
        }.show()
    }

    private fun usageColor(hoursRatioOfDay: Float): Int = when {
        hoursRatioOfDay >= 0.16f -> Color.parseColor("#DC2626")
        hoursRatioOfDay >= 0.08f -> Color.parseColor("#2563EB")
        else -> Color.parseColor("#16A34A")
    }

    private fun volumeColor(avgVol: Int): Int = when {
        avgVol >= 75 -> Color.parseColor("#DC2626")
        avgVol >= 60 -> Color.parseColor("#2563EB")
        else -> Color.parseColor("#16A34A")
    }

    private fun ensurePermissionsAndStart(action: String? = null) {
        val needed = ArrayList<String>()
        if (Build.VERSION.SDK_INT >= 31) needed.add(Manifest.permission.BLUETOOTH_CONNECT)
        if (Build.VERSION.SDK_INT >= 33) needed.add(Manifest.permission.POST_NOTIFICATIONS)
        val missing = needed.filter { checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED }
        if (missing.isEmpty()) {
            permissionDenied = false
            startTracking(action)
        } else {
            requestPermissions(missing.toTypedArray(), 1)
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        val btGranted = if (Build.VERSION.SDK_INT >= 31) {
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED
        } else true
        permissionDenied = !btGranted
        if (btGranted) startTracking() else refresh()
    }

    private fun startTracking(action: String? = null) {
        if (Build.VERSION.SDK_INT >= 31 &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            permissionDenied = true
            refresh()
            return
        }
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

    private fun fmt(ms: Long, lang: String): String {
        if (ms < 60_000) return if (lang == "en") "${ms / 1000}s" else "${ms / 1000} ث"
        val m = ms / 60_000
        return if (lang == "en") "${m / 60}h ${m % 60}m" else "${m / 60} س ${m % 60} د"
    }

    private fun fmtMinutesOnly(ms: Long, lang: String): String {
        val mins = ms / 60_000L
        if (mins < 60L) return if (lang == "en") "${mins}m" else "$mins د"
        val h = mins / 60L
        val rem = mins % 60L
        return if (rem == 0L) {
            if (lang == "en") "${h}h" else "$h س"
        } else {
            if (lang == "en") "${h}h ${rem}m" else "$h س $rem د"
        }
    }

    private fun fmtHoursShort(ms: Long, lang: String): String {
        val h = ms / 3_600_000.0
        val unit = if (lang == "en") "h" else "س"
        return if (h < 10.0) String.format(Locale.US, "%.1f %s", h, unit) else "${h.toInt()} $unit"
    }

    private fun buildComparisonRow(title: String, currentMs: Long, prevMs: Long, lang: String): ComparisonRow {
        val curStr = fmtHoursShort(currentMs, lang)
        if (prevMs <= 0L) {
            val noPrev = if (lang == "en") "— $curStr (no prior data)" else "— $curStr (لا بيانات سابقة)"
            return ComparisonRow(title, noPrev, Color.parseColor("#64748B"))
        }
        val delta = currentMs - prevMs
        val pct = ((delta * 100.0) / prevMs).toInt()
        val sign = if (pct > 0) "+" else ""
        val (arrow, col) = when {
            delta > 60_000L -> "↑" to Color.parseColor("#DC2626")
            delta < -60_000L -> "↓" to Color.parseColor("#16A34A")
            else -> "→" to Color.parseColor("#64748B")
        }
        val prevStr = fmtHoursShort(prevMs, lang)
        val vsWord = if (lang == "en") "vs" else "مقابل"
        return ComparisonRow(title, "$arrow $curStr $vsWord $prevStr ($sign$pct%)", col)
    }

    private fun rebuildDevices(devs: String, lang: String, p: AppPalette) {
        devicesBox.removeAllViews()
        if (devs.isBlank()) {
            devicesBox.addView(tv(13f, color = p.muted).apply { text = Strings.noDevices(lang) })
            return
        }
        for (line in devs.split("\n")) {
            val parts = line.split("|")
            if (parts.size < 3) continue
            val address = parts[0]
            val cat = parts[2]
            devicesBox.addView(Button(this).apply {
                text = if (lang == "en") "${parts[1]} — ${catLabel(cat, lang)} (Switch)"
                else "${parts[1]} — ${catLabel(cat, lang)} (تبديل التصنيف)"
                stylePillButton(this, false, p)
                setOnClickListener {
                    Store.setForce(this@MainActivity, address, if (cat == "headphones") 0 else 1)
                    startTracking("RECHECK")
                }
            })
        }
    }

    private fun refresh() {
        val lang = Store.lang(this)
        val themeMode = Store.themeMode(this)
        val p = ThemeManager.resolve(this, themeMode)
        val open = Store.openStart(this)
        val now = System.currentTimeMillis()
        val today = Store.todayStart()

        val btDeniedNow = Build.VERSION.SDK_INT >= 31 &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        permissionDenied = btDeniedNow

        var st = if (btDeniedNow) {
            Strings.btPermissionDenied(lang)
        } else {
            Store.statusText(this).ifBlank { if (lang == "en") "Checking Bluetooth…" else "جارٍ التحقق من البلوتوث…" }
        }
        if (open > 0) st += "\n${Strings.activeSession(lang)}: ${fmt(now - open, lang)}"
        statusTv.text = st

        val devs = Store.devices(this)
        if (devs != lastDevices) {
            lastDevices = devs
            rebuildDevices(devs, lang, p)
        }

        val startDay = Store.rangeStartDay(this)
        val endDay = Store.rangeEndDay(this)
        val anchoredToToday = Store.isRangeAnchoredToToday(this)
        fromBtn.text = "${Strings.fromLabel(lang)}: ${dateFmt.format(Date(startDay))}"
        toBtn.text = "${Strings.toLabel(lang)}: ${dateFmt.format(Date(endDay))}"
        stylePillButton(fromBtn, false, p)
        stylePillButton(toBtn, false, p)

        val chartType = Store.chartType(this)
        stylePillButton(barBtn, chartType == "bar", p)
        stylePillButton(lineBtn, chartType == "line", p)
        val viewMode = Store.viewMode(this)
        modeBtn.text = "${Strings.viewPrefix(lang)}: ${Strings.modeName(lang, viewMode)}  ▾"

        val list = Store.sessions(this)
        val dayCount = (((endDay - startDay) / 86_400_000L).toInt() + 1).coerceAtLeast(1)

        val points = ArrayList<ChartPoint>()
        var totalMs = 0L
        var volSum = 0L
        var volCnt = 0L
        var peakMs = -1L
        var peakLabel = "—"
        var overDays = 0

        var bestDayMs = Long.MAX_VALUE
        var bestDayLabel = "—"
        var worstDayMs = -1L
        var worstDayLabel = "—"

        if (viewMode == "daily" && dayCount == 1) {
            val v = Store.volume(this, startDay)
            volSum = v[0]; volCnt = v[1]
            for (h in 0..23) {
                val from = startDay + h * 3_600_000L
                val to = from + 3_600_000L
                val t = Store.total(list, from, to)
                totalMs += t
                if (t > peakMs) { peakMs = t; peakLabel = "$h:00" }
                points.add(ChartPoint("$h", t, fmtMinutesOnly(t, lang)))
            }
            val dayEff = Store.effectiveDayMs(this, list, startDay, now)
            if (dayEff >= 3_600_000L * 4) overDays++
        } else if (dayCount <= 90) {
            for (i in 0 until dayCount) {
                val dStart = startDay + i * 86_400_000L
                val dEnd = dStart + 86_400_000L
                val t = Store.total(list, dStart, dEnd)
                val v = Store.volume(this, dStart)
                val dayEff = Store.effectiveDayMs(this, list, dStart, now)
                totalMs += t
                volSum += v[0]; volCnt += v[1]
                if (dayEff >= 3_600_000L * 4) overDays++
                val lbl = shortDayFmt.format(Date(dStart))
                if (t > peakMs) { peakMs = t; peakLabel = lbl }
                if (dStart != today && dayEff > 0L) {
                    if (dayEff < bestDayMs) { bestDayMs = dayEff; bestDayLabel = lbl }
                    if (dayEff > worstDayMs) { worstDayMs = dayEff; worstDayLabel = lbl }
                }
                points.add(ChartPoint(lbl, t, fmtMinutesOnly(t, lang)))
            }
        } else {
            for (i in 0 until dayCount) {
                val dStart = startDay + i * 86_400_000L
                val v = Store.volume(this, dStart)
                val dayEff = Store.effectiveDayMs(this, list, dStart, now)
                volSum += v[0]; volCnt += v[1]
                if (dayEff >= 3_600_000L * 4) overDays++
                val lbl = shortDayFmt.format(Date(dStart))
                if (dStart != today && dayEff > 0L) {
                    if (dayEff < bestDayMs) { bestDayMs = dayEff; bestDayLabel = lbl }
                    if (dayEff > worstDayMs) { worstDayMs = dayEff; worstDayLabel = lbl }
                }
            }
            val cur = Calendar.getInstance().apply { timeInMillis = startDay; set(Calendar.DAY_OF_MONTH, 1) }
            val endCal = Calendar.getInstance().apply { timeInMillis = endDay }
            while (!cur.after(endCal)) {
                val mStart = cur.timeInMillis
                val next = (cur.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
                val from = maxOf(mStart, startDay)
                val to = minOf(next.timeInMillis, endDay + 86_400_000L)
                val t = Store.total(list, from, to)
                totalMs += t
                val lbl = monthFmt.format(Date(mStart))
                if (t > peakMs) { peakMs = t; peakLabel = lbl }
                points.add(ChartPoint(lbl, t, fmtMinutesOnly(t, lang)))
                cur.add(Calendar.MONTH, 1)
            }
        }

        val effectiveRangeMs = Store.effectiveRangeMs(this, list, startDay, endDay, now)
        val rawActiveRangeMs = Store.rawActiveListeningRangeMs(this, startDay, endDay).coerceAtMost(totalMs)
        val activeRatioPct = if (totalMs > 0L) ((rawActiveRangeMs * 100.0) / totalMs).toInt().coerceIn(0, 100) else 0

        val rangeKey = "$viewMode|$startDay|$endDay|$chartType|$anchoredToToday"
        val shouldScrollToEnd = rangeKey != lastChartRangeKey
        lastChartRangeKey = rangeKey

        chartView.setData(points, chartType)
        if (shouldScrollToEnd) {
            chartScrollView.post {
                chartScrollView.scrollTo(chartView.width, 0)
            }
        }

        val daysSinceInstall = (((today - Store.installDayStart(this)) / 86_400_000L).toInt() + 1)
            .coerceAtLeast(1)
        val capHoursSinceInstall = daysSinceInstall * 24L
        val sinceInstallMs = Store.effectiveRangeMs(this, list, Store.installDayStart(this), today, now)

        val avgRatio = (effectiveRangeMs.toFloat() / (dayCount * 86_400_000L)).coerceIn(0f, 1f)
        val totalFrac = (sinceInstallMs.toFloat() / (capHoursSinceInstall * 3_600_000L)).coerceIn(0f, 1f)
        val avgVol = if (volCnt > 0) (volSum / volCnt).toInt() else 0
        val volFrac = (avgVol / 100f).coerceIn(0f, 1f)

        val unit = if (lang == "en") "h" else "س"
        ringItems = listOf(
            RingStat(
                title = Strings.ringRangeTitle(lang, viewMode, dayCount, anchoredToToday),
                summaryValue = "${fmtHoursShort(effectiveRangeMs, lang)} / ${dayCount * 24} $unit",
                fraction = avgRatio,
                arcColor = usageColor(avgRatio)
            ),
            RingStat(
                title = Strings.ringTotalTitle(lang),
                summaryValue = "${fmtHoursShort(sinceInstallMs, lang)} / $capHoursSinceInstall $unit",
                fraction = totalFrac,
                arcColor = usageColor(sinceInstallMs.toFloat() / (daysSinceInstall * 86_400_000L))
            ),
            RingStat(
                title = Strings.ringVolTitle(lang),
                summaryValue = if (volCnt > 0) "$avgVol% / 100%" else "— / 100%",
                fraction = volFrac,
                arcColor = volumeColor(avgVol)
            )
        )
        if (ringIndex !in ringItems.indices) ringIndex = 0
        ringGauge.setTrackColor(p.track)
        applyRing(ringItems[ringIndex])
        styleRingButtons(p)

        val safeBudgetMs = dayCount * 2L * 3_600_000L
        val doseRatioPct = if (safeBudgetMs > 0L) ((effectiveRangeMs * 100.0) / safeBudgetMs).toInt() else 0
        val avgDailyMs = effectiveRangeMs / dayCount
        val burnHoursPerDay = avgDailyMs / 3_600_000.0

        val volPenalty = when {
            volCnt == 0L -> 0
            avgVol >= 85 -> 55
            avgVol >= 75 -> 40
            avgVol >= 65 -> 25
            avgVol >= 60 -> 12
            else -> 0
        }
        val dosePenalty = when {
            doseRatioPct >= 200 -> 40
            doseRatioPct >= 150 -> 30
            doseRatioPct >= 100 -> 18
            doseRatioPct >= 75 -> 8
            else -> 0
        }
        val violationPenalty = (overDays * 10).coerceAtMost(20)
        val score = (100 - volPenalty - dosePenalty - violationPenalty).coerceIn(0, 100)

        val verdictColor = when {
            score < 35 || avgVol >= 85 -> Color.parseColor("#DC2626")
            score < 65 || avgVol >= 70 -> Color.parseColor("#D97706")
            score < 85 -> Color.parseColor("#2563EB")
            else -> Color.parseColor("#16A34A")
        }
        val verdictCode = when {
            score < 35 || avgVol >= 85 -> if (lang == "en") "CRITICAL" else "حرج جداً"
            score < 65 || avgVol >= 70 -> if (lang == "en") "SEVERE" else "إنذار شديد"
            score < 85 -> if (lang == "en") "BORDERLINE" else "على الحافة"
            else -> if (lang == "en") "DISCIPLINED" else "منضبط"
        }

        val volDelta = if (volCnt > 0) avgVol - 60 else 0
        val volDeltaText = if (volCnt > 0) {
            if (volDelta >= 0) "+$volDelta%" else "$volDelta%"
        } else "N/A"

        // مقارنات الفترات: البارحة بما قبلها، الأسبوع الحالي بالماضي، الشهر الحالي بالماضي
        val yesterday = today - 86_400_000L
        val dayBeforeYesterday = today - 2 * 86_400_000L
        val yesterdayEff = Store.effectiveDayMs(this, list, yesterday, now)
        val dayBeforeYesterdayEff = Store.effectiveDayMs(this, list, dayBeforeYesterday, now)

        val curWeekStart = today - 6 * 86_400_000L
        val prevWeekStart = today - 13 * 86_400_000L
        val prevWeekEnd = today - 7 * 86_400_000L
        val curWeekEff = Store.effectiveRangeMs(this, list, curWeekStart, today, now)
        val prevWeekEff = Store.effectiveRangeMs(this, list, prevWeekStart, prevWeekEnd, now)

        val curMonthStart = today - 29 * 86_400_000L
        val prevMonthStart = today - 59 * 86_400_000L
        val prevMonthEnd = today - 30 * 86_400_000L
        val curMonthEff = Store.effectiveRangeMs(this, list, curMonthStart, today, now)
        val prevMonthEff = Store.effectiveRangeMs(this, list, prevMonthStart, prevMonthEnd, now)

        val comparisons = if (lang == "en") {
            listOf(
                buildComparisonRow("Yesterday vs Day Before", yesterdayEff, dayBeforeYesterdayEff, lang),
                buildComparisonRow("This Week vs Last Week", curWeekEff, prevWeekEff, lang),
                buildComparisonRow("This Month vs Last Month", curMonthEff, prevMonthEff, lang)
            )
        } else {
            listOf(
                buildComparisonRow("البارحة مقابل ما قبلها", yesterdayEff, dayBeforeYesterdayEff, lang),
                buildComparisonRow("هذا الأسبوع مقابل الماضي", curWeekEff, prevWeekEff, lang),
                buildComparisonRow("هذا الشهر مقابل الماضي", curMonthEff, prevMonthEff, lang)
            )
        }

        val showExtremes = dayCount > 1 && bestDayMs != Long.MAX_VALUE && worstDayMs >= 0L
        val bestDayText = if (showExtremes) "$bestDayLabel (${fmt(bestDayMs, lang)})" else "—"
        val worstDayText = if (showExtremes) "$worstDayLabel (${fmt(worstDayMs, lang)})" else "—"

        val harshReport = if (lang == "en") {
            val volNote = if (volCnt == 0L) "No volume samples recorded."
            else if (avgVol >= 75) "Volume ($avgVol%) is in the danger zone (-$volPenalty pts)."
            else "Volume ($avgVol%) penalty: -$volPenalty pts."
            val doseNote = "Effective dose at $doseRatioPct% of 2h/day budget (-$dosePenalty pts)."
            "$volNote $doseNote Violations: -$violationPenalty pts."
        } else {
            val volNote = if (volCnt == 0L) "لا توجد عينات صوت مسجلة."
            else if (avgVol >= 75) "الصوت ($avgVol%) في منطقة الخطر السمعي (خصم $volPenalty نقطة)."
            else "أثر الصوت ($avgVol%): خصم $volPenalty نقطة."
            val doseNote = "الاستماع المعتمد $doseRatioPct% من سقف 2 س/يوم (خصم $dosePenalty نقطة)."
            "$volNote $doseNote أيام التجاوز: خصم $violationPenalty نقطة."
        }

        val analytics = AnalyticsSummary(
            safetyScore = score,
            verdictCode = verdictCode,
            verdictColor = verdictColor,
            connectedText = fmt(totalMs, lang),
            activeListeningText = fmt(rawActiveRangeMs, lang),
            activeRatioText = "$activeRatioPct%",
            doseRatioText = "$doseRatioPct%",
            volDeltaText = volDeltaText,
            avgDailyText = fmt(avgDailyMs, lang),
            burnRateText = String.format(Locale.US, "%.2f %s/d", burnHoursPerDay, unit),
            peakLabel = if (peakMs > 0L) "$peakLabel (${fmt(peakMs, lang)})" else "—",
            overDaysText = "$overDays/$dayCount",
            comparisons = comparisons,
            showExtremes = showExtremes,
            bestDayText = bestDayText,
            worstDayText = worstDayText,
            harshReport = harshReport
        )

        renderAuditPage(analytics, p, lang)
        renderSettingsPage(p, themeMode, lang)
        updateBottomDots(p, lang)
    }

    private fun renderAuditPage(a: AnalyticsSummary, p: AppPalette, lang: String) {
        val prefix = if (lang == "en") "AUDIT" else "تقييم"
        scoreTv.text = "$prefix ${a.safetyScore}/100"
        scoreTv.setTextColor(a.verdictColor)

        verdictBadgeTv.text = a.verdictCode
        verdictBadgeTv.setTextColor(Color.WHITE)
        verdictBadgeTv.background = GradientDrawable().apply {
            cornerRadius = dp(999).toFloat()
            setColor(a.verdictColor)
        }

        auditMetricsBox.removeAllViews()
        val rows = if (lang == "en") {
            listOf(
                "Connected Time" to a.connectedText,
                "Active Listening (Audio On)" to a.activeListeningText,
                "Active Share" to a.activeRatioText,
                "Safe Dose Ratio" to a.doseRatioText,
                "Volume Delta (vs 60%)" to a.volDeltaText,
                "Daily Average" to a.avgDailyText,
                "Burn Rate" to a.burnRateText,
                "Peak Load" to a.peakLabel,
                "Violations" to a.overDaysText
            )
        } else {
            listOf(
                "وقت الاتصال" to a.connectedText,
                "وقت الاستماع الفعلي (صوت يعمل)" to a.activeListeningText,
                "نسبة الاستماع الفعلي" to a.activeRatioText,
                "نسبة الجرعة الآمنة" to a.doseRatioText,
                "انحراف الصوت (عن 60%)" to a.volDeltaText,
                "المتوسط اليومي" to a.avgDailyText,
                "معدل الاستهلاك" to a.burnRateText,
                "أعلى ذروة" to a.peakLabel,
                "أيام التجاوز" to a.overDaysText
            )
        }
        for ((k, v) in rows) {
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(14), dp(10), dp(14), dp(10))
                background = GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    setColor(p.soft)
                    setStroke(dp(1), p.border)
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
            }
            r.addView(tv(13f, false, p.muted).apply {
                text = k
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            r.addView(tv(13.5f, true, p.text).apply {
                text = v
                textDirection = View.TEXT_DIRECTION_LTR
            })
            auditMetricsBox.addView(r)
        }

        comparisonsBox.removeAllViews()
        for (cmp in a.comparisons) {
            val r = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                setPadding(dp(14), dp(10), dp(14), dp(10))
                background = GradientDrawable().apply {
                    cornerRadius = dp(12).toFloat()
                    setColor(p.soft)
                    setStroke(dp(1), p.border)
                }
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
            }
            r.addView(tv(13f, false, p.muted).apply {
                text = cmp.label
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
            })
            r.addView(tv(13f, true, cmp.color).apply {
                text = cmp.value
                textDirection = View.TEXT_DIRECTION_LTR
            })
            comparisonsBox.addView(r)
        }

        extremesBox.removeAllViews()
        val vis = if (a.showExtremes) View.VISIBLE else View.GONE
        extremesHeaderTv.visibility = vis
        extremesBox.visibility = vis
        if (a.showExtremes) {
            val extRows = if (lang == "en") {
                listOf(
                    "Best Day (Lowest)" to a.bestDayText,
                    "Worst Day (Highest)" to a.worstDayText
                )
            } else {
                listOf(
                    "أفضل يوم (الأقل)" to a.bestDayText,
                    "أسوأ يوم (الأعلى)" to a.worstDayText
                )
            }
            for ((k, v) in extRows) {
                val r = LinearLayout(this).apply {
                    orientation = LinearLayout.HORIZONTAL
                    setPadding(dp(14), dp(10), dp(14), dp(10))
                    background = GradientDrawable().apply {
                        cornerRadius = dp(12).toFloat()
                        setColor(p.soft)
                        setStroke(dp(1), p.border)
                    }
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { bottomMargin = dp(8) }
                }
                r.addView(tv(13f, false, p.muted).apply {
                    text = k
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                })
                r.addView(tv(13.5f, true, p.text).apply {
                    text = v
                    textDirection = View.TEXT_DIRECTION_LTR
                })
                extremesBox.addView(r)
            }
        }

        harshReportTv.text = a.harshReport
        harshReportTv.background = GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
            setColor(p.soft)
            setStroke(dp(2), a.verdictColor)
        }
    }

    private fun renderSettingsPage(p: AppPalette, themeMode: String, lang: String) {
        stylePillButton(langArBtn, lang == "ar", p)
        stylePillButton(langEnBtn, lang == "en", p)
        stylePillButton(themeAutoBtn, themeMode == "auto", p)
        stylePillButton(themeLightBtn, themeMode == "light", p)
        stylePillButton(themeDarkBtn, themeMode == "dark", p)
        stylePillButton(exportBackupBtn, false, p)
        stylePillButton(batteryOptBtn, false, p)
    }
}
