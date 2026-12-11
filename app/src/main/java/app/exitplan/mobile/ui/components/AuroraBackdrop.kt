package app.exitplan.mobile.ui.components

import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.unit.dp
import app.exitplan.mobile.ui.theme.ExitPlanColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private const val AURORA_AGSL = """
uniform float2 uResolution;
uniform float uTime;
uniform float uIntensity;
uniform float uHorizonBias;

vec3 spectrum(float x) {
    float t = clamp(x, 0.0, 1.0);
    vec3 cDeepViolet = vec3(0.278, 0.212, 0.788); // #4736C9
    vec3 cPrimary    = vec3(0.424, 0.482, 1.000); // #6C7BFF (exyt Primary)
    vec3 cPeriwinkle = vec3(0.600, 0.650, 1.000); // #99A6FF (luminous highlight)
    vec3 cIndigo     = vec3(0.355, 0.380, 0.935); // #5B61EF
    vec3 cCoral      = vec3(0.910, 0.355, 0.425); // #E85B6C (exit-signal coral)
    vec3 cTwilight   = vec3(0.240, 0.215, 0.680); // #3D37AD

    // Wide overlapping ramps so neighbouring hues melt into each other
    vec3 col = mix(cDeepViolet, cPrimary,    smoothstep(-0.10, 0.34, t));
    col = mix(col, cPeriwinkle, smoothstep(0.14, 0.52, t) * 0.75);
    col = mix(col, cIndigo,     smoothstep(0.36, 0.72, t));
    col = mix(col, cCoral,      smoothstep(0.52, 0.96, t) * 0.55);
    col = mix(col, cTwilight,   smoothstep(0.78, 1.15, t) * 0.70);
    return col;
}

half4 main(float2 fragCoord) {
    vec2 uv = fragCoord / max(uResolution, vec2(1.0));
    vec3 bg = vec3(0.0824, 0.0863, 0.1059);

    // Subtle slanted vertical aurora geometry (no hard edges)
    float sx = uv.x - uv.y * 0.075;

    // Very low-frequency drift only (no flute stripes) for a creamy gradient
    float drift = 0.045 * sin(uTime + uv.y * 1.2) + 0.020 * sin(sx * 3.0 + uTime);
    float colorU = sx * 0.85 + 0.07 + drift;

    // Blend two offset samples of the spectrum to further soften hue boundaries
    vec3 aurora = mix(spectrum(colorU - 0.06), spectrum(colorU + 0.06), 0.5);

    // Keep aurora in the upper region with an undulating organic dark wave rising from below
    float w1 = 0.055 * sin(sx * 5.0 + uTime);
    float w2 = 0.040 * cos(sx * 8.2 - uTime + 1.2);
    float w3 = 0.030 * sin(sx * 3.0 - uTime + 2.5);

    // Signature dark organic crest rising up into center-right of the aurora
    float dxCrest = (uv.x - (0.60 + 0.06 * sin(uTime))) / 0.21;
    float darkCrest = 0.145 * exp(-(dxCrest * dxCrest));

    // Secondary soft dip on the left & right edges
    float dxLeft = (uv.x - (0.16 + 0.04 * cos(uTime))) / 0.22;
    float leftDrop = 0.065 * exp(-(dxLeft * dxLeft));
    float dxRight = (uv.x - (0.86 - 0.04 * cos(uTime))) / 0.20;
    float rightDrop = 0.055 * exp(-(dxRight * dxRight));

    float horizon = (0.34 + uHorizonBias) + w1 + w2 + w3 - darkCrest + leftDrop + rightDrop;

    // Wide, velvety Gaussian-like falloff cleanly reaching 0
    float mask = 1.0 - smoothstep(horizon - 0.26, horizon + 0.26, uv.y);
    mask = mask * mask * (3.0 - 2.0 * mask);
    float maxY = clamp(0.62 + uHorizonBias, 0.36, 0.68);
    mask *= (1.0 - smoothstep(maxY - 0.16, maxY, uv.y));

    vec3 color = mix(bg, aurora, clamp(mask * uIntensity, 0.0, 1.0));

    // Fine per-pixel dither to eliminate gradient banding
    float dither = (fract(sin(dot(fragCoord, vec2(12.9898, 78.233))) * 43758.5453) - 0.5) / 255.0;
    return half4(clamp(color + dither, 0.0, 1.0), 1.0);
}
"""

@Composable
fun AnimatedAuraBackdrop(
    modifier: Modifier = Modifier,
    intensity: Float = 1f,
    horizonBias: Float = 0f,
) {
    val blurredModifier = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        modifier.blur(radius = 36.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
    } else {
        modifier
    }

    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        AgslAuroraBackdrop(
            modifier = blurredModifier,
            intensity = intensity,
            horizonBias = horizonBias,
        )
    } else {
        FallbackAuroraBackdrop(
            modifier = blurredModifier,
            intensity = intensity,
            horizonBias = horizonBias,
        )
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
@Composable
private fun AgslAuroraBackdrop(
    modifier: Modifier = Modifier,
    intensity: Float,
    horizonBias: Float,
) {
    val transition = rememberInfiniteTransition(label = "aurora_shader_motion")
    val time by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "aurora_time",
    )

    val shader = remember { RuntimeShader(AURORA_AGSL) }
    val paint = remember(shader) {
        Paint().apply {
            isAntiAlias = true
            this.shader = shader
        }
    }

    Canvas(modifier = modifier) {
        shader.setFloatUniform("uResolution", size.width, size.height)
        shader.setFloatUniform("uTime", time)
        shader.setFloatUniform("uIntensity", intensity)
        shader.setFloatUniform("uHorizonBias", horizonBias)
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height, paint)
        }
    }
}

@Composable
private fun FallbackAuroraBackdrop(
    modifier: Modifier = Modifier,
    intensity: Float,
    horizonBias: Float,
) {
    val transition = rememberInfiniteTransition(label = "aurora_fallback_motion")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2.0 * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 16_000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "aurora_fallback_phase",
    )

    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val p = phase.toDouble()
        val shift = (w * 0.05f) * sin(p).toFloat()
        val alpha = intensity.coerceIn(0f, 1f)
        val bandHeight = (0.50f + horizonBias).coerceIn(0.28f, 0.55f)

        rotate(degrees = -4f, pivot = Offset(w * 0.5f, 0f)) {
            drawRect(
                brush = Brush.horizontalGradient(
                    colorStops = arrayOf(
                        0.00f to Color(0xFF4736C9).copy(alpha = alpha),
                        0.30f to Color(0xFF6C7BFF).copy(alpha = alpha),
                        0.55f to Color(0xFF7F86F2).copy(alpha = alpha),
                        0.80f to Color(0xFFA66A9A).copy(alpha = alpha),
                        1.00f to Color(0xFF3D37AD).copy(alpha = alpha),
                    ),
                    startX = -w * 0.12f + shift,
                    endX = w * 1.12f + shift,
                ),
                topLeft = Offset(-w * 0.15f, -h * 0.08f),
                size = Size(w * 1.3f, h * bandHeight),
            )
        }

        val crestY = (0.34f + horizonBias).coerceIn(0.18f, 0.40f)
        val crest = Offset(w * (0.60f + 0.06f * sin(p).toFloat()), h * (crestY + 0.02f * cos(p).toFloat()))
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(ExitPlanColors.Background, ExitPlanColors.Background.copy(alpha = 0.85f), Color.Transparent),
                center = crest,
                radius = w * 0.52f,
            ),
            radius = w * 0.52f,
            center = crest,
        )

        val endY = (0.54f + horizonBias).coerceIn(0.34f, 0.60f)
        drawRect(
            brush = Brush.verticalGradient(
                colorStops = arrayOf(
                    0.00f to Color.Transparent,
                    (endY * 0.42f) to ExitPlanColors.Background.copy(alpha = 0.18f),
                    (endY * 0.80f) to ExitPlanColors.Background.copy(alpha = 0.90f),
                    endY to ExitPlanColors.Background,
                    1.00f to ExitPlanColors.Background,
                ),
            ),
        )
    }
}
