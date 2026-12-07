package app.vent

import app.vent.data.LocalAgendaDraft
import app.vent.data.LocalAgendaRow

internal fun parseLocalAgenda(contents: String): LocalAgendaDraft {
    val rows = runCatching { csvRows(contents) }.getOrElse {
        return LocalAgendaDraft("invalid", issues = listOf("Could not read the agenda file."))
    }
    val headers = rows.firstOrNull()?.map { it.trim().lowercase() }.orEmpty()
    if (headers.isEmpty()) return LocalAgendaDraft("empty", issues = listOf("The agenda file has no header row."))
    fun index(vararg names: String): Int = names.asSequence().mapNotNull { name -> headers.indexOf(name).takeIf { it >= 0 } }.firstOrNull() ?: -1
    val title = index("title", "session", "session title", "name")
    val date = index("date", "day", "session date")
    val start = index("start", "starts", "start time")
    val end = index("end", "ends", "end time")
    val opens = index("checkinopens", "check-in opens", "check in opens", "checkin open")
    val closes = index("checkincloses", "check-in closes", "check in closes", "checkin close")
    val hall = index("hall", "hall name", "room", "venue")
    val speakers = index("speakers", "speaker", "presenter")
    val issues = mutableListOf<String>()
    if (title < 0) issues += "Add a title column."
    if (date < 0) issues += "Add a date/day column."
    if (start < 0 || end < 0) issues += "Add start and end time columns."
    if (hall < 0) issues += "Add a hall column."
    val parsed = if (issues.isEmpty()) rows.drop(1).mapIndexedNotNull { offset, row ->
        fun value(position: Int) = row.getOrNull(position).orEmpty().trim()
        val item = LocalAgendaRow(value(title), value(date), value(start), value(end), if (opens >= 0) value(opens) else value(start), if (closes >= 0) value(closes) else value(end), value(hall), if (speakers >= 0) value(speakers).split(';', ',').map(String::trim).filter(String::isNotBlank) else emptyList())
        if (item.title.isBlank() || item.hall.isBlank()) {
            issues += "Row ${offset + 2}: title and hall are required."
            null
        } else item
    } else emptyList()
    val fingerprint = contents.encodeToByteArray().fold(17L) { hash, byte -> hash * 31 + byte.toLong() }
    return LocalAgendaDraft(fingerprint.toString(), parsed, issues)
}
