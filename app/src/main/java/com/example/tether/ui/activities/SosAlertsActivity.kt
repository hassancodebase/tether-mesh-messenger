package com.example.tether.ui.activities

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.tether.R
import com.example.tether.data.entity.Message
import com.example.tether.databinding.ActivitySosAlertsBinding
import com.example.tether.ui.adapters.SosAdapter
import com.example.tether.ui.viewmodels.SosAlertsViewModel
import com.example.tether.util.CompassHelper
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Displays all received and sent public SOS emergency alerts with distance,
 * 100% offline compass bearing pointer, coordinates, "Open in Maps", and "Copy coordinates" actions.
 */
class SosAlertsActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySosAlertsBinding
    private val viewModel: SosAlertsViewModel by viewModels()
    private lateinit var sosAdapter: SosAdapter
    private lateinit var compassHelper: CompassHelper

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivitySosAlertsBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.sosAlertsRoot) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        binding.toolbar.setNavigationOnClickListener { finish() }

        compassHelper = CompassHelper(this) { azimuth ->
            sosAdapter.setDeviceAzimuth(azimuth)
        }

        sosAdapter = SosAdapter(
            onOpenMaps = { alert -> openInMaps(alert) },
            onCopyCoordinates = { alert -> copyCoordinates(alert) }
        )

        binding.rvSosAlerts.apply {
            layoutManager = LinearLayoutManager(this@SosAlertsActivity)
            adapter = sosAdapter
        }

        observeAlerts()
    }

    override fun onResume() {
        super.onResume()
        compassHelper.start()
        viewModel.markAllAlertsSeen()
        viewModel.refreshMyLocation()
    }

    override fun onPause() {
        compassHelper.stop()
        super.onPause()
    }

    private fun observeAlerts() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.sosAlerts.collect { alerts ->
                        sosAdapter.submitList(alerts)
                        binding.layoutSosEmpty.visibility =
                            if (alerts.isEmpty()) View.VISIBLE else View.GONE
                        binding.rvSosAlerts.visibility =
                            if (alerts.isEmpty()) View.GONE else View.VISIBLE
                    }
                }

                launch {
                    viewModel.currentLocation.collect { loc ->
                        sosAdapter.setMyLocation(loc)
                    }
                }
            }
        }
    }

    private fun openInMaps(alert: Message) {
        val lat = alert.lat
        val lng = alert.lng
        if (lat == null || lng == null) {
            Snackbar.make(binding.sosAlertsRoot, R.string.sos_no_coords_message, Snackbar.LENGTH_SHORT)
                .show()
            return
        }

        val label = Uri.encode("SOS: ${alert.senderName}")
        val geoUri = Uri.parse(String.format(Locale.US, "geo:%.6f,%.6f?q=%.6f,%.6f(%s)", lat, lng, lat, lng, label))
        val mapIntent = Intent(Intent.ACTION_VIEW, geoUri)
        try {
            startActivity(mapIntent)
        } catch (_: ActivityNotFoundException) {
            Snackbar.make(binding.sosAlertsRoot, R.string.sos_no_maps_app, Snackbar.LENGTH_LONG).show()
        }
    }

    private fun copyCoordinates(alert: Message) {
        val lat = alert.lat
        val lng = alert.lng
        if (lat == null || lng == null) {
            Snackbar.make(binding.sosAlertsRoot, R.string.sos_no_coords_message, Snackbar.LENGTH_SHORT)
                .show()
            return
        }

        val coords = String.format(Locale.US, "%.6f, %.6f", lat, lng)
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("SOS Coordinates", coords))
        Snackbar.make(binding.sosAlertsRoot, R.string.sos_copied_toast, Snackbar.LENGTH_SHORT).show()
    }
}
