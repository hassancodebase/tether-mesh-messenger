package com.example.tether.ui.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.tether.data.entity.Room
import com.example.tether.data.entity.RoomWithUnread
import com.example.tether.databinding.ItemRoomBinding

/**
 * RecyclerView ListAdapter for encrypted rooms on the home screen.
 * Supports tap to open chat and long-press to leave/delete a room.
 */
class RoomAdapter(
    private val onRoomClicked: (Room) -> Unit,
    private val onRoomLongClicked: (Room) -> Unit
) : ListAdapter<RoomWithUnread, RoomAdapter.RoomViewHolder>(RoomDiffCallback) {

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

        fun bind(item: RoomWithUnread) {
            val room = item.room
            binding.tvRoomName.text = room.name
            if (item.unreadCount > 0) {
                binding.tvUnreadBadge.visibility = View.VISIBLE
                binding.tvUnreadBadge.text = if (item.unreadCount > 99) "99+" else item.unreadCount.toString()
            } else {
                binding.tvUnreadBadge.visibility = View.GONE
            }
            binding.root.setOnClickListener { onRoomClicked(room) }
            binding.root.setOnLongClickListener {
                onRoomLongClicked(room)
                true
            }
        }
    }

    private object RoomDiffCallback : DiffUtil.ItemCallback<RoomWithUnread>() {
        override fun areItemsTheSame(oldItem: RoomWithUnread, newItem: RoomWithUnread): Boolean =
            oldItem.room.roomId == newItem.room.roomId

        override fun areContentsTheSame(oldItem: RoomWithUnread, newItem: RoomWithUnread): Boolean =
            oldItem == newItem
    }
}
