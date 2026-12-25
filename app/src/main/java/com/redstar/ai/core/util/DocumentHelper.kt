package com.redstar.ai.core.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import java.io.BufferedReader
import java.io.InputStreamReader

data class LoadedDocument(
    val name: String,
    val mimeType: String,
    val textContent: String = "",
    val previewBitmap: Bitmap? = null,
    val pageCount: Int = 1
)

/**
 * Safely reads user-selected documents via Android Storage Access Framework (zero storage permissions).
 */
object DocumentHelper {
    fun loadFromUri(context: Context, uri: Uri): LoadedDocument {
        val resolver = context.contentResolver
        val mime = resolver.getType(uri) ?: "application/octet-stream"
        var displayName = "Dokumen"
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0) displayName = c.getString(idx) ?: displayName
            }
        }

        return when {
            mime.startsWith("image/") -> {
                val bmp = resolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it) }
                LoadedDocument(name = displayName, mimeType = mime, previewBitmap = bmp?.let { scaleDown(it, 1280) })
            }
            mime == "application/pdf" || displayName.endsWith(".pdf", ignoreCase = true) -> {
                val pfd = resolver.openFileDescriptor(uri, "r")
                if (pfd != null) {
                    pfd.use {
                        PdfRenderer(it).use { renderer ->
                            val count = renderer.pageCount
                            val page = renderer.openPage(0)
                            val bmp = Bitmap.createBitmap(
                                page.width.coerceAtLeast(1),
                                page.height.coerceAtLeast(1),
                                Bitmap.Config.ARGB_8888
                            )
                            bmp.eraseColor(android.graphics.Color.WHITE)
                            page.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                            page.close()
                            LoadedDocument(
                                name = displayName,
                                mimeType = "application/pdf",
                                previewBitmap = scaleDown(bmp, 1280),
                                pageCount = count
                            )
                        }
                    }
                } else {
                    LoadedDocument(name = displayName, mimeType = mime)
                }
            }
            else -> {
                val text = resolver.openInputStream(uri)?.use { input ->
                    BufferedReader(InputStreamReader(input, Charsets.UTF_8)).readText().take(20_000)
                }.orEmpty()
                LoadedDocument(name = displayName, mimeType = mime, textContent = text)
            }
        }
    }

    fun scaleDown(bitmap: Bitmap, maxDimension: Int): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val maxSide = maxOf(w, h)
        if (maxSide <= maxDimension) return bitmap
        val ratio = maxDimension.toFloat() / maxSide
        return Bitmap.createScaledBitmap(
            bitmap,
            (w * ratio).toInt().coerceAtLeast(1),
            (h * ratio).toInt().coerceAtLeast(1),
            true
        )
    }
}
