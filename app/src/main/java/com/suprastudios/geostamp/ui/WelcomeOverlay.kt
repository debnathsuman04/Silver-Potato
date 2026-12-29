package com.suprastudios.geostamp.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun WelcomeOverlay(onFinished: () -> Unit) {
    val bracketProgress = remember { Animatable(0f) }
    val ringScale = remember { Animatable(0.65f) }
    val dotScale = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }
    val screenAlpha = remember { Animatable(1f) }

    LaunchedEffect(Unit) {
        launch {
            bracketProgress.animateTo(1f, tween(durationMillis = 420, easing = FastOutSlowInEasing))
        }
        launch {
            delay(160)
            ringScale.animateTo(1f, spring(dampingRatio = 0.65f, stiffness = Spring.StiffnessMediumLow))
        }
        launch {
            delay(360)
            dotScale.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium))
        }
        launch {
            delay(460)
            textAlpha.animateTo(1f, tween(durationMillis = 360))
        }
        delay(1350)
        screenAlpha.animateTo(0f, tween(durationMillis = 280))
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = screenAlpha.value }
            .background(Color(0xFF0D0E10))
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
            Canvas(modifier = Modifier.size(112.dp)) {
                val w = size.width
                val h = size.height
                val chalk = Color(0xFFF4F4F0)
                val vermilion = Color(0xFFE84A27)
                val grid = Color(0xFF1F2329)

                // Subtle meridian axes
                drawLine(grid, Offset(w / 2f, 0f), Offset(w / 2f, h), strokeWidth = 1.5f)
                drawLine(grid, Offset(0f, h / 2f), Offset(w, h / 2f), strokeWidth = 1.5f)

                // Expanding viewfinder corner brackets
                val p = bracketProgress.value
                val pad = w * 0.14f
                val arm = w * 0.16f * p
                val sw = 5.5f
                if (arm > 0.5f) {
                    // Top-left
                    drawLine(chalk, Offset(pad, pad), Offset(pad + arm, pad), sw, StrokeCap.Square)
                    drawLine(chalk, Offset(pad, pad), Offset(pad, pad + arm), sw, StrokeCap.Square)
                    // Top-right
                    drawLine(chalk, Offset(w - pad, pad), Offset(w - pad - arm, pad), sw, StrokeCap.Square)
                    drawLine(chalk, Offset(w - pad, pad), Offset(w - pad, pad + arm), sw, StrokeCap.Square)
                    // Bottom-right
                    drawLine(chalk, Offset(w - pad, h - pad), Offset(w - pad - arm, h - pad), sw, StrokeCap.Square)
                    drawLine(chalk, Offset(w - pad, h - pad), Offset(w - pad, h - pad - arm), sw, StrokeCap.Square)
                    // Bottom-left
                    drawLine(chalk, Offset(pad, h - pad), Offset(pad + arm, h - pad), sw, StrokeCap.Square)
                    drawLine(chalk, Offset(pad, h - pad), Offset(pad, h - pad - arm), sw, StrokeCap.Square)
                }

                // Precision coordinate lens ring
                val r = (w * 0.22f) * ringScale.value
                drawCircle(
                    color = chalk,
                    radius = r,
                    center = Offset(w / 2f, h / 2f),
                    style = Stroke(width = 5f)
                )

                // Vermilion lock dot
                if (dotScale.value > 0.01f) {
                    drawCircle(
                        color = vermilion.copy(alpha = 0.24f),
                        radius = w * 0.12f * dotScale.value,
                        center = Offset(w / 2f, h / 2f)
                    )
                    drawCircle(
                        color = vermilion,
                        radius = w * 0.072f * dotScale.value,
                        center = Offset(w / 2f, h / 2f)
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            Text(
                text = "GeoStamp",
                color = Color(0xFFF4F4F0),
                fontSize = 28.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.5).sp,
                modifier = Modifier.graphicsLayer { alpha = textAlpha.value }
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = "OFFLINE GPS CAMERA  ·  ZERO TELEMETRY",
                color = Color(0xFF8B93A1),
                fontSize = 10.sp,
                fontFamily = FontFamily.Monospace,
                letterSpacing = 1.6.sp,
                modifier = Modifier.graphicsLayer { alpha = textAlpha.value }
            )
        }
    }
}
