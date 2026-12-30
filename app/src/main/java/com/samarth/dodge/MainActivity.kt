package com.samarth.dodge

import android.app.Activity
import android.os.Bundle
import android.content.Context
import android.graphics.*
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import kotlin.math.*

class MainActivity : Activity() {
    private lateinit var game: DodgeView
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        game = DodgeView(this)
        setContentView(game)
    }
    override fun onResume() { super.onResume(); game.startSensors() }
    override fun onPause() { game.stopSensors(); super.onPause() }
}

private data class Wall(val gap: Int, var z: Float, val phase: Float, val moving: Boolean)

private class DodgeView(context: Context) : View(context), SensorEventListener {
    private val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val sensor = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val walls = mutableListOf<Wall>()
    private var tilt = 0f
    private var pitch = 0f
    private var anchorX = 0f
    private var anchorY = 0f
    private var calibrated = false
    private var running = false
    private var gameOver = false
    private var score = 0
    private var lives = 3
    private var streak = 0
    private var passed = 0
    private var spawn = 0f
    private var last = 0L
    private var time = 0f
    private var status = "TILT TO MOVE"
    private val cyan = Color.rgb(0, 238, 255)
    private val red = Color.rgb(255, 55, 65)
    private val prefs = context.getSharedPreferences("dodge", Context.MODE_PRIVATE)
    private val best get() = prefs.getInt("best", 0)
    private val w get() = width.toFloat()
    private val h get() = height.toFloat()

    fun startSensors() { sensor?.let { sm.registerListener(this, it, SensorManager.SENSOR_DELAY_GAME) } }
    fun stopSensors() { sm.unregisterListener(this) }
    override fun onSensorChanged(e: SensorEvent) {
        // Portrait device: roll steers left/right; forward/back pitch controls duck.
        tilt = tilt * .75f + e.values[0] * .25f
        pitch = pitch * .75f + e.values[1] * .25f
        if (!calibrated && !running) { anchorX = tilt; anchorY = pitch }
        invalidate()
    }
    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) {}
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN) {
            if (!running || gameOver) startGame()
            else { anchorX = tilt; anchorY = pitch; calibrated = true; status = "CALIBRATED" }
            invalidate(); return true
        }
        return true
    }
    private fun startGame() {
        walls.clear(); score = 0; lives = 3; streak = 0; passed = 0; spawn = 0f; time = 0f
        gameOver = false; running = true; calibrated = true
        anchorX = tilt; anchorY = pitch
        repeat(3) { walls.add(makeWall(0.45f + it * .55f)) }
        last = System.nanoTime(); status = "GO!"
        postInvalidateOnAnimation()
    }
    private fun makeWall(z: Float): Wall {
        val type = passed % 3
        return Wall(type, z, (passed * 1.37f), passed >= 10)
    }
    override fun onDraw(c: Canvas) {
        super.onDraw(c)
        c.drawColor(Color.rgb(5, 9, 20))
        val cx = w / 2f
        // Neon tunnel perspective
        p.style = Paint.Style.STROKE; p.strokeWidth = 3f; p.color = Color.rgb(20, 75, 95)
        for (i in 0..5) {
            val inset = i * w * .075f
            c.drawRect(inset, h*.22f+inset*.35f, w-inset, h*.78f-inset*.35f, p)
        }
        p.style = Paint.Style.FILL
        p.color = Color.WHITE; p.textAlign = Paint.Align.CENTER; p.textSize = w*.055f; p.typeface = Typeface.create("sans-serif-black", Typeface.BOLD)
        c.drawText("DODGE WITH YOUR PHONE", cx, h*.075f, p)
        p.textSize = w*.035f; p.color = cyan
        c.drawText("SCORE  $score       BEST  $best       LIVES  $lives", cx, h*.12f, p)
        val playerX = (cx - (tilt-anchorX)*w*.085f).coerceIn(w*.15f,w*.85f)
        val duck = (pitch-anchorY) > 2.3f
        val playerY = h*.72f + if (duck) h*.08f else 0f
        // approaching walls
        walls.forEach { wall ->
            val depth = (1f-wall.z).coerceIn(0f,1f)
            val scale = .25f + depth*.85f
            val center = cx + if (wall.moving) sin(time*2.2f+wall.phase)*w*.16f*depth else 0f
            val gapW = w*.31f*scale
            val gapH = h*.20f*scale
            val y = h*.47f
            p.color = red
            when (wall.gap) {
                0 -> { c.drawRect(0f,y-gapH,center-gapW/2f,y+gapH,p); c.drawRect(center+gapW/2f,y-gapH,w,y+gapH,p) }
                1 -> { c.drawRect(0f,y-gapH,center-gapW/2f,y+gapH,p); c.drawRect(center+gapW/2f,y-gapH,w,y+gapH,p) }
                else -> { c.drawRect(0f,y-gapH,w,y-gapH*.45f,p) }
            }
            p.color = cyan; p.style = Paint.Style.STROKE; p.strokeWidth = 4f
            c.drawRoundRect(center-gapW/2f,y-gapH,center+gapW/2f,y+gapH,14f,14f,p); p.style=Paint.Style.FILL
            p.color = Color.WHITE; p.textSize = w*.04f
            c.drawText(if(wall.gap==0) "LEAN RIGHT" else if(wall.gap==1) "LEAN LEFT" else "DUCK", center, y, p)
        }
        // player indicator
        p.color = cyan; c.drawCircle(playerX,playerY,w*.035f,p)
        p.color = Color.WHITE; p.textSize = w*.03f; c.drawText(if(duck) "DUCK" else "YOU",playerX,playerY-w*.06f,p)
        p.textSize = w*.032f; c.drawText("WALL  ${min(passed+1,28)} / 28",cx,h*.9f,p)
        if (running) {
            val now=System.nanoTime(); val dt=((now-last)/1e9).toFloat().coerceIn(0f,.05f); last=now; time+=dt; spawn+=dt
            val speed=1.05f * when { passed<4 -> 1f; passed<10 -> 1.5f; passed<15 -> 1.8f; else -> 2.4f }
            walls.forEach { it.z -= dt*speed*.38f }
            val hit=walls.filter { it.z<=0f }
            hit.forEach { wall ->
                val center=cx+if(wall.moving) sin(time*2.2f+wall.phase)*w*.16f else 0f
                val safeX=abs(playerX-center)<w*.155f
                val safeY=if(wall.gap==2) duck else true
                if(safeX && safeY) { streak++; score+=(100+if(abs(playerX-center)<w*.06f)50 else 0)*min(1+streak/5,4) }
                else { lives--; streak=0 }
                passed++
                if(passed==4 || passed==10 || passed==15 || passed==28) score+=500*(if(passed<=4)1 else if(passed<=10)2 else if(passed<=15)3 else 4)
                walls.remove(wall)
            }
            if (lives<=0 || passed>=28) {
                running=false; gameOver=true
                if(score>best) prefs.edit().putInt("best",score).apply()
            }
            if (spawn>1.35f && passed+walls.size<28) { walls.add(makeWall(1f)); spawn=0f }
            postInvalidateOnAnimation()
        } else {
            p.color=Color.WHITE; p.textAlign=Paint.Align.CENTER; p.textSize=w*.052f
            c.drawText(if(gameOver) "GAME OVER" else "READY?",cx,h*.43f,p)
            p.textSize=w*.034f
            c.drawText(if(gameOver) "TAP TO PLAY AGAIN" else "TAP TO START  •  TILT TO CALIBRATE",cx,h*.49f,p)
            c.drawText("Tilt left / right to dodge. Tilt forward to duck.",cx,h*.54f,p)
        }
    }
}
