package com.qdash.ui.designsystem.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.qdash.ui.theme.LocalIsDarkTheme
import com.qdash.ui.theme.bestOnColor
import com.qdash.ui.theme.contrastRatio
import com.qdash.ui.theme.formatHexRgb
import com.qdash.ui.theme.hsvToColor
import com.qdash.ui.theme.parseHexRgb
import com.qdash.ui.theme.rgbToHsv
import java.util.Locale

/**
 * Reusable interactive HSV + HEX color picker dialog with live contrast feedback.
 * Always keeps the spectrum and HEX input LTR-safe inside RTL layouts.
 */
private val HueSpectrum = listOf(
    Color(0xFFFF0000),
    Color(0xFFFFFF00),
    Color(0xFF00FF00),
    Color(0xFF00FFFF),
    Color(0xFF0000FF),
    Color(0xFFFF00FF),
    Color(0xFFFF0000)
)
private val HueSpectrumBrush = Brush.horizontalGradient(HueSpectrum)
private val ValueOverlayBrush = Brush.verticalGradient(listOf(Color.Transparent, Color.Black))
private val PickerSwatchShape = RoundedCornerShape(14.dp)
private val PickerHexShape = RoundedCornerShape(12.dp)
private val PickerBadgeShape = RoundedCornerShape(10.dp)
private val PickerOuterThumbColor = Color.Black.copy(alpha = 0.45f)

@Composable
fun HsvColorPickerDialog(
    initialColor: Color,
    title: String = "اختر لوناً مخصصاً",
    subtitle: String? = "اسحب على اللوحة أو أدخل كود HEX مباشرة",
    showContrastHint: Boolean = true,
    onDismiss: () -> Unit,
    onConfirm: (Color) -> Unit
) {
    val initialHsv = remember(initialColor) {
        rgbToHsv(initialColor.red, initialColor.green, initialColor.blue)
    }
    var hue by remember(initialColor) { mutableFloatStateOf(initialHsv[0]) }
    var saturation by remember(initialColor) { mutableFloatStateOf(initialHsv[1]) }
    var value by remember(initialColor) { mutableFloatStateOf(initialHsv[2]) }
    var hexInput by remember(initialColor) { mutableStateOf(formatHexRgb(initialColor)) }
    var hexError by remember { mutableStateOf(false) }

    val selectedColor = hsvToColor(hue, saturation, value)
    val onSelected = bestOnColor(selectedColor)
    val isDark = LocalIsDarkTheme.current
    val currentSurface = MaterialTheme.colorScheme.surface
    val surfaceContrast = contrastRatio(selectedColor, currentSurface)
    val isNeutral = saturation < 0.08f
    val isLowContrast = !isNeutral && surfaceContrast < 3.0f

    val density = LocalDensity.current
    val outerThumbStroke = remember(density) { with(density) { Stroke(width = 3.dp.toPx()) } }
    val innerThumbStroke = remember(density) { with(density) { Stroke(width = 2.5.dp.toPx()) } }
    val bodyMedium = MaterialTheme.typography.bodyMedium
    val hexTextStyle = remember(bodyMedium) {
        bodyMedium.copy(
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            textDirection = TextDirection.Ltr
        )
    }

    fun syncHexFromHsv(h: Float, s: Float, v: Float) {
        hexInput = formatHexRgb(hsvToColor(h, s, v))
        hexError = false
    }

    AppCustomDialog(
        onDismissRequest = onDismiss,
        title = title,
        subtitle = subtitle,
        icon = {
            Icon(
                imageVector = Icons.Default.Palette,
                contentDescription = null,
                tint = selectedColor.takeIf { contrastRatio(it, currentSurface) >= 2.2f }
                    ?: MaterialTheme.colorScheme.primary
            )
        },
        confirmButtonText = "تطبيق اللون",
        confirmEnabled = !hexError,
        onConfirm = { onConfirm(selectedColor) },
        dismissButtonText = "إلغاء"
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Live swatch + HEX input side-by-side
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 78.dp, height = 54.dp)
                        .clip(PickerSwatchShape)
                        .background(selectedColor)
                        .border(1.2.dp, MaterialTheme.colorScheme.outline, PickerSwatchShape),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "أب 12",
                        color = onSelected,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }

                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    OutlinedTextField(
                        value = hexInput,
                        onValueChange = { raw ->
                            val filtered = raw.uppercase(Locale.US)
                                .filter { it == '#' || it in '0'..'9' || it in 'A'..'F' }
                            val normalized = if (filtered.startsWith("#")) {
                                "#" + filtered.drop(1).replace("#", "").take(6)
                            } else {
                                filtered.replace("#", "").take(6)
                            }
                            hexInput = normalized
                            val parsed = parseHexRgb(normalized)
                            if (parsed != null) {
                                val c = Color(parsed)
                                val hsv = rgbToHsv(c.red, c.green, c.blue)
                                hue = hsv[0]
                                saturation = hsv[1]
                                value = hsv[2]
                                hexError = false
                            } else {
                                hexError = true
                            }
                        },
                        label = { Text("HEX") },
                        singleLine = true,
                        isError = hexError,
                        textStyle = hexTextStyle,
                        shape = PickerHexShape,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // 2. Interactive 2D Saturation/Value panel (LTR-anchored)
            CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                val pureHueColor = hsvToColor(hue, 1f, 1f)
                val satBrush = remember(pureHueColor) {
                    Brush.horizontalGradient(listOf(Color.White, pureHueColor))
                }
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(176.dp)
                        .clip(PickerSwatchShape)
                        .border(1.dp, MaterialTheme.colorScheme.outline, PickerSwatchShape)
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                val s = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                val v = 1f - (offset.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                saturation = s
                                value = v
                                syncHexFromHsv(hue, s, v)
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                val s = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                val v = 1f - (change.position.y / size.height.coerceAtLeast(1)).coerceIn(0f, 1f)
                                saturation = s
                                value = v
                                syncHexFromHsv(hue, s, v)
                            }
                        }
                ) {
                    drawRect(brush = satBrush)
                    drawRect(brush = ValueOverlayBrush)
                    val cx = saturation * size.width
                    val cy = (1f - value) * size.height
                    drawCircle(
                        color = PickerOuterThumbColor,
                        radius = 10.dp.toPx(),
                        center = Offset(cx, cy),
                        style = outerThumbStroke
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 8.5.dp.toPx(),
                        center = Offset(cx, cy),
                        style = innerThumbStroke
                    )
                }

                // 3. Hue gradient bar
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(26.dp)
                        .clip(CircleShape)
                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                        .pointerInput(Unit) {
                            detectTapGestures { offset ->
                                val h = ((offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)) * 360f
                                hue = h
                                syncHexFromHsv(h, saturation, value)
                            }
                        }
                        .pointerInput(Unit) {
                            detectDragGestures { change, _ ->
                                change.consume()
                                val h = ((change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)) * 360f
                                hue = h
                                syncHexFromHsv(h, saturation, value)
                            }
                        }
                ) {
                    drawRect(brush = HueSpectrumBrush)
                    val hx = ((hue / 360f).coerceIn(0f, 1f)) * size.width
                    val hy = size.height / 2f
                    drawCircle(
                        color = pureHueColor,
                        radius = 11.dp.toPx(),
                        center = Offset(hx, hy)
                    )
                    drawCircle(
                        color = Color.White,
                        radius = 11.dp.toPx(),
                        center = Offset(hx, hy),
                        style = innerThumbStroke
                    )
                }
            }

            // 4. Optional WCAG contrast indicator
            if (showContrastHint) {
                val ratioText = String.format(Locale.US, "%.1f:1", surfaceContrast)
                val (badgeTint, badgeIcon, badgeMessage) = when {
                    isNeutral -> Triple(
                        MaterialTheme.colorScheme.primary,
                        Icons.Default.CheckCircle,
                        "لون محايد — يتكيّف تلقائياً بين الفاتح والداكن"
                    )
                    isLowContrast -> Triple(
                        Color(0xFFD97706),
                        Icons.Default.Warning,
                        if (isDark) "تباين منخفض ($ratioText) — سيتم تفتيحه تلقائياً للوضوح"
                        else "تباين منخفض ($ratioText) — سيتم تغميقه تلقائياً للوضوح"
                    )
                    surfaceContrast >= 4.5f -> Triple(
                        Color(0xFF059669),
                        Icons.Default.CheckCircle,
                        "تباين ممتاز على الخلفية الحالية ($ratioText)"
                    )
                    else -> Triple(
                        MaterialTheme.colorScheme.secondary,
                        Icons.Default.CheckCircle,
                        "تباين مقبول للواجهة ($ratioText)"
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(PickerBadgeShape)
                        .background(badgeTint.copy(alpha = 0.10f))
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = badgeIcon,
                        contentDescription = null,
                        tint = badgeTint,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = badgeMessage,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
    }
}
