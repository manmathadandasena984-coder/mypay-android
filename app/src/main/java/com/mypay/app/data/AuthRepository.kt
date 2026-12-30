package com.mypay.app.data

import java.security.SecureRandom
import java.util.UUID
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AuthRepository(private val users: UserDao) {
    suspend fun register(displayName: String, email: String, password: CharArray): UserAccount {
        val normalizedEmail = email.trim().lowercase()
        require(displayName.isNotBlank()) { "Enter your name." }
        require(EMAIL_PATTERN.matches(normalizedEmail)) { "Enter a valid email address." }
        require(password.size >= 10) { "Use a password with at least 10 characters." }
        check(users.findByEmail(normalizedEmail) == null) { "An account already exists for this email." }

        val salt = ByteArray(SALT_BYTES).also(SecureRandom()::nextBytes)
        val passwordHash = withContext(Dispatchers.Default) { PasswordHasher.hash(password, salt) }
        val account = UserAccount(
            id = UUID.randomUUID().toString(),
            email = normalizedEmail,
            displayName = displayName.trim(),
            recipientId = UUID.randomUUID().toString(),
            passwordSalt = Base64.getEncoder().encodeToString(salt),
            passwordHash = passwordHash,
            createdAt = System.currentTimeMillis()
        )
        users.insert(account)
        return account
    }

    suspend fun authenticate(email: String, password: CharArray): UserAccount? {
        val account = users.findByEmail(email.trim().lowercase()) ?: return null
        val salt = Base64.getDecoder().decode(account.passwordSalt)
        val passwordMatches = withContext(Dispatchers.Default) {
            PasswordHasher.verify(password, salt, account.passwordHash)
        }
        return account.takeIf { passwordMatches }
    }

    suspend fun findRecipient(recipientId: String): Recipient? =
        users.findByRecipientId(recipientId)?.let { Recipient(it.recipientId, it.displayName, it.email) }

    private companion object {
        const val SALT_BYTES = 16
        val EMAIL_PATTERN = Regex("^[^\\s@]+@[^\\s@]+\\.[^\\s@]+$")
    }
}

object PasswordHasher {
    private const val ITERATIONS = 210_000
    private const val KEY_LENGTH_BITS = 256

    fun hash(password: CharArray, salt: ByteArray): String {
        val spec = PBEKeySpec(password, salt, ITERATIONS, KEY_LENGTH_BITS)
        return try {
            val derived = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec).encoded
            Base64.getEncoder().encodeToString(derived)
        } finally {
            spec.clearPassword()
        }
    }

    fun verify(password: CharArray, salt: ByteArray, expectedHash: String): Boolean {
        val actual = Base64.getDecoder().decode(hash(password, salt))
        val expected = Base64.getDecoder().decode(expectedHash)
        return java.security.MessageDigest.isEqual(actual, expected)
    }
}
