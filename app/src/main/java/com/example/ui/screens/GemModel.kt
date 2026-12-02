package com.example.ui.screens

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** One flat side of the gem, in a box from 0 to 1, with its colour as 0xAARRGGBB. */
class GemFace(val xs: FloatArray, val ys: FloatArray, val color: Int)

/**
 * A clear cut diamond, drawn in code, that can be turned around its upright axis.
 * Eight sides, a flat top, a pointed bottom. Every side is see-through and lit from the top
 * left, so the sides that face the light flash while the gem turns.
 */
object GemModel {
    private const val SIDES = 8
    private const val TABLE = 0.56f
    private const val TOP = 0.42f
    private const val TIP = -0.95f
    private const val TILT = 0.28f

    private class Point(val x: Float, val y: Float, val z: Float)

    private fun mix(a: Int, b: Int, part: Float): Int = (a + (b - a) * part).toInt().coerceIn(0, 255)

    /** The faces of the gem turned by [angle] radians, the ones farthest away first. */
    fun faces(angle: Float, base: Int): List<GemFace> {
        val red = (base shr 16) and 255
        val green = (base shr 8) and 255
        val blue = base and 255
        val light = floatArrayOf(-0.40f, 0.70f, 0.60f)
        val lightLength = sqrt(light.sumOf { (it * it).toDouble() }).toFloat()

        fun girdle(k: Int) = Point(cos(angle + k * 2 * Math.PI.toFloat() / SIDES), 0f, sin(angle + k * 2 * Math.PI.toFloat() / SIDES))
        fun top(k: Int) = girdle(k).let { Point(it.x * TABLE, TOP, it.z * TABLE) }
        val tip = Point(0f, TIP, 0f)

        // Looking down on the gem a little
        fun view(p: Point): Triple<Float, Float, Float> {
            val y = p.y * cos(TILT) - p.z * sin(TILT)
            val z = p.y * sin(TILT) + p.z * cos(TILT)
            return Triple(0.5f + 0.46f * p.x, 0.5f - 0.46f * (y + 0.18f), z)
        }

        val result = ArrayList<Pair<Float, GemFace>>()
        fun add(points: List<Point>) {
            // The side's direction from two edges, turned outward from the middle of the gem
            val a = points[0]
            val b = points[1]
            val c = points[2]
            var nx = (b.y - a.y) * (c.z - a.z) - (b.z - a.z) * (c.y - a.y)
            var ny = (b.z - a.z) * (c.x - a.x) - (b.x - a.x) * (c.z - a.z)
            var nz = (b.x - a.x) * (c.y - a.y) - (b.y - a.y) * (c.x - a.x)
            val length = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-6f)
            nx /= length; ny /= length; nz /= length
            val mx = points.sumOf { it.x.toDouble() }.toFloat() / points.size
            val my = points.sumOf { it.y.toDouble() }.toFloat() / points.size - (-0.2f)
            val mz = points.sumOf { it.z.toDouble() }.toFloat() / points.size
            if (nx * mx + ny * my + nz * mz < 0f) { nx = -nx; ny = -ny; nz = -nz }
            val lit = (nx * light[0] + ny * light[1] + nz * light[2]) / lightLength
            val body = 0.62f + 0.62f * max(0f, lit)
            val flash = max(0f, lit).pow(4) * 0.85f
            val r = mix((red * body).toInt().coerceAtMost(255), 255, flash)
            val g = mix((green * body).toInt().coerceAtMost(255), 255, flash)
            val bl = mix((blue * body).toInt().coerceAtMost(255), 255, flash)
            val seen = points.map { view(it) }
            val depth = seen.sumOf { it.third.toDouble() }.toFloat() / seen.size
            result.add(
                depth to GemFace(
                    FloatArray(seen.size) { seen[it].first },
                    FloatArray(seen.size) { seen[it].second },
                    (0xBC shl 24) or (r shl 16) or (g shl 8) or bl
                )
            )
        }
        for (k in 0 until SIDES) {
            val next = (k + 1) % SIDES
            add(listOf(girdle(k), girdle(next), top(next), top(k)))
            add(listOf(girdle(k), girdle(next), tip))
        }
        add((0 until SIDES).map { top(it) })
        return result.sortedBy { it.first }.map { it.second }
    }

    /** A picture of the gem, for places that cannot show it turning. */
    fun bitmap(base: Int, size: Int, angle: Float = 0.4f): Bitmap {
        val bitmap = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        val edge = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = size * 0.012f
            color = 0xAAFFFFFF.toInt()
            strokeJoin = Paint.Join.ROUND
        }
        faces(angle, base).forEach { face ->
            val path = Path()
            face.xs.indices.forEach { i ->
                val x = face.xs[i] * size
                val y = face.ys[i] * size
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
            path.close()
            fill.color = face.color
            canvas.drawPath(path, fill)
            canvas.drawPath(path, edge)
        }
        return bitmap
    }

    /** Nothing else is needed from the maths; kept so the sides never leave the picture. */
    internal fun clamp(value: Float) = min(1f, max(0f, value))
}
