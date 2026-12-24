package com.wayline.arrows.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.wayline.arrows.ads.MarqqoVideoConfig
import com.wayline.arrows.ui.theme.LocalWaylineColors

@Composable
fun YoutubeFamilyCard(
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val colors = LocalWaylineColors.current
    val isDark = colors.background.luminance() < 0.3f

    val cardBg = if (isDark) colors.surfaceElevated else Color(0xFFECEBE8)
    val iconBadgeBg = if (isDark) Color(0x33FF0000) else Color(0xFFEBDCDC)

    Column(modifier = modifier.fillMaxWidth()) {
        Spacer(modifier = Modifier.height(20.dp))

        HorizontalDivider(
            thickness = 1.dp,
            color = colors.divider
        )

        Spacer(modifier = Modifier.height(16.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(20.dp))
                .background(cardBg)
                .clickable {
                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(MarqqoVideoConfig.CHANNEL_URL))
                    context.startActivity(intent)
                }
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left: Soft pinkish rounded square + Red YouTube play icon
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconBadgeBg),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.size(26.dp, 18.dp)) {
                    drawRoundRect(
                        color = Color(0xFFFF0000),
                        cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                        size = size
                    )
                    val playPath = Path().apply {
                        moveTo(size.width * 0.41f, size.height * 0.28f)
                        lineTo(size.width * 0.41f, size.height * 0.72f)
                        lineTo(size.width * 0.67f, size.height * 0.50f)
                        close()
                    }
                    drawPath(path = playPath, color = Color.White)
                }
            }

            Spacer(modifier = Modifier.width(14.dp))

            // Center: Title + handle
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Join our YouTube family",
                    color = colors.textPrimary,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 20.sp
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "@marqqo1",
                    color = colors.textSecondary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Normal,
                    lineHeight = 18.sp
                )
            }

            // Right: External link icon
            Canvas(modifier = Modifier.size(18.dp)) {
                val stroke = Stroke(
                    width = 1.8.dp.toPx(),
                    cap = StrokeCap.Round,
                    join = StrokeJoin.Round
                )
                val w = size.width
                val h = size.height

                val boxPath = Path().apply {
                    moveTo(w * 0.52f, h * 0.18f)
                    lineTo(w * 0.20f, h * 0.18f)
                    lineTo(w * 0.20f, h * 0.82f)
                    lineTo(w * 0.82f, h * 0.82f)
                    lineTo(w * 0.82f, h * 0.48f)
                }
                drawPath(boxPath, color = colors.textSecondary, style = stroke)

                drawLine(
                    color = colors.textSecondary,
                    start = Offset(w * 0.48f, h * 0.52f),
                    end = Offset(w * 0.85f, h * 0.15f),
                    strokeWidth = 1.8.dp.toPx(),
                    cap = StrokeCap.Round
                )
                val arrowHead = Path().apply {
                    moveTo(w * 0.62f, h * 0.15f)
                    lineTo(w * 0.85f, h * 0.15f)
                    lineTo(w * 0.85f, h * 0.38f)
                }
                drawPath(arrowHead, color = colors.textSecondary, style = stroke)
            }
        }
    }
}
