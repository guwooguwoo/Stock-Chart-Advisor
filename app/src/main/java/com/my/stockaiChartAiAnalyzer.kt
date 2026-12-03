package com.my.stockai

import android.graphics.Bitmap
import android.util.Base64
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.util.concurrent.TimeUnit

/**
 * 캡처된 차트 이미지를 선택된 AI(Groq 또는 Gemini)로 전송하여 기술적 분석을 받아오는 엔진
 */
class ChartAiAnalyzer {

    private val client = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(30, TimeUnit.SECONDS)
        .build()

    // 트레이더용 전문 프롬프트
    private val systemPrompt = """
        당신은 20년 경력의 주식 기술적 분석 및 차트 패턴 전문가입니다.
        사용자가 보낸 스마트폰 화면 캡처에서 '주식 차트 영역'을 찾아 다음 항목을 한국어로 간결하고 명확하게 분석하세요.
        (가독성을 위해 핵심 위주로 6~8줄 이내로 요약하세요)

        1. 📊 현재 추세: (강한 상승 / 완만한 상승 / 횡보 / 하락 전환 등)
        2. 🕯️ 캔들 & 이평선: 주요 캔들 패턴 및 이동평균선 배열 상태
        3. 🎯 주요 가격대: 단기 지지선과 저항선 부근
        4. 💡 대응 전략: 관망, 분할 접근, 리스크 관리 포인트 요약

        ※ 마지막 줄에 '※ 본 분석은 AI 참고용이며 투자 책임은 본인에게 있습니다.'를 반드시 포함하세요.
    """.trimIndent()

    suspend fun analyzeChart(bitmap: Bitmap, provider: AiProvider, apiKey: String): String = withContext(Dispatchers.IO) {
        if (apiKey.isBlank()) {
            return@withContext "⚠️ ${provider.name} API 키가 설정되지 않았습니다.\n앱을 열어 API 키를 먼저 입력해 주세요."
        }

        try {
            // 전송 속도 향상을 위해 이미지 크기 최적화 및 Base64 인코딩
            val base64Image = bitmapToBase64(bitmap)

            return@withContext when (provider) {
                AiProvider.GROQ -> callGroqVisionApi(base64Image, apiKey)
                AiProvider.GEMINI -> callGeminiVisionApi(base64Image, apiKey)
            }
        } catch (e: Exception) {
            return@withContext "❌ 분석 중 오류가 발생했습니다:\n${e.localizedMessage}"
        }
    }

    private fun bitmapToBase64(bitmap: Bitmap): String {
        // 해상도가 너무 크면 전송이 느려지므로 가로 1080px 기준으로 리사이징
        val maxWidth = 1080
        val scaledBitmap = if (bitmap.width > maxWidth) {
            val ratio = maxWidth.toFloat() / bitmap.width
            Bitmap.createScaledBitmap(bitmap, maxWidth, (bitmap.height * ratio).toInt(), true)
        } else {
            bitmap
        }

        val outputStream = ByteArrayOutputStream()
        scaledBitmap.compress(Bitmap.CompressFormat.JPEG, 80, outputStream)
        return Base64.encodeToString(outputStream.toByteArray(), Base64.NO_WRAP)
    }

    /**
     * Groq 초고속 Vision API 호출 (Llama-3.2 Vision 모델 사용)
     */
    private fun callGroqVisionApi(base64Image: String, apiKey: String): String {
        val url = "https://api.groq.com/openai/v1/chat/completions"

        val imageUrlObj = JSONObject().put("url", "data:image/jpeg;base64,$base64Image")
        val contentArray = JSONArray()
            .put(JSONObject().put("type", "text").put("text", systemPrompt))
            .put(JSONObject().put("type", "image_url").put("image_url", imageUrlObj))

        val messageObj = JSONObject()
            .put("role", "user")
            .put("content", contentArray)

        val requestBodyJson = JSONObject()
            .put("model", "llama-3.2-90b-vision-preview")
            .put("messages", JSONArray().put(messageObj))
            .put("temperature", 0.3)
            .put("max_tokens", 700)

        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(requestBodyJson.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            val responseStr = response.body?.string() ?: ""
            if (!response.isSuccessful) {
                return "Groq API 오류 (${response.code}): API 키를 확인해 주세요.\n$responseStr"
            }
            val json = JSONObject(responseStr)
            return json.getJSONArray("choices")
                .getJSONObject(0)
                .getJSONObject("message")
                .getString("content")
                .trim()
        }
    }

    /**
     * Google Gemini Vision API 호출 (Gemini 2.0 Flash 모델 사용)
     */
    private fun callGeminiVisionApi(base64Image: String, apiKey: String): String {
        val url = "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent?key=$apiKey"

        val inlineData = JSONObject()
            .put("mime_type", "image/jpeg")
            .put("data", base64Image)

        val partsArray = JSONArray()
            .put(JSONObject().put("text", systemPrompt))
            .put(JSONObject().put("inline_data", inlineData))

        val contentsArray = JSONArray()
            .put(JSONObject().put("parts", partsArray))

        val requestBodyJson = JSONObject()
            .put("contents", contentsArray)

        val request = Request.Builder()
            .url(url)
            .addHeader("Content-Type", "application/json")
            .post(requestBodyJson.toString().toRequestBody("application/json".toMediaType()))
            .build()

        client.newCall(request).execute().use { response ->
            val responseStr = response.body?.string() ?: ""
            if (!response.isSuccessful) {
                return "Gemini API 오류 (${response.code}): API 키를 확인해 주세요.\n$responseStr"
            }
            val json = JSONObject(responseStr)
            return json.getJSONArray("candidates")
                .getJSONObject(0)
                .getJSONObject("content")
                .getJSONArray("parts")
                .getJSONObject(0)
                .getString("text")
                .trim()
        }
    }
}
