package com.example.jar

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.net.Uri
import android.util.Base64
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.io.File
import java.io.FileOutputStream
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/**
 * Hologram face detection result. Null when the detector found no face.
 * Stored as a plain data class so the drawing code does not depend on ML Kit.
 */
data class HologramFace(
    val mouthCenterX: Float,
    val mouthCenterY: Float,
    val mouthWidth: Float,
    val mouthHeight: Float,
    val leftEyeX: Float,
    val leftEyeY: Float,
    val rightEyeX: Float,
    val rightEyeY: Float,
    val faceCenterX: Float,
    val faceCenterY: Float,
    val faceWidth: Float,
    val faceHeight: Float
)

/** Small holder for the hologram image and detected face. */
data class HologramState(
    val imageFile: File? = null,
    val bitmap: ImageBitmap? = null,
    val face: HologramFace? = null,
    val status: String = ""
)

/**
 * Attempts to detect one face in the saved hologram picture using ML Kit.
 * Returns null when no face is found or the detector is unavailable.
 * The mouth/eye landmarks are in normalized coordinates (0..1) relative to the image.
 */
fun detectHologramFace(context: Context, file: File): HologramFace? {
    return try {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, options)
        val w = options.outWidth
        val h = options.outHeight
        if (w <= 0 || h <= 0) return null

        val detector = com.google.mlkit.vision.face.FaceDetection.getClient(
            com.google.mlkit.vision.common.InputImage.fromFilePath(context, Uri.fromFile(file))
        )
        val task = detector.process(com.google.mlkit.vision.common.InputImage.fromFilePath(context, Uri.fromFile(file)))
        val result = com.google.android.gms.tasks.Tasks.await(task, 3, java.util.concurrent.TimeUnit.SECONDS)
        @Suppress("UNCHECKED_CAST")
        val faces = result as List<com.google.mlkit.vision.face.Face>
        if (faces.isEmpty()) {
            detector.close()
            return null
        }
        val f = faces[0]
        val mouth = f.getLandmark(com.google.mlkit.vision.face.FaceLandmark.MOUTH_BOTTOM)
            ?: f.getLandmark(com.google.mlkit.vision.face.FaceLandmark.MOUTH_RIGHT)
            ?: f.getLandmark(com.google.mlkit.vision.face.FaceLandmark.MOUTH_LEFT)
        val leftEye = f.getLandmark(com.google.mlkit.vision.face.FaceLandmark.LEFT_EYE)
        val rightEye = f.getLandmark(com.google.mlkit.vision.face.FaceLandmark.RIGHT_EYE)
        detector.close()
        if (mouth == null) return null

        val mouthX = mouth.position.x / w
        val mouthY = mouth.position.y / h
        // Estimate mouth box relative to face box.
        val faceW = (f.boundingBox.width().toFloat() / w).coerceIn(0.05f, 1f)
        val faceH = (f.boundingBox.height().toFloat() / h).coerceIn(0.05f, 1f)
        val faceCX = ((f.boundingBox.left + f.boundingBox.right) / 2f) / w
        val faceCY = ((f.boundingBox.top + f.boundingBox.bottom) / 2f) / h
        val mw = faceW * 0.38f
        val mh = faceH * 0.145f
        val lx = ((leftEye?.position?.x ?: (faceCX - faceW * 0.18f) * w) / w).toFloat()
        val ly = ((leftEye?.position?.y ?: (faceCY - faceH * 0.12f) * h) / h).toFloat()
        val rx = ((rightEye?.position?.x ?: (faceCX + faceW * 0.18f) * w) / w).toFloat()
        val ry = ((rightEye?.position?.y ?: (faceCY - faceH * 0.12f) * h) / h).toFloat()
        HologramFace(
            mouthCenterX = mouthX,
            mouthCenterY = mouthY,
            mouthWidth = mw,
            mouthHeight = mh,
            leftEyeX = lx,
            leftEyeY = ly,
            rightEyeX = rx,
            rightEyeY = ry,
            faceCenterX = faceCX,
            faceCenterY = faceCY,
            faceWidth = faceW,
            faceHeight = faceH
        )
    } catch (_: Throwable) {
        null
    }
}

/** Loads the saved hologram picture, detecting its face once. Runs off the main thread. */
private suspend fun loadHologramState(context: Context, file: File?): HologramState {
    if (file == null || !file.exists()) return HologramState()
    return try {
        val bmp = BitmapFactory.decodeFile(file.absolutePath)
            ?: return HologramState(imageFile = file, status = "Hologram picture could not be loaded")
        val face = detectHologramFace(context, file)
        HologramState(
            imageFile = file,
            bitmap = bmp.asImageBitmap(),
            face = face,
            status = if (face == null) "No face detected, using a pulsing glow" else "Face detected, mouth will animate"
        )
    } catch (_: Throwable) {
        HologramState(imageFile = file, status = "Hologram picture could not be loaded")
    }
}

@Composable
fun HomeHologram(
    modifier: Modifier = Modifier,
    hologramColor: Color,
    intensity: Float = 0.8f,
    mouthStrength: Float = 0.9f,
    sizeFraction: Float = 0.85f,
    offsetX: Float = 0f,
    offsetY: Float = 0f,
    fullScreen: Boolean = false,
    showBaseRing: Boolean = true,
    speaking: Boolean = false,
    imageFile: File? = null,
    onStatus: (String) -> Unit = {}
) {
    val context = LocalContext.current
    var state by remember { mutableStateOf(HologramState()) }

    LaunchedEffect(imageFile?.absolutePath) {
        state = loadHologramState(context, imageFile)
        onStatus(state.status)
    }

    // Smooth mouth amplitude driven by the engine's speaking state.
    var mouth by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(speaking) {
        if (speaking) {
            while (true) {
                mouth = 0.45f + 0.55f * abs(sin(System.currentTimeMillis() / 95f).toFloat())
                delay(60)
            }
        } else {
            mouth = 0f
        }
    }

    val transition = rememberInfiniteTransition(label = "hologram")
    val floatY by transition.animateFloat(
        initialValue = -6f,
        targetValue = 6f,
        animationSpec = infiniteRepeatable(tween(3200, easing = LinearEasing), RepeatMode.Reverse),
        label = "float"
    )
    val flicker by transition.animateFloat(
        initialValue = 0.86f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(140, easing = LinearEasing), RepeatMode.Reverse),
        label = "flicker"
    )
    val scan by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "scan"
    )
    val blinkPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(4200, easing = LinearEasing), RepeatMode.Restart),
        label = "blink"
    )

    Box(modifier = modifier.fillMaxSize()) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height
            val cx = w / 2f + offsetX * w
            val cy = h / 2f + offsetY * h

            // Projection tint overlay.
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(
                        hologramColor.copy(alpha = 0.06f * intensity),
                        Color.Transparent,
                        hologramColor.copy(alpha = 0.10f * intensity)
                    )
                ),
                size = size
            )

            // Base ring + beam.
            val baseY = h - 70f
            if (showBaseRing) {
                drawOval(
                    color = hologramColor.copy(alpha = 0.55f * flicker),
                    topLeft = Offset(cx - 90f, baseY - 14f),
                    size = Size(180f, 28f),
                    style = Stroke(width = 3f)
                )
                drawOval(
                    color = hologramColor.copy(alpha = 0.18f * flicker),
                    topLeft = Offset(cx - 120f, baseY - 22f),
                    size = Size(240f, 44f),
                    style = Stroke(width = 1.5f)
                )
                val beamTop = baseY - min(h * 0.55f, 420f)
                drawPath(
                    path = Path().apply {
                        moveTo(cx - 90f, baseY)
                        lineTo(cx - 40f, beamTop)
                        lineTo(cx + 40f, beamTop)
                        lineTo(cx + 90f, baseY)
                        close()
                    },
                    brush = Brush.verticalGradient(
                        listOf(
                            hologramColor.copy(alpha = 0.16f * intensity),
                            Color.Transparent
                        ),
                        startY = baseY,
                        endY = beamTop
                    )
                )
            }

            // Floating projection body.
            val bodyTop = cy - h * 0.22f + floatY
            val bodyH = h * 0.44f
            val fl = flicker.coerceIn(0f, 1f)

            if (state.bitmap != null && state.face != null) {
                drawHologramPicture(
                    image = state.bitmap,
                    face = state.face,
                    cx = cx,
                    top = bodyTop,
                    boxH = bodyH,
                    sizeFraction = sizeFraction,
                    color = hologramColor,
                    mouth = mouth * mouthStrength,
                    blink = blinkPhase,
                    alpha = fl,
                    intensity = intensity,
                    scan = scan,
                    fullScreen = fullScreen
                )
            } else if (state.bitmap != null && state.face == null) {
                // Picture without detectable face: simple mouth overlay on a pulsing glow.
                drawPulsingGlow(cx, cy + floatY, bodyH, hologramColor, fl, intensity, mouth)
                drawPictureFallback(
                    image = state.bitmap,
                    cx = cx,
                    top = bodyTop,
                    boxH = bodyH,
                    sizeFraction = sizeFraction,
                    color = hologramColor,
                    mouth = mouth * mouthStrength,
                    alpha = fl,
                    scan = scan,
                    intensity = intensity
                )
            } else {
                drawDefaultHead(
                    cx = cx,
                    cy = cy + floatY,
                    boxH = bodyH,
                    color = hologramColor,
                    mouth = mouth * mouthStrength,
                    blink = blinkPhase,
                    alpha = fl,
                    intensity = intensity,
                    scan = scan,
                    sizeFraction = sizeFraction
                )
            }

            // Edge glow + scan lines.
            drawScanLines(hologramColor, intensity, scan, w, h)
        }
    }
}

private fun DrawScope.drawDefaultHead(
    cx: Float,
    cy: Float,
    boxH: Float,
    color: Color,
    mouth: Float,
    blink: Float,
    alpha: Float,
    intensity: Float,
    scan: Float,
    sizeFraction: Float
) {
    val s = boxH * sizeFraction
    val headW = s * 0.62f
    val headH = s * 0.86f
    val top = cy - headH / 2f
    val a = alpha * (0.82f + 0.18f * intensity)

    // Soft glow behind the head.
    drawCircle(
        brush = Brush.radialGradient(
            listOf(color.copy(alpha = 0.28f * intensity * a), Color.Transparent),
            center = Offset(cx, cy),
            radius = headH * 0.85f
        ),
        radius = headH * 0.85f,
        center = Offset(cx, cy)
    )

    // Head outline (stylized angular face).
    val head = Path().apply {
        moveTo(cx, top)
        cubicTo(cx + headW * 0.55f, top, cx + headW * 0.62f, top + headH * 0.22f, cx + headW * 0.54f, top + headH * 0.42f)
        cubicTo(cx + headW * 0.50f, top + headH * 0.62f, cx + headW * 0.30f, top + headH * 0.86f, cx, top + headH)
        cubicTo(cx - headW * 0.30f, top + headH * 0.86f, cx - headW * 0.50f, top + headH * 0.62f, cx - headW * 0.54f, top + headH * 0.42f)
        cubicTo(cx - headW * 0.62f, top + headH * 0.22f, cx - headW * 0.55f, top, cx, top)
        close()
    }
    drawPath(head, color = color.copy(alpha = 0.95f * a), style = Stroke(width = 3f))
    drawPath(head, color = color.copy(alpha = 0.10f * intensity * a))

    // Shoulders / figure base.
    drawPath(
        Path().apply {
            moveTo(cx - headW * 0.95f, top + headH * 1.18f)
            cubicTo(cx - headW * 0.9f, top + headH * 0.95f, cx - headW * 0.4f, top + headH * 0.9f, cx, top + headH * 0.94f)
            cubicTo(cx + headW * 0.4f, top + headH * 0.9f, cx + headW * 0.9f, top + headH * 0.95f, cx + headW * 0.95f, top + headH * 1.18f)
        },
        color = color.copy(alpha = 0.7f * a),
        style = Stroke(width = 2.5f)
    )

    // Eyes with blink.
    val eyeY = top + headH * 0.40f
    val eyeW = headW * 0.13f
    val eyeH = headH * 0.045f * (if (blink > 0.93f) 0.15f else 1f)
    val eyeAlpha = color.copy(alpha = 0.9f * a)
    drawRoundRect(
        color = eyeAlpha,
        topLeft = Offset(cx - headW * 0.30f - eyeW / 2f, eyeY - eyeH / 2f),
        size = Size(eyeW, eyeH),
        cornerRadius = CornerRadius(eyeH / 2f, eyeH / 2f)
    )
    drawRoundRect(
        color = eyeAlpha,
        topLeft = Offset(cx + headW * 0.30f - eyeW / 2f, eyeY - eyeH / 2f),
        size = Size(eyeW, eyeH),
        cornerRadius = CornerRadius(eyeH / 2f, eyeH / 2f)
    )

    // Mouth (grows while speaking).
    val mouthW = headW * 0.34f
    val mouthBase = headH * 0.035f
    val mouthH = mouthBase + headH * 0.12f * mouth
    drawRoundRect(
        color = color.copy(alpha = 0.95f * a),
        topLeft = Offset(cx - mouthW / 2f, top + headH * 0.60f - mouthH / 2f),
        size = Size(mouthW, mouthH),
        cornerRadius = CornerRadius(mouthH / 2f, mouthH / 2f)
    )
    if (mouth > 0.25f) {
        // Sound rings from the mouth.
        val ringR = headW * 0.22f + headW * 0.14f * mouth
        drawCircle(
            color = color.copy(alpha = 0.35f * mouth * a),
            radius = ringR,
            center = Offset(cx, top + headH * 0.60f),
            style = Stroke(width = 2f)
        )
    }

    // Scan-line sweep across the head.
    clipRect(cx - headW, top, cx + headW, top + headH) {
        val sy = top + headH * scan
        drawRect(
            brush = Brush.verticalGradient(
                listOf(Color.Transparent, color.copy(alpha = 0.35f * intensity * a), Color.Transparent),
                startY = sy - 18f,
                endY = sy + 18f
            ),
            topLeft = Offset(cx - headW, sy - 18f),
            size = Size(headW * 2f, 36f)
        )
    }
}

private fun DrawScope.drawHologramPicture(
    image: ImageBitmap,
    face: HologramFace,
    cx: Float,
    top: Float,
    boxH: Float,
    sizeFraction: Float,
    color: Color,
    mouth: Float,
    blink: Float,
    alpha: Float,
    intensity: Float,
    scan: Float,
    fullScreen: Boolean
) {
    val a = alpha * (0.82f + 0.18f * intensity)
    val imgW = image.width.toFloat()
    val imgH = image.height.toFloat()
    val targetH = boxH * sizeFraction
    val scale = targetH / imgH
    val targetW = imgW * scale
    val left = cx - targetW / 2f

    // Pulsing glow behind the picture.
    drawCircle(
        brush = Brush.radialGradient(
            listOf(color.copy(alpha = 0.30f * intensity * a), Color.Transparent),
            center = Offset(cx, top + targetH / 2f),
            radius = targetH * 0.8f
        ),
        radius = targetH * 0.8f,
        center = Offset(cx, top + targetH / 2f)
    )

    // Draw the picture in a clipped region.
    clipRect(if (fullScreen) 0f else left, top, if (fullScreen) size.width else left + targetW, top + targetH) {
        translate(left = left, top = top) {
            scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero) {
                drawHologramImage(image, a)
            }
        }

        // Mouth warp: stretch the mouth region vertically while speaking.
        val mx = left + face.mouthCenterX * targetW
        val my = top + face.mouthCenterY * targetH
        val mw = face.mouthWidth * targetW
        val mh = face.mouthHeight * targetH
        val grow = mh * (0.75f * mouth)
        if (mouth > 0.02f) {
            clipRect(mx - mw * 0.75f, my - mh * 0.9f - grow * 0.5f, mx + mw * 0.75f, my + mh * 0.9f + grow * 0.5f) {
                translate(left = left, top = top - grow * 0.5f) {
                    scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero) {
                        drawHologramImage(image, a)
                    }
                }
            }
        }

        // Eyes: faint hologram bar during blink.
        if (blink > 0.93f) {
            val ew = face.faceWidth * targetW * 0.12f
            val eh = 2.5f
            listOf(face.leftEyeX to face.leftEyeY, face.rightEyeX to face.rightEyeY).forEach { (ex, ey) ->
                drawRoundRect(
                    color = color.copy(alpha = 0.7f * a),
                    topLeft = Offset(left + ex * targetW - ew / 2f, top + ey * targetH - eh / 2f),
                    size = Size(ew, eh),
                    cornerRadius = CornerRadius(eh / 2f, eh / 2f)
                )
            }
        }

        // Cyan projection tint over the picture.
        drawRect(
            color = color.copy(alpha = 0.18f * intensity * a),
            topLeft = Offset(left, top),
            size = Size(targetW, targetH)
        )

        // Scan-line sweep.
        val sy = top + targetH * scan
        clipRect(left, top, left + targetW, top + targetH) {
            drawRect(
                brush = Brush.verticalGradient(
                    listOf(Color.Transparent, color.copy(alpha = 0.30f * intensity * a), Color.Transparent),
                    startY = sy - 14f,
                    endY = sy + 14f
                ),
                topLeft = Offset(left, sy - 14f),
                size = Size(targetW, 28f)
            )
        }
    }
}

private fun DrawScope.drawHologramImage(image: ImageBitmap, alpha: Float) {
    drawImage(
        image = image,
        srcOffset = IntOffset(0, 0),
        srcSize = IntSize(image.width, image.height),
        dstOffset = IntOffset(0, 0),
        dstSize = IntSize(image.width, image.height),
        alpha = alpha,
        colorFilter = androidx.compose.ui.graphics.ColorFilter.tint(
            Color(0xFFB8FFFF),
            androidx.compose.ui.graphics.BlendMode.Multiply
        )
    )
}

private fun DrawScope.drawPictureFallback(
    image: ImageBitmap,
    cx: Float,
    top: Float,
    boxH: Float,
    sizeFraction: Float,
    color: Color,
    mouth: Float,
    alpha: Float,
    scan: Float,
    intensity: Float
) {
    val targetH = boxH * sizeFraction
    val scale = targetH / image.height.toFloat()
    val targetW = image.width.toFloat() * scale
    val left = cx - targetW / 2f
    clipRect(left, top, left + targetW, top + targetH) {
        translate(left = left, top = top) {
            scale(scaleX = scale, scaleY = scale, pivot = Offset.Zero) {
                drawHologramImage(image, alpha)
            }
        }
        drawRect(
            color = color.copy(alpha = 0.12f * intensity),
            topLeft = Offset(left, top),
            size = Size(targetW, targetH)
        )
    }
}

private fun DrawScope.drawPulsingGlow(
    cx: Float,
    cy: Float,
    boxH: Float,
    color: Color,
    alpha: Float,
    intensity: Float,
    mouth: Float
) {
    val r = boxH * (0.42f + 0.08f * mouth)
    drawCircle(
        brush = Brush.radialGradient(
            listOf(
                color.copy(alpha = 0.45f * alpha * intensity),
                color.copy(alpha = 0.12f * alpha * intensity),
                Color.Transparent
            ),
            center = Offset(cx, cy),
            radius = r
        ),
        radius = r,
        center = Offset(cx, cy)
    )
    drawCircle(
        color = color.copy(alpha = 0.55f * alpha),
        radius = r * 0.7f,
        center = Offset(cx, cy),
        style = Stroke(width = 2f)
    )
}

private fun DrawScope.drawScanLines(color: Color, intensity: Float, scan: Float, w: Float, h: Float) {
    // Thin horizontal scan-lines across the whole hologram layer.
    val gap = 6f
    var y = 0f
    val lineAlpha = 0.055f * intensity
    while (y < h) {
        drawLine(
            color = color.copy(alpha = lineAlpha),
            start = Offset(0f, y),
            end = Offset(w, y),
            strokeWidth = 1f
        )
        y += gap
    }
    // Moving bright scan bar.
    val barY = h * scan
    drawRect(
        brush = Brush.verticalGradient(
            listOf(Color.Transparent, color.copy(alpha = 0.10f * intensity), Color.Transparent),
            startY = barY - 26f,
            endY = barY + 26f
        ),
        topLeft = Offset(0f, barY - 26f),
        size = Size(w, 52f)
    )
}
