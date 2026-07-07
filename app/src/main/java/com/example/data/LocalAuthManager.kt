package com.example.data

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class LocalAuthManager(private val context: Context) {
    private val prefs = context.getSharedPreferences("lyra_auth_prefs", Context.MODE_PRIVATE)
    private val TAG = "LocalAuthManager"

    init {
        // Automatically boot up NetworkService configuration
        NetworkService.init(context)
    }

    // Register a new user via secure REST APIs
    suspend fun register(email: String, name: String, pword: String): Boolean = withContext(Dispatchers.IO) {
        val normalizedEmail = email.lowercase().trim()
        try {
            val response = NetworkService.api.register(
                RegisterRequest(
                    email = normalizedEmail,
                    name = name.trim(),
                    password = pword
                )
            )
            Log.d(TAG, "Registration successful: ${response.message}")
            return@withContext true
        } catch (e: Exception) {
            Log.e(TAG, "Registration failed: ${e.message}")
            return@withContext false
        }
    }

    // Login user via secure REST APIs and retrieve a real cryptographic JWT token
    suspend fun login(email: String, pword: String): String? = withContext(Dispatchers.IO) {
        val normalizedEmail = email.lowercase().trim()
        try {
            val response = NetworkService.api.login(
                LoginRequest(
                    email = normalizedEmail,
                    password = pword
                )
            )
            val token = response.token
            
            // Save token and user details to preferences
            prefs.edit().apply {
                putString("session_token", token)
                putString("session_user_id", response.user.id)
                putString("session_user_email", response.user.email)
                putString("session_user_name", response.user.name)
                putString("session_user_avatar", response.user.avatarUrl)
                apply()
            }

            // Sync auth token with API interceptor
            NetworkService.setAuthToken(token)

            // Connect real-time collaboration WebSocket
            NetworkService.connectSocket()

            Log.d(TAG, "Login successful. Welcome ${response.user.name}")
            return@withContext token
        } catch (e: Exception) {
            Log.e(TAG, "Login failed: ${e.message}")
            return@withContext null
        }
    }

    // Retrieve active session user email
    fun getActiveUserEmail(): String? {
        return prefs.getString("session_user_email", null)
    }

    // Retrieve active session user name
    fun getActiveUserName(): String? {
        return prefs.getString("session_user_name", "User")
    }

    // Retrieve active session user ID
    fun getActiveUserId(): String? {
        return prefs.getString("session_user_id", null)
    }

    // Retrieve current session JWT token
    fun getSessionToken(): String? {
        return prefs.getString("session_token", null)
    }

    // Check if there is a valid active session
    fun isLoggedIn(): Boolean {
        val token = prefs.getString("session_token", null)
        if (token != null) {
            NetworkService.setAuthToken(token)
            return true
        }
        return false
    }

    // Logs out the active user session and disconnects Socket
    fun logout() {
        prefs.edit().apply {
            remove("session_token")
            remove("session_user_id")
            remove("session_user_email")
            remove("session_user_name")
            remove("session_user_avatar")
            apply()
        }
        NetworkService.setAuthToken(null)
        NetworkService.disconnectSocket()
        Log.d(TAG, "Session cleared and Socket.IO disconnected.")
    }
}
