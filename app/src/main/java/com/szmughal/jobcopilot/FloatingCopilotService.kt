package com.szmughal.jobcopilot

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlin.math.abs

class FloatingCopilotService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var store: ApplicationStore
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    private var bubbleView: View? = null
    private var bubbleParams: WindowManager.LayoutParams? = null
    private var panelView: View? = null
    private var panelParams: WindowManager.LayoutParams? = null

    private var latestSource = "LinkedIn / Indeed"
    private var latestHeadline = "IT Manager Role"
    private var latestMatchScore = 0
    private var latestAiNote = ProfileData.buildTailoredNote("")

    override fun onCreate() {
        super.onCreate()
        windowManager = getSystemService(WINDOW_SERVICE) as WindowManager
        store = ApplicationStore(this)
        startForegroundNotification()
        showBubble()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        super.onDestroy()
        serviceScope.cancel()
        removeViewSafe(bubbleView)
        removeViewSafe(panelView)
    }

    private fun startForegroundNotification() {
        val channelId = "saad_job_copilot_overlay"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "Saad Job Copilot Floating Icon",
                NotificationManager.IMPORTANCE_LOW
            )
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }

        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE
        )

        val notification: Notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("Saad Job Copilot Active")
            .setContentText("Tap the floating SZ bubble inside LinkedIn or Indeed.")
            .setSmallIcon(android.R.drawable.ic_menu_send)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceCompat.startForeground(
                this,
                1001,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            )
        } else {
            startForeground(1001, notification)
        }
    }

    private fun overlayType(): Int =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

    private fun showBubble() {
        if (bubbleView != null) return
        val inflater = LayoutInflater.from(this)
        val view = inflater.inflate(R.layout.layout_floating_bubble, null)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = 24
            y = 320
        }

        var initialX = 0
        var initialY = 0
        var touchX = 0f
        var touchY = 0f
        var moved = false

        view.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    moved = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - touchX).toInt()
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dx) > 10 || abs(dy) > 10) moved = true
                    params.x = initialX + dx
                    params.y = initialY + dy
                    windowManager.updateViewLayout(view, params)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!moved) {
                        togglePanel()
                    }
                    true
                }
                else -> false
            }
        }

        bubbleView = view
        bubbleParams = params
        windowManager.addView(view, params)
    }

    private fun togglePanel() {
        if (panelView != null) {
            removeViewSafe(panelView)
            panelView = null
            return
        }

        val inflater = LayoutInflater.from(this)
        val view = inflater.inflate(R.layout.layout_floating_panel, null)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            overlayType(),
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.CENTER
        }

        val tvMatchBadge = view.findViewById<TextView>(R.id.tv_match_badge)
        val tvDetectedContext = view.findViewById<TextView>(R.id.tv_detected_context)
        val tvStatusLog = view.findViewById<TextView>(R.id.tv_status_log)
        val tvAiOutput = view.findViewById<TextView>(R.id.tv_ai_output)
        val btnScanAndFill = view.findViewById<Button>(R.id.btn_scan_and_fill)

        view.findViewById<TextView>(R.id.btn_minimize).setOnClickListener {
            togglePanel()
        }

        btnScanAndFill.setOnClickListener {
            val acc = JobFormAccessibilityService.instance
            if (acc == null) {
                tvMatchBadge.text = "ENABLE A11Y"
                tvStatusLog.text = "Accessibility Service is OFF. Open Saad Job Copilot -> Enable Accessibility Assistant."
                Toast.makeText(this, "Enable Accessibility Assistant in Settings", Toast.LENGTH_LONG).show()
                return@setOnClickListener
            }

            btnScanAndFill.text = "Scanning..."
            tvStatusLog.text = "Reading visible LinkedIn / Indeed window..."

            val report = acc.scanAndPreFillVisibleForm()
            btnScanAndFill.text = "Scan Job & Pre-Fill Fields"

            latestSource = report.snapshot.sourceApp
            latestHeadline = report.snapshot.headline
            val match = ProfileData.scoreJobText(report.snapshot.fullText)
            latestMatchScore = match.score

            tvMatchBadge.text = if (report.snapshot.fullText.isBlank()) "NO JOB" else match.verdict
            tvDetectedContext.text = "${report.snapshot.sourceApp}: ${report.snapshot.headline}"
            tvStatusLog.text = buildString {
                if (report.snapshot.fullText.isBlank()) {
                    append("Could not read job text. Open a LinkedIn or Indeed job screen and tap Scan again.")
                } else if (report.filledFields.isNotEmpty()) {
                    append("✓ Filled ${report.filledFields.size} field(s): ${report.filledFields.joinToString(", ")}. Review & tap Submit.")
                } else if (report.snapshot.hasApplyButton) {
                    append("Job matched! Tap 'Easy Apply / Apply' on ${report.snapshot.sourceApp}, then tap Scan again to pre-fill form fields.")
                } else {
                    append("Scanned ${report.snapshot.sourceApp} (${match.matchedKeywords.take(4).joinToString(", ").ifBlank { "general" }}). No empty text fields detected on this step — use 'Copy AI Note' or open the apply form.")
                }
            }

            tvAiOutput.text = "Generating tailored application note..."
            serviceScope.launch {
                val note = AiAnswerGenerator.generateTailoredNote(
                    store.getGeminiApiKey(),
                    report.snapshot.fullText
                )
                latestAiNote = note
                tvAiOutput.text = note
            }
        }

        view.findViewById<Button>(R.id.btn_copy_cover).setOnClickListener {
            copyToClipboard("Saad Zafar Application Note", latestAiNote)
            Toast.makeText(this, "Copied AI tailored note", Toast.LENGTH_SHORT).show()
        }

        view.findViewById<Button>(R.id.btn_log_applied).setOnClickListener {
            store.logApplication(latestSource, latestHeadline, latestMatchScore)
            Toast.makeText(this, "Logged applied job to tracker ✓", Toast.LENGTH_SHORT).show()
        }

        view.findViewById<TextView>(R.id.chip_copy_email).setOnClickListener {
            copyToClipboard("Email", ProfileData.EMAIL)
            Toast.makeText(this, "Copied ${ProfileData.EMAIL}", Toast.LENGTH_SHORT).show()
        }
        view.findViewById<TextView>(R.id.chip_copy_phone).setOnClickListener {
            copyToClipboard("Phone", ProfileData.PHONE)
            Toast.makeText(this, "Copied ${ProfileData.PHONE}", Toast.LENGTH_SHORT).show()
        }
        view.findViewById<TextView>(R.id.chip_copy_portfolio).setOnClickListener {
            copyToClipboard("Portfolio", ProfileData.PORTFOLIO_URL)
            Toast.makeText(this, "Copied ${ProfileData.PORTFOLIO_URL}", Toast.LENGTH_SHORT).show()
        }

        panelView = view
        panelParams = params
        windowManager.addView(view, params)
    }

    private fun copyToClipboard(label: String, text: String) {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(label, text))
    }

    private fun removeViewSafe(view: View?) {
        if (view != null) {
            try {
                windowManager.removeView(view)
            } catch (_: Exception) {
            }
        }
    }
}
