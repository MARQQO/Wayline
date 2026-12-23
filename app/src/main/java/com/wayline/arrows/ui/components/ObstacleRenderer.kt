package com.wayline.arrows.ui.components

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import com.wayline.arrows.model.Direction
import com.wayline.arrows.model.ObstacleCatalog
import com.wayline.arrows.model.ObstacleEntity
import com.wayline.arrows.ui.theme.WaylineColors
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin

object ObstacleRenderer {

    fun DrawScope.drawObstacleTile(
        ob: ObstacleEntity,
        ox: Float,
        oy: Float,
        cell: Float,
        colors: WaylineColors,
        nowMs: Long,
        moveCount: Int = 0,
        phaseFlipped: Boolean = false,
        keysCollected: Int = 0
    ) {
        val cx = ox + (ob.x + 0.5f) * cell
        val cy = oy + (ob.y + 0.5f) * cell
        val pad = cell * 0.08f
        val rect = cell - pad * 2f
        val tl = Offset(ox + ob.x * cell + pad, oy + ob.y * cell + pad)
        val cr = CornerRadius(cell * 0.19f, cell * 0.19f)
        val strokeThin = max(1.2f, cell * 0.045f)
        val strokeMid = max(1.8f, cell * 0.08f)
        val pulse = 0.88f + 0.12f * sin((nowMs % 1800L) / 1800f * 2f * PI.toFloat())
        val spin = (nowMs % 3600L) / 3600f * 360f
        val info = ObstacleCatalog.get(ob.type)
        val accent = Color(info.accentHex)

        when (ob.type) {
            // === A. Mirrors & Optics ===
            "/", "\\" -> {
                drawGlassTile(tl, rect, cr, colors.glassFill, colors.glassStroke, strokeThin)
                val half = rect * 0.34f
                val isSlash = ob.type == "/"
                val p1 = if (isSlash) Offset(cx - half, cy + half) else Offset(cx - half, cy - half)
                val p2 = if (isSlash) Offset(cx + half, cy - half) else Offset(cx + half, cy + half)
                drawLine(colors.glassStroke, p1, p2, strokeWidth = max(2.2f, cell * 0.11f), cap = StrokeCap.Round)
                drawLine(Color.White.copy(alpha = 0.88f), p1, p2, strokeWidth = max(1f, cell * 0.038f), cap = StrokeCap.Round)
            }
            "MD" -> {
                val isSlash = (ob.state and 1) == 0
                drawGlassTile(tl, rect, cr, accent.copy(alpha = 0.22f), accent, strokeThin)
                val half = rect * 0.32f
                val p1 = if (isSlash) Offset(cx - half, cy + half) else Offset(cx - half, cy - half)
                val p2 = if (isSlash) Offset(cx + half, cy - half) else Offset(cx + half, cy + half)
                drawLine(accent, p1, p2, strokeWidth = max(2.2f, cell * 0.10f), cap = StrokeCap.Round)
                // Ghost alternate line showing it flips
                val g1 = if (isSlash) Offset(cx - half * 0.65f, cy - half * 0.65f) else Offset(cx - half * 0.65f, cy + half * 0.65f)
                val g2 = if (isSlash) Offset(cx + half * 0.65f, cy + half * 0.65f) else Offset(cx + half * 0.65f, cy - half * 0.65f)
                drawLine(accent.copy(alpha = 0.35f), g1, g2, strokeWidth = strokeThin, cap = StrokeCap.Round)
            }
            "CM" -> {
                val isSlash = ((ob.state + moveCount) and 1) == 0
                drawGlassTile(tl, rect, cr, accent.copy(alpha = 0.20f), accent, strokeThin)
                drawCircle(accent.copy(alpha = 0.35f), radius = rect * 0.38f, center = Offset(cx, cy), style = Stroke(strokeThin, pathEffect = PathEffect.dashPathEffect(floatArrayOf(cell * 0.12f, cell * 0.10f))))
                val half = rect * 0.28f
                val p1 = if (isSlash) Offset(cx - half, cy + half) else Offset(cx - half, cy - half)
                val p2 = if (isSlash) Offset(cx + half, cy - half) else Offset(cx + half, cy + half)
                drawLine(accent, p1, p2, strokeWidth = max(2f, cell * 0.10f), cap = StrokeCap.Round)
            }
            "VN", "VW" -> {
                val cw = ob.type == "VN"
                drawGlassTile(tl, rect, cr, accent.copy(alpha = 0.20f), accent, strokeThin)
                drawArc(
                    color = accent,
                    startAngle = if (cw) -120f else 120f,
                    sweepAngle = if (cw) 240f else -240f,
                    useCenter = false,
                    topLeft = Offset(cx - rect * 0.27f, cy - rect * 0.27f),
                    size = Size(rect * 0.54f, rect * 0.54f),
                    style = Stroke(width = strokeMid, cap = StrokeCap.Round)
                )
                val tip = if (cw) Offset(cx + rect * 0.24f, cy - rect * 0.14f) else Offset(cx - rect * 0.24f, cy - rect * 0.14f)
                drawCircle(accent, radius = max(1.6f, cell * 0.08f), center = tip)
            }
            "PM" -> {
                drawGlassTile(tl, rect, cr, accent.copy(alpha = 0.18f), accent, strokeThin)
                // Horizontal pass bar + small vertical bounce ticks
                drawLine(accent, Offset(cx - rect * 0.30f, cy), Offset(cx + rect * 0.30f, cy), strokeWidth = strokeMid, cap = StrokeCap.Round)
                drawLine(Color.White.copy(alpha = 0.85f), Offset(cx, cy - rect * 0.25f), Offset(cx + rect * 0.22f, cy), strokeWidth = strokeThin, cap = StrokeCap.Round)
                drawLine(Color.White.copy(alpha = 0.85f), Offset(cx, cy + rect * 0.25f), Offset(cx - rect * 0.22f, cy), strokeWidth = strokeThin, cap = StrokeCap.Round)
            }
            "SL" -> {
                drawGlassTile(tl, rect, cr, accent.copy(alpha = 0.20f), accent, strokeThin)
                val p = Path().apply {
                    moveTo(cx - rect * 0.28f, cy - rect * 0.15f)
                    lineTo(cx, cy - rect * 0.15f)
                    lineTo(cx, cy + rect * 0.15f)
                    lineTo(cx + rect * 0.28f, cy + rect * 0.15f)
                }
                drawPath(p, color = accent, style = Stroke(width = strokeMid, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }

            // === B. Holes, Portals & Warps ===
            "P" -> {
                drawCircle(colors.portalRing.copy(alpha = 0.20f), radius = cell * 0.44f * pulse, center = Offset(cx, cy))
                drawCircle(colors.portalRing, radius = cell * 0.33f, center = Offset(cx, cy), style = Stroke(width = max(1.8f, cell * 0.07f)))
                drawCircle(colors.portalCore, radius = cell * 0.21f, center = Offset(cx, cy))
                drawCircle(Color.White.copy(alpha = 0.55f), radius = cell * 0.07f, center = Offset(cx - cell * 0.06f, cy - cell * 0.06f))
            }
            "BH" -> {
                drawCircle(accent.copy(alpha = 0.25f), radius = cell * 0.46f * pulse, center = Offset(cx, cy))
                rotate(spin, pivot = Offset(cx, cy)) {
                    drawArc(accent, 0f, 110f, false, Offset(cx - cell * 0.36f, cy - cell * 0.36f), Size(cell * 0.72f, cell * 0.72f), style = Stroke(strokeMid, cap = StrokeCap.Round))
                    drawArc(Color(0xFFE040FB), 180f, 110f, false, Offset(cx - cell * 0.36f, cy - cell * 0.36f), Size(cell * 0.72f, cell * 0.72f), style = Stroke(strokeMid, cap = StrokeCap.Round))
                }
                drawCircle(Color(0xFF140826), radius = cell * 0.22f, center = Offset(cx, cy))
                drawCircle(Color.White.copy(alpha = 0.4f), radius = cell * 0.06f, center = Offset(cx + cell * 0.06f, cy - cell * 0.06f))
            }
            "SP" -> {
                drawCircle(accent.copy(alpha = 0.22f), radius = cell * 0.40f, center = Offset(cx, cy))
                drawCircle(accent, radius = cell * 0.32f, center = Offset(cx, cy), style = Stroke(strokeMid, pathEffect = PathEffect.dashPathEffect(floatArrayOf(cell * 0.14f, cell * 0.08f))))
                drawCircle(Color(0xFF3E2759), radius = cell * 0.18f, center = Offset(cx, cy))
                // Single "1" pip dot
                drawCircle(Color.White, radius = max(1.6f, cell * 0.065f), center = Offset(cx, cy))
            }
            "VS" -> {
                val isOpen = moveCount >= 1
                val ringColor = if (isOpen) accent else colors.textSecondary.copy(alpha = 0.55f)
                drawCircle(ringColor.copy(alpha = if (isOpen) 0.24f else 0.10f), radius = cell * 0.42f * (if (isOpen) pulse else 1f), center = Offset(cx, cy))
                drawCircle(ringColor, radius = cell * 0.32f, center = Offset(cx, cy), style = Stroke(strokeMid))
                if (isOpen) {
                    rotate(-spin * 1.4f, pivot = Offset(cx, cy)) {
                        drawArc(Color.White.copy(alpha = 0.85f), 0f, 150f, false, Offset(cx - cell * 0.21f, cy - cell * 0.21f), Size(cell * 0.42f, cell * 0.42f), style = Stroke(strokeThin, cap = StrokeCap.Round))
                    }
                } else {
                    // Closed X bars
                    val h = cell * 0.14f
                    drawLine(ringColor, Offset(cx - h, cy - h), Offset(cx + h, cy + h), strokeWidth = strokeThin, cap = StrokeCap.Round)
                    drawLine(ringColor, Offset(cx - h, cy + h), Offset(cx + h, cy - h), strokeWidth = strokeThin, cap = StrokeCap.Round)
                }
            }
            "WH", "WB", "RW" -> {
                val pairColors = arrayOf(accent, Color(0xFF00E5FF), Color(0xFFFFD54F), Color(0xFFFF80AB))
                val cRing = if (ob.pair > 1) pairColors[ob.pair % pairColors.size] else accent
                drawCircle(cRing.copy(alpha = 0.20f), radius = cell * 0.44f * pulse, center = Offset(cx, cy))
                rotate(if (ob.type == "RW") -spin else spin, pivot = Offset(cx, cy)) {
                    drawArc(cRing, 0f, 130f, false, Offset(cx - cell * 0.34f, cy - cell * 0.34f), Size(cell * 0.68f, cell * 0.68f), style = Stroke(strokeMid, cap = StrokeCap.Round))
                    drawArc(cRing, 180f, 130f, false, Offset(cx - cell * 0.34f, cy - cell * 0.34f), Size(cell * 0.68f, cell * 0.68f), style = Stroke(strokeMid, cap = StrokeCap.Round))
                }
                drawCircle(Color.White.copy(alpha = 0.88f), radius = cell * 0.12f, center = Offset(cx, cy))
                // Center marker distinguishing pair/rotation
                if (ob.type == "WB") {
                    drawCircle(Color(0xFFE65100), radius = cell * 0.06f, center = Offset(cx + cell * 0.10f, cy - cell * 0.10f))
                } else if (ob.type == "RW") {
                    drawLine(cRing, Offset(cx - cell * 0.16f, cy), Offset(cx + cell * 0.16f, cy), strokeWidth = strokeThin, cap = StrokeCap.Round)
                }
                // Small pair pips around bottom
                val pips = ob.pair.coerceIn(1, 3)
                for (i in 0 until pips) {
                    val px = cx + (i - (pips - 1) * 0.5f) * cell * 0.14f
                    drawCircle(cRing, radius = max(1.2f, cell * 0.04f), center = Offset(px, cy + cell * 0.39f))
                }
            }

            // === C. Walls, Gates & Breakables ===
            "ST" -> {
                drawRoundRect(Color(0xFF37474F), tl, Size(rect, rect), cr)
                drawRoundRect(Color(0xFF78909C), tl, Size(rect, rect), cr, style = Stroke(strokeThin))
                val h = rect * 0.24f
                drawLine(Color(0xFF90A4AE).copy(alpha = 0.65f), Offset(cx - h, cy - h), Offset(cx + h, cy + h), strokeWidth = strokeThin, cap = StrokeCap.Round)
                drawLine(Color(0xFF90A4AE).copy(alpha = 0.65f), Offset(cx + h, cy - h), Offset(cx - h, cy + h), strokeWidth = strokeThin, cap = StrokeCap.Round)
            }
            "CG" -> {
                drawRoundRect(accent.copy(alpha = 0.26f), tl, Size(rect, rect), cr)
                drawRoundRect(accent, tl, Size(rect, rect), cr, style = Stroke(strokeThin))
                // Crack lines
                val p = Path().apply {
                    moveTo(cx - rect * 0.22f, cy - rect * 0.30f)
                    lineTo(cx - rect * 0.04f, cy - rect * 0.02f)
                    lineTo(cx + rect * 0.18f, cy - rect * 0.12f)
                    moveTo(cx - rect * 0.04f, cy - rect * 0.02f)
                    lineTo(cx + rect * 0.14f, cy + rect * 0.28f)
                }
                drawPath(p, Color.White.copy(alpha = 0.90f), style = Stroke(strokeThin, cap = StrokeCap.Round))
            }
            "IC" -> {
                drawRoundRect(Color(0xFF81D4FA).copy(alpha = 0.45f), tl, Size(rect, rect), cr)
                drawRoundRect(Color(0xFF0288D1), tl, Size(rect, rect), cr, style = Stroke(strokeThin))
                val h = rect * 0.28f
                drawLine(Color.White, Offset(cx - h, cy), Offset(cx + h, cy), strokeWidth = strokeThin, cap = StrokeCap.Round)
                drawLine(Color.White, Offset(cx, cy - h), Offset(cx, cy + h), strokeWidth = strokeThin, cap = StrokeCap.Round)
                val d = h * 0.68f
                drawLine(Color.White.copy(alpha = 0.85f), Offset(cx - d, cy - d), Offset(cx + d, cy + d), strokeWidth = strokeThin * 0.8f, cap = StrokeCap.Round)
                drawLine(Color.White.copy(alpha = 0.85f), Offset(cx - d, cy + d), Offset(cx + d, cy - d), strokeWidth = strokeThin * 0.8f, cap = StrokeCap.Round)
            }
            "CR", "DL" -> {
                val baseColor = if (ob.type == "CR") Color(0xFF8D6E63) else Color(0xFF4E342E)
                val pips = ob.state.coerceIn(0, 4)
                drawRoundRect(baseColor.copy(alpha = if (pips > 0) 0.88f else 0.18f), tl, Size(rect, rect), cr)
                drawRoundRect(Color(0xFFD7CCC8), tl, Size(rect, rect), cr, style = Stroke(strokeThin))
                // Draw remaining seal count as crisp pips
                for (i in 0 until pips) {
                    val col = if (pips <= 2) i else i % 2
                    val row = if (pips <= 2) 0 else i / 2
                    val dx = if (pips == 1) 0f else (col - 0.5f) * cell * 0.24f
                    val dy = if (pips <= 2) 0f else (row - 0.5f) * cell * 0.24f
                    drawCircle(Color(0xFFFFF8E1), radius = max(1.8f, cell * 0.08f), center = Offset(cx + dx, cy + dy))
                }
            }
            "OG", "OL", "OU", "OD" -> {
                val dir = when (ob.type) {
                    "OG" -> Direction.RIGHT
                    "OL" -> Direction.LEFT
                    "OU" -> Direction.UP
                    else -> Direction.DOWN
                }
                drawRoundRect(accent.copy(alpha = 0.16f), tl, Size(rect, rect), cr)
                drawRoundRect(accent.copy(alpha = 0.72f), tl, Size(rect, rect), cr, style = Stroke(strokeThin, pathEffect = PathEffect.dashPathEffect(floatArrayOf(cell * 0.16f, cell * 0.08f))))
                drawChevron(cx, cy, rect * 0.26f, dir, accent, strokeMid)
            }

            // === D. Switches, Keys & Toggle Logic ===
            "SW" -> {
                val activeColor = if (phaseFlipped) Color(0xFFFF6F00) else Color(0xFFFFB300)
                drawRoundRect(activeColor.copy(alpha = 0.22f), tl, Size(rect, rect), cr)
                drawCircle(activeColor, radius = rect * 0.30f * pulse, center = Offset(cx, cy))
                drawCircle(Color.White.copy(alpha = 0.78f), radius = rect * 0.13f, center = Offset(cx, cy))
            }
            "BG", "BR" -> {
                val isOpen = if (ob.type == "BG") !phaseFlipped else phaseFlipped
                val c = if (isOpen) Color(0xFF43A047) else Color(0xFFE53935)
                drawRoundRect(c.copy(alpha = if (isOpen) 0.14f else 0.70f), tl, Size(rect, rect), cr)
                drawRoundRect(c, tl, Size(rect, rect), cr, style = Stroke(strokeMid))
                if (!isOpen) {
                    drawLine(Color.White, Offset(cx - rect * 0.26f, cy), Offset(cx + rect * 0.26f, cy), strokeWidth = strokeMid, cap = StrokeCap.Round)
                } else {
                    drawCircle(c, radius = max(1.6f, cell * 0.08f), center = Offset(cx, cy), style = Stroke(strokeThin))
                }
            }
            "KY" -> {
                drawCircle(accent.copy(alpha = 0.24f), radius = cell * 0.40f * pulse, center = Offset(cx, cy))
                // Key icon: circle bow + stem + teeth
                drawCircle(Color(0xFFFFD54F), radius = rect * 0.18f, center = Offset(cx - rect * 0.12f, cy - rect * 0.06f), style = Stroke(strokeMid))
                drawLine(Color(0xFFFFB300), Offset(cx + rect * 0.04f, cy - rect * 0.02f), Offset(cx + rect * 0.30f, cy + rect * 0.16f), strokeWidth = strokeMid, cap = StrokeCap.Round)
                drawLine(Color(0xFFFFB300), Offset(cx + rect * 0.20f, cy + rect * 0.09f), Offset(cx + rect * 0.12f, cy + rect * 0.22f), strokeWidth = strokeThin, cap = StrokeCap.Round)
            }
            "LK" -> {
                val unlocked = keysCollected > 0
                val c = if (unlocked) Color(0xFF66BB6A) else Color(0xFFD4A017)
                drawRoundRect(c.copy(alpha = if (unlocked) 0.16f else 0.78f), tl, Size(rect, rect), cr)
                drawRoundRect(if (unlocked) c else Color(0xFF5D4037), tl, Size(rect, rect), cr, style = Stroke(strokeThin))
                // Padlock body + shackle
                val bw = rect * 0.42f
                val bh = rect * 0.32f
                drawRoundRect(Color(0xFFFFF8E1).copy(alpha = if (unlocked) 0.55f else 0.95f), Offset(cx - bw / 2f, cy - bh * 0.15f), Size(bw, bh), CornerRadius(cell * 0.08f, cell * 0.08f))
                drawArc(Color(0xFFFFF8E1), 180f, 180f, false, Offset(cx - bw * 0.32f, cy - bh * 0.78f - (if (unlocked) cell * 0.06f else 0f)), Size(bw * 0.64f, bh * 0.8f), style = Stroke(strokeThin, cap = StrokeCap.Round))
            }
            "TM" -> {
                val closed = ((ob.state + moveCount) and 1) != 0
                drawRoundRect(accent.copy(alpha = if (closed) 0.72f else 0.16f), tl, Size(rect, rect), cr)
                drawRoundRect(accent, tl, Size(rect, rect), cr, style = Stroke(strokeMid))
                val h = rect * 0.22f
                drawCircle(if (closed) Color.White else accent, radius = h, center = Offset(cx, cy), style = Stroke(strokeThin))
                drawLine(if (closed) Color.White else accent, Offset(cx, cy), Offset(cx, cy - h * 0.65f), strokeWidth = strokeThin, cap = StrokeCap.Round)
                drawLine(if (closed) Color.White else accent, Offset(cx, cy), Offset(cx + h * 0.55f, cy), strokeWidth = strokeThin, cap = StrokeCap.Round)
            }

            // === E. Conveyors & Dials ===
            "FR", "FL", "FU", "FD" -> {
                val dir = when (ob.type) {
                    "FR" -> Direction.RIGHT
                    "FL" -> Direction.LEFT
                    "FU" -> Direction.UP
                    else -> Direction.DOWN
                }
                drawRoundRect(accent.copy(alpha = 0.26f), tl, Size(rect, rect), cr)
                drawRoundRect(accent, tl, Size(rect, rect), cr, style = Stroke(strokeThin))
                val shift = ((nowMs % 900L) / 900f - 0.5f) * cell * 0.14f
                drawChevron(cx + dir.dx * shift, cy + dir.dy * shift, rect * 0.22f, dir, accent, strokeMid)
                drawChevron(cx - dir.dx * cell * 0.15f, cy - dir.dy * cell * 0.15f, rect * 0.15f, dir, accent.copy(alpha = 0.5f), strokeThin)
            }
            "TR" -> {
                val dir = Direction.fromCwIndex(ob.state)
                drawCircle(accent.copy(alpha = 0.24f), radius = rect * 0.44f, center = Offset(cx, cy))
                drawCircle(accent, radius = rect * 0.40f, center = Offset(cx, cy), style = Stroke(strokeMid))
                val tip = Offset(cx + dir.dx * rect * 0.26f, cy + dir.dy * rect * 0.26f)
                val back = Offset(cx - dir.dx * rect * 0.18f, cy - dir.dy * rect * 0.18f)
                drawLine(Color.White, back, tip, strokeWidth = strokeMid, cap = StrokeCap.Round)
                drawCircle(accent, radius = max(1.6f, cell * 0.08f), center = tip)
            }

            // === F. Energy & Special ===
            "BM" -> {
                drawCircle(accent.copy(alpha = 0.24f), radius = cell * 0.44f * pulse, center = Offset(cx, cy))
                drawCircle(Color(0xFFC62828), radius = rect * 0.30f, center = Offset(cx, cy))
                drawCircle(Color(0xFFFFEB3B), radius = rect * 0.12f, center = Offset(cx, cy))
                // 4 mini blast rays
                for (k in 0 until 4) {
                    val a = k * PI / 2.0 + PI / 4.0
                    val r0 = rect * 0.30f
                    val r1 = rect * 0.44f
                    drawLine(accent, Offset(cx + cos(a).toFloat() * r0, cy + sin(a).toFloat() * r0), Offset(cx + cos(a).toFloat() * r1, cy + sin(a).toFloat() * r1), strokeWidth = strokeThin, cap = StrokeCap.Round)
                }
            }
            "MG" -> {
                drawCircle(accent.copy(alpha = 0.14f), radius = cell * 0.48f * pulse, center = Offset(cx, cy), style = Stroke(strokeThin, pathEffect = PathEffect.dashPathEffect(floatArrayOf(cell * 0.12f, cell * 0.08f))))
                drawArc(accent, 180f, 180f, false, Offset(cx - rect * 0.26f, cy - rect * 0.24f), Size(rect * 0.52f, rect * 0.48f), style = Stroke(strokeMid * 1.15f, cap = StrokeCap.Butt))
                drawLine(Color(0xFFEF5350), Offset(cx - rect * 0.26f, cy), Offset(cx - rect * 0.26f, cy + rect * 0.24f), strokeWidth = strokeMid * 1.15f, cap = StrokeCap.Round)
                drawLine(Color(0xFF42A5F5), Offset(cx + rect * 0.26f, cy), Offset(cx + rect * 0.26f, cy + rect * 0.24f), strokeWidth = strokeMid * 1.15f, cap = StrokeCap.Round)
            }
            "SZ" -> {
                drawRoundRect(accent.copy(alpha = 0.22f * pulse), tl, Size(rect, rect), cr)
                drawRoundRect(accent, tl, Size(rect, rect), cr, style = Stroke(strokeThin, pathEffect = PathEffect.dashPathEffect(floatArrayOf(cell * 0.12f, cell * 0.08f))))
                drawCircle(Color.White.copy(alpha = 0.85f), radius = rect * 0.18f, center = Offset(cx, cy), style = Stroke(strokeThin))
                drawCircle(accent.copy(alpha = 0.7f), radius = rect * 0.09f, center = Offset(cx, cy))
            }
            "FX" -> {
                drawRoundRect(accent.copy(alpha = 0.22f), tl, Size(rect, rect), cr)
                drawRoundRect(accent, tl, Size(rect, rect), cr, style = Stroke(strokeThin))
                val arch = Path().apply {
                    moveTo(cx - rect * 0.30f, cy + rect * 0.16f)
                    quadraticTo(cx, cy - rect * 0.36f, cx + rect * 0.30f, cy + rect * 0.16f)
                }
                drawPath(arch, accent, style = Stroke(strokeMid, cap = StrokeCap.Round))
                drawCircle(Color.White, radius = max(1.3f, cell * 0.06f), center = Offset(cx, cy - rect * 0.08f))
            }
            else -> {
                drawRoundRect(accent.copy(alpha = 0.25f), tl, Size(rect, rect), cr)
                drawRoundRect(accent, tl, Size(rect, rect), cr, style = Stroke(strokeThin))
            }
        }
    }

    private fun DrawScope.drawGlassTile(
        tl: Offset,
        rect: Float,
        cr: CornerRadius,
        fill: Color,
        stroke: Color,
        strokeWidth: Float
    ) {
        drawRoundRect(fill, tl, Size(rect, rect), cr)
        drawRoundRect(stroke.copy(alpha = 0.65f), tl, Size(rect, rect), cr, style = Stroke(strokeWidth))
    }

    private fun DrawScope.drawChevron(
        cx: Float,
        cy: Float,
        r: Float,
        dir: Direction,
        color: Color,
        stroke: Float
    ) {
        val dx = dir.dx.toFloat()
        val dy = dir.dy.toFloat()
        val px = -dy
        val py = dx
        val tip = Offset(cx + dx * r * 0.65f, cy + dy * r * 0.65f)
        val back1 = Offset(cx - dx * r * 0.45f + px * r * 0.72f, cy - dy * r * 0.45f + py * r * 0.72f)
        val back2 = Offset(cx - dx * r * 0.45f - px * r * 0.72f, cy - dy * r * 0.45f - py * r * 0.72f)
        val p = Path().apply {
            moveTo(back1.x, back1.y)
            lineTo(tip.x, tip.y)
            lineTo(back2.x, back2.y)
        }
        drawPath(p, color, style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
    }
}
