package com.luwaklieuk.tunnel.core.config

import android.util.Base64
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

/**
 * Ambil kunci turunan per konfig dari server kunci
 * (Cloudflare Worker pemilik app) untuk .lwk v3.
 * Master secret tidak pernah ada di app/file; yang
 * diterima hanya kunci turunan satu config_id.
 * Gagal = null + sebab jujur, tidak ada jalan pintas.
 */
object ServerKeyClient {

    sealed class Result {
        data class Ok(val key: ByteArray) : Result()
        data class Fail(val reason: String) : Result()
    }

    fun fetchKey(keyServer: String, configId: String): Result {
        if (!keyServer.startsWith("https://")) {
            return Result.Fail("alamat server kunci tidak aman")
        }
        return try {
            val conn = URL("$keyServer/v1/key")
                .openConnection() as HttpURLConnection
            conn.requestMethod = "POST"
            conn.connectTimeout = 10_000
            conn.readTimeout = 10_000
            conn.doOutput = true
            conn.setRequestProperty("Content-Type", "application/json")
            val body = JSONObject()
                .put("config_id", configId).toString()
            conn.outputStream.use {
                it.write(body.toByteArray(Charsets.UTF_8))
            }
            val code = conn.responseCode
            val text = (if (code in 200..299) conn.inputStream
            else conn.errorStream)
                ?.bufferedReader()?.readText().orEmpty()
            conn.disconnect()
            if (code !in 200..299) {
                return Result.Fail(
                    when {
                        text.contains("secret_not_set") ->
                            "server kunci belum dipasang secret-nya"
                        code == 429 ->
                            "server kunci membatasi permintaan, coba lagi nanti"
                        else -> "server kunci menjawab $code"
                    }
                )
            }
            val key = Base64.decode(
                JSONObject(text).getString("key"), Base64.NO_WRAP
            )
            if (key.size != 32) {
                Result.Fail("kunci dari server tidak valid")
            } else {
                Result.Ok(key)
            }
        } catch (e: Exception) {
            Result.Fail(
                "tidak bisa menghubungi server kunci " +
                    "(perlu internet): ${e.javaClass.simpleName}"
            )
        }
    }
}
