package com.rifapro.app.data

import com.rifapro.app.BuildConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

class CloudSyncClient(
    private val baseUrl: String = BuildConfig.API_BASE_URL
) {
    private val json = Json { ignoreUnknownKeys = true }
    private val mediaJson = "application/json; charset=utf-8".toMediaType()

    val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(25, TimeUnit.SECONDS)
        .writeTimeout(25, TimeUnit.SECONDS)
        .build()

    fun shareUrlFor(raffle: Raffle): String = buildShareUrl(baseUrl, raffle.shareCode)

    suspend fun syncRaffle(raffle: Raffle, imageBase64: String? = null): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val numbersObj = buildJsonObject {
                    for (entry in raffle.entries) {
                        put(entry.number, entry.status.name)
                    }
                }
                val payload = buildJsonObject {
                    put("title", raffle.title)
                    put("description", raffle.description)
                    put("prize", raffle.prize)
                    put("drawDate", raffle.drawDate)
                    put("currency", raffle.currency.code)
                    put("ticketPrice", raffle.ticketPrice)
                    put("organizerName", raffle.organizerName)
                    put("organizerPhone", raffle.organizerPhone)
                    put("paymentInfo", raffle.paymentInfo)
                    if (raffle.winnerNumber != null) {
                        put("winnerNumber", raffle.winnerNumber)
                    }
                    put("numbers", numbersObj)
                    if (imageBase64 != null) {
                        put("imageBase64", imageBase64)
                        put("imageMime", "image/jpeg")
                    }
                }

                val request = Request.Builder()
                    .url("${baseUrl.trimEnd('/')}/api/raffles/${raffle.shareCode}")
                    .header("Authorization", "Bearer ${raffle.adminToken}")
                    .put(payload.toString().toRequestBody(mediaJson))
                    .build()

                client.newCall(request).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val msg = extractError(body) ?: "HTTP ${resp.code}"
                        error("No se pudo sincronizar la rifa: $msg")
                    }
                    val obj = json.parseToJsonElement(body).jsonObject
                    obj["shareUrl"]?.jsonPrimitive?.contentOrNull ?: shareUrlFor(raffle)
                }
            }
        }

    suspend fun fetchRequests(raffle: Raffle): Result<List<TicketRequest>> =
        withContext(Dispatchers.IO) {
            runCatching {
                val request = Request.Builder()
                    .url("${baseUrl.trimEnd('/')}/api/raffles/${raffle.shareCode}/requests")
                    .header("Authorization", "Bearer ${raffle.adminToken}")
                    .get()
                    .build()

                client.newCall(request).execute().use { resp ->
                    val body = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) {
                        val msg = extractError(body) ?: "HTTP ${resp.code}"
                        error("Error al consultar solicitudes: $msg")
                    }
                    parseRequestsList(body)
                }
            }
        }

    suspend fun resolveRequest(
        raffle: Raffle,
        requestId: String,
        action: RequestStatus
    ): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val payload = buildJsonObject {
                put("action", action.name)
            }
            val request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/api/raffles/${raffle.shareCode}/requests/$requestId/resolve")
                .header("Authorization", "Bearer ${raffle.adminToken}")
                .post(payload.toString().toRequestBody(mediaJson))
                .build()

            client.newCall(request).execute().use { resp ->
                val body = resp.body?.string().orEmpty()
                if (!resp.isSuccessful) {
                    val msg = extractError(body) ?: "HTTP ${resp.code}"
                    error("Error al actualizar solicitud: $msg")
                }
            }
        }
    }

    suspend fun deleteRaffle(raffle: Raffle): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            val request = Request.Builder()
                .url("${baseUrl.trimEnd('/')}/api/raffles/${raffle.shareCode}")
                .header("Authorization", "Bearer ${raffle.adminToken}")
                .delete()
                .build()
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful && resp.code != 404) {
                    error("HTTP ${resp.code}")
                }
            }
        }
    }

    private fun extractError(body: String): String? = runCatching {
        json.parseToJsonElement(body).jsonObject["error"]?.jsonPrimitive?.contentOrNull
    }.getOrNull()

    fun parseRequestsList(rawJson: String): List<TicketRequest> {
        val root = json.parseToJsonElement(rawJson).jsonObject
        val ok = root["ok"]?.jsonPrimitive?.booleanOrNull ?: true
        if (!ok) return emptyList()
        val arr = root["requests"]?.jsonArray ?: return emptyList()
        return arr.mapNotNull { elem ->
            val obj = elem as? JsonObject ?: return@mapNotNull null
            val id = obj["id"]?.jsonPrimitive?.contentOrNull ?: return@mapNotNull null
            val nums = obj["numbers"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull } ?: emptyList()
            val statusStr = obj["status"]?.jsonPrimitive?.contentOrNull ?: "PENDING"
            TicketRequest(
                id = id,
                shareCode = obj["shareCode"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                numbers = nums,
                buyerName = obj["buyerName"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                buyerPhone = obj["buyerPhone"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                note = obj["note"]?.jsonPrimitive?.contentOrNull.orEmpty(),
                totalAmount = obj["totalAmount"]?.jsonPrimitive?.doubleOrNull ?: 0.0,
                currency = obj["currency"]?.jsonPrimitive?.contentOrNull ?: "CRC",
                status = runCatching { RequestStatus.valueOf(statusStr) }.getOrDefault(RequestStatus.PENDING),
                createdAt = obj["createdAt"]?.jsonPrimitive?.longOrNull ?: 0L,
                resolvedAt = obj["resolvedAt"]?.jsonPrimitive?.longOrNull
            )
        }
    }
}
