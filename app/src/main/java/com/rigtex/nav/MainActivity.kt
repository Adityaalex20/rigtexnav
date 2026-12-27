package com.rigtex.nav

import android.Manifest
import android.content.ComponentName
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.text.InputType
import android.view.View
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.materialswitch.MaterialSwitch

class MainActivity : AppCompatActivity() {

    private lateinit var switchForwarding: MaterialSwitch
    private lateinit var tvPostNotifStatus: TextView
    private lateinit var tvListenerStatus: TextView
    private lateinit var tvBatteryStatus: TextView
    private lateinit var tvStyleValue: TextView
    private lateinit var tvAutoDismissValue: TextView
    private lateinit var tvCooldownValue: TextView
    private var testSampleIndex = 0

    private val requestNotificationPermission =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            updateStatusViews()
            val message = if (granted) {
                "Izin notifikasi diaktifkan"
            } else {
                "Izin notifikasi ditolak"
            }
            Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        NavigationNotificationHelper.ensureChannel(this)

        switchForwarding = findViewById(R.id.switchForwarding)
        tvPostNotifStatus = findViewById(R.id.tvPostNotifStatus)
        tvListenerStatus = findViewById(R.id.tvListenerStatus)
        tvBatteryStatus = findViewById(R.id.tvBatteryStatus)
        tvStyleValue = findViewById(R.id.tvStyleValue)
        tvAutoDismissValue = findViewById(R.id.tvAutoDismissValue)
        tvCooldownValue = findViewById(R.id.tvCooldownValue)

        switchForwarding.isChecked = NavPreferences.isForwardingEnabled(this)
        switchForwarding.setOnCheckedChangeListener { _, isChecked ->
            NavPreferences.setForwardingEnabled(this, isChecked)
            if (!isChecked) {
                NavigationNotificationHelper.cancelNavigationNotification(this)
            }
        }

        findViewById<MaterialButton>(R.id.btnRequestPostNotif).setOnClickListener {
            handlePostNotificationPermission()
        }

        findViewById<MaterialButton>(R.id.btnOpenListenerSettings).setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }

        findViewById<MaterialButton>(R.id.btnBatterySettings).setOnClickListener {
            openBatteryOptimizationSettings()
        }

        findViewById<View>(R.id.rowStyle).setOnClickListener {
            cycleArrowStyle()
        }

        val rowAutoDismiss = findViewById<View>(R.id.rowAutoDismiss)
        rowAutoDismiss.setOnClickListener {
            NavPreferences.cycleAutoDismissSeconds(this)
            updateStatusViews()
        }
        rowAutoDismiss.setOnLongClickListener {
            showSecondsInputDialog(
                title = "Durasi Auto-Hapus (detik)",
                hint = "Masukkan angka detik (0 = Tetap Tampil)",
                currentValue = NavPreferences.getAutoDismissSeconds(this)
            ) { seconds ->
                NavPreferences.setAutoDismissSeconds(this, seconds)
                updateStatusViews()
            }
            true
        }

        val rowCooldown = findViewById<View>(R.id.rowCooldown)
        rowCooldown.setOnClickListener {
            NavPreferences.cycleCooldownSeconds(this)
            updateStatusViews()
        }
        rowCooldown.setOnLongClickListener {
            showSecondsInputDialog(
                title = "Anti-Spam Jarak (detik)",
                hint = "Masukkan jeda detik (0 = Tanpa Jeda)",
                currentValue = NavPreferences.getCooldownSeconds(this)
            ) { seconds ->
                NavPreferences.setCooldownSeconds(this, seconds)
                updateStatusViews()
            }
            true
        }

        findViewById<MaterialButton>(R.id.btnTestBand).setOnClickListener {
            sendTestBandNotification()
        }

        updateStatusViews()
    }

    override fun onResume() {
        super.onResume()
        updateStatusViews()
    }

    private fun handlePostNotificationPermission() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(this, "Izin notifikasi sudah aktif otomatis", Toast.LENGTH_SHORT).show()
            updateStatusViews()
            return
        }

        if (NavigationNotificationHelper.hasPostNotificationPermission(this)) {
            Toast.makeText(this, "Izin notifikasi sudah diberikan", Toast.LENGTH_SHORT).show()
            updateStatusViews()
            return
        }

        requestNotificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    private fun openBatteryOptimizationSettings() {
        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
        if (intent.resolveActivity(packageManager) != null) {
            startActivity(intent)
        } else {
            Toast.makeText(
                this,
                "Buka Pengaturan Baterai HP dan pilih Tanpa Pembatasan untuk RIGTEXNAV",
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun sendTestBandNotification() {
        if (!NavigationNotificationHelper.hasPostNotificationPermission(this)) {
            Toast.makeText(
                this,
                "Aktifkan izin notifikasi terlebih dahulu",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        val samples = listOf(
            Triple("200 m", DirectionArt.Type.LEFT, "Jl. Jend. Sudirman"),
            Triple("50 m", DirectionArt.Type.U_TURN, "Jl. Sudirman"),
            Triple("300 m", DirectionArt.Type.ROUNDABOUT, "Jl. Merdeka"),
            Triple("150 m", DirectionArt.Type.RIGHT, "Jl. Gatot Subroto"),
            Triple("500 m", DirectionArt.Type.STRAIGHT, "Jl. Thamrin")
        )
        val (distance, direction, road) = samples[testSampleIndex % samples.size]
        testSampleIndex++

        val (title, body) = DirectionArt.formatNotification(
            context = this,
            distance = distance,
            direction = direction,
            roadOrDetail = road
        )
        val sent = NavigationNotificationHelper.showNavigationNotification(
            context = this,
            title = title,
            body = body
        )

        val message = if (sent) {
            "Notifikasi tes dikirim ke Huawei Band 11 Pro"
        } else {
            "Gagal mengirim notifikasi tes"
        }
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show()
    }

    private fun updateStatusViews() {
        val postGranted = NavigationNotificationHelper.hasPostNotificationPermission(this)
        val listenerEnabled = isNotificationListenerEnabled()
        val batteryUnrestricted = isIgnoringBatteryOptimizations()

        tvPostNotifStatus.text = if (postGranted) "Aktif ✓" else "Belum Aktif ✕"
        tvListenerStatus.text = if (listenerEnabled) "Aktif ✓" else "Belum Aktif ✕"
        tvBatteryStatus.text = if (batteryUnrestricted) "Tanpa Batas ✓" else "Dibatasi ✕"

        tvStyleValue.text = DirectionArt.getSelectedStyle(this).label
        tvAutoDismissValue.text = NavPreferences.formatAutoDismissLabel(
            NavPreferences.getAutoDismissSeconds(this)
        )
        tvCooldownValue.text = NavPreferences.formatCooldownLabel(
            NavPreferences.getCooldownSeconds(this)
        )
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
            this.hint = hint
            setText(currentValue.toString())
            setSelection(text.length)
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

    private fun cycleArrowStyle() {
        val styles = DirectionArt.Style.entries
        val current = DirectionArt.getSelectedStyle(this)
        val next = styles[(styles.indexOf(current) + 1) % styles.size]
        DirectionArt.setSelectedStyle(this, next)
        updateStatusViews()
        sendTestBandNotification()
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
