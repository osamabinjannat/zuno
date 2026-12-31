package com.zuno.app.ui.components

import androidx.annotation.DrawableRes
import android.animation.ValueAnimator
import android.content.res.Resources
import android.util.LruCache
import androidx.compose.foundation.Image
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntSize
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.cos
import kotlin.math.roundToInt
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import kotlinx.coroutines.launch
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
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

private val SparkleColor = Color(0xFFFFC56B)

/** Four-point curved star, used for the burst when you tap the mascot. */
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
 * The ZUNO mark: the 3D Z on its dark tile, like the launcher icon. It sways gently in space
 * unless [animated] is off.
 */
@Composable
fun ZunoMark(size: Dp, modifier: Modifier = Modifier, animated: Boolean = true) {
    val t = rememberInfiniteTransition(label = "mark")
    val sway by t.animateFloat(-1f, 1f, infiniteRepeatable(tween(2600, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "sway")
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(Color(0xFF0E0E16))
            .drawBehind {
                val w = this.size.width
                drawRect(Brush.radialGradient(listOf(Z.Violet.copy(alpha = 0.35f), Color.Transparent), Offset(0.37f * w, 0.35f * w), 0.58f * w))
                drawRect(Brush.radialGradient(listOf(Z.Pink.copy(alpha = 0.22f), Color.Transparent), Offset(0.74f * w, 0.78f * w), 0.45f * w))
            }
            .border(1.dp, Z.Outline, RoundedCornerShape(size * 0.3f)),
        contentAlignment = Alignment.Center,
    ) {
        Image(
            painterResource(R.drawable.zuno_mark), null,
            Modifier.size(size * 0.8f).graphicsLayer {
                if (animated) {
                    rotationY = 14f * sway
                    rotationX = 4f * sway
                    cameraDistance = 10f * density
                }
            },
        )
    }
}

// ---------------------------------------------------------------------------------------------
// Mascot
// ---------------------------------------------------------------------------------------------

enum class Mood { HAPPY, EXCITED, WORKING, SAD, SLEEPY }

/** One set of 3D pictures (made by docs/mascot3d) and the picture it starts on. */
private enum class Reel(val start: Int, vararg val ids: Int) {
    /** 0-6 turn from left to right with 3 facing you; 7-13 are the same turns with the eyes shut. */
    HAPPY(
        3,
        R.drawable.zuno_happy_0, R.drawable.zuno_happy_1, R.drawable.zuno_happy_2, R.drawable.zuno_happy_3,
        R.drawable.zuno_happy_4, R.drawable.zuno_happy_5, R.drawable.zuno_happy_6,
        R.drawable.zuno_blink_0, R.drawable.zuno_blink_1, R.drawable.zuno_blink_2, R.drawable.zuno_blink_3,
        R.drawable.zuno_blink_4, R.drawable.zuno_blink_5, R.drawable.zuno_blink_6,
    ),
    EXCITED(1, R.drawable.zuno_excited_0, R.drawable.zuno_excited_1, R.drawable.zuno_excited_2, R.drawable.zuno_excited_3),
    WORKING(
        3,
        R.drawable.zuno_working_0, R.drawable.zuno_working_1, R.drawable.zuno_working_2, R.drawable.zuno_working_3,
        R.drawable.zuno_working_4, R.drawable.zuno_working_5, R.drawable.zuno_working_6,
    ),
    SAD(1, R.drawable.zuno_sad_0, R.drawable.zuno_sad_1, R.drawable.zuno_sad_2),
    SLEEPY(0, R.drawable.zuno_sleepy_0),
    WAVE(0, R.drawable.zuno_wave),
    SPIN(
        0,
        R.drawable.zuno_spin_00, R.drawable.zuno_spin_01, R.drawable.zuno_spin_02, R.drawable.zuno_spin_03,
        R.drawable.zuno_spin_04, R.drawable.zuno_spin_05, R.drawable.zuno_spin_06, R.drawable.zuno_spin_07,
        R.drawable.zuno_spin_08, R.drawable.zuno_spin_09, R.drawable.zuno_spin_10, R.drawable.zuno_spin_11,
    ),
}

private class Film(val reel: Reel, val frames: List<ImageBitmap>)

/** Keeps the reels used lately, up to 30 pictures (about 10 MB), so changing mood is instant. */
private val films = object : LruCache<Reel, Film>(30) {
    override fun sizeOf(key: Reel, value: Film) = value.frames.size
}

private suspend fun loadFilm(res: Resources, reel: Reel): Film = films.get(reel) ?: withContext(Dispatchers.IO) {
    Film(reel, reel.ids.map { ImageBitmap.imageResource(res, it) }).also { films.put(reel, it) }
}

/**
 * Zuno, the app's little buddy, in 3D: he looks around and blinks when idle, cheers when something
 * good happens, searches while it fetches, droops on errors and sleeps on empty screens.
 *
 * Tap him and he hops with a burst of sparkles; five quick taps make him spin all the way round.
 * [onTap] runs on every tap (for speech bubbles and the like). With [greet] he waves first.
 */
@Composable
fun Mascot(mood: Mood, size: Dp, modifier: Modifier = Modifier, greet: Boolean = false, onTap: (() -> Unit)? = null) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    val res = LocalContext.current.resources
    val jump = remember { Animatable(0f) }
    val burst = remember { Animatable(1f) }
    var cheering by remember { mutableStateOf(false) }
    var cheer by remember { mutableIntStateOf(0) }
    var spinning by remember { mutableStateOf(false) }
    var waving by remember { mutableStateOf(greet) }
    var taps by remember { mutableStateOf(listOf<Long>()) }
    LaunchedEffect(cheer) { if (cheer > 0) { cheering = true; delay(1400); cheering = false } }
    LaunchedEffect(Unit) { if (waving) { delay(2200); waving = false } }

    val shown = if (cheering) Mood.EXCITED else mood
    val reel = when {
        spinning -> Reel.SPIN
        shown == Mood.EXCITED -> Reel.EXCITED
        shown == Mood.WORKING -> Reel.WORKING
        shown == Mood.SAD -> Reel.SAD
        shown == Mood.SLEEPY -> Reel.SLEEPY
        waving -> Reel.WAVE
        else -> Reel.HAPPY
    }

    // The previous reel stays on screen until the next one is ready, so there is never a gap.
    var film by remember { mutableStateOf(films.get(reel)) }
    var at by remember { mutableIntStateOf(reel.start) }
    LaunchedEffect(reel) {
        val next = loadFilm(res, reel)
        at = reel.start
        film = next
        // With animations switched off in Android's settings, Zuno holds still.
        val still = !ValueAnimator.areAnimatorsEnabled()
        if (reel == Reel.SPIN) {
            if (!still) for (i in reel.ids.indices) { at = i; delay(58) }
            spinning = false
        } else if (!still) play(reel) { at = it }
    }

    val tapModifier = Modifier
        .semantics { contentDescription = "Zuno" }
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClickLabel = "Say hi") {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            val t = System.currentTimeMillis()
            taps = (taps + t).filter { t - it < 2000 }
            cheer++
            waving = false
            if (taps.size >= 5) {
                taps = emptyList()
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                spinning = true
            }
            scope.launch {
                jump.snapTo(0f)
                jump.animateTo(-0.22f, tween(160, easing = FastOutSlowInEasing))
                jump.animateTo(0f, spring(dampingRatio = 0.35f, stiffness = 500f))
            }
            scope.launch { burst.snapTo(0f); burst.animateTo(1f, tween(650, easing = LinearEasing)) }
            onTap?.invoke()
        }

    val t = rememberInfiniteTransition(label = "mascot")
    val lively = shown == Mood.WORKING || shown == Mood.EXCITED || reel == Reel.WAVE
    val bob by t.animateFloat(
        0f, 1f,
        infiniteRepeatable(tween(if (lively) 420 else 2000, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "bob",
    )
    val floatZ by t.animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing)), label = "zz")

    Canvas(modifier.size(size).then(tapModifier)) {
        val s = this.size.width
        val ground = 0.955f * s
        val asleep = shown == Mood.SLEEPY
        val lift = (jump.value - (if (asleep) 0f else 0.03f) * bob) * s

        // Shadow: stays on the ground and shrinks while Zuno is in the air.
        val air = (1f + jump.value * 2.5f - (if (asleep) 0f else 0.1f) * bob).coerceIn(0.2f, 1.15f)
        val shadow = Offset(0.5f * s, ground)
        scale(1f, 0.13f, shadow) {
            val r = 0.34f * s * air
            drawCircle(Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.55f * air.coerceAtMost(1f)), Color.Transparent), shadow, r), r, shadow)
        }

        // Stretches on the way up, squashes on landing and breathes in between.
        film?.let { f ->
            val stretch = 1f - 0.35f * jump.value + (if (asleep) 0.03f else 0.012f) * bob
            val tilt = if (f.reel == Reel.WAVE) 5f * (bob - 0.5f) else 0f
            withTransform({
                translate(0f, lift)
                scale(2f - stretch, stretch, Offset(0.5f * s, ground))
                rotate(tilt, Offset(0.5f * s, ground))
            }) {
                drawImage(
                    f.frames[at.coerceIn(f.frames.indices)],
                    dstSize = IntSize(s.roundToInt(), s.roundToInt()), filterQuality = FilterQuality.Medium,
                )
            }
        }

        // Floating "z" when asleep
        if (asleep) {
            val zx = 0.84f * s + floatZ * 0.08f * s
            val zy = 0.2f * s - floatZ * 0.16f * s
            val zs = 0.07f * s * (0.6f + floatZ * 0.6f)
            val zp = Path().apply { moveTo(zx, zy); lineTo(zx + zs, zy); lineTo(zx, zy + zs); lineTo(zx + zs, zy + zs) }
            drawPath(zp, Z.TextDim.copy(alpha = (1f - floatZ).coerceIn(0f, 1f)), style = Stroke(0.02f * s, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }

        // Sparkle burst after a tap
        if (burst.value < 1f) {
            val center = Offset(0.5f * s, 0.55f * s)
            val colors = listOf(SparkleColor, Z.Pink, Color.White, Z.Violet, SparkleColor, Z.Mint)
            repeat(6) { i ->
                val angle = (i * 60f + 30f) * (PI / 180f).toFloat()
                val dist = (0.34f + 0.35f * burst.value) * s
                val p = Offset(center.x + cos(angle) * dist, center.y + sin(angle) * dist)
                sparkle(p, 0.06f * s * (1f - burst.value * 0.6f), colors[i].copy(alpha = 1f - burst.value))
            }
        }
    }
}

/** Plays [reel] until cancelled, calling [show] with each picture's number. */
private suspend fun play(reel: Reel, show: (Int) -> Unit) {
    var at = reel.start
    suspend fun turnTo(target: Int, step: Long) {
        while (at != target) { at += if (target > at) 1 else -1; show(at); delay(step) }
    }
    when (reel) {
        Reel.HAPPY -> while (true) {
            delay(Random.nextLong(900, 2600))
            if (Random.nextInt(5) < 3) {
                repeat(if (Random.nextInt(4) == 0) 2 else 1) { show(at + 7); delay(110); show(at); delay(130) }
            } else turnTo(if (at == 3) listOf(0, 1, 5, 6).random() else 3, 34)
        }
        Reel.WORKING -> while (true) { turnTo(6, 55); delay(260); turnTo(0, 55); delay(260) }
        Reel.EXCITED -> while (true) { turnTo(3, 70); turnTo(0, 70) }
        Reel.SAD -> while (true) { delay(1500); turnTo(2, 90); delay(1500); turnTo(0, 90) }
        else -> Unit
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
