package com.brinworks.logiscam.util

import com.brinworks.logiscam.core.DriveConfig
import com.brinworks.logiscam.core.DriveFolder
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** 드라이브 API 호출이 실패했을 때 상태 코드와 짧은 메시지를 담습니다. [statusCode] 401 이면 다시 로그인이 필요합니다. */
class DriveApiException(val statusCode: Int, message: String) : Exception(message)

/**
 * v0.9.0: 구글 드라이브에 필요한 최소 동작 어댑터입니다(테스트에서는 가짜로 바꿔 끼웁니다).
 * - 계정 이메일 조회(about) · 앱이 만든 폴더 목록 · 폴더 만들기 · 파일 업로드(multipart/related)
 */
interface DriveClient {
    fun fetchAccountEmail(accessToken: String): String?
    fun listFolders(accessToken: String): List<DriveFolder>
    fun createFolder(accessToken: String, name: String, parentId: String): String?
    fun uploadFile(accessToken: String, parentId: String, fileName: String, mimeType: String, bytes: ByteArray): String?
}

/** 드라이브 REST 호출의 HTTP 전송 어댑터입니다. */
interface DriveTransport {
    fun get(url: String, headers: Map<String, String>): HttpResult
    fun postJson(url: String, headers: Map<String, String>, json: String): HttpResult
    fun postMultipart(
        url: String,
        headers: Map<String, String>,
        boundary: String,
        metadataJson: String,
        contentMimeType: String,
        content: ByteArray
    ): HttpResult
}

/** 표준 HttpURLConnection 으로 드라이브 REST 를 부릅니다(외부 라이브러리 없음). */
class HttpUrlDriveTransport(
    private val connectTimeoutMs: Int = 20_000,
    private val readTimeoutMs: Int = 60_000
) : DriveTransport {

    private fun open(url: String, headers: Map<String, String>, method: String): HttpURLConnection =
        (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
            for ((k, v) in headers) setRequestProperty(k, v)
        }

    private fun read(conn: HttpURLConnection): HttpResult {
        return try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            HttpResult(code, text)
        } finally {
            conn.disconnect()
        }
    }

    override fun get(url: String, headers: Map<String, String>): HttpResult {
        return try {
            read(open(url, headers, "GET"))
        } catch (e: Exception) {
            HttpResult(0, e.message ?: "network_error")
        }
    }

    override fun postJson(url: String, headers: Map<String, String>, json: String): HttpResult {
        return try {
            val conn = open(url, headers + ("Content-Type" to "application/json; charset=UTF-8"), "POST")
            conn.doOutput = true
            conn.outputStream.use { it.write(json.toByteArray(Charsets.UTF_8)) }
            read(conn)
        } catch (e: Exception) {
            HttpResult(0, e.message ?: "network_error")
        }
    }

    override fun postMultipart(
        url: String,
        headers: Map<String, String>,
        boundary: String,
        metadataJson: String,
        contentMimeType: String,
        content: ByteArray
    ): HttpResult {
        return try {
            val conn = open(
                url,
                headers + ("Content-Type" to "multipart/related; boundary=$boundary"),
                "POST"
            )
            conn.doOutput = true
            val body = GoogleDriveRestClient.buildMultipartBody(boundary, metadataJson, contentMimeType, content)
            conn.setFixedLengthStreamingMode(body.size)
            conn.outputStream.use { it.write(body) }
            read(conn)
        } catch (e: Exception) {
            HttpResult(0, e.message ?: "network_error")
        }
    }
}

/**
 * v0.9.0: 표준 HttpURLConnection 기반 구글 드라이브 REST 클라이언트입니다.
 * 접근 범위는 drive.file 하나뿐이라 앱이 만들거나 연 파일·폴더만 보입니다.
 */
class GoogleDriveRestClient(
    private val transport: DriveTransport = HttpUrlDriveTransport(),
    private val newBoundary: () -> String = { "lincam_" + java.util.UUID.randomUUID().toString().replace("-", "") }
) : DriveClient {

    private fun auth(accessToken: String): Map<String, String> = mapOf("Authorization" to "Bearer $accessToken")

    fun aboutUrl(): String = DriveConfig.DRIVE_API_BASE + "/about?fields=" + "user(emailAddress,displayName)"

    fun foldersListUrl(): String {
        val q = URLEncoder.encode("mimeType='application/vnd.google-apps.folder' and trashed=false", "UTF-8")
        val fields = URLEncoder.encode("files(id,name)", "UTF-8")
        return DriveConfig.DRIVE_API_BASE + "/files?q=$q&fields=$fields&pageSize=50&orderBy=name"
    }

    fun createFolderUrl(): String = DriveConfig.DRIVE_API_BASE + "/files?fields=" + URLEncoder.encode("id,name", "UTF-8")

    fun uploadUrl(): String = DriveConfig.DRIVE_UPLOAD_BASE + "/files?uploadType=multipart&fields=" + URLEncoder.encode("id,name", "UTF-8")

    override fun fetchAccountEmail(accessToken: String): String? {
        val result = transport.get(aboutUrl(), auth(accessToken))
        if (!result.isSuccess) return null
        return parseAboutEmail(result.body)
    }

    override fun listFolders(accessToken: String): List<DriveFolder> {
        val result = transport.get(foldersListUrl(), auth(accessToken))
        if (!result.isSuccess) throw DriveApiException(result.code, "folders_${result.code}")
        return parseFolderList(result.body)
    }

    override fun createFolder(accessToken: String, name: String, parentId: String): String? {
        val json = JSONObject().apply {
            put("name", name)
            put("mimeType", FOLDER_MIME)
            put("parents", org.json.JSONArray().put(parentId))
        }.toString()
        val result = transport.postJson(createFolderUrl(), auth(accessToken), json)
        if (!result.isSuccess) throw DriveApiException(result.code, "create_folder_${result.code}")
        return parseId(result.body)
    }

    override fun uploadFile(
        accessToken: String,
        parentId: String,
        fileName: String,
        mimeType: String,
        bytes: ByteArray
    ): String? {
        val metadata = JSONObject().apply {
            put("name", fileName)
            put("parents", org.json.JSONArray().put(parentId))
        }.toString()
        val boundary = newBoundary()
        val result = transport.postMultipart(uploadUrl(), auth(accessToken), boundary, metadata, mimeType, bytes)
        if (!result.isSuccess) {
            throw DriveApiException(result.code, "upload_${result.code}" + errorReason(result.body))
        }
        return parseId(result.body)
    }

    private fun errorReason(body: String): String {
        return try {
            val msg = JSONObject(body).optJSONObject("error")?.optString("message", "").orEmpty()
            if (msg.isBlank()) "" else ": " + msg.take(120)
        } catch (_: Throwable) {
            ""
        }
    }

    companion object {

        const val FOLDER_MIME = "application/vnd.google-apps.folder"

        /**
         * multipart/related 본문: JSON 메타데이터 구역 + 파일 바이트 구역.
         * 예) --boundary\r\nContent-Type: application/json; charset=UTF-8\r\n\r\n{...}\r\n--boundary\r\nContent-Type: image/jpeg\r\n\r\n<bytes>\r\n--boundary--\r\n
         */
        fun buildMultipartBody(
            boundary: String,
            metadataJson: String,
            contentMimeType: String,
            content: ByteArray
        ): ByteArray {
            val out = ByteArrayOutputStream(content.size + 256)
            val part1 = "--$boundary\r\n" +
                "Content-Type: application/json; charset=UTF-8\r\n\r\n" +
                metadataJson + "\r\n"
            out.write(part1.toByteArray(Charsets.UTF_8))
            val part2Head = "--$boundary\r\n" +
                "Content-Type: $contentMimeType\r\n\r\n"
            out.write(part2Head.toByteArray(Charsets.UTF_8))
            out.write(content)
            out.write("\r\n--$boundary--\r\n".toByteArray(Charsets.UTF_8))
            return out.toByteArray()
        }

        fun parseAboutEmail(body: String): String? {
            return try {
                JSONObject(body).optJSONObject("user")?.optString("emailAddress", "")?.takeIf { it.isNotBlank() }
            } catch (_: Throwable) {
                null
            }
        }

        fun parseFolderList(body: String): List<DriveFolder> {
            return try {
                val files = JSONObject(body).optJSONArray("files") ?: return emptyList()
                val out = ArrayList<DriveFolder>(files.length())
                for (i in 0 until files.length()) {
                    val o = files.optJSONObject(i) ?: continue
                    val id = o.optString("id", "").takeIf { it.isNotBlank() } ?: continue
                    val name = o.optString("name", "").ifBlank { id }
                    out.add(DriveFolder(id, name))
                }
                out
            } catch (_: Throwable) {
                emptyList()
            }
        }

        fun parseId(body: String): String? {
            return try {
                JSONObject(body).optString("id", "").takeIf { it.isNotBlank() }
            } catch (_: Throwable) {
                null
            }
        }
    }
}
