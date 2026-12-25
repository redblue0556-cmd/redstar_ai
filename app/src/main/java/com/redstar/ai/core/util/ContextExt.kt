package com.redstar.ai.core.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

tailrec fun Context?.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

fun Context.shareText(title: String, content: String) {
    val sendIntent = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_SUBJECT, title)
        putExtra(Intent.EXTRA_TEXT, content)
    }
    startActivity(Intent.createChooser(sendIntent, title))
}

fun Context.copyToClipboard(label: String, text: String) {
    val cm = getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
    cm.setPrimaryClip(android.content.ClipData.newPlainText(label, text))
    Toast.makeText(this, "Disalin ke clipboard", Toast.LENGTH_SHORT).show()
}

fun formatRelativeDateGroup(timestampMillis: Long): String {
    val now = System.currentTimeMillis()
    val diffDays = ((now - timestampMillis) / (1000L * 60 * 60 * 24)).toInt()
    return when {
        diffDays <= 0 -> "Hari Ini"
        diffDays == 1 -> "Kemarin"
        diffDays <= 7 -> "7 Hari Terakhir"
        else -> SimpleDateFormat("MMMM yyyy", Locale("id", "ID")).format(Date(timestampMillis))
    }
}

fun formatTimeShort(timestampMillis: Long): String =
    SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(timestampMillis))
