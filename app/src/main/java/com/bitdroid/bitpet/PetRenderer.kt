package com.bitdroid.bitpet

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF

/**
 * Draws every pet procedurally on a 100x100 grid. No image assets.
 */
object PetRenderer {

    private class Pal(
        val body: Int, val belly: Int, val inner: Int, val line: Int,
        val eye: Int = 0xFF2A2230.toInt(), val extra: Int = 0, val extra2: Int = 0,
    )

    private fun c(hex: Long) = hex.toInt()

    private fun pal(sp: Species, coat: Coat): Pal = when (sp) {
        Species.CAT -> when (coat) {
            Coat.ORANGE -> Pal(c(0xFFF4A261), c(0xFFFFE3C2), c(0xFFF7B5C0), c(0xFF5A3A22), extra = c(0xFFD9782F))
            Coat.BLACK -> Pal(c(0xFF2E2B36), c(0xFF4A4656), c(0xFFE890A8), c(0xFF0E0C12), eye = c(0xFFF2C94C))
            Coat.GRAY -> Pal(c(0xFFA3A9B3), c(0xFFE1E4E8), c(0xFFF4B6C2), c(0xFF3E434B), extra = c(0xFF7E848E))
            Coat.WHITE -> Pal(c(0xFFF8F6F2), c(0xFFFFFFFF), c(0xFFF7B5C0), c(0xFF8C8478), eye = c(0xFF3A7BD5))
            Coat.CALICO -> Pal(c(0xFFFBF6EE), c(0xFFFFFFFF), c(0xFFF7B5C0), c(0xFF6B5844), extra = c(0xFFF4A261), extra2 = c(0xFF2E2B36))
        }
        Species.VEE -> Pal(c(0xFF7B5CC4), c(0xFFCDB9F2), c(0xFFFF8FC1), c(0xFF2E1F55), eye = c(0xFF2E1F55), extra = c(0xFFFF7EB6), extra2 = c(0xFF3FD0C9))
        Species.FOX -> Pal(c(0xFFF08A3C), c(0xFFFFF4E8), c(0xFFFFD2B0), c(0xFF5C2E10), extra = c(0xFF3A2418))
        Species.BUNNY -> Pal(c(0xFFF3ECE6), c(0xFFFFFFFF), c(0xFFF9B3C6), c(0xFF7D6A60))
        Species.PUPPY -> Pal(c(0xFFD9A066), c(0xFFF6E1C3), c(0xFFF39BAF), c(0xFF4D3017), extra = c(0xFF8B5A2B))
        Species.AXOLOTL -> Pal(c(0xFFF9AFCB), c(0xFFFFD9E8), c(0xFFE5649A), c(0xFF7A2E4E))
        Species.GHOST -> Pal(c(0xFFF4F2FF), c(0xFFFFFFFF), c(0xFFFFB3D1), c(0xFF6E6A90))
        Species.DRAGON -> Pal(c(0xFF63C27A), c(0xFFF6E27A), c(0xFF3E9A5A), c(0xFF1F4F2C), extra = c(0xFFF3E6C8))
        Species.BLOB -> Pal(c(0xFF5ED1C4), c(0xFFB8F2EA), c(0xFFFF9FC0), c(0xFF1E6B63))
    }

    private val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val stroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFakeBoldText = true; textAlign = Paint.Align.CENTER }

    private const val LW = 1.8f

    fun render(
        species: Species, coat: Coat, mood: Mood, sizePx: Int,
        frame: Int = 0, poops: Int = 0, dirty: Boolean = false, fx: Int = Color.WHITE,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val cv = Canvas(bmp)
        cv.scale(sizePx / 100f, sizePx / 100f)
        draw(cv, species, coat, mood, frame, poops, dirty, fx)
        return bmp
    }

    fun draw(cv: Canvas, sp: Species, coat: Coat, mood: Mood, frame: Int, poops: Int, dirty: Boolean, fx: Int) {
        val p = pal(sp, coat)

        // ground shadow
        fill.color = Color.argb(if (sp == Species.GHOST) 30 else 45, 0, 0, 0)
        cv.drawOval(RectF(28f, 84f, 72f, 92f), fill)

        drawPoops(cv, poops)

        if (mood == Mood.GONE) {
            drawBowl(cv, 50f, 84f, p.line, empty = true)
            text.color = fx; text.textSize = 22f
            cv.drawText("?", 50f, 60f, text)
            return
        }

        val bob = when {
            mood == Mood.SLEEPING -> if (frame % 2 == 0) 0f else 0.8f
            sp == Species.GHOST -> if (frame % 2 == 0) -3f else -6f
            else -> if (frame % 2 == 0) 0f else -1.6f
        }
        cv.save()
        cv.translate(0f, bob)

        when (sp) {
            Species.GHOST -> drawGhost(cv, p)
            Species.BLOB -> drawBlob(cv, p)
            else -> {
                drawTail(cv, sp, p, frame)
                if (sp == Species.DRAGON) drawWings(cv, p)
                drawBody(cv, sp, p)
                drawEarsBehind(cv, sp, p)
                circle(cv, 50f, 44f, 22f, p.body, p.line)
                drawHeadDetail(cv, sp, coat, p)
            }
        }

        val fy = if (sp == Species.BLOB) 58f else 46f
        drawFace(cv, sp, p, mood, fy)
        if (sp == Species.PUPPY) drawPuppyEars(cv, p)
        if (sp == Species.VEE) drawCollar(cv)

        cv.restore()

        drawFx(cv, sp, mood, fx, frame, fy + bob)
        if (dirty) drawStink(cv, frame)
    }

    // ---------- helpers ----------

    private fun shape(cv: Canvas, path: Path, color: Int, line: Int, w: Float = LW) {
        fill.color = color; cv.drawPath(path, fill)
        stroke.color = line; stroke.strokeWidth = w; cv.drawPath(path, stroke)
    }

    private fun circle(cv: Canvas, x: Float, y: Float, r: Float, color: Int, line: Int) {
        fill.color = color; cv.drawCircle(x, y, r, fill)
        stroke.color = line; stroke.strokeWidth = LW; cv.drawCircle(x, y, r, stroke)
    }

    private fun oval(cv: Canvas, cx: Float, cy: Float, rx: Float, ry: Float, color: Int, line: Int?, rot: Float = 0f) {
        cv.save(); cv.rotate(rot, cx, cy)
        val r = RectF(cx - rx, cy - ry, cx + rx, cy + ry)
        fill.color = color; cv.drawOval(r, fill)
        if (line != null) { stroke.color = line; stroke.strokeWidth = LW; cv.drawOval(r, stroke) }
        cv.restore()
    }

    private fun tri(cv: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float, color: Int, line: Int?) {
        val path = Path().apply { moveTo(x1, y1); lineTo(x2, y2); lineTo(x3, y3); close() }
        if (line != null) shape(cv, path, color, line) else { fill.color = color; cv.drawPath(path, fill) }
    }

    private fun line(cv: Canvas, x1: Float, y1: Float, x2: Float, y2: Float, color: Int, w: Float = LW) {
        stroke.color = color; stroke.strokeWidth = w; cv.drawLine(x1, y1, x2, y2, stroke)
    }

    private fun heart(cv: Canvas, cx: Float, cy: Float, s: Float, color: Int) {
        val h = Path().apply {
            moveTo(cx, cy + s * 0.9f)
            cubicTo(cx - s * 1.6f, cy - s * 0.2f, cx - s * 0.6f, cy - s * 1.4f, cx, cy - s * 0.45f)
            cubicTo(cx + s * 0.6f, cy - s * 1.4f, cx + s * 1.6f, cy - s * 0.2f, cx, cy + s * 0.9f)
            close()
        }
        fill.color = color; cv.drawPath(h, fill)
    }

    // ---------- body parts ----------

    private fun drawBody(cv: Canvas, sp: Species, p: Pal) {
        oval(cv, 50f, 70f, 20f, 16f, p.body, p.line)
        oval(cv, 50f, 73f, 11f, 10f, p.belly, null)
        if (sp == Species.DRAGON) {
            for (i in 0..2) line(cv, 43f, 67f + i * 4f, 57f, 67f + i * 4f, c(0xFFD9C25A), 1.2f)
        }
        oval(cv, 41f, 85f, 6f, 3.6f, p.body, p.line)
        oval(cv, 59f, 85f, 6f, 3.6f, p.body, p.line)
    }

    private fun drawTail(cv: Canvas, sp: Species, p: Pal, frame: Int) {
        val wag = if (frame % 2 == 0) 0f else 4f
        when (sp) {
            Species.CAT, Species.VEE -> {
                val t = Path().apply { moveTo(66f, 78f); cubicTo(84f, 78f, 88f, 58f, 78f + wag * 0.5f, 50f) }
                stroke.color = p.line; stroke.strokeWidth = 8f; cv.drawPath(t, stroke)
                stroke.color = p.body; stroke.strokeWidth = 5f; cv.drawPath(t, stroke)
                if (sp == Species.VEE) circle(cv, 78f + wag * 0.5f, 50f, 2.6f, p.extra, p.line)
            }
            Species.FOX -> {
                oval(cv, 74f, 66f, 10f, 17f, p.body, p.line, 35f + wag)
                oval(cv, 81f, 55f, 5f, 6f, p.belly, null, 35f + wag)
            }
            Species.BUNNY -> circle(cv, 70f, 76f, 5.5f, p.belly, p.line)
            Species.PUPPY -> {
                val t = Path().apply { moveTo(66f, 72f); quadTo(76f, 70f, 78f + wag, 58f) }
                stroke.color = p.line; stroke.strokeWidth = 6.5f; cv.drawPath(t, stroke)
                stroke.color = p.body; stroke.strokeWidth = 3.8f; cv.drawPath(t, stroke)
            }
            Species.AXOLOTL -> {
                val t = Path().apply { moveTo(64f, 70f); quadTo(82f, 60f + wag, 90f, 66f + wag); quadTo(80f, 80f, 64f, 80f); close() }
                shape(cv, t, p.inner, p.line)
            }
            Species.DRAGON -> {
                val t = Path().apply { moveTo(66f, 78f); quadTo(80f, 86f, 88f, 76f + wag) }
                stroke.color = p.line; stroke.strokeWidth = 8f; cv.drawPath(t, stroke)
                stroke.color = p.body; stroke.strokeWidth = 5f; cv.drawPath(t, stroke)
                tri(cv, 85f, 77f + wag, 93f, 70f + wag, 92f, 80f + wag, p.inner, p.line)
            }
            else -> {}
        }
    }

    private fun drawWings(cv: Canvas, p: Pal) {
        val l = Path().apply { moveTo(36f, 64f); lineTo(16f, 50f); lineTo(21f, 60f); lineTo(14f, 64f); lineTo(32f, 74f); close() }
        val r = Path().apply { moveTo(64f, 64f); lineTo(84f, 50f); lineTo(79f, 60f); lineTo(86f, 64f); lineTo(68f, 74f); close() }
        shape(cv, l, p.inner, p.line); shape(cv, r, p.inner, p.line)
    }

    private fun drawEarsBehind(cv: Canvas, sp: Species, p: Pal) {
        when (sp) {
            Species.CAT, Species.VEE -> {
                tri(cv, 30f, 38f, 33f, 17f, 46f, 26f, p.body, p.line)
                tri(cv, 70f, 38f, 67f, 17f, 54f, 26f, p.body, p.line)
                tri(cv, 33f, 33f, 35f, 22f, 42f, 28f, p.inner, null)
                tri(cv, 67f, 33f, 65f, 22f, 58f, 28f, p.inner, null)
            }
            Species.FOX -> {
                tri(cv, 29f, 40f, 30f, 13f, 47f, 26f, p.body, p.line)
                tri(cv, 71f, 40f, 70f, 13f, 53f, 26f, p.body, p.line)
                tri(cv, 30f, 20f, 30.5f, 13.5f, 36f, 18f, p.extra, null)
                tri(cv, 70f, 20f, 69.5f, 13.5f, 64f, 18f, p.extra, null)
                tri(cv, 33f, 34f, 33f, 22f, 42f, 29f, p.inner, null)
                tri(cv, 67f, 34f, 67f, 22f, 58f, 29f, p.inner, null)
            }
            Species.BUNNY -> {
                oval(cv, 40f, 16f, 5.5f, 15f, p.body, p.line, -10f)
                oval(cv, 60f, 16f, 5.5f, 15f, p.body, p.line, 10f)
                oval(cv, 40f, 17f, 2.6f, 10f, p.inner, null, -10f)
                oval(cv, 60f, 17f, 2.6f, 10f, p.inner, null, 10f)
            }
            Species.AXOLOTL -> {
                for ((i, y) in listOf(34f, 43f, 52f).withIndex()) {
                    val rot = (i - 1) * 25f
                    oval(cv, 26f, y, 7f, 3f, p.inner, p.line, -rot)
                    oval(cv, 74f, y, 7f, 3f, p.inner, p.line, rot)
                }
            }
            Species.DRAGON -> {
                tri(cv, 37f, 27f, 38f, 12f, 45f, 24f, p.extra, p.line)
                tri(cv, 63f, 27f, 62f, 12f, 55f, 24f, p.extra, p.line)
                tri(cv, 28f, 42f, 20f, 34f, 30f, 36f, p.inner, p.line)
                tri(cv, 72f, 42f, 80f, 34f, 70f, 36f, p.inner, p.line)
            }
            else -> {}
        }
    }

    private fun drawHeadDetail(cv: Canvas, sp: Species, coat: Coat, p: Pal) {
        val head = Path().apply { addCircle(50f, 44f, 22f - LW / 2f, Path.Direction.CW) }
        when {
            sp == Species.CAT && coat == Coat.ORANGE -> {
                line(cv, 45f, 24f, 46f, 30f, p.extra, 1.8f)
                line(cv, 50f, 23f, 50f, 30f, p.extra, 1.8f)
                line(cv, 55f, 24f, 54f, 30f, p.extra, 1.8f)
            }
            sp == Species.CAT && coat == Coat.GRAY -> {
                line(cv, 47f, 24f, 47.5f, 29f, p.extra, 1.6f)
                line(cv, 53f, 24f, 52.5f, 29f, p.extra, 1.6f)
            }
            sp == Species.CAT && coat == Coat.CALICO -> {
                cv.save(); cv.clipPath(head)
                fill.color = p.extra; cv.drawCircle(37f, 30f, 10f, fill)
                fill.color = p.extra2; cv.drawCircle(65f, 34f, 8f, fill)
                cv.restore()
                stroke.color = p.line; stroke.strokeWidth = LW; cv.drawCircle(50f, 44f, 22f, stroke)
            }
            sp == Species.VEE -> {
                val pink = Path().apply { moveTo(40f, 23f); quadTo(36f, 31f, 42f, 36f); quadTo(42f, 28f, 46f, 23f); close() }
                val teal = Path().apply { moveTo(58f, 23f); quadTo(63f, 30f, 58f, 35f); quadTo(57f, 28f, 54f, 23f); close() }
                fill.color = p.extra; cv.drawPath(pink, fill)
                fill.color = p.extra2; cv.drawPath(teal, fill)
            }
            sp == Species.FOX || sp == Species.PUPPY -> {
                oval(cv, 50f, 54f, 11f, 7f, p.belly, null)
            }
        }
    }

    private fun drawPuppyEars(cv: Canvas, p: Pal) {
        oval(cv, 29f, 44f, 6f, 13f, p.extra, p.line, 18f)
        oval(cv, 71f, 44f, 6f, 13f, p.extra, p.line, -18f)
    }

    private fun drawGhost(cv: Canvas, p: Pal) {
        val g = Path().apply {
            moveTo(27f, 52f)
            cubicTo(27f, 18f, 73f, 18f, 73f, 52f)
            lineTo(73f, 80f)
            quadTo(69f, 86f, 65f, 80f); quadTo(61f, 86f, 57f, 80f); quadTo(53f, 86f, 50f, 80f)
            quadTo(47f, 86f, 43f, 80f); quadTo(39f, 86f, 35f, 80f); quadTo(31f, 86f, 27f, 80f)
            close()
        }
        shape(cv, g, Color.argb(235, Color.red(p.body), Color.green(p.body), Color.blue(p.body)), p.line)
        oval(cv, 25f, 62f, 3.5f, 6f, p.body, p.line, 30f)
        oval(cv, 75f, 62f, 3.5f, 6f, p.body, p.line, -30f)
    }

    private fun drawBlob(cv: Canvas, p: Pal) {
        val b = Path().apply {
            moveTo(22f, 86f)
            cubicTo(20f, 52f, 36f, 32f, 50f, 32f)
            cubicTo(64f, 32f, 80f, 52f, 78f, 86f)
            close()
        }
        shape(cv, b, Color.argb(230, Color.red(p.body), Color.green(p.body), Color.blue(p.body)), p.line)
        oval(cv, 37f, 46f, 4f, 7f, Color.argb(150, 255, 255, 255), null, 25f)
        circle(cv, 31f, 58f, 1.5f, Color.argb(150, 255, 255, 255), Color.TRANSPARENT)
    }

    private fun drawCollar(cv: Canvas) {
        val band = Path().apply { moveTo(35f, 63f); quadTo(50f, 69f, 65f, 63f) }
        stroke.color = c(0xFF2A2235); stroke.strokeWidth = 3f; cv.drawPath(band, stroke)
        circle(cv, 50f, 68.5f, 3.6f, c(0xFFE0A86A), c(0xFF6B4320))
        fill.color = c(0xFF5A3418)
        cv.drawCircle(48.8f, 67.6f, 0.7f, fill); cv.drawCircle(51.3f, 69.2f, 0.7f, fill); cv.drawCircle(51f, 67.2f, 0.6f, fill)
    }

    // ---------- face ----------

    private fun drawFace(cv: Canvas, sp: Species, p: Pal, mood: Mood, fy: Float) {
        val lx = 41f; val rx = 59f
        val eyeLine = if (sp == Species.CAT && p.body == c(0xFF2E2B36)) c(0xFFEDE7F6) else p.line

        // blush
        val blushA = if (mood == Mood.LOVED || mood == Mood.EATING) 150 else 85
        fill.color = Color.argb(blushA, 255, 120, 150)
        cv.drawOval(RectF(32f, fy + 5f, 38f, fy + 8.5f), fill)
        cv.drawOval(RectF(62f, fy + 5f, 68f, fy + 8.5f), fill)

        if (mood == Mood.SICK) {
            fill.color = Color.argb(70, 120, 200, 80)
            cv.drawOval(RectF(34f, fy - 6f, 66f, fy + 12f), fill)
        }

        stroke.color = eyeLine; stroke.strokeWidth = 2f
        when (mood) {
            Mood.HAPPY -> { openEye(cv, lx, fy, p); openEye(cv, rx, fy, p) }
            Mood.LOVED, Mood.EATING -> { happyEye(cv, lx, fy); happyEye(cv, rx, fy) }
            Mood.SLEEPING -> { closedEye(cv, lx, fy); closedEye(cv, rx, fy) }
            Mood.SAD -> {
                openEye(cv, lx, fy + 0.5f, p, 0.85f); openEye(cv, rx, fy + 0.5f, p, 0.85f)
                stroke.color = eyeLine; stroke.strokeWidth = 1.6f
                cv.drawLine(lx - 4f, fy - 5f, lx + 3f, fy - 7.5f, stroke)
                cv.drawLine(rx + 4f, fy - 5f, rx - 3f, fy - 7.5f, stroke)
            }
            Mood.SICK -> {
                stroke.strokeWidth = 1.8f
                swirl(cv, lx, fy); swirl(cv, rx, fy)
            }
            Mood.GRUMPY -> {
                stroke.strokeWidth = 2f
                cv.drawLine(lx - 3.5f, fy, lx + 3.5f, fy, stroke)
                cv.drawLine(rx - 3.5f, fy, rx + 3.5f, fy, stroke)
                stroke.strokeWidth = 1.6f
                cv.drawLine(lx - 4f, fy - 6.5f, lx + 3f, fy - 4.5f, stroke)
                cv.drawLine(rx + 4f, fy - 6.5f, rx - 3f, fy - 4.5f, stroke)
            }
            Mood.GONE -> {}
        }

        // nose
        val my = fy + 7f
        when (sp) {
            Species.CAT, Species.VEE, Species.BUNNY -> tri(cv, 48.6f, my - 2.2f, 51.4f, my - 2.2f, 50f, my - 0.6f, p.inner, null)
            Species.FOX, Species.PUPPY -> oval(cv, 50f, my - 2f, 2.2f, 1.6f, c(0xFF2A2230), null)
            Species.DRAGON -> { fill.color = p.line; cv.drawCircle(47.5f, my - 2f, 0.7f, fill); cv.drawCircle(52.5f, my - 2f, 0.7f, fill) }
            else -> {}
        }

        // mouth
        stroke.color = eyeLine; stroke.strokeWidth = 1.5f
        when (mood) {
            Mood.SAD, Mood.SICK -> cv.drawPath(Path().apply { moveTo(46f, my + 2.5f); quadTo(50f, my - 0.5f, 54f, my + 2.5f) }, stroke)
            Mood.GRUMPY -> cv.drawLine(47f, my + 1.5f, 53f, my + 1.5f, stroke)
            Mood.EATING -> {
                oval(cv, 50f, my + 1.5f, 3f, 2.6f, c(0xFF4A1F2A), null)
                oval(cv, 50f, my + 2.6f, 1.8f, 1.1f, c(0xFFFF8FA3), null)
            }
            Mood.SLEEPING -> oval(cv, 50f, my + 1.2f, 1.3f, 1.1f, Color.TRANSPARENT, eyeLine)
            else -> {
                if (sp == Species.CAT || sp == Species.VEE || sp == Species.BUNNY || sp == Species.FOX) {
                    cv.drawPath(Path().apply {
                        moveTo(46.5f, my); quadTo(48.3f, my + 2f, 50f, my)
                        quadTo(51.7f, my + 2f, 53.5f, my)
                    }, stroke)
                } else {
                    cv.drawPath(Path().apply { moveTo(45f, my); quadTo(50f, my + 4.5f, 55f, my) }, stroke)
                    if (sp == Species.PUPPY && mood == Mood.LOVED) oval(cv, 50f, my + 3f, 2f, 2.4f, c(0xFFFF8FA3), null)
                }
            }
        }

        // whiskers
        if (sp == Species.CAT || sp == Species.VEE || sp == Species.FOX) {
            stroke.color = Color.argb(140, Color.red(eyeLine), Color.green(eyeLine), Color.blue(eyeLine)); stroke.strokeWidth = 0.9f
            cv.drawLine(36f, my - 1f, 27f, my - 3f, stroke); cv.drawLine(36f, my + 1f, 27f, my + 2f, stroke)
            cv.drawLine(64f, my - 1f, 73f, my - 3f, stroke); cv.drawLine(64f, my + 1f, 73f, my + 2f, stroke)
        }
    }

    private fun openEye(cv: Canvas, x: Float, y: Float, p: Pal, s: Float = 1f) {
        fill.color = p.eye
        cv.drawOval(RectF(x - 3.2f * s, y - 4f * s, x + 3.2f * s, y + 4f * s), fill)
        fill.color = Color.WHITE
        cv.drawCircle(x + 1f * s, y - 1.4f * s, 1.2f * s, fill)
    }

    private fun happyEye(cv: Canvas, x: Float, y: Float) {
        cv.drawPath(Path().apply { moveTo(x - 3.5f, y + 1.5f); quadTo(x, y - 4f, x + 3.5f, y + 1.5f) }, stroke)
    }

    private fun closedEye(cv: Canvas, x: Float, y: Float) {
        cv.drawPath(Path().apply { moveTo(x - 3.5f, y); quadTo(x, y + 3.2f, x + 3.5f, y) }, stroke)
    }

    private fun swirl(cv: Canvas, x: Float, y: Float) {
        cv.drawPath(Path().apply {
            moveTo(x, y); quadTo(x + 2f, y - 2f, x + 3f, y); quadTo(x + 2f, y + 3.5f, x - 1f, y + 3f)
            quadTo(x - 4f, y + 1f, x - 3f, y - 2f); quadTo(x, y - 5f, x + 3.5f, y - 3f)
        }, stroke)
    }

    // ---------- fx ----------

    private fun drawFx(cv: Canvas, sp: Species, mood: Mood, fx: Int, frame: Int, fy: Float) {
        when (mood) {
            Mood.SLEEPING -> {
                text.color = fx
                val up = if (frame % 2 == 0) 0f else -2f
                text.textSize = 8f; cv.drawText("z", 72f, 26f + up, text)
                text.textSize = 12f; cv.drawText("Z", 81f, 16f + up, text)
            }
            Mood.LOVED -> {
                val up = if (frame % 2 == 0) 0f else -2f
                heart(cv, 77f, 22f + up, 4.5f, c(0xFFFF5C8A))
                heart(cv, 22f, 28f - up, 3.2f, c(0xFFFF8FB0))
            }
            Mood.SAD -> {
                val path = Path().apply { moveTo(37f, fy + 4f); quadTo(34.5f, fy + 9f, 37f, fy + 10f); quadTo(39.5f, fy + 9f, 37f, fy + 4f); close() }
                fill.color = c(0xFF6EC1FF); cv.drawPath(path, fill)
            }
            Mood.SICK -> {
                line(cv, 56f, fy + 9f, 69f, fy + 5f, Color.WHITE, 2.4f)
                fill.color = c(0xFFFF4D4D); cv.drawCircle(56.5f, fy + 9f, 1.8f, fill)
                val sweat = Path().apply { moveTo(70f, 28f); quadTo(67.5f, 33f, 70f, 34f); quadTo(72.5f, 33f, 70f, 28f); close() }
                fill.color = c(0xFF6EC1FF); cv.drawPath(sweat, fill)
            }
            Mood.GRUMPY -> {
                val red = c(0xFFFF4D4D)
                stroke.color = red; stroke.strokeWidth = 1.8f
                val x = 72f; val y = 24f
                cv.drawLine(x - 4f, y - 1.5f, x - 1.5f, y - 1.5f, stroke); cv.drawLine(x - 1.5f, y - 1.5f, x - 1.5f, y - 4f, stroke)
                cv.drawLine(x + 4f, y - 1.5f, x + 1.5f, y - 1.5f, stroke); cv.drawLine(x + 1.5f, y - 1.5f, x + 1.5f, y - 4f, stroke)
                cv.drawLine(x - 4f, y + 1.5f, x - 1.5f, y + 1.5f, stroke); cv.drawLine(x - 1.5f, y + 1.5f, x - 1.5f, y + 4f, stroke)
                cv.drawLine(x + 4f, y + 1.5f, x + 1.5f, y + 1.5f, stroke); cv.drawLine(x + 1.5f, y + 1.5f, x + 1.5f, y + 4f, stroke)
            }
            Mood.EATING -> drawBowl(cv, 78f, 86f, c(0xFF5A3A22), empty = false)
            else -> {}
        }
    }

    private fun drawBowl(cv: Canvas, x: Float, y: Float, line: Int, empty: Boolean) {
        if (!empty) {
            fill.color = c(0xFFB5763A)
            for (i in -2..2) cv.drawCircle(x + i * 2.2f, y - 4.5f - (if (i % 2 == 0) 0.8f else 0f), 1.7f, fill)
        }
        val bowl = Path().apply {
            moveTo(x - 8f, y - 4f); lineTo(x + 8f, y - 4f); quadTo(x + 7f, y + 3f, x, y + 3f); quadTo(x - 7f, y + 3f, x - 8f, y - 4f); close()
        }
        shape(cv, bowl, c(0xFFE0566F), line, 1.4f)
    }

    private fun drawPoops(cv: Canvas, n: Int) {
        val spots = listOf(15f to 88f, 85f to 88f, 22f to 95f, 78f to 95f, 50f to 96f)
        for (i in 0 until minOf(n, spots.size)) {
            val (x, y) = spots[i]
            val brown = c(0xFF7A5230); val line = c(0xFF3E2814)
            oval(cv, x, y, 5.5f, 2.4f, brown, line)
            oval(cv, x, y - 2.6f, 4f, 2.1f, brown, line)
            oval(cv, x, y - 4.8f, 2.4f, 1.7f, brown, line)
        }
    }

    private fun drawStink(cv: Canvas, frame: Int) {
        stroke.color = c(0xFF8DB255); stroke.strokeWidth = 1.5f
        val o = if (frame % 2 == 0) 0f else 1.5f
        for (x in listOf(22f, 78f)) {
            cv.drawPath(Path().apply {
                moveTo(x, 40f - o); quadTo(x - 3f, 36f - o, x, 32f - o); quadTo(x + 3f, 28f - o, x, 24f - o)
            }, stroke)
        }
    }
}
