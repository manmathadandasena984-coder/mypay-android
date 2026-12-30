package com.mypay.app.data

/**
 * Server contract for production account flows. The local AuthRepository does not implement this
 * contract; production must supply a TLS-authenticated backend and server-issued sessions.
 */
interface AuthenticationBackend {
    suspend fun register(request: RegistrationRequest): ServerSession
    suspend fun signIn(request: SignInRequest): ServerSession
    suspend fun refresh(refreshToken: String): ServerSession
}

data class RegistrationRequest(val displayName: String, val email: String, val password: CharArray)
data class SignInRequest(val email: String, val password: CharArray)
data class ServerSession(val accessToken: String, val refreshToken: String, val expiresAtEpochMillis: Long)
