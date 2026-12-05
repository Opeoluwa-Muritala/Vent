package app.vent

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CsvAttendeeImportTest {
    @Test fun columnMappingPreservesQuotedNamesAndReportsInvalidRowsAndDuplicates() {
        val review = reviewCsvAttendees("Email,Team,Full name\na@example.com,Engineering,\"Smith, Avery\"\na@example.com,Engineering,Avery\ninvalid,Team,Other", 2, 0, 1)
        assertEquals(1, review.items.size)
        assertEquals("Smith, Avery", review.items.single().name)
        assertEquals("Engineering", review.items.single().group)
        assertEquals(1, review.duplicates)
        assertEquals(1, review.errors.size)
    }

    @Test fun malformedCsvIsRejectedRatherThanPartiallyImported() {
        val review = reviewCsvAttendees("Name,Email\n\"Missing quote,a@example.com", 0, 1)
        assertTrue(review.items.isEmpty())
        assertTrue(review.errors.isNotEmpty())
    }
}
