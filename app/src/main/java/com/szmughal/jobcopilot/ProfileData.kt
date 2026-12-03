package com.szmughal.jobcopilot

object ProfileData {
    const val FIRST_NAME = "Saad"
    const val LAST_NAME = "Zafar"
    const val FULL_NAME = "Saad Zafar"
    const val EMAIL = "saad.zafar060@gmail.com"
    const val PHONE = "+92-333-3415230"
    const val PHONE_DIGITS = "3333415230"
    const val CITY = "Karachi"
    const val COUNTRY = "Pakistan"
    const val LOCATION = "Karachi, Pakistan (Open to Remote / Relocation)"
    const val PORTFOLIO_URL = "https://szmughal.vercel.app"
    const val RESUME_PDF_URL = "https://szmughal.vercel.app/Saad_Zafar_Resume.pdf"
    const val LINKEDIN_URL = "https://www.linkedin.com/in/szmughal/"
    const val GITHUB_URL = "https://github.com/szmughal"
    const val CURRENT_COMPANY = "Enter and Post LLC"
    const val CURRENT_TITLE = "IT Manager (Infrastructure, Systems & Digital Operations)"
    const val TOTAL_YEARS_EXP = "8"
    const val MANAGEMENT_YEARS = "3"
    const val NOTICE_PERIOD = "30 days (negotiable)"
    const val EDUCATION = "Master of Computer Science (MCS) — University of Karachi"

    val TARGET_KEYWORDS = listOf(
        "it manager" to 22,
        "infrastructure" to 16,
        "head of it" to 20,
        "systems manager" to 16,
        "it operations" to 14,
        "odoo" to 18,
        "erp" to 12,
        "cisco" to 14,
        "network" to 10,
        "linux" to 10,
        "active directory" to 10,
        "google workspace" to 10,
        "symantec" to 10,
        "cybersecurity" to 10,
        "security" to 8,
        "backup" to 8,
        "disaster recovery" to 10,
        "python" to 10,
        "ocr" to 14,
        "automation" to 14,
        "ai" to 8,
        "postgresql" to 10,
        "metabase" to 10,
        "seo" to 8,
        "aeo" to 10,
        "geo" to 8,
        "gohighlevel" to 10,
        "remote" to 8,
        "karachi" to 8,
        "dubai" to 8,
        "uae" to 8,
        "saudi" to 8,
        "riyadh" to 8,
        "relocation" to 8
    )

    data class MatchResult(
        val score: Int,
        val matchedKeywords: List<String>,
        val verdict: String
    )

    fun scoreJobText(screenText: String): MatchResult {
        val lower = screenText.lowercase()
        var score = 20
        val matched = mutableListOf<String>()
        for ((kw, weight) in TARGET_KEYWORDS) {
            if (lower.contains(kw)) {
                score += weight
                matched.add(kw.uppercase())
            }
        }
        val clamped = score.coerceIn(15, 99)
        val verdict = when {
            clamped >= 75 -> "STRONG MATCH ($clamped%)"
            clamped >= 50 -> "GOOD MATCH ($clamped%)"
            else -> "LOW MATCH ($clamped%)"
        }
        return MatchResult(clamped, matched.take(8), verdict)
    }

    fun answerForField(hintOrLabel: String): String? {
        val q = hintOrLabel.lowercase().trim()
        if (q.isEmpty()) return null

        return when {
            q.contains("first name") -> FIRST_NAME
            q.contains("last name") || q.contains("surname") -> LAST_NAME
            q.contains("full name") || q == "name" || q.contains("your name") -> FULL_NAME
            q.contains("email") -> EMAIL
            q.contains("phone") || q.contains("mobile") || q.contains("contact number") -> PHONE
            q.contains("linkedin") -> LINKEDIN_URL
            q.contains("github") -> GITHUB_URL
            q.contains("portfolio") || q.contains("website") || q.contains("personal url") -> PORTFOLIO_URL
            q.contains("city") -> CITY
            q.contains("country") -> COUNTRY
            q.contains("location") || q.contains("address") -> LOCATION
            q.contains("current company") || q.contains("employer") -> CURRENT_COMPANY
            q.contains("current title") || q.contains("job title") || q.contains("headline") -> CURRENT_TITLE
            q.contains("notice period") || q.contains("when can you start") -> NOTICE_PERIOD
            q.contains("degree") || q.contains("education") -> EDUCATION
            q.contains("years") && (q.contains("manage") || q.contains("lead")) -> MANAGEMENT_YEARS
            q.contains("years") && (q.contains("odoo") || q.contains("erp")) -> "4"
            q.contains("years") && (q.contains("cisco") || q.contains("network") || q.contains("infra")) -> "6"
            q.contains("years") && (q.contains("python") || q.contains("ocr") || q.contains("automation")) -> "3"
            q.contains("years") && (q.contains("seo") || q.contains("wordpress")) -> "3"
            q.contains("years") || q.contains("experience") -> TOTAL_YEARS_EXP
            q.contains("relocat") || q.contains("remote") -> "Yes — open to Remote (Global/US/UK/EU) as well as On-site/Hybrid or Relocation (UAE/Saudi Arabia/Global)."
            q.contains("cover letter") || q.contains("why are you") || q.contains("summary") || q.contains("about yourself") -> buildTailoredNote("")
            else -> null
        }
    }

    fun buildTailoredNote(jobContext: String): String {
        val lower = jobContext.lowercase()
        val highlights = mutableListOf<String>()

        highlights.add("8+ years directing enterprise IT infrastructure, Cisco Catalyst networks, Linux, Active Directory, and 99.9% uptime operations across corporate and tier-1 banking environments (Standard Chartered Bank, Soneri Bank, Universal BrushWares, Enter and Post LLC).")

        if (lower.contains("odoo") || lower.contains("erp") || lower.contains("bi") || lower.contains("postgres")) {
            highlights.add("Hands-on Odoo ERP administration across Inventory, Sales, Purchase & Manufacturing modules paired with PostgreSQL and live Metabase BI dashboards.")
        }
        if (lower.contains("ocr") || lower.contains("python") || lower.contains("ai") || lower.contains("automat")) {
            highlights.add("Engineered Statement Ops (in-house Python OCR & mathematical reconciliation pipeline converting PDF bank statements into QuickBooks-ready .xlsx batches, cutting accounting entry time by 85%) plus AI lead-scraping pipelines (Claude Code, Antigravity, ChatGPT) supporting outbound sales calls and Mailchimp campaigns.")
        }
        if (lower.contains("seo") || lower.contains("web") || lower.contains("marketing") || lower.contains("crm") || lower.contains("meta")) {
            highlights.add("Built and maintain 8+ live production websites with On-Page/Technical SEO and AEO/GEO for Google and LLM ranking, plus Meta Ads to GoHighLevel CRM integration for real-time lead dashboard updates and automated email/SMS outreach.")
        }
        if (highlights.size == 1) {
            highlights.add("At Enter and Post LLC, I direct Google Workspace, Symantec SEPM endpoint security, SPF/DKIM/DMARC, Mega Cloud + EaseUS hybrid backups, and built Statement Ops (cutting accounting data-entry time by 85%).")
        }

        return buildString {
            append("Hi Hiring Team,\n\n")
            append("I'm Saad Zafar, an IT Manager with ")
            append(highlights.joinToString(" "))
            append("\n\nPortfolio: $PORTFOLIO_URL | Resume: $RESUME_PDF_URL | LinkedIn: $LINKEDIN_URL")
        }
    }
}
