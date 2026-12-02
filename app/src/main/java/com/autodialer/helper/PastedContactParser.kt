package com.autodialer.helper

/**
 * Parses copied contact lists from spreadsheet cells, CSV-like rows and WhatsApp text.
 * The result is intentionally a preview: users can remove entries before importing.
 */
object PastedContactParser {
    data class Entry(val name: String, val phone: String)

    private val phonePattern = Regex("(?<!\\d)\\+?\\d[\\d\\s().-]{6,}\\d(?!\\d)")
    private val headerWords = setOf("name", "phone", "mobile", "mobile number", "number", "contact", "contact name")

    fun parse(raw: String): List<Entry> {
        val result = mutableListOf<Entry>()
        val seen = mutableSetOf<String>()
        var pendingName = ""

        fun add(name: String, phone: String) {
            val digits = phone.filter(Char::isDigit)
            if (digits.length !in 7..15 || !seen.add(digits)) return
            result.add(Entry(name.trim().trim(',', ':', '|', ';').ifBlank { "Unknown" }, phone.trim()))
        }

        raw.lineSequence().forEach { original ->
            val line = original.trim()
            if (line.isBlank()) return@forEach
            if (line.lowercase().trimEnd(':') in headerWords) return@forEach

            // Spreadsheet paste normally separates cells with tabs.
            val cells = line.split('\t')
            val cellPhone = cells.firstNotNullOfOrNull { cell ->
                phonePattern.find(cell)?.value?.takeIf { it.filter(Char::isDigit).length in 7..15 }
            }
            if (cellPhone != null && cells.size > 1) {
                val name = cells.filterNot { phonePattern.containsMatchIn(it) }
                    .joinToString(" ").trim().trim(',', ':', '|', ';')
                add(name, cellPhone)
                pendingName = ""
                return@forEach
            }

            val match = phonePattern.find(line)
            if (match != null) {
                val phone = match.value.trim()
                val nameOnLine = (line.removeRange(match.range)).trim().trim(',', ':', '|', ';', '-', ' ')
                val name = when {
                    nameOnLine.isNotBlank() -> nameOnLine
                    pendingName.isNotBlank() -> pendingName
                    else -> "Unknown"
                }
                add(name, phone)
                pendingName = ""
            } else if (line.length <= 80 && line.none(Char::isDigit)) {
                // WhatsApp contact lists often put the name on one line and number below it.
                pendingName = line.trimEnd(':').trim()
            }
        }
        return result
    }
}
