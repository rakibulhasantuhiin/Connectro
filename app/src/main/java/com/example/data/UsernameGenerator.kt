package com.example.data

import kotlin.random.Random

object UsernameGenerator {
    private val allowedRegex = Regex("^[a-z0-9_]{3,30}$")

    fun normalize(input: String): String {
        return input.lowercase()
            .replace(" ", "_")
            .replace(Regex("[^a-z0-9_]"), "")
            .take(30)
    }

    fun validate(username: String): String? {
        if (username.length < 3) return "Username must be at least 3 characters."
        if (username.length > 30) return "Username must be 30 characters or less."
        if (username.any { it.isUpperCase() }) return "Usernames must be lowercase only."
        if (username.contains(' ')) return "Usernames cannot contain spaces."
        if (!allowedRegex.matches(username)) {
            return "Only lowercase letters (a-z), numbers (0-9), and underscores (_) are allowed."
        }
        return null
    }

    fun generateSuggestions(displayName: String?, seedUid: String = ""): List<String> {
        val raw = (displayName ?: "connectro_user").trim()
        val parts = raw.lowercase()
            .replace(Regex("[^a-z0-9\\s]"), "")
            .split(Regex("\\s+"))
            .filter { it.isNotBlank() }

        val first = parts.firstOrNull()?.take(12)?.ifBlank { "user" } ?: "user"
        val last = parts.drop(1).firstOrNull()?.take(12)
        val joined = parts.joinToString("").take(18).ifBlank { "connectro_user" }
        val underscored = parts.joinToString("_").take(20).ifBlank { "connectro_user" }
        val uidSuffix = seedUid.lowercase().replace(Regex("[^a-z0-9]"), "").take(3).ifBlank { "01" }

        val candidates = linkedSetOf<String>()
        if (underscored.length >= 3) candidates.add(underscored)
        if (joined.length >= 3) candidates.add(joined)
        if (last != null) {
            candidates.add("${first}_${last}_1")
            candidates.add("${first.take(1)}_${last}")
            candidates.add("${last}_${first}")
        }
        candidates.add("${first}_${Random.nextInt(10, 99)}")
        candidates.add("${underscored}_${Random.nextInt(100, 999)}")
        candidates.add("real_${first}_${uidSuffix}")
        candidates.add("${first}_connect")
        candidates.add("its_${underscored}".take(26))
        candidates.add("${first}_${Random.nextInt(1000, 9999)}")

        return candidates
            .map { normalize(it) }
            .filter { validate(it) == null }
            .distinct()
            .take(8)
    }

    val MONTH_NAMES = listOf(
        "January", "February", "March", "April", "May", "June",
        "July", "August", "September", "October", "November", "December"
    )

    fun maxDaysInMonth(month: Int, year: Int): Int = when (month) {
        1, 3, 5, 7, 8, 10, 12 -> 31
        4, 6, 9, 11 -> 30
        2 -> {
            val isLeap = (year % 4 == 0 && year % 100 != 0) || (year % 400 == 0)
            if (isLeap) 29 else 28
        }
        else -> 31
    }

    fun validateBirthDate(day: Int, month: Int, year: Int): String? {
        if (year !in 1900..2025) return "Enter a valid birth year (1900–2025)."
        if (month !in 1..12) return "Select a valid birth month (1–12)."
        val maxDay = maxDaysInMonth(month, year)
        if (day !in 1..maxDay) {
            return "${MONTH_NAMES[month - 1]} $year has at most $maxDay days."
        }
        return null
    }
}
