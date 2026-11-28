package com.raghu.croptriage.core.data.sync

import com.raghu.croptriage.core.data.settings.DeviceCredentials
import com.raghu.croptriage.core.data.settings.SettingsRepository
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.forms.formData
import io.ktor.client.request.forms.submitFormWithBinaryData
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.Headers
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import io.ktor.utils.io.jvm.javaio.toInputStream
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Named
import javax.inject.Singleton
import kotlinx.serialization.json.Json

class ApiException(val status: Int, message: String) : Exception(message)
class ChecksumException(file: String) : Exception("Downloaded $file did not match its checksum")

/** The backend's /v1 API. Registers this install on first use; every other call is authenticated. */
@Singleton
class ApiClient @Inject constructor(
    private val http: HttpClient,
    private val settings: SettingsRepository,
    private val json: Json,
    @Named("apiUrl") private val baseUrl: String,
) {
    private fun url(path: String) = baseUrl.trimEnd('/') + path

    private suspend fun credentials(): DeviceCredentials = settings.credentials() ?: run {
        val resp = http.post(url("/v1/devices"))
        if (!resp.status.isSuccess()) throw ApiException(resp.status.value, "register failed")
        resp.body<RegisterResponse>().let { DeviceCredentials(it.deviceId, it.apiKey) }.also { settings.saveCredentials(it) }
    }

    /** Uploads one uncertain case. Safe to retry: the server de-duplicates on client_case_id. */
    suspend fun uploadCase(meta: CaseMeta, image: File): CaseCreated {
        val c = credentials()
        val resp = http.submitFormWithBinaryData(
            url = url("/v1/cases"),
            formData = formData {
                append("meta", json.encodeToString(CaseMeta.serializer(), meta))
                append("image", image.readBytes(), Headers.build {
                    append(HttpHeaders.ContentType, "image/jpeg")
                    append(HttpHeaders.ContentDisposition, "filename=\"${meta.clientCaseId}.jpg\"")
                })
            },
        ) { auth(c) }
        if (resp.status == HttpStatusCode.Unauthorized) {
            settings.clearCredentials()
            throw ApiException(401, "credentials rejected")
        }
        if (!resp.status.isSuccess()) throw ApiException(resp.status.value, "upload failed")
        return resp.body()
    }

    suspend fun verdicts(since: String?): VerdictPage {
        val c = credentials()
        val resp = http.get(url("/v1/cases")) {
            auth(c)
            if (since != null) parameter("since", since)
        }
        if (!resp.status.isSuccess()) throw ApiException(resp.status.value, "verdicts failed")
        return resp.body()
    }

    suspend fun manifest(): Manifest {
        val resp = http.get(url("/v1/manifest"))
        if (!resp.status.isSuccess()) throw ApiException(resp.status.value, "manifest failed")
        return resp.body()
    }

    /**
     * Streams [url] into [target], resuming a partial file with an HTTP Range request (rural data
     * drops often), then checks the SHA-256 of the whole file. A bad file is deleted.
     */
    suspend fun download(url: String, target: File, sha256: String, expectedBytes: Long, onProgress: (Long, Long) -> Unit = { _, _ -> }) {
        target.parentFile?.mkdirs()
        val part = File(target.path + ".part")
        val resumeFrom = part.takeIf { it.isFile }?.length() ?: 0L
        http.prepareGet(if (url.startsWith("http")) url else url(url)) {
            if (resumeFrom > 0) header(HttpHeaders.Range, "bytes=$resumeFrom-")
        }.execute { resp ->
            if (!resp.status.isSuccess()) throw ApiException(resp.status.value, "download failed")
            val append = resp.status == HttpStatusCode.PartialContent
            var done = if (append) resumeFrom else 0L
            FileOutputStream(part, append).use { out ->
                resp.bodyAsChannel().toInputStream().use { input ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        onProgress(done, expectedBytes)
                    }
                }
            }
        }
        if (!sha256(part).equals(sha256, ignoreCase = true)) {
            part.delete()
            throw ChecksumException(target.name)
        }
        target.delete()
        check(part.renameTo(target)) { "could not move ${part.name} into place" }
    }

    private fun io.ktor.client.request.HttpRequestBuilder.auth(c: DeviceCredentials) {
        header("X-Device-Id", c.deviceId)
        header("X-Api-Key", c.apiKey)
    }

    companion object {
        fun sha256(file: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buf = ByteArray(1 shl 16)
                while (true) {
                    val n = input.read(buf)
                    if (n < 0) break
                    md.update(buf, 0, n)
                }
            }
            return md.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
