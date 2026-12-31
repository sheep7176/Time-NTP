package com.sheep7747.time_ntp

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.TypedValue
import android.view.Gravity
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.concurrent.thread

class MainActivity : AppCompatActivity() {

    companion object {
        private val NTP_SERVERS = listOf(
            "ntp.aliyun.com",
            "ntp.tencent.com",
            "ntp.myhuaweicloud.com",
            "cn.pool.ntp.org"
        )
        private const val SYNC_INTERVAL_MS = 300_000L
        private const val UPDATE_MS = 15L
        private const val NTP_PORT = 123
        private const val NTP_TIMEOUT_MS = 3000
        private const val NTP_UNIX_OFFSET = 2208988800L
    }

    private lateinit var timeView: TextView
    private lateinit var statusView: TextView
    private lateinit var root: FrameLayout
    private lateinit var container: LinearLayout

    private val mainHandler = Handler(Looper.getMainLooper())
    private val running = AtomicBoolean(true)

    @Volatile private var baseNtpMillis: Long = -1L
    @Volatile private var baseElapsedMillis: Long = -1L
    @Volatile private var currentServer: String = "同步中..."

    private val formatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.getDefault()).apply {
        timeZone = TimeZone.getDefault()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        WindowCompat.setDecorFitsSystemWindows(window, false)
        hideSystemBars()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        root = FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
        }

        container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
        }

        timeView = TextView(this).apply {
            setTextColor(Color.WHITE)
            typeface = Typeface.MONOSPACE
            text = "--:--:--.---"
            gravity = Gravity.CENTER
            includeFontPadding = false
        }

        statusView = TextView(this).apply {
            setTextColor(Color.parseColor("#888888"))
            text = "正在同步 NTP..."
            gravity = Gravity.CENTER
        }

        container.addView(timeView)
        container.addView(statusView)

        root.addView(
            container,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
        )
        setContentView(root)

        root.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r - l != or - ol || b - t != ob - ot) {
                updateTextSizes(r - l, b - t)
            }
        }

        thread(name = "NTP-Sync", isDaemon = true) {
            while (running.get()) {
                val ok = syncOnce()
                if (!ok) Thread.sleep(5_000L) else Thread.sleep(SYNC_INTERVAL_MS)
            }
        }

        mainHandler.post(updateRunnable)
    }

    private fun hideSystemBars() {
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    private fun updateTextSizes(width: Int, height: Int) {
        if (width <= 0 || height <= 0) return

        val timePx = minOf(width / 14.5f, height / 4.5f)
        timeView.setTextSize(TypedValue.COMPLEX_UNIT_PX, timePx)

        val statusPx = minOf(width / 42f, height / 18f).coerceAtLeast(14f)
        statusView.setTextSize(TypedValue.COMPLEX_UNIT_PX, statusPx)

        val params = statusView.layoutParams as LinearLayout.LayoutParams
        params.topMargin = (height * 0.03f).toInt()
        statusView.layoutParams = params
    }

    private val updateRunnable = object : Runnable {
        override fun run() {
            if (!running.get()) return

            val ntpBase = baseNtpMillis
            val elapsedBase = baseElapsedMillis

            timeView.text = if (ntpBase >= 0 && elapsedBase >= 0) {
                val now = ntpBase + (SystemClock.elapsedRealtime() - elapsedBase)
                formatter.format(Date(now))
            } else {
                "--:--:--.---"
            }

            statusView.text = "NTP 源: $currentServer"

            mainHandler.postDelayed(this, UPDATE_MS)
        }
    }

    private fun syncOnce(): Boolean {
        for (server in NTP_SERVERS) {
            try {
                val ntpMillis = requestNtpTime(server)
                if (ntpMillis > 0) {
                    baseNtpMillis = ntpMillis
                    baseElapsedMillis = SystemClock.elapsedRealtime()
                    currentServer = server
                    return true
                }
            } catch (_: Exception) {
            }
        }
        currentServer = "同步失败，重试中..."
        return false
    }

    private fun requestNtpTime(server: String): Long {
        val buffer = ByteArray(48)
        buffer[0] = 0x1B.toByte()

        DatagramSocket().use { socket ->
            socket.soTimeout = NTP_TIMEOUT_MS
            val address = InetAddress.getByName(server)
            val request = DatagramPacket(buffer, buffer.size, address, NTP_PORT)
            socket.send(request)

            val response = DatagramPacket(buffer, buffer.size)
            socket.receive(response)

            val data = response.data
            val seconds = ((data[40].toLong() and 0xFF) shl 24) or
                    ((data[41].toLong() and 0xFF) shl 16) or
                    ((data[42].toLong() and 0xFF) shl 8) or
                    (data[43].toLong() and 0xFF)

            val fraction = ((data[44].toLong() and 0xFF) shl 24) or
                    ((data[45].toLong() and 0xFF) shl 16) or
                    ((data[46].toLong() and 0xFF) shl 8) or
                    (data[47].toLong() and 0xFF)

            if (seconds < NTP_UNIX_OFFSET) {
                throw IllegalStateException("Invalid NTP timestamp")
            }

            val unixSeconds = seconds - NTP_UNIX_OFFSET
            val millisPart = (fraction * 1000L) / 0x100000000L
            return unixSeconds * 1000L + millisPart
        }
    }

    override fun onDestroy() {
        running.set(false)
        mainHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}