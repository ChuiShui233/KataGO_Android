package com.chuishui.katago

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import io.github.composefluent.FluentTheme
import io.github.composefluent.component.AccentButton
import io.github.composefluent.component.SubtleButton
import io.github.composefluent.component.Text
import io.moyuru.cropify.Cropify
import io.moyuru.cropify.CropifyOption
import io.moyuru.cropify.CropifySize
import io.moyuru.cropify.rememberCropifyState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal enum class CropTarget(val prefix: String, val maxEdge: Int) {
    Background("background_", 2560), Human("human_", 1024), Ai("ai_", 1024)
}

private fun Context.imageFolder() = File(filesDir, "personalization")

// Never delete a document owned by the picker or a path supplied by imported settings.
internal fun Context.removeCroppedImage(target: CropTarget, value: String) {
    val uri = Uri.parse(value)
    val name = uri.lastPathSegment ?: return
    if (!name.startsWith(target.prefix) || '/' in name) return
    val file = File(imageFolder(), name)
    if (Uri.fromFile(file) == uri) file.delete()
}

private fun Context.writeCrop(target: CropTarget, source: Bitmap): Uri {
    val avatar = target != CropTarget.Background
    val bitmap = if (avatar && maxOf(source.width, source.height) > 256) {
        Bitmap.createScaledBitmap(source, 256, 256, true)
    } else source
    val folder = imageFolder().apply { mkdirs() }
    // Publish only a completed file; distinct URIs also invalidate remembered previews.
    val file = File.createTempFile(target.prefix, if (avatar) ".png" else ".jpg", folder)
    try {
        val format = if (avatar) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        file.outputStream().use { check(bitmap.compress(format, 92, it)) }
        return Uri.fromFile(file)
    } catch (e: Exception) {
        file.delete()
        throw e
    }
}

/** Pass null to pick an image or a previously stored URI to re-crop it. */
@Composable
internal fun rememberImageCropper(target: CropTarget, onSaved: (String) -> Unit): (Uri?) -> Unit {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val publish by rememberUpdatedState(onSaved)
    var pending by remember { mutableStateOf<ImageBitmap?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun process(action: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                Toast.makeText(context, R.string.profile_image_error, Toast.LENGTH_SHORT).show()
            } finally {
                busy = false
            }
        }
    }

    fun load(uri: Uri) = process {
        pending = withContext(Dispatchers.IO) {
            // ImageDecoder respects EXIF orientation and downsamples before allocation.
            val source = ImageDecoder.createSource(context.contentResolver, uri)
            ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                val (w, h) = info.size.let { it.width to it.height }
                val edge = maxOf(w, h)
                if (edge > target.maxEdge) {
                    val ratio = target.maxEdge.toDouble() / edge
                    decoder.setTargetSize((w * ratio).toInt().coerceAtLeast(1), (h * ratio).toInt().coerceAtLeast(1))
                }
            }.asImageBitmap()
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri?.scheme == "content") load(uri)
    }
    pending?.let { image ->
        val config = LocalConfiguration.current
        val background = target == CropTarget.Background
        // Cropify stores y / x internally. Pass the two dimensions in display order.
        val frame = if (background) {
            CropifySize.FixedAspectRatio(config.screenWidthDp.coerceAtLeast(1), config.screenHeightDp.coerceAtLeast(1))
        } else CropifySize.FixedAspectRatio(1, 1)
        val state = rememberCropifyState()
        val dismiss: () -> Unit = { if (!busy) pending = null }
        Dialog(onDismissRequest = dismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Column(
                Modifier.fillMaxSize().background(FluentTheme.colors.background.mica.base)
                    .safeDrawingPadding().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    stringResource(if (background) R.string.profile_crop_background else R.string.profile_crop_avatar),
                    fontWeight = FontWeight.SemiBold, fontSize = 18.sp,
                )
                // Size the crop surface to the image itself: no letterboxed dark background around it.
                BoxWithConstraints(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    val imageAspect = image.width.toFloat() / image.height.toFloat()
                    val availableAspect = maxWidth.value / maxHeight.value.coerceAtLeast(1f)
                    val (cropWidth, cropHeight) = if (availableAspect > imageAspect) {
                        maxHeight * imageAspect to maxHeight
                    } else {
                        maxWidth to maxWidth / imageAspect
                    }
                    Cropify(
                        bitmap = image,
                        state = state,
                        modifier = Modifier.size(cropWidth, cropHeight).clip(RoundedCornerShape(8.dp)),
                        option = CropifyOption(
                            frameSize = frame,
                            backgroundColor = Color.Transparent,
                            // Keep the frame and grid, but do not dim the rest of the image with a dark mask.
                            maskAlpha = 0f,
                        ),
                        onImageCropped = { crop ->
                            process {
                                var staged: Uri? = null
                                try {
                                    withContext(Dispatchers.IO) { staged = context.writeCrop(target, crop.asAndroidBitmap()) }
                                    publish(checkNotNull(staged).toString())
                                    staged = null
                                    pending = null
                                } finally {
                                    staged?.let { context.removeCroppedImage(target, it.toString()) }
                                }
                            }
                        },
                    )
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
                    SubtleButton(onClick = dismiss, disabled = busy) { Text(stringResource(R.string.cancel)) }
                    AccentButton(onClick = { state.crop() }, disabled = busy) { Text(stringResource(R.string.confirm)) }
                }
            }
        }
    }
    return { uri -> if (!busy) { if (uri == null) picker.launch("image/*") else load(uri) } }
}
