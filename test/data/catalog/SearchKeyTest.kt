package com.dingoiptv.tv.data.catalog

import org.junit.Assert.assertEquals
import org.junit.Test

class SearchKeyTest {
    @Test fun accentsAndCaseDoNotMatter() {
        assertEquals("pelicula accion", searchKey("  PELÍCULA   Acción "))
        assertEquals("nino", searchKey("Niño"))
    }

    @Test fun sqlWildcardsAreRemovedFromWhatThePersonTypes() {
        assertEquals("100 mil", searchTerm("100%_mil"))
    }
}
