package com.hibox.carlauncher

import android.Manifest
import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import androidx.viewpager2.widget.ViewPager2
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity(), LocationListener {

    private lateinit var viewPager: ViewPager2
    private lateinit var screenSaverOverlay: View
    private lateinit var pagerAdapter: LauncherPagerAdapter

    private val prefs by lazy { getSharedPreferences("launcher_v7_split", Context.MODE_PRIVATE) }
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null
    private var locationManager: LocationManager? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableFullscreen()
        setContentView(R.layout.activity_main)

        viewPager = findViewById(R.id.viewPager)
        screenSaverOverlay = findViewById(R.id.screenSaverOverlay)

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
                } else if (pagerAdapter.isRightFullscreen) {
                    pagerAdapter.toggleRightFullscreen()
                } else if (viewPager.currentItem != 0) {
                    viewPager.currentItem = 0
                }
            }
        })

        registerNetworkWatcher()
        initGpsSpeed()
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
        try {
            locationManager?.removeUpdates(this)
        } catch (_: Exception) {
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

    fun showScreenSaver() {
        screenSaverOverlay.visibility = View.VISIBLE
    }

    private fun initGpsSpeed() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
            != PackageManager.PERMISSION_GRANTED
        ) {
            ActivityCompat.requestPermissions(
                this,
                arrayOf(Manifest.permission.ACCESS_FINE_LOCATION),
                1001
            )
            return
        }
        startGpsUpdates()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 1001 && grantResults.isNotEmpty() &&
            grantResults[0] == PackageManager.PERMISSION_GRANTED
        ) {
            startGpsUpdates()
        }
    }

    private fun startGpsUpdates() {
        try {
            val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
            locationManager = lm
            if (ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION)
                == PackageManager.PERMISSION_GRANTED
            ) {
                lm.requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 1f, this)
            }
        } catch (_: Exception) {
        }
    }

    override fun onLocationChanged(location: Location) {
        val kmh = (location.speed * 3.6f).roundToInt().coerceAtLeast(0)
        runOnUiThread {
            pagerAdapter.updateSpeed(kmh)
        }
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

    fun sendMediaKey(keyCode: Int) {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
        am.dispatchMediaKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
    }

    fun getSlotPackage(key: String, defaultPkg: String = ""): String {
        return prefs.getString("${key}_pkg", defaultPkg) ?: defaultPkg
    }

    fun saveSlotPackage(key: String, pkg: String) {
        prefs.edit().putString("${key}_pkg", pkg).apply()
    }

    fun getSlotLabel(key: String, defaultLabel: String): String {
        return prefs.getString("${key}_label", defaultLabel) ?: defaultLabel
    }

    fun saveSlotLabel(key: String, label: String) {
        prefs.edit().putString("${key}_label", label).apply()
    }

    fun getAppIcon(packageName: String): Drawable? {
        if (packageName.isBlank()) return null
        return try {
            packageManager.getApplicationIcon(packageName)
        } catch (_: Exception) {
            null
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

    fun showAppPicker(
        slotKey: String,
        allowClear: Boolean = false,
        onBound: (String, String) -> Unit
    ) {
        val apps = getInstalledLaunchableApps()
        if (apps.isEmpty()) {
            Toast.makeText(this, "找不到可綁定的應用程式", Toast.LENGTH_SHORT).show()
            return
        }
        val names = apps.map { it.label }.toTypedArray()
        val builder = AlertDialog.Builder(this)
            .setTitle("選擇要綁定的 App")
            .setItems(names) { _, which ->
                val picked = apps[which]
                saveSlotPackage(slotKey, picked.packageName)
                saveSlotLabel(slotKey, picked.label)
                onBound(picked.packageName, picked.label)
                Toast.makeText(this, "已綁定：${picked.label}", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("取消", null)

        if (allowClear) {
            builder.setNeutralButton("清除捷徑") { _, _ ->
                saveSlotPackage(slotKey, "")
                saveSlotLabel(slotKey, "")
                onBound("", "")
                Toast.makeText(this, "已清除捷徑", Toast.LENGTH_SHORT).show()
            }
        }
        builder.show()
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

    fun launchCarPlayOrRadio(slotKey: String) {
        val savedPkg = getSlotPackage(slotKey)
        if (savedPkg.isNotBlank()) {
            launchApp(savedPkg)
            return
        }
        val commonPkgs = listOf(
            "com.zjinnova.zlink",
            "com.suding.speedplay",
            "cn.manstep.phonemirrorBox",
            "com.carletter.car",
            "com.carlinkit.autokit"
        )
        for (pkg in commonPkgs) {
            val intent = packageManager.getLaunchIntentForPackage(pkg)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                startActivity(intent)
                return
            }
        }
        Toast.makeText(this, "請長按此按鈕綁定 CarPlay 或收音機 App", Toast.LENGTH_SHORT).show()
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

    fun getNetworkStatusText(): String {
        val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return "未連線網路"
        val caps = cm.getNetworkCapabilities(network) ?: return "未連線網路"
        return when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi 已連線"
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "行動網路已連線"
            else -> "網路已連線"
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

    var isRightFullscreen: Boolean = false
        private set

    // 0=Speed, 1=Nav, 2=Music, 3=YouTube
    private var currentRightMode: Int = 1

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

            // 頂部狀態列
            v.findViewById<TextView>(R.id.tvWifiStatus).apply {
                text = activity.getNetworkStatusText()
                setOnClickListener { activity.openSystemSettings(Settings.ACTION_WIFI_SETTINGS) }
            }
            v.findViewById<View>(R.id.btnVolDown)
                .setOnClickListener { activity.adjustVolume(AudioManager.ADJUST_LOWER) }
            v.findViewById<View>(R.id.btnVolUp)
                .setOnClickListener { activity.adjustVolume(AudioManager.ADJUST_RAISE) }
            v.findViewById<View>(R.id.btnScreenOff)
                .setOnClickListener { activity.showScreenSaver() }
            v.findViewById<View>(R.id.btnSettingsTop)
                .setOnClickListener { activity.openSystemSettings(Settings.ACTION_SETTINGS) }
            v.findViewById<View>(R.id.btnBoost)
                .setOnClickListener { activity.boostMemory() }

            // === 左側靜態區：4 個垂直頁籤 ===
            val tabMusic = v.findViewById<View>(R.id.tabLeftMusic)
            val tabRadio = v.findViewById<View>(R.id.tabLeftRadio)
            val tabBt = v.findViewById<View>(R.id.tabLeftBt)
            val tabClock = v.findViewById<View>(R.id.tabLeftClock)

            val viewClock = v.findViewById<View>(R.id.leftViewClock)
            val viewMusic = v.findViewById<View>(R.id.leftViewMusic)
            val viewRadio = v.findViewById<View>(R.id.leftViewRadio)
            val viewBt = v.findViewById<View>(R.id.leftViewBt)

            fun selectLeftTab(index: Int) {
                tabMusic.setBackgroundResource(if (index == 0) R.drawable.bg_tab_active else R.drawable.bg_tab_normal)
                tabRadio.setBackgroundResource(if (index == 1) R.drawable.bg_tab_active else R.drawable.bg_tab_normal)
                tabBt.setBackgroundResource(if (index == 2) R.drawable.bg_tab_active else R.drawable.bg_tab_normal)
                tabClock.setBackgroundResource(if (index == 3) R.drawable.bg_tab_active else R.drawable.bg_tab_normal)

                viewMusic.visibility = if (index == 0) View.VISIBLE else View.GONE
                viewRadio.visibility = if (index == 1) View.VISIBLE else View.GONE
                viewBt.visibility = if (index == 2) View.VISIBLE else View.GONE
                viewClock.visibility = if (index == 3) View.VISIBLE else View.GONE
            }

            tabMusic.setOnClickListener { selectLeftTab(0) }
            tabRadio.setOnClickListener { selectLeftTab(1) }
            tabBt.setOnClickListener { selectLeftTab(2) }
            tabClock.setOnClickListener { selectLeftTab(3) }
            selectLeftTab(3) // 預設顯示質感指針錶盤 + 大數字時鐘

            // 左側分頁內按鈕
            v.findViewById<View>(R.id.btnLeftPrev)
                .setOnClickListener { activity.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }
            v.findViewById<View>(R.id.btnLeftPlay)
                .setOnClickListener { activity.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
            v.findViewById<View>(R.id.btnLeftNext)
                .setOnClickListener { activity.sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) }

            val btnLeftMusicApp = v.findViewById<TextView>(R.id.btnLeftOpenMusicApp)
            btnLeftMusicApp.setOnClickListener {
                activity.launchApp(activity.getSlotPackage("left_music", "com.spotify.music"))
            }
            btnLeftMusicApp.setOnLongClickListener {
                activity.showAppPicker("left_music") { _, label ->
                    btnLeftMusicApp.text = "開啟 $label"
                }
                true
            }

            val btnLeftRadio = v.findViewById<TextView>(R.id.btnLeftOpenRadio)
            btnLeftRadio.setOnClickListener { activity.launchCarPlayOrRadio("left_radio") }
            btnLeftRadio.setOnLongClickListener {
                activity.showAppPicker("left_radio") { _, label ->
                    btnLeftRadio.text = "開啟 $label"
                }
                true
            }

            v.findViewById<View>(R.id.btnLeftOpenBt)
                .setOnClickListener { activity.openSystemSettings(Settings.ACTION_BLUETOOTH_SETTINGS) }
            v.findViewById<View>(R.id.btnLeftOpenWifi)
                .setOnClickListener { activity.openSystemSettings(Settings.ACTION_WIFI_SETTINGS) }

            // 左下 Dock：應用主選單 + 4 個自訂 App 快捷鍵
            v.findViewById<View>(R.id.btnAllApps).setOnClickListener { onSwitchPage(1) }
            setupDockSlot(v, R.id.dockSlot1, R.id.ivDock1, R.id.tvDock1Plus, "dock_1", "com.android.vending")
            setupDockSlot(v, R.id.dockSlot2, R.id.ivDock2, R.id.tvDock2Plus, "dock_2", "com.netflix.mediaclient")
            setupDockSlot(v, R.id.dockSlot3, R.id.ivDock3, R.id.tvDock3Plus, "dock_3", "")
            setupDockSlot(v, R.id.dockSlot4, R.id.ivDock4, R.id.tvDock4Plus, "dock_4", "")

            // === 右側動態區：4 個模式切換（車速 / 導航 / 音樂 / YouTube） ===
            val btnModeSpeed = v.findViewById<View>(R.id.btnModeSpeed)
            val btnModeNav = v.findViewById<View>(R.id.btnModeNav)
            val btnModeMusic = v.findViewById<View>(R.id.btnModeMusic)
            val btnModeYoutube = v.findViewById<View>(R.id.btnModeYoutube)

            val rightViewSpeed = v.findViewById<View>(R.id.rightViewSpeed)
            val rightViewNav = v.findViewById<View>(R.id.rightViewNav)
            val rightViewMusic = v.findViewById<View>(R.id.rightViewMusic)
            val rightViewVideo = v.findViewById<View>(R.id.rightViewVideo)

            fun selectRightMode(mode: Int) {
                currentRightMode = mode
                btnModeSpeed.setBackgroundResource(if (mode == 0) R.drawable.bg_mode_active else R.drawable.bg_mode_normal)
                btnModeNav.setBackgroundResource(if (mode == 1) R.drawable.bg_mode_active else R.drawable.bg_mode_normal)
                btnModeMusic.setBackgroundResource(if (mode == 2) R.drawable.bg_mode_active else R.drawable.bg_mode_normal)
                btnModeYoutube.setBackgroundResource(if (mode == 3) R.drawable.bg_mode_active else R.drawable.bg_mode_normal)

                rightViewSpeed.visibility = if (mode == 0) View.VISIBLE else View.GONE
                rightViewNav.visibility = if (mode == 1) View.VISIBLE else View.GONE
                rightViewMusic.visibility = if (mode == 2) View.VISIBLE else View.GONE
                rightViewVideo.visibility = if (mode == 3) View.VISIBLE else View.GONE
            }

            btnModeSpeed.setOnClickListener { selectRightMode(0) }
            btnModeNav.setOnClickListener { selectRightMode(1) }
            btnModeMusic.setOnClickListener { selectRightMode(2) }
            btnModeYoutube.setOnClickListener { selectRightMode(3) }
            selectRightMode(1) // 預設右側顯示導航動態區

            // 右下全螢幕切換鍵：在車速模式展開滿版儀表；在導航/音樂/影音模式可直接展開或一鍵啟動全螢幕 App
            v.findViewById<View>(R.id.btnRightFullscreen).setOnClickListener {
                toggleRightFullscreen()
            }
            v.findViewById<View>(R.id.btnRightFullscreen).setOnLongClickListener {
                when (currentRightMode) {
                    1 -> activity.launchApp(activity.getSlotPackage("right_nav1", "com.google.android.apps.maps"))
                    2 -> activity.launchApp(activity.getSlotPackage("left_music", "com.spotify.music"))
                    3 -> activity.launchApp(activity.getSlotPackage("right_yt", "com.google.android.youtube"))
                    else -> toggleRightFullscreen()
                }
                true
            }

            // 右側導航區按鈕
            val btnNav1 = v.findViewById<TextView>(R.id.btnRightNav1)
            btnNav1.text = activity.getSlotLabel("right_nav1", "Google 地圖")
            btnNav1.setOnClickListener {
                activity.launchApp(activity.getSlotPackage("right_nav1", "com.google.android.apps.maps"))
            }
            btnNav1.setOnLongClickListener {
                activity.showAppPicker("right_nav1") { _, label -> btnNav1.text = label }
                true
            }

            val btnNav2 = v.findViewById<TextView>(R.id.btnRightNav2)
            btnNav2.text = activity.getSlotLabel("right_nav2", "導航王")
            btnNav2.setOnClickListener {
                activity.launchApp(activity.getSlotPackage("right_nav2", "com.kingwaytek.naviking3d"))
            }
            btnNav2.setOnLongClickListener {
                activity.showAppPicker("right_nav2") { _, label -> btnNav2.text = label }
                true
            }

            // 右側音樂區按鈕
            v.findViewById<View>(R.id.btnRightPrev)
                .setOnClickListener { activity.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PREVIOUS) }
            v.findViewById<View>(R.id.btnRightPlay)
                .setOnClickListener { activity.sendMediaKey(KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE) }
            v.findViewById<View>(R.id.btnRightNext)
                .setOnClickListener { activity.sendMediaKey(KeyEvent.KEYCODE_MEDIA_NEXT) }

            // 右側影音區按鈕
            val btnYt = v.findViewById<TextView>(R.id.btnRightYouTube)
            btnYt.text = activity.getSlotLabel("right_yt", "YouTube")
            btnYt.setOnClickListener {
                activity.launchApp(activity.getSlotPackage("right_yt", "com.google.android.youtube"))
            }
            btnYt.setOnLongClickListener {
                activity.showAppPicker("right_yt") { _, label -> btnYt.text = label }
                true
            }

            val btnNf = v.findViewById<TextView>(R.id.btnRightNetflix)
            btnNf.text = activity.getSlotLabel("right_nf", "NETFLIX")
            btnNf.setOnClickListener {
                activity.launchApp(activity.getSlotPackage("right_nf", "com.netflix.mediaclient"))
            }
            btnNf.setOnLongClickListener {
                activity.showAppPicker("right_nf") { _, label -> btnNf.text = label }
                true
            }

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

    fun toggleRightFullscreen() {
        val v = homeHolder?.itemView ?: return
        isRightFullscreen = !isRightFullscreen
        val leftPanel = v.findViewById<View>(R.id.panelLeftContainer)
        val rightPanel = v.findViewById<View>(R.id.panelRightContainer)
        val params = rightPanel.layoutParams as LinearLayout.LayoutParams
        if (isRightFullscreen) {
            leftPanel.visibility = View.GONE
            params.weight = 1.0f
        } else {
            leftPanel.visibility = View.VISIBLE
            params.weight = 0.56f
        }
        rightPanel.layoutParams = params
    }

    private fun setupDockSlot(
        root: View,
        slotId: Int,
        iconId: Int,
        plusId: Int,
        key: String,
        defaultPkg: String
    ) {
        val slotView = root.findViewById<View>(slotId)
        val ivIcon = root.findViewById<ImageView>(iconId)
        val tvPlus = root.findViewById<TextView>(plusId)

        fun renderSlot() {
            val pkg = activity.getSlotPackage(key, defaultPkg)
            val icon = activity.getAppIcon(pkg)
            if (icon != null) {
                ivIcon.setImageDrawable(icon)
                ivIcon.visibility = View.VISIBLE
                tvPlus.visibility = View.GONE
            } else {
                ivIcon.setImageDrawable(null)
                ivIcon.visibility = View.GONE
                tvPlus.visibility = View.VISIBLE
            }
        }

        renderSlot()

        slotView.setOnClickListener {
            val pkg = activity.getSlotPackage(key, defaultPkg)
            if (pkg.isNotBlank() && activity.getAppIcon(pkg) != null) {
                activity.launchApp(pkg)
            } else {
                activity.showAppPicker(key, allowClear = true) { _, _ -> renderSlot() }
            }
        }
        slotView.setOnLongClickListener {
            activity.showAppPicker(key, allowClear = true) { _, _ -> renderSlot() }
            true
        }
    }

    fun updateSpeed(kmh: Int) {
        val v = homeHolder?.itemView ?: return
        v.findViewById<TextView>(R.id.tvBigSpeed)?.text = kmh.toString()
        v.findViewById<TextView>(R.id.tvNavMiniSpeed)?.text = "$kmh km/h"
        v.findViewById<TextView>(R.id.tvGpsStatus)?.text = "GPS 定位正常 · 即時更新中"
    }

    fun updateNetworkText(text: String) {
        homeHolder?.itemView?.findViewById<TextView>(R.id.tvWifiStatus)?.text = text
    }

    fun refreshAppsIfReady() {
        appGridAdapter?.updateItems(activity.getInstalledLaunchableApps())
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
