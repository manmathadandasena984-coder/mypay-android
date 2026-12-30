package com.mypay.app.data

import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PasswordHasherTest {
    @Test
    fun verifiesOnlyMatchingPasswordAndSalt() {
        val password = "correct-horse-battery".toCharArray()
        val salt = ByteArray(16) { it.toByte() }
        val hash = PasswordHasher.hash(password, salt)

        assertTrue(PasswordHasher.verify(password, salt, hash))
        assertFalse(PasswordHasher.verify("wrong-password".toCharArray(), salt, hash))
        assertFalse(PasswordHasher.verify(password, ByteArray(16) { (it + 1).toByte() }, hash))
    }

    @Test
    fun storesDerivedHashNotPassword() {
        val password = "not-stored-as-plain-text".toCharArray()
        val hash = PasswordHasher.hash(password, ByteArray(16))

        assertNotEquals(String(password), hash)
    }
}
