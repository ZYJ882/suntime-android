package com.example.suntime

import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import com.example.suntime.databinding.ActivityTimerBinding
import java.util.Locale

/**
 * 计时器（倒计时）页面：时/分/秒输入 → 开始/暂停/继续/重置。
 *
 * 操作逻辑（1.11.5 重做）：
 * - 计时基于「绝对结束时刻」（elapsedRealtime 基准），不再依赖 CountDownTimer 的
 *   单次时长。旋屏、切后台、进程重建后都能按真实经过时间续算，不会停住或归零。
 * - 用明确的状态（运行 / 暂停 / 结束）驱动按钮与输入框：运行中锁定输入，
 *   避免「改了时长却不影响当前倒计时」的困惑；只有重置后才重新可编辑。
 * - 结束时同时给声音、震动与文字提示，切到别处也不会漏掉。
 */
class TimerActivity : AppCompatActivity() {

    private lateinit var binding: ActivityTimerBinding
    private val handler = Handler(Looper.getMainLooper())

    /** 暂停/停止时保存的剩余时长。 */
    private var remainingMs = 0L
    /** 运行时记录结束时刻（SystemClock.elapsedRealtime 基准）。 */
    private var endAtMs = 0L
    private var running = false
    private var finished = false

    /** 上次显示的整秒，避免同一秒内重复 setText。 */
    private var lastShownSec = -1L
    private var toneGen: ToneGenerator? = null

    private val tick = object : Runnable {
        override fun run() {
            if (!running) return
            val rem = endAtMs - SystemClock.elapsedRealtime()
            if (rem <= 0L) {
                onFinished()
                return
            }
            remainingMs = rem
            updateDisplay(rem)
            handler.postDelayed(this, TICK_INTERVAL)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityTimerBinding.inflate(layoutInflater)
        setContentView(binding.root)

        savedInstanceState?.let {
            remainingMs = it.getLong(KEY_REMAIN, 0L)
            endAtMs = it.getLong(KEY_END_AT, 0L)
            running = it.getBoolean(KEY_RUNNING, false)
            finished = it.getBoolean(KEY_FINISHED, false)
        }

        binding.btnBack.setOnClickListener { finish() }
        binding.btnStartPause.setOnClickListener { if (running) pause() else start() }
        binding.btnReset.setOnClickListener { reset() }

        applyInputEnabled()
        updateDisplay(if (running) (endAtMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L) else remainingMs)
        updateButton()

        // 重建后若仍在倒计时，重新挂起 tick；结束时刻已过则立即结算。
        if (running) scheduleTick()
    }

    private fun readInputMs(): Long {
        val h = binding.etHours.text.toString().toLongOrNull() ?: 0L
        val m = binding.etMinutes.text.toString().toLongOrNull() ?: 0L
        val s = binding.etSeconds.text.toString().toLongOrNull() ?: 0L
        return ((h * 3600 + m * 60 + s) * 1000L).coerceAtLeast(0L)
    }

    private fun start() {
        if (running) return
        if (remainingMs <= 0L) {
            remainingMs = readInputMs()
            if (remainingMs <= 0L) {
                Toast.makeText(this, R.string.timer_input_hint, Toast.LENGTH_SHORT).show()
                return
            }
        }
        finished = false
        endAtMs = SystemClock.elapsedRealtime() + remainingMs
        running = true
        applyInputEnabled()
        updateButton()
        updateDisplay(remainingMs)
        scheduleTick()
    }

    private fun pause() {
        if (!running) return
        remainingMs = (endAtMs - SystemClock.elapsedRealtime()).coerceAtLeast(0L)
        running = false
        handler.removeCallbacks(tick)
        updateDisplay(remainingMs)
        updateButton()
    }

    private fun reset() {
        running = false
        finished = false
        handler.removeCallbacks(tick)
        remainingMs = 0L
        endAtMs = 0L
        lastShownSec = -1L
        applyInputEnabled()
        updateDisplay(0L)
        updateButton()
    }

    private fun onFinished() {
        running = false
        finished = true
        handler.removeCallbacks(tick)
        remainingMs = 0L
        endAtMs = 0L
        applyInputEnabled()
        updateDisplay(0L)
        updateButton()
        alertFinished()
        Toast.makeText(this, R.string.timer_finished, Toast.LENGTH_LONG).show()
    }

    private fun scheduleTick() {
        handler.removeCallbacks(tick)
        handler.postDelayed(tick, TICK_INTERVAL)
    }

    /** 一旦进入倒计时（含暂停、结束）就锁定输入，重置后才重新可编辑。 */
    private fun applyInputEnabled() {
        val editable = !running && !finished && remainingMs <= 0L
        binding.etHours.isEnabled = editable
        binding.etMinutes.isEnabled = editable
        binding.etSeconds.isEnabled = editable
    }

    private fun updateDisplay(ms: Long) {
        val totalSec = (ms + 999L) / 1000L
        if (totalSec == lastShownSec) return
        lastShownSec = totalSec
        val h = totalSec / 3600L
        val m = (totalSec % 3600L) / 60L
        val s = totalSec % 60L
        binding.tvTimer.text = String.format(Locale.CHINA, "%02d:%02d:%02d", h, m, s)
    }

    private fun updateButton() {
        binding.btnStartPause.setText(when {
            running -> R.string.timer_pause
            remainingMs > 0L -> R.string.timer_resume
            else -> R.string.timer_start
        })
    }

    /** 结束提示：震动 + 蜂鸣，切到后台也不会只靠一闪而过的 Toast。 */
    private fun alertFinished() {
        try {
            getSystemService(Vibrator::class.java)?.let { v ->
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 300, 200, 300), -1))
                } else {
                    @Suppress("DEPRECATION")
                    v.vibrate(longArrayOf(0, 300, 200, 300), -1)
                }
            }
        } catch (_: Exception) {
        }
        try {
            if (toneGen == null) toneGen = ToneGenerator(AudioManager.STREAM_ALARM, 80)
            toneGen?.startTone(ToneGenerator.TONE_PROP_BEEP, 300)
        } catch (_: Exception) {
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(KEY_REMAIN, remainingMs)
        outState.putLong(KEY_END_AT, endAtMs)
        outState.putBoolean(KEY_RUNNING, running)
        outState.putBoolean(KEY_FINISHED, finished)
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        toneGen?.release()
        toneGen = null
        super.onDestroy()
    }

    /** 返回时使用与进入对称的轻量转场。 */
    @Suppress("DEPRECATION")
    override fun finish() {
        super.finish()
        overridePendingTransition(R.anim.fade_in, R.anim.slide_out_right)
    }

    private companion object {
        const val TICK_INTERVAL = 200L
        const val KEY_REMAIN = "timer_remain"
        const val KEY_END_AT = "timer_end_at"
        const val KEY_RUNNING = "timer_running"
        const val KEY_FINISHED = "timer_finished"
    }
}
