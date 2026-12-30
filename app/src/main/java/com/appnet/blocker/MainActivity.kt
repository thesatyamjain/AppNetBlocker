package com.appnet.blocker

import android.Manifest
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.net.VpnService
import android.os.Build
import android.os.Bundle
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
        adapter = AppListAdapter { app, shouldBlock ->
            onAppToggled(app.packageName, shouldBlock)
        }

        binding.appsRecyclerView.layoutManager = LinearLayoutManager(this)
        binding.appsRecyclerView.adapter = adapter

        binding.searchInput.doAfterTextChanged { applyFilter() }
        binding.showSystemCheckbox.setOnCheckedChangeListener { _, _ -> applyFilter() }
        binding.unblockAllButton.setOnClickListener {
            store.clearAll()
            startService(Intent(this, NetBlockerVpnService::class.java).setAction(NetBlockerVpnService.ACTION_STOP))
            syncBlockedState()
        }

        loadInstalledApps()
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
            requestNotificationPermissionIfNeeded()
            val prepareIntent = VpnService.prepare(this)
            if (prepareIntent != null) {
                pendingBlockedPackage = targetPackage
                vpnPermissionLauncher.launch(prepareIntent)
                return
            }
        }

        if (updated.isEmpty()) {
            startService(Intent(this, NetBlockerVpnService::class.java).setAction(NetBlockerVpnService.ACTION_STOP))
        } else {
            reloadVpnService()
        }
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
        if (blockedCount == 0) {
            binding.statusText.setText(R.string.status_inactive)
            binding.unblockAllButton.visibility = View.GONE
        } else {
            binding.statusText.text = resources.getQuantityString(
                R.plurals.blocking_apps_count,
                blockedCount,
                blockedCount
            )
            binding.unblockAllButton.visibility = View.VISIBLE
        }
    }

    private fun applyFilter() {
        val query = binding.searchInput.text?.toString()?.trim().orEmpty().lowercase()
        val showSystem = binding.showSystemCheckbox.isChecked
        val filtered = allApps.filter { app ->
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
}
