package com.dingoiptv.tv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ProfileNamesTest {
    @Test fun cleansSpacesAndLength() {
        assertEquals("Ana María", ProfileNames.clean("  Ana   María "))
        assertEquals(ProfileNames.MAX, ProfileNames.clean("x".repeat(80)).length)
    }

    @Test fun requiresANameAndRejectsDuplicatesIgnoringCase() {
        assertNotNull(ProfileNames.check("   ", emptyList()))
        assertNotNull(ProfileNames.check("ana", listOf("Ana", "Luis")))
        assertNull(ProfileNames.check("Ana", listOf("Luis")))
    }

    @Test fun renamingKeepingTheSameNameIsAllowedWhenOthersExcludeIt() {
        assertNull(ProfileNames.check("Ana", listOf("Luis")))
    }

    @Test fun avatarIsStable() {
        assertEquals("A", ProfileNames.initial(" ana"))
        assertEquals("?", ProfileNames.initial("  "))
        assertEquals(ProfileNames.colorIndex("Ana", 5), ProfileNames.colorIndex("ana", 5))
    }
}
