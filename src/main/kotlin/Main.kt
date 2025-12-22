import com.google.gson.Gson
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File

data class ApiResponse(val data: List<DayInfo>?)
data class DayInfo(val name: String, val trips: List<Any>?)

fun main() {
    val flagFile = File("sent_flag.txt")
    if (flagFile.exists()) {
        println("Уведомление уже было отправлено ранее. Завершение работы.")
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
            "days": 2
        }
    """.trimIndent()

    val request = Request.Builder()
        .url("https://wapi.avtoticket.uz/api/api-trips")
        .post(jsonPayload.toRequestBody("application/json".toMediaType()))
        .build()

    client.newCall(request).execute().use { response ->
        val body = response.body.string()
        val apiResponse = gson.fromJson(body, ApiResponse::class.java)

        val targetDate = "2025-12-26"
        val day = apiResponse.data?.find { it.name == targetDate }

        if (day != null && !day.trips.isNullOrEmpty()) {
            val message = "Билеты на $targetDate появились!"
            sendTelegram(client, botToken, chatId, message)

            flagFile.createNewFile()
            println("Билеты найдены, сообщение отправлено. Создан файл-флаг.")
        }
    }
}

fun sendTelegram(client: OkHttpClient, token: String, chatId: String, text: String) {
    val url = "https://api.telegram.org/bot$token/sendMessage?chat_id=$chatId&text=$text"
    val request = Request.Builder().url(url).build()
    client.newCall(request).execute()
}
