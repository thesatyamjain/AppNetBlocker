package com.appnet.blocker

import android.Manifest
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.net.VpnService
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import com.appnet.blocker.databinding.ActivityMainBinding
import com.google.android.material.color.MaterialColors
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.progressindicator.LinearProgressIndicator
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var store: BlockedAppsStore
    private lateinit var adapter: AppListAdapter

    private val executor = Executors.newSingleThreadExecutor()
    private var allApps: List<AppEntry> = emptyList()
    private var pendingBlockedPackage: String? = null

    private val vpnPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        val pending = pendingBlockedPackage
        pendingBlockedPackage = null
        if (result.resultCode == RESULT_OK) {
            reloadVpnService()
        } else {
            if (pending != null) {
                store.setBlocked(pending, false)
            }
            Toast.makeText(this, R.string.vpn_permission_denied, Toast.LENGTH_SHORT).show()
        }
        syncBlockedState()
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.rootLayout) { v, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        store = BlockedAppsStore(this)
        val versionName = packageManager.getPackageInfo(packageName, 0).versionName ?: "0.0.0"
        binding.toolbar.subtitle = getString(R.string.toolbar_subtitle, versionName)

        adapter = AppListAdapter { app, shouldBlock ->
            onAppToggled(app.packageName, shouldBlock)
        }

        binding.appsRecyclerView.layoutManager = LinearLayoutManager(this)
        binding.appsRecyclerView.adapter = adapter

        binding.searchInput.doAfterTextChanged { applyFilter() }
        binding.blockedOnlyChip.setOnCheckedChangeListener { _, _ -> applyFilter() }
        binding.showSystemChip.setOnCheckedChangeListener { _, _ -> applyFilter() }
        binding.pauseResumeButton.setOnClickListener { togglePause() }
        binding.unblockAllButton.setOnClickListener {
            store.clearAll()
            startService(Intent(this, NetBlockerVpnService::class.java).setAction(NetBlockerVpnService.ACTION_STOP))
            syncBlockedState()
        }

        binding.toolbar.setOnMenuItemClickListener { item ->
            if (item.itemId == R.id.action_check_update) {
                checkForUpdates(manual = true)
                true
            } else {
                false
            }
        }

        loadInstalledApps()
        checkForUpdates(manual = false)
    }

    override fun onResume() {
        super.onResume()
        if (allApps.isNotEmpty()) {
            syncBlockedState()
        }
    }

    override fun onDestroy() {
        executor.shutdownNow()
        super.onDestroy()
    }

    private fun loadInstalledApps() {
        binding.loadingIndicator.visibility = View.VISIBLE
        executor.execute {
            val pm = packageManager
            val blocked = store.getBlockedPackages()
            val packages = pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)
            val loaded = packages.mapNotNull { pkgInfo ->
                val appInfo = pkgInfo.applicationInfo ?: return@mapNotNull null
                if (pkgInfo.packageName == packageName) return@mapNotNull null
                val usesInternet = pkgInfo.requestedPermissions?.contains(Manifest.permission.INTERNET) == true
                if (!usesInternet) return@mapNotNull null

                val isSystem = (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
                AppEntry(
                    packageName = pkgInfo.packageName,
                    label = appInfo.loadLabel(pm).toString(),
                    icon = appInfo.loadIcon(pm),
                    isSystemApp = isSystem,
                    isBlocked = pkgInfo.packageName in blocked,
                )
            }.sortedWith(compareByDescending<AppEntry> { it.isBlocked }.thenBy { it.label.lowercase() })

            runOnUiThread {
                allApps = loaded
                binding.loadingIndicator.visibility = View.GONE
                updateStatusHeader(blocked.size)
                applyFilter()
            }
        }
    }

    private fun onAppToggled(targetPackage: String, shouldBlock: Boolean) {
        val updated = store.setBlocked(targetPackage, shouldBlock)
        syncBlockedState()

        if (shouldBlock) {
            store.setPaused(false)
            requestNotificationPermissionIfNeeded()
            val prepareIntent = VpnService.prepare(this)
            if (prepareIntent != null) {
                pendingBlockedPackage = targetPackage
                vpnPermissionLauncher.launch(prepareIntent)
                return
            }
        }

        if (updated.isEmpty() || store.isPaused()) {
            startService(Intent(this, NetBlockerVpnService::class.java).setAction(NetBlockerVpnService.ACTION_STOP))
        } else {
            reloadVpnService()
        }
    }

    private fun togglePause() {
        val nextPaused = !store.isPaused()
        store.setPaused(nextPaused)
        if (!nextPaused) {
            val prepareIntent = VpnService.prepare(this)
            if (prepareIntent != null) {
                vpnPermissionLauncher.launch(prepareIntent)
                syncBlockedState()
                return
            }
            reloadVpnService()
        } else {
            startService(Intent(this, NetBlockerVpnService::class.java).setAction(NetBlockerVpnService.ACTION_PAUSE))
        }
        syncBlockedState()
    }

    private fun reloadVpnService() {
        val intent = Intent(this, NetBlockerVpnService::class.java)
            .setAction(NetBlockerVpnService.ACTION_RELOAD)
        ContextCompat.startForegroundService(this, intent)
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) !=
            PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    private fun syncBlockedState() {
        val blocked = store.getBlockedPackages()
        allApps = allApps.map { it.copy(isBlocked = it.packageName in blocked) }
        updateStatusHeader(blocked.size)
        applyFilter()
    }

    private fun updateStatusHeader(blockedCount: Int) {
        val paused = store.isPaused()
        if (blockedCount == 0) {
            binding.statusText.setText(R.string.status_inactive)
            binding.statusSubtext.setText(R.string.status_inactive_sub)
            binding.statusIcon.setImageResource(R.drawable.ic_shield_ok)
            binding.statusIcon.setColorFilter(
                MaterialColors.getColor(binding.statusIcon, com.google.android.material.R.attr.colorPrimary)
            )
            binding.statusCard.setCardBackgroundColor(
                MaterialColors.getColor(binding.statusCard, com.google.android.material.R.attr.colorSurfaceContainerHigh)
            )
            binding.pauseResumeButton.visibility = View.GONE
            binding.unblockAllButton.visibility = View.GONE
        } else if (paused) {
            binding.statusText.setText(R.string.status_paused)
            binding.statusSubtext.text = resources.getQuantityString(
                R.plurals.paused_apps_sub,
                blockedCount,
                blockedCount
            )
            binding.statusIcon.setImageResource(R.drawable.ic_shield_ok)
            binding.statusIcon.setColorFilter(
                MaterialColors.getColor(binding.statusIcon, com.google.android.material.R.attr.colorPrimary)
            )
            binding.statusCard.setCardBackgroundColor(
                MaterialColors.getColor(binding.statusCard, com.google.android.material.R.attr.colorSurfaceContainerHigh)
            )
            binding.pauseResumeButton.setText(R.string.resume_firewall)
            binding.pauseResumeButton.visibility = View.VISIBLE
            binding.unblockAllButton.visibility = View.VISIBLE
        } else {
            binding.statusText.text = resources.getQuantityString(
                R.plurals.blocking_apps_count,
                blockedCount,
                blockedCount
            )
            binding.statusSubtext.setText(R.string.status_active_sub)
            binding.statusIcon.setImageResource(R.drawable.ic_stat_blocker)
            binding.statusIcon.setColorFilter(
                MaterialColors.getColor(binding.statusIcon, androidx.appcompat.R.attr.colorError)
            )
            binding.statusCard.setCardBackgroundColor(
                MaterialColors.getColor(binding.statusCard, com.google.android.material.R.attr.colorErrorContainer)
            )
            binding.pauseResumeButton.setText(R.string.pause_firewall)
            binding.pauseResumeButton.visibility = View.VISIBLE
            binding.unblockAllButton.visibility = View.VISIBLE
        }
    }

    private fun applyFilter() {
        val query = binding.searchInput.text?.toString()?.trim().orEmpty().lowercase()
        val blockedOnly = binding.blockedOnlyChip.isChecked
        val showSystem = binding.showSystemChip.isChecked
        val filtered = allApps.filter { app ->
            (!blockedOnly || app.isBlocked) &&
                (showSystem || !app.isSystemApp || app.isBlocked) &&
                (query.isEmpty() ||
                    app.label.lowercase().contains(query) ||
                    app.packageName.lowercase().contains(query))
        }
        adapter.submitList(filtered)
        binding.emptyText.visibility =
            if (filtered.isEmpty() && binding.loadingIndicator.visibility != View.VISIBLE) {
                View.VISIBLE
            } else {
                View.GONE
            }
    }

    private fun checkForUpdates(manual: Boolean) {
        val currentVersion = packageManager.getPackageInfo(packageName, 0).versionName ?: "0.0.0"
        executor.execute {
            val update = try {
                OtaUpdater.checkForUpdate(currentVersion)
            } catch (_: Exception) {
                if (manual) {
                    runOnUiThread {
                        Toast.makeText(this, R.string.update_failed, Toast.LENGTH_SHORT).show()
                    }
                }
                return@execute
            }
            runOnUiThread {
                if (update != null) {
                    showUpdateDialog(update)
                } else if (manual) {
                    Toast.makeText(this, R.string.already_latest, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun showUpdateDialog(update: UpdateInfo) {
        MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.update_available_title, update.version))
            .setMessage(update.notes.ifBlank { getString(R.string.app_name) })
            .setPositiveButton(R.string.update_now) { _, _ -> downloadAndInstall(update) }
            .setNegativeButton(R.string.later, null)
            .show()
    }

    private fun downloadAndInstall(update: UpdateInfo) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !packageManager.canRequestPackageInstalls()) {
            Toast.makeText(this, R.string.allow_install_unknown, Toast.LENGTH_LONG).show()
            startActivity(
                Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:$packageName"))
            )
            return
        }
        val progressBar = LinearProgressIndicator(this).apply {
            isIndeterminate = true
            setPadding(48, 32, 48, 16)
        }
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.downloading_update_title, update.version))
            .setView(progressBar)
            .setCancelable(false)
            .show()

        executor.execute {
            try {
                val apkFile = OtaUpdater.downloadApk(this, update.downloadUrl) { percent ->
                    runOnUiThread {
                        if (progressBar.isIndeterminate) {
                            progressBar.isIndeterminate = false
                        }
                        progressBar.setProgressCompat(percent, true)
                    }
                }
                val installIntent = OtaUpdater.buildInstallIntent(this, apkFile)
                runOnUiThread {
                    dialog.dismiss()
                    startActivity(installIntent)
                }
            } catch (_: Exception) {
                runOnUiThread {
                    dialog.dismiss()
                    Toast.makeText(this, R.string.update_failed, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }
}
