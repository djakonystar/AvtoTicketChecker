import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import com.google.gson.Gson
import java.io.File

data class ApiResponse(val data: List<DayInfo>?)
data class DayInfo(val name: String, val trips: List<Any>?)

fun main() {
    val flagFile = File("sent_flag.txt")
    if (flagFile.exists()) {
        println("Сообщение уже было отправлено ранее. Выход.")
        return
    }

    val client = OkHttpClient()
    val gson = Gson()

    val botToken = System.getenv("TG_TOKEN")
    val chatId = System.getenv("TG_CHAT_ID")

    val jsonPayload = """
        {
            "date": "2025-12-26",
            "from": "1726",
            "to": "1735225",
            "days": 3
        }
    """.trimIndent()

    val request = Request.Builder()
        .url("https://wapi.avtoticket.uz/api/api-trips")
        .post(jsonPayload.toRequestBody("application/json".toMediaType()))
        .build()

    try {
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) {
                println("Ошибка API: ${response.code}")
                return
            }

            val body = response.body.string()
            val apiResponse = gson.fromJson(body, ApiResponse::class.java)

            val targetDate = "2025-12-26"
            val day = apiResponse.data?.find { it.name == targetDate }

            if (day != null && !day.trips.isNullOrEmpty()) {
                sendTelegram(client, botToken, chatId, "🔥 Билеты на $targetDate появились! Срочно покупай!")
                flagFile.createNewFile() // Создаем флаг после успеха
            } else {
                println("Билетов на $targetDate все еще нет.")
            }
        }
    } catch (e: Exception) {
        println("Ошибка при выполнении запроса: ${e.message}")
    }
}

fun sendTelegram(client: OkHttpClient, token: String, chatId: String, text: String) {
    val url = "https://api.telegram.org/bot$token/sendMessage?chat_id=$chatId&text=$text"
    val request = Request.Builder().url(url).build()
    client.newCall(request).execute().close()
}