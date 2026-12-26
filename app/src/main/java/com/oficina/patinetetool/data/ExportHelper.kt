package com.oficina.patinetetool.data

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.*

object ExportHelper {

    fun exportSamplesCsv(context: Context, profileName: String, samples: List<TelemetrySample>): File {
        val dir = File(context.getExternalFilesDir(null), "ensaios").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val file = File(dir, "ensaio_${profileName.replace(" ", "_")}_$stamp.csv")

        val allKeys = samples.flatMap { it.values.keys }.distinct()
        val sb = StringBuilder()
        sb.append("timestamp_ms,").append(allKeys.joinToString(",")).append("\n")
        for (s in samples) {
            sb.append(s.timestampMs)
            for (k in allKeys) {
                sb.append(",").append(s.values[k]?.toString() ?: "")
            }
            sb.append("\n")
        }
        file.writeText(sb.toString())
        return file
    }

    fun exportReportTxt(context: Context, profileName: String, report: String): File {
        val dir = File(context.getExternalFilesDir(null), "ensaios").apply { mkdirs() }
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val file = File(dir, "backup_${profileName.replace(" ", "_")}_$stamp.txt")
        file.writeText(report)
        return file
    }

    fun shareFile(context: Context, file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(Intent.createChooser(intent, "Compartilhar ensaio").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        })
    }
}
