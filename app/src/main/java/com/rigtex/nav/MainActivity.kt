package com.rigtex.nav

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.content.res.ColorStateList
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.text.InputType
import android.graphics.Typeface
import android.transition.AutoTransition
import android.transition.TransitionManager
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.progressindicator.LinearProgressIndicator
import java.io.File
import java.util.Locale

class MainActivity : AppCompatActivity() {

    private data class SampleTurn(
        val distance: String,
        val direction: DirectionArt.Type,
        val road: String,
        val etaSummary: String
    )

    private lateinit var rootContainer: ViewGroup
    private lateinit var tvMasterState: TextView
    private lateinit var switchForwarding: MaterialSwitch

    private lateinit var badgeLiveState: View
    private lateinit var ivLiveStateIcon: ImageView
    private lateinit var tvLiveStateLabel: TextView
    private lateinit var tvLiveTimestamp: TextView
    private lateinit var bandScreenContainer: View
    private lateinit var tvBandTitle: TextView
    private lateinit var tvBandArt: TextView
    private lateinit var tvBandRoad: TextView
    private lateinit var tvBandEta: TextView
    private lateinit var tvCockpitDistance: TextView
    private lateinit var tvCockpitDirection: TextView
    private lateinit var tvCockpitEta: TextView
    private lateinit var tvCockpitHint: TextView
    private lateinit var btnTestBand: MaterialButton
    private lateinit var btnSecondaryCockpit: MaterialButton

    private lateinit var ivSetupSummaryIcon: ImageView
    private lateinit var tvSetupSummaryTitle: TextView
    private lateinit var tvSetupSummarySub: TextView
    private lateinit var ivSetupChevron: ImageView
    private lateinit var containerSetupItems: View
    private lateinit var ivPostNotifIcon: ImageView
    private lateinit var tvPostNotifDesc: TextView
    private lateinit var btnRequestPostNotif: MaterialButton
    private lateinit var ivListenerIcon: ImageView
    private lateinit var tvListenerDesc: TextView
    private lateinit var btnOpenListenerSettings: MaterialButton
    private lateinit var ivBatteryIcon: ImageView
    private lateinit var tvBatteryDesc: TextView
    private lateinit var btnBatterySettings: MaterialButton
    private lateinit var tvAutostartDesc: TextView
    private lateinit var btnAutostartSettings: MaterialButton

    private lateinit var tvStyleSelectedName: TextView
    private lateinit var tvStyleSelectedCaption: TextView
    private lateinit var containerStyleOptions: LinearLayout
    private val styleOptionViews = mutableMapOf<DirectionArt.Style, Pair<MaterialCardView, TextView>>()

    private lateinit var tvCooldownValue: TextView
    private lateinit var btnCooldown1: MaterialButton
    private lateinit var btnCooldown2: MaterialButton
    private lateinit var btnCooldown5: MaterialButton
    private lateinit var btnCooldownCustom: MaterialButton

    private lateinit var tvAutoDismissValue: TextView
    private lateinit var btnDismiss3: MaterialButton
    private lateinit var btnDismiss5: MaterialButton
    private lateinit var btnDismissKeep: MaterialButton
    private lateinit var btnDismissCustom: MaterialButton
    private lateinit var switchShowEta: MaterialSwitch

    private lateinit var tvAppVersion: TextView
    private lateinit var tvUpdateStatus: TextView
    private lateinit var progressUpdate: LinearProgressIndicator
    private lateinit var btnCheckUpdate: MaterialButton

    private lateinit var ivGuideChevron: ImageView
    private lateinit var containerGuideBody: View

    private val clockHandler = Handler(Looper.getMainLooper())
    private var liveSnapshot: NavigationStateHolder.Snapshot = NavigationStateHolder.getSnapshot()
    private var sampleIndex = 0
    private var lastRenderedPreviewKey = ""
    private var setupExpandedByUser: Boolean? = null
    private var isGuideExpanded = false
    private var pendingRelease: AppUpdater.ReleaseInfo? = null
    private var downloadedApkFile: File? = null
    private var waitingInstallPermission = false
    private var isUpdateBusy = false

    private val samples = listOf(
        SampleTurn("2,9 km", DirectionArt.Type.U_TURN, "Jalan Jogja - Solo", "15 mnt · 5,5 km · 08.23"),
        SampleTurn("200 m", DirectionArt.Type.LEFT, "Jl. Jend. Sudirman", "12 mnt · 4,2 km · 08.20"),
        SampleTurn("150 m", DirectionArt.Type.RIGHT, "Jl. Gatot Subroto", "8 mnt · 2,8 km · 08.16"),
        SampleTurn("300 m", DirectionArt.Type.ROUNDABOUT, "Bundaran HI", "6 mnt · 1,9 km · 08.14"),
        SampleTurn("120 m", DirectionArt.Type.SLIGHT_LEFT, "Jl. MH Thamrin", "4 mnt · 1,1 km · 08.12"),
        SampleTurn("500 m", DirectionArt.Type.STRAIGHT, "Jl. Rasuna Said", "18 mnt · 7,4 km · 08.26"),
        SampleTurn("30 m", DirectionArt.Type.DESTINATION, "Tujuan di kanan", "1 mnt · 30 m · 08.09")
    )

    private val stateListener: (NavigationStateHolder.Snapshot) -> Unit = { snapshot ->
        liveSnapshot = snapshot
        renderCockpit(animatePreview = true)
    }

    private val clockTicker = object : Runnable {
        override fun run() {
            if (liveSnapshot.isNavigating && liveSnapshot.lastUpdatedElapsedMs > 0L) {
                tvLiveTimestamp.text = formatRelativeElapsed(liveSnapshot.lastUpdatedElapsedMs)
            }
            clockHandler.postDelayed(this, 1_000L)
        }
    }

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            refreshAllViews(animateLayout = true)
            val message = if (granted) {
                "Izin notifikasi diaktifkan"
            } else {
                "Izin notifikasi ditolak, buka Pengaturan Aplikasi jika perlu"
            }
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        NavigationNotificationHelper.ensureChannel(this)
        NavKeepAliveService.ensureServiceChannel(this)
        AppUpdater.cleanupOldUpdates(this)
        bindViews()
        setupListeners()
        refreshAllViews(animateLayout = false)
    }

    override fun onStart() {
        super.onStart()
        NavigationStateHolder.addListener(stateListener)
        clockHandler.post(clockTicker)
    }

    override fun onResume() {
        super.onResume()
        ensureBackgroundEngineState()
        MapsNotificationListener.syncNow(forceForward = false)
        refreshAllViews(animateLayout = false)
        if (waitingInstallPermission) {
            waitingInstallPermission = false
            val apk = downloadedApkFile
            if (apk != null && apk.exists() && packageManager.canRequestPackageInstalls()) {
                launchApkInstaller(apk)
            }
        }
    }

    override fun onStop() {
        super.onStop()
        NavigationStateHolder.removeListener(stateListener)
        clockHandler.removeCallbacks(clockTicker)
    }

    private fun bindViews() {
        rootContainer = findViewById(R.id.rootContainer)
        tvMasterState = findViewById(R.id.tvMasterState)
        switchForwarding = findViewById(R.id.switchForwarding)

        badgeLiveState = findViewById(R.id.badgeLiveState)
        ivLiveStateIcon = findViewById(R.id.ivLiveStateIcon)
        tvLiveStateLabel = findViewById(R.id.tvLiveStateLabel)
        tvLiveTimestamp = findViewById(R.id.tvLiveTimestamp)
        bandScreenContainer = findViewById(R.id.bandScreenContainer)
        tvBandTitle = findViewById(R.id.tvBandTitle)
        tvBandArt = findViewById(R.id.tvBandArt)
        tvBandRoad = findViewById(R.id.tvBandRoad)
        tvBandEta = findViewById(R.id.tvBandEta)
        tvCockpitDistance = findViewById(R.id.tvCockpitDistance)
        tvCockpitDirection = findViewById(R.id.tvCockpitDirection)
        tvCockpitEta = findViewById(R.id.tvCockpitEta)
        tvCockpitHint = findViewById(R.id.tvCockpitHint)
        btnTestBand = findViewById(R.id.btnTestBand)
        btnSecondaryCockpit = findViewById(R.id.btnSecondaryCockpit)

        ivSetupSummaryIcon = findViewById(R.id.ivSetupSummaryIcon)
        tvSetupSummaryTitle = findViewById(R.id.tvSetupSummaryTitle)
        tvSetupSummarySub = findViewById(R.id.tvSetupSummarySub)
        ivSetupChevron = findViewById(R.id.ivSetupChevron)
        containerSetupItems = findViewById(R.id.containerSetupItems)
        ivPostNotifIcon = findViewById(R.id.ivPostNotifIcon)
        tvPostNotifDesc = findViewById(R.id.tvPostNotifDesc)
        btnRequestPostNotif = findViewById(R.id.btnRequestPostNotif)
        ivListenerIcon = findViewById(R.id.ivListenerIcon)
        tvListenerDesc = findViewById(R.id.tvListenerDesc)
        btnOpenListenerSettings = findViewById(R.id.btnOpenListenerSettings)
        ivBatteryIcon = findViewById(R.id.ivBatteryIcon)
        tvBatteryDesc = findViewById(R.id.tvBatteryDesc)
        btnBatterySettings = findViewById(R.id.btnBatterySettings)
        tvAutostartDesc = findViewById(R.id.tvAutostartDesc)
        btnAutostartSettings = findViewById(R.id.btnAutostartSettings)
        tvAutostartDesc.text = "Aktifkan Mulai Otomatis / Latar Belakang (${Build.MANUFACTURER})"

        tvStyleSelectedName = findViewById(R.id.tvStyleSelectedName)
        tvStyleSelectedCaption = findViewById(R.id.tvStyleSelectedCaption)
        containerStyleOptions = findViewById(R.id.containerStyleOptions)
        buildStyleOptionCards()

        tvCooldownValue = findViewById(R.id.tvCooldownValue)
        btnCooldown1 = findViewById(R.id.btnCooldown1)
        btnCooldown2 = findViewById(R.id.btnCooldown2)
        btnCooldown5 = findViewById(R.id.btnCooldown5)
        btnCooldownCustom = findViewById(R.id.btnCooldownCustom)

        tvAutoDismissValue = findViewById(R.id.tvAutoDismissValue)
        btnDismiss3 = findViewById(R.id.btnDismiss3)
        btnDismiss5 = findViewById(R.id.btnDismiss5)
        btnDismissKeep = findViewById(R.id.btnDismissKeep)
        btnDismissCustom = findViewById(R.id.btnDismissCustom)
        switchShowEta = findViewById(R.id.switchShowEta)

        tvAppVersion = findViewById(R.id.tvAppVersion)
        tvUpdateStatus = findViewById(R.id.tvUpdateStatus)
        progressUpdate = findViewById(R.id.progressUpdate)
        btnCheckUpdate = findViewById(R.id.btnCheckUpdate)
        tvAppVersion.text = "v${AppUpdater.getCurrentVersionName(this)}"

        ivGuideChevron = findViewById(R.id.ivGuideChevron)
        containerGuideBody = findViewById(R.id.containerGuideBody)
    }

    private fun setupListeners() {
        switchForwarding.isChecked = NavPreferences.isForwardingEnabled(this)
        switchForwarding.setOnCheckedChangeListener { _, isChecked ->
            NavPreferences.setForwardingEnabled(this, isChecked)
            if (isChecked) {
                ensureBackgroundEngineState()
                MapsNotificationListener.syncNow(forceForward = true)
            } else {
                NavKeepAliveService.stop(this)
                NavigationNotificationHelper.cancelNavigationNotification(this)
            }
            refreshAllViews(animateLayout = true)
        }

        btnTestBand.setOnClickListener { sendTestBandNotification() }

        btnSecondaryCockpit.setOnClickListener {
            if (liveSnapshot.isNavigating) {
                MapsNotificationListener.syncNow(forceForward = true)
                Toast.makeText(this, "Menyinkronkan rute aktif ke Band", Toast.LENGTH_SHORT).show()
            } else {
                sampleIndex = (sampleIndex + 1) % samples.size
                renderCockpit(animatePreview = true)
            }
        }

        findViewById<View>(R.id.headerSetupChecklist).setOnClickListener {
            val currentlyVisible = containerSetupItems.visibility == View.VISIBLE
            setupExpandedByUser = !currentlyVisible
            applySetupExpansion(expanded = !currentlyVisible, animateLayout = true)
        }

        btnRequestPostNotif.setOnClickListener { handlePostNotificationPermission() }
        btnOpenListenerSettings.setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        btnBatterySettings.setOnClickListener { openBatteryOptimizationSettings() }
        btnAutostartSettings.setOnClickListener { openOemAutostartSettings() }

        btnCooldown1.setOnClickListener { updateCooldown(1) }
        btnCooldown2.setOnClickListener { updateCooldown(2) }
        btnCooldown5.setOnClickListener { updateCooldown(5) }
        btnCooldownCustom.setOnClickListener {
            showSecondsInputDialog(
                title = "Jeda Update Band (detik)",
                hint = "Isi 0 untuk instan tanpa jeda, atau 1 sampai 300 detik",
                currentValue = NavPreferences.getCooldownSeconds(this)
            ) { seconds -> updateCooldown(seconds) }
        }

        btnDismiss3.setOnClickListener { updateAutoDismiss(3) }
        btnDismiss5.setOnClickListener { updateAutoDismiss(5) }
        btnDismissKeep.setOnClickListener { updateAutoDismiss(0) }
        btnDismissCustom.setOnClickListener {
            showSecondsInputDialog(
                title = "Auto-Hapus Notifikasi (detik)",
                hint = "Isi 0 agar notifikasi tetap tampil, atau 1 sampai 300 detik",
                currentValue = NavPreferences.getAutoDismissSeconds(this)
            ) { seconds -> updateAutoDismiss(seconds) }
        }

        switchShowEta.isChecked = NavPreferences.isShowEtaEnabled(this)
        switchShowEta.setOnCheckedChangeListener { _, isChecked ->
            NavPreferences.setShowEtaEnabled(this, isChecked)
            NavigationStateHolder.refreshFormatting(
                style = DirectionArt.getSelectedStyle(this),
                showEta = isChecked
            )
            renderCockpit(animatePreview = true)
        }

        btnCheckUpdate.setOnClickListener { handleUpdateButtonClick() }

        findViewById<View>(R.id.headerGuide).setOnClickListener {
            isGuideExpanded = !isGuideExpanded
            if (areAnimationsEnabled()) {
                TransitionManager.beginDelayedTransition(
                    rootContainer,
                    AutoTransition().setDuration(180L)
                )
            }
            containerGuideBody.visibility = if (isGuideExpanded) View.VISIBLE else View.GONE
            rotateChevron(ivGuideChevron, isGuideExpanded)
        }
    }

    private fun selectArrowStyle(style: DirectionArt.Style) {
        DirectionArt.setSelectedStyle(this, style)
        NavigationStateHolder.refreshFormatting(
            style = style,
            showEta = NavPreferences.isShowEtaEnabled(this)
        )
        renderStyleSelector()
        renderCockpit(animatePreview = true)
    }

    private fun updateCooldown(seconds: Int) {
        NavPreferences.setCooldownSeconds(this, seconds)
        renderCooldownSelector()
    }

    private fun updateAutoDismiss(seconds: Int) {
        NavPreferences.setAutoDismissSeconds(this, seconds)
        renderAutoDismissSelector()
    }

    private fun refreshAllViews(animateLayout: Boolean) {
        val enabled = NavPreferences.isForwardingEnabled(this)
        if (switchForwarding.isChecked != enabled) {
            switchForwarding.isChecked = enabled
        }
        val showEta = NavPreferences.isShowEtaEnabled(this)
        if (switchShowEta.isChecked != showEta) {
            switchShowEta.isChecked = showEta
        }
        tvMasterState.text = if (enabled) "Aktif" else "Mati"
        tvMasterState.setTextColor(
            ContextCompat.getColor(
                this,
                if (enabled) R.color.accent_amber else R.color.text_secondary
            )
        )

        renderSetupChecklist(animateLayout)
        renderStyleSelector()
        renderCooldownSelector()
        renderAutoDismissSelector()
        renderCockpit(animatePreview = false)
    }

    private fun renderCockpit(animatePreview: Boolean) {
        val forwardingEnabled = NavPreferences.isForwardingEnabled(this)
        val postGranted = NavigationNotificationHelper.hasPostNotificationPermission(this)
        val listenerEnabled = isNotificationListenerEnabled()
        val snap = liveSnapshot

        val isReady = postGranted && listenerEnabled
        when {
            !isReady -> {
                setLiveBadge(
                    label = "Butuh izin",
                    iconRes = R.drawable.ic_alert_circle,
                    textColorRes = R.color.status_warn,
                    bgColorRes = R.color.status_warn_tint
                )
                tvLiveTimestamp.text = "Setup belum selesai"
            }
            !forwardingEnabled -> {
                setLiveBadge(
                    label = "Penerusan mati",
                    iconRes = R.drawable.ic_alert_circle,
                    textColorRes = R.color.text_secondary,
                    bgColorRes = R.color.bg_surface_alt
                )
                tvLiveTimestamp.text = "Pratinjau"
            }
            snap.isNavigating -> {
                setLiveBadge(
                    label = "Live Maps",
                    iconRes = R.drawable.ic_check_circle,
                    textColorRes = R.color.status_ok,
                    bgColorRes = R.color.status_ok_tint
                )
                tvLiveTimestamp.text = if (snap.lastUpdatedElapsedMs > 0L) {
                    formatRelativeElapsed(snap.lastUpdatedElapsedMs)
                } else {
                    "Aktif"
                }
            }
            !snap.listenerConnected -> {
                setLiveBadge(
                    label = "Menyambung...",
                    iconRes = R.drawable.ic_alert_circle,
                    textColorRes = R.color.accent_amber,
                    bgColorRes = R.color.accent_amber_tint
                )
                tvLiveTimestamp.text = "Cek Akses Notif"
            }
            else -> {
                setLiveBadge(
                    label = "Siaga",
                    iconRes = R.drawable.ic_check_circle,
                    textColorRes = R.color.status_ok,
                    bgColorRes = R.color.status_ok_tint
                )
                tvLiveTimestamp.text = "Menunggu Maps"
            }
        }

        val previewKey: String
        if (snap.isNavigating) {
            previewKey = "${snap.formattedTitle}|${snap.formattedArt}|${snap.formattedRoad}|${snap.formattedEta}"
            tvBandTitle.text = snap.formattedTitle
            tvBandArt.text = snap.formattedArt
            tvBandRoad.text = snap.formattedRoad.ifBlank { "Google Maps" }
            applyEtaText(snap.formattedEta)
            tvCockpitDistance.text = snap.distance ?: "Aktif"
            tvCockpitDirection.text = snap.direction.shortLabel
            tvCockpitHint.text = buildString {
                if (snap.formattedRoad.isNotBlank()) {
                    append(snap.formattedRoad)
                    append("\n")
                }
                append(snap.deliveryNote.ifBlank { "Terpantau realtime" })
            }
            btnSecondaryCockpit.text = "Sinkronkan Ulang"
        } else {
            val sample = samples[sampleIndex % samples.size]
            val formatted = DirectionArt.formatParts(
                context = this,
                distance = sample.distance,
                direction = sample.direction,
                roadOrDetail = sample.road,
                etaSummary = sample.etaSummary
            )
            previewKey = "${formatted.title}|${formatted.art}|${formatted.shortRoad}|${formatted.shortEta}"
            tvBandTitle.text = formatted.title
            tvBandArt.text = formatted.art
            tvBandRoad.text = formatted.shortRoad
            applyEtaText(formatted.shortEta)
            tvCockpitDistance.text = sample.distance
            tvCockpitDirection.text = sample.direction.shortLabel
            tvCockpitHint.text = when {
                !isReady -> "Selesaikan checklist izin di bawah agar navigasi Google Maps terbaca."
                !forwardingEnabled -> "Nyalakan sakelar Aktif di kanan atas untuk meneruskan arah ke Band."
                else -> {
                    val bgStatus = if (snap.keepAliveRunning) {
                        "Latar aktif · cek ${snap.heartbeatCount}x · terkirim ${snap.forwardedCount}x"
                    } else {
                        "Layanan latar sedang bersiap"
                    }
                    "Mulai rute Google Maps untuk update realtime.\n$bgStatus"
                }
            }
            btnSecondaryCockpit.text = "Ganti Contoh Arah"
        }

        if (animatePreview && previewKey != lastRenderedPreviewKey && areAnimationsEnabled()) {
            bandScreenContainer.animate().cancel()
            bandScreenContainer.alpha = 0.72f
            bandScreenContainer.translationY = 6f
            bandScreenContainer.animate()
                .alpha(1f)
                .translationY(0f)
                .setDuration(150L)
                .start()
        }
        lastRenderedPreviewKey = previewKey
    }

    private fun applyEtaText(eta: String) {
        val visible = eta.isNotBlank()
        tvBandEta.visibility = if (visible) View.VISIBLE else View.GONE
        tvCockpitEta.visibility = if (visible) View.VISIBLE else View.GONE
        if (visible) {
            tvBandEta.text = eta
            tvCockpitEta.text = eta
        }
    }

    private fun setLiveBadge(label: String, iconRes: Int, textColorRes: Int, bgColorRes: Int) {
        tvLiveStateLabel.text = label
        tvLiveStateLabel.setTextColor(ContextCompat.getColor(this, textColorRes))
        ivLiveStateIcon.setImageResource(iconRes)
        ivLiveStateIcon.imageTintList = ColorStateList.valueOf(
            ContextCompat.getColor(this, textColorRes)
        )
        badgeLiveState.backgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(this, bgColorRes)
        )
    }

    private fun renderSetupChecklist(animateLayout: Boolean) {
        val postGranted = NavigationNotificationHelper.hasPostNotificationPermission(this)
        val listenerEnabled = isNotificationListenerEnabled()
        val batteryUnrestricted = isIgnoringBatteryOptimizations()

        val readyCount = listOf(postGranted, listenerEnabled, batteryUnrestricted).count { it }
        val allReady = readyCount == 3

        ivSetupSummaryIcon.setImageResource(
            if (allReady) R.drawable.ic_check_circle else R.drawable.ic_alert_circle
        )
        tvSetupSummaryTitle.text = if (allReady) {
            "Semua izin siap (3/3)"
        } else {
            "Lengkapi izin ($readyCount/3)"
        }
        tvSetupSummarySub.text = if (allReady) {
            "Ketuk untuk memeriksa ulang izin atau baterai"
        } else {
            "Aktifkan item yang belum siap agar realtime lancar"
        }

        bindPermissionRow(
            granted = postGranted,
            icon = ivPostNotifIcon,
            desc = tvPostNotifDesc,
            button = btnRequestPostNotif,
            okDesc = "Aktif, siap kirim ke Huawei Health",
            missingDesc = "Diperlukan untuk mengirim panah ke Band",
            actionText = "Izinkan"
        )
        bindPermissionRow(
            granted = listenerEnabled,
            icon = ivListenerIcon,
            desc = tvListenerDesc,
            button = btnOpenListenerSettings,
            okDesc = "Aktif, membaca rute Google Maps",
            missingDesc = "Pilih RIGTEXNAV di daftar Akses Notifikasi",
            actionText = "Buka"
        )
        bindPermissionRow(
            granted = batteryUnrestricted,
            icon = ivBatteryIcon,
            desc = tvBatteryDesc,
            button = btnBatterySettings,
            okDesc = "Tanpa pembatasan baterai",
            missingDesc = "Atur Tanpa Pembatasan agar tidak mati di latar",
            actionText = "Atur"
        )

        val shouldExpand = setupExpandedByUser ?: !allReady
        applySetupExpansion(expanded = shouldExpand, animateLayout = animateLayout)
    }

    private fun applySetupExpansion(expanded: Boolean, animateLayout: Boolean) {
        if (animateLayout && areAnimationsEnabled()) {
            TransitionManager.beginDelayedTransition(
                rootContainer,
                AutoTransition().setDuration(180L)
            )
        }
        containerSetupItems.visibility = if (expanded) View.VISIBLE else View.GONE
        rotateChevron(ivSetupChevron, expanded)
    }

    private fun bindPermissionRow(
        granted: Boolean,
        icon: ImageView,
        desc: TextView,
        button: MaterialButton,
        okDesc: String,
        missingDesc: String,
        actionText: String
    ) {
        icon.setImageResource(if (granted) R.drawable.ic_check_circle else R.drawable.ic_alert_circle)
        desc.text = if (granted) okDesc else missingDesc
        button.text = if (granted) "Aktif" else actionText
        val strokeColor = ContextCompat.getColor(
            this,
            if (granted) R.color.border_subtle else R.color.accent_amber
        )
        val textColor = ContextCompat.getColor(
            this,
            if (granted) R.color.status_ok else R.color.accent_amber
        )
        button.strokeColor = ColorStateList.valueOf(strokeColor)
        button.setTextColor(textColor)
    }

    private fun buildStyleOptionCards() {
        containerStyleOptions.removeAllViews()
        styleOptionViews.clear()

        val density = resources.displayMetrics.density
        val cardWidth = (112 * density).toInt()
        val cardGap = (8 * density).toInt()
        val innerPad = (10 * density).toInt()
        val minCardHeight = (78 * density).toInt()
        val labelMarginTop = (6 * density).toInt()
        val cornerRadiusPx = 14f * density

        DirectionArt.Style.entries.forEachIndexed { index, style ->
            val card = MaterialCardView(this).apply {
                layoutParams = LinearLayout.LayoutParams(cardWidth, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                    if (index < DirectionArt.Style.entries.lastIndex) {
                        marginEnd = cardGap
                    }
                }
                radius = cornerRadiusPx
                cardElevation = 0f
                isClickable = true
                isFocusable = true
                contentDescription = "${style.shortTitle}: ${style.caption}"
                setOnClickListener { selectArrowStyle(style) }
            }

            val content = LinearLayout(this).apply {
                layoutParams = FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                )
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                minimumHeight = minCardHeight
                setPadding(innerPad, innerPad, innerPad, innerPad)
            }

            val tvGlyph = TextView(this).apply {
                text = style.badgeGlyph
                textSize = 18f
                setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            }

            val tvLabel = TextView(this).apply {
                layoutParams = LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT
                ).apply {
                    topMargin = labelMarginTop
                }
                text = style.shortTitle
                textSize = 12f
                gravity = Gravity.CENTER
                setTypeface(null, Typeface.BOLD)
            }

            content.addView(tvGlyph)
            content.addView(tvLabel)
            card.addView(content)
            containerStyleOptions.addView(card)
            styleOptionViews[style] = card to tvLabel
        }
    }

    private fun renderStyleSelector() {
        val current = DirectionArt.getSelectedStyle(this)
        tvStyleSelectedName.text = current.shortTitle
        tvStyleSelectedCaption.text = "${current.caption} · Geser untuk 7 gaya"
        for ((style, pair) in styleOptionViews) {
            styleOptionCard(pair.first, pair.second, style == current)
        }
    }

    private fun styleOptionCard(card: MaterialCardView, label: TextView, selected: Boolean) {
        val density = resources.displayMetrics.density
        card.setCardBackgroundColor(
            ContextCompat.getColor(
                this,
                if (selected) R.color.accent_amber_tint else R.color.bg_surface
            )
        )
        card.strokeColor = ContextCompat.getColor(
            this,
            if (selected) R.color.accent_amber else R.color.border_control
        )
        card.strokeWidth = ((if (selected) 2 else 1) * density).toInt()
        label.setTextColor(
            ContextCompat.getColor(
                this,
                if (selected) R.color.accent_amber else R.color.text_primary
            )
        )
    }

    private fun renderCooldownSelector() {
        val current = NavPreferences.getCooldownSeconds(this)
        tvCooldownValue.text = NavPreferences.formatCooldownLabel(current)

        val isCustom = current !in listOf(1, 2, 5)
        btnCooldownCustom.text = if (isCustom) {
            if (current == 0) "Instan · 0 dtk" else "Kustom · $current dtk"
        } else {
            "Atur Angka..."
        }

        stylePresetButton(btnCooldown1, current == 1)
        stylePresetButton(btnCooldown2, current == 2)
        stylePresetButton(btnCooldown5, current == 5)
        stylePresetButton(btnCooldownCustom, isCustom)
    }

    private fun renderAutoDismissSelector() {
        val current = NavPreferences.getAutoDismissSeconds(this)
        tvAutoDismissValue.text = NavPreferences.formatAutoDismissLabel(current)

        val isCustom = current !in listOf(3, 5, 0)
        btnDismissCustom.text = if (isCustom) "Kustom · $current dtk" else "Atur Angka..."

        stylePresetButton(btnDismiss3, current == 3)
        stylePresetButton(btnDismiss5, current == 5)
        stylePresetButton(btnDismissKeep, current == 0)
        stylePresetButton(btnDismissCustom, isCustom)
    }

    private fun stylePresetButton(button: MaterialButton, selected: Boolean) {
        val bgColor = ContextCompat.getColor(
            this,
            if (selected) R.color.accent_amber_tint else R.color.bg_surface_alt
        )
        val strokeColor = ContextCompat.getColor(
            this,
            if (selected) R.color.accent_amber else R.color.border_control
        )
        val textColor = ContextCompat.getColor(
            this,
            if (selected) R.color.accent_amber else R.color.text_primary
        )
        button.backgroundTintList = ColorStateList.valueOf(bgColor)
        button.strokeColor = ColorStateList.valueOf(strokeColor)
        button.setTextColor(textColor)
    }

    private fun handlePostNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(this, "Izin notifikasi sudah aktif otomatis", Toast.LENGTH_SHORT).show()
            refreshAllViews(animateLayout = false)
            return
        }

        if (NavigationNotificationHelper.hasPostNotificationPermission(this)) {
            openAppNotificationSettings()
            return
        }

        requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun openAppNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        }
        if (intent.resolveActivity(packageManager) != null) {
            startActivity(intent)
        } else {
            openAppDetailsSettings()
        }
    }

    private fun openBatteryOptimizationSettings() {
        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        if (intent.resolveActivity(packageManager) != null) {
            startActivity(intent)
        } else {
            openAppDetailsSettings()
        }
    }

    private fun openOemAutostartSettings() {
        val candidates = listOf(
            ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
            ComponentName("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
            ComponentName("com.oplus.safecenter", "com.oplus.safecenter.permission.startup.StartupAppListActivity"),
            ComponentName("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"),
            ComponentName("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
            ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity"),
            ComponentName("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity"),
            ComponentName("com.transsion.phonemaster", "com.cyin.himgr.autostart.AutoStartActivity"),
            ComponentName("com.samsung.android.lool", "com.samsung.android.sm.battery.ui.BatteryActivity")
        )
        for (component in candidates) {
            val intent = Intent().setComponent(component)
            if (intent.resolveActivity(packageManager) != null) {
                try {
                    startActivity(intent)
                    return
                } catch (_: Exception) {
                    // Lanjut ke kandidat berikutnya atau fallback ke Info Aplikasi.
                }
            }
        }
        Toast.makeText(
            this,
            "Aktifkan Izinkan Aktivitas Latar Belakang & Baterai Tanpa Batas untuk RIGTEXNAV",
            Toast.LENGTH_LONG
        ).show()
        openAppDetailsSettings()
    }

    private fun openAppDetailsSettings() {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", packageName, null)
        )
        if (intent.resolveActivity(packageManager) != null) {
            startActivity(intent)
        } else {
            Toast.makeText(
                this,
                "Buka Pengaturan HP > Aplikasi > RIGTEXNAV",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun sendTestBandNotification() {
        if (!NavigationNotificationHelper.hasPostNotificationPermission(this)) {
            Toast.makeText(
                this,
                "Aktifkan Izin Notifikasi terlebih dahulu",
                Toast.LENGTH_SHORT
            ).show()
            setupExpandedByUser = true
            applySetupExpansion(expanded = true, animateLayout = true)
            return
        }

        val snap = liveSnapshot
        val formatted = if (snap.isNavigating) {
            DirectionArt.formatParts(
                context = this,
                distance = snap.distance,
                direction = snap.direction,
                roadOrDetail = snap.road,
                etaSummary = snap.etaSummary
            )
        } else {
            val sample = samples[sampleIndex % samples.size]
            DirectionArt.formatParts(
                context = this,
                distance = sample.distance,
                direction = sample.direction,
                roadOrDetail = sample.road,
                etaSummary = sample.etaSummary
            )
        }

        val sent = NavigationNotificationHelper.showNavigationNotification(
            context = this,
            title = formatted.title,
            body = formatted.body
        )
        val message = if (sent) {
            "Notifikasi tes dikirim ke Huawei Band 11 Pro"
        } else {
            "Gagal mengirim notifikasi tes"
        }
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun handleUpdateButtonClick() {
        if (isUpdateBusy) return

        val readyApk = downloadedApkFile
        if (readyApk != null && readyApk.exists()) {
            promptInstallApk(readyApk)
            return
        }

        val release = pendingRelease
        if (release != null) {
            startUpdateDownload(release)
            return
        }

        startUpdateCheck()
    }

    private fun startUpdateCheck() {
        isUpdateBusy = true
        btnCheckUpdate.isEnabled = false
        btnCheckUpdate.text = "Memeriksa..."
        tvUpdateStatus.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
        tvUpdateStatus.text = "Memeriksa rilis terbaru di GitHub..."
        progressUpdate.visibility = View.VISIBLE
        progressUpdate.isIndeterminate = true

        AppUpdater.checkForUpdate(this) { result ->
            isUpdateBusy = false
            btnCheckUpdate.isEnabled = true
            progressUpdate.visibility = View.GONE

            when (result) {
                is AppUpdater.CheckResult.UpdateAvailable -> {
                    pendingRelease = result.release
                    downloadedApkFile = null
                    val sizeText = formatFileSizeMb(result.release.apkSizeBytes)
                    val notesLine = result.release.notes
                        .lineSequence()
                        .map { it.trim() }
                        .firstOrNull { it.isNotEmpty() }
                        .orEmpty()
                    tvUpdateStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_amber))
                    tvUpdateStatus.text = buildString {
                        append("Tersedia versi ${result.release.tagName}")
                        if (sizeText.isNotEmpty()) append(" ($sizeText)")
                        if (notesLine.isNotEmpty()) {
                            append("\n")
                            append(notesLine)
                        }
                    }
                    styleUpdateButtonPrimary("Unduh & Update ke ${result.release.tagName}")
                }
                is AppUpdater.CheckResult.UpToDate -> {
                    pendingRelease = null
                    tvUpdateStatus.setTextColor(ContextCompat.getColor(this, R.color.status_ok))
                    tvUpdateStatus.text = "Versi terpasang sudah paling baru (v${result.currentVersion})."
                    styleUpdateButtonNeutral("Cek Update Lagi")
                }
                is AppUpdater.CheckResult.Error -> {
                    pendingRelease = null
                    tvUpdateStatus.setTextColor(ContextCompat.getColor(this, R.color.status_warn))
                    tvUpdateStatus.text = result.message
                    styleUpdateButtonNeutral("Coba Cek Lagi")
                }
            }
        }
    }

    private fun startUpdateDownload(release: AppUpdater.ReleaseInfo) {
        isUpdateBusy = true
        btnCheckUpdate.isEnabled = false
        btnCheckUpdate.text = "Mengunduh..."
        tvUpdateStatus.setTextColor(ContextCompat.getColor(this, R.color.text_secondary))
        tvUpdateStatus.text = "Mengunduh ${release.tagName}..."
        progressUpdate.visibility = View.VISIBLE
        progressUpdate.isIndeterminate = true

        AppUpdater.downloadApk(
            context = this,
            release = release,
            onProgress = { percent, downloaded, total ->
                if (percent >= 0) {
                    progressUpdate.isIndeterminate = false
                    progressUpdate.setProgressCompat(percent, areAnimationsEnabled())
                    val dMb = formatFileSizeMb(downloaded)
                    val tMb = formatFileSizeMb(total)
                    tvUpdateStatus.text = "Mengunduh ${release.tagName} ($percent% · $dMb / $tMb)"
                }
            },
            onFinished = { result ->
                isUpdateBusy = false
                btnCheckUpdate.isEnabled = true
                progressUpdate.visibility = View.GONE

                when (result) {
                    is AppUpdater.DownloadResult.Success -> {
                        downloadedApkFile = result.apkFile
                        tvUpdateStatus.setTextColor(ContextCompat.getColor(this, R.color.status_ok))
                        tvUpdateStatus.text = "Unduhan ${release.tagName} selesai. Ketuk untuk memasang update."
                        styleUpdateButtonPrimary("Pasang Update ${release.tagName}")
                        promptInstallApk(result.apkFile)
                    }
                    is AppUpdater.DownloadResult.Error -> {
                        tvUpdateStatus.setTextColor(ContextCompat.getColor(this, R.color.status_warn))
                        tvUpdateStatus.text = result.message
                        styleUpdateButtonPrimary("Coba Unduh Ulang")
                    }
                }
            }
        )
    }

    private fun promptInstallApk(apkFile: File) {
        if (!packageManager.canRequestPackageInstalls()) {
            waitingInstallPermission = true
            Toast.makeText(
                this,
                "Aktifkan izin Pasang Aplikasi untuk RIGTEXNAV, lalu kembali",
                Toast.LENGTH_LONG
            ).show()
            val intent = Intent(
                Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:$packageName")
            )
            if (intent.resolveActivity(packageManager) != null) {
                startActivity(intent)
            } else {
                openAppDetailsSettings()
            }
            return
        }
        launchApkInstaller(apkFile)
    }

    private fun launchApkInstaller(apkFile: File) {
        try {
            startActivity(AppUpdater.createInstallIntent(this, apkFile))
        } catch (_: Exception) {
            Toast.makeText(
                this,
                "Tidak dapat membuka installer APK di perangkat ini",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun styleUpdateButtonPrimary(label: String) {
        btnCheckUpdate.text = label
        btnCheckUpdate.backgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(this, R.color.accent_amber)
        )
        btnCheckUpdate.strokeColor = ColorStateList.valueOf(
            ContextCompat.getColor(this, R.color.accent_amber)
        )
        btnCheckUpdate.setTextColor(ContextCompat.getColor(this, R.color.on_accent_amber))
    }

    private fun styleUpdateButtonNeutral(label: String) {
        btnCheckUpdate.text = label
        btnCheckUpdate.backgroundTintList = ColorStateList.valueOf(
            ContextCompat.getColor(this, R.color.bg_surface_alt)
        )
        btnCheckUpdate.strokeColor = ColorStateList.valueOf(
            ContextCompat.getColor(this, R.color.border_control)
        )
        btnCheckUpdate.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
    }

    private fun formatFileSizeMb(bytes: Long): String {
        if (bytes <= 0L) return ""
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale.US, "%.1f MB", mb)
    }

    private fun showSecondsInputDialog(
        title: String,
        hint: String,
        currentValue: Int,
        onSave: (Int) -> Unit
    ) {
        val density = resources.displayMetrics.density
        val padding = (20 * density).toInt()

        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            this.hint = "0 sampai 300"
            setText(currentValue.toString())
            setSelection(text.length)
            setTextColor(ContextCompat.getColor(context, R.color.text_primary))
            setHintTextColor(ContextCompat.getColor(context, R.color.text_secondary))
        }

        val container = FrameLayout(this).apply {
            setPadding(padding, (8 * density).toInt(), padding, 0)
            addView(input)
        }

        MaterialAlertDialogBuilder(this)
            .setTitle(title)
            .setMessage(hint)
            .setView(container)
            .setPositiveButton("Simpan") { _, _ ->
                val value = input.text?.toString()?.trim()?.toIntOrNull()
                if (value == null) {
                    Toast.makeText(this, "Masukkan angka yang valid", Toast.LENGTH_SHORT).show()
                } else {
                    onSave(value)
                }
            }
            .setNegativeButton("Batal", null)
            .show()
    }

    private fun rotateChevron(chevron: ImageView, expanded: Boolean) {
        val target = if (expanded) 180f else 0f
        if (areAnimationsEnabled()) {
            chevron.animate().rotation(target).setDuration(160L).start()
        } else {
            chevron.rotation = target
        }
    }

    private fun areAnimationsEnabled(): Boolean {
        val scale = try {
            Settings.Global.getFloat(
                contentResolver,
                Settings.Global.ANIMATOR_DURATION_SCALE,
                1f
            )
        } catch (_: Exception) {
            1f
        }
        return scale > 0f
    }

    private fun formatRelativeElapsed(elapsedMs: Long): String {
        val diffSec = ((SystemClock.elapsedRealtime() - elapsedMs) / 1_000L).coerceAtLeast(0L)
        return when {
            diffSec < 2L -> "Baru saja"
            diffSec < 60L -> "$diffSec dtk lalu"
            else -> "${diffSec / 60L} mnt lalu"
        }
    }

    private fun ensureBackgroundEngineState() {
        val enabled = NavPreferences.isForwardingEnabled(this)
        val listenerEnabled = isNotificationListenerEnabled()
        if (enabled && listenerEnabled) {
            MapsNotificationListener.requestRebindIfNeeded(this)
            NavKeepAliveService.start(this)
        } else {
            NavKeepAliveService.stop(this)
        }
    }

    private fun isIgnoringBatteryOptimizations(): Boolean {
        val powerManager = getSystemService(PowerManager::class.java) ?: return false
        return powerManager.isIgnoringBatteryOptimizations(packageName)
    }

    private fun isNotificationListenerEnabled(): Boolean {
        val enabledListeners = Settings.Secure.getString(
            contentResolver,
            "enabled_notification_listeners"
        ) ?: return false

        val expectedComponent = ComponentName(this, MapsNotificationListener::class.java)
            .flattenToString()
        return enabledListeners.split(":").any { it.equals(expectedComponent, ignoreCase = true) }
    }
}
