package com.szmughal.jobcopilot

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AppliedJob(
    val source: String,
    val title: String,
    val matchScore: Int,
    val timestamp: String
)

class ApplicationStore(context: Context) {
    private val prefs = context.getSharedPreferences("saad_job_copilot_prefs", Context.MODE_PRIVATE)

    fun saveGeminiApiKey(key: String) {
        prefs.edit().putString("gemini_api_key", key.trim()).apply()
    }

    fun getGeminiApiKey(): String = prefs.getString("gemini_api_key", "") ?: ""

    fun logApplication(source: String, title: String, matchScore: Int) {
        val list = getApplications().toMutableList()
        val ts = SimpleDateFormat("dd MMM · HH:mm", Locale.getDefault()).format(Date())
        list.add(0, AppliedJob(source, title.take(90), matchScore, ts))
        val arr = JSONArray()
        list.take(100).forEach { job ->
            arr.put(
                JSONObject().apply {
                    put("source", job.source)
                    put("title", job.title)
                    put("matchScore", job.matchScore)
                    put("timestamp", job.timestamp)
                }
            )
        }
        prefs.edit().putString("applied_jobs", arr.toString()).apply()
    }

    fun getApplications(): List<AppliedJob> {
        val raw = prefs.getString("applied_jobs", null) ?: return emptyList()
        return try {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val obj = arr.getJSONObject(i)
                AppliedJob(
                    source = obj.optString("source", "Job"),
                    title = obj.optString("title", "Role"),
                    matchScore = obj.optInt("matchScore", 0),
                    timestamp = obj.optString("timestamp", "")
                )
            }
        } catch (_: Exception) {
            emptyList()
        }
    }
}
