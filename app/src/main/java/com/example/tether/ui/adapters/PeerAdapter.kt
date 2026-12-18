package com.example.tether.ui.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.tether.R
import com.example.tether.databinding.ItemPeerBinding
import com.example.tether.mesh.NearbyManager

/**
 * RecyclerView ListAdapter displaying nearby discovered and connected mesh peers.
 */
class PeerAdapter : ListAdapter<NearbyManager.PeerDevice, PeerAdapter.PeerViewHolder>(PeerDiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PeerViewHolder {
        val binding = ItemPeerBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return PeerViewHolder(binding)
    }

    override fun onBindViewHolder(holder: PeerViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class PeerViewHolder(
        private val binding: ItemPeerBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(peer: NearbyManager.PeerDevice) {
            val context = binding.root.context
            binding.tvPeerName.text = peer.nickname
            val shortDevice = if (peer.deviceId.isNotEmpty()) peer.deviceId.take(8) else "unknown"
            binding.tvPeerId.text = "Endpoint: ${peer.endpointId} • ID: $shortDevice"

            when (peer.status) {
                NearbyManager.PeerStatus.CONNECTED -> {
                    binding.tvPeerStatus.setText(R.string.peer_status_connected)
                    binding.tvPeerStatus.setTextColor(
                        ContextCompat.getColor(context, R.color.status_connected)
                    )
                }
                NearbyManager.PeerStatus.CONNECTING -> {
                    binding.tvPeerStatus.setText(R.string.peer_status_connecting)
                    binding.tvPeerStatus.setTextColor(
                        ContextCompat.getColor(context, R.color.status_connecting)
                    )
                }
                NearbyManager.PeerStatus.DISCOVERED -> {
                    binding.tvPeerStatus.setText(R.string.peer_status_discovered)
                    binding.tvPeerStatus.setTextColor(
                        ContextCompat.getColor(context, R.color.status_offline)
                    )
                }
            }
        }
    }

    private object PeerDiffCallback : DiffUtil.ItemCallback<NearbyManager.PeerDevice>() {
        override fun areItemsTheSame(
            oldItem: NearbyManager.PeerDevice,
            newItem: NearbyManager.PeerDevice
        ): Boolean = oldItem.endpointId == newItem.endpointId

        override fun areContentsTheSame(
            oldItem: NearbyManager.PeerDevice,
            newItem: NearbyManager.PeerDevice
        ): Boolean = oldItem == newItem
    }
}
