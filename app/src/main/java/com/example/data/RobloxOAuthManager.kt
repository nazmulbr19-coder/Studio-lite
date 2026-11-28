package com.example.data

import android.net.Uri
import android.util.Base64
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/**
 * Implements Roblox Open Cloud OAuth 2.0 Authorization Code Flow with PKCE (S256).
 * Endpoints verified against https://apis.roblox.com/oauth/v1/
 */
class RobloxOAuthManager(private val accountApi: RobloxAccountApi) {

  companion object {
    const val REDIRECT_URI = "mobilestudio://oauth/callback"
    const val AUTHORIZE_URL = "https://apis.roblox.com/oauth/v1/authorize"
    const val TOKEN_URL = "https://apis.roblox.com/oauth/v1/token"
    const val USERINFO_URL = "https://apis.roblox.com/oauth/v1/userinfo"
    const val DEFAULT_SCOPES = "openid profile universe:read universe-places:write"
  }

  private val client = OkHttpClient()

  data class PendingPkceSession(
    val clientId: String,
    val codeVerifier: String,
    val state: String,
    val authorizeUri: Uri,
  )

  fun createPkceSession(clientId: String): PendingPkceSession {
    val cleanClientId = clientId.trim()
    val verifier = generateRandomUrlSafe(64)
    val state = generateRandomUrlSafe(24)
    val challenge = sha256Base64Url(verifier)

    val uri =
      Uri.parse(AUTHORIZE_URL)
        .buildUpon()
        .appendQueryParameter("client_id", cleanClientId)
        .appendQueryParameter("redirect_uri", REDIRECT_URI)
        .appendQueryParameter("response_type", "code")
        .appendQueryParameter("scope", DEFAULT_SCOPES)
        .appendQueryParameter("code_challenge", challenge)
        .appendQueryParameter("code_challenge_method", "S256")
        .appendQueryParameter("state", state)
        .build()

    return PendingPkceSession(
      clientId = cleanClientId,
      codeVerifier = verifier,
      state = state,
      authorizeUri = uri,
    )
  }

  suspend fun exchangeCodeAndFetchProfile(
    callbackUri: Uri,
    session: PendingPkceSession,
  ): Result<RobloxAccountProfile> =
    withContext(Dispatchers.IO) {
      val error = callbackUri.getQueryParameter("error")
      if (!error.isNullOrBlank()) {
        val desc = callbackUri.getQueryParameter("error_description") ?: error
        return@withContext Result.failure(IOException("Roblox OAuth denied: $desc"))
      }

      val returnedState = callbackUri.getQueryParameter("state")
      if (returnedState != null && returnedState != session.state) {
        return@withContext Result.failure(SecurityException("OAuth state mismatch."))
      }

      val code = callbackUri.getQueryParameter("code")
      if (code.isNullOrBlank()) {
        return@withContext Result.failure(IllegalArgumentException("Missing authorization code in callback URI."))
      }

      try {
        val form =
          FormBody.Builder()
            .add("grant_type", "authorization_code")
            .add("client_id", session.clientId)
            .add("code", code)
            .add("code_verifier", session.codeVerifier)
            .add("redirect_uri", REDIRECT_URI)
            .build()

        val tokenReq =
          Request.Builder()
            .url(TOKEN_URL)
            .post(form)
            .build()

        val accessToken =
          client.newCall(tokenReq).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
              return@withContext Result.failure(
                IOException("Token exchange failed (HTTP ${resp.code}): $raw")
              )
            }
            JSONObject(raw).optString("access_token")
          }

        if (accessToken.isBlank()) {
          return@withContext Result.failure(IOException("Empty access_token from Roblox OAuth."))
        }

        val userInfoReq =
          Request.Builder()
            .url(USERINFO_URL)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        client.newCall(userInfoReq).execute().use { resp ->
          val raw = resp.body?.string().orEmpty()
          if (!resp.isSuccessful) {
            return@withContext Result.failure(
              IOException("UserInfo failed (HTTP ${resp.code}): $raw")
            )
          }
          val json = JSONObject(raw)
          val subId = json.optString("sub").toLongOrNull() ?: 0L
          val username = json.optString("preferred_username").ifBlank { json.optString("name", "RobloxUser") }
          val displayName = json.optString("nickname").ifBlank { json.optString("name", username) }
          val avatarUrl =
            json.optString("picture").takeIf { it.isNotBlank() }
              ?: if (subId > 0L) accountApi.fetchAvatarHeadshotPublic(subId) else null

          Result.success(
            RobloxAccountProfile(
              userId = subId,
              username = username,
              displayName = displayName,
              avatarUrl = avatarUrl,
              isVerifiedOnline = true,
              accessToken = accessToken,
              isOAuthAuthenticated = true,
            )
          )
        }
      } catch (e: Exception) {
        Result.failure(e)
      }
    }

  private fun generateRandomUrlSafe(byteCount: Int): String {
    val bytes = ByteArray(byteCount)
    SecureRandom().nextBytes(bytes)
    return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
  }

  private fun sha256Base64Url(input: String): String {
    val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.US_ASCII))
    return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
  }
}
