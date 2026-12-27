package app.sabr.ui.window

import android.content.Context
import android.graphics.RenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import app.sabr.core.window.Water

/**
 * Words and buttons lie under the same water as the window behind them, so the rings of a drop bend
 * them too. This needs Android 13. On an older phone the rings run through the window alone.
 */
@Composable
internal fun Modifier.underWater(stage: WindowStage, isOn: Boolean): Modifier {
    if (!isOn || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return this
    val context = LocalContext.current
    val shader = remember(context) { waterShader(context) } ?: return this
    val density = LocalDensity.current.density
    var rings by remember { mutableStateOf<FloatArray?>(null) }
    LaunchedEffect(stage.drops) {
        while (Water.alive(stage.drops, System.nanoTime()).isNotEmpty()) {
            withFrameNanos { rings = Water.numbers(stage.drops, System.nanoTime()) }
        }
        rings = null
    }
    return graphicsLayer {
        renderEffect = rings?.let { bend(shader, it, density) }
    }
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun bend(shader: RuntimeShader, rings: FloatArray, density: Float) = shader.run {
    setFloatUniform("drops", rings)
    setFloatUniform("density", density)
    RenderEffect.createRuntimeShaderEffect(this, "content").asComposeRenderEffect()
}

/** The rings are the window's own, and only the words around them differ. Null if the phone refuses them. */
@RequiresApi(Build.VERSION_CODES.TIRAMISU)
internal fun waterShader(context: Context): RuntimeShader? = runCatching {
    val water = context.assets.open("window/water.glsl").use { it.readBytes().decodeToString() }
    RuntimeShader("uniform shader content;\nuniform float density;\n$water\n$BEND")
}.onFailure { Log.w("SabrWindow", "The words stay dry", it) }.getOrNull()

private const val BEND = """
half4 main(float2 at) {
    vec3 wave = water(at / density);
    return content.eval(at + wave.xy * density);
}
"""
