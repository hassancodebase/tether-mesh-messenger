package com.example.tether.ui.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.tether.R
import com.example.tether.data.entity.Message
import com.example.tether.data.entity.MessageType
import com.example.tether.databinding.ItemMessageIncomingBinding
import com.example.tether.databinding.ItemMessageOutgoingBinding
import com.example.tether.util.AudioPlayerHelper
import com.example.tether.util.ImageUtil
import com.example.tether.util.TimeFormatUtil

/**
 * Multi-view-type ListAdapter using ViewBinding for outgoing and incoming encrypted chat bubbles.
 * Supports photos, voice memo playback, quoted message replies, and contextual multi-selection mode.
 */
class ChatAdapter(
    private val onImageClicked: ((String) -> Unit)? = null,
    private val onSelectionChanged: ((Int) -> Unit)? = null,
    private val onItemLongClicked: ((Message) -> Unit)? = null
) : ListAdapter<Message, RecyclerView.ViewHolder>(MessageDiffCallback) {

    private val selectedIds = HashSet<String>()
    var isSelectionMode: Boolean = false
        private set

    fun toggleSelection(message: Message) {
        if (selectedIds.contains(message.id)) {
            selectedIds.remove(message.id)
        } else {
            selectedIds.add(message.id)
        }
        isSelectionMode = selectedIds.isNotEmpty()
        onSelectionChanged?.invoke(selectedIds.size)
        notifyItemChanged(currentList.indexOf(message))
    }

    fun clearSelection() {
        selectedIds.clear()
        isSelectionMode = false
        onSelectionChanged?.invoke(0)
        notifyItemRangeChanged(0, itemCount)
    }

    fun getSelectedMessages(): List<Message> {
        return currentList.filter { selectedIds.contains(it.id) }
    }

    override fun getItemViewType(position: Int): Int {
        return if (getItem(position).isMine) VIEW_TYPE_OUTGOING else VIEW_TYPE_INCOMING
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == VIEW_TYPE_OUTGOING) {
            OutgoingViewHolder(
                ItemMessageOutgoingBinding.inflate(inflater, parent, false),
                onImageClicked,
                onItemClick = { msg ->
                    if (isSelectionMode) {
                        toggleSelection(msg)
                    }
                },
                onItemLongClick = { msg ->
                    if (!isSelectionMode) {
                        toggleSelection(msg)
                        onItemLongClicked?.invoke(msg)
                    } else {
                        toggleSelection(msg)
                    }
                }
            )
        } else {
            IncomingViewHolder(
                ItemMessageIncomingBinding.inflate(inflater, parent, false),
                onImageClicked,
                onItemClick = { msg ->
                    if (isSelectionMode) {
                        toggleSelection(msg)
                    }
                },
                onItemLongClick = { msg ->
                    if (!isSelectionMode) {
                        toggleSelection(msg)
                        onItemLongClicked?.invoke(msg)
                    } else {
                        toggleSelection(msg)
                    }
                }
            )
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        val item = getItem(position)
        val isSelected = selectedIds.contains(item.id)
        when (holder) {
            is OutgoingViewHolder -> holder.bind(item, isSelected)
            is IncomingViewHolder -> holder.bind(item, isSelected)
        }
    }

    class OutgoingViewHolder(
        private val binding: ItemMessageOutgoingBinding,
        private val onImageClicked: ((String) -> Unit)?,
        private val onItemClick: (Message) -> Unit,
        private val onItemLongClick: (Message) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(message: Message, isSelected: Boolean) {
            val context = binding.root.context
            bindMedia(message)
            bindQuotedReply(message)

            binding.tvMessageText.text = message.text
            binding.tvTime.text = TimeFormatUtil.formatClockTime(message.timestamp)
            binding.tvHops.text = if (message.hopCount == 1) {
                context.getString(R.string.chat_one_hop_label)
            } else {
                context.getString(R.string.chat_hops_label, message.hopCount)
            }

            binding.cardBubble.strokeWidth = if (isSelected) 6 else 0
            val strokeColor = context.getColor(R.color.sos_red)
            binding.cardBubble.setStrokeColor(android.content.res.ColorStateList.valueOf(strokeColor))

            binding.root.setOnClickListener { onItemClick(message) }
            binding.root.setOnLongClickListener {
                onItemLongClick(message)
                true
            }
        }

        private fun bindQuotedReply(message: Message) {
            if (!message.replyToSender.isNullOrBlank()) {
                binding.layoutQuotedPreview.visibility = View.VISIBLE
                binding.tvQuotedSender.text = message.replyToSender
                binding.tvQuotedSnippet.text = message.replyToText.takeIf { !it.isNullOrBlank() } ?: "Attachment"
            } else {
                binding.layoutQuotedPreview.visibility = View.GONE
            }
        }

        private fun bindMedia(message: Message) {
            val mediaPath = message.mediaPath
            when (message.type) {
                MessageType.IMAGE -> {
                    binding.layoutAudioPlayer.visibility = View.GONE
                    if (!mediaPath.isNullOrBlank()) {
                        val bitmap = ImageUtil.loadBitmapFromPath(mediaPath)
                        if (bitmap != null) {
                            binding.ivMessageImage.setImageBitmap(bitmap)
                            binding.ivMessageImage.visibility = View.VISIBLE
                            binding.ivMessageImage.setOnClickListener {
                                onImageClicked?.invoke(mediaPath)
                            }
                        } else {
                            binding.ivMessageImage.visibility = View.GONE
                        }
                    } else {
                        binding.ivMessageImage.visibility = View.GONE
                    }
                }
                MessageType.AUDIO -> {
                    binding.ivMessageImage.visibility = View.GONE
                    if (!mediaPath.isNullOrBlank()) {
                        binding.layoutAudioPlayer.visibility = View.VISIBLE
                        val isPlaying = AudioPlayerHelper.isPlaying(mediaPath)
                        binding.btnPlayPause.setImageResource(
                            if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play
                        )
                        binding.progressAudio.visibility = if (isPlaying) View.VISIBLE else View.INVISIBLE

                        binding.btnPlayPause.setOnClickListener {
                            AudioPlayerHelper.playOrPause(
                                filePath = mediaPath,
                                onPlaying = {
                                    binding.btnPlayPause.setImageResource(R.drawable.ic_pause)
                                    binding.progressAudio.visibility = View.VISIBLE
                                },
                                onPaused = {
                                    binding.btnPlayPause.setImageResource(R.drawable.ic_play)
                                    binding.progressAudio.visibility = View.INVISIBLE
                                },
                                onCompleted = {
                                    binding.btnPlayPause.setImageResource(R.drawable.ic_play)
                                    binding.progressAudio.visibility = View.INVISIBLE
                                }
                            )
                        }
                    } else {
                        binding.layoutAudioPlayer.visibility = View.GONE
                    }
                }
                else -> {
                    binding.ivMessageImage.visibility = View.GONE
                    binding.layoutAudioPlayer.visibility = View.GONE
                }
            }

            if (message.type == MessageType.IMAGE && (message.text.isBlank() || message.text == "📷 Photo")) {
                binding.tvMessageText.visibility = View.GONE
            } else if (message.type == MessageType.AUDIO && (message.text.isBlank() || message.text == "🎤 Voice Memo")) {
                binding.tvMessageText.visibility = View.GONE
            } else {
                binding.tvMessageText.visibility = View.VISIBLE
            }
        }
    }

    class IncomingViewHolder(
        private val binding: ItemMessageIncomingBinding,
        private val onImageClicked: ((String) -> Unit)?,
        private val onItemClick: (Message) -> Unit,
        private val onItemLongClick: (Message) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(message: Message, isSelected: Boolean) {
            val context = binding.root.context
            binding.tvSenderName.text = message.senderName
            bindMedia(message)
            bindQuotedReply(message)

            binding.tvMessageText.text = message.text
            binding.tvTime.text = TimeFormatUtil.formatClockTime(message.timestamp)
            binding.tvHops.text = if (message.hopCount == 1) {
                context.getString(R.string.chat_one_hop_label)
            } else {
                context.getString(R.string.chat_hops_label, message.hopCount)
            }

            binding.cardBubble.strokeWidth = if (isSelected) 6 else 0
            val strokeColor = context.getColor(R.color.sos_red)
            binding.cardBubble.setStrokeColor(android.content.res.ColorStateList.valueOf(strokeColor))

            binding.root.setOnClickListener { onItemClick(message) }
            binding.root.setOnLongClickListener {
                onItemLongClick(message)
                true
            }
        }

        private fun bindQuotedReply(message: Message) {
            if (!message.replyToSender.isNullOrBlank()) {
                binding.layoutQuotedPreview.visibility = View.VISIBLE
                binding.tvQuotedSender.text = message.replyToSender
                binding.tvQuotedSnippet.text = message.replyToText.takeIf { !it.isNullOrBlank() } ?: "Attachment"
            } else {
                binding.layoutQuotedPreview.visibility = View.GONE
            }
        }

        private fun bindMedia(message: Message) {
            val mediaPath = message.mediaPath
            when (message.type) {
                MessageType.IMAGE -> {
                    binding.layoutAudioPlayer.visibility = View.GONE
                    if (!mediaPath.isNullOrBlank()) {
                        val bitmap = ImageUtil.loadBitmapFromPath(mediaPath)
                        if (bitmap != null) {
                            binding.ivMessageImage.setImageBitmap(bitmap)
                            binding.ivMessageImage.visibility = View.VISIBLE
                            binding.ivMessageImage.setOnClickListener {
                                onImageClicked?.invoke(mediaPath)
                            }
                        } else {
                            binding.ivMessageImage.visibility = View.GONE
                        }
                    } else {
                        binding.ivMessageImage.visibility = View.GONE
                    }
                }
                MessageType.AUDIO -> {
                    binding.ivMessageImage.visibility = View.GONE
                    if (!mediaPath.isNullOrBlank()) {
                        binding.layoutAudioPlayer.visibility = View.VISIBLE
                        val isPlaying = AudioPlayerHelper.isPlaying(mediaPath)
                        binding.btnPlayPause.setImageResource(
                            if (isPlaying) R.drawable.ic_pause else R.drawable.ic_play
                        )
                        binding.progressAudio.visibility = if (isPlaying) View.VISIBLE else View.INVISIBLE

                        binding.btnPlayPause.setOnClickListener {
                            AudioPlayerHelper.playOrPause(
                                filePath = mediaPath,
                                onPlaying = {
                                    binding.btnPlayPause.setImageResource(R.drawable.ic_pause)
                                    binding.progressAudio.visibility = View.VISIBLE
                                },
                                onPaused = {
                                    binding.btnPlayPause.setImageResource(R.drawable.ic_play)
                                    binding.progressAudio.visibility = View.INVISIBLE
                                },
                                onCompleted = {
                                    binding.btnPlayPause.setImageResource(R.drawable.ic_play)
                                    binding.progressAudio.visibility = View.INVISIBLE
                                }
                            )
                        }
                    } else {
                        binding.layoutAudioPlayer.visibility = View.GONE
                    }
                }
                else -> {
                    binding.ivMessageImage.visibility = View.GONE
                    binding.layoutAudioPlayer.visibility = View.GONE
                }
            }

            if (message.type == MessageType.IMAGE && (message.text.isBlank() || message.text == "📷 Photo")) {
                binding.tvMessageText.visibility = View.GONE
            } else if (message.type == MessageType.AUDIO && (message.text.isBlank() || message.text == "🎤 Voice Memo")) {
                binding.tvMessageText.visibility = View.GONE
            } else {
                binding.tvMessageText.visibility = View.VISIBLE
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
