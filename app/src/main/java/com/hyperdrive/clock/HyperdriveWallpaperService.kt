package com.hyperdrive.clock

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.text.format.DateFormat
import android.view.SurfaceHolder
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * Native wallpaper renderer kept in visual parity with index.html's main dial.
 * Every major layer in draw() is mirrored here so the wallpaper is the same
 * HYPERDRIVE reactor, not a simplified alternate illustration.
 */
class HyperdriveWallpaperService : WallpaperService() {
    private data class Star(val x: Float, val y: Float, val radius: Float, val alpha: Float, val phase: Float)

    override fun onCreateEngine(): Engine = ReactorEngine()

    private inner class ReactorEngine : Engine() {
        private val handler = Handler(Looper.getMainLooper())
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
            textAlign = Paint.Align.CENTER
        }
        private var visibleNow = false
        private var widthPx = 1
        private var heightPx = 1
        private var frame = 0L
        private val stars = Array(105) { i ->
            val x = ((i * 97 + 31) % 997) / 997f
            val y = ((i * 193 + 71) % 991) / 991f
            val radius = .25f + ((i * 13) % 14) / 10f
            val alpha = .15f + ((i * 17) % 65) / 100f
            val phase = (i * 2.399963).toFloat()
            Star(x, y, radius, alpha, phase)
        }

        private val drawRunner = object : Runnable {
            override fun run() {
                drawFrame()
                if (visibleNow) handler.postDelayed(this, 33L)
            }
        }

        override fun onVisibilityChanged(visible: Boolean) {
            visibleNow = visible
            handler.removeCallbacks(drawRunner)
            if (visible) handler.post(drawRunner)
        }

        override fun onSurfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            super.onSurfaceChanged(holder, format, width, height)
            widthPx = width.coerceAtLeast(1)
            heightPx = height.coerceAtLeast(1)
            drawFrame()
        }

        override fun onSurfaceDestroyed(holder: SurfaceHolder) {
            visibleNow = false
            handler.removeCallbacks(drawRunner)
            super.onSurfaceDestroyed(holder)
        }

        override fun onDestroy() {
            visibleNow = false
            handler.removeCallbacks(drawRunner)
            super.onDestroy()
        }

        private fun drawFrame() {
            val holder = surfaceHolder
            var canvas: Canvas? = null
            try {
                canvas = holder.lockCanvas()
                if (canvas != null) render(canvas)
            } catch (_: Exception) {
                // The launcher may temporarily revoke the surface while switching pages.
            } finally {
                if (canvas != null) {
                    try { holder.unlockCanvasAndPost(canvas) } catch (_: Exception) { }
                }
            }
        }

        private fun hsv(h: Float, s: Float = .88f, v: Float = 1f): Int =
            Color.HSVToColor(floatArrayOf((h % 360f + 360f) % 360f, s, v))

        private fun arc(canvas: Canvas, cx: Float, cy: Float, radius: Float, start: Float,
                        sweep: Float, width: Float, color: Int, glow: Float = 0f) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = width
            paint.color = color
            if (glow > 0f) paint.setShadowLayer(glow, 0f, 0f, color) else paint.clearShadowLayer()
            val r = RectF(cx - radius, cy - radius, cx + radius, cy + radius)
            canvas.drawArc(r, start, sweep, false, paint)
            paint.clearShadowLayer()
        }

        private fun line(canvas: Canvas, x1: Float, y1: Float, x2: Float, y2: Float,
                         width: Float, color: Int, glow: Float = 0f) {
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = width
            paint.color = color
            if (glow > 0f) paint.setShadowLayer(glow, 0f, 0f, color) else paint.clearShadowLayer()
            canvas.drawLine(x1, y1, x2, y2, paint)
            paint.clearShadowLayer()
        }

        private fun render(canvas: Canvas) {
            val w = canvas.width.toFloat()
            val h = canvas.height.toFloat()
            val now = System.currentTimeMillis()
            val elapsed = SystemClock.uptimeMillis()
            val date = Date(now)
            val cal = Calendar.getInstance()
            val hour = cal.get(Calendar.HOUR_OF_DAY)
            val minute = cal.get(Calendar.MINUTE)
            val second = cal.get(Calendar.SECOND)
            val millis = cal.get(Calendar.MILLISECOND)
            val prefs = getSharedPreferences("hyperdrive_wallpaper_prefs", MODE_PRIVATE)
            val wallpaperTheme = prefs.getString("theme", "default") ?: "default"
            val reactorTheme = prefs.getString("reactor_theme", "default") ?: "default"
            val engineEffect = prefs.getString("engine_effect", "ion") ?: "ion"
            val backgroundChoice = prefs.getString("background", "deep") ?: "deep"
            val orbitSpeed = prefs.getFloat("orbit_speed", 2.25f).coerceIn(1.2f, 4.5f)
            val accentHex = prefs.getString("accent", "#59eaff") ?: "#59eaff"
            val accent = try { Color.parseColor(accentHex) } catch (_: Exception) { Color.rgb(89, 234, 255) }

            // Theme collection changes the overall palette while retaining the live time-of-day mood.
            val galleryShift = when (wallpaperTheme) {
                "nebula" -> 52f
                "solar" -> -178f
                "aurora" -> -68f
                "ice" -> -20f
                "crimson" -> 132f
                "ocean" -> -42f
                "violet" -> 72f
                "eclipse" -> 248f
                "supernova" -> 168f
                "emerald" -> -92f
                "rose" -> 292f
                else -> 0f
            }
            val reactorThemeShift = when (reactorTheme) {
                "violet" -> 48f
                "sunrise" -> 112f
                "emerald" -> 205f
                "ice" -> -12f
                else -> 0f
            }
            val themeShift = galleryShift + reactorThemeShift
            val themeSaturation = when (wallpaperTheme) {
                "nebula", "aurora", "violet", "emerald", "rose" -> 1.12f
                "solar", "crimson", "supernova" -> 1.18f
                "ice", "ocean" -> .96f
                "eclipse" -> .82f
                else -> 1f
            }
            val hourMood = arrayOf(0f to 226f, 5f to 38f, 9f to 188f, 16f to 205f,
                19f to 282f, 22f to 235f, 24f to 226f)
            val localHour = hour + minute / 60f
            var moodHue = 226f
            for (i in 0 until hourMood.size - 1) {
                if (localHour >= hourMood[i].first && localHour <= hourMood[i + 1].first) {
                    val t = (localHour - hourMood[i].first) /
                        (hourMood[i + 1].first - hourMood[i].first)
                    moodHue = hourMood[i].second + (hourMood[i + 1].second - hourMood[i].second) * t
                    break
                }
            }
            val reactorHue = (moodHue + themeShift + sin(elapsed * .00018).toFloat() * 13f + 360f) % 360f
            val reactorAltHue = (reactorHue + 82f) % 360f
            val reactorColor = hsv(reactorHue, (.88f * themeSaturation).coerceAtMost(1f), .98f)
            val reactorAlt = hsv(reactorAltHue, .92f, 1f)
            val shipHue = when (engineEffect) {
                "plasma" -> 326f + themeShift
                "solar" -> 42f + themeShift
                "ghost" -> 195f + themeShift
                else -> (reactorHue + 84f) % 360f
            }
            val shipColor = hsv(shipHue, .88f, 1f)
            val cx = w * .5f
            val cy = h * .475f
            val radius = min(w * .44f, h * .22f)
            val sec = second + millis / 1000f
            val minValue = minute + sec / 60f
            val hourValue = (hour % 12) + minValue / 60f
            val secAngle = sec / 60f * 360f - 90f
            val minAngle = minValue / 60f * 360f - 90f
            val hourAngle = hourValue / 12f * 360f - 90f
            val breath = .5f + .5f * sin(elapsed * .00135).toFloat()
            val pulse = .72f + .28f * sin(elapsed * .012).toFloat()
            val engineFlare = 1f + .22f * max(0f, sin(elapsed * .004).toFloat())

            // Main-screen cosmic atmosphere, with the same selectable background families.
            val bgOuter = when (backgroundChoice) {
                "nebula" -> Color.rgb(59, 28, 98)
                "aurora" -> Color.rgb(18, 75, 85)
                "void" -> Color.rgb(16, 23, 41)
                "solar" -> Color.rgb(132, 57, 20)
                "ice" -> Color.rgb(29, 102, 149)
                "crimson" -> Color.rgb(141, 23, 74)
                "ocean" -> Color.rgb(7, 91, 120)
                "violet" -> Color.rgb(103, 56, 165)
                "eclipse" -> Color.rgb(73, 60, 105)
                "supernova" -> Color.rgb(185, 75, 40)
                "emerald" -> Color.rgb(22, 118, 83)
                "rose" -> Color.rgb(142, 44, 115)
                else -> Color.rgb(23, 32, 75)
            }
            val bgMid = when (backgroundChoice) {
                "nebula" -> Color.rgb(11, 16, 48)
                "aurora" -> Color.rgb(7, 28, 42)
                "void" -> Color.rgb(3, 5, 12)
                "solar" -> Color.rgb(35, 12, 24)
                "ice" -> Color.rgb(3, 11, 32)
                "crimson" -> Color.rgb(16, 5, 18)
                "ocean" -> Color.rgb(2, 12, 29)
                "violet" -> Color.rgb(8, 6, 25)
                "eclipse" -> Color.rgb(2, 4, 13)
                "supernova" -> Color.rgb(9, 6, 17)
                "emerald" -> Color.rgb(3, 18, 15)
                "rose" -> Color.rgb(16, 7, 25)
                else -> Color.rgb(11, 16, 48)
            }
            canvas.drawColor(Color.rgb(5, 8, 23))
            paint.style = Paint.Style.FILL
            paint.shader = RadialGradient(w * .5f, h * .42f, h * .82f,
                intArrayOf(bgOuter, bgMid, Color.rgb(5, 8, 23)),
                floatArrayOf(0f, .43f, 1f), Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = null

            // The same 105-point star field and soft shooting-star accents as the main screen.
            stars.forEachIndexed { i, star ->
                val alpha = (star.alpha * ( .72f + .28f * sin(elapsed * .001f + star.phase).toFloat()) * 255f)
                    .toInt().coerceIn(0, 255)
                paint.style = Paint.Style.FILL
                paint.color = Color.argb(alpha, 201, 239, 255)
                canvas.drawCircle(star.x * w, star.y * h, star.radius, paint)
            }
            for (i in 0 until 3) {
                val cycle = ((elapsed * .000055 + i * .37) % 1.0).toFloat()
                if (cycle < .085f) {
                    val q = cycle / .085f
                    val x = w * (.12f + i * .34f) + q * 105f
                    val y = h * (.12f + i * .19f) + q * 65f
                    val alpha = (sin(q * Math.PI).toFloat() * .65f * 255f).toInt().coerceIn(0, 255)
                    line(canvas, x - 34f, y - 20f, x, y, 1.4f,
                        Color.argb(alpha, if (i == 1) 201 else 156, if (i == 1) 170 else 239, 255), 9f)
                }
            }

            // Soft circular aura and the full outer precision chassis from the default clock.
            paint.style = Paint.Style.FILL
            paint.shader = RadialGradient(cx, cy, radius * 1.2f,
                intArrayOf(Color.argb(26, 32, 94, 142), Color.argb(20, 17, 46, 87), Color.TRANSPARENT),
                null, Shader.TileMode.CLAMP)
            canvas.drawCircle(cx, cy, radius * 1.2f, paint)
            paint.shader = null
            arc(canvas, cx, cy, radius * 1.105f, 0f, 360f, 1.5f, Color.argb(65, 0, 255, 210), 16f)
            arc(canvas, cx, cy, radius * 1.075f, 0f, 360f, 2f, Color.argb(72, 120, 170, 220), 5f)
            arc(canvas, cx, cy, radius + 5f, 0f, 360f, 28f, Color.argb(205, 0, 0, 0), 8f)
            val metal = LinearGradient(cx - radius, cy - radius, cx + radius, cy + radius,
                intArrayOf(Color.rgb(216, 245, 255), Color.rgb(82, 123, 159), Color.rgb(21, 41, 68),
                    Color.rgb(64, 93, 125), Color.rgb(16, 29, 53), Color.rgb(142, 184, 210),
                    Color.rgb(228, 251, 255)), null, Shader.TileMode.CLAMP)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 22f
            paint.shader = metal
            paint.setShadowLayer(7f, 0f, 0f, Color.rgb(75, 205, 255))
            canvas.drawCircle(cx, cy, radius, paint)
            paint.shader = null
            paint.clearShadowLayer()
            arc(canvas, cx, cy, radius - 10f, 0f, 360f, 2f, Color.argb(174, 229, 250, 255), 5f)
            arc(canvas, cx, cy, radius + 11f, 0f, 360f, 2f, Color.argb(245, 4, 8, 22))
            arc(canvas, cx, cy, radius + 13f, 0f, 360f, 1f, Color.argb(108, 101, 231, 255), 7f)

            for (i in 0 until 48) {
                val a = i * Math.PI * 2.0 / 48.0 - Math.PI / 2.0
                val major = i % 4 == 0
                val r1 = radius * if (major) 1.015f else 1.035f
                val r2 = radius * if (major) 1.105f else 1.065f
                val color = if (major) {
                    if (i % 8 == 0) hsv(190f + themeShift, .72f, 1f) else Color.argb(170, 74, 200, 230)
                } else Color.argb(87, 130, 160, 190)
                line(canvas, cx + cos(a).toFloat() * r1, cy + sin(a).toFloat() * r1,
                    cx + cos(a).toFloat() * r2, cy + sin(a).toFloat() * r2,
                    if (major) 2.2f else 1f, color)
            }
            for (i in 0 until 24) {
                val a = i * Math.PI * 2.0 / 24.0 - Math.PI / 2.0
                line(canvas, cx + cos(a).toFloat() * radius * .94f, cy + sin(a).toFloat() * radius * .94f,
                    cx + cos(a).toFloat() * radius * 1.06f, cy + sin(a).toFloat() * radius * 1.06f,
                    if (i % 2 == 0) 1.5f else 1f,
                    if (i % 2 == 0) Color.argb(174, 126, 206, 238) else Color.argb(77, 120, 160, 190))
            }

            // Three orbiting reactor lights on the outer rail.
            for (i in 0 until 3) {
                val a = elapsed * .00022 * (if (i % 2 == 0) 1.0 else -1.0) + i * Math.PI * 2.0 / 3.0
                val rr = radius * 1.16f + sin(elapsed * .0015 + i).toFloat() * 2.5f
                val x = cx + cos(a).toFloat() * rr
                val y = cy + sin(a).toFloat() * rr
                paint.style = Paint.Style.FILL
                paint.shader = RadialGradient(x, y, 10f,
                    intArrayOf(Color.WHITE, if (i == 0) hsv(190f + themeShift) else hsv(245f + themeShift, .55f, 1f), Color.TRANSPARENT),
                    null, Shader.TileMode.CLAMP)
                canvas.drawCircle(x, y, 10f, paint)
                paint.shader = null
            }

            // Inner beveled reactor wheel and its 36 precision segments.
            val innerR = radius * .53f
            val innerMetal = LinearGradient(cx - innerR, cy - innerR, cx + innerR, cy + innerR,
                intArrayOf(Color.argb(224, 235, 250, 255), Color.argb(204, 80, 143, 190),
                    Color.rgb(9, 22, 49), Color.argb(198, 84, 120, 174), Color.argb(220, 220, 244, 255)),
                null, Shader.TileMode.CLAMP)
            arc(canvas, cx, cy, innerR + radius * .025f, 0f, 360f, 14f, Color.rgb(1, 7, 22), 14f)
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 8f
            paint.shader = innerMetal
            paint.setShadowLayer(9f, 0f, 0f, Color.argb(150, 85, 220, 255))
            canvas.drawCircle(cx, cy, innerR, paint)
            paint.shader = null
            paint.clearShadowLayer()
            arc(canvas, cx, cy, innerR - radius * .025f, 0f, 360f, 1.5f, Color.argb(82, 107, 218, 255))
            arc(canvas, cx, cy, innerR + radius * .035f, 0f, 360f, 1f, Color.argb(87, 170, 205, 255))
            for (i in 0 until 36) {
                val a = i * Math.PI * 2.0 / 36.0 + elapsed * .00012
                val major = i % 3 == 0
                val r1 = innerR + radius * if (major) .018f else .025f
                val r2 = innerR + radius * if (major) .065f else .04f
                line(canvas, cx + cos(a).toFloat() * r1, cy + sin(a).toFloat() * r1,
                    cx + cos(a).toFloat() * r2, cy + sin(a).toFloat() * r2,
                    if (major) 1.8f else 1f,
                    if (major) Color.argb(224, 130, 225, 255) else Color.argb(97, 140, 175, 220))
            }
            for (i in 0 until 3) {
                val a = -elapsed * .00034 + i * Math.PI * 2.0 / 3.0
                val x = cx + cos(a).toFloat() * (innerR + radius * .012f)
                val y = cy + sin(a).toFloat() * (innerR + radius * .012f)
                paint.style = Paint.Style.FILL
                paint.shader = RadialGradient(x, y, radius * .045f,
                    intArrayOf(Color.WHITE, hsv(190f + themeShift), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
                canvas.drawCircle(x, y, radius * .045f, paint)
                paint.shader = null
            }

            // Seconds, minutes and hours sweep the same three reactor rails.
            arc(canvas, cx, cy, radius * .88f, -90f, secAngle + 90f, 3.2f, hsv(190f + themeShift), 13f)
            arc(canvas, cx, cy, radius * .68f, -90f, minAngle + 90f, 4.5f, hsv(320f + themeShift), 13f)
            arc(canvas, cx, cy, radius * .59f, -90f, hourAngle + 90f, 5.5f, hsv(265f + themeShift), 12f)
            val handPoints = arrayOf(
                Triple(secAngle, radius * .88f, Color.WHITE),
                Triple(minAngle, radius * .68f, hsv(320f + themeShift)),
                Triple(hourAngle, radius * .59f, hsv(265f + themeShift))
            )
            handPoints.forEach { (angle, rr, color) ->
                val rad = Math.toRadians(angle.toDouble())
                val x = cx + cos(rad).toFloat() * rr
                val y = cy + sin(rad).toFloat() * rr
                paint.style = Paint.Style.FILL
                paint.color = color
                paint.setShadowLayer(16f, 0f, 0f, color)
                canvas.drawCircle(x, y, radius * .018f, paint)
                paint.clearShadowLayer()
            }

            // Full game-style interceptor: triple ion exhaust, nacelles, swept wings, hull and cockpit.
            val shipAngle = elapsed * .001 * orbitSpeed - Math.PI / 2.0
            val shipX = cx + cos(shipAngle).toFloat() * radius * .88f
            val shipY = cy + sin(shipAngle).toFloat() * radius * .88f
            canvas.save()
            canvas.translate(shipX, shipY)
            canvas.rotate(Math.toDegrees(shipAngle).toFloat() + 180f)
            canvas.scale(1.42f, 1.42f)
            val trailFactor = when (engineEffect) { "ghost" -> .48f; "solar" -> .82f; "plasma" -> 1.12f; else -> 1f }
            val plumeLength = radius * .31f * engineFlare * trailFactor
            val plume = Path().apply {
                moveTo(-radius * .018f, radius * .052f)
                quadTo(-radius * .03f, radius * .13f, 0f, radius * .055f + plumeLength)
                quadTo(radius * .03f, radius * .13f, radius * .018f, radius * .052f)
                close()
            }
            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(0f, radius * .055f, 0f, radius * .055f + plumeLength,
                intArrayOf(Color.WHITE, shipColor, Color.argb(0, Color.red(shipColor), Color.green(shipColor), Color.blue(shipColor))),
                null, Shader.TileMode.CLAMP)
            paint.setShadowLayer(22f, 0f, 0f, shipColor)
            canvas.drawPath(plume, paint)
            paint.shader = null
            paint.clearShadowLayer()
            for (side in listOf(-1f, 1f)) {
                val ribbon = Path().apply {
                    moveTo(side * radius * .035f, radius * .045f)
                    quadTo(side * radius * .065f, radius * .14f, side * radius * .073f, radius * .045f + plumeLength * .76f)
                    lineTo(side * radius * .045f, radius * .075f)
                    close()
                }
                paint.shader = LinearGradient(side * radius * .055f, radius * .045f,
                    side * radius * .055f, radius * .045f + plumeLength * .76f,
                    intArrayOf(Color.WHITE, shipColor, Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
                canvas.drawPath(ribbon, paint)
                paint.shader = null
            }
            line(canvas, 0f, radius * .065f, 0f, radius * .065f + plumeLength * .52f,
                1.2f, Color.argb(200, 255, 255, 255), 13f)
            canvas.save()
            canvas.translate(0f, 5f)
            val shadow = Path().apply {
                moveTo(0f, -radius * .105f); lineTo(radius * .115f, radius * .035f)
                lineTo(radius * .071f, radius * .025f); lineTo(radius * .045f, radius * .073f)
                lineTo(radius * .018f, radius * .048f); lineTo(0f, radius * .075f)
                lineTo(-radius * .018f, radius * .048f); lineTo(-radius * .045f, radius * .073f)
                lineTo(-radius * .071f, radius * .025f); lineTo(-radius * .115f, radius * .035f); close()
            }
            paint.style = Paint.Style.FILL
            paint.color = Color.rgb(2, 8, 23)
            paint.setShadowLayer(15f, 0f, 0f, Color.BLACK)
            canvas.drawPath(shadow, paint)
            paint.clearShadowLayer()
            canvas.restore()
            for (side in listOf(-1f, 1f)) {
                val nacelle = Path().apply {
                    moveTo(side * radius * .038f, radius * .006f); lineTo(side * radius * .073f, radius * .018f)
                    lineTo(side * radius * .066f, radius * .079f); lineTo(side * radius * .035f, radius * .061f); close()
                }
                paint.style = Paint.Style.FILL
                paint.color = Color.rgb(23, 44, 74)
                canvas.drawPath(nacelle, paint)
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1.1f
                paint.color = Color.rgb(168, 234, 255)
                canvas.drawPath(nacelle, paint)
                paint.style = Paint.Style.FILL
                paint.color = Color.WHITE
                paint.setShadowLayer(22f, 0f, 0f, shipColor)
                canvas.drawOval(RectF(side * radius * .052f - radius * .008f, radius * .056f,
                    side * radius * .052f + radius * .008f, radius * .092f), paint)
                paint.clearShadowLayer()
            }
            val wing = Path().apply {
                moveTo(0f, -radius * .065f); lineTo(radius * .125f, radius * .038f)
                lineTo(radius * .073f, radius * .029f); lineTo(radius * .043f, radius * .078f)
                lineTo(0f, radius * .046f); lineTo(-radius * .043f, radius * .078f)
                lineTo(-radius * .073f, radius * .029f); lineTo(-radius * .125f, radius * .038f); close()
            }
            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(-radius * .12f, -radius * .03f, radius * .12f, radius * .08f,
                intArrayOf(Color.rgb(23, 35, 63), shipColor, Color.rgb(234, 248, 255), shipColor, Color.rgb(23, 35, 63)),
                null, Shader.TileMode.CLAMP)
            canvas.drawPath(wing, paint)
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.5f
            paint.color = Color.rgb(217, 245, 255)
            canvas.drawPath(wing, paint)
            val hull = Path().apply {
                moveTo(0f, -radius * .112f); lineTo(radius * .043f, radius * .052f)
                lineTo(radius * .014f, radius * .039f); lineTo(0f, radius * .072f)
                lineTo(-radius * .014f, radius * .039f); lineTo(-radius * .043f, radius * .052f); close()
            }
            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(-radius * .04f, -radius * .10f, radius * .045f, radius * .08f,
                intArrayOf(Color.WHITE, Color.rgb(185, 213, 232), Color.rgb(82, 111, 145),
                    Color.rgb(23, 45, 77), Color.rgb(117, 152, 184), Color.rgb(232, 250, 255)),
                null, Shader.TileMode.CLAMP)
            canvas.drawPath(hull, paint)
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.5f
            paint.color = Color.rgb(241, 252, 255)
            canvas.drawPath(hull, paint)
            val glass = Path().apply {
                moveTo(0f, -radius * .079f)
                quadTo(radius * .024f, -radius * .04f, 0f, -radius * .012f)
                quadTo(-radius * .024f, -radius * .04f, 0f, -radius * .079f)
                close()
            }
            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(0f, -radius * .08f, 0f, -radius * .01f,
                intArrayOf(Color.WHITE, Color.rgb(185, 245, 255), Color.rgb(38, 120, 168), Color.rgb(7, 27, 56)),
                null, Shader.TileMode.CLAMP)
            canvas.drawPath(glass, paint)
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 1.1f
            paint.color = Color.rgb(233, 252, 255)
            canvas.drawPath(glass, paint)
            canvas.restore()

            // Core, screen-energy bloom, moving tracks, sparks, sweep and 30 orbiting particles.
            val coreRadius = radius * (.365f + breath * .009f)
            paint.style = Paint.Style.FILL
            paint.shader = RadialGradient(cx - radius * .12f, cy - radius * .14f, coreRadius,
                intArrayOf(hsv(reactorHue, .55f, .40f), hsv(reactorHue + 24f, .52f, .22f), Color.rgb(7, 17, 38)),
                null, Shader.TileMode.CLAMP)
            canvas.drawCircle(cx, cy, coreRadius, paint)
            paint.shader = null
            paint.shader = RadialGradient(cx - radius * .10f, cy - radius * .12f, radius * .36f,
                intArrayOf(Color.argb(56, Color.red(reactorColor), Color.green(reactorColor), Color.blue(reactorColor)),
                    Color.argb(25, Color.red(reactorAlt), Color.green(reactorAlt), Color.blue(reactorAlt)), Color.TRANSPARENT),
                null, Shader.TileMode.CLAMP)
            canvas.drawCircle(cx, cy, radius * .36f, paint)
            paint.shader = null
            arc(canvas, cx, cy, coreRadius, 0f, 360f, 1.8f + breath * 1.2f, reactorColor, 16f + breath * 10f)
            val ringA = elapsed * .00019f
            val ringB = -elapsed * .00027f
            arc(canvas, cx, cy, radius * .405f, ringA * 57.2958f, 1.18f * 57.2958f, 1.7f, Color.argb(125, Color.red(reactorColor), Color.green(reactorColor), Color.blue(reactorColor)), 10f)
            arc(canvas, cx, cy, radius * .425f, ringB * 57.2958f, 1.55f * 57.2958f, 1.1f, Color.argb(87, Color.red(reactorAlt), Color.green(reactorAlt), Color.blue(reactorAlt)), 8f)
            for (i in 0 until 8) {
                val a = ringA + i * Math.PI / 4.0
                val rr = radius * .405f
                val alpha = (89 + 89 * sin(elapsed * .002 + i).toFloat()).toInt().coerceIn(0, 255)
                paint.style = Paint.Style.FILL
                paint.color = if (i % 2 == 0) reactorColor else reactorAlt
                paint.alpha = alpha
                paint.setShadowLayer(8f, 0f, 0f, paint.color)
                canvas.drawCircle(cx + cos(a).toFloat() * rr, cy + sin(a).toFloat() * rr, 1.6f, paint)
                paint.clearShadowLayer()
                paint.alpha = 255
            }
            for (i in 0 until 5) {
                val phase = ((elapsed * .0017 + i * .213) % 1.0).toFloat()
                if (phase < .16f) {
                    val a = elapsed * .0004 + i * 2.4
                    val rr = radius * .455f
                    val x = cx + cos(a).toFloat() * rr
                    val y = cy + sin(a).toFloat() * rr
                    val alpha = ((.16f - phase) * 5.2f * 255f).toInt().coerceIn(0, 255)
                    line(canvas, x - 4f, y - 5f, x + 1f, y, 1.3f,
                        Color.argb(alpha, if (i % 2 == 0) 234 else 180, if (i % 2 == 0) 255 else 220, 255), 12f)
                    line(canvas, x + 1f, y, x - 2f, y + 5f, 1.3f,
                        Color.argb(alpha, if (i % 2 == 0) 234 else 180, if (i % 2 == 0) 255 else 220, 255), 12f)
                }
            }
            val sweep = elapsed * .0007f
            arc(canvas, cx, cy, radius * .34f, sweep * 57.2958f, .72f * 57.2958f, 3.2f, reactorAlt, 18f)
            for (i in 0 until 30) {
                val a = elapsed * (.00022 + (i % 4) * .000055) + i * 2.399963
                val orbit = radius * (.245f + (i % 5) * .021f)
                val size = radius * (.0035f + (i % 3) * .0015f)
                val twinkle = .35f + .65f * (.5f + .5f * sin(elapsed * .004 + i * 1.7).toFloat())
                paint.style = Paint.Style.FILL
                paint.color = if (i % 4 == 0) reactorAlt else reactorColor
                paint.alpha = (twinkle * 255f).toInt().coerceIn(0, 255)
                paint.setShadowLayer(7f, 0f, 0f, paint.color)
                canvas.drawCircle(cx + cos(a).toFloat() * orbit, cy + sin(a).toFloat() * orbit, size, paint)
                paint.clearShadowLayer()
                paint.alpha = 255
            }

            // Hourly warp pulse, same seven-second window as the opening clock.
            val hourSecond = minute * 60f + sec
            val warpAge = if (hourSecond < 7f) hourSecond else -1f
            if (warpAge >= 0f) {
                val progress = warpAge / 7f
                val warpRadius = radius * (.12f + progress * .43f)
                paint.style = Paint.Style.STROKE
                paint.color = reactorAlt
                paint.alpha = ((1f - progress) * 230f).toInt()
                paint.strokeWidth = 2f + 4f * (1f - progress)
                paint.setShadowLayer(24f, 0f, 0f, reactorAlt)
                canvas.drawCircle(cx, cy, warpRadius, paint)
                paint.alpha = ((1f - progress) * 150f).toInt()
                paint.strokeWidth = 1.4f
                canvas.drawCircle(cx, cy, warpRadius * .78f, paint)
                paint.clearShadowLayer()
                paint.alpha = 255
            }
            paint.style = Paint.Style.FILL
            paint.shader = RadialGradient(cx, cy, radius * .35f,
                intArrayOf(Color.TRANSPARENT, Color.argb((15 + breath * 15).toInt(),
                    Color.red(reactorAlt), Color.green(reactorAlt), Color.blue(reactorAlt)), Color.TRANSPARENT),
                floatArrayOf(0f, .72f, 1f), Shader.TileMode.CLAMP)
            canvas.drawCircle(cx, cy, radius * .35f, paint)
            paint.shader = null

            // Main-screen digital readout, including the AM/PM/24H line and date.
            val use24 = if (prefs.contains("use24")) prefs.getBoolean("use24", false) else DateFormat.is24HourFormat(applicationContext)
            val timePattern = if (use24) "HH:mm" else "h:mm"
            val timeText = SimpleDateFormat(timePattern, Locale.getDefault()).format(date)
            val ampmText = if (use24) "24H" else if (hour >= 12) "P M" else "A M"
            val dateText = SimpleDateFormat("EEEE, MMMM d", Locale.getDefault()).format(date).uppercase(Locale.getDefault())
            paint.style = Paint.Style.FILL
            paint.typeface = Typeface.create("sans-serif", Typeface.BOLD)
            paint.textAlign = Paint.Align.CENTER
            paint.color = Color.WHITE
            paint.textSize = min(w * .08f, radius * .18f)
            paint.setShadowLayer(4f, 0f, 2f, Color.BLACK)
            canvas.drawText(timeText, cx, cy + radius * .01f, paint)
            paint.clearShadowLayer()
            paint.textSize = w * .026f
            paint.color = Color.rgb(170, 245, 255)
            paint.setShadowLayer(12f, 0f, 0f, hsv(190f + themeShift))
            canvas.drawText(ampmText, cx, cy + radius * .035f, paint)
            paint.clearShadowLayer()
            paint.textSize = w * .023f
            paint.color = Color.rgb(240, 247, 255)
            paint.setShadowLayer(4f, 0f, 2f, Color.BLACK)
            canvas.drawText(dateText, cx, cy + radius * .075f, paint)
            paint.clearShadowLayer()

            // Same header, caption and three footer modules as the home clock.
            paint.textAlign = Paint.Align.CENTER
            paint.typeface = Typeface.create("sans-serif", Typeface.BOLD)
            paint.textSize = min(w * .035f, 24f)
            paint.color = accent
            paint.setShadowLayer(16f, 0f, 0f, Color.argb(130, 66, 223, 255))
            canvas.drawText("HYPERDRIVE", cx, h * .075f, paint)
            paint.clearShadowLayer()
            paint.textSize = min(w * .021f, 14f)
            paint.color = Color.rgb(140, 166, 216)
            canvas.drawText("COSMIC TIME ENGINE", cx, h * .10f, paint)
            paint.textSize = min(w * .020f, 12f)
            paint.color = Color.rgb(124, 154, 203)
            canvas.drawText("LOCAL ORBIT  •  LIVE SYSTEM TIME", cx, cy + radius * .78f, paint)

            val footerY = h * .93f
            val boxW = min(w * .285f, 170f)
            val boxH = min(h * .07f, 68f)
            val gap = w * .018f
            val totalW = boxW * 3f + gap * 2f
            val left = (w - totalW) / 2f
            val power = 78 + ((.5f + .5f * sin(elapsed * .0008).toFloat()) * 19f).toInt()
            val labels = arrayOf("SECONDS", "TIME FORMAT", "REACTOR POWER")
            val values = arrayOf(String.format(Locale.getDefault(), "%02d", second), if (use24) "24 HOUR" else "12 HOUR", "$power%")
            for (i in 0 until 3) {
                val x = left + i * (boxW + gap)
                val rect = RectF(x, footerY - boxH * .5f, x + boxW, footerY + boxH * .5f)
                paint.style = Paint.Style.FILL
                paint.shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
                    intArrayOf(Color.argb(230, 27, 50, 97), Color.argb(235, 17, 22, 46)), null, Shader.TileMode.CLAMP)
                canvas.drawRoundRect(rect, 15f, 15f, paint)
                paint.shader = null
                paint.style = Paint.Style.STROKE
                paint.strokeWidth = 1.2f
                paint.color = Color.argb(90, Color.red(accent), Color.green(accent), Color.blue(accent))
                canvas.drawRoundRect(rect, 15f, 15f, paint)
                paint.style = Paint.Style.FILL
                paint.typeface = Typeface.create("sans-serif", Typeface.BOLD)
                paint.textSize = w * .023f
                paint.color = Color.rgb(223, 250, 255)
                canvas.drawText(labels[i], rect.centerX(), rect.centerY() - 2f, paint)
                paint.textSize = w * .019f
                paint.color = Color.rgb(105, 223, 255)
                canvas.drawText(values[i], rect.centerX(), rect.centerY() + 14f, paint)
                if (i == 2) {
                    val track = RectF(rect.left + boxW * .13f, rect.bottom - 8f, rect.right - boxW * .13f, rect.bottom - 4f)
                    paint.color = Color.rgb(7, 19, 38)
                    canvas.drawRoundRect(track, 4f, 4f, paint)
                    val fill = RectF(track.left, track.top, track.left + track.width() * power / 100f, track.bottom)
                    paint.shader = LinearGradient(fill.left, fill.top, fill.right, fill.bottom,
                        intArrayOf(hsv(190f + themeShift), hsv(265f + themeShift), hsv(320f + themeShift)),
                        null, Shader.TileMode.CLAMP)
                    canvas.drawRoundRect(fill, 4f, 4f, paint)
                    paint.shader = null
                }
            }
        }
    }
}
