package pl.rodzinnyinbox.llm

import org.junit.Assert.*
import org.junit.Test

class TaskParserTest {

    // 1. Poprawny JSON zwraca oczekiwane zadania
    @Test
    fun `valid JSON returns parsed tasks`() {
        val json = """
            {"tasks":[
              {"title":"Kup mleko","category":"ZAKUPY","priority":"PILNE","suggestedDue":null},
              {"title":"Wynieś śmieci","category":"DOM","priority":"NORMALNE","suggestedDue":null}
            ]}
        """.trimIndent()

        val result = TaskParser.parse(json, "Kup mleko, wynieś śmieci")

        assertEquals(2, result.size)
        assertEquals("Kup mleko", result[0].title)
        assertEquals("ZAKUPY", result[0].category)
        assertEquals("PILNE", result[0].priority)
        assertEquals("Wynieś śmieci", result[1].title)
        assertEquals("DOM", result[1].category)
    }

    // 2. JSON opakowany w kod-fence jest parsowany poprawnie
    @Test
    fun `JSON in code fences is stripped and parsed`() {
        val json = """
            ```json
            {"tasks":[{"title":"Umyj okna","category":"SPRZATANIE","priority":"KIEDYS","suggestedDue":null}]}
            ```
        """.trimIndent()

        val result = TaskParser.parse(json, "raw")

        assertEquals(1, result.size)
        assertEquals("Umyj okna", result[0].title)
        assertEquals("SPRZATANIE", result[0].category)
        assertEquals("KIEDYS", result[0].priority)
    }

    // 3. Nieznana kategoria jest zastępowana przez INNE
    @Test
    fun `unknown category defaults to INNE`() {
        val json = """{"tasks":[{"title":"Coś","category":"NIEZNANA_KATEGORIA","priority":"NORMALNE","suggestedDue":null}]}"""

        val result = TaskParser.parse(json, "raw")

        assertEquals(1, result.size)
        assertEquals("INNE", result[0].category)
    }

    // 4. Nieznany priorytet jest zastępowany przez NORMALNE
    @Test
    fun `unknown priority defaults to NORMALNE`() {
        val json = """{"tasks":[{"title":"Coś","category":"DOM","priority":"SUPER_PILNE","suggestedDue":null}]}"""

        val result = TaskParser.parse(json, "raw")

        assertEquals(1, result.size)
        assertEquals("NORMALNE", result[0].priority)
    }

    // 5. Pusta lista zadań zwraca fallback z oryginalnym tekstem
    @Test
    fun `empty tasks list returns fallback task with raw source`() {
        val json = """{"tasks":[]}"""
        val raw = "Tekst który nie dał żadnych zadań"

        val result = TaskParser.parse(json, raw)

        assertEquals(1, result.size)
        assertEquals(raw, result[0].title)
        assertEquals("INNE", result[0].category)
        assertEquals("NORMALNE", result[0].priority)
    }

    // 6. Całkowicie nieprawidłowy JSON zwraca fallback z oryginalnym tekstem
    @Test
    fun `completely invalid JSON returns fallback task`() {
        val json = "to nie jest json { zupełnie błędny %%"
        val raw = "Oryginalny tekst użytkownika"

        val result = TaskParser.parse(json, raw)

        assertEquals(1, result.size)
        assertEquals(raw, result[0].title)
        assertEquals("INNE", result[0].category)
        assertEquals("NORMALNE", result[0].priority)
        assertNull(result[0].suggestedDueMs)
    }
}
