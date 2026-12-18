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
import android.graphics.Color
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.text.InputType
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
// التخزين الدائم (بدون أي حد زمني):
//  - sessions.csv : كل جلسة سماعة "بداية,نهاية" (سطر جديد لكل جلسة)
//  - متوسط الصوت اليومي: مجموع وعدد عيّنات لكل يوم
// ================================================================
object Store {
    private fun p(c: Context) = c.getSharedPreferences("eartime", Context.MODE_PRIVATE)
    private fun sessionsFile(c: Context) = File(c.filesDir, "sessions.csv")

    // ---- الجلسة المفتوحة ----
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
            try { sessionsFile(c).appendText("$s,$at\n") } catch (e: Exception) {}
        }
        p(c).edit().remove("open_start").remove("open_device").apply()
    }

    // نبضة حياة: لإغلاق الجلسة بشكل صحيح لو أُغلق الهاتف فجأة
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
        } catch (e: Exception) {}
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

    // ---- الصوت ----
    private val dayFmt get() = SimpleDateFormat("yyyyMMdd", Locale.US)
    fun dayKey(ms: Long): String = dayFmt.format(Date(ms))

    fun addVolume(c: Context, percent: Int) {
        val key = "vol_" + dayKey(System.currentTimeMillis())
        val cur = (p(c).getString(key, "0,0") ?: "0,0").split(",")
        val sum = (cur.getOrNull(0)?.toLongOrNull() ?: 0L) + percent
        val cnt = (cur.getOrNull(1)?.toLongOrNull() ?: 0L) + 1
        p(c).edit().putString(key, "$sum,$cnt").apply()
    }

    // يرجع [المجموع, العدد]
    fun volume(c: Context, dayStartMs: Long): LongArray {
        val cur = (p(c).getString("vol_" + dayKey(dayStartMs), "0,0") ?: "0,0").split(",")
        return longArrayOf(cur.getOrNull(0)?.toLongOrNull() ?: 0L, cur.getOrNull(1)?.toLongOrNull() ?: 0L)
    }

    // ---- حالة البلوتوث (تكتبها الخدمة وتقرؤها الشاشة) ----
    fun setStatus(c: Context, text: String, devices: String) =
        p(c).edit().putString("status_text", text).putString("devices", devices).apply()

    fun statusText(c: Context): String = p(c).getString("status_text", "") ?: ""
    fun devices(c: Context): String = p(c).getString("devices", "") ?: ""

    // تعديل يدوي لتصنيف جهاز: 1 = سماعة ، 0 = ليس سماعة ، -1 = تلقائي
    fun force(c: Context, address: String): Int = p(c).getInt("force_$address", -1)
    fun setForce(c: Context, address: String, v: Int) = p(c).edit().putInt("force_$address", v).apply()

    fun periodDays(c: Context): Int = p(c).getInt("period_days", 7)
    fun setPeriodDays(c: Context, d: Int) = p(c).edit().putInt("period_days", d).apply()
}

// ================================================================
// تصنيف الأجهزة: سماعة / سيارة / هاتف / كمبيوتر / مكبر صوت / أخرى
// ================================================================
fun categoryOf(c: Context, d: BluetoothDevice): String {
    val f = Store.force(c, d.address)
    if (f == 1) return "headphones"
    if (f == 0) return "other"
    val bc: BluetoothClass = try { d.bluetoothClass } catch (e: SecurityException) { null } ?: return "other"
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
// الخدمة: تعمل في الخلفية دائماً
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
        try { d.name ?: "جهاز" } catch (e: SecurityException) { "جهاز" }

    override fun onCreate() {
        super.onCreate()
        // لو كانت هناك جلسة عالقة من قبل (الهاتف أُغلق مثلاً) نغلقها عند آخر نبضة حياة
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
        } catch (e: Exception) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == "RECHECK") update() else syncExisting()
        return START_STICKY
    }

    // عند بدء الخدمة: اعرف حالة البلوتوث والأجهزة المتصلة أصلاً
    private fun syncExisting() {
        val adapter = try {
            (getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter
        } catch (e: Exception) { null }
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
                    } catch (e: SecurityException) {}
                    adapter.closeProfileProxy(profile, proxy)
                    update()
                }
                override fun onServiceDisconnected(profile: Int) {}
            }, profileId)
        } catch (e: Exception) {}
    }

    private fun headphones(): List<BluetoothDevice> =
        connected.values.filter { categoryOf(this, it) == "headphones" }

    // قياس قوة الصوت: فقط والسماعة متصلة والصوت يعمل فعلاً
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
        } catch (e: Exception) {}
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
                sb.append("🎧 سماعات متصلة (يُحسب الوقت): ")
                    .append(heads.joinToString("، ") { nameOf(it) })
            } else {
                sb.append("🔵 متصل بأجهزة ليست سماعات (لا يُحسب الوقت)")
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
        try { unregisterReceiver(receiver) } catch (e: Exception) {}
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}

// تشغيل الخدمة تلقائياً بعد إعادة تشغيل الهاتف
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        try {
            context.startForegroundService(Intent(context, TrackerService::class.java))
        } catch (e: Exception) {}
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
    private var lastDevices = "__init__"
    private val dateFmt = SimpleDateFormat("EEEE d/M/yyyy", Locale("ar"))

    private val tick = object : Runnable {
        override fun run() {
            refresh()
            handler.postDelayed(this, 2000)
        }
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun tv(size: Float, bold: Boolean = false, color: Int = Color.BLACK): TextView =
        TextView(this).apply {
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, android.graphics.Typeface.BOLD)
            textAlignment = View.TEXT_ALIGNMENT_VIEW_START
            setPadding(0, dp(6), 0, dp(6))
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(36), dp(20), dp(24))
        }
        root.addView(tv(26f, true).apply { text = "ساعات السماعة" })

        statusTv = tv(16f, color = Color.DKGRAY).also { root.addView(it) }

        root.addView(tv(13f, color = Color.GRAY).apply {
            text = "الأجهزة المتصلة الآن (اضغط على جهاز لتغيير تصنيفه إن أخطأ التطبيق):"
        })
        devicesBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(devicesBox)

        root.addView(tv(18f, true).apply { text = "اختر المدة التي تريد رؤيتها" })

        // أزرار المدد الجاهزة
        val presets = listOf(
            "يوم" to 1, "يومان" to 2, "أسبوع" to 7,
            "20 يوم" to 20, "شهر" to 30, "سنة" to 365, "الكل" to 0
        )
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        for ((label, days) in presets) {
            row.addView(Button(this).apply {
                text = label
                setOnClickListener { setPeriod(days) }
            })
        }
        root.addView(HorizontalScrollView(this).apply { addView(row) })

        // مدة مخصصة
        val custom = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        periodEt = EditText(this).apply {
            hint = "عدد الأيام"
            inputType = InputType.TYPE_CLASS_NUMBER
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        }
        custom.addView(periodEt)
        custom.addView(Button(this).apply {
            text = "عرض"
            setOnClickListener {
                val n = periodEt.text.toString().trim().toIntOrNull()
                if (n != null && n > 0) setPeriod(n)
            }
        })
        root.addView(custom)

        periodTv = tv(16f, true, Color.parseColor("#0B6E4F")).also { root.addView(it) }
        summaryTv = tv(20f, true).also { root.addView(it) }
        listTv = tv(15f).also {
            it.setLineSpacing(dp(6).toFloat(), 1f)
            root.addView(it)
        }
        root.addView(tv(12f, color = Color.GRAY).apply {
            text = "ملاحظات: الوقت المحسوب هو مدة اتصال السماعة بالهاتف وليس وجودها الفعلي في الأذن. " +
                "قوة الصوت = مستوى صوت الوسائط في الهاتف أثناء تشغيل صوت فعلي (نسبة من 100)."
        })
        root.addView(Button(this).apply {
            text = "تفعيل التتبع"
            setOnClickListener { ensurePermissionsAndStart() }
        })

        setContentView(ScrollView(this).apply { addView(root) })
        ensurePermissionsAndStart()
    }

    private fun setPeriod(days: Int) {
        Store.setPeriodDays(this, days)
        refresh()
    }

    private fun ensurePermissionsAndStart() {
        val needed = ArrayList<String>()
        if (Build.VERSION.SDK_INT >= 31) needed.add(Manifest.permission.BLUETOOTH_CONNECT)
        if (Build.VERSION.SDK_INT >= 33) needed.add(Manifest.permission.POST_NOTIFICATIONS)
        val missing = needed.filter {
            checkSelfPermission(it) != PackageManager.PERMISSION_GRANTED
        }
        if (missing.isEmpty()) startTracking() else requestPermissions(missing.toTypedArray(), 1)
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
        } catch (e: Exception) {}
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
            devicesBox.addView(tv(14f, color = Color.GRAY).apply { text = "— لا يوجد —" })
            return
        }
        for (line in devs.split("\n")) {
            val p = line.split("|")
            if (p.size < 3) continue
            val address = p[0]
            val cat = p[2]
            devicesBox.addView(Button(this).apply {
                text = p[1] + "  —  " + catLabel(cat)
                setOnClickListener {
                    Store.setForce(this@MainActivity, address, if (cat == "headphones") 0 else 1)
                    startTracking("RECHECK")
                }
            })
        }
    }

    private fun refresh() {
        // حالة البلوتوث + الجلسة الحالية
        val open = Store.openStart(this)
        val now = System.currentTimeMillis()
        var st = Store.statusText(this).ifBlank { "جارٍ التحقق من البلوتوث…" }
        if (open > 0) st += "\nمنذ ${fmt(now - open)}"
        statusTv.text = st

        val devs = Store.devices(this)
        if (devs != lastDevices) {
            lastDevices = devs
            rebuildDevices(devs)
        }

        // إحصائيات المدة المختارة
        val list = Store.sessions(this)
        val todayCal = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        }
        val todayStart = todayCal.timeInMillis

        var days = Store.periodDays(this)
        if (days == 0) {
            val first = list.minOfOrNull { it[0] }
            days = if (first == null) 1 else {
                val fc = Calendar.getInstance().apply {
                    timeInMillis = first
                    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
                }
                Math.round((todayStart - fc.timeInMillis) / 86_400_000.0).toInt() + 1
            }
        }

        val sb = StringBuilder()
        var total = 0L
        var volSum = 0L
        var volCnt = 0L
        for (i in 0 until days) {
            val c = Calendar.getInstance().apply {
                timeInMillis = todayStart
                add(Calendar.DAY_OF_YEAR, -i)
            }
            val from = c.timeInMillis
            c.add(Calendar.DAY_OF_YEAR, 1)
            val t = Store.total(list, from, c.timeInMillis)
            val v = Store.volume(this, from)
            total += t
            volSum += v[0]
            volCnt += v[1]
            sb.append(dateFmt.format(Date(from))).append("  —  ").append(fmt(t))
            sb.append("  —  🔊 ")
            sb.append(if (v[1] > 0) "${v[0] / v[1]}%" else "—")
            sb.append("\n")
        }

        val selected = Store.periodDays(this)
        periodTv.text = if (selected == 0) "المدة: كل الأيام ($days يوم)" else "المدة: آخر $days يوم"
        val avgVol = if (volCnt > 0) "${volSum / volCnt}%" else "—"
        val summary = "الإجمالي: ${fmt(total)}\n" +
            "المتوسط اليومي: ${fmt(total / days)}\n" +
            "متوسط قوة الصوت: $avgVol"
        if (summaryTv.text.toString() != summary) summaryTv.text = summary
        val body = sb.toString().trimEnd()
        if (listTv.text.toString() != body) listTv.text = body
    }
}
