package com.szmughal.jobcopilot

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

object AiAnswerGenerator {

    suspend fun generateTailoredNote(apiKey: String, jobText: String): String = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext ProfileData.buildTailoredNote(jobText)
        }

        try {
            val endpoint = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=$apiKey"
            val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 8000
                readTimeout = 12000
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
                doOutput = true
            }

            val prompt = """
                You are Saad Zafar's executive job application assistant.
                Write a concise, high-impact 3-4 sentence application note tailored to the job snippet below, grounded strictly in Saad Zafar's real CV:
                - IT Manager at Enter and Post LLC (8+ years IT infrastructure, 99.9% uptime, Cisco Catalyst, Linux, Active Directory, Google Workspace, Symantec SEPM, SPF/DKIM/DMARC, Mega Cloud + EaseUS hybrid backups).
                - Odoo ERP (Inventory, Sales, Purchase, Manufacturing), PostgreSQL, Metabase BI, Asterisk PABX, Hikvision IP CCTV at Universal BrushWares.
                - Banking IT experience at Soneri Bank (IT Support Engineer) and Standard Chartered Bank (Resident Engineer).
                - Key Achievements: Statement Ops Python OCR-to-Excel pipeline for QuickBooks (-85% accounting time); Automated AI Lead Scraper (Claude Code, Antigravity, ChatGPT) for sales calls & Mailchimp; Meta Ads integrated with GoHighLevel CRM (live dashboard + email/SMS); 8+ live websites with On-Page/Technical SEO & AEO/GEO for LLM ranking.
                - Portfolio: ${ProfileData.PORTFOLIO_URL} | LinkedIn: ${ProfileData.LINKEDIN_URL}

                Job snippet:
                ${jobText.take(1200)}
            """.trimIndent()

            val body = JSONObject().put(
                "contents",
                JSONArray().put(
                    JSONObject().put(
                        "parts",
                        JSONArray().put(JSONObject().put("text", prompt))
                    )
                )
            )

            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body.toString()) }

            if (conn.responseCode in 200..299) {
                val respText = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
                val json = JSONObject(respText)
                val text = json.optJSONArray("candidates")
                    ?.optJSONObject(0)
                    ?.optJSONObject("content")
                    ?.optJSONArray("parts")
                    ?.optJSONObject(0)
                    ?.optString("text", "")
                    ?.trim()
                if (!text.isNullOrBlank()) {
                    return@withContext text
                }
            }
        } catch (_: Exception) {
            // Fall back cleanly to offline CV engine
        }

        ProfileData.buildTailoredNote(jobText)
    }
}
