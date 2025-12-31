import com.google.gson.Gson
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File

data class ApiResponse(val data: List<DayInfo>?)
data class DayInfo(val name: String, val trips: List<Trip>?)
data class Trip(val seats: Int, val sold_seats: Int)

fun main() {
    val client = OkHttpClient()
    val gson = Gson()

    val botToken = System.getenv("TG_TOKEN")
    val chatId = System.getenv("TG_CHAT_ID")

    val targetDates = listOf("2026-01-04")

    val jsonPayload = """
        {
            "date": "2026-01-04",
            "from": "1735225",
            "to": "1726",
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
            val data = apiResponse.data ?: emptyList()

            for (date in targetDates) {
                val flagFile = File("sent_flag_$date.txt")
                if (flagFile.exists()) {
                    println("Для $date уведомление уже было. Пропускаем.")
                    continue
                }

                val day = data.find { it.name == date }
                val trips = day?.trips ?: emptyList()

                val threshold = 0

                if (trips.size > threshold) {
                    val hasSeats = trips.any { it.seats > it.sold_seats }

                    if (hasSeats) {
                        sendTelegram(
                            client,
                            botToken,
                            chatId,
                            "🔥 Найдено! Дата: $date. Рейсов: ${trips.size}. Есть свободные места! Срочно покупай!"
                        )
                        flagFile.createNewFile()
                    } else {
                        println("На $date есть рейсы, но все места проданы.")
                    }
                } else {
                    println("На $date новых рейсов пока нет.")
                }
            }
        }
    } catch (e: Exception) {
        println("Ошибка при выполнении запроса: ${e.message}")
        sendTelegram(client, botToken, chatId, "Error: ${e.message}")
    }
}

fun sendTelegram(client: OkHttpClient, token: String, chatId: String, text: String) {
    val url = "https://api.telegram.org/bot$token/sendMessage?chat_id=$chatId&text=$text"
    val request = Request.Builder().url(url).build()
    client.newCall(request).execute().close()
}