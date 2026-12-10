package com.kaylakautai.inkle.ui.recap

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.random.Random

/*
 * The pieces a till receipt is made of: the torn paper, the monospaced lines, the dashed rules
 * and the barcode. The paper and ink are fixed colours, so the slip looks like paper in both
 * light and dark theme.
 */

private val PaperColor = Color(0xFFFFFDF7)
private val ReceiptInk = Color(0xFF1C1917)
private val ReceiptFaded = Color(0xFF6F675C)

private val TearDepth = 8.dp

/** A page-width strip of paper with torn (zig-zag) edges at the top and the bottom. */
@Composable
internal fun ReceiptPaper(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(ZigZagShape(TearDepth))
            .background(PaperColor)
            .padding(horizontal = 20.dp, vertical = TearDepth + 20.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        content = content
    )
}

private class ZigZagShape(private val depth: Dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val tooth = with(density) { depth.toPx() }
        val teeth = (size.width / (tooth * 2)).toInt().coerceAtLeast(1)
        val step = size.width / (teeth * 2)
        val path = Path().apply {
            moveTo(0f, tooth)
            for (i in 0 until teeth) {
                lineTo(step * (2 * i + 1), 0f)
                lineTo(step * (2 * i + 2), tooth)
            }
            lineTo(size.width, (size.height - tooth).coerceAtLeast(tooth))
            for (i in teeth - 1 downTo 0) {
                lineTo(step * (2 * i + 1), size.height.coerceAtLeast(tooth))
                lineTo(step * (2 * i), (size.height - tooth).coerceAtLeast(tooth))
            }
            close()
        }
        return Outline.Generic(path)
    }
}

private val ReceiptText = TextStyle(
    fontFamily = FontFamily.Monospace,
    fontSize = 13.sp,
    lineHeight = 18.sp,
    color = ReceiptInk
)

/** One printed line of the receipt. */
internal sealed interface ReceiptRow {
    /** Centred text; [big] for the shop name. */
    data class Heading(val text: String, val big: Boolean = false, val faded: Boolean = false) : ReceiptRow

    /** A label and a value, joined by a dotted leader when [leader]. */
    data class Line(
        val label: String,
        val value: String,
        val leader: Boolean = true,
        val bold: Boolean = false
    ) : ReceiptRow

    /** A finished book: quantity, title, who wrote it, its stars and its pages. */
    data class Item(
        val title: String,
        val byline: String?,
        val stars: String?,
        val pages: String
    ) : ReceiptRow

    data object Dash : ReceiptRow
    data object Gap : ReceiptRow

    /** A barcode that's the same every time for the same [seed]. */
    data class Barcode(val seed: Int) : ReceiptRow
}

@Composable
internal fun ReceiptRowView(row: ReceiptRow) {
    when (row) {
        is ReceiptRow.Heading -> Text(
            text = row.text,
            style = ReceiptText.copy(
                fontSize = if (row.big) 18.sp else 13.sp,
                fontWeight = if (row.big) FontWeight.Bold else FontWeight.Normal,
                color = if (row.faded) ReceiptFaded else ReceiptInk,
                textAlign = TextAlign.Center
            ),
            modifier = Modifier.fillMaxWidth()
        )
        is ReceiptRow.Line -> Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Bottom
        ) {
            val weight = if (row.bold) FontWeight.Bold else FontWeight.Normal
            Text(text = row.label, style = ReceiptText.copy(fontWeight = weight))
            if (row.leader) {
                DottedLeader(modifier = Modifier.weight(1f))
            } else {
                androidx.compose.foundation.layout.Spacer(modifier = Modifier.weight(1f))
            }
            Text(text = row.value, style = ReceiptText.copy(fontWeight = weight))
        }
        is ReceiptRow.Item -> Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(text = "1", style = ReceiptText, modifier = Modifier.padding(start = 4.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = row.title.uppercase(),
                    style = ReceiptText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                row.byline?.let {
                    Text(
                        text = it,
                        style = ReceiptText.copy(fontSize = 11.sp, lineHeight = 15.sp, color = ReceiptFaded),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                row.stars?.let {
                    Text(text = it, style = ReceiptText.copy(fontSize = 11.sp, lineHeight = 15.sp))
                }
            }
            Text(text = row.pages, style = ReceiptText)
        }
        ReceiptRow.Dash -> DashedRule()
        ReceiptRow.Gap -> androidx.compose.foundation.layout.Spacer(modifier = Modifier.height(10.dp))
        is ReceiptRow.Barcode -> Barcode(seed = row.seed)
    }
}

@Composable
private fun DashedRule() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .padding(vertical = 0.dp)
            .drawBehind {
                drawLine(
                    color = ReceiptFaded,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                )
            }
    ) {}
}

@Composable
private fun DottedLeader(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .padding(start = 6.dp, end = 6.dp, bottom = 5.dp)
            .height(1.dp)
            .drawBehind {
                drawLine(
                    color = ReceiptFaded,
                    start = Offset(0f, 0f),
                    end = Offset(size.width, 0f),
                    strokeWidth = 1.5.dp.toPx(),
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(0.1f, 9f))
                )
            }
    ) {}
}

@Composable
private fun Barcode(seed: Int) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .height(40.dp)
            .drawBehind {
                val random = Random(seed)
                var x = 0f
                while (x < size.width) {
                    val bar = (1 + random.nextInt(3)) * 1.5.dp.toPx()
                    val gap = (1 + random.nextInt(3)) * 1.5.dp.toPx()
                    drawRect(
                        color = ReceiptInk,
                        topLeft = Offset(x, 0f),
                        size = Size(minOf(bar, size.width - x), size.height)
                    )
                    x += bar + gap
                }
            }
    ) {}
}
