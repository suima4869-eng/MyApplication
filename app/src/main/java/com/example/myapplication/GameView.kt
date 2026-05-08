package com.example.myapplication

import android.content.Context
import android.graphics.*
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import kotlin.math.*
import kotlin.random.Random

class GameView(context: Context) : SurfaceView(context), SurfaceHolder.Callback, Runnable {

    private var thread: Thread? = null
    private var running = false

    // ゲーム状態
    enum class State { IDLE, PLAYING, GAMEOVER, CLEAR }
    private var state = State.IDLE
    var score = 0; var lives = 3; var level = 1
    var onHudChanged: (() -> Unit)? = null
    var onMessage: ((String) -> Unit)? = null

    // サイズ（onSizeChanged で確定）
    private var W = 0f; private var H = 0f

    // ゲームオブジェクト
    private data class Block(
        var x: Float, var y: Float, val w: Float, val h: Float,
        var hp: Int, val color: Int, val shadowColor: Int,
        val title: String, var cracked: Boolean = false, var alive: Boolean = true
    )
    private data class Ball(
        var x: Float, var y: Float, var vx: Float, var vy: Float,
        val r: Float, var onPaddle: Boolean = true
    )
    private data class Particle(
        var x: Float, var y: Float, var vx: Float, var vy: Float,
        var life: Float, val color: Int, var size: Float
    )
    private data class Paddle(var x: Float, var y: Float, val w: Float, val h: Float)

    private var ball = Ball(0f, 0f, 0f, 0f, 0f)
    private var paddle = Paddle(0f, 0f, 0f, 0f)
    private val blocks = mutableListOf<Block>()
    private val particles = mutableListOf<Particle>()
    private var touchX = 0f
    private var startTime = System.currentTimeMillis()
    private var clearTime = 0L

    private val BLOG_TITLES = listOf(
        "Hello World", "React Hooks", "Git 完全版", "CSS Grid",
        "TypeScript", "API 設計", "Docker 入門", "Node.js",
        "Vue.js", "TDD", "UX Design", "SQL 最適化",
        "セキュリティ", "CI/CD", "Rust 入門", "Go 言語",
        "Linux Cmd", "WebGL"
    )
    private val BLOCK_COLORS = listOf(
        Pair(Color.parseColor("#e94560"), Color.parseColor("#9b1f35")),
        Pair(Color.parseColor("#0f3460"), Color.parseColor("#071d3a")),
        Pair(Color.parseColor("#533483"), Color.parseColor("#2e1c4a")),
        Pair(Color.parseColor("#06623b"), Color.parseColor("#033020")),
        Pair(Color.parseColor("#b5451b"), Color.parseColor("#6e2a10"))
    )

    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; textAlign = Paint.Align.CENTER
    }

    init {
        holder.addCallback(this)
        isFocusable = true
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        running = true
        thread = Thread(this).apply { start() }
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        W = width.toFloat(); H = height.toFloat()
        touchX = W / 2
        if (state == State.IDLE) setupIdle()
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        running = false
        thread?.join()
    }

    private fun setupIdle() {
        val paddleW = W * 0.22f; val paddleH = H * 0.025f
        paddle = Paddle(W / 2 - paddleW / 2, H - H * 0.08f, paddleW, paddleH)
        val r = W * 0.025f
        ball = Ball(W / 2, paddle.y - r - 2, 0f, 0f, r, onPaddle = true)
    }

    fun startGame() {
        if (W == 0f) return
        score = 0; lives = 3; level = 1
        onHudChanged?.invoke()
        initLevel()
        state = State.PLAYING
        onMessage?.invoke("タップしてボールを発射")
    }

    private fun initLevel() {
        val paddleW = W * 0.22f; val paddleH = H * 0.025f
        paddle = Paddle(W / 2 - paddleW / 2, H - H * 0.08f, paddleW, paddleH)
        val r = W * 0.025f
        val speed = (W * 0.007f) + (level - 1) * (W * 0.001f)
        val angle = if (Random.nextBoolean()) 1f else -1f
        ball = Ball(W / 2, paddle.y - r - 2, speed * angle, -speed, r, onPaddle = true)
        particles.clear()
        blocks.clear()

        val cols = 5; val rows = 4
        val bw = W * 0.16f; val bh = H * 0.055f
        val padX = W * 0.015f; val padY = H * 0.012f
        val totalW = cols * bw + (cols - 1) * padX
        val offsetX = (W - totalW) / 2
        val offsetY = H * 0.08f
        var titleIdx = 0
        for (r2 in 0 until rows) {
            for (c in 0 until cols) {
                val (bg, shadow) = BLOCK_COLORS[r2 % BLOCK_COLORS.size]
                blocks.add(Block(
                    x = offsetX + c * (bw + padX),
                    y = offsetY + r2 * (bh + padY),
                    w = bw, h = bh,
                    hp = if (r2 == 0) 2 else 1,
                    color = bg, shadowColor = shadow,
                    title = BLOG_TITLES[titleIdx % BLOG_TITLES.size]
                ).also { titleIdx++ })
            }
        }
    }

    // ゲームループ
    override fun run() {
        val targetFps = 60L
        val frameTime = 1000L / targetFps
        while (running) {
            val start = System.currentTimeMillis()
            update()
            val canvas = holder.lockCanvas()
            if (canvas != null) {
                try { drawGame(canvas) } finally { holder.unlockCanvasAndPost(canvas) }
            }
            val elapsed = System.currentTimeMillis() - start
            if (elapsed < frameTime) Thread.sleep(frameTime - elapsed)
        }
    }

    private fun update() {
        updateParticles()
        if (state == State.CLEAR) {
            if (System.currentTimeMillis() - clearTime > 2000) {
                initLevel(); state = State.PLAYING; onMessage?.invoke("タップしてボールを発射")
            }
            return
        }
        if (state != State.PLAYING) return

        // パドル移動
        paddle.x = (touchX - paddle.w / 2).coerceIn(0f, W - paddle.w)

        if (ball.onPaddle) {
            ball.x = paddle.x + paddle.w / 2
            ball.y = paddle.y - ball.r - 2
            return
        }

        ball.x += ball.vx; ball.y += ball.vy

        // 壁反射
        if (ball.x - ball.r < 0) { ball.x = ball.r; ball.vx = abs(ball.vx) }
        if (ball.x + ball.r > W) { ball.x = W - ball.r; ball.vx = -abs(ball.vx) }
        if (ball.y - ball.r < 0) { ball.y = ball.r; ball.vy = abs(ball.vy) }

        // パドル衝突
        if (ball.vy > 0 &&
            ball.y + ball.r >= paddle.y &&
            ball.y + ball.r <= paddle.y + paddle.h + abs(ball.vy) &&
            ball.x >= paddle.x && ball.x <= paddle.x + paddle.w
        ) {
            ball.y = paddle.y - ball.r
            val hit = (ball.x - (paddle.x + paddle.w / 2)) / (paddle.w / 2)
            val speed = hypot(ball.vx, ball.vy)
            val angle = hit * (PI.toFloat() / 3)
            ball.vx = speed * sin(angle); ball.vy = -speed * cos(angle)
        }

        // ボール落下
        if (ball.y - ball.r > H) {
            lives--; onHudChanged?.invoke()
            if (lives <= 0) {
                state = State.GAMEOVER
                onMessage?.invoke("ゲームオーバー"); return
            }
            ball.onPaddle = true
            onMessage?.invoke("タップしてボールを発射")
        }

        // ブロック衝突
        for (b in blocks) {
            if (!b.alive) continue
            if (circleRect(ball, b)) {
                b.hp--
                if (b.hp <= 0) {
                    b.alive = false
                    score += 10 * level; onHudChanged?.invoke()
                    spawnParticles(b.x + b.w / 2, b.y + b.h / 2, b.color)
                } else {
                    b.cracked = true
                }
                resolveBlockBounce(ball, b); break
            }
        }

        // クリア判定
        if (blocks.all { !it.alive }) {
            state = State.CLEAR
            score += 100 * level; onHudChanged?.invoke()
            onMessage?.invoke("レベル ${level} クリア！ +100ボーナス")
            level++
            clearTime = System.currentTimeMillis()
        }
    }

    private fun circleRect(ball: Ball, b: Block): Boolean {
        val cx = ball.x.coerceIn(b.x, b.x + b.w)
        val cy = ball.y.coerceIn(b.y, b.y + b.h)
        val dx = ball.x - cx; val dy = ball.y - cy
        return dx * dx + dy * dy < ball.r * ball.r
    }

    private fun resolveBlockBounce(ball: Ball, b: Block) {
        val overlapL = (ball.x + ball.r) - b.x
        val overlapR = (b.x + b.w) - (ball.x - ball.r)
        val overlapT = (ball.y + ball.r) - b.y
        val overlapB = (b.y + b.h) - (ball.y - ball.r)
        val minH = min(overlapL, overlapR); val minV = min(overlapT, overlapB)
        if (minH < minV) ball.vx = if (overlapL < overlapR) -abs(ball.vx) else abs(ball.vx)
        else ball.vy = if (overlapT < overlapB) -abs(ball.vy) else abs(ball.vy)
    }

    private fun spawnParticles(x: Float, y: Float, color: Int) {
        repeat(16) {
            val angle = Random.nextFloat() * PI.toFloat() * 2
            val speed = 2f + Random.nextFloat() * 4f
            particles.add(Particle(x, y, cos(angle) * speed, sin(angle) * speed, 1f, color, 4f + Random.nextFloat() * 4f))
        }
    }

    private fun updateParticles() {
        for (p in particles) { p.x += p.vx; p.y += p.vy; p.vy += 0.15f; p.life -= 0.03f }
        particles.removeAll { it.life <= 0 }
    }

    // 描画
    private fun drawGame(canvas: Canvas) {
        canvas.drawColor(Color.parseColor("#16213e"))
        drawGrid(canvas)
        for (b in blocks) if (b.alive) drawBlock(canvas, b)
        for (p in particles) drawParticle(canvas, p)
        drawPaddle(canvas)
        drawBall(canvas)
    }

    private fun drawGrid(canvas: Canvas) {
        paint.color = Color.argb(10, 255, 255, 255); paint.strokeWidth = 1f
        paint.style = Paint.Style.STROKE
        var x = 0f; while (x < W) { canvas.drawLine(x, 0f, x, H, paint); x += 40f }
        var y = 0f; while (y < H) { canvas.drawLine(0f, y, W, y, paint); y += 40f }
        paint.style = Paint.Style.FILL
    }

    private fun drawBlock(canvas: Canvas, b: Block) {
        // 影
        paint.color = b.shadowColor
        canvas.drawRect(b.x + 3, b.y + 3, b.x + b.w + 3, b.y + b.h + 3, paint)
        // 本体
        paint.color = if (b.cracked) blendColor(b.color, Color.GRAY, 0.4f) else b.color
        canvas.drawRect(b.x, b.y, b.x + b.w, b.y + b.h, paint)
        // ひび
        if (b.cracked) {
            paint.color = Color.argb(120, 0, 0, 0); paint.strokeWidth = 1.5f
            paint.style = Paint.Style.STROKE
            val p = Path()
            p.moveTo(b.x + b.w * 0.3f, b.y)
            p.lineTo(b.x + b.w * 0.5f, b.y + b.h * 0.5f)
            p.lineTo(b.x + b.w * 0.7f, b.y + b.h)
            canvas.drawPath(p, paint)
            paint.style = Paint.Style.FILL
        }
        // 光沢
        val gloss = LinearGradient(b.x, b.y, b.x, b.y + b.h / 2,
            Color.argb(60, 255, 255, 255), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        paint.shader = gloss
        canvas.drawRect(b.x, b.y, b.x + b.w, b.y + b.h / 2, paint)
        paint.shader = null
        // テキスト
        textPaint.textSize = b.h * 0.38f
        textPaint.color = Color.WHITE
        canvas.drawText(b.title, b.x + b.w / 2, b.y + b.h / 2 + textPaint.textSize / 3, textPaint)
    }

    private fun drawPaddle(canvas: Canvas) {
        val p = paddle
        paint.color = Color.argb(80, 233, 69, 96)
        canvas.drawRoundRect(p.x + 2, p.y + 4, p.x + p.w + 2, p.y + p.h + 4, p.h / 2, p.h / 2, paint)
        val grad = LinearGradient(p.x, p.y, p.x, p.y + p.h,
            Color.parseColor("#ff6b81"), Color.parseColor("#e94560"), Shader.TileMode.CLAMP)
        paint.shader = grad
        canvas.drawRoundRect(p.x, p.y, p.x + p.w, p.y + p.h, p.h / 2, p.h / 2, paint)
        paint.shader = null
        paint.color = Color.argb(80, 255, 255, 255)
        canvas.drawRoundRect(p.x + 6, p.y + 2, p.x + p.w - 6, p.y + p.h / 2, p.h / 4, p.h / 4, paint)
    }

    private fun drawBall(canvas: Canvas) {
        val b = ball
        val t = ((System.currentTimeMillis() - startTime) / 300f)
        val hue = (t * 60f) % 360f
        // グロー
        val glow = RadialGradient(b.x, b.y, b.r * 3,
            Color.HSVToColor(100, floatArrayOf(hue, 1f, 1f)),
            Color.TRANSPARENT, Shader.TileMode.CLAMP)
        paint.shader = glow
        canvas.drawCircle(b.x, b.y, b.r * 3, paint)
        paint.shader = null
        // 本体（虹色）
        val colors = IntArray(7) { Color.HSVToColor(floatArrayOf((hue + it * 50f) % 360f, 1f, 1f)) }
        val positions = FloatArray(7) { it / 6f }
        val rainbow = LinearGradient(b.x - b.r, b.y - b.r, b.x + b.r, b.y + b.r,
            colors, positions, Shader.TileMode.CLAMP)
        paint.shader = rainbow
        canvas.drawCircle(b.x, b.y, b.r, paint)
        paint.shader = null
        // 光沢
        paint.color = Color.argb(115, 255, 255, 255)
        canvas.drawCircle(b.x - b.r * 0.3f, b.y - b.r * 0.3f, b.r * 0.35f, paint)
    }

    private fun drawParticle(canvas: Canvas, p: Particle) {
        paint.color = Color.argb((p.life * 255).toInt(), Color.red(p.color), Color.green(p.color), Color.blue(p.color))
        canvas.drawCircle(p.x, p.y, p.size * p.life, paint)
    }

    private fun blendColor(c1: Int, c2: Int, t: Float): Int {
        val r = (Color.red(c1) + (Color.red(c2) - Color.red(c1)) * t).toInt()
        val g = (Color.green(c1) + (Color.green(c2) - Color.green(c1)) * t).toInt()
        val b = (Color.blue(c1) + (Color.blue(c2) - Color.blue(c1)) * t).toInt()
        return Color.rgb(r, g, b)
    }

    // タッチ入力
    override fun onTouchEvent(event: MotionEvent): Boolean {
        touchX = event.x
        if (event.action == MotionEvent.ACTION_DOWN) {
            when (state) {
                State.IDLE -> {} // startGame() はボタンから
                State.PLAYING -> if (ball.onPaddle) {
                    ball.onPaddle = false; onMessage?.invoke("")
                }
                State.GAMEOVER -> {} // startGame() はボタンから
                else -> {}
            }
        }
        return true
    }
}
