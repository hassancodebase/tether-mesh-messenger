package com.example.tether.ui.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.tether.data.entity.Room
import com.example.tether.databinding.ItemRoomBinding

/**
 * RecyclerView ListAdapter for encrypted rooms on the home screen.
 * Supports tap to open chat and long-press to leave/delete a room.
 */
class RoomAdapter(
    private val onRoomClicked: (Room) -> Unit,
    private val onRoomLongClicked: (Room) -> Unit
) : ListAdapter<Room, RoomAdapter.RoomViewHolder>(RoomDiffCallback) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RoomViewHolder {
        val binding = ItemRoomBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return RoomViewHolder(binding, onRoomClicked, onRoomLongClicked)
    }

    override fun onBindViewHolder(holder: RoomViewHolder, position: Int) {
        holder.bind(getItem(position))
    }

    class RoomViewHolder(
        private val binding: ItemRoomBinding,
        private val onRoomClicked: (Room) -> Unit,
        private val onRoomLongClicked: (Room) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(room: Room) {
            binding.tvRoomName.text = room.name
            binding.root.setOnClickListener { onRoomClicked(room) }
            binding.root.setOnLongClickListener {
                onRoomLongClicked(room)
                true
            }
        }
    }

    private object RoomDiffCallback : DiffUtil.ItemCallback<Room>() {
        override fun areItemsTheSame(oldItem: Room, newItem: Room): Boolean =
            oldItem.roomId == newItem.roomId

        override fun areContentsTheSame(oldItem: Room, newItem: Room): Boolean =
            oldItem == newItem
    }
}
