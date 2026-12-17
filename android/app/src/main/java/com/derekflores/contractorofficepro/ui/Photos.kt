package com.derekflores.contractorofficepro.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.FileProvider
import com.derekflores.contractorofficepro.R
import com.derekflores.contractorofficepro.media.PhotoStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

data class Thumb(val id: String, val bitmap: Bitmap)

/** Take photo (camera app) + Choose photos (system photo picker). Hands back downscaled JPEG bytes. */
@Composable
fun PhotoButtons(remaining: Int, onAdd: (List<ByteArray>) -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    var cameraFile by remember { mutableStateOf<File?>(null) }

    fun handle(load: suspend () -> List<ByteArray>) = scope.launch {
        val added = withContext(Dispatchers.IO) { load() }
        if (added.isNotEmpty()) onAdd(added)
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(maxOf(2, remaining))) { uris ->
        handle { uris.take(remaining).mapNotNull { PhotoStore.prepare(context, it) } }
    }
    val singlePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) handle { listOfNotNull(PhotoStore.prepare(context, uri)) }
    }
    val camera = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { saved ->
        val file = cameraFile
        if (saved && file != null) handle { listOfNotNull(PhotoStore.prepare(file.readBytes())).also { file.delete() } }
    }

    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PhotoButton(stringResource(R.string.photos_take), Icons.Filled.PhotoCamera, remaining > 0, Modifier.weight(1f), "photo-take") {
            val dir = File(context.cacheDir, "camera").apply { mkdirs() }
            val file = File(dir, "capture-${System.currentTimeMillis()}.jpg")
            cameraFile = file
            cameraUri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
            camera.launch(cameraUri!!)
        }
        PhotoButton(stringResource(R.string.photos_choose), Icons.Filled.PhotoLibrary, remaining > 0, Modifier.weight(1f), "photo-choose") {
            val request = PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            if (remaining > 1) picker.launch(request) else singlePicker.launch(request)
        }
    }
}

@Composable
private fun PhotoButton(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, enabled: Boolean,
                        modifier: Modifier, tag: String, onClick: () -> Unit) {
    Column(
        modifier.heightIn(min = 76.dp).clip(RoundedCornerShape(16.dp)).background(Theme.colors.accentSoft)
            .border(1.dp, Theme.colors.border, RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick).padding(12.dp).testTag(tag),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Icon(icon, null, tint = Theme.colors.accent)
        Text(text, color = Theme.colors.accent, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
    }
}

/** Row of thumbnails; tap to view full screen, × to remove. */
@Composable
fun PhotoStrip(photos: List<Thumb>, onRemove: (String) -> Unit) {
    var viewing by remember { mutableStateOf<Bitmap?>(null) }
    Row(Modifier.horizontalScroll(rememberScrollState()).testTag("photo-strip"), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        photos.forEach { photo ->
            Box {
                Image(photo.bitmap.asImageBitmap(), null, contentScale = ContentScale.Crop,
                      modifier = Modifier.size(96.dp).clip(RoundedCornerShape(14.dp)).clickable { viewing = photo.bitmap })
                IconButton(onClick = { onRemove(photo.id) }, modifier = Modifier.align(Alignment.TopEnd).size(32.dp)) {
                    Icon(Icons.Filled.Close, stringResource(R.string.photos_remove), tint = Color.White,
                         modifier = Modifier.clip(CircleShape).background(Color.Black.copy(alpha = 0.55f)).padding(4.dp))
                }
            }
        }
    }
    viewing?.let { bitmap ->
        Dialog(onDismissRequest = { viewing = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            Box(Modifier.fillMaxSize().background(Color.Black).clickable { viewing = null }) {
                Image(bitmap.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
            }
        }
    }
}
