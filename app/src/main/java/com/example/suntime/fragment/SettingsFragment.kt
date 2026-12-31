package com.example.suntime.fragment

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.example.suntime.R
import com.example.suntime.databinding.FragmentSettingsBinding
import com.example.suntime.util.ScreenInfoReader
import com.example.suntime.util.SettingsStore

class SettingsFragment : Fragment() {

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!

    /** 当前主题模式，供分段栏渲染与去重使用。 */
    private var themeMode = SettingsStore.THEME_SYSTEM

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val ctx = requireContext()

        // 设备信息（只读）：读取屏幕分辨率 / DPI / 密度 / 窗口尺寸等级
        val info = ScreenInfoReader.read(ctx)
        binding.tvDeviceResolution.text = "分辨率：${info.resolution}（${info.widthDp} × ${info.heightDp} dp）"
        binding.tvDeviceDpi.text = "密度：${info.densityLabel}"
        binding.tvDeviceDensity.text = "scaleDensity：${String.format(java.util.Locale.CHINA, "%.2f", info.scaledDensity)}（文字随系统字号缩放）"
        binding.tvDeviceSizeClass.text = "窗口尺寸等级：${info.sizeClass.label}（宽 ${info.widthDp}dp）"

        // 主题：分段栏点选即生效，不再需要"保存"这一步
        themeMode = SettingsStore.getThemeMode(ctx)
        renderThemeChips()
        binding.chipThemeSystem.setOnClickListener { chooseTheme(SettingsStore.THEME_SYSTEM) }
        binding.chipThemeLight.setOnClickListener { chooseTheme(SettingsStore.THEME_LIGHT) }
        binding.chipThemeDark.setOnClickListener { chooseTheme(SettingsStore.THEME_DARK) }

        // 回填已保存的 Key（原始用户输入，便于查看/修改）
        binding.etAmap.setText(SettingsStore.getRawAmapKey(ctx))
        binding.etTencent.setText(SettingsStore.getRawTencentKey(ctx))
        binding.etTencentSk.setText(SettingsStore.getRawTencentSk(ctx))
        binding.etBaidu.setText(SettingsStore.getRawBaiduKey(ctx))

        binding.btnSave.setOnClickListener {
            val amap = binding.etAmap.text.toString().trim()
            val tencent = binding.etTencent.text.toString().trim()
            val tencentSk = binding.etTencentSk.text.toString().trim()
            val baidu = binding.etBaidu.text.toString().trim()

            SettingsStore.setAmapKey(ctx, amap)
            SettingsStore.setTencentKey(ctx, tencent)
            SettingsStore.setTencentSk(ctx, tencentSk)
            SettingsStore.setBaiduKey(ctx, baidu)

            Toast.makeText(ctx, getString(R.string.settings_saved), Toast.LENGTH_SHORT).show()
        }
    }

    /** 切换主题：先落盘再应用，Activity 重建后分段栏仍是选中态。 */
    private fun chooseTheme(mode: Int) {
        if (mode == themeMode) return
        themeMode = mode
        SettingsStore.setThemeMode(requireContext(), mode)
        renderThemeChips()
        AppCompatDelegate.setDefaultNightMode(SettingsStore.toNightMode(mode))
    }

    private fun renderThemeChips() {
        styleChip(binding.chipThemeSystem, themeMode == SettingsStore.THEME_SYSTEM)
        styleChip(binding.chipThemeLight, themeMode == SettingsStore.THEME_LIGHT)
        styleChip(binding.chipThemeDark, themeMode == SettingsStore.THEME_DARK)
    }

    /** 与日历"年 / 月 / 日"切换同一套选中样式，全局控件语言一致。 */
    private fun styleChip(chip: TextView, selected: Boolean) {
        val ctx = requireContext()
        if (selected) {
            chip.setBackgroundResource(R.drawable.bg_segment_sel)
            chip.setTextColor(ContextCompat.getColor(ctx, R.color.on_primary))
        } else {
            chip.background = null
            chip.setTextColor(ContextCompat.getColor(ctx, R.color.text_secondary))
        }
    }

    override fun onDestroyView() {
        super.onDestroyView()
        _binding = null
    }
}
