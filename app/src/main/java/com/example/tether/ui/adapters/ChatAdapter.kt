package com.example.tether.ui.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.tether.R
import com.example.tether.data.entity.Message
import com.example.tether.databinding.ItemMessageIncomingBinding
import com.example.tether.databinding.ItemMessageOutgoingBinding
import com.example.tether.util.TimeFormatUtil

/**
 * Multi-view-type ListAdapter using ViewBinding for outgoing (right, primary container)
 * and incoming (left, surface variant) encrypted chat bubbles.
 */
class ChatAdapter : ListAdapter<Message, RecyclerView.ViewHolder>(MessageDiffCallback) {

    override fun getItemViewType(position: Int): Int {
        return if (getItem(position).isMine) VIEW_TYPE_OUTGOING else VIEW_TYPE_INCOMING
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == VIEW_TYPE_OUTGOING) {
            OutgoingViewHolder(ItemMessageOutgoingBinding.inflate(inflater, parent, false))
        } else {
            IncomingViewHolder(ItemMessageIncomingBinding.inflate(inflater, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val item = getItem(position)
        when (holder) {
            is OutgoingViewHolder -> holder.bind(item)
            is IncomingViewHolder -> holder.bind(item)
        }
    }

    class OutgoingViewHolder(
        private val binding: ItemMessageOutgoingBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(message: Message) {
            val context = binding.root.context
            binding.tvMessageText.text = message.text
            binding.tvTime.text = TimeFormatUtil.formatClockTime(message.timestamp)
            binding.tvHops.text = if (message.hopCount == 1) {
                context.getString(R.string.chat_one_hop_label)
            } else {
                context.getString(R.string.chat_hops_label, message.hopCount)
            }
        }
    }

    class IncomingViewHolder(
        private val binding: ItemMessageIncomingBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(message: Message) {
            val context = binding.root.context
            binding.tvSenderName.text = message.senderName
            binding.tvMessageText.text = message.text
            binding.tvTime.text = TimeFormatUtil.formatClockTime(message.timestamp)
            binding.tvHops.text = if (message.hopCount == 1) {
                context.getString(R.string.chat_one_hop_label)
            } else {
                context.getString(R.string.chat_hops_label, message.hopCount)
            }
        }
    }

    private object MessageDiffCallback : DiffUtil.ItemCallback<Message>() {
        override fun areItemsTheSame(oldItem: Message, newItem: Message): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: Message, newItem: Message): Boolean =
            oldItem == newItem
    }

    companion object {
        private const val VIEW_TYPE_OUTGOING = 1
        private const val VIEW_TYPE_INCOMING = 2
    }
}
