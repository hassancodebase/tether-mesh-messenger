package com.example.tether.ui.activities

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import com.example.tether.MeshApp
import com.example.tether.R
import com.example.tether.databinding.ActivitySetupBinding
import com.example.tether.util.PermissionHelper

/**
 * First-launch onboarding screen: validates the user's nickname and requests runtime
 * permissions step by step (Nearby Mesh -> GPS Location -> Notifications).
 */
class SetupActivity : AppCompatActivity() {

    private lateinit var binding: ActivitySetupBinding

    private var locationStepHandled = false
    private var notificationStepHandled = false

    private val meshPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        updatePermissionCards()
        val denied = results.filterValues { !it }.keys.toList()
        if (denied.isNotEmpty()) {
            val permanent = PermissionHelper.isAnyPermanentlyDenied(this, denied)
            PermissionHelper.showPermissionDeniedDialog(
                activity = this,
                title = getString(R.string.perm_denied_title),
                message = "Tether needs Bluetooth and Nearby Wi-Fi permissions to discover phones and relay messages without internet.",
                permanentlyDenied = permanent,
                onRetry = { requestNextPermissionStep() }
            )
        } else {
            requestNextPermissionStep()
        }
    }

    private val locationPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        locationStepHandled = true
        updatePermissionCards()
        val denied = results.filterValues { !it }.keys.toList()
        if (denied.isNotEmpty() && !PermissionHelper.hasLocationPermissions(this)) {
            val permanent = PermissionHelper.isAnyPermanentlyDenied(this, denied)
            PermissionHelper.showPermissionDeniedDialog(
                activity = this,
                title = "Location Recommended",
                message = "Location lets Tether attach GPS coordinates to your SOS alerts. You can still use chat without it or enable it in Settings.",
                permanentlyDenied = permanent,
                onRetry = { requestLocationStep() }
            )
        } else {
            requestNextPermissionStep()
        }
    }

    private val notifyPermLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        notificationStepHandled = true
        updatePermissionCards()
        val denied = results.filterValues { !it }.keys.toList()
        if (denied.isNotEmpty()) {
            val permanent = PermissionHelper.isAnyPermanentlyDenied(this, denied)
            PermissionHelper.showPermissionDeniedDialog(
                activity = this,
                title = "Notifications Recommended",
                message = "Notifications alert you immediately if a nearby hiker sends an SOS.",
                permanentlyDenied = permanent,
                onRetry = { requestNotificationStep() }
            )
        } else {
            proceedToMainIfReady()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivitySetupBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.setupRoot) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            binding.cardNotifyPerm.visibility = View.GONE
            notificationStepHandled = true
        }

        binding.etNickname.doAfterTextChanged {
            binding.tilNickname.error = null
        }

        binding.btnAction.setOnClickListener {
            if (!validateNickname()) return@setOnClickListener
            if (allRequiredStepsComplete()) {
                completeSetup()
            } else {
                requestNextPermissionStep()
            }
        }

        updatePermissionCards()
    }

    override fun onResume() {
        super.onResume()
        updatePermissionCards()
    }

    private fun validateNickname(): Boolean {
        val nick = binding.etNickname.text?.toString()?.trim().orEmpty()
        return if (nick.isEmpty()) {
            binding.tilNickname.error = getString(R.string.setup_nickname_error)
            false
        } else {
            binding.tilNickname.error = null
            true
        }
    }

    private fun allRequiredStepsComplete(): Boolean {
        val meshOk = PermissionHelper.hasMeshPermissions(this)
        val locationOk = PermissionHelper.hasLocationPermissions(this) || locationStepHandled
        val notifyOk = PermissionHelper.hasNotificationPermission(this) || notificationStepHandled
        return meshOk && locationOk && notifyOk
    }

    private fun requestNextPermissionStep() {
        when {
            !PermissionHelper.hasMeshPermissions(this) -> {
                meshPermLauncher.launch(PermissionHelper.getMeshPermissions())
            }
            !PermissionHelper.hasLocationPermissions(this) && !locationStepHandled -> {
                requestLocationStep()
            }
            !PermissionHelper.hasNotificationPermission(this) && !notificationStepHandled -> {
                requestNotificationStep()
            }
            else -> proceedToMainIfReady()
        }
    }

    private fun requestLocationStep() {
        locationPermLauncher.launch(PermissionHelper.getLocationPermissions())
    }

    private fun requestNotificationStep() {
        val perms = PermissionHelper.getNotificationPermissions()
        if (perms.isEmpty()) {
            notificationStepHandled = true
            proceedToMainIfReady()
        } else {
            notifyPermLauncher.launch(perms)
        }
    }

    private fun proceedToMainIfReady() {
        if (allRequiredStepsComplete() && validateNickname()) {
            completeSetup()
        }
    }

    private fun completeSetup() {
        val nick = binding.etNickname.text?.toString()?.trim().orEmpty()
        (application as MeshApp).preferences.nickname = nick
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    private fun updatePermissionCards() {
        val grantedColor = ContextCompat.getColor(this, R.color.status_connected)

        if (PermissionHelper.hasMeshPermissions(this)) {
            binding.tvMeshPermStatus.text = "Granted"
            binding.tvMeshPermStatus.setTextColor(grantedColor)
        }
        if (PermissionHelper.hasLocationPermissions(this)) {
            binding.tvLocationPermStatus.text = "Granted"
            binding.tvLocationPermStatus.setTextColor(grantedColor)
        }
        if (PermissionHelper.hasNotificationPermission(this)) {
            binding.tvNotifyPermStatus.text = "Granted"
            binding.tvNotifyPermStatus.setTextColor(grantedColor)
        }

        binding.btnAction.setText(
            if (allRequiredStepsComplete()) {
                R.string.setup_continue_button
            } else {
                R.string.setup_grant_button
            }
        )
    }
}
