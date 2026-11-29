package com.dingoiptv.tv.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectValidationTest {
    @Test fun addsHttpsWhenTheSchemeIsMissing() {
        assertEquals("https://tv.example.com:8443", ConnectValidation.normalizeServer("  tv.example.com:8443 "))
        assertEquals("https://tv.example.com", ConnectValidation.normalizeServer("https://tv.example.com"))
        assertEquals("", ConnectValidation.normalizeServer("https://"))
    }

    @Test fun acceptsAGoodForm() {
        assertFalse(ConnectValidation.check("tv.example.com", "ana", "secreto").any)
    }

    @Test fun eachFieldGetsItsOwnMessage() {
        val errors = ConnectValidation.check("", "", "")
        assertNotNull(errors.server)
        assertNotNull(errors.user)
        assertNotNull(errors.password)
    }

    @Test fun rejectsPlainHttpWithAClearMessage() {
        val errors = ConnectValidation.check("http://tv.example.com", "ana", "x")
        assertTrue(errors.server!!.contains("https://"))
        assertNull(errors.user)
    }

    @Test fun rejectsServersWithQueryOrFragment() {
        assertNotNull(ConnectValidation.check("tv.example.com?x=1", "ana", "x").server)
    }
}
