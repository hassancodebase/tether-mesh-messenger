package com.example.tether.ui.activities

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
import com.example.tether.databinding.ActivityPeersBinding
import com.example.tether.ui.adapters.PeerAdapter
import com.example.tether.ui.viewmodels.PeersViewModel
import kotlinx.coroutines.launch

/**
 * Displays live discovered and connected Nearby Connections devices on the mesh.
 */
class PeersActivity : AppCompatActivity() {

    private lateinit var binding: ActivityPeersBinding
    private val viewModel: PeersViewModel by viewModels()
    private val peerAdapter = PeerAdapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        binding = ActivityPeersBinding.inflate(layoutInflater)
        setContentView(binding.root)

        ViewCompat.setOnApplyWindowInsetsListener(binding.peersRoot) { view, insets ->
            val bars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }

        binding.toolbar.setNavigationOnClickListener { finish() }
        binding.tvSelfInfo.text =
            "Broadcasting as ${viewModel.selfNickname} (ID: ${viewModel.selfShortId})"

        binding.rvPeers.apply {
            layoutManager = LinearLayoutManager(this@PeersActivity)
            adapter = peerAdapter
        }

        observePeers()
    }

    private fun observePeers() {
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                launch {
                    viewModel.discoveredPeers.collect { peers ->
                        peerAdapter.submitList(peers)
                        binding.layoutPeersEmpty.visibility =
                            if (peers.isEmpty()) View.VISIBLE else View.GONE
                        binding.rvPeers.visibility =
                            if (peers.isEmpty()) View.GONE else View.VISIBLE
                    }
                }

                launch {
                    viewModel.meshStatus.collect { status ->
                        val connectedCount = viewModel.connectedPeers.value.size
                        binding.tvMeshSummary.text = "${status.message} • $connectedCount connected"
                    }
                }

                launch {
                    viewModel.connectedPeers.collect { connected ->
                        val statusMsg = viewModel.meshStatus.value.message
                        binding.tvMeshSummary.text = "$statusMsg • ${connected.size} connected"
                    }
                }
            }
        }
    }
}
