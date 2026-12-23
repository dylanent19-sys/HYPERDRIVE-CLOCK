package com.hyperdrive.clock

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.service.wallpaper.WallpaperService
import android.view.SurfaceHolder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

class HyperdriveWallpaperService : WallpaperService() {
    override fun onCreateEngine(): Engine = ReactorEngine()

    private inner class ReactorEngine : Engine() {
        private val handler = Handler(Looper.getMainLooper())
        private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        private var frame = 0L
        private var visibleNow = false
        private var widthPx = 1
        private var heightPx = 1
        private val stars = Array(72) { i ->
            val x = ((i * 97 + 31) % 997) / 997f
            val y = ((i * 193 + 71) % 991) / 991f
            val radius = .6f + ((i * 13) % 10) / 10f
            Triple(x, y, radius)
        }

        private val drawRunner = object : Runnable {
            override fun run() {
                drawFrame()
                if (visibleNow) handler.postDelayed(this, 42L)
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
                // The launcher can briefly revoke the surface while changing screens.
            } finally {
                if (canvas != null) {
                    try { holder.unlockCanvasAndPost(canvas) } catch (_: Exception) { }
                }
            }
        }

        private fun render(canvas: Canvas) {
            val w = canvas.width.toFloat()
            val h = canvas.height.toFloat()
            val now = System.currentTimeMillis()
            val elapsed = SystemClock.uptimeMillis()
            val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
            val wallpaperTheme = getSharedPreferences("hyperdrive_wallpaper_prefs", MODE_PRIVATE)
                .getString("theme", "default") ?: "default"
            val hue = when (wallpaperTheme) {
                "nebula" -> 278f
                "solar" -> 38f
                "aurora" -> 158f
                "ice" -> 198f
                else -> 190f
            }
            val secondaryHue = when (wallpaperTheme) {
                "nebula" -> 326f
                "solar" -> 12f
                "aurora" -> 205f
                "ice" -> 224f
                else -> 315f
            }
            val backgroundGlow = when (wallpaperTheme) {
                "nebula" -> Color.rgb(64, 25, 105)
                "solar" -> Color.rgb(92, 38, 13)
                "aurora" -> Color.rgb(12, 72, 58)
                "ice" -> Color.rgb(15, 54, 91)
                else -> Color.rgb(23, 38, 83)
            }
            val backgroundMid = when (wallpaperTheme) {
                "nebula" -> Color.rgb(19, 10, 43)
                "solar" -> Color.rgb(32, 15, 13)
                "aurora" -> Color.rgb(5, 28, 34)
                "ice" -> Color.rgb(7, 20, 43)
                else -> Color.rgb(8, 15, 38)
            }
            val cyan = Color.HSVToColor(floatArrayOf(hue, .78f, 1f))
            val pink = Color.HSVToColor(floatArrayOf(secondaryHue, .76f, 1f))
            val cx = w * .5f
            val cy = h * .425f
            val radius = min(w * .425f, h * .215f)
            val pulse = .5f + .5f * sin(elapsed * .0012).toFloat()

            canvas.drawColor(Color.rgb(3, 7, 20))
            paint.shader = RadialGradient(cx, cy, h * .78f,
                intArrayOf(backgroundGlow, backgroundMid, Color.rgb(3, 7, 20)),
                floatArrayOf(0f, .52f, 1f), Shader.TileMode.CLAMP)
            paint.style = Paint.Style.FILL
            canvas.drawRect(0f, 0f, w, h, paint)
            paint.shader = null

            // Quiet star field: no large flashes behind the clock text.
            stars.forEachIndexed { i, star ->
                val twinkle = .42f + .34f * sin(elapsed * .001f + i).toFloat()
                paint.color = Color.argb((twinkle * 210).toInt().coerceIn(0, 255), 190, 225, 255)
                paint.style = Paint.Style.FILL
                canvas.drawCircle(star.first * w, star.second * h, star.third, paint)
            }

            // Soft reactor halo and metallic outer rings.
            paint.shader = RadialGradient(cx, cy, radius * 1.5f,
                intArrayOf(Color.argb(48, 50, 205, 255), Color.argb(14, 65, 120, 255), Color.TRANSPARENT),
                null, Shader.TileMode.CLAMP)
            canvas.drawCircle(cx, cy, radius * 1.5f, paint)
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = radius * .075f
            paint.color = Color.argb(185, 28, 53, 83)
            canvas.drawCircle(cx, cy, radius, paint)
            paint.strokeWidth = 2.4f
            paint.color = Color.argb(205, 170, 230, 255)
            paint.setShadowLayer(12f, 0f, 0f, cyan)
            canvas.drawCircle(cx, cy, radius * .965f, paint)
            paint.clearShadowLayer()
            paint.strokeWidth = 1.5f
            paint.color = Color.argb(125, 255, 255, 255)
            canvas.drawCircle(cx, cy, radius * 1.08f, paint)

            // Segmented reactor ticks.
            for (i in 0 until 60) {
                val a = Math.PI * 2.0 * i / 60.0 - Math.PI / 2.0
                val major = i % 5 == 0
                val inner = radius * if (major) .99f else 1.025f
                val outer = radius * if (major) 1.105f else 1.055f
                paint.strokeWidth = if (major) 3f else 1.4f
                paint.color = if (major) cyan else Color.argb(105, 140, 190, 220)
                canvas.drawLine(
                    cx + cos(a).toFloat() * inner, cy + sin(a).toFloat() * inner,
                    cx + cos(a).toFloat() * outer, cy + sin(a).toFloat() * outer, paint)
            }

            // Rotating energy arcs, kept outside the readable time area.
            paint.strokeWidth = 4f
            paint.color = cyan
            paint.setShadowLayer(16f, 0f, 0f, cyan)
            canvas.drawArc(cx - radius * .82f, cy - radius * .82f, cx + radius * .82f, cy + radius * .82f,
                (elapsed * .035f) % 360f, 76f, false, paint)
            paint.color = pink
            paint.strokeWidth = 2.5f
            canvas.drawArc(cx - radius * .74f, cy - radius * .74f, cx + radius * .74f, cy + radius * .74f,
                (-elapsed * .024f) % 360f, 112f, false, paint)
            paint.clearShadowLayer()

            // Orbiting interceptor with a bright, tapered ion trail.
            val angle = elapsed * .00034
            val orbit = radius * .91f
            val sx = cx + cos(angle).toFloat() * orbit
            val sy = cy + sin(angle).toFloat() * orbit
            canvas.save()
            canvas.translate(sx, sy)
            canvas.rotate(Math.toDegrees(angle).toFloat() + 90f)
            val flame = Path().apply {
                moveTo(-radius * .018f, radius * .045f)
                quadTo(0f, radius * (.18f + pulse * .07f), radius * .018f, radius * .045f)
                close()
            }
            paint.style = Paint.Style.FILL
            paint.shader = LinearGradient(0f, radius * .04f, 0f, radius * .24f,
                intArrayOf(Color.WHITE, cyan, Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
            canvas.drawPath(flame, paint)
            paint.shader = null
            val ship = Path().apply {
                moveTo(0f, -radius * .105f)
                lineTo(radius * .12f, radius * .045f)
                lineTo(radius * .065f, radius * .025f)
                lineTo(radius * .035f, radius * .075f)
                lineTo(0f, radius * .05f)
                lineTo(-radius * .035f, radius * .075f)
                lineTo(-radius * .065f, radius * .025f)
                lineTo(-radius * .12f, radius * .045f)
                close()
            }
            paint.shader = LinearGradient(-radius * .12f, 0f, radius * .12f, radius * .08f,
                intArrayOf(Color.rgb(18, 35, 62), cyan, Color.WHITE, pink, Color.rgb(18, 35, 62)),
                null, Shader.TileMode.CLAMP)
            paint.style = Paint.Style.FILL
            canvas.drawPath(ship, paint)
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2f
            paint.color = Color.argb(235, 225, 250, 255)
            canvas.drawPath(ship, paint)
            canvas.restore()

            // Signature HYPERDRIVE swept-wing interceptor overlay.
            canvas.save()
            canvas.translate(sx, sy)
            canvas.rotate(Math.toDegrees(angle).toFloat() + 90f)
            canvas.scale(1.42f, 1.42f)
            val shipHue = hue
            val shipColor = Color.HSVToColor(floatArrayOf(shipHue,.82f,1f))
            val shipPath = Path().apply {
                moveTo(0f,-radius*.065f); lineTo(radius*.125f,radius*.038f)
                lineTo(radius*.073f,radius*.029f); lineTo(radius*.043f,radius*.078f)
                lineTo(0f,radius*.046f); lineTo(-radius*.043f,radius*.078f)
                lineTo(-radius*.073f,radius*.029f); lineTo(-radius*.125f,radius*.038f); close()
            }
            paint.style=Paint.Style.FILL
            paint.shader=LinearGradient(-radius*.12f,-radius*.03f,radius*.12f,radius*.08f,
                intArrayOf(Color.rgb(23,35,63),shipColor,Color.WHITE,shipColor,Color.rgb(23,35,63)),null,Shader.TileMode.CLAMP)
            canvas.drawPath(shipPath,paint); paint.shader=null
            paint.style=Paint.Style.STROKE; paint.strokeWidth=1.5f; paint.color=Color.rgb(225,248,255); canvas.drawPath(shipPath,paint)
            val hull=Path().apply { moveTo(0f,-radius*.112f); lineTo(radius*.043f,radius*.052f); lineTo(radius*.014f,radius*.039f); lineTo(0f,radius*.072f); lineTo(-radius*.014f,radius*.039f); lineTo(-radius*.043f,radius*.052f); close() }
            paint.style=Paint.Style.FILL
            paint.shader=LinearGradient(-radius*.04f,-radius*.1f,radius*.045f,radius*.08f,
                intArrayOf(Color.WHITE,Color.rgb(185,213,232),Color.rgb(50,80,115),Color.rgb(232,250,255)),null,Shader.TileMode.CLAMP)
            canvas.drawPath(hull,paint); paint.shader=null
            paint.style=Paint.Style.STROKE; paint.strokeWidth=1.3f; paint.color=Color.WHITE; canvas.drawPath(hull,paint)
            val cockpit=Path().apply { moveTo(0f,-radius*.078f); quadTo(radius*.024f,-radius*.04f,0f,-radius*.012f); quadTo(-radius*.024f,-radius*.04f,0f,-radius*.078f); close() }
            paint.style=Paint.Style.FILL; paint.shader=LinearGradient(0f,-radius*.08f,0f,-radius*.01f,
                intArrayOf(Color.WHITE,Color.rgb(185,245,255),Color.rgb(38,120,168),Color.rgb(7,27,56)),null,Shader.TileMode.CLAMP)
            canvas.drawPath(cockpit,paint); paint.shader=null
            canvas.restore()

            // Inner reactor core and a dark plate behind the time for strong contrast.
            paint.style = Paint.Style.FILL
            paint.shader = RadialGradient(cx, cy, radius * .68f,
                intArrayOf(Color.rgb(19, 48, 86), Color.rgb(8, 18, 42), Color.rgb(5, 11, 27)),
                null, Shader.TileMode.CLAMP)
            canvas.drawCircle(cx, cy, radius * .68f, paint)
            paint.shader = null
            paint.style = Paint.Style.STROKE
            paint.strokeWidth = 2.5f
            paint.color = Color.argb(190, 95, 230, 255)
            paint.setShadowLayer(13f, 0f, 0f, cyan)
            canvas.drawCircle(cx, cy, radius * .65f, paint)
            paint.clearShadowLayer()

            // Multicolour breathing core and orbital particles from the opening-page reactor.
            val reactorHue=(hue+sin(elapsed*.00018).toFloat()*8f+360f)%360f
            val reactorColor=Color.HSVToColor(floatArrayOf(reactorHue,.88f,1f))
            val reactorAlt=Color.HSVToColor(floatArrayOf((secondaryHue+sin(elapsed*.00016).toFloat()*5f+360f)%360f,.92f,1f))
            val breath=.5f+.5f*sin(elapsed*.00135).toFloat()
            paint.style=Paint.Style.FILL
            paint.shader=RadialGradient(cx-radius*.12f,cy-radius*.14f,radius*.36f,
                intArrayOf(Color.HSVToColor(floatArrayOf(reactorHue,.55f,.40f)),Color.HSVToColor(floatArrayOf((reactorHue+24f)%360f,.52f,.22f)),Color.rgb(7,17,38)),null,Shader.TileMode.CLAMP)
            canvas.drawCircle(cx,cy,radius*(.365f+breath*.009f),paint); paint.shader=null
            paint.style=Paint.Style.STROKE; paint.strokeWidth=2f+breath*1.2f; paint.color=reactorColor
            paint.setShadowLayer(18f+breath*10f,0f,0f,reactorColor); canvas.drawCircle(cx,cy,radius*(.365f+breath*.009f),paint); paint.clearShadowLayer()
            paint.strokeWidth=2f; paint.color=reactorColor; paint.setShadowLayer(10f,0f,0f,reactorColor)
            canvas.drawArc(cx-radius*.405f,cy-radius*.405f,cx+radius*.405f,cy+radius*.405f,(elapsed*.011f)%360f,68f,false,paint)
            paint.color=reactorAlt
            canvas.drawArc(cx-radius*.425f,cy-radius*.425f,cx+radius*.425f,cy+radius*.425f,(-elapsed*.015f)%360f,88f,false,paint)
            paint.clearShadowLayer()
            for(i in 0 until 30){
                val a=elapsed*(.00022+(i%4)*.000055)+i*2.399963
                val rr=radius*(.245f+(i%5)*.021f)
                val twinkle=.35f+.65f*(.5f+.5f*sin(elapsed*.004+i*1.7).toFloat())
                paint.style=Paint.Style.FILL; paint.color=if(i%4==0)reactorAlt else reactorColor
                paint.alpha=(twinkle*255).toInt().coerceIn(0,255)
                paint.setShadowLayer(7f,0f,0f,paint.color)
                canvas.drawCircle(cx+cos(a).toFloat()*rr,cy+sin(a).toFloat()*rr,radius*(.0035f+(i%3)*.0015f),paint)
                paint.clearShadowLayer(); paint.alpha=255
            }

            // A subtle glass-dark backing keeps the time legible over every reactor color.
            paint.style = Paint.Style.FILL
            paint.color = Color.argb(118, 2, 8, 24)
            canvas.drawRoundRect(cx - radius * .57f, cy - radius * .25f,
                cx + radius * .57f, cy + radius * .25f, 24f, 24f, paint)

            val timePattern = if (android.text.format.DateFormat.is24HourFormat(applicationContext)) "HH:mm" else "h:mm"
            val timeText = SimpleDateFormat(timePattern, Locale.getDefault()).format(Date(now))
            val dateText = SimpleDateFormat("EEEE, d MMMM", Locale.getDefault()).format(Date(now)).uppercase(Locale.getDefault())
            paint.typeface = Typeface.create("sans-serif", Typeface.BOLD)
            paint.textAlign = Paint.Align.CENTER
            paint.style = Paint.Style.FILL
            paint.color = Color.WHITE
            paint.textSize = min(w * .145f, radius * .32f)
            paint.setShadowLayer(12f, 0f, 2f, cyan)
            canvas.drawText(timeText, cx, cy + paint.textSize * .22f, paint)
            paint.clearShadowLayer()
            paint.textSize = min(w * .032f, 22f)
            paint.color = Color.rgb(194, 235, 255)
            canvas.drawText(dateText, cx, cy + radius * .18f, paint)

            // Fixed labels remain clear of launcher icons and the system clock.
            paint.textAlign = Paint.Align.CENTER
            paint.typeface = Typeface.create("sans-serif", Typeface.BOLD)
            paint.textSize = min(w * .035f, 24f)
            paint.color = Color.rgb(206, 245, 255)
            canvas.drawText("HYPERDRIVE", cx, h * .105f, paint)
            paint.textSize = min(w * .019f, 13f)
            paint.color = Color.rgb(119, 157, 205)
            canvas.drawText("COSMIC TIME ENGINE", cx, h * .13f, paint)
            paint.textSize = min(w * .021f, 15f)
            paint.color = Color.argb(185, 136, 176, 220)
            canvas.drawText("LIVE REACTOR  •  ORBITAL SYSTEM", cx, h * .74f, paint)
        }
    }
}
