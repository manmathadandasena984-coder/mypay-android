package com.mypay.app.security

import android.app.Activity
import android.content.Context
import androidx.credentials.CreatePasswordRequest
import androidx.credentials.CredentialManager
import androidx.credentials.GetCredentialRequest
import androidx.credentials.GetPasswordOption
import androidx.credentials.PasswordCredential

class CredentialManagerService(context: Context) {
    private val manager = CredentialManager.create(context)

    suspend fun savePassword(activity: Activity, email: String, password: String) {
        manager.createCredential(
            context = activity,
            request = CreatePasswordRequest(id = email, password = password)
        )
    }

    suspend fun requestPassword(activity: Activity): PasswordCredential {
        val response = manager.getCredential(
            context = activity,
            request = GetCredentialRequest(listOf(GetPasswordOption()))
        )
        return response.credential as? PasswordCredential
            ?: error("Credential Manager returned an unsupported credential.")
    }
}
