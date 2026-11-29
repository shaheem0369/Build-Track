package com.shaheem.buildtrack.data.remote

import com.shaheem.buildtrack.domain.EvidenceLimits
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.asRequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import java.io.IOException
import kotlinx.coroutines.CancellationException

/** Contract v2 fails closed against the earlier unrestricted upload signer. Never stores signed URLs. */
class EvidenceClient(
    private val endpoint: String,
    private val token: suspend (Boolean) -> String,
    private val session: () -> Unit = {},
    private val http: OkHttpClient = OkHttpClient.Builder().followRedirects(false)
        .followSslRedirects(false).callTimeout(90, TimeUnit.SECONDS).build(),
    private val diagnostics: (EvidenceEvent) -> Unit = {}
) {
    constructor(endpoint: String, uid: String, auth: FirebaseAuth, diagnostics: (EvidenceEvent) -> Unit = {}) : this(endpoint,
        { force ->
            val user = auth.currentUser ?: throw EvidenceException("session", problem = EvidenceProblem.SIGN_IN)
            if (user.uid != uid) throw EvidenceException("session", problem = EvidenceProblem.SIGN_IN)
            user.getIdToken(force).await().token ?: throw EvidenceException("session", problem = EvidenceProblem.SIGN_IN)
        }, { if (auth.currentUser?.uid != uid) throw EvidenceException("session", problem = EvidenceProblem.SIGN_IN) }, diagnostics = diagnostics)

    private suspend fun <T> transfer(stage: String, block: suspend () -> T): T {
        try { return block() }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) {
            val safe = when (e) {
                is EvidenceException -> e
                is IOException -> EvidenceException(stage, problem = EvidenceProblem.NETWORK)
                is com.google.firebase.FirebaseNetworkException -> EvidenceException(stage, problem = EvidenceProblem.NETWORK)
                is com.google.firebase.auth.FirebaseAuthInvalidUserException -> EvidenceException(stage, problem = EvidenceProblem.SIGN_IN)
                else -> EvidenceException(stage, problem = EvidenceProblem.PROTOCOL)
            }
            diagnostics(EvidenceEvent(safe.stage, safe.httpStatus, safe.problem.name))
            throw safe // Never include a raw network exception, server response or signed URL as a cause.
        }
    }

    private fun responseText(response: okhttp3.Response): String {
        val input = response.body?.byteStream() ?: throw EvidenceException("response", problem = EvidenceProblem.PROTOCOL)
        val output = java.io.ByteArrayOutputStream()
        input.use {
            val buffer = ByteArray(1024)
            while (true) {
                val n = it.read(buffer); if (n < 0) break
                if (output.size() + n > 4096) throw EvidenceException("response", problem = EvidenceProblem.PROTOCOL)
                output.write(buffer, 0, n)
            }
        }
        return output.toString("UTF-8")
    }

    private suspend fun call(action: String, fields: Map<String, Any>): JSONObject {
        if (endpoint.isBlank()) throw EvidenceException(action, problem = EvidenceProblem.CONFIGURATION)
        val url = endpoint.toHttpUrl()
        require(url.isHttps) { "Evidence service requires HTTPS." }
        for (force in listOf(false, true)) {
            session()
            val body = JSONObject(fields + mapOf("action" to action, "version" to 2)).toString()
            val request = Request.Builder().url(url).header("Authorization", "Bearer ${token(force)}")
                .post(body.toRequestBody("application/json".toMediaType())).build()
            http.newCall(request).execute().use { response ->
                if (response.code == 401 && !force) return@use
                if (!response.isSuccessful) {
                    val error = runCatching { JSONObject(responseText(response)).optString("error") }.getOrNull()
                    throw EvidenceException(action, response.code, evidenceProblem(response.code, error))
                }
                val result = JSONObject(responseText(response))
                check(result.optInt("version") == 2) { "Evidence backend security upgrade required (contract v2)." }
                session()
                diagnostics(EvidenceEvent(action, response.code, "OK"))
                return result
            }
        }
        error("Please sign in again.")
    }

    private fun signedUrl(value: String, upload: Boolean, path: String): okhttp3.HttpUrl {
        val url = value.toHttpUrl()
        val origin = endpoint.toHttpUrl()
        require(url.isHttps && url.host == origin.host && url.port == origin.port &&
            url.encodedPath.startsWith(if (upload) "/storage/v1/object/upload/sign/defect-evidence/" else "/storage/v1/object/sign/defect-evidence/") &&
            url.pathSegments.drop(if (upload) 6 else 5).joinToString("/") == path) {
            "Invalid evidence URL."
        }
        return url
    }

    suspend fun upload(defectId: String, operationId: String, kind: String, expectedPath: String, file: File) = withContext(Dispatchers.IO) { transfer("upload") {
        if (!file.isFile || file.length() !in 1..EvidenceLimits.MAX_BYTES) throw EvidenceException("upload", problem = EvidenceProblem.LOCAL_FILE)
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input -> val bytes = ByteArray(8192); while (true) {
            val count = input.read(bytes); if (count < 0) break; digest.update(bytes, 0, count)
        } }
        val fields = mapOf("defectId" to defectId, "operationId" to operationId, "kind" to kind,
            "sha256" to digest.digest().joinToString("") { "%02x".format(it) }, "size" to file.length())
        val prepared = call("prepare", fields)
        check(prepared.getString("path") == expectedPath) { "Evidence path mismatch." }
        if (!prepared.optBoolean("uploaded")) {
            session()
            val request = Request.Builder().url(signedUrl(prepared.getString("signedUploadUrl"), true, expectedPath))
                .header("x-upsert", "false").put(file.asRequestBody("image/jpeg".toMediaType())).build()
            try { http.newCall(request).execute().use { response ->
                // A lost PUT response or immutable-object conflict is reconciled by a verified confirm.
                if (!response.isSuccessful && response.code !in listOf(409, 400)) throw EvidenceException("put", response.code, EvidenceProblem.STORAGE)
                diagnostics(EvidenceEvent("put", response.code, if (response.isSuccessful) "OK" else "RECONCILE"))
            } } catch (_: IOException) {
                // The PUT may have succeeded. Confirm exact reserved bytes before issuing another upload.
                diagnostics(EvidenceEvent("put", null, "UNCERTAIN"))
            }
        }
        val confirmed = call("confirm", fields)
        check(confirmed.getString("path") == expectedPath && confirmed.getBoolean("uploaded")) { "Evidence not confirmed." }
    } }

    suspend fun download(defectId: String, path: String, destination: File): File = withContext(Dispatchers.IO) { transfer("download") {
        val result = call("download", mapOf("defectId" to defectId, "path" to path))
        check(result.getString("path") == path)
        val request = Request.Builder().url(signedUrl(result.getString("signedDownloadUrl"), false, path)).build()
        val temp = File(destination.parentFile, "${destination.name}.${java.util.UUID.randomUUID()}.partial")
        destination.parentFile?.mkdirs()
        try {
            http.newCall(request).execute().use { response ->
                if (!response.isSuccessful) throw EvidenceException("get", response.code, evidenceProblem(response.code, null))
                val body = response.body ?: error("Empty photograph.")
                require(body.contentLength() <= EvidenceLimits.MAX_BYTES)
                body.byteStream().use { input -> temp.outputStream().use { output ->
                    val buffer = ByteArray(8192); var total = 0
                    while (true) { val n = input.read(buffer); if (n < 0) break
                        total += n; require(total <= EvidenceLimits.MAX_BYTES); output.write(buffer, 0, n)
                    }
                    require(total > 0)
                } }
            }
            session()
            check(temp.renameTo(destination)) { "Could not save photograph." }
            destination
        } finally { temp.delete() }
    } }
}
