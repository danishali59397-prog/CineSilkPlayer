package com.example.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.unit.dp
import com.example.ui.theme.AuroraCyan
import com.example.ui.theme.ChampagneGold
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.OnAuroraCyan
import com.example.ui.theme.SurfaceElevated
import com.example.ui.theme.SurfaceHigh
import kotlin.math.roundToInt

data class PictureGradingConfig(
    val contrast: Float = 1.0f,     // 0.6f..1.6f
    val saturation: Float = 1.0f,   // 0.0f..1.8f
    val warmth: Float = 0.0f,       // -0.3f..+0.4f
    val brightness: Float = 0.0f,   // -40f..+40f
    val crispness: Float = 0.0f     // 0.0f..1.0f (micro contrast / sharpness boost)
) {
    val isNeutral: Boolean
        get() = kotlin.math.abs(contrast - 1f) < 0.01f &&
            kotlin.math.abs(saturation - 1f) < 0.01f &&
            kotlin.math.abs(warmth) < 0.01f &&
            kotlin.math.abs(brightness) < 0.5f &&
            crispness < 0.01f

    fun encodeCsv(): String = "%.2f,%.2f,%.2f,%.1f,%.2f".format(contrast, saturation, warmth, brightness, crispness)

    companion object {
        fun decodeCsv(raw: String): PictureGradingConfig {
            val parts = raw.split(",").mapNotNull { it.toFloatOrNull() }
            if (parts.size < 5) return PictureGradingConfig()
            return PictureGradingConfig(
                contrast = parts[0].coerceIn(0.6f, 1.6f),
                saturation = parts[1].coerceIn(0f, 1.8f),
                warmth = parts[2].coerceIn(-0.3f, 0.4f),
                brightness = parts[3].coerceIn(-40f, 40f),
                crispness = parts[4].coerceIn(0f, 1f)
            )
        }
    }
}

object PictureGradingLab {
    fun buildColorFilter(config: PictureGradingConfig): ColorFilter? {
        if (config.isNeutral) return null
        val c = (config.contrast + config.crispness * 0.18f).coerceIn(0.5f, 1.9f)
        val b = config.brightness + (1f - c) * 128f
        val s = (config.saturation + config.crispness * 0.08f).coerceIn(0f, 2f)
        val w = config.warmth

        // Saturation matrix
        val sr = 0.2126f * (1f - s)
        val sg = 0.7152f * (1f - s)
        val sb = 0.0722f * (1f - s)

        val rGain = (1f + w * 0.45f).coerceIn(0.75f, 1.25f)
        val bGain = (1f - w * 0.45f).coerceIn(0.75f, 1.25f)

        val matrix = ColorMatrix(
            floatArrayOf(
                (sr + s) * c * rGain, sg * c * rGain, sb * c * rGain, 0f, b,
                sr * c, (sg + s) * c, sb * c, 0f, b,
                sr * c * bGain, sg * c * bGain, (sb + s) * c * bGain, 0f, b,
                0f, 0f, 0f, 1f, 0f
            )
        )
        return ColorFilter.colorMatrix(matrix)
    }
}

@Composable
fun PictureGradingLabPanel(
    config: PictureGradingConfig,
    onChange: (PictureGradingConfig) -> Unit,
    onSave: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = SurfaceHigh,
        border = BorderStroke(1.dp, GlassBorder),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Custom Cinema Look", style = MaterialTheme.typography.titleSmall, color = ChampagneGold)
                TextButton(onClick = onReset) { Text("Reset") }
            }

            GradingSlider("Contrast", "${(config.contrast * 100).roundToInt()}%", config.contrast, 0.6f..1.6f, AuroraCyan) {
                onChange(config.copy(contrast = it))
            }
            GradingSlider("Saturation", "${(config.saturation * 100).roundToInt()}%", config.saturation, 0f..1.8f, AuroraCyan) {
                onChange(config.copy(saturation = it))
            }
            GradingSlider("Warmth", "${(config.warmth * 100).roundToInt()}", config.warmth, -0.3f..0.4f, ChampagneGold) {
                onChange(config.copy(warmth = it))
            }
            GradingSlider("Brightness", "${config.brightness.roundToInt()}", config.brightness, -40f..40f, ChampagneGold) {
                onChange(config.copy(brightness = it))
            }
            GradingSlider("Crispness", "${(config.crispness * 100).roundToInt()}%", config.crispness, 0f..1f, AuroraCyan) {
                onChange(config.copy(crispness = it))
            }

            Button(
                onClick = onSave,
                colors = ButtonDefaults.buttonColors(containerColor = ChampagneGold, contentColor = OnAuroraCyan),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Save Look")
            }
        }
    }
}

@Composable
private fun GradingSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    accent: Color,
    onValueChange: (Float) -> Unit
) {
    Column {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(valueText, style = MaterialTheme.typography.labelMedium, color = accent)
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = accent, activeTrackColor = accent, inactiveTrackColor = SurfaceElevated)
        )
    }
}
