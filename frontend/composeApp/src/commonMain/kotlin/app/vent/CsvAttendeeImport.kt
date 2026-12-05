package app.vent

import app.vent.api.ImportEventAttendee

internal data class CsvImportReview(val items: List<ImportEventAttendee>, val errors: List<String>, val duplicates: Int)

internal fun csvRows(contents: String): List<List<String>> {
    require(contents.length <= 1_048_576) { "CSV must be at most 1 MB." }
    val rows = mutableListOf<List<String>>()
    val cells = mutableListOf<String>()
    val value = StringBuilder()
    var quoted = false
    var index = 0
    while (index < contents.length) {
        val char = contents[index]
        when {
            char == '"' && quoted && contents.getOrNull(index + 1) == '"' -> { value.append('"'); index++ }
            char == '"' -> quoted = !quoted
            char == ',' && !quoted -> { cells += value.toString().trim(); value.clear() }
            char == '\n' && !quoted -> {
                cells += value.toString().trim(); value.clear()
                if (cells.any { it.isNotBlank() }) rows += cells.toList()
                cells.clear()
                require(rows.size <= 5001) { "CSV has too many rows." }
            }
            else -> value.append(char)
        }
        index++
    }
    require(!quoted) { "CSV has an unclosed quote." }
    cells += value.toString().trim()
    if (cells.any { it.isNotBlank() }) rows += cells.toList()
    return rows
}

internal fun reviewCsvAttendees(contents: String, nameColumn: Int, emailColumn: Int, groupColumn: Int = -1): CsvImportReview {
    val rows = try { csvRows(contents) } catch (failure: IllegalArgumentException) {
        return CsvImportReview(emptyList(), listOf(failure.message ?: "Invalid CSV."), 0)
    }
    val errors = mutableListOf<String>()
    val items = linkedMapOf<String, ImportEventAttendee>()
    var duplicates = 0
    rows.drop(1).forEachIndexed { index, row ->
        val name = row.getOrNull(nameColumn).orEmpty().trim()
        val email = row.getOrNull(emailColumn).orEmpty().trim().lowercase()
        val group = row.getOrNull(groupColumn).orEmpty().trim()
        when {
            name.isBlank() || name.length > 120 || attendeeEmails(email) != setOf(email) || group.length > 120 -> errors += "Row ${index + 2}: invalid name, email or group."
            email in items -> duplicates++
            items.size >= 500 -> errors += "Row ${index + 2}: import at most 500 attendees at a time."
            else -> items[email] = ImportEventAttendee(name, email, group)
        }
    }
    return CsvImportReview(items.values.toList(), errors, duplicates)
}
