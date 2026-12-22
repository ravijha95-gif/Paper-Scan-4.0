package com.example.sync

import android.accounts.Account
import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.AuthorizationResult
import com.google.android.gms.auth.api.identity.ClearTokenRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.auth.api.identity.RevokeAccessRequest
import com.google.android.gms.common.api.Scope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class GoogleUserProfile(
    val email: String?,
    val name: String?
)

class DriveAuthExpiredException(message: String) : IOException(message)

/**
 * Handles Google Drive OAuth authorization (via Google Play Services AuthorizationClient,
 * requiring zero user-configured API keys) and REST API v3 sync operations over HTTPS.
 *
 * Uses the least-privilege `drive.file` scope so PaperScan can only access files and
 * folders it creates.
 */
object GoogleDriveSyncManager {

    const val SCOPE_DRIVE_FILE = "https://www.googleapis.com/auth/drive.file"
    const val SCOPE_OPENID = "openid"
    const val SCOPE_USERINFO_EMAIL = "https://www.googleapis.com/auth/userinfo.email"
    const val SCOPE_USERINFO_PROFILE = "https://www.googleapis.com/auth/userinfo.profile"

    const val DRIVE_FOLDER_NAME = "PaperScan"
    private const val FOLDER_MIME_TYPE = "application/vnd.google-apps.folder"
    private const val PDF_MIME_TYPE = "application/pdf"

    private const val USERINFO_URL = "https://www.googleapis.com/oauth2/v3/userinfo"
    private const val DRIVE_FILES_URL = "https://www.googleapis.com/drive/v3/files"
    private const val DRIVE_UPLOAD_URL = "https://www.googleapis.com/upload/drive/v3/files"

    private val SAFE_DRIVE_ID_REGEX = Regex("^[a-zA-Z0-9_-]{5,128}$")

    private val httpClient: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(20, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .build()
    }

    fun requiredScopes(): List<Scope> = listOf(
        Scope(SCOPE_DRIVE_FILE),
        Scope(SCOPE_OPENID),
        Scope(SCOPE_USERINFO_EMAIL),
        Scope(SCOPE_USERINFO_PROFILE)
    )

    fun buildAuthorizationRequest(): AuthorizationRequest {
        return AuthorizationRequest.builder()
            .setRequestedScopes(requiredScopes())
            .build()
    }

    suspend fun authorizeSilentlyOrPromptResult(context: Context): AuthorizationResult {
        val request = buildAuthorizationRequest()
        val client = Identity.getAuthorizationClient(context)
        return suspendCancellableCoroutine { cont ->
            client.authorize(request)
                .addOnSuccessListener { result ->
                    if (cont.isActive) cont.resume(result)
                }
                .addOnFailureListener { error ->
                    if (cont.isActive) cont.resumeWithException(error)
                }
        }
    }

    suspend fun clearInvalidToken(context: Context, accessToken: String) {
        if (accessToken.isBlank()) return
        try {
            val request = ClearTokenRequest.builder().setToken(accessToken).build()
            val client = Identity.getAuthorizationClient(context)
            suspendCancellableCoroutine { cont ->
                client.clearToken(request)
                    .addOnSuccessListener { if (cont.isActive) cont.resume(Unit) }
                    .addOnFailureListener { if (cont.isActive) cont.resume(Unit) }
            }
        } catch (_: Throwable) {
            // Best-effort cache clear
        }
    }

    suspend fun revokeGoogleAccess(context: Context, accountEmail: String?) {
        if (accountEmail.isNullOrBlank()) return
        try {
            val account = Account(accountEmail, "com.google")
            val request = RevokeAccessRequest.builder()
                .setAccount(account)
                .setScopes(requiredScopes())
                .build()
            val client = Identity.getAuthorizationClient(context)
            suspendCancellableCoroutine { cont ->
                client.revokeAccess(request)
                    .addOnSuccessListener { if (cont.isActive) cont.resume(Unit) }
                    .addOnFailureListener { if (cont.isActive) cont.resume(Unit) }
            }
        } catch (_: Throwable) {
            // Best-effort remote revoke; local state is always cleared by caller
        }
    }

    fun isNetworkAvailable(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    fun isOnWifi(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    fun isOnMobileData(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) && !isOnWifi(context)
    }

    fun getConnectionTypeLabel(context: Context): String {
        return when {
            !isNetworkAvailable(context) -> "Offline"
            isOnWifi(context) -> "Wi-Fi"
            isOnMobileData(context) -> "Mobile Data"
            else -> "Online"
        }
    }

    internal fun isValidDriveId(id: String?): Boolean {
        return !id.isNullOrBlank() && SAFE_DRIVE_ID_REGEX.matches(id)
    }

    internal fun sanitizeDriveFileName(title: String): String {
        val cleaned = title.trim().replace(Regex("[/\\\\:*?\"<>|]"), "_").ifBlank { "PaperScan_Document" }
        return if (cleaned.endsWith(".pdf", ignoreCase = true)) cleaned else "$cleaned.pdf"
    }

    /**
     * Fetches the authenticated user's profile info (email & display name) using the short-lived access token.
     */
    suspend fun fetchUserInfo(accessToken: String): GoogleUserProfile = withContext(Dispatchers.IO) {
        val request = Request.Builder()
            .url(USERINFO_URL)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        httpClient.newCall(request).execute().use { response ->
            if (response.code == 401) {
                throw DriveAuthExpiredException("Google session expired. Please reconnect your account.")
            }
            if (!response.isSuccessful) {
                throw IOException("Unable to read Google profile (${response.code})")
            }
            val bodyStr = response.body?.string().orEmpty()
            val json = JSONObject(bodyStr)
            val email = json.optString("email").takeIf { it.isNotBlank() }
            val name = json.optString("name").takeIf { it.isNotBlank() }
            GoogleUserProfile(email = email, name = name)
        }
    }

    /**
     * Ensures the PaperScan folder exists in the user's Google Drive and returns its Drive file ID.
     */
    suspend fun ensurePaperScanFolder(
        accessToken: String,
        existingFolderId: String?
    ): String = withContext(Dispatchers.IO) {
        // 1. Reuse existing folder if still present and not trashed
        if (isValidDriveId(existingFolderId)) {
            val checkUrl = "$DRIVE_FILES_URL/$existingFolderId".toHttpUrl().newBuilder()
                .addQueryParameter("fields", "id,trashed,mimeType")
                .build()
            val checkReq = Request.Builder()
                .url(checkUrl)
                .header("Authorization", "Bearer $accessToken")
                .get()
                .build()

            httpClient.newCall(checkReq).execute().use { response ->
                if (response.code == 401) {
                    throw DriveAuthExpiredException("Google session expired. Please reconnect your account.")
                }
                if (response.isSuccessful) {
                    val json = JSONObject(response.body?.string().orEmpty())
                    val isTrashed = json.optBoolean("trashed", false)
                    val mimeType = json.optString("mimeType")
                    if (!isTrashed && mimeType == FOLDER_MIME_TYPE) {
                        return@withContext existingFolderId!!
                    }
                }
            }
        }

        // 2. Search for an existing app-created PaperScan folder
        val escapedName = DRIVE_FOLDER_NAME.replace("\\", "\\\\").replace("'", "\\'")
        val searchUrl = DRIVE_FILES_URL.toHttpUrl().newBuilder()
            .addQueryParameter("q", "name = '$escapedName' and mimeType = '$FOLDER_MIME_TYPE' and trashed = false")
            .addQueryParameter("fields", "files(id,name)")
            .addQueryParameter("pageSize", "1")
            .build()

        val searchReq = Request.Builder()
            .url(searchUrl)
            .header("Authorization", "Bearer $accessToken")
            .get()
            .build()

        httpClient.newCall(searchReq).execute().use { response ->
            if (response.code == 401) {
                throw DriveAuthExpiredException("Google session expired. Please reconnect your account.")
            }
            if (response.isSuccessful) {
                val json = JSONObject(response.body?.string().orEmpty())
                val files = json.optJSONArray("files")
                if (files != null && files.length() > 0) {
                    val id = files.getJSONObject(0).optString("id")
                    if (isValidDriveId(id)) {
                        return@withContext id
                    }
                }
            }
        }

        // 3. Create a new PaperScan folder in Google Drive
        val metadata = JSONObject().apply {
            put("name", DRIVE_FOLDER_NAME)
            put("mimeType", FOLDER_MIME_TYPE)
        }
        val createReq = Request.Builder()
            .url(DRIVE_FILES_URL.toHttpUrl().newBuilder().addQueryParameter("fields", "id").build())
            .header("Authorization", "Bearer $accessToken")
            .post(metadata.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()

        httpClient.newCall(createReq).execute().use { response ->
            if (response.code == 401) {
                throw DriveAuthExpiredException("Google session expired. Please reconnect your account.")
            }
            if (!response.isSuccessful) {
                throw IOException("Failed to create PaperScan folder in Drive (${response.code})")
            }
            val json = JSONObject(response.body?.string().orEmpty())
            val id = json.optString("id")
            if (!isValidDriveId(id)) {
                throw IOException("Invalid folder ID returned by Google Drive")
            }
            id
        }
    }

    /**
     * Uploads a new PDF into the PaperScan Drive folder, or updates the existing remote file if
     * [existingDriveFileId] is valid and still exists. Returns the resulting Drive file ID.
     */
    suspend fun uploadOrUpdateDocumentPdf(
        accessToken: String,
        folderId: String,
        existingDriveFileId: String?,
        documentTitle: String,
        pdfFile: File
    ): String = withContext(Dispatchers.IO) {
        if (!pdfFile.exists() || pdfFile.length() == 0L) {
            throw IOException("Generated PDF file is missing or empty")
        }
        val fileName = sanitizeDriveFileName(documentTitle)

        // Attempt in-place update when we already have a synced Drive file ID
        if (isValidDriveId(existingDriveFileId)) {
            val updateMeta = JSONObject().apply {
                put("name", fileName)
            }
            val updateBody = MultipartBody.Builder()
                .setType("multipart/related".toMediaType())
                .addPart(updateMeta.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
                .addPart(pdfFile.asRequestBody(PDF_MIME_TYPE.toMediaType()))
                .build()

            val updateUrl = "$DRIVE_UPLOAD_URL/$existingDriveFileId".toHttpUrl().newBuilder()
                .addQueryParameter("uploadType", "multipart")
                .addQueryParameter("fields", "id,trashed")
                .build()

            val updateReq = Request.Builder()
                .url(updateUrl)
                .header("Authorization", "Bearer $accessToken")
                .patch(updateBody)
                .build()

            httpClient.newCall(updateReq).execute().use { response ->
                if (response.code == 401) {
                    throw DriveAuthExpiredException("Google session expired. Please reconnect your account.")
                }
                if (response.isSuccessful) {
                    val json = JSONObject(response.body?.string().orEmpty())
                    val updatedId = json.optString("id")
                    val trashed = json.optBoolean("trashed", false)
                    if (!trashed && isValidDriveId(updatedId)) {
                        return@withContext updatedId
                    }
                } else if (response.code != 404) {
                    throw IOException("Failed to update file in Drive (${response.code})")
                }
            }
        }

        // Create a brand new file in the PaperScan folder
        val createMeta = JSONObject().apply {
            put("name", fileName)
            put("mimeType", PDF_MIME_TYPE)
            put("parents", org.json.JSONArray().put(folderId))
        }
        val createBody = MultipartBody.Builder()
            .setType("multipart/related".toMediaType())
            .addPart(createMeta.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .addPart(pdfFile.asRequestBody(PDF_MIME_TYPE.toMediaType()))
            .build()

        val createUrl = DRIVE_UPLOAD_URL.toHttpUrl().newBuilder()
            .addQueryParameter("uploadType", "multipart")
            .addQueryParameter("fields", "id")
            .build()

        val createReq = Request.Builder()
            .url(createUrl)
            .header("Authorization", "Bearer $accessToken")
            .post(createBody)
            .build()

        httpClient.newCall(createReq).execute().use { response ->
            if (response.code == 401) {
                throw DriveAuthExpiredException("Google session expired. Please reconnect your account.")
            }
            if (!response.isSuccessful) {
                throw IOException("Failed to upload PDF to Drive (${response.code})")
            }
            val json = JSONObject(response.body?.string().orEmpty())
            val newId = json.optString("id")
            if (!isValidDriveId(newId)) {
                throw IOException("Invalid file ID returned by Google Drive")
            }
            newId
        }
    }
}
