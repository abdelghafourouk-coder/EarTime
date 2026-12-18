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
import android.text.TextUtils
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
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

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

    fun dialogThemeRes(context: Context, isDark: Boolean): Int {
        val candidates = if (isDark) {
            listOf(
                "Theme_Material_Dialog_NoActionBar",
                "Theme_DeviceDefault_Dialog_NoActionBar"
            )
        } else {
            listOf(
                "Theme_Material_Light_Dialog_NoActionBar",
                "Theme_DeviceDefault_Light_Dialog_NoActionBar"
            )
        }
        for (name in candidates) {
            val id = context.resources.getIdentifier(name, "style", "android")
            if (id != 0) return id
        }
        return android.R.style.Theme_DeviceDefault_Dialog_NoActionBar
    }

    fun pickerThemeRes(context: Context, isDark: Boolean): Int {
        if (!isDark) return 0
        val candidates = listOf(
            "Theme_Material_Dialog",
            "Theme_DeviceDefault_Dialog"
        )
        for (name in candidates) {
            val id = context.resources.getIdentifier(name, "style", "android")
            if (id != 0) return id
        }
        return android.R.style.Theme_DeviceDefault_Dialog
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
    fun bars(lang: String) = if (isEn(lang)) "Bars" else "أعمدة"
    fun line(lang: String) = if (isEn(lang)) "Line" else "منحنى"
    fun chartCaption(lang: String) = if (isEn(lang)) "Connected Time" else "وقت الاتصال"
    fun viewPrefix(lang: String) = if (isEn(lang)) "View" else "العرض"
    fun pickViewTitle(lang: String) = if (isEn(lang)) "Choose view mode" else "اختر نمط العرض"
    fun pickCategoryTitle(lang: String) = if (isEn(lang)) "Choose device category" else "اختر تصنيف الجهاز"
    fun categoryWarning(lang: String) = if (isEn(lang)) {
        "Note: non-audio categories are excluded from exposure tracking."
    } else {
        "ملاحظة: الفئات غير الصوتية تُستثنى من تتبع التعرض السمعي."
    }
    fun rangeClampedNotice(lang: String, maxDays: Int) = if (isEn(lang)) {
        "Range clamped to $maxDays days for performance."
    } else {
        "تم تقليص النطاق إلى $maxDays يوماً للحفاظ على الأداء."
    }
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
    fun ringVolTitle(lang: String) = if (isEn(lang)) "Weighted Volume" else "متوسط الصوت المرجّح"
    fun pageRings(lang: String) = if (isEn(lang)) "Home" else "الرئيسية"
    fun pageAnalytics(lang: String) = if (isEn(lang)) "Safety Score" else "التحليل"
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
// التخزين الدائم + كاش في الذاكرة
// ================================================================
object Store {
    private const val SAFE_DAILY_HOURS = 2L
    const val MAX_RANGE_DAYS = 730
    private const val DEVICE_SWITCH_GRACE_MS = 15_000L
    private const val MIN_ACTIVE_RECORD_MS = 60_000L
    private const val STALE_SESSION_MS = 24L * 3_600_000L
    private const val MIN_OWNER_AGE_FOR_STALE_CLOSE_MS = 60_000L

    private fun p(c: Context) = c.getSharedPreferences("eartime", Context.MODE_PRIVATE)
    private fun sessionsFile(c: Context) = File(c.filesDir, "sessions.csv")

    @Volatile private var cachedFilePath: String? = null
    @Volatile private var cachedFileLen: Long = -1L
    @Volatile private var cachedFileMod: Long = -1L
    @Volatile private var cachedClosedSessions: List<LongArray> = emptyList()
    @Volatile private var cachedCombinedSessions: List<LongArray> = emptyList()
    @Volatile private var cachedOpenStart: Long = -1L
    @Volatile private var cachedBucket: Long = -1L
    @Volatile private var pendingCategoryFailures: Int = 0
    private val cacheLock = Any()

    private val dayFmtTl = object : ThreadLocal<SimpleDateFormat>() {
        override fun initialValue(): SimpleDateFormat = SimpleDateFormat("yyyyMMdd", Locale.US)
    }

    fun openStart(c: Context): Long = p(c).getLong("open_start", 0L)
    fun openDevice(c: Context): String = p(c).getString("open_device", "") ?: ""
    fun openAddress(c: Context): String = p(c).getString("open_address", "") ?: ""
    fun openOwnerId(c: Context): String = p(c).getString("open_owner_id", "") ?: ""

    fun start(c: Context, deviceName: String, address: String, ownerId: String) {
        val now = System.currentTimeMillis()
        val curOpen = openStart(c)
        val curAddr = openAddress(c)
        val lastChange = p(c).getLong("open_last_switch_ms", 0L)
        if (curOpen == 0L) {
            p(c).edit()
                .putLong("open_start", now)
                .putString("open_device", deviceName)
                .putString("open_address", address)
                .putString("open_owner_id", ownerId)
                .putLong("open_last_switch_ms", now)
                .putLong("last_alive", now)
                .apply()
            invalidateSessionsCache()
        } else if (address.isNotBlank() && address != curAddr) {
            if ((now - lastChange) >= DEVICE_SWITCH_GRACE_MS) {
                end(c, now, force = true)
                p(c).edit()
                    .putLong("open_start", now)
                    .putString("open_device", deviceName)
                    .putString("open_address", address)
                    .putString("open_owner_id", ownerId)
                    .putLong("open_last_switch_ms", now)
                    .putLong("last_alive", now)
                    .apply()
                invalidateSessionsCache()
            } else {
                p(c).edit().putLong("open_last_switch_ms", now).apply()
            }
        } else if (deviceName.isNotBlank() && deviceName != openDevice(c) && address == curAddr) {
            p(c).edit().putString("open_device", deviceName).apply()
        }
    }

    fun end(
        c: Context,
        at: Long = System.currentTimeMillis(),
        ownerId: String? = null,
        ownerStartMs: Long = 0L,
        force: Boolean = false
    ) {
        val s = openStart(c)
        if (s == 0L) return
        val curOwner = openOwnerId(c)
        val alive = lastAlive(c)
        if (!force && ownerId != null && curOwner.isNotBlank() && curOwner != ownerId) {
            val ownerMatureEnough = ownerStartMs > 0L && (at - ownerStartMs) >= MIN_OWNER_AGE_FOR_STALE_CLOSE_MS
            val trulyStale = ownerMatureEnough && s < ownerStartMs &&
                ((at - s) > STALE_SESSION_MS || (alive > 0L && (at - alive) > 10 * 60_000L))
            if (!trulyStale) return
        }
        if (at > s) {
            try {
                sessionsFile(c).appendText("$s,$at\n")
            } catch (_: Exception) {}
        }
        p(c).edit()
            .remove("open_start")
            .remove("open_device")
            .remove("open_address")
            .remove("open_owner_id")
            .apply()
        invalidateSessionsCache()
    }

    fun invalidateSessionsCache() {
        synchronized(cacheLock) {
            cachedFileLen = -1L
            cachedFileMod = -1L
            cachedOpenStart = -1L
            cachedBucket = -1L
        }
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

    fun sessions(c: Context, nowMs: Long = System.currentTimeMillis()): List<LongArray> {
        val f = sessionsFile(c)
        val open = openStart(c)
        val bucket = nowMs / 2_000L
        return synchronized(cacheLock) {
            val path = f.absolutePath
            val exists = f.exists()
            val len = if (exists) f.length() else -1L
            val mod = if (exists) f.lastModified() else -1L
            val fileChanged = path != cachedFilePath || len != cachedFileLen || mod != cachedFileMod
            if (fileChanged) {
                val list = ArrayList<LongArray>()
                if (exists) {
                    try {
                        f.forEachLine { line ->
                            val parts = line.split(",")
                            if (parts.size == 2) {
                                val a = parts[0].toLongOrNull()
                                val b = parts[1].toLongOrNull()
                                if (a != null && b != null && b > a) list.add(longArrayOf(a, b))
                            }
                        }
                    } catch (_: Exception) {}
                }
                cachedFilePath = path
                cachedFileLen = len
                cachedFileMod = mod
                cachedClosedSessions = list
            }
            if (fileChanged || open != cachedOpenStart || bucket != cachedBucket) {
                cachedOpenStart = open
                cachedBucket = bucket
                cachedCombinedSessions = if (open > 0L && nowMs > open) {
                    val out = ArrayList<LongArray>(cachedClosedSessions.size + 1)
                    out.addAll(cachedClosedSessions)
                    out.add(longArrayOf(open, nowMs))
                    out
                } else {
                    cachedClosedSessions
                }
            }
            cachedCombinedSessions
        }
    }

    fun total(list: List<LongArray>, from: Long, to: Long): Long {
        if (to <= from) return 0L
        var sum = 0L
        for (s in list) {
            val a = maxOf(s[0], from)
            val b = minOf(s[1], to)
            if (b > a) sum += b - a
        }
        return sum
    }

    fun dayKey(ms: Long): String = dayFmtTl.get()!!.format(Date(ms))

    fun addVolume(c: Context, percent: Int, weightMs: Long = 30_000L) {
        if (weightMs <= 0L) return
        val key = "vol_" + dayKey(System.currentTimeMillis())
        val cur = (p(c).getString(key, "0,0,0") ?: "0,0,0").split(",")
        val pct = percent.coerceIn(0, 100)
        val weightedSum = (cur.getOrNull(0)?.toLongOrNull() ?: 0L) + pct * weightMs
        val weightTotal = (cur.getOrNull(1)?.toLongOrNull() ?: 0L) + weightMs
        val cnt = (cur.getOrNull(2)?.toLongOrNull() ?: 0L) + 1L
        p(c).edit().putString(key, "$weightedSum,$weightTotal,$cnt").apply()
    }

    fun volumeWeighted(c: Context, dayStartMs: Long): LongArray {
        val cur = (p(c).getString("vol_" + dayKey(dayStartMs), "0,0,0") ?: "0,0,0").split(",")
        return longArrayOf(
            cur.getOrNull(0)?.toLongOrNull() ?: 0L,
            cur.getOrNull(1)?.toLongOrNull() ?: 0L,
            cur.getOrNull(2)?.toLongOrNull() ?: 0L
        )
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
        p(c).getLong("active_ms_" + dayKey(dayStartMs), 0L).coerceAtLeast(0L)

    fun hasActiveListeningRecord(c: Context, dayStartMs: Long): Boolean =
        activeListeningMs(c, dayStartMs) >= MIN_ACTIVE_RECORD_MS

    fun rawActiveListeningRangeMs(c: Context, startDay: Long, endDay: Long): Long {
        if (endDay < startDay) return 0L
        val days = calendarDayCount(startDay, endDay).coerceAtMost(MAX_RANGE_DAYS)
        var sum = 0L
        val cal = Calendar.getInstance().apply { timeInMillis = startDay }
        for (i in 0 until days) {
            sum += activeListeningMs(c, cal.timeInMillis)
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return sum
    }

    fun effectiveDayMs(
        c: Context,
        sessionsList: List<LongArray>,
        dayStart: Long,
        nowMs: Long
    ): Long {
        val connMs = total(sessionsList, dayStart, minOf(dayStart + 86_400_000L, nowMs))
        val trackingStart = activeTrackingStartDay(c)
        val activeMs = activeListeningMs(c, dayStart)
        return when {
            activeMs >= MIN_ACTIVE_RECORD_MS -> activeMs.coerceAtMost(connMs)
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
        val days = calendarDayCount(startDay, endDay).coerceAtMost(MAX_RANGE_DAYS)
        var sum = 0L
        val cal = Calendar.getInstance().apply { timeInMillis = startDay }
        for (i in 0 until days) {
            sum += effectiveDayMs(c, sessionsList, cal.timeInMillis, nowMs)
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return sum
    }

    fun calendarDayCount(startDay: Long, endDay: Long): Int {
        if (endDay < startDay) return 1
        val a = dayStartFor(startDay)
        val b = dayStartFor(endDay)
        val cal = Calendar.getInstance().apply { timeInMillis = a }
        var count = 1
        while (cal.timeInMillis < b && count < MAX_RANGE_DAYS) {
            cal.add(Calendar.DAY_OF_YEAR, 1)
            count++
        }
        return count
    }

    fun flushCategoryFailures(c: Context) {
        val add = synchronized(cacheLock) {
            val v = pendingCategoryFailures
            pendingCategoryFailures = 0
            v
        }
        if (add > 0) {
            val cur = p(c).getInt("cat_fail_count", 0)
            p(c).edit().putInt("cat_fail_count", cur + add).apply()
        }
    }

    fun exportBackupText(c: Context): String {
        flushCategoryFailures(c)
        val snapshot = HashMap<String, Any?>()
        snapshot.putAll(p(c).all)
        val sb = StringBuilder()
        sb.appendLine("# EarTime Backup")
        sb.appendLine("install_day_ms=${installDayStart(c)}")
        sb.appendLine("active_tracking_start_day=${activeTrackingStartDay(c)}")
        sb.appendLine("lang=${lang(c)}")
        sb.appendLine("theme_mode=${themeMode(c)}")
        sb.appendLine("cat_fail_count=${snapshot["cat_fail_count"] ?: 0}")
        sb.appendLine("[sessions]")
        val f = sessionsFile(c)
        if (f.exists()) {
            f.forEachLine { line ->
                if (line.isNotBlank()) sb.appendLine(line.trim())
            }
        }
        sb.appendLine("[volumes]")
        for (k in snapshot.keys.filter { it.startsWith("vol_") }.sorted()) {
            sb.appendLine("$k=${snapshot[k]}")
        }
        sb.appendLine("[active_listening]")
        for (k in snapshot.keys.filter { it.startsWith("active_ms_") }.sorted()) {
            sb.appendLine("$k=${snapshot[k]}")
        }
        return sb.toString()
    }

    fun setStatus(c: Context, text: String, devices: String) =
        p(c).edit().putString("status_text", text).putString("devices", devices).apply()

    fun statusText(c: Context): String = p(c).getString("status_text", "") ?: ""
    fun devices(c: Context): String = p(c).getString("devices", "") ?: ""

    fun forceCategory(c: Context, address: String): String =
        p(c).getString("force_cat_$address", "") ?: ""

    fun setForceCategory(c: Context, address: String, cat: String) {
        val allowed = setOf("", "headphones", "car", "speaker", "other")
        val safeCat = if (cat in allowed) cat else "other"
        if (safeCat.isBlank()) {
            p(c).edit().remove("force_cat_$address").apply()
        } else {
            p(c).edit().putString("force_cat_$address", safeCat).apply()
        }
    }

    fun incrementCategoryFailure(c: Context) {
        synchronized(cacheLock) {
            pendingCategoryFailures++
        }
    }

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

    fun safeDailyBudgetMs(): Long = SAFE_DAILY_HOURS * 3_600_000L
    fun overLimitThresholdMs(): Long = SAFE_DAILY_HOURS * 3_600_000L
}

// ================================================================
// تصنيف الأجهزة
// ================================================================
fun categoryOf(c: Context, d: BluetoothDevice): String {
    val forced = Store.forceCategory(c, d.address)
    if (forced.isNotBlank()) return forced
    val bc: BluetoothClass? = try {
        d.bluetoothClass
    } catch (_: SecurityException) {
        Store.incrementCategoryFailure(c)
        null
    }
    if (bc == null) return "other"
    when (bc.deviceClass) {
        BluetoothClass.Device.AUDIO_VIDEO_WEARABLE_HEADSET,
        BluetoothClass.Device.AUDIO_VIDEO_HEADPHONES,
        BluetoothClass.Device.AUDIO_VIDEO_PORTABLE_AUDIO -> return "headphones"
        BluetoothClass.Device.AUDIO_VIDEO_CAR_AUDIO,
        BluetoothClass.Device.AUDIO_VIDEO_HANDSFREE -> return "car"
        BluetoothClass.Device.AUDIO_VIDEO_LOUDSPEAKER,
        BluetoothClass.Device.AUDIO_VIDEO_HIFI_AUDIO -> return "speaker"
    }
    return when (bc.majorDeviceClass) {
        BluetoothClass.Device.Major.PHONE -> "phone"
        BluetoothClass.Device.Major.COMPUTER -> "computer"
        BluetoothClass.Device.Major.AUDIO_VIDEO -> "speaker"
        else -> "other"
    }
}

fun isAudioExposureCategory(cat: String): Boolean =
    cat == "headphones" || cat == "car" || cat == "speaker"

fun catLabel(cat: String, lang: String = "ar"): String = when (cat) {
    "headphones" -> if (lang == "en") "Headphones" else "سماعة"
    "car" -> if (lang == "en") "Car" else "سيارة"
    "phone" -> if (lang == "en") "Phone" else "هاتف"
    "computer" -> if (lang == "en") "PC" else "كمبيوتر"
    "speaker" -> if (lang == "en") "Speaker" else "مكبر صوت"
    "" -> if (lang == "en") "Auto" else "تلقائي"
    else -> if (lang == "en") "Other" else "جهاز آخر"
}

// ================================================================
// الخدمة الخلفية
// ================================================================
class TrackerService : Service() {
    private val serviceInstanceId = UUID.randomUUID().toString()
    private val serviceStartMs = System.currentTimeMillis()
    private val connected = ConcurrentHashMap<String, BluetoothDevice>()
    @Volatile private var btOn = true
    @Volatile private var isDestroyed = false
    private val mainHandler = Handler(Looper.getMainLooper())
    @Volatile private var statusLine = "بانتظار البلوتوث"
    @Volatile private var lastSampleMs = 0L
    private val sampleLock = Any()

    private val updateRunnable = Runnable {
        if (!isDestroyed) update()
    }

    private val sampler = object : Runnable {
        override fun run() {
            if (isDestroyed) return
            Store.heartbeat(this@TrackerService)
            Store.flushCategoryFailures(this@TrackerService)
            sampleVolume()
            mainHandler.removeCallbacks(this)
            mainHandler.postDelayed(this, 30_000)
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (isDestroyed) return
            when (intent.action) {
                BluetoothAdapter.ACTION_STATE_CHANGED -> {
                    val adapter = currentAdapter()
                    val enabled = adapter?.isEnabled ?: (
                        intent.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1) == BluetoothAdapter.STATE_ON
                        )
                    btOn = enabled
                    if (!btOn) connected.clear()
                }
                BluetoothDevice.ACTION_ACL_CONNECTED -> {
                    getDevice(intent)?.let { dev ->
                        if (dev.address.isNotBlank()) connected[dev.address] = dev
                    }
                }
                BluetoothDevice.ACTION_ACL_DISCONNECTED -> {
                    getDevice(intent)?.let { connected.remove(it.address) }
                }
            }
            scheduleUpdate()
        }
    }

    private fun scheduleUpdate() {
        if (isDestroyed) return
        mainHandler.removeCallbacks(updateRunnable)
        mainHandler.post(updateRunnable)
    }

    private fun currentAdapter(): BluetoothAdapter? = try {
        (getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
    } catch (_: Exception) { null }

    private fun getDevice(intent: Intent): BluetoothDevice? =
        if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
        } else {
            @Suppress("DEPRECATION")
            intent.getParcelableExtra(BluetoothDevice.EXTRA_DEVICE)
        }

    private fun nameOf(d: BluetoothDevice): String {
        val raw = try { d.name } catch (_: SecurityException) { null }
        if (!raw.isNullOrBlank()) return raw
        val clean = d.address.replace(":", "")
        val suffix = clean.takeLast(6).ifBlank { Integer.toHexString(d.address.hashCode()) }
        return "Device-$suffix"
    }

    override fun onCreate() {
        super.onCreate()
        isDestroyed = false
        Store.installDayStart(this)
        Store.ensureActiveTrackingStartDay(this, Store.todayStart())
        val open = Store.openStart(this)
        if (open > 0) {
            val alive = Store.lastAlive(this)
            val now = System.currentTimeMillis()
            if (alive > open) {
                val closeAt = if ((now - alive) > 6 * 3_600_000L) alive else minOf(alive, now)
                Store.end(this, closeAt, force = true)
            }
        }

        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("eartime", "EarTime Tracker", NotificationManager.IMPORTANCE_LOW)
        )
        val filter = IntentFilter().apply {
            addAction(BluetoothAdapter.ACTION_STATE_CHANGED)
            addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
            addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(receiver, filter)
        }
        mainHandler.removeCallbacks(sampler)
        mainHandler.post(sampler)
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
            if (Build.VERSION.SDK_INT >= 24) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            }
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == "RECHECK") scheduleUpdate() else syncExisting()
        return START_STICKY
    }

    private fun syncExisting() {
        val adapter = currentAdapter()
        if (adapter == null) { scheduleUpdate(); return }
        btOn = adapter.isEnabled
        if (!btOn) { connected.clear(); scheduleUpdate(); return }
        syncProfile(adapter, BluetoothProfile.A2DP)
        syncProfile(adapter, BluetoothProfile.HEADSET)
        scheduleUpdate()
    }

    private fun syncProfile(adapter: BluetoothAdapter, profileId: Int) {
        try {
            adapter.getProfileProxy(this, object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                    if (isDestroyed) {
                        adapter.closeProfileProxy(profile, proxy)
                        return
                    }
                    try {
                        for (d in proxy.connectedDevices) connected[d.address] = d
                    } catch (_: SecurityException) {}
                    adapter.closeProfileProxy(profile, proxy)
                    scheduleUpdate()
                }
                override fun onServiceDisconnected(profile: Int) {}
            }, profileId)
        } catch (_: Exception) {}
    }

    private fun audioDevices(): List<BluetoothDevice> =
        connected.values.filter { isAudioExposureCategory(categoryOf(this, it)) }

    private fun sampleVolume() {
        val now = System.currentTimeMillis()
        val delta = synchronized(sampleLock) {
            val d = if (lastSampleMs > 0L) (now - lastSampleMs).coerceAtMost(60_000L) else 30_000L
            lastSampleMs = now
            d
        }
        if (!btOn || audioDevices().isEmpty()) return
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            if (am.isMusicActive) {
                Store.addActiveListeningMs(this, delta)
                val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
                if (max > 0) {
                    val pct = am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100 / max
                    Store.addVolume(this, pct, delta)
                }
            }
        } catch (_: Exception) {}
    }

    private fun update() {
        if (isDestroyed) return
        val lang = Store.lang(this)
        val snapshot = connected.values.toList()
        val heads = snapshot.filter { isAudioExposureCategory(categoryOf(this, it)) }
        val others = snapshot.filter { !isAudioExposureCategory(categoryOf(this, it)) }

        if (btOn && heads.isNotEmpty()) {
            val primary = heads[0]
            Store.start(this, nameOf(primary), primary.address, serviceInstanceId)
        } else {
            Store.end(this, ownerId = serviceInstanceId, ownerStartMs = serviceStartMs)
        }

        val sb = StringBuilder()
        if (!btOn) {
            sb.append(Strings.btOff(lang))
        } else if (snapshot.isEmpty()) {
            sb.append(Strings.btIdle(lang))
        } else {
            if (heads.isNotEmpty()) {
                val prefix = if (lang == "en") "Connected: " else "سماعات متصلة: "
                sb.append(prefix).append(heads.joinToString(", ") { nameOf(it) })
            } else {
                sb.append(if (lang == "en") "Connected to non-audio devices" else "متصل بأجهزة غير صوتية")
            }
            if (others.isNotEmpty()) {
                val p2 = if (lang == "en") "\nOther: " else "\nأجهزة أخرى: "
                sb.append(p2).append(others.joinToString(", ") {
                    nameOf(it) + " (" + catLabel(categoryOf(this, it), lang) + ")"
                })
            }
        }
        statusLine = sb.toString()

        val devs = snapshot.joinToString("\n") {
            it.address + "|" + nameOf(it).replace("|", " ") + "|" + categoryOf(this, it)
        }
        Store.setStatus(this, statusLine, devs)
        try {
            getSystemService(NotificationManager::class.java).notify(1, buildNotification())
        } catch (_: Exception) {}
    }

    private fun buildNotification(): Notification =
        Notification.Builder(this, "eartime")
            .setSmallIcon(android.R.drawable.stat_sys_data_bluetooth)
            .setContentTitle("EarTime")
            .setContentText(statusLine.lines().first())
            .setOngoing(true)
            .build()

    override fun onDestroy() {
        isDestroyed = true
        mainHandler.removeCallbacks(sampler)
        mainHandler.removeCallbacks(updateRunnable)
        Store.end(this, ownerId = serviceInstanceId, ownerStartMs = serviceStartMs)
        Store.flushCategoryFailures(this)
        try { unregisterReceiver(receiver) } catch (_: Exception) {}
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val allowed = intent.action == Intent.ACTION_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_LOCKED_BOOT_COMPLETED ||
            intent.action == Intent.ACTION_MY_PACKAGE_REPLACED
        if (!allowed) return
        val targetContext = if (intent.action == Intent.ACTION_LOCKED_BOOT_COMPLETED && Build.VERSION.SDK_INT >= 24) {
            context.createDeviceProtectedStorageContext()
        } else {
            context
        }
        try {
            targetContext.startForegroundService(Intent(context, TrackerService::class.java))
        } catch (_: Exception) {
            try {
                context.startForegroundService(Intent(context, TrackerService::class.java))
            } catch (_: Exception) {}
        }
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

    private var coordX = FloatArray(0)
    private var coordY = FloatArray(0)
    private var coordCount = 0
    private val barRect = RectF()
    private val boxRect = RectF()
    private val linePath = Path()
    private val fillPath = Path()

    private var slotWidthPx: Float = dp(56f)
    private var chartLeftPx: Float = dp(16f)
    private var touchOriginX = 0f
    private var touchOriginY = 0f
    private var horizontalScrollHandedOff = false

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

    private fun sameValues(a: List<ChartPoint>, b: List<ChartPoint>): Boolean {
        if (a.size != b.size) return false
        for (i in a.indices) {
            if (a[i].label != b[i].label || a[i].valueMs != b[i].valueMs) return false
        }
        return true
    }

    fun setData(pts: List<ChartPoint>, chartMode: String) {
        val valuesSame = sameValues(pts, points)
        val detailsSame = valuesSame && pts.indices.all { pts[it].detail == points[it].detail }
        if (detailsSame && chartMode == mode) return
        points = pts
        mode = chartMode
        if (pts.isEmpty()) {
            selectedIndex = -1
        } else if (selectedIndex !in pts.indices) {
            selectedIndex = pts.size - 1
        }
        if (!valuesSame) {
            val availW = (resources.displayMetrics.widthPixels - dp(64f)).coerceAtLeast(dp(240f))
            slotWidthPx = if (pts.isEmpty()) dp(52f) else maxOf(dp(52f), availW / pts.size)
            requestLayout()
        }
        invalidate()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val totalW = (chartLeftPx * 2f + points.size * slotWidthPx).toInt()
        val desiredH = dp(215f).toInt()
        val specW = MeasureSpec.getSize(widthMeasureSpec).coerceAtLeast(0)
        setMeasuredDimension(maxOf(totalW, specW), desiredH)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                touchOriginX = event.x
                touchOriginY = event.y
                horizontalScrollHandedOff = false
                parent?.requestDisallowInterceptTouchEvent(true)
                selectAtX(event.x)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                val dx = Math.abs(event.x - touchOriginX)
                val dy = Math.abs(event.y - touchOriginY)
                if (!horizontalScrollHandedOff && dx > dp(16f) && dx > dy * 1.35f) {
                    horizontalScrollHandedOff = true
                    parent?.requestDisallowInterceptTouchEvent(false)
                    return false
                }
                if (!horizontalScrollHandedOff) {
                    selectAtX(event.x)
                    return true
                }
                return false
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                horizontalScrollHandedOff = false
                parent?.requestDisallowInterceptTouchEvent(false)
            }
        }
        return super.onTouchEvent(event)
    }

    private fun selectAtX(x: Float) {
        if (points.isEmpty()) return
        val idx = ((x - chartLeftPx) / slotWidthPx).toInt()
        if (idx in points.indices && selectedIndex != idx) {
            selectedIndex = idx
            invalidate()
        }
    }

    private fun ensureCoordCapacity(size: Int) {
        if (coordX.size < size) {
            coordX = FloatArray(size)
            coordY = FloatArray(size)
        }
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0 || points.isEmpty()) return

        val topPad = dp(36f)
        val bottomPad = dp(34f)
        val chartH = (height - topPad - bottomPad).coerceAtLeast(dp(40f))
        val maxVal = maxOf(points.maxOf { it.valueMs }, 1L).toFloat()

        for (i in 0..3) {
            val y = topPad + chartH * (i / 3f)
            canvas.drawLine(chartLeftPx, y, width - chartLeftPx, y, gridPaint)
        }

        ensureCoordCapacity(points.size)
        coordCount = points.size
        for (i in points.indices) {
            val cx = chartLeftPx + i * slotWidthPx + slotWidthPx / 2f
            val ratio = (points[i].valueMs / maxVal).coerceIn(0f, 1f)
            val cy = topPad + chartH * (1f - ratio)
            coordX[i] = cx
            coordY[i] = cy

            if (mode == "bar") {
                val bw = minOf(slotWidthPx * 0.56f, dp(26f))
                val rectTop = if (points[i].valueMs == 0L) topPad + chartH - dp(2f) else cy
                barRect.set(cx - bw / 2f, rectTop, cx + bw / 2f, topPad + chartH)
                val paint = if (i == selectedIndex) barSelectedPaint else barPaint
                canvas.drawRoundRect(barRect, dp(5f), dp(5f), paint)
            }

            canvas.drawText(points[i].label, cx, height - dp(12f), labelPaint)
        }

        if (mode == "line" && coordCount >= 2) {
            linePath.reset()
            fillPath.reset()
            linePath.moveTo(coordX[0], coordY[0])
            fillPath.moveTo(coordX[0], topPad + chartH)
            fillPath.lineTo(coordX[0], coordY[0])

            for (i in 1 until coordCount) {
                val prevX = coordX[i - 1]
                val prevY = coordY[i - 1]
                val currX = coordX[i]
                val currY = coordY[i]
                val midX = (prevX + currX) / 2f
                linePath.cubicTo(midX, prevY, midX, currY, currX, currY)
                fillPath.cubicTo(midX, prevY, midX, currY, currX, currY)
            }
            fillPath.lineTo(coordX[coordCount - 1], topPad + chartH)
            fillPath.close()

            canvas.drawPath(fillPath, fillPaint)
            canvas.drawPath(linePath, linePaint)

            for (i in 0 until coordCount) {
                val r = if (i == selectedIndex) dp(5.5f) else dp(3f)
                canvas.drawCircle(coordX[i], coordY[i], r, dotPaint)
            }
        }

        if (selectedIndex in points.indices) {
            val pt = points[selectedIndex]
            val targetX = coordX[selectedIndex]
            val text = pt.detail
            val boxW = maxOf(infoTextPaint.measureText(text) + dp(24f), dp(64f))
            val minCx = boxW / 2f + dp(6f)
            val maxCx = (width - boxW / 2f - dp(6f)).coerceAtLeast(minCx)
            val cx = targetX.coerceIn(minCx, maxCx)
            boxRect.set(cx - boxW / 2f, dp(4f), cx + boxW / 2f, dp(27f))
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
    private val oval = RectF()

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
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
        val w = MeasureSpec.getSize(widthMeasureSpec).coerceAtLeast(0)
        setMeasuredDimension(w, dp(180f).toInt())
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (width <= 0 || height <= 0) return
        val stroke = dp(16f)
        trackPaint.color = trackColor
        trackPaint.strokeWidth = stroke
        arcPaint.strokeWidth = stroke

        val radius = dp(66f)
        val cx = width / 2f
        val cy = height / 2f
        oval.set(cx - radius, cy - radius, cx + radius, cy + radius)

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
    private val oval = RectF()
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
        oval.set(pad, pad, width - pad, height - pad)
        canvas.drawOval(oval, paint)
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
    private var uiReady = false
    private var isPaused = false

    // عناصر الصفحة 1
    private lateinit var chartCard: LinearLayout
    private lateinit var ringsCard: LinearLayout
    private lateinit var chartScrollView: HorizontalScrollView
    private var pendingChartScrollListener: View.OnLayoutChangeListener? = null
    private var clearChartScrollListenerRunnable: Runnable? = null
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
    private var lastBadgeColor: Int = Int.MIN_VALUE
    private var lastHarshSignature: String = ""
    private lateinit var auditMetricsBox: LinearLayout
    private lateinit var comparisonsBox: LinearLayout
    private lateinit var extremesHeaderTv: TextView
    private lateinit var extremesBox: LinearLayout
    private lateinit var harshReportTv: TextView

    // عناصر الصفحة 3 (الإعدادات)
    private lateinit var langArBtn: Button
    private lateinit var langEnBtn: Button
    private lateinit var themeAutoBtn: Button
    private lateinit var themeLightBtn: Button
    private lateinit var themeDarkBtn: Button
    private lateinit var exportBackupBtn: Button
    private lateinit var batteryOptBtn: Button

    // شريط النقاط الثلاث السفلي
    private val dotViews = arrayOfNulls<View>(3)
    private val dotDrawables = arrayOfNulls<GradientDrawable>(3)
    private val dotLabels = arrayOfNulls<TextView>(3)

    private var currentPage = 0
    private var isAnimatingPage = false
    private var ringIndex = 0
    private var ringItems: List<RingStat> = emptyList()
    private var lastDevices = "__init__"
    private var lastChartRangeKey = ""
    private var lastAuditSignature = ""
    private var lastHarshReport = ""
    private var lastSessionLine = ""
    private var permissionDenied = false
    private var initialRefreshDone = false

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

    private val deferredRefresh = Runnable {
        if (!isPaused && !isAnimatingPage && !isDraggingPage) refresh()
    }

    private val tick = object : Runnable {
        override fun run() {
            if (!isPaused && !isAnimatingPage && !isDraggingPage) refresh()
            handler.removeCallbacks(this)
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
        val bg = (btn.background as? GradientDrawable) ?: GradientDrawable().apply {
            cornerRadius = dp(12).toFloat()
        }
        bg.cornerRadius = dp(12).toFloat()
        bg.setColor(if (active) p.accent else p.soft)
        bg.setStroke(dp(1), if (active) p.accent else p.border)
        btn.background = bg
        btn.setTextColor(if (active) Color.WHITE else p.text)
        btn.textSize = 13f
        btn.maxLines = 1
        btn.ellipsize = TextUtils.TruncateAt.END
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
        view.invalidate()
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

    private fun scheduleDeferredRefresh() {
        if (isPaused) return
        handler.removeCallbacks(deferredRefresh)
        handler.post(deferredRefresh)
    }

    private fun clearPendingChartScrollListener() {
        clearChartScrollListenerRunnable?.let { handler.removeCallbacks(it) }
        clearChartScrollListenerRunnable = null
        pendingChartScrollListener?.let {
            if (::chartView.isInitialized) chartView.removeOnLayoutChangeListener(it)
        }
        pendingChartScrollListener = null
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (!uiReady || !::pagerViewport.isInitialized) return super.dispatchTouchEvent(ev)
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
                                val p = ThemeManager.resolve(this, Store.themeMode(this))
                                updateBottomDots(p, lang)
                                if (currentPage == 1) lastAuditSignature = ""
                                scheduleDeferredRefresh()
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

                if (ev.action == MotionEvent.ACTION_CANCEL) {
                    clearPressedRecursive(pagerViewport)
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
        if (currentPage == 1) lastAuditSignature = ""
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
                scheduleDeferredRefresh()
            }
            .start()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Store.installDayStart(this)
        Store.ensureActiveTrackingStartDay(this, Store.todayStart())
        currentPage = Store.currentPage(this)
        buildAppShell()
        ensurePermissionsAndStart()
    }

    private fun buildAppShell() {
        uiReady = false
        clearPendingChartScrollListener()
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
        lastAuditSignature = ""
        lastHarshReport = ""
        lastSessionLine = ""
        lastBadgeColor = Int.MIN_VALUE
        lastHarshSignature = ""
        uiReady = true
        updateBottomDots(p, lang)
        if (!initialRefreshDone) {
            initialRefreshDone = true
            refresh()
        }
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
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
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
            background = GradientDrawable().apply { cornerRadius = dp(999).toFloat() }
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
            background = GradientDrawable().apply {
                cornerRadius = dp(12).toFloat()
                setColor(p.soft)
                setStroke(dp(2), p.accent)
            }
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
        initialRefreshDone = false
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
        initialRefreshDone = false
        buildAppShell()
    }

    private fun buildBottomDotsBar(lang: String, p: AppPalette): LinearLayout {
        dotViews.fill(null)
        dotDrawables.fill(null)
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
                val drawable = GradientDrawable().apply { shape = GradientDrawable.OVAL }
                val dot = View(this@MainActivity).apply {
                    layoutParams = LinearLayout.LayoutParams(dp(10), dp(10)).apply { bottomMargin = dp(4) }
                    background = drawable
                }
                val lbl = TextView(this@MainActivity).apply {
                    text = titles[pageIdx]
                    textSize = 11.5f
                    gravity = Gravity.CENTER
                    textAlignment = View.TEXT_ALIGNMENT_CENTER
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                }
                item.addView(dot)
                item.addView(lbl)
                dotViews[pageIdx] = dot
                dotDrawables[pageIdx] = drawable
                dotLabels[pageIdx] = lbl
                addView(item)
            }
        }
    }

    private fun updateBottomDots(p: AppPalette, lang: String) {
        val titles = listOf(Strings.pageRings(lang), Strings.pageAnalytics(lang), Strings.pageSettings(lang))
        for (i in 0..2) {
            val active = i == currentPage
            dotDrawables[i]?.setColor(if (active) p.accent else p.border)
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
        val dialog = Dialog(this, ThemeManager.dialogThemeRes(this, p.isDark))
        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = if (lang == "en") View.LAYOUT_DIRECTION_LTR else View.LAYOUT_DIRECTION_RTL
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
        dialog.window?.decorView?.layoutDirection = sheet.layoutDirection
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setGravity(Gravity.BOTTOM)
        dialog.window?.setLayout(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        dialog.show()
    }

    private fun openCategoryPicker(address: String, deviceName: String, currentCat: String) {
        val lang = Store.lang(this)
        val p = ThemeManager.resolve(this, Store.themeMode(this))
        val dialog = Dialog(this, ThemeManager.dialogThemeRes(this, p.isDark))
        val sheet = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = if (lang == "en") View.LAYOUT_DIRECTION_LTR else View.LAYOUT_DIRECTION_RTL
            setPadding(dp(20), dp(18), dp(20), dp(20))
            background = GradientDrawable().apply {
                cornerRadius = dp(24).toFloat()
                setColor(p.card)
                setStroke(dp(1), p.border)
            }
        }
        sheet.addView(tv(18f, true, p.text).apply {
            text = "${Strings.pickCategoryTitle(lang)} — $deviceName"
            setPadding(0, 0, 0, dp(4))
        })
        sheet.addView(tv(12.5f, false, p.muted).apply {
            text = Strings.categoryWarning(lang)
            setPadding(0, 0, 0, dp(10))
        })

        val forced = Store.forceCategory(this, address)
        val cats = listOf("", "headphones", "car", "speaker", "other")
        for (cat in cats) {
            val active = if (cat.isEmpty()) forced.isBlank() else forced == cat
            val label = catLabel(cat, lang)
            sheet.addView(Button(this).apply {
                text = if (active) "✓  $label" else label
                textAlignment = View.TEXT_ALIGNMENT_VIEW_START
                setPadding(dp(16), dp(13), dp(16), dp(13))
                background = GradientDrawable().apply {
                    cornerRadius = dp(14).toFloat()
                    setColor(if (active) p.accentSoft else p.soft)
                    setStroke(dp(1), if (active) p.accent else p.border)
                }
                setTextColor(if (active) p.accent else p.text)
                layoutParams = LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { bottomMargin = dp(8) }
                setOnClickListener {
                    Store.setForceCategory(this@MainActivity, address, cat)
                    lastDevices = "__init__"
                    startTracking("RECHECK")
                    refresh()
                    dialog.dismiss()
                }
            })
        }

        dialog.setContentView(sheet)
        dialog.window?.decorView?.layoutDirection = sheet.layoutDirection
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        dialog.window?.setGravity(Gravity.BOTTOM)
        dialog.window?.setLayout(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
        dialog.show()
    }

    private fun pickDate(isStart: Boolean) {
        val lang = Store.lang(this)
        val p = ThemeManager.resolve(this, Store.themeMode(this))
        val today = Store.todayStart()
        val maxEndOfToday = today + 86_400_000L - 1L
        val initialMs = minOf(if (isStart) Store.rangeStartDay(this) else Store.rangeEndDay(this), today)
        val cal = Calendar.getInstance().apply { timeInMillis = initialMs }
        DatePickerDialog(
            this,
            ThemeManager.pickerThemeRes(this, p.isDark),
            { _, year, month, dayOfMonth ->
                val picked = Calendar.getInstance().apply {
                    set(year, month, dayOfMonth, 0, 0, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis.coerceAtMost(today)
                val startMs = Store.rangeStartDay(this)
                val endMs = Store.rangeEndDay(this)
                val reqStart = if (isStart) picked else minOf(startMs, picked)
                val reqEnd = if (isStart) maxOf(picked, endMs) else picked
                val spanDays = Store.calendarDayCount(reqStart, reqEnd)
                val clampedStart = if (spanDays >= Store.MAX_RANGE_DAYS) {
                    val c = Calendar.getInstance().apply {
                        timeInMillis = reqEnd
                        add(Calendar.DAY_OF_YEAR, -(Store.MAX_RANGE_DAYS - 1))
                    }
                    Toast.makeText(this, Strings.rangeClampedNotice(lang, Store.MAX_RANGE_DAYS), Toast.LENGTH_SHORT).show()
                    c.timeInMillis
                } else reqStart
                Store.setRange(this, clampedStart, reqEnd, anchoredToToday = false)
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
        if (btGranted) startTracking() else if (uiReady) refresh()
    }

    private fun startTracking(action: String? = null) {
        if (Build.VERSION.SDK_INT >= 31 &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        ) {
            permissionDenied = true
            if (uiReady) refresh()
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
        isPaused = false
        handler.removeCallbacks(tick)
        handler.post(tick)
    }

    override fun onPause() {
        isPaused = true
        handler.removeCallbacks(tick)
        handler.removeCallbacks(deferredRefresh)
        clearPendingChartScrollListener()
        Store.flushCategoryFailures(this)
        super.onPause()
    }

    private fun fmt(ms: Long, lang: String): String {
        val safeMs = ms.coerceAtLeast(0L)
        if (safeMs < 60_000) return if (lang == "en") "${safeMs / 1000}s" else "${safeMs / 1000} ث"
        val m = safeMs / 60_000
        return if (lang == "en") "${m / 60}h ${m % 60}m" else "${m / 60} س ${m % 60} د"
    }

    private fun fmtMinutesOnly(ms: Long, lang: String): String {
        val mins = ms.coerceAtLeast(0L) / 60_000L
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
        val h = ms.coerceAtLeast(0L) / 3_600_000.0
        val unit = if (lang == "en") "h" else "س"
        return if (h < 10.0) String.format(Locale.US, "%.1f %s", h, unit) else "${h.toInt()} $unit"
    }

    private fun buildComparisonRow(title: String, currentMs: Long, prevMs: Long, lang: String): ComparisonRow {
        val curStr = fmtHoursShort(currentMs, lang)
        if (prevMs <= 0L) {
            val label = if (currentMs == 0L) {
                if (lang == "en") "— 0.0 h (no data)" else "— 0.0 س (لا بيانات)"
            } else {
                if (lang == "en") "— $curStr (prior 0)" else "— $curStr (السابق 0)"
            }
            return ComparisonRow(title, label, Color.parseColor("#64748B"))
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
            val devName = parts[1]
            val cat = parts[2]
            devicesBox.addView(Button(this).apply {
                text = if (lang == "en") "$devName — ${catLabel(cat, lang)} (Category)"
                else "$devName — ${catLabel(cat, lang)} (تغيير التصنيف)"
                stylePillButton(this, false, p)
                setOnClickListener { openCategoryPicker(address, devName, cat) }
            })
        }
    }

    private fun refresh() {
        if (!uiReady || isPaused) return
        val lang = Store.lang(this)
        val themeMode = Store.themeMode(this)
        val p = ThemeManager.resolve(this, themeMode)
        val now = System.currentTimeMillis()
        val open = Store.openStart(this)
        val today = Store.todayStart()
        val installDay = Store.installDayStart(this)

        val btDeniedNow = Build.VERSION.SDK_INT >= 31 &&
            checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED
        permissionDenied = btDeniedNow

        val baseStatus = if (btDeniedNow) {
            Strings.btPermissionDenied(lang)
        } else {
            Store.statusText(this).ifBlank { if (lang == "en") "Checking Bluetooth…" else "جارٍ التحقق من البلوتوث…" }
        }
        val sessionLine = if (open > 0) "\n${Strings.activeSession(lang)}: ${fmt(now - open, lang)}" else ""
        if (sessionLine != lastSessionLine || statusTv.text.toString() != baseStatus + lastSessionLine) {
            lastSessionLine = sessionLine
            statusTv.text = baseStatus + sessionLine
        }

        val devs = Store.devices(this)
        if (devs != lastDevices) {
            lastDevices = devs
            rebuildDevices(devs, lang, p)
        }

        val startDay = Store.rangeStartDay(this)
        val endDay = Store.rangeEndDay(this)
        val anchoredToToday = Store.isRangeAnchoredToToday(this)
        fromBtn.text = "📅 ${dateFmt.format(Date(startDay))}"
        toBtn.text = "📅 ${dateFmt.format(Date(endDay))}"
        stylePillButton(fromBtn, false, p)
        stylePillButton(toBtn, false, p)

        val chartType = Store.chartType(this)
        stylePillButton(barBtn, chartType == "bar", p)
        stylePillButton(lineBtn, chartType == "line", p)
        val viewMode = Store.viewMode(this)
        modeBtn.text = "${Strings.viewPrefix(lang)}: ${Strings.modeName(lang, viewMode)}  ▾"

        val list = Store.sessions(this, now)
        val dayCount = Store.calendarDayCount(startDay, endDay)
        val overThreshold = Store.overLimitThresholdMs()

        val points = ArrayList<ChartPoint>()
        var totalMs = 0L
        var weightedVolSum = 0L
        var weightTotal = 0L
        var volSamples = 0L
        var peakMs = -1L
        var peakLabel = "—"
        var overDays = 0
        var activeDays = 0

        var bestDayMs = Long.MAX_VALUE
        var bestDayLabel = "—"
        var worstDayMs = -1L
        var worstDayLabel = "—"

        if (viewMode == "daily" && dayCount == 1) {
            val v = Store.volumeWeighted(this, startDay)
            weightedVolSum = v[0]; weightTotal = v[1]; volSamples = v[2]
            for (h in 0..23) {
                val from = startDay + h * 3_600_000L
                val to = from + 3_600_000L
                val t = Store.total(list, from, to)
                totalMs += t
                if (t > peakMs) { peakMs = t; peakLabel = "$h:00" }
                points.add(ChartPoint("$h", t, fmtMinutesOnly(t, lang)))
            }
            val dayEff = Store.effectiveDayMs(this, list, startDay, now)
            if (dayEff > 0L) activeDays++
            if (dayEff >= overThreshold) overDays++
        } else if (dayCount <= 90) {
            val cal = Calendar.getInstance().apply { timeInMillis = startDay }
            for (i in 0 until dayCount) {
                val dStart = cal.timeInMillis
                cal.add(Calendar.DAY_OF_YEAR, 1)
                val dEnd = cal.timeInMillis
                val t = Store.total(list, dStart, dEnd)
                val v = Store.volumeWeighted(this, dStart)
                val dayEff = Store.effectiveDayMs(this, list, dStart, now)
                totalMs += t
                weightedVolSum += v[0]; weightTotal += v[1]; volSamples += v[2]
                if (dayEff > 0L) activeDays++
                if (dayEff >= overThreshold) overDays++
                val lbl = shortDayFmt.format(Date(dStart))
                if (t > peakMs) { peakMs = t; peakLabel = lbl }
                if (dStart != today && dayEff > 0L) {
                    if (dayEff < bestDayMs) { bestDayMs = dayEff; bestDayLabel = lbl }
                    if (dayEff > worstDayMs) { worstDayMs = dayEff; worstDayLabel = lbl }
                }
                points.add(ChartPoint(lbl, t, fmtMinutesOnly(t, lang)))
            }
        } else {
            val cal = Calendar.getInstance().apply { timeInMillis = startDay }
            for (i in 0 until dayCount) {
                val dStart = cal.timeInMillis
                val v = Store.volumeWeighted(this, dStart)
                val dayEff = Store.effectiveDayMs(this, list, dStart, now)
                weightedVolSum += v[0]; weightTotal += v[1]; volSamples += v[2]
                if (dayEff > 0L) activeDays++
                if (dayEff >= overThreshold) overDays++
                val lbl = shortDayFmt.format(Date(dStart))
                if (dStart != today && dayEff > 0L) {
                    if (dayEff < bestDayMs) { bestDayMs = dayEff; bestDayLabel = lbl }
                    if (dayEff > worstDayMs) { worstDayMs = dayEff; worstDayLabel = lbl }
                }
                cal.add(Calendar.DAY_OF_YEAR, 1)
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
            clearPendingChartScrollListener()
            val listener = object : View.OnLayoutChangeListener {
                override fun onLayoutChange(
                    v: View, left: Int, top: Int, right: Int, bottom: Int,
                    oldLeft: Int, oldTop: Int, oldRight: Int, oldBottom: Int
                ) {
                    clearPendingChartScrollListener()
                    chartScrollView.scrollTo((right - left).coerceAtLeast(0), 0)
                }
            }
            pendingChartScrollListener = listener
            chartView.addOnLayoutChangeListener(listener)
            chartView.post {
                if (!isPaused) chartScrollView.scrollTo(chartView.width, 0)
            }
            val cleanup = Runnable {
                if (pendingChartScrollListener === listener) {
                    chartView.removeOnLayoutChangeListener(listener)
                    pendingChartScrollListener = null
                }
            }
            clearChartScrollListenerRunnable = cleanup
            handler.postDelayed(cleanup, 1_500L)
        }

        val daysSinceInstall = Store.calendarDayCount(installDay, today)
        val capHoursSinceInstall = daysSinceInstall * 24L
        val sinceInstallMs = Store.effectiveRangeMs(this, list, installDay, today, now)

        val avgRatio = (effectiveRangeMs.toFloat() / (dayCount * 86_400_000L)).coerceIn(0f, 1f)
        val totalFrac = (sinceInstallMs.toFloat() / (capHoursSinceInstall * 3_600_000L)).coerceIn(0f, 1f)
        val avgVol = if (weightTotal > 0L) (weightedVolSum / weightTotal).toInt().coerceIn(0, 100) else 0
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
                summaryValue = if (volSamples > 0L) "$avgVol% / 100%" else "— / 100%",
                fraction = volFrac,
                arcColor = volumeColor(avgVol)
            )
        )
        if (ringIndex !in ringItems.indices) ringIndex = 0
        ringGauge.setTrackColor(p.track)
        applyRing(ringItems[ringIndex])
        styleRingButtons(p)

        val targetBudgetDays = minOf(dayCount, daysSinceInstall).coerceAtLeast(1)
        val budgetStart = Calendar.getInstance().apply {
            timeInMillis = endDay
            add(Calendar.DAY_OF_YEAR, -(targetBudgetDays - 1))
        }.timeInMillis.coerceAtLeast(installDay)
        val budgetDays = Store.calendarDayCount(budgetStart, endDay).coerceAtLeast(1)
        val budgetEffectiveMs = Store.effectiveRangeMs(this, list, budgetStart, endDay, now)
        val safeBudgetMs = budgetDays * Store.safeDailyBudgetMs()
        val doseRatioPct = if (safeBudgetMs > 0L) ((budgetEffectiveMs * 100.0) / safeBudgetMs).toInt().coerceAtLeast(0) else 0
        val avgDailyMs = budgetEffectiveMs / budgetDays
        val burnHoursPerDay = avgDailyMs / 3_600_000.0

        val volPenalty = when {
            volSamples == 0L -> 0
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

        val volDelta = if (volSamples > 0L) avgVol - 60 else 0
        val volDeltaText = if (volSamples > 0L) {
            if (volDelta >= 0) "+$volDelta%" else "$volDelta%"
        } else "N/A"

        val yesterday = today - 86_400_000L
        val dayBeforeYesterday = today - 2 * 86_400_000L
        val yesterdayEff = if (yesterday >= installDay) Store.effectiveDayMs(this, list, yesterday, now) else 0L
        val dayBeforeYesterdayEff = if (dayBeforeYesterday >= installDay) Store.effectiveDayMs(this, list, dayBeforeYesterday, now) else 0L

        val curWeekStart = maxOf(today - 6 * 86_400_000L, installDay)
        val prevWeekEnd = today - 7 * 86_400_000L
        val prevWeekStart = maxOf(today - 13 * 86_400_000L, installDay)
        val curWeekEff = if (today >= curWeekStart) Store.effectiveRangeMs(this, list, curWeekStart, today, now) else 0L
        val prevWeekEff = if (prevWeekEnd >= prevWeekStart) Store.effectiveRangeMs(this, list, prevWeekStart, prevWeekEnd, now) else 0L

        val curMonthStart = maxOf(today - 29 * 86_400_000L, installDay)
        val prevMonthEnd = today - 30 * 86_400_000L
        val prevMonthStart = maxOf(today - 59 * 86_400_000L, installDay)
        val curMonthEff = if (today >= curMonthStart) Store.effectiveRangeMs(this, list, curMonthStart, today, now) else 0L
        val prevMonthEff = if (prevMonthEnd >= prevMonthStart) Store.effectiveRangeMs(this, list, prevMonthStart, prevMonthEnd, now) else 0L

        val comparisons = if (lang == "en") {
            listOf(
                buildComparisonRow("Yesterday vs Day Before", yesterdayEff, dayBeforeYesterdayEff, lang),
                buildComparisonRow("Last 7d vs Prior 7d", curWeekEff, prevWeekEff, lang),
                buildComparisonRow("Last 30d vs Prior 30d", curMonthEff, prevMonthEff, lang)
            )
        } else {
            listOf(
                buildComparisonRow("البارحة مقابل ما قبلها", yesterdayEff, dayBeforeYesterdayEff, lang),
                buildComparisonRow("آخر 7 أيام مقابل السابقة", curWeekEff, prevWeekEff, lang),
                buildComparisonRow("آخر 30 يوماً مقابل السابقة", curMonthEff, prevMonthEff, lang)
            )
        }

        val showExtremes = dayCount > 1 && bestDayMs != Long.MAX_VALUE && worstDayMs >= 0L
        val bestDayText = if (showExtremes) "$bestDayLabel (${fmt(bestDayMs, lang)})" else "—"
        val worstDayText = if (showExtremes) "$worstDayLabel (${fmt(worstDayMs, lang)})" else "—"

        val overRef = if (activeDays > 0) "$overDays/$activeDays active" else "$overDays/$dayCount"
        val overRefAr = if (activeDays > 0) "$overDays/$activeDays نشط" else "$overDays/$dayCount"

        val harshReport = if (lang == "en") {
            val volNote = if (volSamples == 0L) "No volume samples recorded."
            else if (avgVol >= 75) "Weighted volume ($avgVol%) is in the danger zone (-$volPenalty pts)."
            else "Weighted volume ($avgVol%) penalty: -$volPenalty pts."
            val doseNote = "Effective dose at $doseRatioPct% of 2h/day budget (-$dosePenalty pts)."
            "$volNote $doseNote Violations: -$violationPenalty pts."
        } else {
            val volNote = if (volSamples == 0L) "لا توجد عينات صوت مسجلة."
            else if (avgVol >= 75) "الصوت المرجّح ($avgVol%) في منطقة الخطر السمعي (خصم $volPenalty نقطة)."
            else "أثر الصوت المرجّح ($avgVol%): خصم $volPenalty نقطة."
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
            overDaysText = if (lang == "en") overRef else overRefAr,
            comparisons = comparisons,
            showExtremes = showExtremes,
            bestDayText = bestDayText,
            worstDayText = worstDayText,
            harshReport = harshReport
        )

        if (currentPage == 1) {
            renderAuditPage(analytics, p, lang)
        }
        if (currentPage == 2) {
            renderSettingsPage(p, themeMode, lang)
        }
        updateBottomDots(p, lang)
    }

    private fun renderAuditPage(a: AnalyticsSummary, p: AppPalette, lang: String) {
        val sig = "$lang|${p.isDark}|${p.soft}|${p.border}|${a.safetyScore}|${a.verdictCode}|" +
            "${a.activeRatioText}|${a.doseRatioText}|${a.volDeltaText}|${a.avgDailyText}|${a.burnRateText}|" +
            "${a.peakLabel}|${a.overDaysText}|${a.comparisons}|${a.showExtremes}|${a.bestDayText}|${a.worstDayText}"

        val prefix = if (lang == "en") "AUDIT" else "تقييم"
        scoreTv.text = "$prefix ${a.safetyScore}/100"
        scoreTv.setTextColor(a.verdictColor)

        verdictBadgeTv.text = a.verdictCode
        verdictBadgeTv.setTextColor(Color.WHITE)
        if (a.verdictColor != lastBadgeColor) {
            lastBadgeColor = a.verdictColor
            (verdictBadgeTv.background as? GradientDrawable)?.setColor(a.verdictColor)
        }

        if (sig != lastAuditSignature) {
            lastAuditSignature = sig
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
        }

        if (a.harshReport != lastHarshReport) {
            lastHarshReport = a.harshReport
            harshReportTv.text = a.harshReport
        }
        val harshSig = "${p.isDark}|${p.soft}|${a.verdictColor}"
        if (harshSig != lastHarshSignature) {
            lastHarshSignature = harshSig
            (harshReportTv.background as? GradientDrawable)?.apply {
                setColor(p.soft)
                setStroke(dp(2), a.verdictColor)
            }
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
