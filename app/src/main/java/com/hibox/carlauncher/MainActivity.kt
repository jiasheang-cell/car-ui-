package com.hibox.carlauncher

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Drawable
import android.media.AudioManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.util.TypedValue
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

class MainActivity : AppCompatActivity() {

    private lateinit var rootContainer: FrameLayout
    private lateinit var viewPager: ViewPager2
    private lateinit var screenSaverOverlay: View
    private lateinit var pagerAdapter: LauncherPagerAdapter

    private val prefs by lazy { getSharedPreferences("launcher_v6_jhy", Context.MODE_PRIVATE) }
    private var connectivityManager: ConnectivityManager? = null
    private var networkCallback: ConnectivityManager.NetworkCallback? = null

    // true = 深黑金屬（截圖中款）；false = 冰藍玻璃（截圖上款）
    var isDarkMetallic: Boolean = true
        private set

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableFullscreen()
        setContentView(R.layout.activity_main)

        rootContainer = findViewById(R.id.rootContainer)
        viewPager = findViewById(R.id.viewPager)
        screenSaverOverlay = findViewById(R.id.screenSaverOverlay)

        isDarkMetallic = prefs.getBoolean("jhy_dark_metallic", true)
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
            if (isDarkMetallic) R.drawable.bg_jhy_dark else R.drawable.bg_jhy_blue
        )
    }

    fun toggleJhyStyle() {
        isDarkMetallic = !isDarkMetallic
        prefs.edit().putBoolean("jhy_dark_metallic", isDarkMetallic).apply()
        applyRootBackground()
        pagerAdapter.applyThemeToHome(isDarkMetallic)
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
    fun getSlotPackage(key: String, defaultPkg: String = ""): String {
        return prefs.getString("${key}_pkg", defaultPkg) ?: defaultPkg
    }

    fun saveSlotPackage(key: String, pkg: String) {
        prefs.edit().putString("${key}_pkg", pkg).apply()
    }

    fun getPillarTitle(key: String, defaultTitle: String): String {
        return prefs.getString("${key}_title", defaultTitle) ?: defaultTitle
    }

    fun getPillarSub(key: String, defaultSub: String): String {
        return prefs.getString("${key}_sub", defaultSub) ?: defaultSub
    }

    fun getPillarTextSize(key: String, defaultSp: Float): Float {
        return prefs.getFloat("${key}_size", defaultSp)
    }

    fun showPillarCustomizeDialog(
        key: String,
        defaultTitle: String,
        defaultSub: String,
        tvTitle: TextView,
        tvSub: TextView
    ) {
        val scroll = ScrollView(this)
        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 28, 48, 16)
        }
        scroll.addView(container)

        val curTitle = getPillarTitle(key, defaultTitle)
        val curSub = getPillarSub(key, defaultSub)
        val curSize = getPillarTextSize(key, 19f)

        container.addView(TextView(this).apply { text = "主標題文字：" })
        val etTitle = EditText(this).apply {
            setText(curTitle)
            setSingleLine(true)
        }
        container.addView(etTitle)

        container.addView(TextView(this).apply {
            text = "副標題文字："
            setPadding(0, 16, 0, 0)
        })
        val etSub = EditText(this).apply {
            setText(curSub)
            setSingleLine(true)
        }
        container.addView(etSub)

        val lblFont = TextView(this).apply {
            text = "標題文字大小：${curSize.toInt()} sp"
            setPadding(0, 20, 0, 4)
        }
        val sbFont = SeekBar(this).apply {
            max = 18 // 14sp ~ 32sp
            progress = (curSize.toInt() - 14).coerceIn(0, 18)
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                    lblFont.text = "標題文字大小：${p + 14} sp"
                }
                override fun onStartTrackingTouch(sb: SeekBar?) {}
                override fun onStopTrackingTouch(sb: SeekBar?) {}
            })
        }
        container.addView(lblFont)
        container.addView(sbFont)

        var dialogRef: AlertDialog? = null
        val btnPickApp = Button(this).apply {
            text = "更換此卡片綁定的 App"
            setOnClickListener {
                dialogRef?.dismiss()
                showAppPicker(key) { _, _ -> }
            }
        }
        val lp = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        ).apply { topMargin = 20 }
        container.addView(btnPickApp, lp)

        dialogRef = AlertDialog.Builder(this)
            .setTitle("自訂卡片：$curTitle")
            .setView(scroll)
            .setPositiveButton("套用") { _, _ ->
                val newTitle = etTitle.text.toString().ifBlank { defaultTitle }
                val newSub = etSub.text.toString().ifBlank { defaultSub }
                val newSp = (sbFont.progress + 14).toFloat()
                prefs.edit()
                    .putString("${key}_title", newTitle)
                    .putString("${key}_sub", newSub)
                    .putFloat("${key}_size", newSp)
                    .apply()
                tvTitle.text = newTitle
                tvSub.text = newSub
                tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, newSp)
                Toast.makeText(this, "已更新 $newTitle", Toast.LENGTH_SHORT).show()
            }
            .setNeutralButton("還原預設") { _, _ ->
                prefs.edit()
                    .remove("${key}_title")
                    .remove("${key}_sub")
                    .remove("${key}_size")
                    .remove("${key}_pkg")
                    .apply()
                tvTitle.text = defaultTitle
                tvSub.text = defaultSub
                tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, 19f)
                Toast.makeText(this, "已還原預設", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("取消", null)
            .show()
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

    fun showAppPicker(slotKey: String, allowClear: Boolean = false, onBound: (String, String) -> Unit) {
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
                onBound(picked.packageName, picked.label)
                Toast.makeText(this, "已綁定：${picked.label}", Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("取消", null)

        if (allowClear) {
            builder.setNeutralButton("清除捷徑") { _, _ ->
                saveSlotPackage(slotKey, "")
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

    fun launchCarPlay(slotKey: String) {
        val savedPkg = getSlotPackage(slotKey)
        if (savedPkg.isNotBlank()) {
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
        Toast.makeText(this, "請長按「AutoLink」卡片，選擇盒子內建的 CarPlay App", Toast.LENGTH_LONG).show()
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
            v.findViewById<View>(R.id.btnThemeStyle)
                .setOnClickListener { activity.toggleJhyStyle() }
            v.findViewById<View>(R.id.btnScreenOff)
                .setOnClickListener { activity.showScreenSaver() }
            v.findViewById<View>(R.id.btnBoost)
                .setOnClickListener { activity.boostMemory() }

            // 5 張主卡片
            setupPillar(
                card = v.findViewById(R.id.cardPillar1),
                tvTitle = v.findViewById(R.id.tvPillar1Title),
                tvSub = v.findViewById(R.id.tvPillar1Sub),
                key = "pillar_1",
                defaultTitle = "原車系統",
                defaultSub = "ENTER"
            ) {
                val pkg = activity.getSlotPackage("pillar_1")
                if (pkg.isNotBlank()) activity.launchApp(pkg)
                else activity.openSystemSettings(Settings.ACTION_SETTINGS)
            }

            setupPillar(
                card = v.findViewById(R.id.cardPillar2),
                tvTitle = v.findViewById(R.id.tvPillar2Title),
                tvSub = v.findViewById(R.id.tvPillar2Sub),
                key = "pillar_2",
                defaultTitle = "導航",
                defaultSub = "NAVIGATION"
            ) {
                val pkg = activity.getSlotPackage("pillar_2", "com.google.android.apps.maps")
                activity.launchApp(pkg)
            }

            setupPillar(
                card = v.findViewById(R.id.cardPillar3),
                tvTitle = v.findViewById(R.id.tvPillar3Title),
                tvSub = v.findViewById(R.id.tvPillar3Sub),
                key = "pillar_3",
                defaultTitle = "AutoLink",
                defaultSub = "CONNECT"
            ) {
                activity.launchCarPlay("pillar_3")
            }

            setupPillar(
                card = v.findViewById(R.id.cardPillar4),
                tvTitle = v.findViewById(R.id.tvPillar4Title),
                tvSub = v.findViewById(R.id.tvPillar4Sub),
                key = "pillar_4",
                defaultTitle = "電話",
                defaultSub = "BLUETOOTH"
            ) {
                val pkg = activity.getSlotPackage("pillar_4")
                if (pkg.isNotBlank()) activity.launchApp(pkg)
                else activity.openSystemSettings(Settings.ACTION_BLUETOOTH_SETTINGS)
            }

            setupPillar(
                card = v.findViewById(R.id.cardPillar5),
                tvTitle = v.findViewById(R.id.tvPillar5Title),
                tvSub = v.findViewById(R.id.tvPillar5Sub),
                key = "pillar_5",
                defaultTitle = "音樂",
                defaultSub = "MUSIC"
            ) {
                val pkg = activity.getSlotPackage("pillar_5", "com.spotify.music")
                activity.launchApp(pkg)
            }

            // 底部 Dock
            v.findViewById<View>(R.id.btnDockAllApps).setOnClickListener { onSwitchPage(1) }
            v.findViewById<View>(R.id.btnDockSettings)
                .setOnClickListener { activity.openSystemSettings(Settings.ACTION_SETTINGS) }
            v.findViewById<View>(R.id.tcDockTime).setOnClickListener { activity.showScreenSaver() }

            setupDockSlot(v, R.id.dockSlot1, R.id.ivDock1, R.id.tvDock1Plus, "dock_1", "com.google.android.youtube")
            setupDockSlot(v, R.id.dockSlot2, R.id.ivDock2, R.id.tvDock2Plus, "dock_2", "com.netflix.mediaclient")
            setupDockSlot(v, R.id.dockSlot3, R.id.ivDock3, R.id.tvDock3Plus, "dock_3", "")
            setupDockSlot(v, R.id.dockSlot4, R.id.ivDock4, R.id.tvDock4Plus, "dock_4", "")
            setupDockSlot(v, R.id.dockSlot5, R.id.ivDock5, R.id.tvDock5Plus, "dock_5", "")
            setupDockSlot(v, R.id.dockSlot6, R.id.ivDock6, R.id.tvDock6Plus, "dock_6", "")

            applyThemeToHome(activity.isDarkMetallic)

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

    private fun setupPillar(
        card: View,
        tvTitle: TextView,
        tvSub: TextView,
        key: String,
        defaultTitle: String,
        defaultSub: String,
        onClick: () -> Unit
    ) {
        tvTitle.text = activity.getPillarTitle(key, defaultTitle)
        tvSub.text = activity.getPillarSub(key, defaultSub)
        tvTitle.setTextSize(TypedValue.COMPLEX_UNIT_SP, activity.getPillarTextSize(key, 19f))

        card.setOnClickListener { onClick() }
        card.setOnLongClickListener {
            activity.showPillarCustomizeDialog(key, defaultTitle, defaultSub, tvTitle, tvSub)
            true
        }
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

    fun updateNetworkText(text: String) {
        homeHolder?.itemView?.findViewById<TextView>(R.id.tvWifiStatus)?.text = text
    }

    fun refreshAppsIfReady() {
        appGridAdapter?.updateItems(activity.getInstalledLaunchableApps())
    }

    fun applyThemeToHome(darkMetallic: Boolean) {
        val v = homeHolder?.itemView ?: return
        val cardBg = if (darkMetallic) R.drawable.bg_jhy_card_dark else R.drawable.bg_jhy_card_blue
        val pillars = listOf(
            R.id.cardPillar1, R.id.cardPillar2, R.id.cardPillar3, R.id.cardPillar4, R.id.cardPillar5
        )
        for (id in pillars) {
            v.findViewById<View>(id).setBackgroundResource(cardBg)
        }
        v.findViewById<TextView>(R.id.btnThemeStyle).text =
            if (darkMetallic) "風格：深黑金屬" else "風格：冰藍玻璃"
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
