package com.example.myapplication

import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.*
import androidx.appcompat.app.AppCompatActivity

class MainActivity : AppCompatActivity() {

    private lateinit var gameView: GameView
    private lateinit var scoreText: TextView
    private lateinit var livesText: TextView
    private lateinit var levelText: TextView
    private lateinit var messageText: TextView
    private lateinit var startBtn: Button

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val root = FrameLayout(this).apply {
            setBackgroundColor(Color.parseColor("#1a1a2e"))
        }

        // ゲームビュー（全画面）
        gameView = GameView(this)
        root.addView(gameView, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.MATCH_PARENT
        ))

        // HUD（上部にオーバーレイ）
        val hud = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 48, 0, 8)
        }
        fun hudLabel(text: String) = TextView(this).apply {
            this.text = text; textSize = 14f; setTextColor(Color.parseColor("#aaaaaa"))
        }
        fun hudValue() = TextView(this).apply {
            text = "0"; textSize = 14f; setTextColor(Color.WHITE)
            setPadding(4, 0, 24, 0)
        }
        val scoreLbl = hudLabel("スコア: "); scoreText = hudValue()
        val livesLbl = hudLabel("残機: ");  livesText = hudValue().also { it.text = "3" }
        val levelLbl = hudLabel("レベル: "); levelText = hudValue().also { it.text = "1" }
        hud.addView(scoreLbl); hud.addView(scoreText)
        hud.addView(livesLbl); hud.addView(livesText)
        hud.addView(levelLbl); hud.addView(levelText)
        root.addView(hud, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.TOP
        ))

        // メッセージ（中央下部にオーバーレイ）
        messageText = TextView(this).apply {
            text = "タップでスタート"
            textSize = 18f; gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#e94560"))
        }
        root.addView(messageText, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.MATCH_PARENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.CENTER
        ))

        // スタートボタン（下部にオーバーレイ）
        startBtn = Button(this).apply {
            text = "スタート"
            textSize = 16f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#e94560"))
            setPadding(48, 12, 48, 12)
        }
        root.addView(startBtn, FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT,
            Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        ).apply { bottomMargin = 64 })

        setContentView(root)

        // コールバック設定
        gameView.onHudChanged = {
            runOnUiThread {
                scoreText.text = gameView.score.toString()
                livesText.text = gameView.lives.toString()
                levelText.text = gameView.level.toString()
            }
        }
        gameView.onMessage = { msg ->
            runOnUiThread {
                messageText.text = msg
                if (gameView.lives <= 0) {
                    startBtn.text = "もう一度"
                    startBtn.visibility = View.VISIBLE
                } else if (msg.isEmpty()) {
                    startBtn.visibility = View.INVISIBLE
                }
            }
        }

        startBtn.setOnClickListener {
            gameView.startGame()
            startBtn.visibility = View.INVISIBLE
        }
    }
}
