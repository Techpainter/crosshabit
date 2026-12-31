package app.habittracker

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * 5.13 (gelijk aan web cropper.tsx en avatar.tsx): een foto kiezen en bijsnijden. Slepen verschuift, knijpen zoomt.
 * Avatar: rond, 512 × 512 (wordt 192 bewaard). Achtergrond: staand kader zoals het scherm (1080 × 2400).
 */

const val PHOTO_MAX_MB = 20

/** Foto lezen, verkleind tot hoogstens [maxSide] aan de langste kant. Null bij een fout; [err] krijgt de melding. */
fun readPhoto(ctx: Context, uri: Uri, maxSide: Int = 3000, err: (String) -> Unit): Bitmap? {
    val size = runCatching { ctx.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } }.getOrNull() ?: -1L
    if (size > PHOTO_MAX_MB * 1024L * 1024L) { err(tr("person_background_too_big_0", PHOTO_MAX_MB)); return null }
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    runCatching { ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) } }
    if (bounds.outWidth <= 0) { err(tr("person_background_unreadable")); return null }
    var sample = 1; while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
    val bmp = runCatching { ctx.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } }.getOrNull()
    if (bmp == null) err(tr("person_background_unreadable"))
    return bmp
}

/** Fotokiezer van Android; na het kiezen [onPicked] met de (verkleinde) foto. */
@Composable fun rememberPhotoPicker(onPicked: (Bitmap) -> Unit): () -> Unit {
    val ctx = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) readPhoto(ctx, uri) { Ui.fb = it }?.let(onPicked)
    }
    return { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}

/** Uitsnede maken: [aspect] = breedte / hoogte van het kader; [circle] = rond (avatar). [onUse] krijgt het resultaat in [outW] breed. */
@Composable fun CropLayer(bmp: Bitmap, aspect: Float, circle: Boolean, outW: Int, title: String, onCancel: () -> Unit, onUse: (Bitmap) -> Unit) {
    val p = LocalPal.current; val density = LocalDensity.current
    BackHandler(onBack = onCancel)
    var box by remember { mutableStateOf(IntSize.Zero) }
    var scale by remember { mutableFloatStateOf(1f) }; var off by remember { mutableStateOf(Offset.Zero) }
    val img = remember(bmp) { bmp.asImageBitmap() }
    // kader: zo groot mogelijk met 24 dp rand
    val pad = with(density) { 24.dp.toPx() }
    val fw = if (box.width == 0) 1f else minOf(box.width - 2 * pad, (box.height - 2 * pad) * aspect)
    val fh = fw / aspect
    val base = maxOf(fw / bmp.width, fh / bmp.height)                    // kleinste schaal: de foto vult het kader
    fun clamp(o: Offset, s: Float): Offset {
        val w = bmp.width * base * s; val h = bmp.height * base * s
        return Offset(o.x.coerceIn(-(w - fw) / 2, (w - fw) / 2), o.y.coerceIn(-(h - fh) / 2, (h - fh) / 2))
    }
    Column(Modifier.fillMaxSize().background(Color.Black).clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { }
        .windowInsetsPadding(WindowInsets.safeDrawing).semantics { paneTitle = title }.testTag("bijsnijden")) {
        Text(title, color = Color.White, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(16.dp))
        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().onSizeChanged { box = it }
            .pointerInput(bmp, fw) { detectTransformGestures { _, pan, zoom, _ -> val s = (scale * zoom).coerceIn(1f, 5f); scale = s; off = clamp(off + pan, s) } }
            .semantics { contentDescription = tr("crop_frame_desc") }, contentAlignment = Alignment.Center) {
            Image(img, null, Modifier.size(with(density) { (bmp.width * base).toDp() }, with(density) { (bmp.height * base).toDp() })
                .graphicsLayer { scaleX = scale; scaleY = scale; translationX = off.x; translationY = off.y }, contentScale = ContentScale.FillBounds)
            Canvas(Modifier.fillMaxSize()) {
                val left = (size.width - fw) / 2; val top = (size.height - fh) / 2
                val hole = Path().apply { if (circle) addOval(androidx.compose.ui.geometry.Rect(left, top, left + fw, top + fh)) else addRect(androidx.compose.ui.geometry.Rect(left, top, left + fw, top + fh)) }
                clipPath(hole, ClipOp.Difference) { drawRect(Color.Black.copy(alpha = .55f)) }
                if (circle) drawOval(Color.White, Offset(left, top), Size(fw, fh), style = Stroke(2.dp.toPx()))
                else drawRect(Color.White, Offset(left, top), Size(fw, fh), style = Stroke(2.dp.toPx()))
            }
        }
        Text(tr("person_avatar_crop_hint"), color = Color.White.copy(alpha = .8f), fontSize = 13.sp, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            Btn(tr("cancel"), onClick = onCancel)
            Btn("✓  " + tr("crop_use"), primary = true, modifier = Modifier.testTag("bijsnijden-gebruik")) {
                // het deel van de foto binnen het kader
                val s = base * scale
                val cx = bmp.width / 2f - off.x / s; val cy = bmp.height / 2f - off.y / s
                val sw = fw / s; val sh = fh / s
                val x = (cx - sw / 2).toInt().coerceIn(0, bmp.width - 1); val y = (cy - sh / 2).toInt().coerceIn(0, bmp.height - 1)
                val w = sw.toInt().coerceIn(1, bmp.width - x); val h = sh.toInt().coerceIn(1, bmp.height - y)
                val part = Bitmap.createBitmap(bmp, x, y, w, h)
                onUse(Bitmap.createScaledBitmap(part, outW, (outW / aspect).toInt(), true))
            }
        }
    }
}

/* ---------------- eigen avatar (gelijk aan web avatar.tsx) ---------------- */

object OwnAvatars {
    var version by mutableIntStateOf(0)
    private fun file(ctx: Context, personId: String) = java.io.File(java.io.File(ctx.filesDir, "avatars").apply { mkdirs() }, personId.replace(Regex("[^A-Za-z0-9_-]"), "_") + ".jpg")
    fun has(ctx: Context, personId: String) = file(ctx, personId).isFile
    fun path(ctx: Context, personId: String) = file(ctx, personId).path
    fun save(ctx: Context, personId: String, bmp: Bitmap) {
        file(ctx, personId).outputStream().use { Bitmap.createScaledBitmap(bmp, 192, 192, true).compress(Bitmap.CompressFormat.JPEG, 88, it) }; Images.drop(path(ctx, personId)); version++
    }
    fun removeEverything(ctx: Context) { java.io.File(ctx.filesDir, "avatars").listFiles()?.forEach { it.delete() }; Images.clear(); version++ }
    fun remove(ctx: Context, personId: String) { file(ctx, personId).delete(); Images.drop(path(ctx, personId)); version++ }
}

/** Knopje in een rij: een kleine voorvertoning met daarnaast kiezen, wijzigen of verwijderen. */
@Composable fun PhotoThumb(path: String?, round: Boolean, size: androidx.compose.ui.unit.Dp, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current; val p = LocalPal.current
    // lint ziet de toewijzing aan value hieronder niet (vals alarm)
    @Suppress("ProduceStateDoesNotAssignValue")
    val img by produceState<androidx.compose.ui.graphics.ImageBitmap?>(null, path, Backdrop.version, OwnAvatars.version) { value = path?.let { Images.load(ctx, it, 300) } }
    val shape = if (round) androidx.compose.foundation.shape.CircleShape else RoundedCornerShape(8.dp)
    Box(modifier.size(size).graphicsLayer { this.shape = shape; clip = true }.background(p.chipBg), contentAlignment = Alignment.Center) {
        img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
    }
}
