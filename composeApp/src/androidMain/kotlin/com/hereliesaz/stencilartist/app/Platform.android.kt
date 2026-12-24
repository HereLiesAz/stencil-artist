package com.hereliesaz.stencilartist.app

import android.app.Activity
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.IntentCompat
import com.hereliesaz.stencilartist.core.RgbaImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max

@Composable
actual fun rememberImagePicker(onPicked: (RgbaImage) -> Unit, onError: (String) -> Unit): () -> Unit {
    val context = LocalContext.current.applicationContext
    val scope = rememberCoroutineScope()
    val picked = rememberUpdatedState(onPicked)
    val failed = rememberUpdatedState(onError)
    // The system's own chooser: it needs no storage permission, and hands back only what was chosen.
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val image = withContext(Dispatchers.IO) { runCatching { decode(context, uri) }.getOrNull() }
            if (image != null) picked.value(image) else failed.value("Couldn't open that image.")
        }
    }
    return { launcher.launch("image/*") }
}

@Composable
actual fun rememberIncomingImage(onPicked: (RgbaImage) -> Unit, onError: (String) -> Unit) {
    val context = LocalContext.current.applicationContext
    val picked = rememberUpdatedState(onPicked)
    val failed = rememberUpdatedState(onError)
    val shared = IncomingShare.uri
    LaunchedEffect(shared) {
        if (shared == null) return@LaunchedEffect
        val image = withContext(Dispatchers.IO) { runCatching { decode(context, shared) }.getOrNull() }
        IncomingShare.consume()
        if (image != null) picked.value(image) else failed.value("Couldn't open that image.")
    }
}

/** Reads [uri] upright, in software, no larger than [MAX_WORKING_EDGE]. */
private fun decode(context: Context, uri: Uri): RgbaImage? {
    val bitmap = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        // ImageDecoder applies the photo's EXIF orientation itself.
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longest = max(info.size.width, info.size.height)
            if (longest > MAX_WORKING_EDGE) {
                val scale = MAX_WORKING_EDGE.toFloat() / longest
                decoder.setTargetSize(
                    max(1, (info.size.width * scale).toInt()),
                    max(1, (info.size.height * scale).toInt()),
                )
            }
        }
    } else {
        // API 26-27. BitmapFactory ignores EXIF, so the orientation is read and applied below (API 28+ does it in ImageDecoder).
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / (sample * 2) >= MAX_WORKING_EDGE) sample *= 2
        val decoded = context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        } ?: return null
        val longest = max(decoded.width, decoded.height)
        val scaled = if (longest <= MAX_WORKING_EDGE) decoded else {
            val scale = MAX_WORKING_EDGE.toFloat() / longest
            Bitmap.createScaledBitmap(decoded, max(1, (decoded.width * scale).toInt()), max(1, (decoded.height * scale).toInt()), true)
        }
        upright(scaled, exifOrientation(context, uri))
    }
    val argb = if (bitmap.config == Bitmap.Config.ARGB_8888) bitmap else bitmap.copy(Bitmap.Config.ARGB_8888, false)
    val pixels = IntArray(argb.width * argb.height)
    // getPixels returns straight (un-premultiplied) ARGB, which is what the pipeline takes.
    argb.getPixels(pixels, 0, argb.width, 0, 0, argb.width, argb.height)
    return RgbaImage(argb.width, argb.height, pixels)
}

/** The photo's EXIF orientation tag, or normal if it has none or cannot be read. */
private fun exifOrientation(context: Context, uri: Uri): Int = runCatching {
    context.contentResolver.openInputStream(uri)?.use {
        android.media.ExifInterface(it).getAttributeInt(
            android.media.ExifInterface.TAG_ORIENTATION, android.media.ExifInterface.ORIENTATION_NORMAL)
    }
}.getOrNull() ?: android.media.ExifInterface.ORIENTATION_NORMAL

/** [bitmap] turned and/or mirrored so it is upright for EXIF [orientation], as ImageDecoder does on API 28+. */
private fun upright(bitmap: Bitmap, orientation: Int): Bitmap {
    val matrix = android.graphics.Matrix()
    when (orientation) {
        android.media.ExifInterface.ORIENTATION_ROTATE_90 -> matrix.postRotate(90f)
        android.media.ExifInterface.ORIENTATION_ROTATE_180 -> matrix.postRotate(180f)
        android.media.ExifInterface.ORIENTATION_ROTATE_270 -> matrix.postRotate(270f)
        android.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> matrix.postScale(-1f, 1f)
        android.media.ExifInterface.ORIENTATION_FLIP_VERTICAL -> matrix.postScale(1f, -1f)
        android.media.ExifInterface.ORIENTATION_TRANSPOSE -> { matrix.postRotate(90f); matrix.postScale(-1f, 1f) }
        android.media.ExifInterface.ORIENTATION_TRANSVERSE -> { matrix.postRotate(270f); matrix.postScale(-1f, 1f) }
        else -> return bitmap
    }
    return Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
}

actual fun argbToImageBitmap(pixels: IntArray, width: Int, height: Int): ImageBitmap =
    Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888).asImageBitmap()

/** Enable via adb shell setprop log.tag.StencilPerf DEBUG; disabled at the normal INFO level. */
internal actual fun stencilPerformanceEnabled(): Boolean =
    android.util.Log.isLoggable("StencilPerf", android.util.Log.DEBUG)

/** Numeric and categorical diagnostics only, in local Android logcat. */
internal actual fun reportStencilPerformance(record: String) {
    android.util.Log.d("StencilPerf", record)
}

/** Debuggable builds fail fast on a Convey violation; release builds log it. */
@Composable
internal actual fun conveyStrictMode(): Boolean {
    val info = LocalContext.current.applicationInfo
    return (info.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
}

import android.app.Activity
import android.content.ContentResolver
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.IntentCompat

/**
 * A picture another app shared to Stencil Artist (`ACTION_SEND`, `image/*`), waiting to be opened, and who sent it.
 * GraffitiXR's Stencil tool is the one that does this; the finished StencilPack then goes straight back to it.
 */
object IncomingShare {
    /** GraffitiXR's application id. */
    const val GRAFFITIXR = "com.hereliesaz.graffitixr"

    /** The shared picture, until [rememberIncomingImage] has opened it. */
    var uri: Uri? by mutableStateOf(null)
        private set

    /** The package that sent the picture, when Android says (the launching app); kept until the next picture arrives. */
    var sender: String? = null
        private set

    /** Reads [intent]; ignores anything that is not an image share with a content URI. */
    fun accept(activity: Activity, intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND || intent.type?.startsWith("image/") != true) return
        val shared = IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java) ?: return
        if (shared.scheme != ContentResolver.SCHEME_CONTENT) return
        sender = activity.referrer?.takeIf { it.scheme == "android-app" }?.host
        uri = shared
    }

    /** The picture has been taken; stop offering it. */
    fun consume() { uri = null }

    /** Whether the finished stencil should go straight back to GraffitiXR. */
    val fromGraffitiXr: Boolean get() = sender == GRAFFITIXR
}
