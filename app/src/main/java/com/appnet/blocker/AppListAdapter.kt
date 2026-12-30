package com.appnet.blocker

import android.graphics.drawable.Drawable
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import com.appnet.blocker.databinding.ItemAppBinding

data class AppEntry(
    val packageName: String,
    val label: String,
    val icon: Drawable,
    val isSystemApp: Boolean,
    val isBlocked: Boolean,
)

class AppListAdapter(
    private val onToggle: (AppEntry, Boolean) -> Unit,
) : ListAdapter<AppEntry, AppListAdapter.ViewHolder>(DIFF) {

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val binding = ItemAppBinding.inflate(LayoutInflater.from(parent.context), parent, false)
        return ViewHolder(binding)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = getItem(position)
        with(holder.binding) {
            appIcon.setImageDrawable(item.icon)
            appName.text = item.label
            packageName.text = item.packageName
            blockedStatusText.visibility = if (item.isBlocked) View.VISIBLE else View.GONE
            blockSwitch.contentDescription =
                root.context.getString(R.string.toggle_block_desc, item.label)
            blockSwitch.setOnCheckedChangeListener(null)
            blockSwitch.isChecked = item.isBlocked
            blockSwitch.setOnCheckedChangeListener { _, isChecked ->
                onToggle(item, isChecked)
            }
            root.setOnClickListener {
                blockSwitch.toggle()
            }
        }
    }

    class ViewHolder(val binding: ItemAppBinding) : RecyclerView.ViewHolder(binding.root)

    companion object {
        private val DIFF = object : DiffUtil.ItemCallback<AppEntry>() {
            override fun areItemsTheSame(oldItem: AppEntry, newItem: AppEntry): Boolean =
                oldItem.packageName == newItem.packageName

            override fun areContentsTheSame(oldItem: AppEntry, newItem: AppEntry): Boolean =
                oldItem.isBlocked == newItem.isBlocked && oldItem.label == newItem.label
        }
    }
}
