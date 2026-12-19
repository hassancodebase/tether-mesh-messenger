package com.example.tether.ui.adapters

import android.location.Location
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.example.tether.R
import com.example.tether.data.entity.Message
import com.example.tether.databinding.ItemSosAlertBinding
import com.example.tether.util.CompassHelper
import com.example.tether.util.TimeFormatUtil
import java.util.Locale

/**
 * RecyclerView ListAdapter for received and sent SOS emergency alerts with live compass bearing and distance.
 */
class SosAdapter(
    private val onOpenMaps: (Message) -> Unit,
    private val onCopyCoordinates: (Message) -> Unit
) : ListAdapter<Message, SosAdapter.SosViewHolder>(SosDiffCallback) {

    private var myLocation: Pair<Double, Double>? = null
    private var deviceAzimuth: Float = 0f

    fun setMyLocation(location: Pair<Double, Double>?) {
        myLocation = location
        notifyItemRangeChanged(0, itemCount)
    }

    fun setDeviceAzimuth(azimuth: Float) {
        deviceAzimuth = azimuth
        notifyItemRangeChanged(0, itemCount)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): SosViewHolder {
        val binding = ItemSosAlertBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return SosViewHolder(binding, onOpenMaps, onCopyCoordinates)
    }

    override fun onBindViewHolder(holder: SosViewHolder, position: Int) {
        holder.bind(getItem(position), myLocation, deviceAzimuth)
    }

    class SosViewHolder(
        private val binding: ItemSosAlertBinding,
        private val onOpenMaps: (Message) -> Unit,
        private val onCopyCoordinates: (Message) -> Unit
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(
            alert: Message,
            myLocation: Pair<Double, Double>?,
            deviceAzimuth: Float
        ) {
            val context = binding.root.context
            binding.tvSosSender.text = if (alert.isMine) {
                "${alert.senderName} (You)"
            } else {
                alert.senderName
            }
            binding.tvSosTimeAgo.text = TimeFormatUtil.formatRelativeTime(alert.timestamp)

            val tagText = alert.reasonTag?.takeIf { it.isNotBlank() }
                ?: context.getString(R.string.sos_reason_general)
            binding.chipReasonTag.text = tagText
            binding.chipReasonTag.visibility = View.VISIBLE

            binding.tvSosMessage.text = alert.text
            binding.tvSosHops.text = if (alert.hopCount == 1) {
                context.getString(R.string.chat_one_hop_label)
            } else {
                context.getString(R.string.chat_hops_label, alert.hopCount)
            }

            val lat = alert.lat
            val lng = alert.lng
            if (lat != null && lng != null) {
                val accuracyText = alert.accuracy?.let { " (±${it.toInt()}m)" } ?: ""
                binding.tvSosCoords.text = String.format(
                    Locale.US,
                    "GPS: %.5f, %.5f%s",
                    lat,
                    lng,
                    accuracyText
                )

                if (myLocation != null) {
                    val results = FloatArray(2)
                    Location.distanceBetween(
                        myLocation.first,
                        myLocation.second,
                        lat,
                        lng,
                        results
                    )
                    val distanceMeters = results[0]
                    val bearingToTarget = (results[1] + 360) % 360
                    val cardinal = CompassHelper.getCardinalDirection(bearingToTarget)
                    val bearingDeg = bearingToTarget.toInt()
                    val distStr = TimeFormatUtil.formatDistanceMeters(distanceMeters)

                    binding.tvSosCompassBearing.text = "$cardinal $bearingDeg° • $distStr away"

                    val relativeArrowAngle = (bearingToTarget - deviceAzimuth + 360) % 360
                    binding.ivCompassArrow.rotation = relativeArrowAngle

                    binding.layoutCompass.visibility = View.VISIBLE
                    binding.tvSosDistance.visibility = View.GONE
                } else {
                    binding.layoutCompass.visibility = View.GONE
                    binding.tvSosDistance.visibility = View.GONE
                }
            } else {
                binding.tvSosCoords.setText(R.string.sos_location_unavailable)
                binding.layoutCompass.visibility = View.GONE
                binding.tvSosDistance.visibility = View.GONE
            }

            binding.btnOpenMaps.setOnClickListener { onOpenMaps(alert) }
            binding.btnCopyCoords.setOnClickListener { onCopyCoordinates(alert) }
        }
    }

    private object SosDiffCallback : DiffUtil.ItemCallback<Message>() {
        override fun areItemsTheSame(oldItem: Message, newItem: Message): Boolean =
            oldItem.id == newItem.id

        override fun areContentsTheSame(oldItem: Message, newItem: Message): Boolean =
            oldItem == newItem
    }
}
