package com.jarvis.aiagent.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.jarvis.aiagent.model.JarvisCoreState
import com.jarvis.aiagent.ui.theme.JarvisTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

@Composable
private fun rememberIsResumed(): Boolean {
    val lifecycleOwner = LocalLifecycleOwner.current
    var resumed by remember {
        mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            resumed = when (event) {
                Lifecycle.Event.ON_RESUME -> true
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> false
                else -> resumed
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    return resumed
}

@Composable
fun jarvisStateColor(state: JarvisCoreState): Color {
    val colors = JarvisTheme.colors
    return when (state) {
        JarvisCoreState.IDLE -> colors.cyan
        JarvisCoreState.LISTENING -> colors.magenta
        JarvisCoreState.THINKING -> colors.blue
        JarvisCoreState.PROCESSING -> colors.cyan
        JarvisCoreState.SPEAKING -> colors.success
        JarvisCoreState.EXECUTING -> colors.warning
        JarvisCoreState.ERROR -> colors.error
    }
}

@Composable
fun HolographicRing(
    modifier: Modifier = Modifier,
    color: Color = JarvisTheme.colors.cyan,
    secondaryColor: Color = JarvisTheme.colors.blue,
    strokeWidth: Dp = 2.dp,
    rotationDegrees: Float = 0f,
    arcSweeps: List<Pair<Float, Float>> = listOf(0f to 85f, 120f to 55f, 200f to 90f, 315f to 30f),
    alpha: Float = 0.8f
) {
    Canvas(modifier = modifier) {
        val sw = strokeWidth.toPx()
        val radius = (size.minDimension - sw) / 2f
        val topLeft = Offset((size.width - radius * 2f) / 2f, (size.height - radius * 2f) / 2f)
        val arcSize = Size(radius * 2f, radius * 2f)

        rotate(rotationDegrees) {
            arcSweeps.forEachIndexed { index, (start, sweep) ->
                val c = if (index % 2 == 0) color else secondaryColor
                drawArc(
                    color = c.copy(alpha = alpha),
                    startAngle = start,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(width = sw, cap = StrokeCap.Round)
                )
            }
        }
    }
}

@Composable
fun JarvisOrb(
    state: JarvisCoreState,
    modifier: Modifier = Modifier,
    size: Dp = 220.dp,
    audioLevel: Float = 0f,
    reduceAnimations: Boolean = false,
    showStateLabel: Boolean = true
) {
    val colors = JarvisTheme.colors
    val isResumed = rememberIsResumed()
    val animate = isResumed && !reduceAnimations

    val targetPrimary = jarvisStateColor(state)
    val primaryColor by animateColorAsState(
        targetValue = targetPrimary,
        animationSpec = tween(420),
        label = "orbPrimary"
    )
    val secondaryColor by animateColorAsState(
        targetValue = when (state) {
            JarvisCoreState.LISTENING -> colors.cyan
            JarvisCoreState.SPEAKING -> colors.cyan
            JarvisCoreState.EXECUTING -> colors.magenta
            JarvisCoreState.ERROR -> colors.magenta
            else -> colors.blue
        },
        animationSpec = tween(420),
        label = "orbSecondary"
    )

    val smoothAudio by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = tween(90),
        label = "orbAudio"
    )

    val outerRotation: Float
    val innerRotation: Float
    val pulse: Float
    val particlePhase: Float

    if (animate) {
        val infinite = rememberInfiniteTransition(label = "jarvisOrb")
        val rotSpeedMs = when (state) {
            JarvisCoreState.EXECUTING -> 4500
            JarvisCoreState.THINKING, JarvisCoreState.PROCESSING -> 6000
            JarvisCoreState.LISTENING -> 8500
            JarvisCoreState.SPEAKING -> 7500
            JarvisCoreState.ERROR -> 16000
            JarvisCoreState.IDLE -> 18000
        }
        outerRotation = infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(rotSpeedMs, easing = LinearEasing)),
            label = "outerRot"
        ).value
        innerRotation = infinite.animateFloat(
            initialValue = 360f,
            targetValue = 0f,
            animationSpec = infiniteRepeatable(tween((rotSpeedMs * 0.7f).toInt(), easing = LinearEasing)),
            label = "innerRot"
        ).value
        val pulseMs = when (state) {
            JarvisCoreState.SPEAKING -> 750
            JarvisCoreState.LISTENING -> 950
            JarvisCoreState.EXECUTING -> 800
            JarvisCoreState.THINKING, JarvisCoreState.PROCESSING -> 1200
            JarvisCoreState.ERROR -> 1100
            JarvisCoreState.IDLE -> 2600
        }
        pulse = infinite.animateFloat(
            initialValue = 0.94f,
            targetValue = 1.06f,
            animationSpec = infiniteRepeatable(
                tween(pulseMs, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "orbPulse"
        ).value
        particlePhase = infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(tween(11000, easing = LinearEasing)),
            label = "particlePhase"
        ).value
    } else {
        outerRotation = 25f
        innerRotation = 140f
        pulse = 1f
        particlePhase = 0f
    }

    val effectiveScale = (pulse + smoothAudio * 0.14f).coerceIn(0.92f, 1.18f)

    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
    Box(
        modifier = Modifier.size(size),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(this.size.width / 2f, this.size.height / 2f)
            val maxR = this.size.minDimension / 2f

            // Soft radial ambient glow (restrained, never overpowering)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.24f + smoothAudio * 0.12f),
                        secondaryColor.copy(alpha = 0.08f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxR * effectiveScale
                ),
                radius = maxR * effectiveScale,
                center = center
            )

            // Outer precision tick ring
            val tickRadius = maxR * 0.92f
            rotate(outerRotation * 0.35f, pivot = center) {
                for (i in 0 until 36) {
                    val angle = Math.toRadians((i * 10).toDouble())
                    val isMajor = i % 3 == 0
                    val innerR = tickRadius - (if (isMajor) 8.dp.toPx() else 4.dp.toPx())
                    val start = Offset(
                        center.x + (innerR * cos(angle)).toFloat(),
                        center.y + (innerR * sin(angle)).toFloat()
                    )
                    val end = Offset(
                        center.x + (tickRadius * cos(angle)).toFloat(),
                        center.y + (tickRadius * sin(angle)).toFloat()
                    )
                    drawLine(
                        color = (if (isMajor) primaryColor else secondaryColor)
                            .copy(alpha = if (isMajor) 0.55f else 0.22f),
                        start = start,
                        end = end,
                        strokeWidth = if (isMajor) 1.5.dp.toPx() else 1.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }

            // Segmented outer holographic arc ring
            val outerArcR = maxR * 0.80f
            rotate(outerRotation, pivot = center) {
                drawArcSegments(
                    center = center,
                    radius = outerArcR,
                    strokeWidth = 2.4.dp.toPx(),
                    segments = listOf(0f to 68f, 95f to 42f, 175f to 78f, 285f to 50f),
                    primary = primaryColor.copy(alpha = 0.85f),
                    secondary = secondaryColor.copy(alpha = 0.55f)
                )
            }

            // Counter-rotating inner ring
            val midArcR = maxR * 0.64f
            rotate(innerRotation, pivot = center) {
                drawArcSegments(
                    center = center,
                    radius = midArcR,
                    strokeWidth = 1.6.dp.toPx(),
                    segments = listOf(15f to 90f, 130f to 55f, 210f to 85f, 320f to 25f),
                    primary = secondaryColor.copy(alpha = 0.72f),
                    secondary = primaryColor.copy(alpha = 0.65f)
                )
            }

            // Lightweight subtle orbital particles (only 6 points for performance)
            val orbitR = maxR * 0.73f
            for (i in 0 until 6) {
                val theta = particlePhase + (i * (2f * PI.toFloat() / 6f))
                val rOffset = sin(particlePhase * 2f + i).toFloat() * (maxR * 0.04f)
                val px = center.x + ((orbitR + rOffset) * cos(theta))
                val py = center.y + ((orbitR + rOffset) * sin(theta))
                drawCircle(
                    color = (if (i % 2 == 0) primaryColor else secondaryColor).copy(alpha = 0.7f),
                    radius = if (i % 2 == 0) 2.5.dp.toPx() else 1.8.dp.toPx(),
                    center = Offset(px, py)
                )
            }

            // Core glass sphere
            val coreR = maxR * 0.45f * effectiveScale.coerceAtMost(1.10f)
            drawCircle(
                color = colors.surface.copy(alpha = 0.88f),
                radius = coreR,
                center = center
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        primaryColor.copy(alpha = 0.38f + smoothAudio * 0.2f),
                        secondaryColor.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = coreR
                ),
                radius = coreR,
                center = center
            )
            drawCircle(
                color = primaryColor.copy(alpha = 0.75f),
                radius = coreR,
                center = center,
                style = Stroke(width = 1.6.dp.toPx())
            )

            // Subtle Arc Reactor triangle motif matching jarvis_logo.png
            val triR = coreR * 0.56f
            val path = Path().apply {
                val topY = center.y - triR * 0.48f
                val bottomY = center.y + triR * 0.78f
                val halfW = triR * 0.74f
                moveTo(center.x - halfW, topY)
                lineTo(center.x + halfW, topY)
                lineTo(center.x, bottomY)
                close()
            }
            drawPath(
                path = path,
                color = primaryColor.copy(alpha = 0.22f + smoothAudio * 0.18f)
            )
            drawPath(
                path = path,
                color = primaryColor.copy(alpha = 0.92f),
                style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
            )

            // Inner glowing core dot
            val innerTriR = coreR * 0.22f
            drawCircle(
                color = primaryColor.copy(alpha = 0.9f),
                radius = innerTriR * (0.85f + smoothAudio * 0.35f),
                center = Offset(center.x, center.y + coreR * 0.04f)
            )
        }
    }

        if (showStateLabel) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = state.label,
                style = MaterialTheme.typography.labelSmall,
                color = primaryColor,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.8.sp
            )
        }
    }
}

private fun DrawScope.drawArcSegments(
    center: Offset,
    radius: Float,
    strokeWidth: Float,
    segments: List<Pair<Float, Float>>,
    primary: Color,
    secondary: Color
) {
    val topLeft = Offset(center.x - radius, center.y - radius)
    val arcSize = Size(radius * 2f, radius * 2f)
    segments.forEachIndexed { idx, (start, sweep) ->
        drawArc(
            color = if (idx % 2 == 0) primary else secondary,
            startAngle = start,
            sweepAngle = sweep,
            useCenter = false,
            topLeft = topLeft,
            size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round)
        )
    }
}

@Composable
fun VoiceWaveform(
    state: JarvisCoreState,
    audioLevel: Float,
    modifier: Modifier = Modifier,
    barCount: Int = 28,
    height: Dp = 56.dp,
    reduceAnimations: Boolean = false
) {
    val colors = JarvisTheme.colors
    val isResumed = rememberIsResumed()
    val isActive = state == JarvisCoreState.LISTENING ||
        state == JarvisCoreState.SPEAKING ||
        state == JarvisCoreState.PROCESSING ||
        state == JarvisCoreState.THINKING

    val smoothLevel by animateFloatAsState(
        targetValue = audioLevel.coerceIn(0f, 1f),
        animationSpec = tween(75),
        label = "waveAudio"
    )
    val waveColor by animateColorAsState(
        targetValue = jarvisStateColor(state),
        animationSpec = tween(300),
        label = "waveColor"
    )

    val phase: Float = if (isActive && isResumed && !reduceAnimations) {
        val infinite = rememberInfiniteTransition(label = "waveform")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2f * PI).toFloat(),
            animationSpec = infiniteRepeatable(
                tween(if (state == JarvisCoreState.SPEAKING) 900 else 1400, easing = LinearEasing)
            ),
            label = "wavePhase"
        ).value
    } else {
        0f
    }

    Canvas(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
    ) {
        val count = barCount.coerceAtLeast(8)
        val totalW = size.width
        val step = totalW / count
        val barW = (step * 0.48f).coerceAtLeast(2.dp.toPx())
        val midY = size.height / 2f
        val maxBarH = size.height * 0.92f
        val minBarH = 4.dp.toPx()

        for (i in 0 until count) {
            val normPos = (i.toFloat() / (count - 1)) * 2f - 1f // -1..1
            val envelope = (1f - normPos * normPos).coerceIn(0.18f, 1f)
            val amplitude = when (state) {
                JarvisCoreState.LISTENING -> {
                    // Driven directly by real microphone RMS level with gentle harmonic shape
                    val base = 0.08f + smoothLevel * 0.85f
                    val mod = 0.65f + 0.35f * sin(phase * 2.2f + i * 0.55f).toFloat()
                    (base * mod * envelope).coerceIn(0.06f, 1f)
                }
                JarvisCoreState.SPEAKING -> {
                    val harmonic = 0.35f + 0.45f * kotlin.math.abs(sin(phase + i * 0.42f))
                    (harmonic * envelope).coerceIn(0.08f, 0.95f)
                }
                JarvisCoreState.THINKING, JarvisCoreState.PROCESSING, JarvisCoreState.EXECUTING -> {
                    val sweep = 0.22f + 0.25f * ((sin(phase + i * 0.35f) + 1f) / 2f)
                    (sweep * envelope).coerceIn(0.06f, 0.55f)
                }
                JarvisCoreState.ERROR -> 0.14f * envelope
                JarvisCoreState.IDLE -> 0.07f
            }

            val barH = (minBarH + amplitude * (maxBarH - minBarH)).coerceAtMost(maxBarH)
            val x = i * step + (step - barW) / 2f
            val color = if (i % 5 == 0 && state == JarvisCoreState.LISTENING) colors.cyan else waveColor
            drawRoundRect(
                color = color.copy(alpha = if (isActive) 0.45f + 0.55f * envelope else 0.32f),
                topLeft = Offset(x, midY - barH / 2f),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(barW / 2f, barW / 2f)
            )
        }
    }
}

@Composable
fun LoadingIndicator(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    color: Color = JarvisTheme.colors.cyan,
    strokeWidth: Dp = 2.5.dp
) {
    val isResumed = rememberIsResumed()
    val angle: Float = if (isResumed) {
        val infinite = rememberInfiniteTransition(label = "hudLoader")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(1100, easing = LinearEasing)),
            label = "loaderAngle"
        ).value
    } else {
        0f
    }

    Canvas(modifier = modifier.size(size)) {
        val sw = strokeWidth.toPx()
        val r = (this.size.minDimension - sw) / 2f
        val tl = Offset((this.size.width - r * 2f) / 2f, (this.size.height - r * 2f) / 2f)
        drawCircle(
            color = color.copy(alpha = 0.16f),
            radius = r,
            center = Offset(this.size.width / 2f, this.size.height / 2f),
            style = Stroke(width = sw)
        )
        rotate(angle) {
            drawArc(
                color = color,
                startAngle = 0f,
                sweepAngle = 110f,
                useCenter = false,
                topLeft = tl,
                size = Size(r * 2f, r * 2f),
                style = Stroke(width = sw, cap = StrokeCap.Round)
            )
            drawArc(
                color = color.copy(alpha = 0.55f),
                startAngle = 180f,
                sweepAngle = 60f,
                useCenter = false,
                topLeft = tl,
                size = Size(r * 2f, r * 2f),
                style = Stroke(width = sw, cap = StrokeCap.Round)
            )
        }
    }
}
