package me.weishu.kernelsu.ui.screen.store

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import me.weishu.kernelsu.ui.screen.home.TyColors
import kotlin.math.sin
import kotlin.random.Random

private data class PipeObstacle(
    var x: Float,
    val gapCenterY: Float,
    val gapHeight: Float,
    var passed: Boolean = false,
)

/**
 * Lightweight 60fps Flappy Bird canvas game running behind TycoOn Store.
 * - When [isInteractive] is false, bird glides on autopilot behind the UI with zero touch blocking.
 * - When [isInteractive] is true, tap anywhere to flap, score points, detect collisions, and restart.
 */
@Composable
fun FlappyGameBackground(
    isInteractive: Boolean,
    isActive: Boolean,
    onScoreChange: (score: Int, best: Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    var widthPx by remember { mutableFloatStateOf(0f) }
    var heightPx by remember { mutableFloatStateOf(0f) }

    var birdY by remember { mutableFloatStateOf(0.45f) }
    var birdVel by remember { mutableFloatStateOf(0f) }
    var wingPhase by remember { mutableFloatStateOf(0f) }
    var gameOver by remember { mutableStateOf(false) }
    var score by remember { mutableIntStateOf(0) }
    var bestScore by remember { mutableIntStateOf(0) }
    var frameTick by remember { mutableIntStateOf(0) }

    val pipes = remember { mutableStateListOf<PipeObstacle>() }
    val trail = remember { mutableStateListOf<Offset>() }

    fun resetGame() {
        birdY = if (heightPx > 0f) heightPx * 0.42f else 400f
        birdVel = 0f
        gameOver = false
        score = 0
        pipes.clear()
        trail.clear()
        onScoreChange(0, bestScore)
    }

    fun flap() {
        if (!isInteractive) return
        if (gameOver) {
            resetGame()
            return
        }
        birdVel = -heightPx * 0.48f
    }

    LaunchedEffect(widthPx, heightPx) {
        if (widthPx > 0f && heightPx > 0f && pipes.isEmpty()) {
            birdY = heightPx * 0.42f
        }
    }

    LaunchedEffect(isInteractive, isActive, widthPx, heightPx) {
        if (!isActive || widthPx <= 0f || heightPx <= 0f) return@LaunchedEffect
        var lastNanos = 0L
        var spawnTimer = 0f
        val birdX = widthPx * 0.24f
        val birdRadius = (widthPx * 0.036f).coerceIn(14f, 26f)
        val pipeWidth = (widthPx * 0.145f).coerceIn(58f, 92f)
        val gravity = heightPx * 1.18f
        val speed = widthPx * 0.34f

        while (true) {
            val dt = withFrameNanos { now ->
                val d = if (lastNanos == 0L) 0.016f else ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                lastNanos = now
                d
            }

            if (gameOver && isInteractive) {
                continue
            }

            wingPhase += dt * 11f
            spawnTimer += dt

            // Spawn pipes evenly
            val interval = 1.95f
            if (spawnTimer >= interval || pipes.isEmpty()) {
                spawnTimer = 0f
                val gapH = heightPx * if (isInteractive) 0.24f else 0.28f
                val minCenter = heightPx * 0.22f
                val maxCenter = heightPx * 0.70f
                val centerY = minCenter + Random.nextFloat() * (maxCenter - minCenter)
                pipes.add(PipeObstacle(x = widthPx + pipeWidth * 0.5f, gapCenterY = centerY, gapHeight = gapH))
            }

            if (!isInteractive) {
                // Smooth autopilot gliding gently toward the next pipe's gap center
                val targetPipe = pipes.firstOrNull { it.x + pipeWidth >= birdX - birdRadius }
                val targetY = targetPipe?.gapCenterY ?: (heightPx * 0.42f + sin(wingPhase * 0.22f) * heightPx * 0.06f)
                val diff = targetY - birdY
                birdVel += (diff * 4.2f - birdVel * 3.8f) * dt
                birdY = (birdY + birdVel * dt).coerceIn(birdRadius * 2f, heightPx - birdRadius * 3f)
            } else {
                birdVel += gravity * dt
                birdY += birdVel * dt
            }

            // Update trail
            trail.add(Offset(birdX, birdY))
            if (trail.size > 16) trail.removeAt(0)
            for (i in trail.indices) {
                trail[i] = Offset(trail[i].x - speed * dt, trail[i].y)
            }

            // Move pipes & check scoring/collision
            val iter = pipes.listIterator()
            while (iter.hasNext()) {
                val p = iter.next()
                p.x -= speed * dt

                if (!p.passed && p.x + pipeWidth < birdX) {
                    p.passed = true
                    if (isInteractive) {
                        score++
                        if (score > bestScore) bestScore = score
                        onScoreChange(score, bestScore)
                    }
                }

                if (isInteractive) {
                    val withinX = birdX + birdRadius * 0.78f > p.x && birdX - birdRadius * 0.78f < p.x + pipeWidth
                    val topEdge = p.gapCenterY - p.gapHeight / 2f
                    val botEdge = p.gapCenterY + p.gapHeight / 2f
                    val hitPipe = withinX && (birdY - birdRadius * 0.75f < topEdge || birdY + birdRadius * 0.75f > botEdge)
                    if (hitPipe) {
                        gameOver = true
                    }
                }

                if (p.x + pipeWidth < -60f) {
                    iter.remove()
                }
            }

            if (isInteractive && (birdY + birdRadius > heightPx - 12f || birdY - birdRadius < 12f)) {
                gameOver = true
            }

            frameTick++
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onSizeChanged {
                widthPx = it.width.toFloat()
                heightPx = it.height.toFloat()
            }
            .then(
                if (isInteractive) {
                    Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = ::flap,
                    )
                } else {
                    Modifier
                }
            )
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Read frameTick so Compose redraws smoothly each frame
            val _tick = frameTick
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas

            val alphaScale = if (isInteractive) 0.92f else 0.42f
            val birdX = w * 0.24f
            val birdRadius = (w * 0.036f).coerceIn(14f, 26f)
            val pipeWidth = (w * 0.145f).coerceIn(58f, 92f)

            // Draw subtle starry nebula tint behind pipes
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(
                        Color(0xFF0A0818).copy(alpha = if (isInteractive) 0.65f else 0.35f),
                        Color(0xFF140D2A).copy(alpha = if (isInteractive) 0.58f else 0.28f),
                        Color(0xFF070712).copy(alpha = if (isInteractive) 0.72f else 0.42f),
                    )
                )
            )

            // Draw pipes
            pipes.forEach { p ->
                val topH = (p.gapCenterY - p.gapHeight / 2f).coerceAtLeast(0f)
                val botY = (p.gapCenterY + p.gapHeight / 2f).coerceAtMost(h)
                val botH = (h - botY).coerceAtLeast(0f)

                val pipeBrush = Brush.horizontalGradient(
                    colors = listOf(
                        Color(0xFF281A45).copy(alpha = alphaScale),
                        Color(0xFF4B2D7A).copy(alpha = alphaScale),
                        Color(0xFF1C1330).copy(alpha = alphaScale),
                    ),
                    startX = p.x,
                    endX = p.x + pipeWidth,
                )

                // Top pipe body + glowing cap
                if (topH > 0f) {
                    drawRoundRect(
                        brush = pipeBrush,
                        topLeft = Offset(p.x, 0f),
                        size = Size(pipeWidth, topH),
                        cornerRadius = CornerRadius(12f, 12f),
                    )
                    drawRoundRect(
                        color = TyColors.AccentRose.copy(alpha = alphaScale * 0.78f),
                        topLeft = Offset(p.x - 5f, (topH - 22f).coerceAtLeast(0f)),
                        size = Size(pipeWidth + 10f, 22f),
                        cornerRadius = CornerRadius(8f, 8f),
                    )
                }

                // Bottom pipe body + glowing cap
                if (botH > 0f) {
                    drawRoundRect(
                        brush = pipeBrush,
                        topLeft = Offset(p.x, botY),
                        size = Size(pipeWidth, botH),
                        cornerRadius = CornerRadius(12f, 12f),
                    )
                    drawRoundRect(
                        color = TyColors.AccentGlow.copy(alpha = alphaScale * 0.82f),
                        topLeft = Offset(p.x - 5f, botY),
                        size = Size(pipeWidth + 10f, 22f),
                        cornerRadius = CornerRadius(8f, 8f),
                    )
                }
            }

            // Neon bird trail
            trail.forEachIndexed { i, pt ->
                val frac = (i + 1).toFloat() / trail.size.coerceAtLeast(1)
                drawCircle(
                    color = TyColors.AccentRose.copy(alpha = frac * 0.32f * alphaScale),
                    radius = birdRadius * 0.45f * frac,
                    center = pt,
                )
            }

            // Animated Flappy Bird
            val tiltDeg = (birdVel / (h * 0.015f)).coerceIn(-28f, 45f)
            rotate(degrees = tiltDeg, pivot = Offset(birdX, birdY)) {
                // Soft aura glow
                drawCircle(
                    color = TyColors.AccentRose.copy(alpha = 0.25f * alphaScale),
                    radius = birdRadius * 1.45f,
                    center = Offset(birdX, birdY),
                )
                // Bird body
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xFFFFD8EC).copy(alpha = alphaScale),
                            Color(0xFFFF5BA9).copy(alpha = alphaScale),
                        ),
                        center = Offset(birdX - birdRadius * 0.25f, birdY - birdRadius * 0.25f),
                        radius = birdRadius * 1.2f,
                    ),
                    radius = birdRadius,
                    center = Offset(birdX, birdY),
                )
                // Animated wing
                val wingOffsetY = sin(wingPhase) * birdRadius * 0.45f
                val wingPath = Path().apply {
                    moveTo(birdX - birdRadius * 0.2f, birdY)
                    quadraticTo(
                        birdX - birdRadius * 0.9f,
                        birdY + wingOffsetY - birdRadius * 0.3f,
                        birdX - birdRadius * 1.15f,
                        birdY + wingOffsetY,
                    )
                    quadraticTo(
                        birdX - birdRadius * 0.6f,
                        birdY + birdRadius * 0.45f,
                        birdX - birdRadius * 0.1f,
                        birdY + birdRadius * 0.15f,
                    )
                    close()
                }
                drawPath(path = wingPath, color = Color.White.copy(alpha = 0.9f * alphaScale))
                // Eye
                drawCircle(
                    color = Color.White.copy(alpha = alphaScale),
                    radius = birdRadius * 0.28f,
                    center = Offset(birdX + birdRadius * 0.38f, birdY - birdRadius * 0.24f),
                )
                drawCircle(
                    color = Color(0xFF0A0A14).copy(alpha = alphaScale),
                    radius = birdRadius * 0.14f,
                    center = Offset(birdX + birdRadius * 0.46f, birdY - birdRadius * 0.24f),
                )
                // Beak
                val beak = Path().apply {
                    moveTo(birdX + birdRadius * 0.85f, birdY - birdRadius * 0.08f)
                    lineTo(birdX + birdRadius * 1.38f, birdY + birdRadius * 0.12f)
                    lineTo(birdX + birdRadius * 0.85f, birdY + birdRadius * 0.32f)
                    close()
                }
                drawPath(path = beak, color = Color(0xFFFFD166).copy(alpha = alphaScale))
            }
        }

        // Game Over overlay only in interactive play mode
        if (isInteractive && gameOver) {
            Surface(
                modifier = Modifier.align(Alignment.Center),
                shape = RoundedCornerShape(22.dp),
                color = Color(0xEB0B0B17),
                border = BorderStroke(1.dp, TyColors.AccentRose.copy(alpha = 0.7f)),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 28.dp, vertical = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Game Over 🌸",
                        color = TyColors.TextPrimary,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(text = "Score: $score", color = TyColors.AccentSilver, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(text = "Best: $bestScore", color = TyColors.AccentAmber, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = ::resetGame,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFFD93F87),
                            contentColor = Color.White,
                        ),
                    ) {
                        Text("Restart", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
