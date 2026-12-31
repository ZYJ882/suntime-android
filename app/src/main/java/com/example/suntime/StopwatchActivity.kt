package com.example.suntime

import android.os.Bundle
import android.os.SystemClock
import android.view.Choreographer
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.example.suntime.databinding.ActivityStopwatchBinding
import java.util.Locale

/**
 * 秒表页面：开始/暂停/继续/重置 + 计次（分段）。
 *
 * 操作逻辑（1.11.5 重做）：
 * - 用 SystemClock.elapsedRealtime() 作为单调时钟，息屏、切后台、旋屏都不影响计时；
 *   旋转/进程重建后从保存的起点续算，不会归零。
 * - 新增「计次」：记录总时间与相对上次的分段，重置时一并清空。
 * - 刷新由 Choreographer 逐帧驱动并与 vsync 对齐，页面不可见立即停帧。
 */
class StopwatchActivity : AppCompatActivity() {

    private lateinit var binding: ActivityStopwatchBinding
    private lateinit var choreographer: Choreographer

    private var running = false
    private var accumulatedMs = 0L
    private var startedAt = 0L

    /** 上次显示的文本，内容未变则不 setText。 */
    private var lastText = ""

    private data class Lap(val totalMs: Long, val splitMs: Long)
    private val laps = ArrayList<Lap>()

    private val frameCallback = object : Choreographer.FrameCallback {
        override fun doFrame(frameTimeNanos: Long) {
            updateDisplay()
            if (running) choreographer.postFrameCallback(this)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityStopwatchBinding.inflate(layoutInflater)
        setContentView(binding.root)
        choreographer = Choreographer.getInstance()

        savedInstanceState?.let {
            accumulatedMs = it.getLong(KEY_ACCUMULATED, 0L)
            startedAt = it.getLong(KEY_STARTED_AT, 0L)
            running = it.getBoolean(KEY_RUNNING, false)
            val totals = it.getLongArray(KEY_LAP_TOTAL)
            val splits = it.getLongArray(KEY_LAP_SPLIT)
            if (totals != null) {
                for (i in totals.indices) {
                    laps.add(Lap(totals[i], splits?.getOrElse(i) { 0L } ?: 0L))
                }
            }
        }

        binding.btnBack.setOnClickListener { finish() }
        binding.btnStartPause.setOnClickListener { if (running) pause() else start() }
        binding.btnReset.setOnClickListener { reset() }
        binding.btnLap.setOnClickListener { addLap() }

        renderLaps()
        updateDisplay()
        updateButton()

        if (running) {
            choreographer.removeFrameCallback(frameCallback)
            choreographer.postFrameCallback(frameCallback)
        }
    }

    private fun start() {
        if (running) return
        startedAt = SystemClock.elapsedRealtime()
        running = true
        choreographer.removeFrameCallback(frameCallback)
        choreographer.postFrameCallback(frameCallback)
        updateButton()
    }

    private fun pause() {
        if (!running) return
        accumulatedMs += SystemClock.elapsedRealtime() - startedAt
        running = false
        choreographer.removeFrameCallback(frameCallback)
        updateDisplay()
        updateButton()
    }

    private fun reset() {
        running = false
        choreographer.removeFrameCallback(frameCallback)
        accumulatedMs = 0L
        startedAt = 0L
        lastText = ""
        laps.clear()
        renderLaps()
        updateDisplay()
        updateButton()
    }

    /** 记录一次分段；未开始计时时点击无意义，直接忽略。 */
    private fun addLap() {
        val now = elapsedMs()
        if (now <= 0L) return
        val prev = laps.lastOrNull()?.totalMs ?: 0L
        laps.add(Lap(now, now - prev))
        renderLaps()
    }

    private fun elapsedMs(): Long =
        accumulatedMs + if (running) SystemClock.elapsedRealtime() - startedAt else 0L

    private fun updateDisplay() {
        val text = format(elapsedMs())
        if (text != lastText) {
            lastText = text
            binding.tvStopwatch.text = text
        }
    }

    private fun format(ms: Long): String {
        val totalSec = ms / 1000L
        val h = totalSec / 3600L
        val m = (totalSec % 3600L) / 60L
        val s = totalSec % 60L
        val cs = (ms % 1000L) / 10L
        return String.format(Locale.CHINA, "%02d:%02d:%02d.%02d", h, m, s, cs)
    }

    private fun renderLaps() {
        binding.llLaps.removeAllViews()
        binding.tvLapHint.visibility = if (laps.isEmpty()) View.VISIBLE else View.GONE
        val pad = (6 * resources.displayMetrics.density).toInt()
        for ((i, lap) in laps.withIndex()) {
            val row = TextView(this).apply {
                text = getString(R.string.stopwatch_lap_row, i + 1, format(lap.totalMs), format(lap.splitMs))
                textSize = 14f
                includeFontPadding = false
                setTextColor(ContextCompat.getColor(context, R.color.text_secondary))
                setPadding(0, pad, 0, pad)
            }
            binding.llLaps.addView(row)
        }
    }

    private fun updateButton() {
        binding.btnStartPause.setText(when {
            running -> R.string.stopwatch_pause
            accumulatedMs > 0L -> R.string.stopwatch_resume
            else -> R.string.stopwatch_start
        })
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putLong(KEY_ACCUMULATED, accumulatedMs)
        outState.putLong(KEY_STARTED_AT, startedAt)
        outState.putBoolean(KEY_RUNNING, running)
        outState.putLongArray(KEY_LAP_TOTAL, laps.map { it.totalMs }.toLongArray())
        outState.putLongArray(KEY_LAP_SPLIT, laps.map { it.splitMs }.toLongArray())
    }

    override fun onDestroy() {
        choreographer.removeFrameCallback(frameCallback)
        super.onDestroy()
    }

    /** 返回时使用与进入对称的轻量转场。 */
    @Suppress("DEPRECATION")
    override fun finish() {
        super.finish()
        overridePendingTransition(R.anim.fade_in, R.anim.slide_out_right)
    }

    private companion object {
        const val KEY_ACCUMULATED = "sw_accumulated"
        const val KEY_STARTED_AT = "sw_started_at"
        const val KEY_RUNNING = "sw_running"
        const val KEY_LAP_TOTAL = "sw_lap_total"
        const val KEY_LAP_SPLIT = "sw_lap_split"
    }
}
