package com.zepinto.kraken

import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import kotlin.math.sin

/**
 * The Kraken itself, small and round. On Android 13 and later it is a real 3D creature, ray-marched in a small
 * shader: it bobs, blinks, curls its tentacles and turns with the tilt of the phone. Older phones get a shaded 2D one.
 *
 * [mood] 0 is calm, 1 is woken up (wide eyes, open mouth).
 */
@Composable
fun KrakenMascot(modifier: Modifier = Modifier, body: Color = Color(0xFF8E5BE8), rim: Color = Palette.Aqua, mood: Float = 0f) {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        val shader = remember { runCatching { RuntimeShader(KRAKEN_SHADER) }.getOrNull() }
        if (shader != null) {
            Kraken3D(shader, modifier, body, rim, mood)
            return
        }
    }
    KrakenFlat(modifier, body, rim, mood)
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun Kraken3D(shader: RuntimeShader, modifier: Modifier, body: Color, rim: Color, mood: Float) {
    val time = rememberTime()
    val tilt = LocalTilt.current
    Canvas(modifier.aspectRatio(1f).graphicsLayer()) {
        val t = time.value
        val lean = tilt.value
        shader.setFloatUniform("iRes", size.width, size.height)
        shader.setFloatUniform("iTime", t)
        shader.setFloatUniform("iRot", lean.x * 0.6f + 0.22f * sin(t * 0.7f), -lean.y * 0.35f + 0.06f * sin(t * 0.9f))
        shader.setFloatUniform("iBody", body.red, body.green, body.blue)
        shader.setFloatUniform("iRim", rim.red, rim.green, rim.blue)
        shader.setFloatUniform("iMood", mood)
        drawRect(ShaderBrush(shader))
    }
}

@Composable
private fun KrakenFlat(modifier: Modifier, body: Color, rim: Color, mood: Float) {
    val time = rememberTime()
    Canvas(modifier.aspectRatio(1f).graphicsLayer()) {
        val s = size.minDimension
        val t = time.value
        drawOval(
            Brush.radialGradient(listOf(Color.Black.copy(alpha = 0.35f), Color.Transparent), Offset(s * 0.5f, s * 0.93f), s * 0.26f),
            topLeft = Offset(s * 0.24f, s * 0.89f), size = Size(s * 0.52f, s * 0.08f),
        )
        translate(top = s * 0.03f * sin(t * 2.2f)) {
            val wave = s * 0.02f * sin(t * 2f)
            val path = Path().apply {
                moveTo(s * 0.2f, s * 0.4f)
                arcTo(Rect(s * 0.2f, s * 0.08f, s * 0.8f, s * 0.68f), 180f, 180f, false)
                lineTo(s * 0.8f, s * 0.80f)
                quadraticTo(s * 0.7f, s * 0.92f + wave, s * 0.6f, s * 0.80f)
                quadraticTo(s * 0.5f, s * 0.92f - wave, s * 0.4f, s * 0.80f)
                quadraticTo(s * 0.3f, s * 0.92f + wave, s * 0.2f, s * 0.80f)
                close()
            }
            drawPath(
                path,
                Brush.radialGradient(
                    listOf(body, body, lerpColor(body, rim, 0.45f), lerpColor(body, rim, 0.8f).darken(0.15f)),
                    center = Offset(s * 0.38f, s * 0.28f), radius = s * 0.62f,
                ),
            )
            val eyes = Palette.Ink
            val blink = if (t % 3.9f < 0.14f) 0.15f else 1f
            listOf(0.4f, 0.6f).forEach { x ->
                drawOval(eyes, Offset(s * (x - 0.045f), s * (0.40f - 0.06f * blink)), Size(s * 0.09f, s * 0.12f * blink * (1f + 0.25f * mood)))
                if (blink == 1f) drawCircle(Color.White, s * 0.014f, Offset(s * (x + 0.015f), s * 0.37f))
            }
            drawOval(eyes, Offset(s * 0.47f, s * 0.52f), Size(s * 0.06f, s * (0.045f + 0.05f * mood)))
            drawCircle(Palette.Red.copy(alpha = 0.55f), s * 0.045f, Offset(s * 0.30f, s * 0.52f))
            drawCircle(Palette.Red.copy(alpha = 0.55f), s * 0.045f, Offset(s * 0.70f, s * 0.52f))
        }
    }
}

private fun lerpColor(a: Color, b: Color, f: Float) = androidx.compose.ui.graphics.lerp(a, b, f)

/** The ghost as a signed distance field: a capsule body cut by a rippling hem, with two stubby arms. */
private const val KRAKEN_SHADER = """
uniform float2 iRes;
uniform float iTime;
uniform float2 iRot;
uniform float3 iBody;
uniform float3 iRim;
uniform float iMood;

float smin(float a, float b, float k) {
    float h = clamp(0.5 + 0.5 * (b - a) / k, 0.0, 1.0);
    return mix(b, a, h) - k * h * (1.0 - h);
}
float3 rotY(float3 p, float a) {
    float c = cos(a); float s = sin(a);
    return float3(c * p.x + s * p.z, p.y, -s * p.x + c * p.z);
}
float3 rotX(float3 p, float a) {
    float c = cos(a); float s = sin(a);
    return float3(p.x, c * p.y - s * p.z, s * p.y + c * p.z);
}
float map(float3 p) {
    float flare = 1.0 + 0.16 * smoothstep(0.25, -0.5, p.y);
    float3 q = float3(p.x / flare, p.y - 0.05, p.z / flare);
    q.y -= clamp(q.y, -0.30, 0.30);
    float body = length(q) - 0.42;
    float ang = atan(p.x, p.z);
    float hem = -0.36 + 0.13 * smoothstep(0.0, 0.2, length(p.xz)) * sin(ang * 8.0 + iTime * 2.4);
    float d = max(body, hem - p.y);
    float sw = 0.05 * sin(iTime * 1.7);
    d = smin(d, length(p - float3(-0.47, -0.02 + sw, 0.10)) - 0.105, 0.10);
    d = smin(d, length(p - float3(0.47, -0.02 - sw, 0.10)) - 0.105, 0.10);
    return d;
}
float3 normalAt(float3 p) {
    float2 e = float2(0.002, 0.0);
    return normalize(float3(
        map(p + e.xyy) - map(p - e.xyy),
        map(p + e.yxy) - map(p - e.yxy),
        map(p + e.yyx) - map(p - e.yyx)));
}
half4 main(float2 fc) {
    float2 uv = (fc / iRes) * 2.0 - 1.0;
    uv.y = -uv.y;
    float bob = 0.035 * sin(iTime * 2.2);
    float3 pivot = float3(0.0, 0.14, 0.0);
    float3 origin = float3(0.0, -0.10 + bob, 0.0);
    float3 ro = float3(0.0, 0.0, 3.0) - origin - pivot;
    float3 rd = normalize(float3(uv * 0.86, -3.0));
    ro = rotX(rotY(ro, -iRot.x), -iRot.y) + pivot;
    rd = rotX(rotY(rd, -iRot.x), -iRot.y);

    float t = 1.7;
    float minD = 1000.0;
    bool hit = false;
    float3 p = ro;
    for (int i = 0; i < 56; i++) {
        p = ro + rd * t;
        float d = map(p);
        minD = min(minD, d);
        if (d < 0.0015) { hit = true; break; }
        t += d * 0.85;
        if (t > 4.6) { break; }
    }

    float shadow = 0.36 * smoothstep(1.0, 0.25, length((uv - float2(0.0, -0.80)) / float2(0.44 - bob * 1.5, 0.075)));

    if (!hit) {
        float edge = smoothstep(0.012, 0.0, minD);
        float glow = 0.30 * exp(-max(minD, 0.0) * 9.0) * smoothstep(1.0, 0.62, length(uv - float2(0.0, 0.05)));
        float a = clamp(edge + glow, 0.0, 1.0);
        float3 c = mix(iRim, iBody * 0.8, edge);
        return half4(half3(c * a), half(a + shadow * (1.0 - a)));
    }

    float3 n = normalAt(p);
    float3 nv = rotY(rotX(n, iRot.y), iRot.x);
    float3 light = normalize(float3(-0.5, 0.8, 0.65));
    float3 view = float3(0.0, 0.0, 1.0);
    float wrap = 0.5 + 0.5 * dot(nv, light);
    float3 col = iBody * (0.50 + 0.50 * wrap);
    col = mix(col, iRim * 0.85, 0.42 * smoothstep(0.05, -0.50, p.y));
    float fres = pow(1.0 - clamp(dot(nv, view), 0.0, 1.0), 2.5);
    col += iRim * fres * 0.55;
    col += 0.22 * pow(clamp(dot(reflect(-light, nv), view), 0.0, 1.0), 28.0);

    float front = smoothstep(0.0, 0.12, p.z);
    float2 f = p.xy;
    float blink = 1.0 - smoothstep(0.0, 0.08, abs(mod(iTime, 3.9) - 0.12));
    float2 er = float2(0.056, 0.078 * (1.0 - 0.88 * blink) * (1.0 + 0.25 * iMood));
    float eye = smoothstep(1.0, 0.80, min(length((f - float2(-0.15, 0.33)) / er), length((f - float2(0.15, 0.33)) / er)));
    float3 ink = float3(0.08, 0.04, 0.18);
    float cheek = 0.55 * smoothstep(0.09, 0.02, min(length(f - float2(-0.27, 0.19)), length(f - float2(0.27, 0.19))));
    col = mix(col, float3(1.0, 0.36, 0.54), cheek * front);
    float2 ew = er * 1.75;
    float eyeWhite = smoothstep(1.0, 0.86, min(length((f - float2(-0.15, 0.33)) / ew), length((f - float2(0.15, 0.33)) / ew)));
    col = mix(col, float3(1.0), eyeWhite * front);
    col = mix(col, ink, eye * front);
    float spark = (1.0 - blink) * smoothstep(0.020, 0.012, min(length(f - float2(-0.13, 0.36)), length(f - float2(0.17, 0.36))));
    col = mix(col, float3(1.0), spark * front);
    float mouth = smoothstep(1.0, 0.75, length((f - float2(0.0, 0.17)) / float2(0.034, 0.026 + 0.045 * iMood)));
    col = mix(col, ink, mouth * front);

    return half4(half3(clamp(col, 0.0, 1.0)), 1.0);
}
"""
