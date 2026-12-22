package com.barcodehome.widget.ui

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.barcodehome.widget.databinding.ItemBarcodeBinding
import com.barcodehome.widget.model.BarcodeItem

/** Shows all saved barcodes in the order chosen by the user. */
class BarcodeAdapter(
    private val onClick: (BarcodeItem) -> Unit,
    private val onFullscreen: (BarcodeItem) -> Unit,
) : RecyclerView.Adapter<BarcodeAdapter.Holder>() {

    private val items = mutableListOf<BarcodeItem>()

    init {
        setHasStableIds(true)
    }

    override fun getItemId(position: Int): Long = items[position].id.hashCode().toLong()

    fun currentItems(): List<BarcodeItem> = items.toList()

    fun submit(newItems: List<BarcodeItem>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    /** Moves one item. Returns true when both positions are valid. */
    fun move(from: Int, to: Int): Boolean {
        if (from !in items.indices || to !in items.indices || from == to) return false
        val moved = items.removeAt(from)
        items.add(to, moved)
        notifyItemMoved(from, to)
        return true
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        val binding = ItemBarcodeBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false,
        )
        return Holder(binding)
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class Holder(
        private val binding: ItemBarcodeBinding,
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(item: BarcodeItem) {
            binding.card.bind(item, showContentText = true)
            binding.root.contentDescription = item.title
            binding.root.setOnClickListener { onClick(item) }
            binding.expandButton.setOnClickListener { onFullscreen(item) }
        }
    }
}
