package com.geardex.app.ui.routes

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.geardex.app.data.model.GearDexRoute
import com.geardex.app.databinding.ItemRouteCardBinding
import kotlin.math.roundToInt

class RouteCardAdapter(
    private val onClick: (GearDexRoute) -> Unit
) : ListAdapter<GearDexRoute, RouteCardAdapter.VH>(DiffCallback) {

    inner class VH(private val binding: ItemRouteCardBinding) :
        RecyclerView.ViewHolder(binding.root) {
        fun bind(item: GearDexRoute) {
            binding.tvRouteTitle.text = item.title
            binding.tvRouteBadgeVehicle.text = item.vehicleType.uppercase()
            binding.tvRouteBadgeDiff.text = item.difficulty.uppercase()
            binding.tvRouteBadgeLocal.visibility = if (item.isSaved) View.VISIBLE else View.GONE

            val km = String.format("%.1f km", item.distanceMeters / 1000.0)
            val mins = "${(item.durationSeconds / 60.0).roundToInt()} min"
            val parts = buildList {
                add(km)
                add(mins)
                if (item.region.isNotBlank()) add(item.region)
                if (item.ownerName.isNotBlank()) add(item.ownerName)
            }
            binding.tvRouteMeta.text = parts.joinToString(" · ")
            binding.root.setOnClickListener { onClick(item) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH {
        val binding = ItemRouteCardBinding.inflate(
            LayoutInflater.from(parent.context), parent, false
        )
        return VH(binding)
    }

    override fun onBindViewHolder(holder: VH, position: Int) {
        holder.bind(getItem(position))
    }

    object DiffCallback : DiffUtil.ItemCallback<GearDexRoute>() {
        override fun areItemsTheSame(oldItem: GearDexRoute, newItem: GearDexRoute) =
            oldItem.code == newItem.code

        override fun areContentsTheSame(oldItem: GearDexRoute, newItem: GearDexRoute) =
            oldItem == newItem
    }
}
