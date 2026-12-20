package com.ringgitwise.app.ui

import androidx.compose.animation.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Paint as AndroidPaint
import android.graphics.Matrix as AndroidMatrix
import android.net.Uri
import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import android.content.Intent
import android.content.ClipboardManager
import android.content.ClipData
import android.content.Context
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import kotlinx.coroutines.launch
import kotlin.math.atan2
import kotlin.math.hypot
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import com.ringgitwise.app.BuildConfig
import java.io.ByteArrayOutputStream
import java.io.File
import java.text.SimpleDateFormat
import java.util.*
import kotlin.math.min

@Composable
fun InteractiveImageCropperDialog(
    sourceBitmap: Bitmap,
    isCircle: Boolean,
    title: String,
    onConfirm: (Bitmap) -> Unit,
    onDismiss: () -> Unit
) {
    var scale by remember { mutableFloatStateOf(1.0f) }
    var offset by remember { mutableStateOf(Offset.Zero) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true
        )
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            val canvasWidth = constraints.maxWidth.toFloat()
            val canvasHeight = constraints.maxHeight.toFloat()

            // Calculate framing window / cutout bounds in exact canvas pixels
            val cutoutRect = remember(canvasWidth, canvasHeight, isCircle) {
                if (isCircle) {
                    val size = minOf(canvasWidth, canvasHeight) * 0.72f
                    val left = (canvasWidth - size) / 2f
                    val top = (canvasHeight - size) / 2f
                    Rect(left, top, left + size, top + size)
                } else {
                    val screenAspect = canvasWidth / canvasHeight
                    var cutH = canvasHeight * 0.70f
                    var cutW = cutH * screenAspect
                    if (cutW > canvasWidth * 0.85f) {
                        cutW = canvasWidth * 0.85f
                        cutH = cutW / screenAspect
                    }
                    val left = (canvasWidth - cutW) / 2f
                    val top = (canvasHeight - cutH) / 2f
                    Rect(left, top, left + cutW, top + cutH)
                }
            }

            // Base scale so the source image initially covers the entire crop frame
            val baseScale = remember(sourceBitmap, cutoutRect) {
                maxOf(
                    cutoutRect.width / sourceBitmap.width.toFloat(),
                    cutoutRect.height / sourceBitmap.height.toFloat()
                )
            }

            // The picture always fills the frame, so the crop can never include empty edges
            fun clamp(o: Offset): Offset {
                val maxX = ((sourceBitmap.width * baseScale * scale - cutoutRect.width) / 2f).coerceAtLeast(0f)
                val maxY = ((sourceBitmap.height * baseScale * scale - cutoutRect.height) / 2f).coerceAtLeast(0f)
                return Offset(o.x.coerceIn(-maxX, maxX), o.y.coerceIn(-maxY, maxY))
            }

            // Exact layout geometry in canvas pixels
            val totalScale = baseScale * scale
            val imgW = sourceBitmap.width * totalScale
            val imgH = sourceBitmap.height * totalScale
            val imgLeft = cutoutRect.center.x - (imgW / 2f) + offset.x
            val imgTop = cutoutRect.center.y - (imgH / 2f) + offset.y

            // Single unified Canvas: direct drawing prevents any ContentScale/graphicsLayer offset bugs!
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .pointerInput(cutoutRect, baseScale) {
                        detectTransformGestures { _, pan, zoom, _ ->
                            scale = (scale * zoom).coerceIn(1f, 5f)
                            offset = clamp(offset + pan)
                        }
                    }
            ) {
                // 1. Draw source image at exact pixel coordinates
                drawImage(
                    image = sourceBitmap.asImageBitmap(),
                    dstOffset = IntOffset(imgLeft.roundToInt(), imgTop.roundToInt()),
                    dstSize = IntSize(imgW.roundToInt(), imgH.roundToInt()),
                    filterQuality = FilterQuality.Low
                )

                // 2. Draw scrim & cutout
                val outerPath = Path().apply {
                    addRect(Rect(0f, 0f, size.width, size.height))
                }
                val cutoutPath = Path().apply {
                    if (isCircle) {
                        addOval(cutoutRect)
                    } else {
                        addRoundRect(RoundRect(cutoutRect, CornerRadius(24f, 24f)))
                    }
                }
                val scrimPath = Path().apply {
                    op(outerPath, cutoutPath, PathOperation.Difference)
                }
                // Dimmed backdrop outside cutout
                drawPath(scrimPath, color = Color.Black.copy(alpha = 0.72f))

                // 3. Draw border outline & alignment guides
                if (isCircle) {
                    drawCircle(
                        color = Color.White.copy(alpha = 0.9f),
                        radius = cutoutRect.width / 2f,
                        center = cutoutRect.center,
                        style = Stroke(width = 2.5.dp.toPx())
                    )
                    val r = cutoutRect.width / 2f
                    val c = cutoutRect.center
                    drawLine(
                        color = Color.White.copy(alpha = 0.25f),
                        start = Offset(c.x - r * 0.45f, c.y),
                        end = Offset(c.x + r * 0.45f, c.y),
                        strokeWidth = 1.dp.toPx()
                    )
                    drawLine(
                        color = Color.White.copy(alpha = 0.25f),
                        start = Offset(c.x, c.y - r * 0.45f),
                        end = Offset(c.x, c.y + r * 0.45f),
                        strokeWidth = 1.dp.toPx()
                    )
                } else {
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.9f),
                        topLeft = cutoutRect.topLeft,
                        size = cutoutRect.size,
                        cornerRadius = CornerRadius(24f, 24f),
                        style = Stroke(width = 2.5.dp.toPx())
                    )
                    val stepX = cutoutRect.width / 3f
                    val stepY = cutoutRect.height / 3f
                    for (i in 1..2) {
                        drawLine(
                            color = Color.White.copy(alpha = 0.22f),
                            start = Offset(cutoutRect.left + stepX * i, cutoutRect.top),
                            end = Offset(cutoutRect.left + stepX * i, cutoutRect.bottom),
                            strokeWidth = 1.dp.toPx()
                        )
                        drawLine(
                            color = Color.White.copy(alpha = 0.22f),
                            start = Offset(cutoutRect.left, cutoutRect.top + stepY * i),
                            end = Offset(cutoutRect.right, cutoutRect.top + stepY * i),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
                }
            }

            // Top Bar
            Surface(
                color = Color.Black.copy(alpha = 0.65f),
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = "Close", tint = Color.White)
                        }
                        Spacer(modifier = Modifier.width(6.dp))
                        Column {
                            Text(
                                title,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                            Text(
                                "Drag to move, pinch to zoom",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White.copy(alpha = 0.75f)
                            )
                        }
                    }
                    TextButton(onClick = {
                        scale = 1.0f
                        offset = Offset.Zero
                    }) {
                        Text("Reset", color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Bottom Action Bar
            Surface(
                color = Color.Black.copy(alpha = 0.75f),
                shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Zoom Slider for fine thumb adjustments
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.ZoomOut, contentDescription = null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
                        Slider(
                            value = scale,
                            onValueChange = { scale = it; offset = clamp(offset) },
                            valueRange = 1f..5f,
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 10.dp),
                            colors = SliderDefaults.colors(
                                thumbColor = Color.White,
                                activeTrackColor = MaterialTheme.colorScheme.primary
                            )
                        )
                        Icon(Icons.Default.ZoomIn, contentDescription = null, tint = Color.White.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f),
                            shape = CircleShape,
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White)
                        ) {
                            Text("Cancel")
                        }

                        Button(
                            onClick = {
                                val targetW: Int
                                val targetH: Int
                                if (isCircle) {
                                    targetW = 512
                                    targetH = 512
                                } else {
                                    targetW = 1080
                                    targetH = (1080f * (cutoutRect.height / cutoutRect.width)).toInt().coerceIn(1080, 2400)
                                }

                                // 100% exact pixel correspondence between Canvas dstOffset and crop matrix!
                                val srcLeft = (cutoutRect.left - imgLeft) / totalScale
                                val srcTop = (cutoutRect.top - imgTop) / totalScale
                                val srcWidth = cutoutRect.width / totalScale
                                val srcHeight = cutoutRect.height / totalScale

                                try {
                                    val cropped = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
                                    val canvas = AndroidCanvas(cropped)
                                    val matrix = AndroidMatrix().apply {
                                        postTranslate(-srcLeft, -srcTop)
                                        postScale(targetW.toFloat() / srcWidth, targetH.toFloat() / srcHeight)
                                    }
                                    val paint = AndroidPaint(AndroidPaint.FILTER_BITMAP_FLAG or AndroidPaint.ANTI_ALIAS_FLAG)
                                    canvas.drawBitmap(sourceBitmap, matrix, paint)
                                    onConfirm(cropped)
                                } catch (_: Throwable) {
                                    onConfirm(sourceBitmap)
                                }
                            },
                            modifier = Modifier.weight(1.3f),
                            shape = CircleShape
                        ) {
                            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (isCircle) "Use photo" else "Use wallpaper", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
