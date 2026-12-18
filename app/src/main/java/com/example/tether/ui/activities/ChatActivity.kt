package com.example.tether.ui.activities

import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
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
import com.example.tether.databinding.ActivityChatBinding
import com.example.tether.ui.adapters.ChatAdapter
import com.example.tether.ui.viewmodels.ChatViewModel
import com.google.android.material.snackbar.Snackbar
import kotlinx.coroutines.launch

/**
 * Encrypted room chat screen using a two-view-type RecyclerView and ViewBinding.
 */
class ChatActivity : AppCompatActivity() {

    private lateinit var binding: ActivityChatBinding
    private lateinit var chatAdapter: ChatAdapter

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
    }

    private fun setupRecyclerView() {
        chatAdapter = ChatAdapter()
        binding.rvMessages.apply {
            layoutManager = LinearLayoutManager(this@ChatActivity).apply {
                stackFromEnd = true
            }
            adapter = chatAdapter
        }
    }

    private fun setupInput() {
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

    private fun sendCurrentMessage() {
        val text = binding.etMessage.text?.toString()?.trim().orEmpty()
        if (text.isEmpty()) return

        binding.etMessage.setText("")
        viewModel.sendMessage(text) { success ->
            if (!success) {
                Snackbar.make(binding.chatRoot, "Could not encrypt message", Snackbar.LENGTH_SHORT).show()
            }
        }
    }

    private fun observeViewModel() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.messages.collect { list ->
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
    }
}
