package com.echoid.sdk

import android.content.Intent
import android.net.Uri
import android.os.Handler
import android.os.Looper
import okhttp3.*
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.io.IOException

object EchoID {
    private var apiKey: String = ""
    private var baseUrl: String = ""
    private val client = OkHttpClient()
    private val mainHandler = Handler(Looper.getMainLooper())

    interface Callback {
        fun onSuccess(result: String)
        fun onError(error: String)
    }

    fun initialize(key: String, url: String) {
        this.apiKey = key
        this.baseUrl = if (url.endsWith("/")) url.dropLast(1) else url
    }

    fun startVerification(phone: String, callback: Callback) {
        if (apiKey.isEmpty()) {
            callback.onError("SDK not initialized")
            return
        }

        val json = JSONObject().put("phone", phone).put("api_key", apiKey).toString()
        val body = json.toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder().url("$baseUrl/v1/init").post(body).build()

        client.newCall(request).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: Call, e: IOException) {
                mainHandler.post { callback.onError(e.message ?: "Network error") }
            }

            override fun onResponse(call: Call, response: Response) {
                val resp = response.body?.string()
                mainHandler.post {
                    if (response.isSuccessful && !resp.isNullOrEmpty()) {
                        val link = JSONObject(resp).optString("deep_link")
                        if (link.isNotEmpty()) callback.onSuccess(link)
                        else callback.onError("Empty link from server")
                    } else {
                        callback.onError("Server error: ${response.code}")
                    }
                }
            }
        })
    }

    /**
     * 解析重定向后的数据
     * 预期格式：echoid://login?token=xxxx&otp=1234
     */
    fun parseResult(intent: Intent?): Map<String, String>? {
        val data: Uri = intent?.data ?: return null

        if (data.scheme == "echoid" && data.host == "login") {
            val results = mutableMapOf<String, String>()

            // 提取 token 和 otp
            data.getQueryParameter("token")?.let { results["token"] = it }
            data.getQueryParameter("otp")?.let { results["otp"] = it }

            return if (results.isNotEmpty()) results else null
        }
        return null
    }
}