package com.szmughal.jobcopilot

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

class MainActivity : AppCompatActivity() {

    private lateinit var store: ApplicationStore

    private lateinit var tvOverlayStatus: TextView
    private lateinit var tvAccessibilityStatus: TextView
    private lateinit var etGeminiKey: EditText
    private lateinit var tvTrackerHeader: TextView
    private lateinit var tvTrackerList: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        store = ApplicationStore(this)

        tvOverlayStatus = findViewById(R.id.tv_overlay_status)
        tvAccessibilityStatus = findViewById(R.id.tv_accessibility_status)
        etGeminiKey = findViewById(R.id.et_gemini_key)
        tvTrackerHeader = findViewById(R.id.tv_tracker_header)
        tvTrackerList = findViewById(R.id.tv_tracker_list)

        etGeminiKey.setText(store.getGeminiApiKey())

        findViewById<Button>(R.id.btn_grant_overlay).setOnClickListener {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }

        findViewById<Button>(R.id.btn_grant_accessibility).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        findViewById<Button>(R.id.btn_start_floating).setOnClickListener {
            if (!Settings.canDrawOverlays(this)) {
                Toast.makeText(this, "Grant 'Draw Over Other Apps' permission first", Toast.LENGTH_LONG).show()
                startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:$packageName")
                    )
                )
                return@setOnClickListener
            }
            val intent = Intent(this, FloatingCopilotService::class.java)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                ContextCompat.startForegroundService(this, intent)
            } else {
                startService(intent)
            }
            Toast.makeText(this, "Floating SZ Icon active — open LinkedIn or Indeed!", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btn_stop_floating).setOnClickListener {
            stopService(Intent(this, FloatingCopilotService::class.java))
            Toast.makeText(this, "Floating icon hidden", Toast.LENGTH_SHORT).show()
        }

        findViewById<Button>(R.id.btn_open_linkedin).setOnClickListener {
            openAppOrUrl(
                JobFormAccessibilityService.LINKEDIN_PKG,
                "https://www.linkedin.com/jobs/search/?keywords=IT%20Manager%20OR%20IT%20Infrastructure%20Manager%20OR%20Odoo"
            )
        }

        findViewById<Button>(R.id.btn_open_indeed).setOnClickListener {
            openAppOrUrl(
                JobFormAccessibilityService.INDEED_PKG,
                "https://www.indeed.com/jobs?q=IT+Manager+OR+Infrastructure+Manager+OR+Odoo"
            )
        }

        findViewById<Button>(R.id.btn_download_cv).setOnClickListener {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(ProfileData.RESUME_PDF_URL)))
        }

        findViewById<Button>(R.id.btn_save_key).setOnClickListener {
            store.saveGeminiApiKey(etGeminiKey.text.toString())
            Toast.makeText(this, "Gemini API Key saved ✓", Toast.LENGTH_SHORT).show()
        }
    }

    override fun onResume() {
        super.onResume()
        refreshStatusAndTracker()
    }

    private fun refreshStatusAndTracker() {
        val overlayOk = Settings.canDrawOverlays(this)
        val accOk = JobFormAccessibilityService.instance != null

        tvOverlayStatus.text = if (overlayOk) {
            "Floating Icon Overlay: ✓ GRANTED"
        } else {
            "Floating Icon Overlay: ✕ NOT GRANTED (Tap below)"
        }
        tvOverlayStatus.setTextColor(
            ContextCompat.getColor(this, if (overlayOk) R.color.signal else R.color.danger)
        )

        tvAccessibilityStatus.text = if (accOk) {
            "LinkedIn/Indeed Form Reader: ✓ ACTIVE"
        } else {
            "LinkedIn/Indeed Form Reader: ✕ INACTIVE (Enable in Accessibility)"
        }
        tvAccessibilityStatus.setTextColor(
            ContextCompat.getColor(this, if (accOk) R.color.signal else R.color.danger)
        )

        val apps = store.getApplications()
        tvTrackerHeader.text = "04 // APPLIED JOBS TRACKER (${apps.size})"
        if (apps.isEmpty()) {
            tvTrackerList.text = "No applications logged yet. Tap 'Log Applied ✓' inside the floating SZ bubble after submitting on LinkedIn or Indeed."
        } else {
            tvTrackerList.text = apps.joinToString("\n\n") { j ->
                "• [${j.source}] ${j.title}\n  Match: ${j.matchScore}% · ${j.timestamp}"
            }
        }
    }

    private fun openAppOrUrl(packageName: String, fallbackUrl: String) {
        val launch = packageManager.getLaunchIntentForPackage(packageName)
        if (launch != null) {
            startActivity(launch)
        } else {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(fallbackUrl)))
        }
    }
}
