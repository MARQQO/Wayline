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
    mistakedArrowIds: Set<Int> = emptySet(),
    hintArrowId: Int?,
    showGrid: Boolean,
    gridOpacity: Float = 0f,
    isPaused: Boolean,
    zoomScale: Float,
    panOffset: Offset,
    onTransformChange: (Float, Offset) -> Unit,
    onArrowTap: (Int) -> Unit,
    onObstacleTap: (ObstacleEntity) -> Unit,
    onHoldPreview: () -> Unit = {},
    onPruneAnims: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val colors = LocalWaylineColors.current
    var frameTimeMs by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var previewArrowId by remember(level.id) { mutableStateOf<Int?>(null) }
    var previewStartedMs by remember(level.id) { mutableLongStateOf(0L) }

    LaunchedEffect(previewArrowId, previewStartedMs) {
        if (previewArrowId != null) {
            delay(2800L)
            previewArrowId = null
        }
    }

    val inEntrance = (frameTimeMs - levelStartMs) < 1050L
    val inRecoil = (frameTimeMs - lastExitMs) < 420L
    val hasActiveAnimations = exitingArrows.isNotEmpty() || bursts.isNotEmpty() ||
        blockedAnim != null || hintArrowId != null || previewArrowId != null ||
        activeObstacles.isNotEmpty() || inEntrance || inRecoil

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
                detectTapGestures(
                    onLongPress = { tap ->
                        if (isPaused) return@detectTapGestures
                        val boardTap = Offset(
                            (tap.x - canvasCenter.x - panOffset.x) / zoomScale + canvasCenter.x,
                            (tap.y - canvasCenter.y - panOffset.y) / zoomScale + canvasCenter.y
                        )
                        val hitId = hitTestArrowSegment(boardTap, activeArrows, boardOrigin, cellSizePx)
                        if (hitId != null) {
                            previewArrowId = hitId
                            previewStartedMs = System.currentTimeMillis()
                            onHoldPreview()
                        } else {
                            previewArrowId = null
                        }
                    },
                    onTap = { tap ->
                        if (isPaused) return@detectTapGestures
                        previewArrowId = null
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
                )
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
                // Slider 0f = exact current subtle grid alpha (minimum); 1f = crisp bold grid lines
                val baseAlpha = colors.gridLine.alpha
                val boostedAlpha = (baseAlpha + gridOpacity.coerceIn(0f, 1f) * (0.55f - baseAlpha)).coerceIn(baseAlpha, 0.65f)
                val gridColor = colors.gridLine.copy(alpha = boostedAlpha)
                val gridStroke = max(0.8f, cell * (0.022f + gridOpacity.coerceIn(0f, 1f) * 0.024f))
                for (c in 0..level.cols) {
                    val x = ox + c * cell
                    drawLine(gridColor, Offset(x, oy), Offset(x, oy + gridH), strokeWidth = gridStroke)
                }
                for (r in 0..level.rows) {
                    val y = oy + r * cell
                    drawLine(gridColor, Offset(ox, y), Offset(ox + gridW, y), strokeWidth = gridStroke)
                }
            }

            // Faint energy links between paired wormholes (WH / WB / RW) for instant readability
            drawWormholeLinks(activeObstacles, ox, oy, cell, frameTimeMs)

            // Draw curated obstacle families crisply
            for (ob in activeObstacles) {
                drawObstacleTile(ob, ox, oy, cell, colors, frameTimeMs, moveCount, phaseFlipped, keysCollected)
            }

            // Press-and-hold straight path preview (stops at first obstacle or arrow — never reveals obstacle action!)
            previewArrowId?.let { pid ->
                val target = activeArrows.firstOrNull { it.id == pid }
                if (target != null) {
                    drawArrowHoldSightline(
                        arrow = target,
                        allArrows = activeArrows,
                        obstacles = activeObstacles,
                        cols = level.cols,
                        rows = level.rows,
                        ox = ox,
                        oy = oy,
                        cell = cell,
                        accent = colors.primaryAction,
                        frameTimeMs = frameTimeMs
                    )
                }
            }

            // Bold proportional arrow sizing crisp on high-DPI phones across 7x7 .. 30x30 boards
            val strokeW = (cell * 0.18f).coerceIn(2.6f, 22f)
            val headLen = (cell * 0.40f).coerceIn(6.0f, 44f)
            val cornerR = cell * 0.22f

            val boardCx = (level.cols - 1) * 0.5f
            val boardCy = (level.rows - 1) * 0.5f
            val maxRad = hypot(boardCx.toDouble(), boardCy.toDouble()).toFloat().coerceAtLeast(1f)
            val entranceAge = (frameTimeMs - levelStartMs).coerceAtLeast(0L) / 1000f
            val recoilAge = (frameTimeMs - lastExitMs).coerceAtLeast(0L) / 1000f

                // Active sculpted swarm arrows
            val isKnitArt = level.style == "knit_art"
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
                val isMistaked = arrow.id in mistakedArrowIds
                val woolColor = if (isKnitArt && arrow.colorHex != null) {
                    parseHexColor(arrow.colorHex) ?: colors.arrowPrimary
                } else {
                    colors.arrowPrimary
                }
                var tint = when {
                    arrow.id == hintArrowId -> colors.arrowHint
                    isMistaked -> colors.arrowError
                    else -> woolColor
                }

                if (blockedAnim != null && blockedAnim.arrowId == arrow.id) {
                    val t = ((frameTimeMs - blockedAnim.startTimeMs) / 360f).coerceIn(0f, 1f)
                    val bump = sin(t * PI.toFloat()) * cell * 0.22f
                    val shake = sin(t * PI.toFloat() * 5f) * (1f - t) * cell * 0.07f
                    offsetPx = Offset(
                        arrow.dir.dx * bump + arrow.dir.dy * shake,
                        arrow.dir.dy * bump + arrow.dir.dx * shake
                    )
                    tint = colors.arrowError
                }

                if (isKnitArt) {
                    drawKnitArrowStrip(
                        arrow = arrow,
                        ox = ox + offsetPx.x,
                        oy = oy + offsetPx.y,
                        cell = cell,
                        baseColor = tint,
                        alpha = (0.35f + 0.65f * entryEased),
                        isHint = arrow.id == hintArrowId,
                        frameTimeMs = frameTimeMs
                    )
                    continue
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
                    drawCleanArrow(pts, arrow.dir, colors.arrowHint.copy(alpha = 0.26f * pulse), strokeW * 2.2f, headLen * 1.15f, cornerR, drawShadow = false)
                }

                drawCleanArrow(
                    pts = pts,
                    dir = arrow.dir,
                    color = tint.copy(alpha = 0.35f + 0.65f * entryEased),
                    strokeWidth = strokeW,
                    headLen = headLen * (0.65f + 0.35f * entryEased),
                    cornerRadius = cornerR,
                    drawShadow = true
                )
            }

            // Mistake collision ripple
            if (blockedAnim != null && blockedAnim.hitCellX != null && blockedAnim.hitCellY != null) {
                val mt = ((frameTimeMs - blockedAnim.startTimeMs) / 380f).coerceIn(0f, 1f)
                val hx = ox + (blockedAnim.hitCellX + 0.5f) * cell
                val hy = oy + (blockedAnim.hitCellY + 0.5f) * cell
                drawCircle(
                    color = colors.arrowError.copy(alpha = (1f - mt) * 0.70f),
                    radius = cell * (0.22f + mt * 0.65f),
                    center = Offset(hx, hy),
                    style = Stroke(width = max(1.8f, strokeW * 0.75f))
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
                val baseColor = ex.arrow.colorHex?.let { parseHexColor(it) } ?: colors.arrowPrimary
                val alpha = (1f - t * t).coerceIn(0f, 1f)
                for (seg in trailSegs) {
                    if (seg.size >= 2) {
                        val sp = seg.map { p -> Offset(ox + (p.x + 0.5f) * cell, oy + (p.y + 0.5f) * cell) }
                        drawPath(buildSmoothCornerPath(sp, cornerR), baseColor.copy(alpha = alpha * 0.22f), style = Stroke(strokeW * 1.35f, cap = StrokeCap.Round, join = StrokeJoin.Round))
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
                        drawCleanArrow(
                            screenPts, headDir, baseColor.copy(alpha = alpha),
                            strokeW, if (isHeadSeg) headLen else 0f, cornerR,
                            drawShadow = false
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

private fun DrawScope.drawCleanArrow(
    pts: List<Offset>,
    dir: Direction,
    color: Color,
    strokeWidth: Float,
    headLen: Float,
    cornerRadius: Float,
    drawShadow: Boolean
) {
    if (pts.size < 2) return

    val dx = dir.dx.toFloat()
    val dy = dir.dy.toFloat()
    val px = -dy
    val py = dx

    // Keep the '>' apex strictly centered inside the cell box (never touching the grid line)
    val tip = pts.last()
    val hasHead = headLen > 0.5f
    val tipPt = if (hasHead) {
        Offset(tip.x + dx * (headLen * 0.14f), tip.y + dy * (headLen * 0.14f))
    } else tip

    val shaftPts = if (hasHead) {
        pts.dropLast(1) + Offset(tipPt.x - dx * 0.2f, tipPt.y - dy * 0.2f)
    } else pts

    val shaftPath = buildSmoothCornerPath(shaftPts, cornerRadius)

    if (drawShadow) {
        withTransform({ translate(left = 0f, top = strokeWidth * 0.30f) }) {
            drawPath(
                path = shaftPath,
                color = Color.Black.copy(alpha = 0.06f * color.alpha),
                style = Stroke(width = strokeWidth * 1.05f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }

    drawPath(
        path = shaftPath,
        color = color,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    if (!hasHead) return

    // Sleek inline '>' chevron drawn cleanly inside the cell box at the same stroke weight
    val wingBack = headLen * 0.72f
    val halfW = headLen * 0.46f
    val pLeft = Offset(tipPt.x - dx * wingBack + px * halfW, tipPt.y - dy * wingBack + py * halfW)
    val pRight = Offset(tipPt.x - dx * wingBack - px * halfW, tipPt.y - dy * wingBack - py * halfW)

    val chevronPath = Path().apply {
        moveTo(pLeft.x, pLeft.y)
        lineTo(tipPt.x, tipPt.y)
        lineTo(pRight.x, pRight.y)
    }
    drawPath(
        path = chevronPath,
        color = color,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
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

private fun parseHexColor(hex: String): Color? {
    return try {
        Color(android.graphics.Color.parseColor(hex))
    } catch (_: Exception) {
        null
    }
}

private fun DrawScope.drawKnitArrowStrip(
    arrow: ArrowEntity,
    ox: Float,
    oy: Float,
    cell: Float,
    baseColor: Color,
    alpha: Float,
    isHint: Boolean,
    frameTimeMs: Long
) {
    val fill = baseColor.copy(alpha = alpha)
    val stitchLight = Color.White.copy(alpha = 0.22f * alpha)
    val stitchDark = Color.Black.copy(alpha = 0.16f * alpha)
    val inset = cell * 0.04f
    val tileSize = (cell - inset * 2f).coerceAtLeast(1f)
    val radius = androidx.compose.ui.geometry.CornerRadius(cell * 0.14f, cell * 0.14f)

    // Subtle hint pulse outline
    val hintPulse = if (isHint) 0.55f + 0.45f * sin((frameTimeMs % 1000L) / 1000f * 2f * PI.toFloat()) else 0f

    for (c in arrow.cells) {
        val left = ox + c[0] * cell + inset
        val top = oy + c[1] * cell + inset

        // Main wool block
        drawRoundRect(
            color = fill,
            topLeft = Offset(left, top),
            size = androidx.compose.ui.geometry.Size(tileSize, tileSize),
            cornerRadius = radius
        )

        // Subtle knitted V-stitch texture inside each cell (two stacked knit loops)
        val sw = max(1.0f, cell * 0.06f)
        val cx = left + tileSize * 0.5f
        val y1Top = top + tileSize * 0.24f
        val y1Bot = top + tileSize * 0.48f
        val y2Top = top + tileSize * 0.54f
        val y2Bot = top + tileSize * 0.78f
        val dx = tileSize * 0.26f

        val v1 = Path().apply {
            moveTo(cx - dx, y1Top)
            lineTo(cx, y1Bot)
            lineTo(cx + dx, y1Top)
        }
        val v2 = Path().apply {
            moveTo(cx - dx, y2Top)
            lineTo(cx, y2Bot)
            lineTo(cx + dx, y2Top)
        }
        drawPath(v1, stitchDark, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(v2, stitchLight, style = Stroke(sw, cap = StrokeCap.Round, join = StrokeJoin.Round))

        if (isHint) {
            drawRoundRect(
                color = Color(0xFFFFD54F).copy(alpha = 0.75f * hintPulse),
                topLeft = Offset(left, top),
                size = androidx.compose.ui.geometry.Size(tileSize, tileSize),
                cornerRadius = radius,
                style = Stroke(width = max(1.8f, cell * 0.09f))
            )
        }
    }

    // Crisp cream rounded badge + directional arrow inside the head cell (matches reference screenshot!)
    val head = arrow.cells.last()
    val hcx = ox + (head[0] + 0.5f) * cell
    val hcy = oy + (head[1] + 0.5f) * cell
    val badgeSize = tileSize * 0.68f
    drawRoundRect(
        color = Color(0xFFFFFAF0).copy(alpha = 0.94f * alpha),
        topLeft = Offset(hcx - badgeSize / 2f, hcy - badgeSize / 2f),
        size = androidx.compose.ui.geometry.Size(badgeSize, badgeSize),
        cornerRadius = androidx.compose.ui.geometry.CornerRadius(badgeSize * 0.28f, badgeSize * 0.28f)
    )

    val lum = 0.299f * baseColor.red + 0.587f * baseColor.green + 0.114f * baseColor.blue
    val arrowInk = if (lum > 0.72f) Color(0xFF3E2723).copy(alpha = alpha) else baseColor.copy(alpha = alpha)
    val dx = arrow.dir.dx.toFloat()
    val dy = arrow.dir.dy.toFloat()
    val px = -dy
    val py = dx
    val arm = badgeSize * 0.24f
    val tip = Offset(hcx + dx * arm, hcy + dy * arm)
    val tail = Offset(hcx - dx * arm, hcy - dy * arm)
    val w1 = Offset(hcx + dx * (arm * 0.05f) + px * (arm * 0.85f), hcy + dy * (arm * 0.05f) + py * (arm * 0.85f))
    val w2 = Offset(hcx + dx * (arm * 0.05f) - px * (arm * 0.85f), hcy + dy * (arm * 0.05f) - py * (arm * 0.85f))
    val aStroke = max(1.4f, badgeSize * 0.15f)
    drawLine(arrowInk, tail, tip, strokeWidth = aStroke, cap = StrokeCap.Round)
    val chev = Path().apply {
        moveTo(w1.x, w1.y)
        lineTo(tip.x, tip.y)
        lineTo(w2.x, w2.y)
    }
    drawPath(chev, arrowInk, style = Stroke(aStroke, cap = StrokeCap.Round, join = StrokeJoin.Round))
}

private fun DrawScope.drawArrowHoldSightline(
    arrow: ArrowEntity,
    allArrows: List<ArrowEntity>,
    obstacles: List<ObstacleEntity>,
    cols: Int,
    rows: Int,
    ox: Float,
    oy: Float,
    cell: Float,
    accent: Color,
    frameTimeMs: Long
) {
    val head = arrow.cells.last()
    val dx = arrow.dir.dx
    val dy = arrow.dir.dy

    val arrowOcc = HashSet<Long>(allArrows.size * 6)
    for (other in allArrows) {
        if (other.id == arrow.id) continue
        for (c in other.cells) {
            arrowOcc.add((c[0].toLong() shl 32) or (c[1].toLong() and 0xFFFFFFFFL))
        }
    }
    val obsOcc = HashSet<Long>(obstacles.size)
    for (ob in obstacles) {
        obsOcc.add((ob.x.toLong() shl 32) or (ob.y.toLong() and 0xFFFFFFFFL))
    }

    var cx = head[0] + dx
    var cy = head[1] + dy
    var stopX = head[0].toFloat()
    var stopY = head[1].toFloat()
    var hitKind = "exit" // exit | arrow | obstacle

    while (cx in 0 until cols && cy in 0 until rows) {
        val key = (cx.toLong() shl 32) or (cy.toLong() and 0xFFFFFFFFL)
        if (key in obsOcc) {
            // Stop cleanly AT the obstacle tile — never reveal what the obstacle does!
            stopX = cx.toFloat()
            stopY = cy.toFloat()
            hitKind = "obstacle"
            break
        }
        if (key in arrowOcc) {
            stopX = cx.toFloat()
            stopY = cy.toFloat()
            hitKind = "arrow"
            break
        }
        stopX = cx.toFloat()
        stopY = cy.toFloat()
        cx += dx
        cy += dy
    }

    if (hitKind == "exit") {
        stopX += dx * 0.65f
        stopY += dy * 0.65f
    }

    val startPt = Offset(ox + (head[0] + 0.5f) * cell, oy + (head[1] + 0.5f) * cell)
    val endPt = Offset(ox + (stopX + 0.5f) * cell, oy + (stopY + 0.5f) * cell)
    val beamColor = when (hitKind) {
        "exit" -> Color(0xFF43A047)
        "obstacle" -> Color(0xFFFFB300)
        else -> Color(0xFFD32F2F)
    }
    val pulse = 0.72f + 0.28f * sin((frameTimeMs % 800L) / 800f * 2f * PI.toFloat())
    val phase = -((frameTimeMs % 900L) / 900f) * cell * 0.6f

    // Soft outer glow
    drawLine(
        color = beamColor.copy(alpha = 0.20f * pulse),
        start = startPt,
        end = endPt,
        strokeWidth = max(4f, cell * 0.24f),
        cap = StrokeCap.Round
    )
    // Crisp animated dashed center line
    drawLine(
        color = beamColor.copy(alpha = 0.88f * pulse),
        start = startPt,
        end = endPt,
        strokeWidth = max(2f, cell * 0.09f),
        cap = StrokeCap.Round,
        pathEffect = PathEffect.dashPathEffect(floatArrayOf(cell * 0.22f, cell * 0.16f), phase)
    )
    // Stop marker ring/dot
    drawCircle(
        color = beamColor.copy(alpha = 0.92f),
        radius = max(3.5f, cell * 0.16f),
        center = endPt
    )
    drawCircle(
        color = Color.White.copy(alpha = 0.85f),
        radius = max(1.5f, cell * 0.065f),
        center = endPt
    )
}


