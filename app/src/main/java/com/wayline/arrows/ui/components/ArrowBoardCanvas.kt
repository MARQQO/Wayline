package com.wayline.arrows.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.input.pointer.pointerInput
import com.wayline.arrows.engine.ArrowEngine
import com.wayline.arrows.engine.Point2D
import com.wayline.arrows.model.ArrowEntity
import com.wayline.arrows.model.Direction
import com.wayline.arrows.model.LevelData
import com.wayline.arrows.model.ObstacleCatalog
import com.wayline.arrows.model.ObstacleEntity
import com.wayline.arrows.ui.components.ObstacleRenderer.drawObstacleTile
import com.wayline.arrows.ui.theme.LocalWaylineColors
import com.wayline.arrows.ui.theme.WaylineColors
import com.wayline.arrows.ui.viewmodel.BlockedArrowAnim
import com.wayline.arrows.ui.viewmodel.ExitingArrowAnim
import com.wayline.arrows.ui.viewmodel.ParticleBurst
import kotlinx.coroutines.delay
import kotlin.math.*

@Composable
fun ArrowBoardCanvas(
    level: LevelData,
    activeArrows: List<ArrowEntity>,
    activeObstacles: List<ObstacleEntity>,
    moveCount: Int,
    phaseFlipped: Boolean,
    keysCollected: Int,
    levelStartMs: Long,
    lastExitCenterX: Float,
    lastExitCenterY: Float,
    lastExitMs: Long,
    exitingArrows: List<ExitingArrowAnim>,
    bursts: List<ParticleBurst>,
    blockedAnim: BlockedArrowAnim?,
    hintArrowId: Int?,
    showGrid: Boolean,
    isPaused: Boolean,
    zoomScale: Float,
    panOffset: Offset,
    onTransformChange: (Float, Offset) -> Unit,
    onArrowTap: (Int) -> Unit,
    onObstacleTap: (ObstacleEntity) -> Unit,
    onPruneAnims: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalWaylineColors.current
    var frameTimeMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val inEntrance = (frameTimeMs - levelStartMs) < 1050L
    val inRecoil = (frameTimeMs - lastExitMs) < 420L
    val hasActiveAnimations = exitingArrows.isNotEmpty() || bursts.isNotEmpty() ||
        blockedAnim != null || hintArrowId != null || activeObstacles.isNotEmpty() || inEntrance || inRecoil

    LaunchedEffect(hasActiveAnimations, isPaused, levelStartMs) {
        while (hasActiveAnimations && !isPaused) {
            frameTimeMs = System.currentTimeMillis()
            onPruneAnims(frameTimeMs)
            delay(16L)
        }
    }

    var boardOrigin by remember { mutableStateOf(Offset.Zero) }
    var cellSizePx by remember { mutableFloatStateOf(36f) }
    var canvasCenter by remember { mutableStateOf(Offset.Zero) }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            // Pinch-to-Zoom 0.80f..3.00f for dense 30x30 C++ swarm boards
            .pointerInput(level.id, isPaused) {
                detectTransformGestures { _, pan, zoom, _ ->
                    if (isPaused) return@detectTransformGestures
                    val newScale = (zoomScale * zoom).coerceIn(0.80f, 3.00f)
                    val maxPan = size.width * 0.65f * newScale
                    val nextPan = Offset(
                        (panOffset.x + pan.x).coerceIn(-maxPan, maxPan),
                        (panOffset.y + pan.y).coerceIn(-maxPan, maxPan)
                    )
                    onTransformChange(newScale, nextPan)
                }
            }
            .pointerInput(level.id, activeArrows, activeObstacles, isPaused, zoomScale, panOffset) {
                detectTapGestures { tap ->
                    if (isPaused) return@detectTapGestures
                    val boardTap = Offset(
                        (tap.x - canvasCenter.x - panOffset.x) / zoomScale + canvasCenter.x,
                        (tap.y - canvasCenter.y - panOffset.y) / zoomScale + canvasCenter.y
                    )
                    val hitId = hitTestArrowSegment(boardTap, activeArrows, boardOrigin, cellSizePx)
                    if (hitId != null) {
                        onArrowTap(hitId)
                    } else {
                        val gx = floor((boardTap.x - boardOrigin.x) / cellSizePx).toInt()
                        val gy = floor((boardTap.y - boardOrigin.y) / cellSizePx).toInt()
                        val ob = activeObstacles.firstOrNull { it.x == gx && it.y == gy }
                        if (ob != null) onObstacleTap(ob)
                    }
                }
            }
    ) {
        canvasCenter = Offset(size.width / 2f, size.height / 2f)
        val pad = min(size.width, size.height) * 0.036f
        val availW = (size.width - pad * 2f).coerceAtLeast(1f)
        val availH = (size.height - pad * 2f).coerceAtLeast(1f)
        val cell = min(availW / level.cols, availH / level.rows)
        val gridW = cell * level.cols
        val gridH = cell * level.rows
        val ox = (size.width - gridW) / 2f
        val oy = (size.height - gridH) / 2f
        boardOrigin = Offset(ox, oy)
        cellSizePx = cell

        var shakeX = 0f
        var shakeY = 0f
        var mistakeFlash = 0f
        if (blockedAnim != null) {
            val mt = ((frameTimeMs - blockedAnim.startTimeMs) / 420f).coerceIn(0f, 1f)
            shakeX = sin(mt * PI.toFloat() * 7f) * (1f - mt) * 10f
            mistakeFlash = (1f - mt) * 0.14f
        } else if (bursts.any { it.tag == "bomb" && frameTimeMs - it.startTimeMs < 320L }) {
            val b = bursts.lastOrNull { it.tag == "bomb" }
            if (b != null) {
                val bt = ((frameTimeMs - b.startTimeMs) / 320f).coerceIn(0f, 1f)
                shakeX = sin(bt * PI.toFloat() * 10f) * (1f - bt) * 7f
                shakeY = cos(bt * PI.toFloat() * 8f) * (1f - bt) * 5f
            }
        }

        withTransform({
            translate(left = panOffset.x + shakeX, top = panOffset.y + shakeY)
            scale(scaleX = zoomScale, scaleY = zoomScale, pivot = canvasCenter)
        }) {
            // Subtle architectural board backing glow
            drawRect(
                color = colors.surface.copy(alpha = 0.55f),
                topLeft = Offset(ox - cell * 0.18f, oy - cell * 0.18f),
                size = androidx.compose.ui.geometry.Size(gridW + cell * 0.36f, gridH + cell * 0.36f)
            )

            if (showGrid) {
                val gridStroke = max(0.8f, cell * 0.022f)
                for (c in 0..level.cols) {
                    val x = ox + c * cell
                    drawLine(colors.gridLine, Offset(x, oy), Offset(x, oy + gridH), strokeWidth = gridStroke)
                }
                for (r in 0..level.rows) {
                    val y = oy + r * cell
                    drawLine(colors.gridLine, Offset(ox, y), Offset(ox + gridW, y), strokeWidth = gridStroke)
                }
            }

            // Faint energy links between paired wormholes (WH / WB / RW) for instant readability
            drawWormholeLinks(activeObstacles, ox, oy, cell, frameTimeMs)

            // Draw ALL 39 obstacle families crisply
            for (ob in activeObstacles) {
                drawObstacleTile(ob, ox, oy, cell, colors, frameTimeMs, moveCount, phaseFlipped, keysCollected)
            }

            // Proportional arrow sizing crisp across 7x7 .. 30x30 boards
            val strokeW = (cell * 0.24f).coerceIn(2.8f, 11.5f)
            val headSize = (cell * 0.44f).coerceIn(5.8f, 19.5f)
            val cornerR = cell * 0.26f

            val boardCx = (level.cols - 1) * 0.5f
            val boardCy = (level.rows - 1) * 0.5f
            val maxRad = hypot(boardCx.toDouble(), boardCy.toDouble()).toFloat().coerceAtLeast(1f)
            val entranceAge = (frameTimeMs - levelStartMs).coerceAtLeast(0L) / 1000f
            val recoilAge = (frameTimeMs - lastExitMs).coerceAtLeast(0L) / 1000f

            // Active sculpted swarm arrows
            for (arrow in activeArrows) {
                val head = arrow.cells.last()
                val distFromCenter = hypot((head[0] - boardCx).toDouble(), (head[1] - boardCy).toDouble()).toFloat() / maxRad

                // Staggered radial swarm ripple entrance
                val startDelay = distFromCenter * 0.34f
                val entryT = ((entranceAge - startDelay) / 0.38f).coerceIn(0f, 1f)
                val entryEased = 1f - (1f - entryT).pow(3)
                if (entryEased <= 0.02f) continue

                // Subtle kinetic recoil when a neighbor escapes
                var recoilPx = Offset.Zero
                if (recoilAge < 0.30f && lastExitMs > 0L) {
                    val rx = head[0] - lastExitCenterX
                    val ry = head[1] - lastExitCenterY
                    val d = hypot(rx.toDouble(), ry.toDouble()).toFloat()
                    if (d in 0.1f..5.0f) {
                        val wave = sin((recoilAge / 0.30f) * PI.toFloat()) * (1f - d / 5.0f) * cell * 0.075f
                        recoilPx = Offset((rx / d) * wave, (ry / d) * wave)
                    }
                }

                var offsetPx = recoilPx
                var tint = swarmColorForArrow(arrow, level, colors, boardCx, boardCy, maxRad)
                if (arrow.id == hintArrowId) tint = colors.arrowHint

                if (blockedAnim != null && blockedAnim.arrowId == arrow.id) {
                    val t = ((frameTimeMs - blockedAnim.startTimeMs) / 360f).coerceIn(0f, 1f)
                    val bump = sin(t * PI.toFloat()) * cell * 0.28f
                    val shake = sin(t * PI.toFloat() * 5f) * (1f - t) * cell * 0.09f
                    offsetPx = Offset(
                        arrow.dir.dx * bump + arrow.dir.dy * shake,
                        arrow.dir.dy * bump + arrow.dir.dx * shake
                    )
                    tint = colors.arrowError
                }

                val rawPts = arrow.cells.map { c ->
                    Offset(
                        ox + (c[0] + 0.5f) * cell + offsetPx.x,
                        oy + (c[1] + 0.5f) * cell + offsetPx.y
                    )
                }

                // During radial entrance wave, smoothly draw ribbon tail -> head
                val pts = if (entryEased < 0.999f) sliceScreenPolyline(rawPts, entryEased) else rawPts
                if (pts.size < 2) continue

                if (arrow.id == hintArrowId) {
                    val pulse = 0.55f + 0.45f * sin((frameTimeMs % 1000L) / 1000f * 2f * PI.toFloat())
                    drawSculptedArrow(pts, arrow.dir, colors.arrowHint.copy(alpha = 0.28f * pulse), strokeW * 2.2f, headSize * 1.25f, cornerR, drawShadow = false, drawBevel = false)
                }

                drawSculptedArrow(
                    pts = pts,
                    dir = arrow.dir,
                    color = tint.copy(alpha = 0.35f + 0.65f * entryEased),
                    strokeWidth = strokeW,
                    headSize = headSize * (0.65f + 0.35f * entryEased),
                    cornerRadius = cornerR,
                    drawShadow = true,
                    drawBevel = cell >= 13f
                )
            }

            // Mistake collision ripple
            if (blockedAnim != null && blockedAnim.hitCellX != null && blockedAnim.hitCellY != null) {
                val mt = ((frameTimeMs - blockedAnim.startTimeMs) / 380f).coerceIn(0f, 1f)
                val hx = ox + (blockedAnim.hitCellX + 0.5f) * cell
                val hy = oy + (blockedAnim.hitCellY + 0.5f) * cell
                drawCircle(
                    color = colors.arrowError.copy(alpha = (1f - mt) * 0.70f),
                    radius = cell * (0.25f + mt * 0.72f),
                    center = Offset(hx, hy),
                    style = Stroke(width = max(2f, strokeW * 0.65f))
                )
            }

            // Exiting arrows (multi-segment warp-aware slithering + wake glow!)
            for (ex in exitingArrows) {
                val t = ((frameTimeMs - ex.startTimeMs) / 620f).coerceIn(0f, 1f)
                val eased = t * t * (2.35f - 1.35f * t)
                val totalTravel = if (ex.absorbedByPortal) {
                    ArrowEngine.polylineLength(ex.exitWaypoints) + ex.arrow.cells.size.toFloat()
                } else {
                    max(level.cols, level.rows).toFloat() + ex.arrow.cells.size.toFloat() + 3f
                }

                // Draw faint wake trail slightly behind arrow
                val (trailSegs, _) = ArrowEngine.buildSlitherSegments(
                    ex.arrow, ex.exitWaypoints, (eased * totalTravel - 1.4f).coerceAtLeast(0f), ex.absorbedByPortal
                )
                val baseColor = swarmColorForArrow(ex.arrow, level, colors, boardCx, boardCy, maxRad)
                val alpha = (1f - t * t).coerceIn(0f, 1f)
                for (seg in trailSegs) {
                    if (seg.size >= 2) {
                        val sp = seg.map { p -> Offset(ox + (p.x + 0.5f) * cell, oy + (p.y + 0.5f) * cell) }
                        drawPath(buildSmoothCornerPath(sp, cornerR), baseColor.copy(alpha = alpha * 0.24f), style = Stroke(strokeW * 1.4f, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                }

                val (segs, headDir) = ArrowEngine.buildSlitherSegments(
                    ex.arrow, ex.exitWaypoints, eased * totalTravel, ex.absorbedByPortal
                )
                for (sIdx in segs.indices) {
                    val seg = segs[sIdx]
                    if (seg.size >= 2) {
                        val screenPts = seg.map { p -> Offset(ox + (p.x + 0.5f) * cell, oy + (p.y + 0.5f) * cell) }
                        val isHeadSeg = sIdx == segs.lastIndex
                        drawSculptedArrow(
                            screenPts, headDir, baseColor.copy(alpha = alpha),
                            strokeW, if (isHeadSeg) headSize else 0f, cornerR,
                            drawShadow = false, drawBevel = cell >= 14f
                        )
                    }
                }

                if (ex.absorbedByPortal && ex.portalCell != null) {
                    val px = ox + (ex.portalCell.x + 0.5f) * cell
                    val py = oy + (ex.portalCell.y + 0.5f) * cell
                    drawCircle(
                        color = colors.portalRing.copy(alpha = (1f - t) * 0.72f),
                        radius = cell * (0.62f * (1f - t * 0.55f)),
                        center = Offset(px, py),
                        style = Stroke(width = 3f)
                    )
                }
            }

            // Particle Bursts for ALL obstacle events!
            for (b in bursts) {
                val bt = ((frameTimeMs - b.startTimeMs) / 680f).coerceIn(0f, 1f)
                drawParticleBurst(b, bt, ox, oy, cell)
            }
        }

        if (mistakeFlash > 0.005f) {
            drawRect(color = colors.arrowError.copy(alpha = mistakeFlash))
        }
    }
}

private fun DrawScope.drawWormholeLinks(
    obs: List<ObstacleEntity>,
    ox: Float,
    oy: Float,
    cell: Float,
    nowMs: Long
) {
    val grouped = obs.filter { it.type == "WH" || it.type == "WB" || it.type == "RW" }
        .groupBy { it.type to it.pair }
    val phase = (nowMs % 1200L) / 1200f * cell * 0.6f
    for ((key, list) in grouped) {
        if (list.size < 2) continue
        val a = list[0]
        val b = list[1]
        val c = Color(ObstacleCatalog.get(key.first).accentHex).copy(alpha = 0.22f)
        drawLine(
            color = c,
            start = Offset(ox + (a.x + 0.5f) * cell, oy + (a.y + 0.5f) * cell),
            end = Offset(ox + (b.x + 0.5f) * cell, oy + (b.y + 0.5f) * cell),
            strokeWidth = max(1.2f, cell * 0.055f),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(cell * 0.22f, cell * 0.22f), phase)
        )
    }
}

private fun DrawScope.drawParticleBurst(
    burst: ParticleBurst,
    t: Float,
    ox: Float,
    oy: Float,
    cell: Float
) {
    val cx = ox + (burst.x + 0.5f) * cell
    val cy = oy + (burst.y + 0.5f) * cell
    val alpha = (1f - t).coerceIn(0f, 1f)
    val c = when (burst.tag) {
        "bomb" -> Color(0xFFFF5722)
        "blackhole" -> Color(0xFF9C27B0)
        "warp" -> Color(0xFF00E5FF)
        "key" -> Color(0xFFFFD54F)
        "switch" -> Color(0xFFFFB300)
        "shatter" -> Color(0xFF90CAF9)
        "phase" -> Color(0xFF7C4DFF)
        "jump" -> Color(0xFFFF7043)
        "magnet" -> Color(0xFF5C6BC0)
        else -> Color(0xFF4FC3F7)
    }
    val maxR = if (burst.tag == "bomb") cell * 2.1f else cell * 1.15f
    drawCircle(
        color = c.copy(alpha = alpha * 0.65f),
        radius = cell * 0.22f + maxR * t,
        center = Offset(cx, cy),
        style = Stroke(width = max(1.6f, cell * (if (burst.tag == "bomb") 0.14f else 0.08f) * alpha))
    )
    val sparks = if (burst.tag == "bomb") 10 else 6
    for (i in 0 until sparks) {
        val ang = (i.toFloat() / sparks) * 2f * PI.toFloat() + (burst.x * 0.7f)
        val dist = maxR * (0.28f + t * 0.85f)
        val px = cx + cos(ang) * dist
        val py = cy + sin(ang) * dist
        drawCircle(
            color = c.copy(alpha = alpha),
            radius = max(1.5f, cell * 0.085f * (1f - t * 0.5f)),
            center = Offset(px, py)
        )
    }
}

private fun swarmColorForArrow(
    arrow: ArrowEntity,
    level: LevelData,
    colors: WaylineColors,
    boardCx: Float,
    boardCy: Float,
    maxRad: Float
): Color {
    if (level.milestone && arrow.id % 5 == 0) return colors.arrowMilestone
    val h = arrow.cells.last()
    val rNorm = (hypot((h[0] - boardCx).toDouble(), (h[1] - boardCy).toDouble()).toFloat() / maxRad).coerceIn(0f, 1f)
    val mix = when {
        level.nativeHard -> if ((arrow.id % 3) == 0) colors.arrowSecondary else lerp(colors.arrowPrimary, colors.arrowMilestone, rNorm * 0.38f)
        rNorm < 0.38f -> lerp(colors.arrowMilestone, colors.arrowPrimary, 0.35f)
        arrow.cells.size >= 8 -> lerp(colors.arrowPrimary, colors.arrowSecondary, 0.55f)
        arrow.id % 4 == 0 -> colors.arrowSecondary
        else -> colors.arrowPrimary
    }
    return mix
}

private fun DrawScope.drawSculptedArrow(
    pts: List<Offset>,
    dir: Direction,
    color: Color,
    strokeWidth: Float,
    headSize: Float,
    cornerRadius: Float,
    drawShadow: Boolean,
    drawBevel: Boolean
) {
    if (pts.size < 2) return
    val path = buildSmoothCornerPath(pts, cornerRadius)

    if (drawShadow) {
        withTransform({ translate(left = 0f, top = strokeWidth * 0.32f) }) {
            drawPath(
                path = path,
                color = Color.Black.copy(alpha = 0.11f * color.alpha),
                style = Stroke(width = strokeWidth * 1.12f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }

    drawPath(
        path = path,
        color = color,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    if (drawBevel) {
        drawPath(
            path = path,
            color = Color.White.copy(alpha = 0.22f * color.alpha),
            style = Stroke(width = max(1f, strokeWidth * 0.26f), cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }

    if (headSize <= 0.5f) return

    val tip = pts.last()
    val dx = dir.dx.toFloat()
    val dy = dir.dy.toFloat()
    val px = -dy
    val py = dx
    val tipPt = Offset(tip.x + dx * headSize * 0.46f, tip.y + dy * headSize * 0.46f)
    val base = Offset(tip.x - dx * headSize * 0.48f, tip.y - dy * headSize * 0.48f)
    val notch = Offset(tip.x - dx * headSize * 0.22f, tip.y - dy * headSize * 0.22f)
    val wing = headSize * 0.52f

    val headPath = Path().apply {
        moveTo(tipPt.x, tipPt.y)
        lineTo(base.x + px * wing, base.y + py * wing)
        lineTo(notch.x, notch.y)
        lineTo(base.x - px * wing, base.y - py * wing)
        close()
    }
    drawPath(headPath, color = color)
    if (drawBevel) {
        drawCircle(
            color = Color.White.copy(alpha = 0.35f * color.alpha),
            radius = max(1f, headSize * 0.10f),
            center = Offset(tip.x + dx * headSize * 0.08f, tip.y + dy * headSize * 0.08f)
        )
    }
}

private fun sliceScreenPolyline(pts: List<Offset>, frac: Float): List<Offset> {
    if (pts.size < 2 || frac >= 0.999f) return pts
    var total = 0f
    for (i in 0 until pts.size - 1) {
        total += hypot((pts[i + 1].x - pts[i].x).toDouble(), (pts[i + 1].y - pts[i].y).toDouble()).toFloat()
    }
    val target = total * frac.coerceIn(0f, 1f)
    val out = mutableListOf(pts.first())
    var acc = 0f
    for (i in 0 until pts.size - 1) {
        val a = pts[i]
        val b = pts[i + 1]
        val len = hypot((b.x - a.x).toDouble(), (b.y - a.y).toDouble()).toFloat()
        if (acc + len >= target) {
            val t = if (len > 1e-4f) ((target - acc) / len).coerceIn(0f, 1f) else 0f
            out.add(Offset(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t))
            break
        }
        out.add(b)
        acc += len
    }
    return out
}

private fun buildSmoothCornerPath(pts: List<Offset>, radius: Float): Path {
    return Path().apply {
        moveTo(pts.first().x, pts.first().y)
        if (pts.size == 2) {
            lineTo(pts[1].x, pts[1].y)
        } else {
            for (i in 1 until pts.size - 1) {
                val prev = pts[i - 1]
                val cur = pts[i]
                val next = pts[i + 1]
                val v1x = cur.x - prev.x
                val v1y = cur.y - prev.y
                val v2x = next.x - cur.x
                val v2y = next.y - cur.y
                val l1 = hypot(v1x.toDouble(), v1y.toDouble()).toFloat()
                val l2 = hypot(v2x.toDouble(), v2y.toDouble()).toFloat()
                val r = min(radius, min(l1, l2) * 0.45f)
                if (r > 0.5f && l1 > 0.5f && l2 > 0.5f) {
                    val pIn = Offset(cur.x - (v1x / l1) * r, cur.y - (v1y / l1) * r)
                    val pOut = Offset(cur.x + (v2x / l2) * r, cur.y + (v2y / l2) * r)
                    lineTo(pIn.x, pIn.y)
                    quadraticTo(cur.x, cur.y, pOut.x, pOut.y)
                } else {
                    lineTo(cur.x, cur.y)
                }
            }
            lineTo(pts.last().x, pts.last().y)
        }
    }
}

private fun pointToSegmentDist(p: Offset, a: Offset, b: Offset): Float {
    val dx = b.x - a.x
    val dy = b.y - a.y
    val lenSq = dx * dx + dy * dy
    if (lenSq <= 1e-5f) return hypot((p.x - a.x).toDouble(), (p.y - a.y).toDouble()).toFloat()
    val t = (((p.x - a.x) * dx + (p.y - a.y) * dy) / lenSq).coerceIn(0f, 1f)
    val projX = a.x + t * dx
    val projY = a.y + t * dy
    return hypot((p.x - projX).toDouble(), (p.y - projY).toDouble()).toFloat()
}

private fun hitTestArrowSegment(
    tap: Offset,
    arrows: List<ArrowEntity>,
    origin: Offset,
    cell: Float
): Int? {
    val maxDist = cell * 0.56f
    var bestId: Int? = null
    var bestDist = maxDist
    for (arrow in arrows) {
        val cells = arrow.cells
        if (cells.size == 1) {
            val cx = origin.x + (cells[0][0] + 0.5f) * cell
            val cy = origin.y + (cells[0][1] + 0.5f) * cell
            val d = hypot((tap.x - cx).toDouble(), (tap.y - cy).toDouble()).toFloat()
            if (d < bestDist) { bestDist = d; bestId = arrow.id }
            continue
        }
        for (i in 0 until cells.size - 1) {
            val a = Offset(origin.x + (cells[i][0] + 0.5f) * cell, origin.y + (cells[i][1] + 0.5f) * cell)
            val b = Offset(origin.x + (cells[i + 1][0] + 0.5f) * cell, origin.y + (cells[i + 1][1] + 0.5f) * cell)
            val d = pointToSegmentDist(tap, a, b)
            if (d < bestDist) {
                bestDist = d
                bestId = arrow.id
            }
        }
    }
    return bestId
}
