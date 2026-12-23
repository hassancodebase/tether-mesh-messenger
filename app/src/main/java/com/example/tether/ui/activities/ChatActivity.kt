package com.example.tether.ui.activities

import android.Manifest
import android.annotation.SuppressLint
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.CountDownTimer
import android.view.View
import android.view.inputmethod.EditorInfo
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import com.example.tether.R
import com.example.tether.data.entity.Message
import com.example.tether.databinding.ActivityChatBinding
import com.example.tether.databinding.DialogAudioRecordBinding
import com.example.tether.databinding.DialogPhotoPreviewBinding
import com.example.tether.ui.adapters.ChatAdapter
import com.example.tether.ui.viewmodels.ChatViewModel
import com.example.tether.util.AudioPlayerHelper
import com.example.tether.util.AudioUtil
import com.example.tether.util.ImageUtil
import com.example.tether.util.NotificationHelper
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch
import java.util.Locale

/**
 * Encrypted room chat screen supporting text, photo attachments, voice memos,
 * quoted message replies, and multi-select deletion.
 */
class ChatActivity : AppCompatActivity() {

    private lateinit var binding: ActivityChatBinding
    private lateinit var chatAdapter: ChatAdapter
    private var compressingSnackbar: Snackbar? = null
    private var replyToMessage: Message? = null

    private val roomId: String by lazy {
        intent.getStringExtra(EXTRA_ROOM_ID).orEmpty()
    }

    private val roomName: String by lazy {
        intent.getStringExtra(EXTRA_ROOM_NAME).orEmpty().ifBlank { getString(R.string.app_name) }
    }

    private val viewModel: ChatViewModel by viewModels {
        ChatViewModel.Factory(application, roomId)
    }

    private var lastMessageCount = 0

    private val photoPickerLauncher = registerForActivityResult(
        ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            compressingSnackbar?.dismiss()
            compressingSnackbar = Snackbar.make(binding.chatRoot, "Compressing photo...", Snackbar.LENGTH_INDEFINITE)
            compressingSnackbar?.show()

            viewModel.sendImageMessage(uri, replyToMessage) { success ->
                compressingSnackbar?.dismiss()
                compressingSnackbar = null
                if (success) {
                    clearReplyBar()
                    Snackbar.make(binding.chatRoot, "Photo sent", Snackbar.LENGTH_SHORT).show()
                } else {
                    Snackbar.make(
                        binding.chatRoot,
                        "Could not send photo (exceeds payload size or compression failed).",
                        Snackbar.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private val recordAudioPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            showAudioRecordingDialog()
        } else {
            Snackbar.make(binding.chatRoot, "Microphone permission is required to record voice memos.", Snackbar.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityChatBinding.inflate(layoutInflater)
        setContentView(binding.root)

        if (roomId.isBlank()) {
            finish()
            return
        }

        applyInsets()
        setupToolbar()
        setupRecyclerView()
        setupInput()
        observeViewModel()
    }

    override fun onResume() {
        super.onResume()
        if (roomId.isNotBlank()) {
            NotificationHelper.activeChatRoomId = roomId
            viewModel.markAsRead()
        }
    }

    override fun onPause() {
        if (NotificationHelper.activeChatRoomId == roomId) {
            NotificationHelper.activeChatRoomId = null
        }
        super.onPause()
    }

    override fun onStop() {
        AudioPlayerHelper.stop()
        super.onStop()
    }

    private fun applyInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.chatRoot) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
    }

    private fun setupToolbar() {
        binding.toolbar.title = roomName
        binding.toolbar.setNavigationOnClickListener { finish() }

        binding.selectionToolbar.setNavigationOnClickListener {
            chatAdapter.clearSelection()
        }

        binding.btnCloseReply.setOnClickListener {
            clearReplyBar()
        }
    }

    private fun setupRecyclerView() {
        chatAdapter = ChatAdapter(
            onImageClicked = { mediaPath -> showFullImagePreview(mediaPath) },
            onSelectionChanged = { count -> updateSelectionToolbar(count) },
            onItemLongClicked = { _ -> }
        )
        binding.rvMessages.apply {
            layoutManager = LinearLayoutManager(this@ChatActivity).apply {
                stackFromEnd = true
            }
            adapter = chatAdapter
        }
    }

    private fun updateSelectionToolbar(selectedCount: Int) {
        if (selectedCount > 0) {
            binding.toolbar.visibility = View.GONE
            binding.selectionToolbar.visibility = View.VISIBLE
            binding.selectionToolbar.title = "$selectedCount Selected"

            binding.selectionToolbar.menu.clear()

            if (selectedCount == 1) {
                binding.selectionToolbar.menu.add(0, MENU_REPLY, 0, R.string.reply_title)
                    .setIcon(R.drawable.ic_reply)
                    .setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_ALWAYS)
            }

            binding.selectionToolbar.menu.add(0, MENU_DELETE, 1, R.string.delete_title)
                .setIcon(R.drawable.ic_delete)
                .setShowAsAction(android.view.MenuItem.SHOW_AS_ACTION_ALWAYS)

            binding.selectionToolbar.setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    MENU_REPLY -> {
                        val selected = chatAdapter.getSelectedMessages()
                        if (selected.size == 1) {
                            setReplyToMessage(selected[0])
                        }
                        chatAdapter.clearSelection()
                        true
                    }
                    MENU_DELETE -> {
                        showDeletionOptionsDialog(chatAdapter.getSelectedMessages())
                        true
                    }
                    else -> false
                }
            }
        } else {
            binding.selectionToolbar.visibility = View.GONE
            binding.toolbar.visibility = View.VISIBLE
        }
    }

    private fun setReplyToMessage(message: Message) {
        replyToMessage = message
        binding.layoutReplyBar.visibility = View.VISIBLE
        binding.tvReplySender.text = "Replying to ${message.senderName}"
        binding.tvReplySnippet.text = message.text.takeIf { it.isNotBlank() } ?: "Attachment"
    }

    private fun clearReplyBar() {
        replyToMessage = null
        binding.layoutReplyBar.visibility = View.GONE
    }

    private fun showDeletionOptionsDialog(messages: List<Message>) {
        if (messages.isEmpty()) return

        val allMine = messages.all { it.isMine }
        val builder = MaterialAlertDialogBuilder(this)
            .setTitle(getString(R.string.delete_title))
            .setNeutralButton(R.string.dialog_cancel, null)
            .setNegativeButton(R.string.delete_for_me) { _, _ ->
                viewModel.deleteForMe(messages)
                chatAdapter.clearSelection()
                Snackbar.make(binding.chatRoot, "Deleted for me", Snackbar.LENGTH_SHORT).show()
            }

        if (allMine) {
            builder.setPositiveButton(R.string.delete_for_everyone) { _, _ ->
                viewModel.deleteForEveryone(messages) { success ->
                    chatAdapter.clearSelection()
                    if (success) {
                        Snackbar.make(binding.chatRoot, "Delete request sent over mesh", Snackbar.LENGTH_SHORT).show()
                    }
                }
            }
        }

        builder.show()
    }

    private fun setupInput() {
        binding.btnAttach.setOnClickListener {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        }

        binding.btnRecord.setOnClickListener {
            checkRecordAudioPermissionAndStart()
        }

        binding.btnSend.setOnClickListener { sendCurrentMessage() }
        binding.etMessage.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                sendCurrentMessage()
                true
            } else {
                false
            }
        }
    }

    private fun checkRecordAudioPermissionAndStart() {
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            showAudioRecordingDialog()
        } else {
            recordAudioPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    @SuppressLint("SetTextI18n")
    private fun showAudioRecordingDialog() {
        val audioUtil = AudioUtil(this)
        val recordedFile = audioUtil.startRecording()
        if (recordedFile == null) {
            Snackbar.make(binding.chatRoot, "Could not start audio recorder.", Snackbar.LENGTH_SHORT).show()
            return
        }

        val dialogBinding = DialogAudioRecordBinding.inflate(layoutInflater)
        val dialog = MaterialAlertDialogBuilder(this)
            .setView(dialogBinding.root)
            .setCancelable(false)
            .setNegativeButton(R.string.dialog_cancel) { d, _ ->
                audioUtil.cancelRecording()
                d.dismiss()
            }
            .setPositiveButton("Send") { d, _ ->
                d.dismiss()
                val file = audioUtil.stopRecording()
                if (file != null && file.exists()) {
                    sendAudioFile(file)
                }
            }
            .create()

        val timer = object : CountDownTimer(AudioUtil.MAX_RECORD_DURATION_MS.toLong(), 50) {
            override fun onTick(millisUntilFinished: Long) {
                val elapsedMs = AudioUtil.MAX_RECORD_DURATION_MS - millisUntilFinished
                val remainingSec = (millisUntilFinished / 1000f).coerceAtLeast(0f)
                dialogBinding.tvRecordTimer.text = String.format(Locale.US, "0:%02d", remainingSec.toInt())
                dialogBinding.progressRecord.progress = elapsedMs.toInt()
            }

            override fun onFinish() {
                if (dialog.isShowing) {
                    dialog.dismiss()
                    val file = audioUtil.stopRecording()
                    if (file != null && file.exists()) {
                        sendAudioFile(file)
                    }
                }
            }
        }

        dialog.show()
        timer.start()
    }

    private fun sendAudioFile(audioFile: java.io.File) {
        val progressSnackbar = Snackbar.make(binding.chatRoot, "Sending voice memo...", Snackbar.LENGTH_INDEFINITE)
        progressSnackbar.show()
        viewModel.sendAudioMessage(audioFile, replyToMessage) { success ->
            progressSnackbar.dismiss()
            if (success) {
                clearReplyBar()
                Snackbar.make(binding.chatRoot, "Voice memo sent", Snackbar.LENGTH_SHORT).show()
            } else {
                Snackbar.make(binding.chatRoot, "Could not send voice memo (exceeds payload limit).", Snackbar.LENGTH_LONG).show()
            }
        }
    }

    private fun sendCurrentMessage() {
        val text = binding.etMessage.text?.toString()?.trim().orEmpty()
        if (text.isEmpty()) return

        binding.etMessage.setText("")
        val replyTarget = replyToMessage
        clearReplyBar()

        viewModel.sendMessage(text, replyTarget) { success ->
            if (!success) {
                Snackbar.make(binding.chatRoot, "Could not encrypt message", Snackbar.LENGTH_SHORT).show()
            }
        }
    }

    private fun showFullImagePreview(mediaPath: String) {
        val bitmap = ImageUtil.loadBitmapFromPath(mediaPath) ?: return
        val dialogBinding = DialogPhotoPreviewBinding.inflate(layoutInflater)
        dialogBinding.ivFullPreview.setImageBitmap(bitmap)

        MaterialAlertDialogBuilder(this)
            .setView(dialogBinding.root)
            .setPositiveButton("Close", null)
            .show()
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.messages.collect { list ->
                        if (list.isNotEmpty()) {
                            viewModel.markAsRead()
                        }
                        binding.tvChatEmpty.visibility =
                            if (list.isEmpty()) View.VISIBLE else View.GONE
                        chatAdapter.submitList(list) {
                            if (list.size > lastMessageCount && list.isNotEmpty()) {
                                binding.rvMessages.scrollToPosition(list.size - 1)
                            }
                            lastMessageCount = list.size
                        }
                    }
                }

                launch {
                    viewModel.connectedPeerCount.collect { count ->
                        binding.toolbar.subtitle = when (count) {
                            0 -> getString(R.string.connected_devices_zero)
                            1 -> getString(R.string.connected_devices_one)
                            else -> getString(R.string.connected_devices_many, count)
                        }
                    }
                }
            }
        }
    }

    companion object {
        const val EXTRA_ROOM_ID = "extra_room_id"
        const val EXTRA_ROOM_NAME = "extra_room_name"
        private const val MENU_REPLY = 101
        private const val MENU_DELETE = 102
    }
}
