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
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextClock
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.cardview.widget.CardView
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2

class MainActivity : AppCompatActivity() {

    private lateinit var rootContainer: FrameLayout
    private lateinit var viewPager: ViewPager2
    private lateinit var screenSaverOverlay: View
    private lateinit var pagerAdapter: LauncherPagerAdapter

    private val prefs by lazy { getSharedPreferences("launcher_slots", Context.MODE_PRIVATE) }
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    var isNightMode: Boolean = false
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableFullscreen()
        setContentView(R.layout.activity_main)

        rootContainer = findViewById(R.id.rootContainer)
        viewPager = findViewById(R.id.viewPager)
        screenSaverOverlay = findViewById(R.id.screenSaverOverlay)

        isNightMode = prefs.getBoolean("night_mode", false)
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
            if (isNightMode) R.drawable.bg_night_gradient else R.drawable.bg_blue_gradient
        )
    }

    fun toggleNightMode() {
        isNightMode = !isNightMode
        prefs.edit().putBoolean("night_mode", isNightMode).apply()
        applyRootBackground()
        pagerAdapter.applyThemeToHome(isNightMode)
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

    fun getSlotPackage(slotKey: String, defaultPkg: String): String {
        return prefs.getString(slotKey, defaultPkg) ?: defaultPkg
    }

    fun getSlotLabel(slotKey: String, defaultLabel: String): String {
        return prefs.getString("${slotKey}_label", defaultLabel) ?: defaultLabel
    }

    fun saveSlot(slotKey: String, pkg: String, label: String) {
        prefs.edit()
            .putString(slotKey, pkg)
            .putString("${slotKey}_label", label)
            .apply()
    }

    // 讀取與儲存卡片自訂樣式（文字、字體大小、方框高度權重）
    fun getCardCustomText(key: String, defaultText: String): String {
        return prefs.getString("${key}_custom_text", defaultText) ?: defaultText
    }

    fun getCardTextSize(key: String, defaultSp: Float): Float {
        return prefs.getFloat("${key}_text_size", defaultSp)
    }

    fun getCardWeight(key: String, defaultWeight: Float): Float {
        return prefs.getFloat("${key}_box_weight", defaultWeight)
    }

    fun saveCardStyle(key: String, text: String, textSizeSp: Float, weight: Float) {
        prefs.edit()
            .putString("${key}_custom_text", text)
            .putFloat("${key}_text_size", textSizeSp)
            .putFloat("${key}_box_weight", weight)
            .apply()
    }

    fun showCardStyleDialog(
        key: String,
        title: String,
        defaultText: String,
        cardView: CardView,
        textView: TextView
    ) {
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 32, 48, 16)
        }

        val currentText = getCardCustomText(key, defaultText)
        val currentSize = getCardTextSize(key, 17f)
        val currentWeight = getCardWeight(key, 1.0f)

        val lblText = TextView(this).apply { text = "顯示文字：" }
        val etText = EditText(this).apply {
            setText(currentText)
            setSingleLine(true)
        }

        val lblFont = TextView(this).apply {
            text = "文字大小：${currentSize.toInt()} sp"
            setPadding(0, 24, 0, 4)
        }
        val sbFont = SeekBar(this).apply {
            max = 20 // 12sp ~ 32sp
            progress = (currentSize.toInt() - 12).coerceIn(0, 20)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    lblFont.text = "文字大小：${p + 12} sp"
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }

        val lblWeight = TextView(this).apply {
            text = "方框大小比例：${String.format("%.1f", currentWeight)}x"
            setPadding(0, 24, 0, 4)
        }
        val sbWeight = SeekBar(this).apply {
            max = 15 // 0.5x ~ 2.0x
            progress = ((currentWeight * 10).toInt() - 5).coerceIn(0, 15)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    val w = (p + 5) / 10f
                    lblWeight.text = "方框大小比例：${String.format("%.1f", w)}x"
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }

        container.addView(lblText)
        container.addView(etText)
        container.addView(lblFont)
        container.addView(sbFont)
        container.addView(lblWeight)
        container.addView(sbWeight)

        AlertDialog.Builder(this)
            .setTitle("自訂 $title 方框與文字")
            .setView(container)
            .setPositiveButton("套用") { _, _ ->
                val newText = etText.text.toString().ifBlank { defaultText }
                val newFont = (sbFont.progress + 12).toFloat()
                val newWeight = (sbWeight.progress + 5) / 10f
                saveCardStyle(key, newText, newFont, newWeight)
                applyCardStyle(cardView, textView, newText, newFont, newWeight)
                Toast.makeText(this, "已更新 $title 樣式", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("還原預設") { _, _ ->
                saveCardStyle(key, defaultText, 17f, 1.0f)
                applyCardStyle(cardView, textView, defaultText, 17f, 1.0f)
                Toast.makeText(this, "已還原 $title 預設大小", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("取消", null)
            .show()
    }

    fun applyCardStyle(
        cardView: CardView,
        textView: TextView,
        text: String,
        textSizeSp: Float,
        weight: Float
    ) {
        textView.text = text
        textView.setTextSize(TypedValue.COMPLEX_UNIT_SP, textSizeSp)
        val params = cardView.layoutParams as? LinearLayout.LayoutParams
        if (params != null) {
            params.weight = weight
            cardView.layoutParams = params
        }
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
                saveSlot(slotKey, picked.packageName, picked.label)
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

    // 智慧啟動 CarPlay：優先開啟使用者綁定的 App，否則自動偵測常見車機 CarPlay 套件
    fun launchCarPlay(slotKey: String) {
        val savedPkg = prefs.getString(slotKey, null)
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
        Toast.makeText(this, "請長按「連接 Apple CarPlay」按鈕，選擇盒子內建的 CarPlay App", Toast.LENGTH_LONG).show()
    }

    fun launchApp(packageName: String) {
        val intent = packageManager.getLaunchIntentForPackage(packageName)
        if (intent != null) {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
        } else {
            Toast.makeText(this, "尚未安裝此 App，請長按此按鈕更換綁定", Toast.LENGTH_SHORT).show()
        }
    }

    fun sendMediaKey(keyCode: Int) {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    fun getNetworkStatusText(): String {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return "📶 未連線網路"
        val caps = cm.getNetworkCapabilities(network) ?: return "📶 未連線網路"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "📶 Wi-Fi 已連線"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "📶 行動網路已連線"
            else -> "📶 網路已連線"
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

            v.findViewById<TextView>(R.id.tvWifiStatus).text = activity.getNetworkStatusText()
            v.findViewById<View>(R.id.tvWifiStatus).setOnClickListener {
                activity.openSystemSettings(Settings.ACTION_WIFI_SETTINGS)
            }
            v.findViewById<View>(R.id.btnBoost).setOnClickListener { activity.boostMemory() }
            v.findViewById<View>(R.id.btnScreenOff).setOnClickListener { activity.showScreenSaver() }
            v.findViewById<View>(R.id.btnNightMode).setOnClickListener { activity.toggleNightMode() }

            // 音量快捷控制
            v.findViewById<View>(R.id.btnVolDown)
                .setOnClickListener { activity.adjustVolume(AudioManager.ADJUST_LOWER) }
            v.findViewById<View>(R.id.btnVolUp)
                .setOnClickListener { activity.adjustVolume(AudioManager.ADJUST_RAISE) }
            v.findViewById<View>(R.id.btnVolMute)
                .setOnClickListener { activity.adjustVolume(AudioManager.ADJUST_TOGGLE_MUTE) }

            // 音樂鍵控制
            v.findViewById<View>(R.id.btnPrev)
                .setOnClickListener { activity.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }
            v.findViewById<View>(R.id.btnPlayPause)
                .setOnClickListener { activity.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
            v.findViewById<View>(R.id.btnNext)
                .setOnClickListener { activity.sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) }

            // CarPlay 獨立連接鈕（點擊智慧啟動，長按自由綁定盒子內建 CarPlay App）
            val btnCarPlay = v.findViewById<TextView>(R.id.btnSlotCarPlay)
            btnCarPlay.text = activity.getSlotLabel("slot_carplay", "🚗  連接 Apple CarPlay")
            btnCarPlay.setOnClickListener { activity.launchCarPlay("slot_carplay") }
            btnCarPlay.setOnLongClickListener {
                activity.showAppPicker("slot_carplay") { _, newLabel ->
                    btnCarPlay.text = "🚗  $newLabel"
                }
                true
            }

            // 其他可自由長按更換綁定的按鈕
            bindSlot(
                clickView = v.findViewById(R.id.btnSlotNav1),
                labelView = v.findViewById(R.id.btnSlotNav1),
                slotKey = "slot_nav1",
                defaultPkg = "com.google.android.apps.maps",
                defaultLabel = "Google 地圖"
            )
            bindSlot(
                clickView = v.findViewById(R.id.btnSlotNav2),
                labelView = v.findViewById(R.id.btnSlotNav2),
                slotKey = "slot_nav2",
                defaultPkg = "com.kingwaytek.naviking3d",
                defaultLabel = "導航王"
            )
            bindSlot(
                clickView = v.findViewById(R.id.cardSlotMedia),
                labelView = v.findViewById(R.id.tvSlotMedia),
                slotKey = "slot_media",
                defaultPkg = "com.spotify.music",
                defaultLabel = "📁  媒體"
            )
            bindSlot(
                clickView = v.findViewById(R.id.cardSlotDock1),
                labelView = v.findViewById(R.id.tvSlotDock1),
                slotKey = "slot_dock1",
                defaultPkg = "com.google.android.youtube",
                defaultLabel = "YouTube"
            )
            bindSlot(
                clickView = v.findViewById(R.id.cardSlotDock2),
                labelView = v.findViewById(R.id.tvSlotDock2),
                slotKey = "slot_dock2",
                defaultPkg = "com.netflix.mediaclient",
                defaultLabel = "NETFLIX"
            )
            bindSlot(
                clickView = v.findViewById(R.id.cardSlotDock3),
                labelView = v.findViewById(R.id.tvSlotDock3),
                slotKey = "slot_dock3",
                defaultPkg = "com.google.android.apps.youtube.music",
                defaultLabel = "Music"
            )

            // 右欄 Wi-Fi 與藍牙：點擊進系統設定，長按可自訂文字、字體大小與方框大小比例
            val cardWifi = v.findViewById<CardView>(R.id.cardWifi)
            val tvWifiCard = v.findViewById<TextView>(R.id.tvWifiCard)
            activity.applyCardStyle(
                cardWifi,
                tvWifiCard,
                activity.getCardCustomText("wifi_card", "📶  Wi-Fi"),
                activity.getCardTextSize("wifi_card", 17f),
                activity.getCardWeight("wifi_card", 1.0f)
            )
            cardWifi.setOnClickListener {
                activity.openSystemSettings(Settings.ACTION_WIFI_SETTINGS)
            }
            cardWifi.setOnLongClickListener {
                activity.showCardStyleDialog("wifi_card", "Wi-Fi", "📶  Wi-Fi", cardWifi, tvWifiCard)
                true
            }

            val cardBluetooth = v.findViewById<CardView>(R.id.cardBluetooth)
            val tvBluetooth = v.findViewById<TextView>(R.id.tvBluetooth)
            activity.applyCardStyle(
                cardBluetooth,
                tvBluetooth,
                activity.getCardCustomText("bt_card", "藍牙"),
                activity.getCardTextSize("bt_card", 17f),
                activity.getCardWeight("bt_card", 1.0f)
            )
            cardBluetooth.setOnClickListener {
                activity.openSystemSettings(Settings.ACTION_BLUETOOTH_SETTINGS)
            }
            cardBluetooth.setOnLongClickListener {
                activity.showCardStyleDialog("bt_card", "藍牙", "藍牙", cardBluetooth, tvBluetooth)
                true
            }

            v.findViewById<View>(R.id.cardSettings).setOnClickListener {
                activity.openSystemSettings(Settings.ACTION_SETTINGS)
            }
            v.findViewById<View>(R.id.cardAllApps).setOnClickListener {
                onSwitchPage(1)
            }

            applyThemeToHome(activity.isNightMode)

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

    fun updateNetworkText(text: String) {
        homeHolder?.itemView?.findViewById<TextView>(R.id.tvWifiStatus)?.text = text
    }

    fun refreshAppsIfReady() {
        appGridAdapter?.updateItems(activity.getInstalledLaunchableApps())
    }

    fun applyThemeToHome(night: Boolean) {
        val v = homeHolder?.itemView ?: return
        val cardBg = if (night) Color.parseColor("#CC1E293B") else Color.parseColor("#E6FFFFFF")
        val musicBg = if (night) Color.parseColor("#B31E293B") else Color.parseColor("#D9FFFFFF")
        val primaryText = if (night) Color.parseColor("#F8FAFC") else Color.parseColor("#0F172A")
        val secondaryText = if (night) Color.parseColor("#CBD5E1") else Color.parseColor("#475569")

        v.findViewById<CardView>(R.id.cardClock).setCardBackgroundColor(cardBg)
        v.findViewById<CardView>(R.id.cardMusic).setCardBackgroundColor(musicBg)
        v.findViewById<CardView>(R.id.cardWifi).setCardBackgroundColor(cardBg)
        v.findViewById<CardView>(R.id.cardBluetooth).setCardBackgroundColor(cardBg)
        v.findViewById<CardView>(R.id.cardSlotMedia).setCardBackgroundColor(cardBg)
        v.findViewById<CardView>(R.id.cardSettings).setCardBackgroundColor(cardBg)

        v.findViewById<TextClock>(R.id.tcTime).setTextColor(primaryText)
        v.findViewById<TextClock>(R.id.tcDate).setTextColor(secondaryText)
        v.findViewById<TextView>(R.id.tvMusicHint).setTextColor(secondaryText)
        v.findViewById<TextView>(R.id.tvSlotMedia).setTextColor(primaryText)
        v.findViewById<TextView>(R.id.tvSettings).setTextColor(primaryText)
        v.findViewById<TextView>(R.id.btnNightMode).text = if (night) "☀ 日間" else "🌙 夜間"
    }

    private fun bindSlot(
        clickView: View,
        labelView: TextView,
        slotKey: String,
        defaultPkg: String,
        defaultLabel: String
    ) {
        labelView.text = activity.getSlotLabel(slotKey, defaultLabel)
        clickView.setOnClickListener {
            val pkg = activity.getSlotPackage(slotKey, defaultPkg)
            activity.launchApp(pkg)
        }
        clickView.setOnLongClickListener {
            activity.showAppPicker(slotKey) { _, newLabel ->
                labelView.text = newLabel
            }
            true
        }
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
