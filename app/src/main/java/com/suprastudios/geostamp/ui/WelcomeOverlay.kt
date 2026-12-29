package com.suprastudios.geostamp.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun WelcomeOverlay(onFinished: () -> Unit) {
    val dialRotation = remember { Animatable(-75f) }
    val pulseRadius = remember { Animatable(0.15f) }
    val pulseAlpha = remember { Animatable(0.75f) }
    val bracketProgress = remember { Animatable(0f) }
    val pinDrop = remember { Animatable(-34f) }
    val pinScale = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }
    val textOffsetY = remember { Animatable(18f) }
    val screenAlpha = remember { Animatable(1f) }
    var statusText by remember { mutableStateOf("INITIALIZING OPTICS") }

    LaunchedEffect(Unit) {
        launch {
            dialRotation.animateTo(0f, tween(durationMillis = 820, easing = FastOutSlowInEasing))
        }
        launch {
            bracketProgress.animateTo(1f, tween(durationMillis = 520, easing = FastOutSlowInEasing))
        }
        launch {
            pulseRadius.animateTo(1.25f, tween(durationMillis = 900, easing = LinearEasing))
        }
        launch {
            pulseAlpha.animateTo(0f, tween(durationMillis = 900, easing = LinearEasing))
        }
        launch {
            delay(260)
            statusText = "LOCKING GPS TELEMETRY"
            pinScale.animateTo(1f, spring(dampingRatio = 0.52f, stiffness = Spring.StiffnessMediumLow))
        }
        launch {
            delay(260)
            pinDrop.animateTo(0f, spring(dampingRatio = 0.56f, stiffness = Spring.StiffnessMediumLow))
        }
        launch {
            delay(520)
            textAlpha.animateTo(1f, tween(durationMillis = 420))
        }
        launch {
            delay(520)
            textOffsetY.animateTo(0f, tween(durationMillis = 420, easing = FastOutSlowInEasing))
        }
        delay(860)
        statusText = "LITERT AI · GPS ENGINE READY"
        delay(780)
        screenAlpha.animateTo(0f, tween(durationMillis = 300))
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = screenAlpha.value }
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFF171C24), Color(0xFF0C0E12))
                )
            )
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onFinished
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Canvas(modifier = Modifier.size(164.dp)) {
                val w = size.width
                val h = size.height
                val cx = w / 2f
                val cy = h / 2f
                val chalk = Color(0xFFF4F4F0)
                val vermilion = Color(0xFFE84A27)

                // Expanding sonar telemetry ring
                if (pulseAlpha.value > 0.01f) {
                    drawCircle(
                        color = vermilion.copy(alpha = pulseAlpha.value * 0.55f),
                        radius = (w * 0.48f) * pulseRadius.value,
                        center = Offset(cx, cy),
                        style = Stroke(width = 2.4f)
                    )
                }

                // Rotating precision compass azimuth dial (24 ticks)
                rotate(degrees = dialRotation.value, pivot = Offset(cx, cy)) {
                    val outerR = w * 0.42f
                    drawCircle(
                        color = Color(0xFF28303D),
                        radius = outerR,
                        center = Offset(cx, cy),
                        style = Stroke(width = 2f)
                    )
                    for (i in 0 until 24) {
                        val angleRad = Math.toRadians(i * 15.0)
                        val isCardinal = i % 6 == 0
                        val innerR = outerR - if (isCardinal) 13f else 6f
                        val sx = cx + (innerR * cos(angleRad)).toFloat()
                        val sy = cy + (innerR * sin(angleRad)).toFloat()
                        val ex = cx + (outerR * cos(angleRad)).toFloat()
                        val ey = cy + (outerR * sin(angleRad)).toFloat()
                        drawLine(
                            color = if (isCardinal) chalk.copy(alpha = 0.85f) else Color(0xFF475264),
                            start = Offset(sx, sy),
                            end = Offset(ex, ey),
                            strokeWidth = if (isCardinal) 3f else 1.5f,
                            cap = StrokeCap.Round
                        )
                    }
                }

                // Expanding corner viewfinder brackets
                val p = bracketProgress.value
                val pad = w * 0.14f
                val arm = w * 0.13f * p
                val sw = 4.5f
                if (arm > 0.5f) {
                    drawLine(chalk, Offset(pad, pad), Offset(pad + arm, pad), sw, StrokeCap.Square)
                    drawLine(chalk, Offset(pad, pad), Offset(pad, pad + arm), sw, StrokeCap.Square)
                    drawLine(chalk, Offset(w - pad, pad), Offset(w - pad - arm, pad), sw, StrokeCap.Square)
                    drawLine(chalk, Offset(w - pad, pad), Offset(w - pad, pad + arm), sw, StrokeCap.Square)
                    drawLine(chalk, Offset(w - pad, h - pad), Offset(w - pad - arm, h - pad), sw, StrokeCap.Square)
                    drawLine(chalk, Offset(w - pad, h - pad), Offset(w - pad, h - pad - arm), sw, StrokeCap.Square)
                    drawLine(chalk, Offset(pad, h - pad), Offset(pad + arm, h - pad), sw, StrokeCap.Square)
                    drawLine(chalk, Offset(pad, h - pad), Offset(pad, h - pad - arm), sw, StrokeCap.Square)
                }

                // Inner aperture lens ring
                drawCircle(
                    color = chalk.copy(alpha = 0.92f),
                    radius = w * 0.23f,
                    center = Offset(cx, cy),
                    style = Stroke(width = 3.6f)
                )

                // Dropping teardrop GPS pin with optical core
                val ps = pinScale.value
                if (ps > 0.02f) {
                    val py = cy + pinDrop.value
                    val r = w * 0.115f * ps
                    drawCircle(
                        color = vermilion.copy(alpha = 0.25f),
                        radius = r * 1.45f,
                        center = Offset(cx, cy + r * 0.85f)
                    )
                    val tail = Path().apply {
                        moveTo(cx - r * 0.84f, py + r * 0.35f)
                        lineTo(cx, py + r * 1.85f)
                        lineTo(cx + r * 0.84f, py + r * 0.35f)
                        close()
                    }
                    drawPath(tail, color = vermilion)
                    drawCircle(color = vermilion, radius = r, center = Offset(cx, py))
                    drawCircle(color = chalk, radius = r * 0.42f, center = Offset(cx, py))
                    drawCircle(color = Color(0xFF111214), radius = r * 0.17f, center = Offset(cx, py))
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = "GeoStamp",
                color = Color(0xFFF4F4F0),
                fontSize = 31.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.6).sp,
                modifier = Modifier.graphicsLayer {
                    alpha = textAlpha.value
                    translationY = textOffsetY.value
                }
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "SUPRA STUDIOS · PRECISION GPS CAMERA",
                color = Color(0xFFA0A9B8),
                fontSize = 10.5.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.6.sp,
                modifier = Modifier.graphicsLayer {
                    alpha = textAlpha.value
                    translationY = textOffsetY.value
                }
            )

            Spacer(modifier = Modifier.height(14.dp))

            Text(
                text = statusText,
                color = Color(0xFFE84A27),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.4.sp,
                modifier = Modifier.graphicsLayer { alpha = textAlpha.value }
            )
        }
    }
}
