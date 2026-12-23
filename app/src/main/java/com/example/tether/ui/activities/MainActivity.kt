package com.example.tether.ui.activities

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.HapticFeedbackConstants
import android.view.MotionEvent
import android.view.View
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.tether.MeshApp
import com.example.tether.R
import com.example.tether.data.entity.Room
import com.example.tether.databinding.ActivityMainBinding
import com.example.tether.databinding.DialogEditNicknameBinding
import com.example.tether.databinding.DialogJoinRoomBinding
import com.example.tether.mesh.NearbyManager
import com.example.tether.ui.adapters.RoomAdapter
import com.example.tether.ui.viewmodels.MainViewModel
import com.example.tether.util.PermissionHelper
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Home dashboard for Tether:
 * - Controls the offline mesh radio switch and displays connected peer counts.
 * - Lists encrypted rooms and lets the user create/join rooms with a shared passcode.
 * - Navigates to Nearby Devices and SOS Alerts (with unread badge).
 * - Provides the 3-second press-and-hold emergency SOS trigger.
 */
class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private val viewModel: MainViewModel by viewModels()
    private lateinit var roomAdapter: RoomAdapter

    private var updatingSwitchProgrammatically = false
    private var sosHoldJob: Job? = null

    private val meshPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val denied = results.filterValues { !it }.keys.toList()
        if (denied.isEmpty()) {
            viewModel.setMeshEnabled(true)
        } else {
            updatingSwitchProgrammatically = true
            binding.switchMesh.isChecked = false
            updatingSwitchProgrammatically = false

            val permanent = PermissionHelper.isAnyPermanentlyDenied(this, denied)
            PermissionHelper.showPermissionDeniedDialog(
                activity = this,
                title = getString(R.string.perm_denied_title),
                message = "Bluetooth and Nearby Wi-Fi permissions are required to start the offline mesh.",
                permanentlyDenied = permanent,
                onRetry = { requestMeshPermissionsAndStart() }
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        applyInsets()
        setupRecyclerView()
        setupListeners()
        observeViewModel()
    }

    private fun applyInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.mainRoot) { _, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            binding.appBarLayout.setPadding(bars.left, bars.top, bars.right, 0)
            binding.sosFooter.setPadding(
                16.dp(),
                12.dp(),
                16.dp(),
                12.dp() + bars.bottom
            )
            insets
        }
    }

    private fun setupRecyclerView() {
        roomAdapter = RoomAdapter(
            onRoomClicked = { room -> openRoomChat(room) },
            onRoomLongClicked = { room -> confirmDeleteRoom(room) }
        )
        binding.rvRooms.apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            adapter = roomAdapter
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun setupListeners() {
        binding.switchMesh.setOnCheckedChangeListener { _, isChecked ->
            if (updatingSwitchProgrammatically) return@setOnCheckedChangeListener
            if (isChecked) {
                if (!PermissionHelper.hasMeshPermissions(this)) {
                    resetMeshSwitchOff()
                    requestMeshPermissionsAndStart()
                } else if (!PermissionHelper.isBluetoothEnabled(this)) {
                    resetMeshSwitchOff()
                    Snackbar.make(
                        binding.mainRoot,
                        "Bluetooth is turned off. Enable Bluetooth to start the mesh.",
                        Snackbar.LENGTH_LONG
                    ).setAction("Settings") {
                        PermissionHelper.openBluetoothSettings(this)
                    }.show()
                } else if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU &&
                    !(application as MeshApp).locationHelper.isLocationEnabled()
                ) {
                    resetMeshSwitchOff()
                    Snackbar.make(
                        binding.mainRoot,
                        "Location Services must be ON for Nearby discovery on Android 12 and below.",
                        Snackbar.LENGTH_LONG
                    ).setAction("Settings") {
                        PermissionHelper.openLocationSettings(this)
                    }.show()
                } else {
                    viewModel.setMeshEnabled(true)
                }
            } else {
                viewModel.setMeshEnabled(false)
            }
        }

        binding.toolbar.setOnMenuItemClickListener { item ->
            when (item.itemId) {
                R.id.action_edit_nickname -> {
                    showEditNicknameDialog()
                    true
                }
                R.id.action_clear_media -> {
                    val deletedCount = com.example.tether.util.ImageUtil.cleanupOldMedia(this, maxAgeDays = 0)
                    Snackbar.make(
                        binding.mainRoot,
                        "Cleared $deletedCount cached media files",
                        Snackbar.LENGTH_SHORT
                    ).show()
                    true
                }
                else -> false
            }
        }

        binding.btnNearbyDevices.setOnClickListener {
            startActivity(Intent(this, PeersActivity::class.java))
        }

        binding.btnSosAlerts.setOnClickListener {
            viewModel.dismissIncomingSosBanner()
            startActivity(Intent(this, SosAlertsActivity::class.java))
        }

        binding.btnViewIncomingSos.setOnClickListener {
            viewModel.dismissIncomingSosBanner()
            startActivity(Intent(this, SosAlertsActivity::class.java))
        }

        binding.btnCancelSos.setOnClickListener {
            viewModel.cancelSos()
        }

        binding.btnCreateJoinRoom.setOnClickListener {
            showJoinRoomDialog()
        }

        // 3-second press-and-hold SOS trigger to prevent accidental alerts
        binding.btnSosHold.setOnTouchListener { view, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    startSosHoldCountdown()
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    cancelSosHoldCountdown()
                    if (event.actionMasked == MotionEvent.ACTION_UP) {
                        view.performClick()
                    }
                    true
                }
                else -> false
            }
        }
    }

    private fun startSosHoldCountdown() {
        sosHoldJob?.cancel()
        sosHoldJob = lifecycleScope.launch {
            val totalMs = SOS_HOLD_DURATION_MS
            val stepMs = 50L
            var elapsedMs = 0L

            while (elapsedMs < totalMs) {
                val progress = ((elapsedMs.toFloat() / totalMs) * 100).toInt().coerceIn(0, 100)
                val remainingSec = (totalMs - elapsedMs) / 1000f
                binding.sosProgress.progress = progress
                binding.tvSosHoldLabel.text = String.format(
                    Locale.getDefault(),
                    getString(R.string.sos_hold_countdown),
                    remainingSec
                )
                delay(stepMs)
                elapsedMs += stepMs
            }

            binding.sosProgress.progress = 100
            binding.btnSosHold.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
            viewModel.triggerSos()
            showSosReasonSelectionDialog()
            if (!PermissionHelper.isBluetoothEnabled(this@MainActivity)) {
                Snackbar.make(
                    binding.mainRoot,
                    "SOS saved locally, but Bluetooth is OFF so nearby phones cannot receive it.",
                    Snackbar.LENGTH_LONG
                ).setAction("Enable") {
                    PermissionHelper.openBluetoothSettings(this@MainActivity)
                }.show()
            }
            resetSosButtonUi()
        }
    }

    private fun showSosReasonSelectionDialog() {
        val dialogBinding = com.example.tether.databinding.DialogSosReasonBinding.inflate(layoutInflater)
        val dialog = com.google.android.material.bottomsheet.BottomSheetDialog(this)
        dialog.setContentView(dialogBinding.root)

        dialogBinding.chipGroupReasons.setOnCheckedStateChangeListener { _, checkedIds ->
            if (checkedIds.isNotEmpty()) {
                val selectedChip = dialogBinding.root.findViewById<com.google.android.material.chip.Chip>(checkedIds[0])
                val reasonTag = selectedChip?.text?.toString() ?: getString(R.string.sos_reason_general)
                viewModel.updateSosReason(reasonTag)
                dialog.dismiss()
            }
        }

        dialog.show()
    }

    private fun resetMeshSwitchOff() {
        updatingSwitchProgrammatically = true
        binding.switchMesh.isChecked = false
        updatingSwitchProgrammatically = false
    }

    private fun cancelSosHoldCountdown() {
        sosHoldJob?.cancel()
        sosHoldJob = null
        resetSosButtonUi()
    }

    private fun resetSosButtonUi() {
        binding.sosProgress.progress = 0
        binding.tvSosHoldLabel.setText(R.string.sos_hold_default)
    }

    private fun requestMeshPermissionsAndStart() {
        meshPermissionLauncher.launch(PermissionHelper.getMeshPermissions())
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.roomsWithUnread.collect { roomList ->
                        roomAdapter.submitList(roomList)
                        binding.layoutRoomsEmpty.visibility =
                            if (roomList.isEmpty()) View.VISIBLE else View.GONE
                        binding.rvRooms.visibility =
                            if (roomList.isEmpty()) View.GONE else View.VISIBLE
                    }
                }

                launch {
                    viewModel.isMeshRunning.collect { running ->
                        if (binding.switchMesh.isChecked != running) {
                            updatingSwitchProgrammatically = true
                            binding.switchMesh.isChecked = running
                            updatingSwitchProgrammatically = false
                        }
                    }
                }

                launch {
                    viewModel.meshStatus.collect { status ->
                        when (status.state) {
                            NearbyManager.MeshState.STOPPED -> {
                                binding.tvMeshStatusTitle.setText(R.string.mesh_status_off)
                                binding.tvToolbarBadge.text = "OFF"
                                binding.tvMeshErrorHint.visibility = View.GONE
                            }
                            NearbyManager.MeshState.STARTING -> {
                                binding.tvMeshStatusTitle.setText(R.string.mesh_status_starting)
                                binding.tvToolbarBadge.text = "STARTING"
                                binding.tvMeshErrorHint.visibility = View.GONE
                            }
                            NearbyManager.MeshState.RUNNING -> {
                                binding.tvMeshStatusTitle.setText(R.string.mesh_status_on)
                                binding.tvToolbarBadge.text = "MESH ON"
                                binding.tvMeshErrorHint.visibility = View.GONE
                            }
                            NearbyManager.MeshState.ERROR -> {
                                binding.tvMeshStatusTitle.setText(R.string.mesh_status_error)
                                binding.tvToolbarBadge.text = "ERROR"
                                binding.tvMeshErrorHint.visibility = View.VISIBLE
                                binding.tvMeshErrorHint.text = status.message
                            }
                        }
                    }
                }

                launch {
                    viewModel.connectedPeers.collect { peers ->
                        val count = peers.size
                        binding.tvConnectedCount.text = when (count) {
                            0 -> getString(R.string.connected_devices_zero)
                            1 -> getString(R.string.connected_devices_one)
                            else -> getString(R.string.connected_devices_many, count)
                        }
                    }
                }

                launch {
                    viewModel.unreadSosCount.collect { unread ->
                        if (unread > 0) {
                            binding.tvSosBadge.visibility = View.VISIBLE
                            binding.tvSosBadge.text = if (unread > 99) "99+" else unread.toString()
                        } else {
                            binding.tvSosBadge.visibility = View.GONE
                        }
                    }
                }

                launch {
                    viewModel.activeSos.collect { sosState ->
                        if (sosState != null) {
                            binding.cardActiveSos.visibility = View.VISIBLE
                            binding.tvActiveSosTitle.text =
                                getString(R.string.sos_active_sent, sosState.sentPeerCount)
                            binding.tvActiveSosSubtitle.text = if (sosState.hasLocation) {
                                getString(R.string.sos_active_sub)
                            } else {
                                "GPS unavailable • Re-broadcasting every 30s over mesh"
                            }
                        } else {
                            binding.cardActiveSos.visibility = View.GONE
                        }
                    }
                }

                launch {
                    viewModel.incomingSosBanner.collect { sos ->
                        if (sos != null) {
                            binding.cardIncomingSosBanner.visibility = View.VISIBLE
                            binding.tvIncomingSosSubtitle.text =
                                "${sos.senderName}: ${sos.text}"
                        } else {
                            binding.cardIncomingSosBanner.visibility = View.GONE
                        }
                    }
                }
            }
        }
    }

    private fun showJoinRoomDialog() {
        val dialogBinding = DialogJoinRoomBinding.inflate(layoutInflater)
        dialogBinding.etRoomName.doAfterTextChanged { dialogBinding.tilRoomName.error = null }
        dialogBinding.etPasscode.doAfterTextChanged { dialogBinding.tilPasscode.error = null }

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.dialog_join_room_title)
            .setView(dialogBinding.root)
            .setNegativeButton(R.string.dialog_cancel, null)
            .setPositiveButton(R.string.dialog_join_positive, null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val roomName = dialogBinding.etRoomName.text?.toString()?.trim().orEmpty()
                val passcode = dialogBinding.etPasscode.text?.toString().orEmpty()

                var valid = true
                if (roomName.isEmpty()) {
                    dialogBinding.tilRoomName.error = getString(R.string.dialog_room_name_error)
                    valid = false
                }
                if (passcode.length < 4) {
                    dialogBinding.tilPasscode.error = getString(R.string.dialog_passcode_error)
                    valid = false
                }
                if (!valid) return@setOnClickListener

                dialog.dismiss()
                viewModel.createOrJoinRoom(roomName, passcode) { room ->
                    openRoomChat(room)
                }
            }
        }

        dialog.show()
    }

    private fun confirmDeleteRoom(room: Room) {
        MaterialAlertDialogBuilder(this)
            .setTitle("Leave \"${room.name}\"?")
            .setMessage("This removes the room and its local chat history from this device.")
            .setNegativeButton(R.string.dialog_cancel, null)
            .setPositiveButton("Leave Room") { _, _ ->
                viewModel.deleteRoom(room.roomId)
                Snackbar.make(binding.mainRoot, "Removed ${room.name}", Snackbar.LENGTH_SHORT).show()
            }
            .show()
    }

    private fun showEditNicknameDialog() {
        val dialogBinding = DialogEditNicknameBinding.inflate(layoutInflater)
        dialogBinding.etEditNickname.setText(viewModel.getNickname())
        dialogBinding.etEditNickname.doAfterTextChanged {
            dialogBinding.tilEditNickname.error = null
        }

        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle("Edit Nickname")
            .setView(dialogBinding.root)
            .setNegativeButton(R.string.dialog_cancel, null)
            .setPositiveButton("Save", null)
            .create()

        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val updated = dialogBinding.etEditNickname.text?.toString()?.trim().orEmpty()
                if (updated.isEmpty()) {
                    dialogBinding.tilEditNickname.error = getString(R.string.setup_nickname_error)
                    return@setOnClickListener
                }
                dialog.dismiss()
                viewModel.updateNickname(updated)
                Snackbar.make(binding.mainRoot, "Nickname updated to $updated", Snackbar.LENGTH_SHORT)
                    .show()
            }
        }

        dialog.show()
    }

    private fun openRoomChat(room: Room) {
        val intent = Intent(this, ChatActivity::class.java).apply {
            putExtra(ChatActivity.EXTRA_ROOM_ID, room.roomId)
            putExtra(ChatActivity.EXTRA_ROOM_NAME, room.name)
        }
        startActivity(intent)
    }

    private fun Int.dp(): Int = (this * resources.displayMetrics.density).toInt()

    override fun onDestroy() {
        sosHoldJob?.cancel()
        super.onDestroy()
    }

    companion object {
        private const val SOS_HOLD_DURATION_MS = 3000L
    }
}
