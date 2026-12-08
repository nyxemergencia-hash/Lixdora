package com.example.auth

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.util.Base64
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.BuildConfig
import com.example.model.UserProfile
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.TimeUnit

private val Context.supabaseAuthDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "lixdora_supabase_auth"
)

data class SupabaseUser(
    val id: String,
    val email: String,
    val displayName: String,
    val avatarUrl: String?
)

data class SupabaseSession(
    val accessToken: String,
    val refreshToken: String,
    val expiresAtEpochSec: Long,
    val user: SupabaseUser
)

class SupabaseAuthRepository private constructor(private val appContext: Context) {

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    private object Keys {
        val SESSION_JSON = stringPreferencesKey("supabase_session_json")
        val PKCE_VERIFIER = stringPreferencesKey("supabase_pkce_verifier")
    }

    private fun profileKey(uid: String) = stringPreferencesKey("cached_profile_$uid")

    private val _session = MutableStateFlow<SupabaseSession?>(null)
    val session: StateFlow<SupabaseSession?> = _session.asStateFlow()

    private val _isSessionInitialized = MutableStateFlow(false)
    val isSessionInitialized: StateFlow<Boolean> = _isSessionInitialized.asStateFlow()

    private val _isAuthenticating = MutableStateFlow(false)
    val isAuthenticating: StateFlow<Boolean> = _isAuthenticating.asStateFlow()

    private val _authError = MutableStateFlow<String?>(null)
    val authError: StateFlow<String?> = _authError.asStateFlow()

    init {
        repoScope.launch {
            restoreSession()
        }
    }

    private suspend fun restoreSession() {
        val storedRaw = runCatching {
            appContext.supabaseAuthDataStore.data.first()[Keys.SESSION_JSON]
        }.getOrNull()

        val parsed = storedRaw?.let { parseSessionJson(it) }
        _session.value = parsed
        _isSessionInitialized.value = true

        if (parsed != null) {
            val nowSec = System.currentTimeMillis() / 1000L
            if (parsed.expiresAtEpochSec <= nowSec + 120L && parsed.refreshToken.isNotBlank()) {
                refreshSessionInternal(parsed.refreshToken)
            } else {
                validateAndSyncUser(parsed)
            }
        }
    }

    fun observeCachedProfile(uid: String?): Flow<UserProfile?> =
        appContext.supabaseAuthDataStore.data.map { prefs ->
            if (uid.isNullOrBlank()) null
            else prefs[profileKey(uid)]?.let { decodeUserProfile(it) }
        }

    fun clearError() {
        _authError.value = null
    }

    fun startGoogleSignIn(context: Context) {
        _authError.value = null
        repoScope.launch {
            runCatching {
                val verifier = generateCodeVerifier()
                val challenge = generateCodeChallenge(verifier)
                appContext.supabaseAuthDataStore.edit { prefs ->
                    prefs[Keys.PKCE_VERIFIER] = verifier
                }

                val baseUrl = BuildConfig.SUPABASE_URL.trimEnd('/')
                val authUri = Uri.parse("$baseUrl/auth/v1/authorize").buildUpon()
                    .appendQueryParameter("provider", "google")
                    .appendQueryParameter("redirect_to", REDIRECT_URI)
                    .appendQueryParameter("code_challenge", challenge)
                    .appendQueryParameter("code_challenge_method", "s256")
                    .build()

                withContext(Dispatchers.Main) {
                    val intent = Intent(Intent.ACTION_VIEW, authUri).apply {
                        // Optional Custom Tabs styling when a supported browser handles it
                        putExtras(
                            Bundle().apply {
                                putBinder("android.support.customtabs.extra.SESSION", null)
                                putInt("android.support.customtabs.extra.TOOLBAR_COLOR", 0xFF090915.toInt())
                            }
                        )
                        if (context !is Activity) {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                    }
                    try {
                        context.startActivity(intent)
                    } catch (_: ActivityNotFoundException) {
                        _authError.value =
                            "No se encontró un navegador instalado para iniciar sesión con Google."
                    }
                }
            }.onFailure { err ->
                Log.w(TAG, "Failed to start Supabase Google OAuth", err)
                _authError.value =
                    "No se pudo abrir el inicio de sesión con Google. Intenta nuevamente."
            }
        }
    }

    fun handleDeepLinkIntent(intent: Intent?) {
        val uri = intent?.data ?: return
        if (!uri.scheme.equals(REDIRECT_SCHEME, ignoreCase = true) ||
            !uri.host.equals(REDIRECT_HOST, ignoreCase = true)
        ) {
            return
        }
        // Clear data so activity recreation doesn't replay a spent OAuth callback code
        intent.data = null
        handleAuthCallbackUri(uri)
    }

    private fun handleAuthCallbackUri(uri: Uri) {
        val params = extractCallbackParams(uri)
        val errorDesc = params["error_description"] ?: params["error"]
        if (!errorDesc.isNullOrBlank()) {
            _isAuthenticating.value = false
            _authError.value = mapOAuthErrorToSpanish(errorDesc)
            return
        }

        val authCode = params["code"]
        val fragmentAccessToken = params["access_token"]
        val fragmentRefreshToken = params["refresh_token"].orEmpty()
        val fragmentExpiresIn = params["expires_in"]?.toLongOrNull() ?: 3600L

        if (authCode.isNullOrBlank() && fragmentAccessToken.isNullOrBlank()) {
            _isAuthenticating.value = false
            _authError.value = "No se recibió la respuesta de autenticación de Google."
            return
        }

        repoScope.launch {
            _isAuthenticating.value = true
            _authError.value = null
            try {
                if (!authCode.isNullOrBlank()) {
                    val verifier = appContext.supabaseAuthDataStore.data.first()[Keys.PKCE_VERIFIER]
                    if (verifier.isNullOrBlank()) {
                        _authError.value =
                            "La sesión temporal expiró antes de regresar a Lixdora. Intenta continuar con Google otra vez."
                        return@launch
                    }
                    val exchanged = exchangePkceCode(authCode, verifier)
                    val validatedUser = fetchAuthenticatedUser(exchanged.accessToken) ?: exchanged.user
                    val finalSession = exchanged.copy(user = validatedUser)
                    persistSession(finalSession)
                    appContext.supabaseAuthDataStore.edit { it.remove(Keys.PKCE_VERIFIER) }
                    syncProfileOnLogin(finalSession)
                } else if (!fragmentAccessToken.isNullOrBlank()) {
                    val validatedUser = fetchAuthenticatedUser(fragmentAccessToken)
                        ?: throw IllegalStateException("No se pudo validar tu cuenta de Google en Supabase.")
                    val expiresAt = (System.currentTimeMillis() / 1000L) + fragmentExpiresIn
                    val finalSession = SupabaseSession(
                        accessToken = fragmentAccessToken,
                        refreshToken = fragmentRefreshToken,
                        expiresAtEpochSec = expiresAt,
                        user = validatedUser
                    )
                    persistSession(finalSession)
                    syncProfileOnLogin(finalSession)
                }
            } catch (e: Exception) {
                Log.w(TAG, "OAuth callback exchange failed", e)
                _authError.value = e.message?.takeIf { it.isNotBlank() }
                    ?: "No se pudo completar el inicio de sesión con Google."
            } finally {
                _isAuthenticating.value = false
            }
        }
    }

    private fun exchangePkceCode(authCode: String, codeVerifier: String): SupabaseSession {
        val bodyJson = JSONObject().apply {
            put("auth_code", authCode)
            put("code_verifier", codeVerifier)
        }
        val req = Request.Builder()
            .url("${BuildConfig.SUPABASE_URL.trimEnd('/')}/auth/v1/token?grant_type=pkce")
            .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
            .header("apikey", BuildConfig.SUPABASE_PUBLISHABLE_KEY)
            .header("Content-Type", "application/json")
            .build()

        httpClient.newCall(req).execute().use { resp ->
            val raw = resp.body?.string().orEmpty()
            if (!resp.isSuccessful) {
                throw IllegalStateException(parseSupabaseHttpError(raw, resp.code))
            }
            return parseTokenResponse(raw)
                ?: throw IllegalStateException("Respuesta de sesión inválida desde Supabase.")
        }
    }

    private suspend fun refreshSessionInternal(refreshToken: String) {
        runCatching {
            val bodyJson = JSONObject().apply {
                put("refresh_token", refreshToken)
            }
            val req = Request.Builder()
                .url("${BuildConfig.SUPABASE_URL.trimEnd('/')}/auth/v1/token?grant_type=refresh_token")
                .post(bodyJson.toString().toRequestBody(JSON_MEDIA_TYPE))
                .header("apikey", BuildConfig.SUPABASE_PUBLISHABLE_KEY)
                .header("Content-Type", "application/json")
                .build()

            httpClient.newCall(req).execute().use { resp ->
                val raw = resp.body?.string().orEmpty()
                if (resp.isSuccessful) {
                    val refreshed = parseTokenResponse(raw)
                    if (refreshed != null) {
                        val validatedUser = fetchAuthenticatedUser(refreshed.accessToken) ?: refreshed.user
                        val updated = refreshed.copy(user = validatedUser)
                        persistSession(updated)
                        syncProfileOnLogin(updated)
                    }
                } else if (resp.code in listOf(400, 401, 403)) {
                    clearStoredSession()
                    _authError.value = "Tu sesión expiró. Inicia sesión con Google nuevamente."
                }
            }
        }
    }

    private suspend fun validateAndSyncUser(session: SupabaseSession) {
        runCatching {
            val validatedUser = fetchAuthenticatedUser(session.accessToken)
            if (validatedUser != null) {
                val updated = session.copy(user = validatedUser)
                persistSession(updated)
                syncProfileOnLogin(updated)
            }
        }
    }

    private fun fetchAuthenticatedUser(accessToken: String): SupabaseUser? {
        val req = Request.Builder()
            .url("${BuildConfig.SUPABASE_URL.trimEnd('/')}/auth/v1/user")
            .get()
            .header("apikey", BuildConfig.SUPABASE_PUBLISHABLE_KEY)
            .header("Authorization", "Bearer $accessToken")
            .build()

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                if (resp.code == 401) {
                    throw IllegalStateException("La sesión de Supabase no es válida o expiró.")
                }
                return null
            }
            val raw = resp.body?.string().orEmpty()
            return runCatching { parseUserObject(JSONObject(raw)) }.getOrNull()
        }
    }

    private suspend fun syncProfileOnLogin(session: SupabaseSession) {
        val uid = session.user.id
        val localCached = appContext.supabaseAuthDataStore.data.first()[profileKey(uid)]
            ?.let { decodeUserProfile(it) }

        var remoteProfile = runCatching { fetchRemoteProfile(session) }.getOrNull()

        val effectiveName = remoteProfile?.displayName?.takeIf { it.isNotBlank() }
            ?: localCached?.displayName?.takeIf { it.isNotBlank() }
            ?: session.user.displayName

        val effectivePhoto = remoteProfile?.photoUrl?.takeIf { it.isNotBlank() }
            ?: localCached?.photoUrl?.takeIf { it.isNotBlank() }
            ?: session.user.avatarUrl

        val mergedProfile = UserProfile(
            id = uid,
            userId = uid,
            email = session.user.email,
            displayName = effectiveName,
            photoUrl = effectivePhoto,
            preferredAudio = localCached?.preferredAudio ?: "sub"
        )

        saveLocalProfile(mergedProfile)

        // Create/update profile row in Supabase DB if not present yet or backfill missing fields
        if (remoteProfile == null || remoteProfile.displayName.isBlank()) {
            runCatching {
                upsertRemoteProfile(
                    session = session,
                    fullName = mergedProfile.displayName,
                    avatarUrl = mergedProfile.photoUrl?.takeIf { it.startsWith("http") }
                        ?: session.user.avatarUrl
                )
            }
        }
    }

    suspend fun updateUserProfile(
        displayName: String,
        photoToken: String?,
        preferredAudio: String
    ): Result<Unit> = withContext(Dispatchers.IO) {
        val currentSession = _session.value
            ?: return@withContext Result.failure(IllegalStateException("Inicia sesión con Google para guardar tu perfil."))

        val cleanName = displayName.trim().take(80)
        if (cleanName.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("El nombre no puede estar vacío."))
        }

        val cleanPhoto = photoToken?.trim()?.take(500)?.ifBlank { null }
        val updatedProfile = UserProfile(
            id = currentSession.user.id,
            userId = currentSession.user.id,
            email = currentSession.user.email,
            displayName = cleanName,
            photoUrl = cleanPhoto,
            preferredAudio = if (preferredAudio == "lat") "lat" else "sub"
        )

        // Always persist locally first so user edits work immediately
        saveLocalProfile(updatedProfile)

        // Sync to Supabase DB /rest/v1/profiles
        val remoteUrlForDb = cleanPhoto?.takeIf {
            it.startsWith("http://") || it.startsWith("https://") || it.startsWith("preset:")
        }
        val remoteSync = runCatching {
            upsertRemoteProfile(
                session = currentSession,
                fullName = cleanName,
                avatarUrl = remoteUrlForDb
            )
        }

        if (remoteSync.isFailure) {
            Log.w(TAG, "Remote Supabase profiles upsert skipped or failed", remoteSync.exceptionOrNull())
        }
        Result.success(Unit)
    }

    private fun fetchRemoteProfile(session: SupabaseSession): UserProfile? {
        val encodedId = URLEncoder.encode(session.user.id, "UTF-8")
        val url = "${BuildConfig.SUPABASE_URL.trimEnd('/')}/rest/v1/profiles?id=eq.$encodedId&select=id,email,full_name,avatar_url&limit=1"
        val req = Request.Builder()
            .url(url)
            .get()
            .header("apikey", BuildConfig.SUPABASE_PUBLISHABLE_KEY)
            .header("Authorization", "Bearer ${session.accessToken}")
            .build()

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            val raw = resp.body?.string().orEmpty()
            val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return null
            val obj = arr.optJSONObject(0) ?: return null
            return UserProfile(
                id = obj.optString("id", session.user.id),
                userId = obj.optString("id", session.user.id),
                email = obj.optString("email", session.user.email),
                displayName = obj.optString("full_name", "").ifBlank {
                    obj.optString("name", "")
                },
                photoUrl = obj.optString("avatar_url", "").ifBlank { null }
            )
        }
    }

    private fun upsertRemoteProfile(
        session: SupabaseSession,
        fullName: String,
        avatarUrl: String?
    ) {
        val payload = JSONObject().apply {
            put("id", session.user.id)
            put("email", session.user.email)
            put("full_name", fullName)
            if (!avatarUrl.isNullOrBlank()) {
                put("avatar_url", avatarUrl)
            }
        }
        val req = Request.Builder()
            .url("${BuildConfig.SUPABASE_URL.trimEnd('/')}/rest/v1/profiles")
            .post(payload.toString().toRequestBody(JSON_MEDIA_TYPE))
            .header("apikey", BuildConfig.SUPABASE_PUBLISHABLE_KEY)
            .header("Authorization", "Bearer ${session.accessToken}")
            .header("Content-Type", "application/json")
            .header("Prefer", "resolution=merge-duplicates,return=representation")
            .build()

        httpClient.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) {
                throw IllegalStateException("Supabase DB HTTP ${resp.code}")
            }
        }
    }

    suspend fun signOut() {
        withContext(NonCancellable + Dispatchers.IO) {
            val activeToken = _session.value?.accessToken
            if (!activeToken.isNullOrBlank()) {
                runCatching {
                    val req = Request.Builder()
                        .url("${BuildConfig.SUPABASE_URL.trimEnd('/')}/auth/v1/logout")
                        .post("{}".toRequestBody(JSON_MEDIA_TYPE))
                        .header("apikey", BuildConfig.SUPABASE_PUBLISHABLE_KEY)
                        .header("Authorization", "Bearer $activeToken")
                        .build()
                    httpClient.newCall(req).execute().close()
                }
            }
            clearStoredSession()
        }
    }

    private suspend fun persistSession(session: SupabaseSession) {
        _session.value = session
        val encoded = encodeSessionJson(session)
        appContext.supabaseAuthDataStore.edit { prefs ->
            prefs[Keys.SESSION_JSON] = encoded
        }
    }

    private suspend fun clearStoredSession() {
        _session.value = null
        _authError.value = null
        appContext.supabaseAuthDataStore.edit { prefs ->
            prefs.remove(Keys.SESSION_JSON)
            prefs.remove(Keys.PKCE_VERIFIER)
        }
    }

    private suspend fun saveLocalProfile(profile: UserProfile) {
        val json = JSONObject().apply {
            put("id", profile.id)
            put("userId", profile.userId)
            put("email", profile.email)
            put("displayName", profile.displayName)
            put("photoUrl", profile.photoUrl ?: "")
            put("preferredAudio", profile.preferredAudio)
        }.toString()
        appContext.supabaseAuthDataStore.edit { prefs ->
            prefs[profileKey(profile.userId)] = json
        }
    }

    private fun decodeUserProfile(raw: String): UserProfile? = runCatching {
        val obj = JSONObject(raw)
        UserProfile(
            id = obj.optString("id"),
            userId = obj.optString("userId"),
            email = obj.optString("email"),
            displayName = obj.optString("displayName"),
            photoUrl = obj.optString("photoUrl").ifBlank { null },
            preferredAudio = obj.optString("preferredAudio", "sub")
        )
    }.getOrNull()

    private fun parseTokenResponse(raw: String): SupabaseSession? = runCatching {
        val obj = JSONObject(raw)
        val accessToken = obj.optString("access_token")
        if (accessToken.isBlank()) return null
        val refreshToken = obj.optString("refresh_token")
        val expiresIn = obj.optLong("expires_in", 3600L)
        val expiresAt = obj.optLong("expires_at", 0L).takeIf { it > 0L }
            ?: ((System.currentTimeMillis() / 1000L) + expiresIn)
        val userObj = obj.optJSONObject("user") ?: JSONObject()
        val user = parseUserObject(userObj)
        SupabaseSession(
            accessToken = accessToken,
            refreshToken = refreshToken,
            expiresAtEpochSec = expiresAt,
            user = user
        )
    }.getOrNull()

    private fun parseUserObject(obj: JSONObject): SupabaseUser {
        val id = obj.optString("id")
        val email = obj.optString("email")
        val meta = obj.optJSONObject("user_metadata")
        val fullName = meta?.optString("full_name")?.takeIf { it.isNotBlank() }
            ?: meta?.optString("name")?.takeIf { it.isNotBlank() }
            ?: email.substringBefore("@").ifBlank { "Usuario Lixdora" }
        val avatarUrl = meta?.optString("avatar_url")?.takeIf { it.isNotBlank() }
            ?: meta?.optString("picture")?.takeIf { it.isNotBlank() }
        return SupabaseUser(
            id = id,
            email = email,
            displayName = fullName.take(80),
            avatarUrl = avatarUrl?.take(500)
        )
    }

    private fun encodeSessionJson(session: SupabaseSession): String {
        return JSONObject().apply {
            put("accessToken", session.accessToken)
            put("refreshToken", session.refreshToken)
            put("expiresAtEpochSec", session.expiresAtEpochSec)
            put(
                "user",
                JSONObject().apply {
                    put("id", session.user.id)
                    put("email", session.user.email)
                    put("displayName", session.user.displayName)
                    put("avatarUrl", session.user.avatarUrl ?: "")
                }
            )
        }.toString()
    }

    private fun parseSessionJson(raw: String): SupabaseSession? = runCatching {
        val obj = JSONObject(raw)
        val accessToken = obj.optString("accessToken")
        if (accessToken.isBlank()) return null
        val userObj = obj.optJSONObject("user") ?: return null
        val uid = userObj.optString("id")
        if (uid.isBlank()) return null
        SupabaseSession(
            accessToken = accessToken,
            refreshToken = obj.optString("refreshToken"),
            expiresAtEpochSec = obj.optLong("expiresAtEpochSec", 0L),
            user = SupabaseUser(
                id = uid,
                email = userObj.optString("email"),
                displayName = userObj.optString("displayName", "Usuario Lixdora"),
                avatarUrl = userObj.optString("avatarUrl").ifBlank { null }
            )
        )
    }.getOrNull()

    private fun extractCallbackParams(uri: Uri): Map<String, String> {
        val map = mutableMapOf<String, String>()
        uri.queryParameterNames.forEach { key ->
            uri.getQueryParameter(key)?.let { value ->
                map[key] = value
            }
        }
        val fragment = uri.encodedFragment.orEmpty()
        if (fragment.isNotBlank()) {
            fragment.split("&").forEach { pair ->
                val parts = pair.split("=", limit = 2)
                if (parts.isNotEmpty() && parts[0].isNotBlank()) {
                    val key = runCatching { URLDecoder.decode(parts[0], "UTF-8") }.getOrDefault(parts[0])
                    val value = if (parts.size > 1) {
                        runCatching { URLDecoder.decode(parts[1], "UTF-8") }.getOrDefault(parts[1])
                    } else {
                        ""
                    }
                    map[key] = value
                }
            }
        }
        return map
    }

    private fun parseSupabaseHttpError(raw: String, httpCode: Int): String {
        val parsedMsg = runCatching {
            val obj = JSONObject(raw)
            obj.optString("error_description").ifBlank {
                obj.optString("msg").ifBlank { obj.optString("message") }
            }
        }.getOrNull().orEmpty()

        return if (parsedMsg.isNotBlank()) {
            mapOAuthErrorToSpanish(parsedMsg)
        } else {
            "No se pudo completar el inicio de sesión (HTTP $httpCode)."
        }
    }

    private fun mapOAuthErrorToSpanish(rawError: String): String {
        val lower = rawError.lowercase()
        return when {
            lower.contains("access_denied") || lower.contains("cancel") ->
                "Inicio de sesión con Google cancelado."
            lower.contains("not enabled") || lower.contains("unsupported provider") ->
                "Falta activar Google como proveedor en Supabase Authentication."
            lower.contains("redirect") ->
                "Configura lixdora://auth-callback en Redirect URLs de Supabase."
            lower.contains("code verifier") || lower.contains("invalid_grant") ->
                "El código de Google expiró. Intenta continuar con Google de nuevo."
            else -> rawError
        }
    }

    private fun generateCodeVerifier(): String {
        val bytes = ByteArray(64)
        SecureRandom().nextBytes(bytes)
        return Base64.encodeToString(bytes, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    private fun generateCodeChallenge(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    companion object {
        private const val TAG = "SupabaseAuthRepo"
        const val REDIRECT_SCHEME = "lixdora"
        const val REDIRECT_HOST = "auth-callback"
        const val REDIRECT_URI = "$REDIRECT_SCHEME://$REDIRECT_HOST"
        private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

        @Volatile
        private var INSTANCE: SupabaseAuthRepository? = null

        fun getInstance(context: Context): SupabaseAuthRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: SupabaseAuthRepository(context.applicationContext).also {
                    INSTANCE = it
                }
            }
        }
    }
}
