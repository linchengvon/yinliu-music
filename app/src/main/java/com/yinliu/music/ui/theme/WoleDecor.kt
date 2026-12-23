package com.yinliu.music.ui.theme

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * 心乐（XINLE）专属的轻量氛围装饰库。
 *
 * 所有颜色都实时取自 [MaterialTheme.colorScheme]，因此可直接跟随浅色 / 深色主题，
 * 不依赖图片、字体或额外的资源文件。组件只绘制内容，不添加任何点击 / 滚动处理，
 * 不会拦截触摸事件。
 */

private data class WoleStarSpec(
    val x: Float,
    val y: Float,
    val radius: Float,
    val alpha: Float,
    val sparkle: Boolean,
    val tone: Int,
)

private data class WoleNoteSpec(
    val x: Float,
    val y: Float,
    val scale: Float,
    val rotation: Float,
    val alpha: Float,
    val tone: Int,
)

private const val WoleAtmosphereDefaultSeed = 20250722

/**
 * 柔和夜空渐变 + 星点 + 音符飘带的程序化背景，适合作为页面根容器的底层。
 *
 * 用法一（背景叠在内容后面，本身不拦截触摸）：
 * ```
 * Box(Modifier.fillMaxSize()) {
 *     WoleAtmosphere(Modifier.matchParentSize())
 *     PlayerContent()
 * }
 * ```
 * 用法二（直接作为带内容槽的容器）：
 * ```
 * WoleAtmosphere(Modifier.fillMaxSize()) {
 *     PlayerContent()
 * }
 * ```
 *
 * @param modifier 用来决定氛围层的尺寸，通常传 `Modifier.fillMaxSize()` / `matchParentSize()`。
 * @param starCount 星点数量（0..140），默认 40；星点透明度较低，不会盖过正文。
 * @param noteCount 飘浮音符数量（0..14），默认 6，分布在左右留白区域。
 * @param intensity 整体装饰强度，默认 1f；建议范围 0f..1.5f，0f 等同只保留基础底色。
 * @param seed 随机种子，固定默认值让每次重组 / 重启的星图一致。
 * @param content 画在氛围层之上的可选内容；不传则只绘制背景。
 */
@Composable
fun WoleAtmosphere(
    modifier: Modifier = Modifier,
    starCount: Int = 40,
    noteCount: Int = 6,
    intensity: Float = 1f,
    seed: Int = WoleAtmosphereDefaultSeed,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val strength = intensity.coerceIn(0f, 1.5f)
    val stars = remember(starCount, seed) { buildWoleStars(starCount.coerceIn(0, 140), seed) }
    val notes = remember(noteCount, seed) { buildWoleNotes(noteCount.coerceIn(0, 14), seed) }
    val noteGlyph = remember { buildWoleNoteGlyph() }

    Box(modifier = modifier) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val w = size.width
            val h = size.height
            if (w <= 0f || h <= 0f) return@Canvas
            val unit = minOf(w, h)

            // 1) 底色：从主题背景色出发，与 primary / tertiary 做极低比例混合。
            val primaryMix = (0.16f * strength).coerceIn(0f, 0.35f)
            val tertiaryMix = (0.09f * strength).coerceIn(0f, 0.25f)
            drawRect(
                brush = Brush.linearGradient(
                    colors = listOf(
                        scheme.background,
                        lerp(scheme.background, scheme.primary, primaryMix),
                        lerp(scheme.background, scheme.tertiary, tertiaryMix),
                        scheme.background,
                    ),
                    start = Offset(0f, 0f),
                    end = Offset(w, h),
                ),
            )

            // 2) 三团柔和径向光晕，边沿渐隐到全透明。
            drawSoftGlow(
                center = Offset(w * 0.10f, h * 0.10f),
                radius = unit * 0.74f,
                color = scheme.primary,
                alpha = 0.22f * strength,
            )
            drawSoftGlow(
                center = Offset(w * 0.92f, h * 0.86f),
                radius = unit * 0.66f,
                color = scheme.secondary,
                alpha = 0.13f * strength,
            )
            drawSoftGlow(
                center = Offset(w * 0.86f, h * 0.12f),
                radius = unit * 0.46f,
                color = scheme.tertiary,
                alpha = 0.11f * strength,
            )

            // 3) 两条极淡的五线谱飘带，给画面一点旋律感。
            val ribbonAlpha = 0.075f * strength
            if (ribbonAlpha > 0f) {
                drawMelodyRibbon(
                    yBase = h * 0.19f,
                    amplitude = h * 0.035f,
                    color = scheme.onBackground,
                    alpha = ribbonAlpha,
                    strokeWidth = 1.dp.toPx(),
                )
                drawMelodyRibbon(
                    yBase = h * 0.84f,
                    amplitude = h * 0.030f,
                    color = scheme.onBackground,
                    alpha = ribbonAlpha * 0.85f,
                    strokeWidth = 1.dp.toPx(),
                )
            }

            // 4) 青金石般的低透明度音符，只放在左右留白，避开正文阅读区。
            notes.forEach { note ->
                val noteColor = when (note.tone) {
                    1 -> scheme.tertiary
                    else -> scheme.primary
                }
                val glyphAlpha = note.alpha * strength
                if (glyphAlpha > 0f) {
                    withTransform({
                        translate(left = w * note.x, top = h * note.y)
                        rotate(degrees = note.rotation, pivot = Offset.Zero)
                        scale(scaleX = unit * note.scale, scaleY = unit * note.scale, pivot = Offset.Zero)
                    }) {
                        drawPath(path = noteGlyph, color = noteColor, alpha = glyphAlpha)
                    }
                }
            }

            // 5) 星点：小圆点与四角星芒混合，颜色与透明度均压得比较轻。
            stars.forEach { star ->
                val starColor = when (star.tone) {
                    1 -> scheme.tertiary
                    2 -> scheme.primary
                    else -> scheme.onBackground
                }
                val starAlpha = star.alpha * strength
                if (starAlpha <= 0f) return@forEach
                val center = Offset(w * star.x, h * star.y)
                val radius = unit * star.radius
                if (star.sparkle) {
                    drawPath(
                        path = buildSparklePath(center, radius),
                        color = starColor,
                        alpha = starAlpha,
                    )
                } else {
                    drawCircle(
                        color = starColor,
                        radius = radius,
                        center = center,
                        alpha = starAlpha,
                    )
                }
            }
        }
        content()
    }
}

/**
 * 星辉徽章：圆形星芒底座 + 径向柔光 + 单色矢量图标，适合用在标题、播放页头图或空状态。
 *
 * 默认就是 `AutoAwesome` 图标；也可以传入 `Icons.Rounded.MusicNote`、`Icons.Rounded.Star` 等
 * 已经存在于 `material-icons-extended` 里的 [ImageVector]，无需新增依赖。
 *
 * @param modifier 外部尺寸 / 间距修饰符。
 * @param size 徽章边长，默认 46.dp。
 * @param icon 中心图标，默认 `Icons.Rounded.AutoAwesome`。
 * @param contentDescription 无障碍描述；纯装饰时保持 null。
 * @param tint 图标着色，默认取 `onPrimaryContainer`。
 * @param containerColor 徽章底色，默认取 `primaryContainer`。
 * @param accentColor 外发光与右上角星点颜色，默认取 `tertiary`。
 */
@Composable
fun WoleStarBadge(
    modifier: Modifier = Modifier,
    size: Dp = 46.dp,
    icon: ImageVector = Icons.Rounded.AutoAwesome,
    contentDescription: String? = null,
    tint: Color = MaterialTheme.colorScheme.onPrimaryContainer,
    containerColor: Color = MaterialTheme.colorScheme.primaryContainer,
    accentColor: Color = MaterialTheme.colorScheme.tertiary,
) {
    val scheme = MaterialTheme.colorScheme
    Box(modifier = modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val radius = this.size.minDimension * 0.5f
            val c = center

            drawSoftGlow(
                center = c,
                radius = radius,
                color = accentColor,
                alpha = 0.30f,
            )

            val outerRadius = radius * 0.81f
            val innerRadius = outerRadius * 0.82f
            val seal = Path()
            val vertices = 16
            for (i in 0 until vertices) {
                val angle = -PI / 2.0 + i * (2.0 * PI / vertices)
                val r = (if (i % 2 == 0) outerRadius else innerRadius).toDouble()
                val px = c.x + (cos(angle) * r).toFloat()
                val py = c.y + (sin(angle) * r).toFloat()
                if (i == 0) seal.moveTo(px, py) else seal.lineTo(px, py)
            }
            seal.close()

            drawPath(
                path = seal,
                brush = Brush.linearGradient(
                    colors = listOf(
                        containerColor,
                        lerp(containerColor, scheme.primary, 0.32f),
                        containerColor,
                    ),
                    start = Offset(c.x - outerRadius, c.y - outerRadius),
                    end = Offset(c.x + outerRadius, c.y + outerRadius),
                ),
            )
            drawPath(
                path = seal,
                color = scheme.onPrimaryContainer.copy(alpha = 0.14f),
                style = Stroke(width = 1.dp.toPx()),
            )

            // 一点大小星芒，让徽章在深色和浅色底上都有一点“魔法感”。
            drawCircle(
                color = accentColor,
                radius = radius * 0.082f,
                center = Offset(c.x + radius * 0.62f, c.y - radius * 0.62f),
            )
            drawCircle(
                color = scheme.secondary,
                radius = radius * 0.042f,
                center = Offset(c.x - radius * 0.66f, c.y + radius * 0.60f),
            )
        }

        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(size * 0.42f),
        )
    }
}

private fun buildWoleStars(count: Int, seed: Int): List<WoleStarSpec> {
    val random = Random(seed)
    return List(count) {
        val sparkle = random.nextFloat() < 0.24f
        val x = 0.035f + random.nextFloat() * 0.93f
        val rawY = random.nextFloat()
        // 上半屏稍密一些，下半屏保留更多留白给正文和底部操作区。
        val y = 0.035f + (if (random.nextFloat() < 0.64f) rawY * 0.62f else rawY) * 0.93f
        val radius = if (sparkle) {
            0.0058f + random.nextFloat() * 0.0062f
        } else {
            0.0017f + random.nextFloat() * 0.0019f
        }
        val alpha = if (sparkle) {
            0.22f + random.nextFloat() * 0.20f
        } else {
            0.14f + random.nextFloat() * 0.22f
        }
        WoleStarSpec(
            x = x,
            y = y,
            radius = radius,
            alpha = alpha,
            sparkle = sparkle,
            tone = random.nextInt(3),
        )
    }
}

private fun buildWoleNotes(count: Int, seed: Int): List<WoleNoteSpec> {
    val random = Random(seed * 31 + 17)
    return List(count) { index ->
        val onLeft = index % 2 == 0
        val x = if (onLeft) {
            0.055f + random.nextFloat() * 0.155f
        } else {
            0.79f + random.nextFloat() * 0.155f
        }
        val slot = if (count <= 1) 0.5f else index.toFloat() / (count - 1).toFloat()
        val y = (0.17f + slot * 0.64f + (random.nextFloat() - 0.5f) * 0.08f)
            .coerceIn(0.12f, 0.88f)
        WoleNoteSpec(
            x = x,
            y = y,
            scale = 0.00225f + random.nextFloat() * 0.00145f,
            rotation = -18f + random.nextFloat() * 36f,
            alpha = 0.08f + random.nextFloat() * 0.055f,
            tone = if (index % 3 == 0) 1 else 0,
        )
    }
}

private fun buildWoleNoteGlyph(): Path = Path().apply {
    // 符头
    moveTo(-7.2f, 4.5f)
    cubicTo(-7.2f, 6.3f, -5.3f, 7.6f, -3.0f, 7.6f)
    cubicTo(-0.7f, 7.6f, 1.2f, 6.3f, 1.2f, 4.5f)
    cubicTo(1.2f, 2.7f, -0.7f, 1.4f, -3.0f, 1.4f)
    cubicTo(-5.3f, 1.4f, -7.2f, 2.7f, -7.2f, 4.5f)
    close()
    // 符干
    moveTo(0f, -8.6f)
    lineTo(1.5f, -8.6f)
    lineTo(1.5f, 5.6f)
    lineTo(0f, 5.6f)
    close()
    // 符尾
    moveTo(1.5f, -8.6f)
    cubicTo(6.0f, -7.2f, 8.5f, -4.4f, 7.6f, 0.5f)
    cubicTo(6.8f, -2.8f, 4.2f, -4.6f, 1.5f, -5.2f)
    close()
}

private fun buildSparklePath(center: Offset, radius: Float): Path {
    val inner = radius * 0.22f
    return Path().apply {
        moveTo(center.x, center.y - radius)
        lineTo(center.x + inner, center.y - inner)
        lineTo(center.x + radius, center.y)
        lineTo(center.x + inner, center.y + inner)
        lineTo(center.x, center.y + radius)
        lineTo(center.x - inner, center.y + inner)
        lineTo(center.x - radius, center.y)
        lineTo(center.x - inner, center.y - inner)
        close()
    }
}

private fun DrawScope.drawSoftGlow(
    center: Offset,
    radius: Float,
    color: Color,
    alpha: Float,
) {
    if (radius <= 0f || alpha <= 0f) return
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                color.copy(alpha = alpha.coerceAtMost(1f)),
                color.copy(alpha = alpha * 0.42f),
                Color.Transparent,
            ),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )
}

private fun DrawScope.drawMelodyRibbon(
    yBase: Float,
    amplitude: Float,
    color: Color,
    alpha: Float,
    strokeWidth: Float,
) {
    val w = size.width
    val h = size.height
    for (line in -1..1) {
        val y = yBase + line * strokeWidth * 3.1f
        val path = Path().apply {
            moveTo(-w * 0.05f, y + amplitude * 0.10f)
            cubicTo(
                w * 0.20f, y - amplitude,
                w * 0.37f, y + amplitude,
                w * 0.54f, y,
            )
            cubicTo(
                w * 0.70f, y - amplitude,
                w * 0.87f, y + amplitude * 0.75f,
                w * 1.05f, y - amplitude * 0.10f,
            )
        }
        drawPath(
            path = path,
            color = color,
            alpha = alpha * (if (line == 0) 1f else 0.78f),
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
        )
    }
}
