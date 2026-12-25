package com.redstar.ai.core.util

import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.ServerException
import kotlinx.coroutines.TimeoutCancellationException
import java.io.IOException
import java.net.UnknownHostException

/**
 * Translates low-level network, auth, quota, and AI exceptions into clear, friendly Indonesian messages.
 * Never exposes raw JSON payloads as the primary message.
 */
object ErrorMapper {
    fun toUserMessage(error: Throwable): String {
        val raw = error.message.orEmpty()
        val lower = raw.lowercase()
        return when {
            error is TimeoutCancellationException || error is RequestTimeoutException ||
                "timeout" in lower || "deadline exceeded" in lower ->
                "Waktu koneksi habis. Server AI membutuhkan waktu terlalu lama, silakan coba lagi."
            error is QuotaExceededException || "429" in lower || "quota" in lower ||
                "resource_exhausted" in lower || "rate limit" in lower ->
                "Batas penggunaan AI tercapai atau kuota provider tidak tersedia."
            "401" in lower || "403" in lower || "app check" in lower || "unauthenticated" in lower ->
                "Autentikasi layanan bermasalah. Pastikan layanan Firebase & App Check telah terkonfigurasi."
            "model" in lower && ("not found" in lower || "unavailable" in lower || "404" in lower) ->
                "Model AI tidak tersedia saat ini. Silakan pilih model lain."
            error is UnknownHostException || error is IOException ||
                "unable to resolve host" in lower || "network" in lower || "failed to connect" in lower ->
                "Tidak dapat terhubung ke server. Periksa koneksi internet kamu."
            error is ServerException || "500" in lower || "503" in lower || "overloaded" in lower ->
                "Server sedang mengalami gangguan sementara. Silakan coba beberapa saat lagi."
            raw.trimStart().startsWith("{") ->
                "Terjadi kendala saat memproses permintaan AI. Silakan coba lagi."
            raw.isNotBlank() -> raw.take(180)
            else -> "Terjadi kesalahan tidak dikenal. Silakan coba lagi."
        }
    }
}
