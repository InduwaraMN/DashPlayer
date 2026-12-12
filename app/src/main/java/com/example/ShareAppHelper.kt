package com.example

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object ShareAppHelper {
    private const val TAG = "ShareAppHelper"

    fun getAppVersionName(context: Context): String {
        return try {
            val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    context.packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(context.packageName, 0)
            }
            info.versionName ?: "1.0"
        } catch (_: Exception) {
            "1.0"
        }
    }

    fun buildShareMessage(context: Context): String {
        val appName = try {
            context.getString(R.string.app_name)
        } catch (_: Exception) {
            "DashPlayer"
        }
        val version = getAppVersionName(context)
        return "Check out $appName (v$version) — an Android car cockpit dashboard with GPS speedometer, Spotify & YouTube media sync, trip tracking, and quick navigation.\n\nPackage: ${context.packageName}"
    }

    fun createShareTextIntent(context: Context): Intent {
        val appName = try {
            context.getString(R.string.app_name)
        } catch (_: Exception) {
            "DashPlayer"
        }
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Share $appName")
            putExtra(Intent.EXTRA_TEXT, buildShareMessage(context))
        }
        return Intent.createChooser(sendIntent, "Share $appName").apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun shareAppText(context: Context) {
        try {
            context.startActivity(createShareTextIntent(context))
        } catch (e: Exception) {
            Log.e(TAG, "Failed to launch text share chooser", e)
        }
    }

    fun prepareShareableApkFile(context: Context): File? {
        return try {
            val sourcePath = context.applicationInfo?.sourceDir ?: return null
            val sourceFile = File(sourcePath)
            if (!sourceFile.exists() || !sourceFile.canRead() || sourceFile.length() <= 0L) {
                return null
            }
            val shareDir = File(context.cacheDir, "shared_apk").apply { mkdirs() }
            val destFile = File(shareDir, "DashPlayer.apk")
            sourceFile.inputStream().use { input ->
                destFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }
            destFile
        } catch (e: Exception) {
            Log.w(TAG, "Could not prepare APK file for sharing", e)
            null
        }
    }

    fun createShareApkIntent(context: Context): Intent? {
        val apkFile = prepareShareableApkFile(context) ?: return null
        return try {
            val uri = FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                apkFile
            )
            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/vnd.android.package-archive"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "DashPlayer.apk")
                putExtra(Intent.EXTRA_TEXT, buildShareMessage(context))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            Intent.createChooser(sendIntent, "Share DashPlayer APK").apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Could not create APK share intent", e)
            null
        }
    }

    suspend fun shareAppApkOrFallback(context: Context): Boolean {
        val chooserIntent = withContext(Dispatchers.IO) {
            createShareApkIntent(context)
        }
        return if (chooserIntent != null) {
            try {
                context.startActivity(chooserIntent)
                true
            } catch (e: Exception) {
                Log.e(TAG, "Failed to launch APK share chooser, falling back to text", e)
                shareAppText(context)
                false
            }
        } else {
            shareAppText(context)
            false
        }
    }
}
