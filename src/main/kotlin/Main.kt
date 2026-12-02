import com.google.gson.Gson
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File
import kotlin.system.exitProcess

data class ApiResponse(val data: List<DayInfo>?)
data class DayInfo(val name: String, val trips: List<Trip>?)
data class Trip(val seats: Int, val sold_seats: Int)

// Ташкент -> Нукус (https://avtoticket.uz/trips/1726/1735225/2026-12-26)
const val FROM_ID = "1726"
const val TO_ID = "1735225"
val targetDates = listOf("2026-12-26")

fun main() {
    val client = OkHttpClient()
    val gson = Gson()

    val botToken = System.getenv("TG_TOKEN")
    val chatId = System.getenv("TG_CHAT_ID")

    if (System.getenv("TEST_MESSAGE") == "true") {
        val ok = sendTelegram(
            client,
            botToken,
            chatId,
            "✅ Тестовое сообщение AvtoTicketChecker. Трекер Ташкент → Нукус на ${targetDates.joinToString()} работает."
        )
        if (!ok) exitProcess(1)
        println("Тестовое сообщение отправлено.")
        return
    }

    val jsonPayload = gson.toJson(
        mapOf(
            "date" to targetDates.first(),
            "from" to FROM_ID,
            "to" to TO_ID,
            "days" to 2
        )
    )

    // Без Origin/Referer API теперь отвечает 403.
    val request = Request.Builder()
        .url("https://wapi.avtoticket.uz/api/api-trips")
        .header("Accept", "application/json")
        .header("Origin", "https://avtoticket.uz")
        .header("Referer", "https://avtoticket.uz/")
        .post(jsonPayload.toRequestBody("application/json".toMediaType()))
        .build()

    try {
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                // Падаем, чтобы запуск в GitHub Actions стал красным и это было видно.
                println("Ошибка API: ${response.code}")
                exitProcess(1)
            }

            val body = response.body.string()
            val apiResponse = gson.fromJson(body, ApiResponse::class.java)
            val data = apiResponse.data ?: emptyList()

            for (date in targetDates) {
                val flagFile = File("sent_flag_$date.txt")
                if (flagFile.exists()) {
                    println("Для $date уведомление уже было. Пропускаем.")
                    continue
                }

                val trips = data.find { it.name == date }?.trips ?: emptyList()

                if (trips.isEmpty()) {
                    println("На $date рейсов пока нет.")
                    continue
                }

                val freeSeats = trips.sumOf { (it.seats - it.sold_seats).coerceAtLeast(0) }
                if (freeSeats > 0) {
                    val sent = sendTelegram(
                        client,
                        botToken,
                        chatId,
                        "🔥 Найдено! Ташкент → Нукус, $date. Рейсов: ${trips.size}, свободных мест: $freeSeats. Срочно покупай!\n" +
                            "https://avtoticket.uz/trips/$FROM_ID/$TO_ID/$date"
                    )
                    if (sent) flagFile.createNewFile() else exitProcess(1)
                } else {
                    println("На $date есть рейсы (${trips.size}), но все места проданы.")
                }
            }
        }
    } catch (e: Exception) {
        println("Ошибка при выполнении запроса: ${e.message}")
        sendTelegram(client, botToken, chatId, "Error: ${e.message}")
        exitProcess(1)
    }
}

fun sendTelegram(client: OkHttpClient, token: String?, chatId: String?, text: String): Boolean {
    if (token.isNullOrBlank() || chatId.isNullOrBlank()) {
        println("TG_TOKEN/TG_CHAT_ID не заданы, сообщение не отправлено: $text")
        return false
    }
    val url = "https://api.telegram.org/bot$token/sendMessage".toHttpUrl().newBuilder()
        .addQueryParameter("chat_id", chatId)
        .addQueryParameter("text", text)
        .build()
    client.newCall(Request.Builder().url(url).build()).execute().use { response ->
        if (!response.isSuccessful) {
            println("Telegram ответил ошибкой ${response.code}: ${response.body.string()}")
            return false
        }
    }
    return true
}
