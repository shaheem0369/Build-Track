package com.shaheem.buildtrack

import com.shaheem.buildtrack.data.remote.EvidenceClient
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.*
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

class EvidenceClientTest {
    private lateinit var server: MockWebServer
    private lateinit var client: EvidenceClient
    private lateinit var directory: File
    private lateinit var photo: File
    private val path = "projects/site/defects/defect/user/before_operation.jpg"
    private val refreshes = mutableListOf<Boolean>()
    @Before fun setup() {
        val cert = HeldCertificate.Builder().commonName("localhost").addSubjectAlternativeName("localhost")
            .addSubjectAlternativeName("127.0.0.1").build()
        val serverTls = HandshakeCertificates.Builder().heldCertificate(cert).build()
        val clientTls = HandshakeCertificates.Builder().addTrustedCertificate(cert.certificate).build()
        server = MockWebServer().apply { useHttps(serverTls.sslSocketFactory(), false); start() }
        val http = OkHttpClient.Builder().sslSocketFactory(clientTls.sslSocketFactory(), clientTls.trustManager)
            .followRedirects(false).retryOnConnectionFailure(false).build()
        client = EvidenceClient(server.url("/functions/v1/buildtrack-evidence").toString(),
            { force -> refreshes += force; if (force) "refreshed-firebase-token" else "firebase-id-token" }, {}, http)
        directory = Files.createTempDirectory("buildtrack-evidence-test").toFile()
        photo = File(directory, "private.jpg").apply { writeBytes(byteArrayOf(-1, -40, -1, 1, 2, 3)) }
    }
    @After fun cleanup() { server.shutdown(); directory.deleteRecursively() }
    private fun reply(body: JSONObject) = MockResponse().setHeader("Content-Type", "application/json").setBody(body.toString())
    private fun confirmed() = JSONObject().put("version", 2).put("path", path).put("uploaded", true)
    private fun prepared(url: String = server.url("/storage/v1/object/upload/sign/defect-evidence/$path?token=temporary").toString()) =
        JSONObject().put("version", 2).put("path", path).put("uploaded", false).put("signedUploadUrl", url)
    private suspend fun upload() = client.upload("defect", "operation", "before", path, photo)
    private suspend fun fails(block: suspend () -> Unit) {
        try { block(); fail("Expected failure") } catch (e: Exception) { assertTrue(e.message?.isNotEmpty() == true) }
    }
    @Test fun firebaseBearerOnlyGoesToFunctionAndUploadIsImmutable() = runBlocking {
        server.enqueue(reply(prepared())); server.enqueue(MockResponse().setBody("{}")); server.enqueue(reply(confirmed()))
        upload()
        val prepare = server.takeRequest(); val put = server.takeRequest(); val confirm = server.takeRequest()
        assertEquals("Bearer firebase-id-token", prepare.getHeader("Authorization"))
        val manifest = JSONObject(prepare.body.readUtf8())
        assertEquals("operation", manifest.getString("operationId")); assertEquals(64, manifest.getString("sha256").length)
        assertNull(put.getHeader("Authorization")); assertEquals("false", put.getHeader("x-upsert"))
        assertEquals("PUT", put.method); assertArrayEquals(photo.readBytes(), put.body.readByteArray())
        assertEquals(manifest.getString("sha256"), JSONObject(confirm.body.readUtf8()).getString("sha256"))
    }
    @Test fun lostUploadResponseRetriesSameOperationWithoutAnotherPhoto() = runBlocking {
        server.enqueue(reply(prepared()))
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
        server.enqueue(MockResponse().setResponseCode(503)) // Uncertain PUT and confirm unavailable.
        fails { upload() }
        server.enqueue(reply(confirmed())); server.enqueue(reply(confirmed()))
        upload()
        val requests = (1..5).map { server.takeRequest() }
        assertEquals(1, requests.count { it.method == "PUT" })
        val first = JSONObject(requests[0].body.readUtf8()); val retry = JSONObject(requests[3].body.readUtf8())
        assertEquals(first.getString("operationId"), retry.getString("operationId"))
        assertEquals(first.getString("sha256"), retry.getString("sha256"))
        assertTrue(photo.exists())
    }
    @Test fun lostPutResponseIsImmediatelyConfirmedWithoutResendingPhoto() = runBlocking {
        server.enqueue(reply(prepared()))
        server.enqueue(MockResponse().setSocketPolicy(SocketPolicy.DISCONNECT_AFTER_REQUEST))
        server.enqueue(reply(confirmed()))
        upload()
        val requests = (1..3).map { server.takeRequest() }
        assertEquals(1, requests.count { it.method == "PUT" })
        assertEquals("confirm", JSONObject(requests[2].body.readUtf8()).getString("action"))
    }
    @Test fun errorsNeverExposeServerTokensUrlsOrRawResponseData() = runBlocking {
        val canary = "secret-canary-token-never-log"
        server.enqueue(MockResponse().setResponseCode(503).setBody(JSONObject().put("error", "https://bad.test?token=$canary").toString()))
        try { upload(); fail("Expected safe error") }
        catch (e: com.shaheem.buildtrack.data.remote.EvidenceException) {
            assertEquals(503, e.httpStatus)
            assertEquals(com.shaheem.buildtrack.data.remote.EvidenceProblem.SERVER, e.problem)
            assertFalse(e.toString().contains(canary)); assertNull(e.cause)
        }
    }
    @Test fun reservationSetupErrorsHaveAnActionableSafeExplanation() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(503).setBody("{\"error\":\"Unable to reserve evidence\"}"))
        try { upload(); fail("Expected reservation error") }
        catch (e: com.shaheem.buildtrack.data.remote.EvidenceException) {
            assertEquals(com.shaheem.buildtrack.data.remote.EvidenceProblem.RESERVATIONS, e.problem)
            assertTrue(e.message!!.contains("migration"))
        }
    }
    @Test fun unauthorizedRequestRefreshesFirebaseTokenOnce() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(401)); server.enqueue(reply(confirmed())); server.enqueue(reply(confirmed()))
        upload()
        assertEquals(listOf(false, true, false), refreshes)
        server.takeRequest(); assertEquals("Bearer refreshed-firebase-token", server.takeRequest().getHeader("Authorization"))
    }
    @Test fun forbiddenUploadDoesNotSendPhotoAndRetainsLocalFile() = runBlocking {
        server.enqueue(MockResponse().setResponseCode(403)); fails { upload() }
        assertEquals(1, server.requestCount); assertTrue(photo.exists())
    }
    @Test fun oldSignerCannotAuthorizeUpload() = runBlocking {
        server.enqueue(reply(JSONObject().put("signedUrl", "https://example.com"))); fails { upload() }
        assertEquals(1, server.requestCount)
    }
    @Test fun signedUploadCannotSendBytesToAnotherHost() = runBlocking {
        server.enqueue(reply(prepared("https://example.com/storage/v1/object/upload/sign/defect-evidence/test")))
        fails { upload() }; assertEquals(1, server.requestCount)
    }
    @Test fun objectConflictRequiresBackendConfirmation() = runBlocking {
        server.enqueue(reply(prepared())); server.enqueue(MockResponse().setResponseCode(409))
        server.enqueue(MockResponse().setResponseCode(409)); fails { upload() }
        assertEquals(3, server.requestCount); assertTrue(photo.exists())
    }
    @Test fun signedDownloadIsSavedPrivatelyWithoutBearerForwarding() = runBlocking {
        server.enqueue(reply(JSONObject().put("version", 2).put("path", path).put("signedDownloadUrl",
            server.url("/storage/v1/object/sign/defect-evidence/$path?token=temporary").toString())))
        server.enqueue(MockResponse().setBody(okio.Buffer().write(photo.readBytes())))
        val destination = File(directory, "download.jpg")
        client.download("defect", path, destination)
        assertArrayEquals(photo.readBytes(), destination.readBytes())
        server.takeRequest(); assertNull(server.takeRequest().getHeader("Authorization"))
        assertFalse(File(directory, "download.jpg.partial").exists())
    }
    @Test fun fiveMegabyteBoundaryIsAcceptedButLargerFilesNeverReachNetwork() = runBlocking {
        java.io.RandomAccessFile(photo, "rw").use { it.setLength(com.shaheem.buildtrack.domain.EvidenceLimits.MAX_BYTES) }
        server.enqueue(reply(confirmed())); server.enqueue(reply(confirmed()))
        upload()
        assertEquals(2, server.requestCount)
        java.io.RandomAccessFile(photo, "rw").use { it.setLength(com.shaheem.buildtrack.domain.EvidenceLimits.MAX_BYTES + 1) }
        fails { upload() }
        assertEquals(2, server.requestCount)
        assertTrue(photo.exists())
    }
}
