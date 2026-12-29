package com.hibox.carlauncher

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.card.MaterialCardView

class MainActivity : AppCompatActivity() {

    private lateinit var rootContainer: FrameLayout
    private lateinit var viewPager: ViewPager2
    private lateinit var screenSaverOverlay: View
    private lateinit var pagerAdapter: LauncherPagerAdapter

    private val prefs by lazy { getSharedPreferences("launcher_v5", Context.MODE_PRIVATE) }
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    // v5 預設採用原廠深色車機座艙模式（最耐看、不刺眼），可一鍵切日間明亮模式
    var isDarkMode: Boolean = true
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableFullscreen()
        setContentView(R.layout.activity_main)

        rootContainer = findViewById(R.id.rootContainer)
        viewPager = findViewById(R.id.viewPager)
        screenSaverOverlay = findViewById(R.id.screenSaverOverlay)

        isDarkMode = prefs.getBoolean("dark_mode", true)
        applyRootBackground()

        screenSaverOverlay.setOnClickListener {
            screenSaverOverlay.visibility = View.GONE
        }

        pagerAdapter = LauncherPagerAdapter(this) { page ->
            viewPager.currentItem = page
        }
        viewPager.orientation = ViewPager2.ORIENTATION_HORIZONTAL
        viewPager.adapter = pagerAdapter

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (screenSaverOverlay.visibility == View.VISIBLE) {
                    screenSaverOverlay.visibility = View.GONE
                } else if (viewPager.currentItem != 0) {
                    viewPager.currentItem = 0
                }
            }
        })

        registerNetworkWatcher()
    }

    override fun onResume() {
        super.onResume()
        enableFullscreen()
        pagerAdapter.updateNetworkText(getNetworkStatusText())
        pagerAdapter.refreshAppsIfReady()
    }

    override fun onDestroy() {
        super.onDestroy()
        networkCallback?.let { cb ->
            try {
                connectivityManager?.unregisterNetworkCallback(cb)
            } catch (_: Exception) {
            }
        }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) enableFullscreen()
    }

    private fun enableFullscreen() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun applyRootBackground() {
        rootContainer.setBackgroundResource(
            if (isDarkMode) R.drawable.bg_oem_dark else R.drawable.bg_oem_day
        )
    }

    fun toggleThemeMode() {
        isDarkMode = !isDarkMode
        prefs.edit().putBoolean("dark_mode", isDarkMode).apply()
        applyRootBackground()
        pagerAdapter.applyThemeToHome(isDarkMode)
    }

    fun showScreenSaver() {
        screenSaverOverlay.visibility = View.VISIBLE
    }

    private fun registerNetworkWatcher() {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        connectivityManager = cm
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                runOnUiThread { pagerAdapter.updateNetworkText(getNetworkStatusText()) }
            }

            override fun onLost(network: Network) {
                runOnUiThread { pagerAdapter.updateNetworkText(getNetworkStatusText()) }
            }

            override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
                runOnUiThread { pagerAdapter.updateNetworkText(getNetworkStatusText()) }
            }
        }
        networkCallback = cb
        try {
            cm.registerDefaultNetworkCallback(cb)
        } catch (_: Exception) {
        }
    }

    fun adjustVolume(direction: Int) {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.adjustStreamVolume(
            AudioManager.STREAM_MUSIC,
            direction,
            AudioManager.FLAG_SHOW_UI
        )
    }

    // === Preferences Helpers ===
    fun getSlotPackage(slotKey: String, defaultPkg: String): String {
        return prefs.getString("${slotKey}_pkg", defaultPkg) ?: defaultPkg
    }

    fun saveSlotPackage(slotKey: String, pkg: String) {
        prefs.edit().putString("${slotKey}_pkg", pkg).apply()
    }

    fun getCustomText(key: String, defaultText: String): String {
        return prefs.getString("${key}_text", defaultText) ?: defaultText
    }

    fun getTextSizeSp(key: String, defaultSp: Float): Float {
        return prefs.getFloat("${key}_size", defaultSp)
    }

    fun getBoxWeight(key: String, defaultWeight: Float): Float {
        return prefs.getFloat("${key}_weight", defaultWeight)
    }

    fun getGlobalFontScale(): Float {
        return prefs.getFloat("global_font_scale", 1.0f)
    }

    fun saveCardStyle(key: String, text: String?, sizeSp: Float, weight: Float) {
        val ed = prefs.edit()
        if (text != null) ed.putString("${key}_text", text)
        ed.putFloat("${key}_size", sizeSp)
        ed.putFloat("${key}_weight", weight)
        ed.apply()
    }

    fun applyWeight(view: View, weight: Float) {
        val params = view.layoutParams as? LinearLayout.LayoutParams
        if (params != null) {
            params.weight = weight
            view.layoutParams = params
            view.parent?.requestLayout()
        }
    }

    fun applyScaledTextSize(tv: TextView, baseSp: Float) {
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, baseSp * getGlobalFontScale())
    }

    fun showCardCustomizeDialog(
        key: String,
        dialogTitle: String,
        allowTextEdit: Boolean,
        defaultText: String,
        defaultSp: Float,
        minSp: Int,
        maxSp: Int,
        defaultWeight: Float,
        weightLabel: String,
        allowAppBind: Boolean,
        targetBox: View,
        targetTexts: List<TextView>,
        onAfterChange: (() -> Unit)? = null
    ) {
        val scroll = ScrollView(this)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 28, 48, 16)
        }
        scroll.addView(container)

        val currentText = getCustomText(key, defaultText)
        val currentSize = getTextSizeSp(key, defaultSp)
        val currentWeight = getBoxWeight(key, defaultWeight)

        var etText: EditText? = null
        if (allowTextEdit) {
            container.addView(TextView(this).apply { text = "顯示文字：" })
            etText = EditText(this).apply {
                setText(currentText)
                setSingleLine(false)
                maxLines = 2
            }
            container.addView(etText)
        }

        val spRange = (maxSp - minSp).coerceAtLeast(1)
        val lblFont = TextView(this).apply {
            text = "文字大小：${currentSize.toInt()} sp"
            setPadding(0, 20, 0, 4)
        }
        val sbFont = SeekBar(this).apply {
            max = spRange
            progress = (currentSize.toInt() - minSp).coerceIn(0, spRange)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    lblFont.text = "文字大小：${p + minSp} sp"
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        container.addView(lblFont)
        container.addView(sbFont)

        val lblWeight = TextView(this).apply {
            text = "$weightLabel：${String.format("%.1f", currentWeight)}x"
            setPadding(0, 20, 0, 4)
        }
        val sbWeight = SeekBar(this).apply {
            max = 20
            progress = ((currentWeight * 10).toInt() - 5).coerceIn(0, 20)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val w = (p + 5) / 10f
                    lblWeight.text = "$weightLabel：${String.format("%.1f", w)}x"
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        container.addView(lblWeight)
        container.addView(sbWeight)

        var dialogRef: AlertDialog? = null

        if (allowAppBind) {
            val btnPickApp = Button(this).apply {
                text = "📱 更換此按鈕綁定的 App"
                setOnClickListener {
                    dialogRef?.dismiss()
                    showAppPicker(key) { _, pickedLabel ->
                        if (allowTextEdit) {
                            prefs.edit().putString("${key}_text", pickedLabel).apply()
                            targetTexts.firstOrNull()?.text = pickedLabel
                        }
                        onAfterChange?.invoke()
                    }
                }
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = 24 }
            container.addView(btnPickApp, lp)
        }

        dialogRef = AlertDialog.Builder(this)
            .setTitle("自訂 $dialogTitle")
            .setView(scroll)
            .setPositiveButton("套用") { _, _ ->
                val newText = if (allowTextEdit) etText?.text?.toString()?.ifBlank { defaultText } else null
                val newSp = (sbFont.progress + minSp).toFloat()
                val newW = (sbWeight.progress + 5) / 10f
                saveCardStyle(key, newText, newSp, newW)
                if (newText != null) targetTexts.firstOrNull()?.text = newText
                targetTexts.forEach { applyScaledTextSize(it, newSp) }
                applyWeight(targetBox, newW)
                onAfterChange?.invoke()
                Toast.makeText(this, "已更新 $dialogTitle", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("還原預設") { _, _ ->
                saveCardStyle(key, if (allowTextEdit) defaultText else null, defaultSp, defaultWeight)
                if (allowTextEdit) targetTexts.firstOrNull()?.text = defaultText
                targetTexts.forEach { applyScaledTextSize(it, defaultSp) }
                applyWeight(targetBox, defaultWeight)
                onAfterChange?.invoke()
                Toast.makeText(this, "已還原 $dialogTitle 預設值", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    fun showGlobalLayoutDialog() {
        val scroll = ScrollView(this)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 28, 48, 16)
        }
        scroll.addView(container)

        val curFontScale = getGlobalFontScale()
        val curColLeft = getBoxWeight("col_left", 1.15f)
        val curColCenter = getBoxWeight("card_center_nav", 1.35f)
        val curColRight = getBoxWeight("col_right", 0.95f)
        val curDockRatio = getBoxWeight("row_dock", 1.0f)

        fun addSlider(title: String, minVal: Float, maxVal: Float, curVal: Float, suffix: String): SeekBar {
            val steps = ((maxVal - minVal) * 10).toInt().coerceAtLeast(1)
            val lbl = TextView(this).apply {
                text = "$title：${String.format("%.1f", curVal)}$suffix"
                setPadding(0, 18, 0, 4)
            }
            val sb = SeekBar(this).apply {
                max = steps
                progress = ((curVal - minVal) * 10).toInt().coerceIn(0, steps)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar?, p: Int, fromUser: Boolean) {
                        val v = minVal + p / 10f
                        lbl.text = "$title：${String.format("%.1f", v)}$suffix"
                    }
                    override fun onStartTrackingTouch(s: SeekBar?) {}
                    override fun onStopTrackingTouch(s: SeekBar?) {}
                })
            }
            container.addView(lbl)
            container.addView(sb)
            return sb
        }

        val sbFontScale = addSlider("全介面字體整體縮放", 0.7f, 1.5f, curFontScale, "x")
        val sbLeft = addSlider("左欄寬度（時間／音樂）", 0.6f, 2.0f, curColLeft, "x")
        val sbCenter = addSlider("中欄寬度（導航主控）", 0.6f, 2.2f, curColCenter, "x")
        val sbRight = addSlider("右欄寬度（2x2 快捷方塊）", 0.5f, 1.8f, curColRight, "x")
        val sbDock = addSlider("底部列高度（CarPlay 等）", 0.6f, 2.0f, curDockRatio, "x")

        AlertDialog.Builder(this)
            .setTitle("📐 全介面字體與區塊大小")
            .setView(scroll)
            .setPositiveButton("套用") { _, _ ->
                prefs.edit()
                    .putFloat("global_font_scale", 0.7f + sbFontScale.progress / 10f)
                    .putFloat("col_left_weight", 0.6f + sbLeft.progress / 10f)
                    .putFloat("card_center_nav_weight", 0.6f + sbCenter.progress / 10f)
                    .putFloat("col_right_weight", 0.5f + sbRight.progress / 10f)
                    .putFloat("row_dock_weight", 0.6f + sbDock.progress / 10f)
                    .apply()
                pagerAdapter.applyAllStylesToHome()
                Toast.makeText(this, "已套用全介面排版設定", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("一鍵全部還原") { _, _ ->
                val dark = isDarkMode
                prefs.edit().clear().putBoolean("dark_mode", dark).apply()
                pagerAdapter.applyAllStylesToHome()
                Toast.makeText(this, "已還原全部預設排版與文字", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    fun getInstalledLaunchableApps(): List<AppItem> {
        val intent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val pm = packageManager
        val resolved = pm.queryIntentActivities(intent, 0)
        return resolved
            .filter { it.activityInfo.packageName != packageName }
            .map {
                AppItem(
                    packageName = it.activityInfo.packageName,
                    label = it.loadLabel(pm).toString(),
                    icon = it.loadIcon(pm)
                )
            }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }
    }

    fun showAppPicker(slotKey: String, onBound: (String, String) -> Unit) {
        val apps = getInstalledLaunchableApps()
        if (apps.isEmpty()) {
            Toast.makeText(this, "找不到可綁定的應用程式", Toast.LENGTH_SHORT).show()
            return
        }
        val names = apps.map { it.label }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("選擇要綁定的 App")
            .setItems(names) { _, which ->
                val picked = apps[which]
                saveSlotPackage(slotKey, picked.packageName)
                onBound(picked.packageName, picked.label)
                Toast.makeText(this, "已綁定：${picked.label}", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    fun openAppDetails(packageName: String) {
        try {
            val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                data = Uri.fromParts("package", packageName, null)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        } catch (_: Exception) {
            Toast.makeText(this, "無法開啟應用程式資訊", Toast.LENGTH_SHORT).show()
        }
    }

    fun openSystemSettings(action: String) {
        try {
            val intent = Intent(action).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
            startActivity(intent)
        } catch (_: Exception) {
            try {
                startActivity(Intent(Settings.ACTION_SETTINGS))
            } catch (_: Exception) {
                Toast.makeText(this, "無法開啟系統設定", Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun launchCarPlay(slotKey: String) {
        val savedPkg = prefs.getString("${slotKey}_pkg", null)
        if (!savedPkg.isNullOrBlank()) {
            launchApp(savedPkg)
            return
        }
        val commonCarPlayPkgs = listOf(
            "com.zjinnova.zlink",
            "com.suding.speedplay",
            "cn.manstep.phonemirrorBox",
            "com.carletter.car",
            "com.carlinkit.autokit",
            "com.hct.carplay"
        )
        for (pkg in commonCarPlayPkgs) {
            val intent = packageManager.getLaunchIntentForPackage(pkg)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
                return
            }
        }
        Toast.makeText(this, "請長按「CarPlay」卡片 → 選擇盒子內建的 CarPlay App", Toast.LENGTH_LONG).show()
    }

    fun launchApp(packageName: String) {
        val intent = packageManager.getLaunchIntentForPackage(packageName)
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } else {
            Toast.makeText(this, "尚未安裝此 App，請長按此卡片更換綁定", Toast.LENGTH_SHORT).show()
        }
    }

    fun sendMediaKey(keyCode: Int) {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    fun getNetworkStatusText(): String {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return "📶  未連線網路"
        val caps = cm.getNetworkCapabilities(network) ?: return "📶  未連線網路"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "📶  Wi-Fi 已連線"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "📶  行動網路已連線"
            else -> "📶  網路已連線"
        }
    }

    fun boostMemory() {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val apps = getInstalledLaunchableApps()
        for (app in apps) {
            try {
                am.killBackgroundProcesses(app.packageName)
            } catch (_: Exception) {
            }
        }
        System.gc()

        val afterInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(afterInfo)
        val availMb = afterInfo.availMem / (1024 * 1024)
        Toast.makeText(this, "背景清理完成，可用記憶體約 ${availMb} MB", Toast.LENGTH_SHORT).show()
    }
}

class LauncherPagerAdapter(
    private val activity: MainActivity,
    private val onSwitchPage: (Int) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private var homeHolder: HomeViewHolder? = null
    private var appGridAdapter: AppGridAdapter? = null

    override fun getItemCount(): Int = 2
    override fun getItemViewType(position: Int): Int = position

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == 0) {
            HomeViewHolder(inflater.inflate(R.layout.page_home, parent, false))
        } else {
            AppsViewHolder(inflater.inflate(R.layout.page_apps, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        if (holder is HomeViewHolder) {
            homeHolder = holder
            val v = holder.itemView

            v.findViewById<TextView>(R.id.tvWifiStatus).apply {
                text = activity.getNetworkStatusText()
                setOnClickListener { activity.openSystemSettings(Settings.ACTION_WIFI_SETTINGS) }
            }
            v.findViewById<View>(R.id.btnVolDown)
                .setOnClickListener { activity.adjustVolume(AudioManager.ADJUST_LOWER) }
            v.findViewById<View>(R.id.btnVolUp)
                .setOnClickListener { activity.adjustVolume(AudioManager.ADJUST_RAISE) }
            v.findViewById<View>(R.id.btnVolMute)
                .setOnClickListener { activity.adjustVolume(AudioManager.ADJUST_TOGGLE_MUTE) }
            v.findViewById<View>(R.id.btnUiTune)
                .setOnClickListener { activity.showGlobalLayoutDialog() }
            v.findViewById<View>(R.id.btnNightMode)
                .setOnClickListener { activity.toggleThemeMode() }
            v.findViewById<View>(R.id.btnScreenOff)
                .setOnClickListener { activity.showScreenSaver() }
            v.findViewById<View>(R.id.btnBoost)
                .setOnClickListener { activity.boostMemory() }

            // 1. 左上：時間卡片
            val cardClock = v.findViewById<MaterialCardView>(R.id.cardClock)
            val tcTime = v.findViewById<TextClock>(R.id.tcTime)
            cardClock.setOnLongClickListener {
                activity.showCardCustomizeDialog(
                    key = "card_clock",
                    dialogTitle = "時間卡片",
                    allowTextEdit = false,
                    defaultText = "",
                    defaultSp = 54f,
                    minSp = 28,
                    maxSp = 76,
                    defaultWeight = 1.1f,
                    weightLabel = "卡片高度比例",
                    allowAppBind = false,
                    targetBox = cardClock,
                    targetTexts = listOf(tcTime)
                )
                true
            }

            // 2. 左下：音樂控制卡片
            val cardMusic = v.findViewById<MaterialCardView>(R.id.cardMusic)
            val btnPrev = v.findViewById<TextView>(R.id.btnPrev)
            val btnPlayPause = v.findViewById<TextView>(R.id.btnPlayPause)
            val btnNext = v.findViewById<TextView>(R.id.btnNext)
            btnPrev.setOnClickListener { activity.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }
            btnPlayPause.setOnClickListener { activity.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
            btnNext.setOnClickListener { activity.sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) }
            cardMusic.setOnLongClickListener {
                activity.showCardCustomizeDialog(
                    key = "card_music",
                    dialogTitle = "音樂控制卡片",
                    allowTextEdit = false,
                    defaultText = "",
                    defaultSp = 20f,
                    minSp = 12,
                    maxSp = 36,
                    defaultWeight = 0.95f,
                    weightLabel = "卡片高度比例",
                    allowAppBind = false,
                    targetBox = cardMusic,
                    targetTexts = listOf(btnPrev, btnPlayPause, btnNext)
                )
                true
            }

            // 3. 中欄：導航主控卡片
            val cardCenterNav = v.findViewById<MaterialCardView>(R.id.cardCenterNav)
            val tvNavTitle = v.findViewById<TextView>(R.id.tvNavTitle)
            cardCenterNav.setOnLongClickListener {
                activity.showCardCustomizeDialog(
                    key = "card_center_nav",
                    dialogTitle = "中央導航卡片",
                    allowTextEdit = true,
                    defaultText = "🧭  導航主控",
                    defaultSp = 24f,
                    minSp = 14,
                    maxSp = 38,
                    defaultWeight = 1.35f,
                    weightLabel = "中欄寬度比例",
                    allowAppBind = false,
                    targetBox = cardCenterNav,
                    targetTexts = listOf(tvNavTitle)
                )
                true
            }

            setupAppButton(
                box = v.findViewById(R.id.btnSlotNav1),
                label = v.findViewById(R.id.btnSlotNav1),
                key = "slot_nav1",
                title = "導航按鈕 1",
                defaultPkg = "com.google.android.apps.maps",
                defaultText = "Google 地圖",
                defaultSp = 17f,
                weightLabel = "按鈕寬度比例"
            )
            setupAppButton(
                box = v.findViewById(R.id.btnSlotNav2),
                label = v.findViewById(R.id.btnSlotNav2),
                key = "slot_nav2",
                title = "導航按鈕 2",
                defaultPkg = "com.kingwaytek.naviking3d",
                defaultText = "導航王",
                defaultSp = 17f,
                weightLabel = "按鈕寬度比例"
            )

            // 4. 右欄 2x2 快捷方塊
            setupSystemCard(
                card = v.findViewById(R.id.cardWifi),
                tv = v.findViewById(R.id.tvWifiCard),
                key = "card_wifi",
                title = "Wi-Fi",
                defaultText = "📶\nWi-Fi",
                defaultSp = 18f,
                weightLabel = "方框寬度比例"
            ) { activity.openSystemSettings(Settings.ACTION_WIFI_SETTINGS) }

            setupSystemCard(
                card = v.findViewById(R.id.cardBluetooth),
                tv = v.findViewById(R.id.tvBluetooth),
                key = "card_bt",
                title = "藍牙",
                defaultText = "🔷\n藍牙",
                defaultSp = 18f,
                weightLabel = "方框寬度比例"
            ) { activity.openSystemSettings(Settings.ACTION_BLUETOOTH_SETTINGS) }

            setupAppButton(
                box = v.findViewById(R.id.cardSlotMedia),
                label = v.findViewById(R.id.tvSlotMedia),
                key = "slot_media",
                title = "媒體",
                defaultPkg = "com.spotify.music",
                defaultText = "📁\n媒體",
                defaultSp = 18f,
                weightLabel = "方框寬度比例"
            )

            setupSystemCard(
                card = v.findViewById(R.id.cardSettings),
                tv = v.findViewById(R.id.tvSettings),
                key = "card_settings",
                title = "設定",
                defaultText = "⚙\n設定",
                defaultSp = 18f,
                weightLabel = "方框寬度比例"
            ) { activity.openSystemSettings(Settings.ACTION_SETTINGS) }

            // 5. 底部列 5 張卡片
            val cardCarPlay = v.findViewById<MaterialCardView>(R.id.cardSlotCarPlay)
            val tvCarPlay = v.findViewById<TextView>(R.id.tvSlotCarPlay)
            cardCarPlay.setOnClickListener { activity.launchCarPlay("slot_carplay") }
            cardCarPlay.setOnLongClickListener {
                activity.showCardCustomizeDialog(
                    key = "slot_carplay",
                    dialogTitle = "CarPlay",
                    allowTextEdit = true,
                    defaultText = "CarPlay",
                    defaultSp = 20f,
                    minSp = 12,
                    maxSp = 34,
                    defaultWeight = 1.0f,
                    weightLabel = "方框寬度比例",
                    allowAppBind = true,
                    targetBox = cardCarPlay,
                    targetTexts = listOf(tvCarPlay)
                )
                true
            }

            setupAppButton(
                box = v.findViewById(R.id.cardSlotDock1),
                label = v.findViewById(R.id.tvSlotDock1),
                key = "slot_dock1",
                title = "底部按鈕 1",
                defaultPkg = "com.google.android.youtube",
                defaultText = "YouTube",
                defaultSp = 20f,
                weightLabel = "方框寬度比例"
            )
            setupAppButton(
                box = v.findViewById(R.id.cardSlotDock2),
                label = v.findViewById(R.id.tvSlotDock2),
                key = "slot_dock2",
                title = "底部按鈕 2",
                defaultPkg = "com.netflix.mediaclient",
                defaultText = "NETFLIX",
                defaultSp = 20f,
                weightLabel = "方框寬度比例"
            )
            setupAppButton(
                box = v.findViewById(R.id.cardSlotDock3),
                label = v.findViewById(R.id.tvSlotDock3),
                key = "slot_dock3",
                title = "底部按鈕 3",
                defaultPkg = "com.google.android.apps.youtube.music",
                defaultText = "Music",
                defaultSp = 20f,
                weightLabel = "方框寬度比例"
            )

            setupSystemCard(
                card = v.findViewById(R.id.cardAllApps),
                tv = v.findViewById(R.id.tvAllApps),
                key = "card_all_apps",
                title = "全部應用",
                defaultText = "全部應用 ▲",
                defaultSp = 19f,
                weightLabel = "方框寬度比例"
            ) { onSwitchPage(1) }

            applyAllStylesToHome()
            applyThemeToHome(activity.isDarkMode)

        } else if (holder is AppsViewHolder) {
            val v = holder.itemView
            val rv = v.findViewById<RecyclerView>(R.id.rvApps)
            rv.layoutManager = GridLayoutManager(activity, 4)
            val adapter = AppGridAdapter(
                items = activity.getInstalledLaunchableApps(),
                onClick = { pkg -> activity.launchApp(pkg) },
                onLongClick = { pkg -> activity.openAppDetails(pkg) }
            )
            appGridAdapter = adapter
            rv.adapter = adapter

            v.findViewById<View>(R.id.btnBackHome).setOnClickListener {
                onSwitchPage(0)
            }
        }
    }

    private fun setupSystemCard(
        card: MaterialCardView,
        tv: TextView,
        key: String,
        title: String,
        defaultText: String,
        defaultSp: Float,
        weightLabel: String,
        onClick: () -> Unit
    ) {
        card.setOnClickListener { onClick() }
        card.setOnLongClickListener {
            activity.showCardCustomizeDialog(
                key = key,
                dialogTitle = title,
                allowTextEdit = true,
                defaultText = defaultText,
                defaultSp = defaultSp,
                minSp = 12,
                maxSp = 34,
                defaultWeight = 1.0f,
                weightLabel = weightLabel,
                allowAppBind = false,
                targetBox = card,
                targetTexts = listOf(tv)
            )
            true
        }
    }

    private fun setupAppButton(
        box: View,
        label: TextView,
        key: String,
        title: String,
        defaultPkg: String,
        defaultText: String,
        defaultSp: Float,
        weightLabel: String
    ) {
        box.setOnClickListener {
            val pkg = activity.getSlotPackage(key, defaultPkg)
            activity.launchApp(pkg)
        }
        box.setOnLongClickListener {
            activity.showCardCustomizeDialog(
                key = key,
                dialogTitle = title,
                allowTextEdit = true,
                defaultText = defaultText,
                defaultSp = defaultSp,
                minSp = 12,
                maxSp = 34,
                defaultWeight = 1.0f,
                weightLabel = weightLabel,
                allowAppBind = true,
                targetBox = box,
                targetTexts = listOf(label)
            )
            true
        }
    }

    fun applyAllStylesToHome() {
        val v = homeHolder?.itemView ?: return

        activity.applyWeight(v.findViewById(R.id.colLeft), activity.getBoxWeight("col_left", 1.15f))
        activity.applyWeight(v.findViewById(R.id.cardCenterNav), activity.getBoxWeight("card_center_nav", 1.35f))
        activity.applyWeight(v.findViewById(R.id.colRight), activity.getBoxWeight("col_right", 0.95f))
        activity.applyWeight(v.findViewById(R.id.rowDock), activity.getBoxWeight("row_dock", 1.0f))

        // 左欄
        activity.applyWeight(v.findViewById(R.id.cardClock), activity.getBoxWeight("card_clock", 1.1f))
        activity.applyScaledTextSize(v.findViewById(R.id.tcTime), activity.getTextSizeSp("card_clock", 54f))
        activity.applyScaledTextSize(v.findViewById(R.id.tcDate), 15f)

        val musicSp = activity.getTextSizeSp("card_music", 20f)
        activity.applyWeight(v.findViewById(R.id.cardMusic), activity.getBoxWeight("card_music", 0.95f))
        activity.applyScaledTextSize(v.findViewById(R.id.tvMusicHint), 14f)
        activity.applyScaledTextSize(v.findViewById(R.id.btnPrev), musicSp)
        activity.applyScaledTextSize(v.findViewById(R.id.btnPlayPause), musicSp)
        activity.applyScaledTextSize(v.findViewById(R.id.btnNext), musicSp)

        // 中欄
        v.findViewById<TextView>(R.id.tvNavTitle).apply {
            text = activity.getCustomText("card_center_nav", "🧭  導航主控")
            activity.applyScaledTextSize(this, activity.getTextSizeSp("card_center_nav", 24f))
        }
        activity.applyScaledTextSize(v.findViewById(R.id.tvNavSub), 13f)

        applyOne(v.findViewById(R.id.btnSlotNav1), v.findViewById(R.id.btnSlotNav1), "slot_nav1", "Google 地圖", 17f, 1.0f)
        applyOne(v.findViewById(R.id.btnSlotNav2), v.findViewById(R.id.btnSlotNav2), "slot_nav2", "導航王", 17f, 1.0f)

        // 右欄 2x2
        applyOne(v.findViewById(R.id.cardWifi), v.findViewById(R.id.tvWifiCard), "card_wifi", "📶\nWi-Fi", 18f, 1.0f)
        applyOne(v.findViewById(R.id.cardBluetooth), v.findViewById(R.id.tvBluetooth), "card_bt", "🔷\n藍牙", 18f, 1.0f)
        applyOne(v.findViewById(R.id.cardSlotMedia), v.findViewById(R.id.tvSlotMedia), "slot_media", "📁\n媒體", 18f, 1.0f)
        applyOne(v.findViewById(R.id.cardSettings), v.findViewById(R.id.tvSettings), "card_settings", "⚙\n設定", 18f, 1.0f)

        // 底部列
        applyOne(v.findViewById(R.id.cardSlotCarPlay), v.findViewById(R.id.tvSlotCarPlay), "slot_carplay", "CarPlay", 20f, 1.0f)
        applyOne(v.findViewById(R.id.cardSlotDock1), v.findViewById(R.id.tvSlotDock1), "slot_dock1", "YouTube", 20f, 1.0f)
        applyOne(v.findViewById(R.id.cardSlotDock2), v.findViewById(R.id.tvSlotDock2), "slot_dock2", "NETFLIX", 20f, 1.0f)
        applyOne(v.findViewById(R.id.cardSlotDock3), v.findViewById(R.id.tvSlotDock3), "slot_dock3", "Music", 20f, 1.0f)
        applyOne(v.findViewById(R.id.cardAllApps), v.findViewById(R.id.tvAllApps), "card_all_apps", "全部應用 ▲", 19f, 1.0f)
    }

    private fun applyOne(
        box: View,
        tv: TextView,
        key: String,
        defaultText: String,
        defaultSp: Float,
        defaultWeight: Float
    ) {
        tv.text = activity.getCustomText(key, defaultText)
        activity.applyScaledTextSize(tv, activity.getTextSizeSp(key, defaultSp))
        activity.applyWeight(box, activity.getBoxWeight(key, defaultWeight))
    }

    fun updateNetworkText(text: String) {
        homeHolder?.itemView?.findViewById<TextView>(R.id.tvWifiStatus)?.text = text
    }

    fun refreshAppsIfReady() {
        appGridAdapter?.updateItems(activity.getInstalledLaunchableApps())
    }

    fun applyThemeToHome(dark: Boolean) {
        val v = homeHolder?.itemView ?: return
        val cardBg = if (dark) Color.parseColor("#E6162033") else Color.parseColor("#F2FFFFFF")
        val strokeCol = if (dark) Color.parseColor("#26FFFFFF") else Color.parseColor("#1F0F172A")
        val primaryText = if (dark) Color.parseColor("#F8FAFC") else Color.parseColor("#0F172A")
        val secondaryText = if (dark) Color.parseColor("#94A3B8") else Color.parseColor("#475569")
        val topText = if (dark) Color.parseColor("#E2E8F0") else Color.parseColor("#0F172A")

        val glassCards = listOf(
            R.id.cardClock, R.id.cardMusic,
            R.id.cardWifi, R.id.cardBluetooth, R.id.cardSlotMedia, R.id.cardSettings,
            R.id.cardSlotDock1, R.id.cardSlotDock3
        )
        for (id in glassCards) {
            v.findViewById<MaterialCardView>(id).apply {
                setCardBackgroundColor(cardBg)
                strokeColor = strokeCol
            }
        }

        v.findViewById<TextView>(R.id.tvWifiStatus).setTextColor(topText)
        v.findViewById<TextClock>(R.id.tcTime).setTextColor(primaryText)
        v.findViewById<TextClock>(R.id.tcDate).setTextColor(secondaryText)
        v.findViewById<TextView>(R.id.tvMusicHint).setTextColor(secondaryText)
        v.findViewById<TextView>(R.id.btnPrev).setTextColor(primaryText)
        v.findViewById<TextView>(R.id.btnNext).setTextColor(primaryText)
        v.findViewById<TextView>(R.id.tvSlotMedia).setTextColor(primaryText)
        v.findViewById<TextView>(R.id.tvSettings).setTextColor(secondaryText)
        v.findViewById<TextView>(R.id.btnNightMode).text = if (dark) "☀ 日間" else "🌙 夜間"
    }

    class HomeViewHolder(view: View) : RecyclerView.ViewHolder(view)
    class AppsViewHolder(view: View) : RecyclerView.ViewHolder(view)
}

data class AppItem(
    val packageName: String,
    val label: String,
    val icon: Drawable
)

class AppGridAdapter(
    private var items: List<AppItem>,
    private val onClick: (String) -> Unit,
    private val onLongClick: (String) -> Unit
) : RecyclerView.Adapter<AppGridAdapter.VH>() {

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val ivIcon: ImageView = view.findViewById(R.id.ivIcon)
        val tvLabel: TextView = view.findViewById(R.id.tvLabel)
    }

    fun updateItems(newItems: List<AppItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_app_card, parent, false)
        return VH(view)
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val item = items[position]
        holder.ivIcon.setImageDrawable(item.icon)
        holder.tvLabel.text = item.label
        holder.itemView.setOnClickListener { onClick(item.packageName) }
        holder.itemView.setOnLongClickListener {
            onLongClick(item.packageName)
            true
        }
    }
}
