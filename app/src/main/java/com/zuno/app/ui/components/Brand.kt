package com.zuno.app.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.animation.core.spring
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.zuno.app.R
import com.zuno.app.data.Platform
import com.zuno.app.ui.theme.Z
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random

// ---------------------------------------------------------------------------------------------
// Platform badges
// ---------------------------------------------------------------------------------------------

private val InstagramBrush = Brush.linearGradient(
    listOf(Color(0xFFFEDA75), Color(0xFFFA7E1E), Color(0xFFD62976), Color(0xFF962FBF), Color(0xFF4F5BD5)),
    start = Offset(0f, Float.POSITIVE_INFINITY), end = Offset(Float.POSITIVE_INFINITY, 0f),
)
val WhatsAppGreen = Color(0xFF25D366)
val WhatsAppBusinessGreen = Color(0xFF128C7E)
private val TikTokCyan = Color(0xFF25F4EE)
private val TikTokRed = Color(0xFFFE2C55)

/** A round badge with the platform's own icon and colours. */
@Composable
fun PlatformBadge(platform: Platform, size: Dp = 36.dp) {
    val glyph = size * 0.56f
    val base = Modifier.size(size).clip(CircleShape)
    when (platform) {
        Platform.INSTAGRAM -> Box(base.background(InstagramBrush), contentAlignment = Alignment.Center) {
            BrandGlyph(R.drawable.ic_brand_instagram, glyph)
        }
        Platform.WHATSAPP -> Box(base.background(WhatsAppGreen), contentAlignment = Alignment.Center) {
            BrandGlyph(R.drawable.ic_brand_whatsapp, glyph)
        }
        Platform.X -> Box(base.background(Color.Black).border(1.dp, Z.Outline, CircleShape), contentAlignment = Alignment.Center) {
            BrandGlyph(R.drawable.ic_brand_x, glyph * 0.9f)
        }
        Platform.TIKTOK -> Box(base.background(Color.Black).border(1.dp, Z.Outline, CircleShape), contentAlignment = Alignment.Center) {
            // TikTok's signature cyan/red split behind the white note.
            val shift = (size.value * 0.035f).coerceAtLeast(0.6f).dp
            BrandGlyph(R.drawable.ic_brand_tiktok, glyph, TikTokCyan, Modifier.offset(-shift, -shift))
            BrandGlyph(R.drawable.ic_brand_tiktok, glyph, TikTokRed, Modifier.offset(shift, shift))
            BrandGlyph(R.drawable.ic_brand_tiktok, glyph)
        }
        Platform.YOUTUBE -> Box(base.background(Color(0xFFFF0033)), contentAlignment = Alignment.Center) {
            BrandGlyph(R.drawable.ic_brand_youtube, glyph * 1.05f)
        }
        Platform.PINTEREST -> Box(base.background(Color(0xFFE60023)), contentAlignment = Alignment.Center) {
            BrandGlyph(R.drawable.ic_brand_pinterest, glyph)
        }
        Platform.BLUESKY -> Box(base.background(Color(0xFF1185FE)), contentAlignment = Alignment.Center) {
            BrandGlyph(R.drawable.ic_brand_bluesky, glyph * 0.95f)
        }
        Platform.REDDIT -> Box(base.background(Color(0xFFFF4500)), contentAlignment = Alignment.Center) {
            BrandGlyph(R.drawable.ic_brand_reddit, glyph)
        }
        Platform.FACEBOOK -> Box(base.background(Color(0xFF0866FF)), contentAlignment = Alignment.Center) {
            BrandGlyph(R.drawable.ic_brand_facebook, size * 0.72f)
        }
        Platform.SNAPCHAT -> Box(base.background(Color(0xFFFFFC00)), contentAlignment = Alignment.Center) {
            BrandGlyph(R.drawable.ic_brand_snapchat, glyph, Color.Black)
        }
        Platform.DIRECT -> Box(base.background(Z.Violet.copy(alpha = 0.2f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Download, null, tint = Z.Violet, modifier = Modifier.size(glyph))
        }
        Platform.UNKNOWN -> Box(base.background(Z.SurfaceHigh), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Link, null, tint = Z.TextDim, modifier = Modifier.size(glyph))
        }
    }
}

/** WhatsApp Business: the speech-bubble outline with a bold "B", on Business teal-green. */
@Composable
fun WhatsAppBusinessBadge(size: Dp = 36.dp) {
    Box(Modifier.size(size).clip(CircleShape).background(WhatsAppBusinessGreen), contentAlignment = Alignment.Center) {
        BrandGlyph(R.drawable.ic_brand_whatsapp_business, size * 0.6f)
    }
}

@Composable
private fun BrandGlyph(@DrawableRes id: Int, size: Dp, tint: Color = Color.White, modifier: Modifier = Modifier) {
    Icon(painterResource(id), null, tint = tint, modifier = modifier.size(size))
}

// ---------------------------------------------------------------------------------------------
// Logo
// ---------------------------------------------------------------------------------------------

private val ZGradient = listOf(Color(0xFF8B6BFF), Z.Pink, Z.Amber)
private val SparkleColor = Color(0xFFFFC56B)

/** Four-point curved star, the sparkle used in the logo and on the mascot's antenna. */
private fun DrawScope.sparkle(center: Offset, r: Float, color: Color) {
    val p = Path().apply {
        moveTo(center.x, center.y - r)
        quadraticTo(center.x, center.y, center.x + r, center.y)
        quadraticTo(center.x, center.y, center.x, center.y + r)
        quadraticTo(center.x, center.y, center.x - r, center.y)
        quadraticTo(center.x, center.y, center.x, center.y - r)
        close()
    }
    drawPath(p, color)
}

/**
 * The ZUNO mark: a rounded gradient Z with a soft echo behind it and a twinkling sparkle.
 * Drawn on a 108-unit grid that matches the launcher icon.
 */
@Composable
fun ZunoMark(size: Dp, modifier: Modifier = Modifier, animated: Boolean = true) {
    val t = rememberInfiniteTransition(label = "mark")
    val spin by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2600, easing = LinearEasing)), label = "twinkle")
    val twinkle = if (animated) spin else 0.25f
    Canvas(
        modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(Color(0xFF0E0E16))
            .border(1.dp, Z.Outline, RoundedCornerShape(size * 0.3f)),
    ) {
        val u = this.size.width / 108f
        // Glow
        drawRect(Brush.radialGradient(listOf(Z.Violet.copy(alpha = 0.35f), Color.Transparent), Offset(40 * u, 38 * u), 62 * u))
        drawRect(Brush.radialGradient(listOf(Z.Pink.copy(alpha = 0.22f), Color.Transparent), Offset(80 * u, 84 * u), 48 * u))
        // Zoom the mark so it fills a small tile (the launcher grid leaves room for masks).
        scale(1.35f, Offset(54 * u, 54 * u)) {
            fun zPath(dx: Float, dy: Float) = Path().apply {
                moveTo((39 + dx) * u, (40 + dy) * u); lineTo((69 + dx) * u, (40 + dy) * u)
                lineTo((39 + dx) * u, (68 + dy) * u); lineTo((69 + dx) * u, (68 + dy) * u)
            }
            val stroke = Stroke(9 * u, cap = StrokeCap.Round, join = StrokeJoin.Round)
            drawPath(zPath(-3.5f, 3.5f), Z.Violet.copy(alpha = 0.35f), style = stroke)
            drawPath(zPath(0f, 0f), Brush.linearGradient(ZGradient, Offset(39 * u, 40 * u), Offset(69 * u, 68 * u)), style = stroke)
            // Sparkle pulses and turns a little.
            val pulse = 0.75f + 0.25f * sin(twinkle * 2 * PI).toFloat()
            rotate(twinkle * 90f, Offset(74 * u, 31 * u)) { sparkle(Offset(74 * u, 31 * u), 6 * u * pulse, SparkleColor) }
            sparkle(Offset(80.5f * u, 40.5f * u), 2.6f * u * (1.75f - pulse), SparkleColor.copy(alpha = 0.8f))
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Mascot
// ---------------------------------------------------------------------------------------------

enum class Mood { HAPPY, EXCITED, WORKING, SAD, SLEEPY }

/**
 * Zuno, the app's little buddy: a gradient squircle with blinking eyes and a sparkle antenna.
 * Happy when idle, excited when something good happens, scanning while it fetches, sad on errors
 * and asleep on empty screens.
 *
 * Tap it and it hops with a burst of sparkles; tap it five times quickly and it does a flip.
 * [onTap] runs on every tap (for speech bubbles and the like).
 */
@Composable
fun Mascot(mood: Mood, size: Dp, modifier: Modifier = Modifier, onTap: (() -> Unit)? = null) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val jump = remember { Animatable(0f) }
    val burst = remember { Animatable(1f) }
    val flip = remember { Animatable(0f) }
    var excitedUntil by remember { mutableLongStateOf(0L) }
    var taps by remember { mutableStateOf(listOf<Long>()) }
    var now by remember { mutableLongStateOf(0L) }
    LaunchedEffect(excitedUntil) {
        now = System.currentTimeMillis()
        val wait = excitedUntil - now
        if (wait > 0) { delay(wait); now = System.currentTimeMillis() }
    }
    val shown = if (excitedUntil > now) Mood.EXCITED else mood

    val tapModifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val t = System.currentTimeMillis()
        excitedUntil = t + 1400
        taps = (taps + t).filter { t - it < 2000 }
        val doFlip = taps.size >= 5
        if (doFlip) taps = emptyList()
        scope.launch {
            jump.snapTo(0f)
            jump.animateTo(-0.22f, tween(160, easing = FastOutSlowInEasing))
            jump.animateTo(0f, spring(dampingRatio = 0.35f, stiffness = 500f))
        }
        scope.launch { burst.snapTo(0f); burst.animateTo(1f, tween(650, easing = LinearEasing)) }
        if (doFlip) scope.launch {
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            flip.snapTo(0f); flip.animateTo(360f, tween(700, easing = FastOutSlowInEasing))
        }
        onTap?.invoke()
    }

    val t = rememberInfiniteTransition(label = "mascot")
    val bob by t.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(if (shown == Mood.WORKING || shown == Mood.EXCITED) 600 else 2000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bob",
    )
    val look by t.animateFloat(-1f, 1f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "look")
    val spin by t.animateFloat(0f, 360f, infiniteRepeatable(tween(4000, easing = LinearEasing)), label = "spin")
    val floatZ by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "zz")

    // Blink at random intervals.
    val blink = remember { Animatable(1f) }
    LaunchedEffect(shown) {
        if (shown == Mood.SLEEPY) return@LaunchedEffect
        while (true) {
            delay(Random.nextLong(2200, 4800))
            blink.animateTo(0.08f, tween(80))
            blink.animateTo(1f, tween(120))
        }
    }

    Canvas(
        modifier.size(size)
            .graphicsLayer {
                translationY = jump.value * this.size.height
                rotationZ = flip.value
            }
            .then(tapModifier),
    ) {
        val s = this.size.width
        val lift = -(if (shown == Mood.SLEEPY) 0.015f else 0.04f) * s * bob
        val bodyTop = 0.24f * s + lift
        val bodySize = Size(0.78f * s, 0.7f * s)
        val bodyLeft = (s - bodySize.width) / 2

        // Shadow (shrinks while airborne)
        val air = 1f + jump.value * 2.5f
        drawOval(
            Color.Black.copy(alpha = 0.35f * air.coerceIn(0.3f, 1f)),
            Offset(0.24f * s + (1 - air) * 0.13f * s, 0.94f * s - jump.value * s), Size(0.52f * s * air * (1f - 0.1f * bob), 0.05f * s),
        )

        // Antenna with sparkle
        val tip = Offset(0.62f * s, 0.1f * s + lift)
        drawLine(Z.TextDim.copy(alpha = 0.7f), Offset(0.56f * s, bodyTop + 0.01f * s), tip, strokeWidth = 0.025f * s, cap = StrokeCap.Round)
        rotate(spin, tip) { sparkle(tip, (if (shown == Mood.EXCITED) 0.1f else 0.075f) * s, SparkleColor) }

        // Body
        drawRoundRect(
            Brush.linearGradient(ZGradient, Offset(bodyLeft, bodyTop), Offset(bodyLeft + bodySize.width, bodyTop + bodySize.height)),
            Offset(bodyLeft, bodyTop), bodySize, CornerRadius(0.3f * s),
        )
        drawRoundRect(
            Color.White.copy(alpha = 0.14f), Offset(bodyLeft + 0.07f * s, bodyTop + 0.05f * s),
            Size(bodySize.width * 0.5f, 0.1f * s), CornerRadius(0.05f * s),
        )

        // Eyes
        val eyeY = bodyTop + 0.28f * s
        val eyeR = (if (shown == Mood.EXCITED) 0.115f else 0.1f) * s
        listOf(0.37f, 0.63f).forEach { ex ->
            val c = Offset(ex * s, eyeY)
            if (shown == Mood.SLEEPY) {
                drawArc(Color.White, 10f, 160f, false, Offset(c.x - eyeR * 0.8f, c.y - eyeR * 0.6f), Size(eyeR * 1.6f, eyeR * 1.1f),
                    style = Stroke(0.03f * s, cap = StrokeCap.Round))
            } else if (shown == Mood.EXCITED && blink.value > 0.4f) {
                // Happy closed "^ ^" eyes
                drawArc(Color.White, 200f, 140f, false, Offset(c.x - eyeR * 0.85f, c.y - eyeR * 0.5f), Size(eyeR * 1.7f, eyeR * 1.4f),
                    style = Stroke(0.035f * s, cap = StrokeCap.Round))
            } else {
                val h = eyeR * 2 * blink.value
                drawOval(Color.White, Offset(c.x - eyeR, c.y - h / 2), Size(eyeR * 2, h))
                if (blink.value > 0.4f) {
                    val px = when (shown) { Mood.WORKING -> look * eyeR * 0.45f; Mood.SAD -> 0f; else -> eyeR * 0.15f }
                    val py = if (shown == Mood.SAD) eyeR * 0.35f else 0f
                    drawCircle(Color(0xFF1A1030), eyeR * 0.5f, Offset(c.x + px, c.y + py))
                    drawCircle(Color.White, eyeR * 0.16f, Offset(c.x + px + eyeR * 0.18f, c.y + py - eyeR * 0.2f))
                }
            }
        }

        // Cheeks (rosier when excited)
        listOf(0.27f, 0.73f).forEach { cx ->
            drawOval(
                Color(0xFFFF8FB8).copy(alpha = if (shown == Mood.EXCITED) 0.8f else 0.55f),
                Offset(cx * s - 0.05f * s, eyeY + 0.1f * s), Size(0.1f * s, 0.05f * s),
            )
        }

        // Mouth
        val my = eyeY + 0.16f * s
        val mouth = Stroke(0.03f * s, cap = StrokeCap.Round)
        val dark = Color(0xFF1A1030)
        when (shown) {
            Mood.HAPPY -> drawArc(dark, 20f, 140f, false, Offset(0.42f * s, my - 0.07f * s), Size(0.16f * s, 0.12f * s), style = mouth)
            Mood.EXCITED -> {
                drawArc(dark, 0f, 180f, true, Offset(0.41f * s, my - 0.06f * s), Size(0.18f * s, 0.14f * s))
                drawArc(Color(0xFFFF6F9A), 20f, 140f, true, Offset(0.45f * s, my - 0.0f * s), Size(0.1f * s, 0.07f * s))
            }
            Mood.WORKING -> drawOval(dark, Offset(0.47f * s, my - 0.02f * s), Size(0.06f * s, 0.07f * s))
            Mood.SAD -> drawArc(dark, 200f, 140f, false, Offset(0.43f * s, my), Size(0.14f * s, 0.1f * s), style = mouth)
            Mood.SLEEPY -> drawLine(dark, Offset(0.46f * s, my), Offset(0.54f * s, my), 0.03f * s, StrokeCap.Round)
        }

        // Floating "z" when asleep
        if (shown == Mood.SLEEPY) {
            val zx = 0.8f * s + floatZ * 0.08f * s
            val zy = 0.22f * s - floatZ * 0.16f * s
            val zs = 0.07f * s * (0.6f + floatZ * 0.6f)
            val a = (1f - floatZ).coerceIn(0f, 1f)
            val zp = Path().apply { moveTo(zx, zy); lineTo(zx + zs, zy); lineTo(zx, zy + zs); lineTo(zx + zs, zy + zs) }
            drawPath(zp, Z.TextDim.copy(alpha = a), style = Stroke(0.02f * s, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }

        // Sparkle burst after a tap
        if (burst.value < 1f) {
            val center = Offset(0.5f * s, bodyTop + bodySize.height * 0.45f)
            val colors = listOf(SparkleColor, Z.Pink, Color.White, Z.Violet, SparkleColor, Z.Mint)
            repeat(6) { i ->
                val angle = (i * 60f + 30f) * (PI / 180f).toFloat()
                val dist = (0.3f + 0.35f * burst.value) * s
                val p = Offset(center.x + kotlin.math.cos(angle) * dist, center.y + sin(angle) * dist)
                sparkle(p, 0.06f * s * (1f - burst.value * 0.6f), colors[i].copy(alpha = 1f - burst.value))
            }
        }
    }
}

/** A rounded speech bubble with a small tail pointing up toward the speaker. */
@Composable
fun SpeechBubble(text: String, modifier: Modifier = Modifier, tailFromEnd: Dp = 32.dp) {
    Box(modifier) {
        Canvas(Modifier.matchParentSize()) {
            val tail = 9.dp.toPx()
            val x = if (tailFromEnd.value == 0f) size.width / 2 else size.width - tailFromEnd.toPx()
            val path = Path().apply { moveTo(x - tail, tail + 1); lineTo(x, 0f); lineTo(x + tail, tail + 1); close() }
            drawPath(path, Z.SurfaceHigh)
        }
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium, color = Z.Text,
            modifier = Modifier.padding(top = 8.dp).clip(RoundedCornerShape(16.dp)).background(Z.SurfaceHigh)
                .border(1.dp, Z.Outline, RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}
