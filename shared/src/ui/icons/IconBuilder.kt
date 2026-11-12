package org.tetraploid.lumimultiplatform.ui.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

/**
 * 线形图标的统一构建入口。
 *
 * 两套图标（编辑器与 Metro）原先各写了一遍 `ImageVector.Builder` 的拼装，
 * 差别只在描边粗细与路径条数；这里把视口、描边和填充样式收拢成一处。
 */
internal object IconBuilder {
    private const val Viewport = 24f

    /** 单条描边路径的图标。 */
    fun line(
        name: String,
        strokeWidth: Float,
        block: PathBuilder.() -> Unit,
    ): ImageVector = paths(name) { stroke(strokeWidth, block) }

    /** 由多条描边／填充路径拼成的图标。 */
    fun paths(
        name: String,
        block: ImageVector.Builder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = Viewport,
        viewportHeight = Viewport,
    ).apply(block).build()
}

/** 追加一条描边路径。 */
internal fun ImageVector.Builder.stroke(
    width: Float = 1.7f,
    block: PathBuilder.() -> Unit,
) = path(
    fill = null,
    stroke = SolidColor(Color.White),
    strokeLineWidth = width,
    strokeLineCap = StrokeCap.Round,
    strokeLineJoin = StrokeJoin.Round,
    pathBuilder = block,
)

/** 追加一条填充路径。 */
internal fun ImageVector.Builder.fill(block: PathBuilder.() -> Unit) =
    path(fill = SolidColor(Color.White), pathBuilder = block)
