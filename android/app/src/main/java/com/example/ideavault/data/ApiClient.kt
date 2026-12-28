package com.example.ideavault.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.Response
import java.util.concurrent.TimeUnit

/**
 * Small typed client over OkHttp + kotlinx-serialization. No Retrofit.
 * Every method runs its blocking HTTP call on Dispatchers.IO.
 * Failures surface as [ApiException] with a user-friendly message.
 */
class ApiClient(
    private val baseUrl: String,
    private val backendToken: String,
    private val githubToken: String? = null,
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    private val jsonMedia = "application/json; charset=utf-8".toMediaType()

    private fun authed(path: String): Request.Builder =
        Request.Builder()
            .url("$baseUrl$path")
            .header("Authorization", "Bearer $backendToken")

    private fun send(request: Request): Response = http.newCall(request).execute()

    /** Reads a response, decoding T on success or throwing ApiException with the server's error. */
    private fun <T> decode(resp: Response, serializer: kotlinx.serialization.DeserializationStrategy<T>): T {
        resp.use { r ->
            val bodyText = r.body?.string() ?: ""
            if (!r.isSuccessful) throw ApiException(serverMessage(bodyText, r.code))
            return json.decodeFromString(serializer, bodyText)
        }
    }

    private fun serverMessage(bodyText: String, code: Int): String {
        val serverError = try {
            json.decodeFromString(ErrorBody.serializer(), bodyText).error
        } catch (_: Exception) {
            null
        }
        return if (serverError != null) "Server said: $serverError" else "HTTP $code"
    }

    // ---------- GET ----------

    suspend fun fetchRepos(): RepoList = io {
        val reqBuilder = authed("/api/repos").get()
        if (githubToken != null) reqBuilder.header("X-GitHub-Token", githubToken)
        decode(send(reqBuilder.build()), RepoList.serializer())
    }

    suspend fun listIdeas(status: String): IdeaList = io {
        val req = authed("/api/ideas?status=$status").get().build()
        decode(send(req), IdeaList.serializer())
    }

    suspend fun getIdea(id: Long): Idea = io {
        val req = authed("/api/ideas/$id").get().build()
        decode(send(req), Idea.serializer())
    }

    // ---------- POST ----------

    private suspend fun <T> postAndDecode(path: String, payloadJson: String, serializer: kotlinx.serialization.DeserializationStrategy<T>): T = io {
        val req = authed(path)
            .post(payloadJson.toRequestBody(jsonMedia))
            .build()
        val resp = send(req)
        resp.use { r ->
            val bodyText = r.body?.string() ?: ""
            if (!r.isSuccessful) throw ApiException(serverMessage(bodyText, r.code))
            json.decodeFromString(serializer, bodyText)
        }
    }

    suspend fun createIdea(title: String, body: String, repoFullName: String?, projectName: String?): Idea {
        val payload = json.encodeToString(
            CreateIdeaRequest.serializer(),
            CreateIdeaRequest(
                title = title,
                body = body,
                repoFullName = repoFullName?.takeIf { it.isNotBlank() },
                projectName = projectName?.takeIf { it.isNotBlank() },
            ),
        )
        return postAndDecode("/api/ideas", payload, Idea.serializer())
    }

    suspend fun addNote(ideaId: Long, text: String): Note =
        postAndDecode(
            "/api/ideas/$ideaId/notes",
            json.encodeToString(AddNoteRequest.serializer(), AddNoteRequest(text)),
            Note.serializer(),
        )

    // ---------- PATCH ----------

    suspend fun patchIdea(
        id: Long,
        title: String? = null,
        body: String? = null,
        status: String? = null,
        repoFullName: String? = null,
    ): Idea = io {
        val payload = json.encodeToString(PatchIdeaRequest.serializer(), PatchIdeaRequest(title, body, status, repoFullName))
        val req = authed("/api/ideas/$id").patch(payload.toRequestBody(jsonMedia)).build()
        val resp = send(req)
        resp.use { r ->
            val bodyText = r.body?.string() ?: ""
            if (!r.isSuccessful) throw ApiException(serverMessage(bodyText, r.code))
            json.decodeFromString(Idea.serializer(), bodyText)
        }
    }

    // ---------- DELETE ----------

    suspend fun deleteIdea(id: Long) {
        io {
            val req = authed("/api/ideas/$id").delete().build()
            val resp = send(req)
            resp.use { r ->
                if (!r.isSuccessful) throw ApiException(serverMessage(r.body?.string() ?: "", r.code))
            }
        }
    }

    private suspend fun <T> io(block: () -> T): T =
        try {
            withContext(Dispatchers.IO) { block() }
        } catch (e: ApiException) {
            throw e
        } catch (e: Exception) {
            throw ApiException("Network error: ${e.message}")
    }
}

class ApiException(message: String) : Exception(message)