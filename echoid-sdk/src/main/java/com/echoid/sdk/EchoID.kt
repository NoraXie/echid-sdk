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
    private var codeVerifier: String = ""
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

    /**
     * 启动验证流程 v5.0
     */
    fun startVerification(appName: String, packageName: String? = null, callback: Callback) {
        if (apiKey.isEmpty()) {
            callback.onError("SDK not initialized")
            return
        }

        // 生成 PKCE 凭证
        codeVerifier = EchoUtils.generateCodeVerifier()
        val codeChallenge = EchoUtils.generateCodeChallenge(codeVerifier)

        val json = JSONObject()
            .put("api_key", apiKey)
            .put("app_name", appName)
            .put("code_challenge", codeChallenge)
        
        packageName?.let { json.put("package_name", it) }

        val body = json.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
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
     * 提交 OTP 完成验证 v5.0
     */
    fun verifyOTP(token: String, otp: String, callback: Callback) {
        if (codeVerifier.isEmpty()) {
            callback.onError("Verification session not found or expired")
            return
        }

        val json = JSONObject()
            .put("token", token)
            .put("otp", otp)
            .put("code_verifier", codeVerifier)

        val body = json.toString().toRequestBody("application/json; charset=utf-8".toMediaType())
        val request = Request.Builder().url("$baseUrl/v1/verify").post(body).build()

        client.newCall(request).enqueue(object : okhttp3.Callback {
            override fun onFailure(call: Call, e: IOException) {
                mainHandler.post { callback.onError(e.message ?: "Network error") }
            }

            override fun onResponse(call: Call, response: Response) {
                val resp = response.body?.string()
                mainHandler.post {
                    if (response.isSuccessful && !resp.isNullOrEmpty()) {
                        val status = JSONObject(resp).optString("status")
                        if (status == "verified") {
                            callback.onSuccess(resp) // 返回完整的响应，包含 wa_id
                        } else {
                            callback.onError("Verification failed: $status")
                        }
                    } else {
                        val errorDetail = resp?.let { JSONObject(it).optString("detail") } ?: "Server error"
                        callback.onError("$errorDetail (${response.code})")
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