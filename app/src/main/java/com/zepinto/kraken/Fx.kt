package com.zepinto.kraken

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.HapticFeedbackConstants
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/** Plays a sound effect at a playback rate (1 is normal; higher is higher pitched). */
val LocalSfx = staticCompositionLocalOf<(Cue, Float) -> Unit> { { _, _ -> } }

/** How the phone is leaning away from the way it is usually held: x and y between -1 and 1. */
val LocalTilt = compositionLocalOf<State<Offset>> { mutableStateOf(Offset.Zero) }

/**
 * Follows the accelerometer while the app is in the foreground. The resting pose is learned slowly, so however the
 * phone is held counts as level, and only movement away from it shows.
 */
@Composable
fun rememberTilt(): State<Offset> {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val tilt = remember { mutableStateOf(Offset.Zero) }
    DisposableEffect(owner) {
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        var restX = 0f
        var restY = 0f
        var first = true
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val x = -event.values[0] / SensorManager.GRAVITY_EARTH
                val y = event.values[1] / SensorManager.GRAVITY_EARTH
                if (first) {
                    restX = x; restY = y; first = false
                }
                restX += (x - restX) * 0.01f
                restY += (y - restY) * 0.01f
                val target = Offset(((x - restX) * 3f).coerceIn(-1f, 1f), ((y - restY) * 3f).coerceIn(-1f, 1f))
                tilt.value = tilt.value + (target - tilt.value) * 0.18f
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
        }
        val observer = LifecycleEventObserver { _, event ->
            if (sensor == null) return@LifecycleEventObserver
            if (event == Lifecycle.Event.ON_RESUME) manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
            if (event == Lifecycle.Event.ON_PAUSE) manager.unregisterListener(listener)
        }
        owner.lifecycle.addObserver(observer)
        onDispose {
            owner.lifecycle.removeObserver(observer)
            manager?.unregisterListener(listener)
        }
    }
    return tilt
}

/**
 * A chunky button: a coloured face standing on a darker base, which sinks into the base while pressed.
 * It clicks (sound and a touch of vibration) when tapped. [radius] null makes it a pill.
 */
@Composable
fun Press3D(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = Palette.Sun,
    radius: Dp? = null,
    depth: Dp = 6.dp,
    cue: Cue? = Cue.TAP,
    rate: Float = 1f,
    padding: PaddingValues = PaddingValues(horizontal = 22.dp),
    gloss: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val sfx = LocalSfx.current
    val view = LocalView.current
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val press = animateFloatAsState(if (pressed && enabled) 1f else 0f, spring(stiffness = Spring.StiffnessHigh), label = "press")
    val face = if (enabled) color else Color(0xFF3B3660)
    val base = if (enabled) color.darken(0.45f) else Color(0xFF24213F)
    Box(
        modifier
            .clickable(source, indication = null, enabled = enabled, role = Role.Button) {
                cue?.let { sfx(it, rate) }
                view.performHapticFeedback(HapticFeedbackConstants.VIRTUAL_KEY)
                onClick()
            }
            .drawBehind {
                val d = depth.toPx()
                val h = size.height - d
                val r = CornerRadius(radius?.toPx() ?: (h / 2f))
                val y = press.value * d
                drawRoundRect(base, Offset(0f, d), Size(size.width, h), r)
                drawRoundRect(Brush.verticalGradient(listOf(face.lighten(0.16f), face), y, y + h), Offset(0f, y), Size(size.width, h), r)
                if (enabled && gloss) {
                    val inset = min(h * 0.32f, size.width * 0.2f)
                    drawRoundRect(
                        Color.White.copy(alpha = 0.15f),
                        Offset(inset, y + h * 0.10f),
                        Size(size.width - inset * 2, h * 0.18f),
                        CornerRadius(h * 0.09f),
                    )
                }
            }
            .padding(bottom = depth)
            .padding(padding),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.graphicsLayer { translationY = press.value * depth.toPx() }, contentAlignment = Alignment.Center, content = content)
    }
}

/** The main kind of button: a wide 3D pill with a label. */
@Composable
fun PillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    color: Color = Palette.Sun,
    content: Color = Palette.Ink,
    cue: Cue? = Cue.TAP,
    fontSize: TextUnit = 19.sp,
) {
    Press3D(onClick, modifier.defaultMinSize(minHeight = 62.dp), enabled, color, cue = cue) {
        Text(
            text,
            color = if (enabled) content else Color.White.copy(alpha = 0.45f),
            fontSize = fontSize,
            fontWeight = FontWeight.Bold,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private class Flake(
    val x: Float, val delay: Float, val speed: Float, val sway: Float, val swayRate: Float,
    val size: Float, val spin: Float, val flip: Float, val phase: Float, val color: Color,
)

/** Paper confetti tumbling down the screen for a few seconds: each piece spins and flips as it falls. */
@Composable
fun Confetti(modifier: Modifier = Modifier, colors: List<Color> = listOf(Palette.Sun, Palette.Aqua, Palette.Mint, Palette.Lilac, Palette.Red, Palette.Blue), seconds: Float = 7f) {
    val time = rememberTime()
    val flakes = remember {
        val rng = Random.Default
        List(120) {
            Flake(
                x = rng.nextFloat(), delay = rng.nextFloat() * 2.2f, speed = 0.28f + rng.nextFloat() * 0.34f,
                sway = 0.02f + rng.nextFloat() * 0.04f, swayRate = 1.5f + rng.nextFloat() * 2.5f,
                size = 7f + rng.nextFloat() * 7f, spin = (rng.nextFloat() - 0.5f) * 500f, flip = 3f + rng.nextFloat() * 6f,
                phase = rng.nextFloat() * TWO_PI, color = colors[rng.nextInt(colors.size)],
            )
        }
    }
    Canvas(modifier.graphicsLayer()) {
        val t = time.value
        flakes.forEach { f ->
            val age = t - f.delay
            if (age < 0f) return@forEach
            var y = -0.05f + f.speed * age
            // keep raining until the time is up, then let the last pieces fall off the screen
            if (t < seconds) y = (y + 0.05f) % 1.1f - 0.05f
            if (y > 1.05f) return@forEach
            val centre = Offset(size.width * (f.x + f.sway * sin(age * f.swayRate + f.phase)), size.height * y)
            val w = f.size * density
            rotate(age * f.spin + f.phase * 57f, centre) {
                val seen = abs(cos(age * f.flip + f.phase))
                drawRect(
                    if (seen < 0.35f) f.color.darken(0.25f) else f.color,
                    Offset(centre.x - w / 2f, centre.y - w * 0.3f * seen),
                    Size(w, w * 0.6f * seen + 1f),
                )
            }
        }
    }
}
