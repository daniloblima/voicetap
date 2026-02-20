package com.voicetap.adapters

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.voicetap.data.TranscriptionRecord
import com.voicetap.databinding.ItemHistoryBinding

interface HistoryItemListener {
    fun onItemClick(record: TranscriptionRecord)
    fun onItemLongClick(record: TranscriptionRecord)
    fun onDeleteClick(record: TranscriptionRecord)
}

class HistoryAdapter(
    private var items: List<TranscriptionRecord>,
    private var listener: HistoryItemListener? = null
) : RecyclerView.Adapter<HistoryAdapter.HistoryViewHolder>() {

    fun updateData(newItems: List<TranscriptionRecord>) {
        items = newItems
        notifyDataSetChanged()
    }

    fun setListener(listener: HistoryItemListener) {
        this.listener = listener
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): HistoryViewHolder {
        val binding = ItemHistoryBinding.inflate(
            LayoutInflater.from(parent.context),
            parent,
            false
        )
        return HistoryViewHolder(binding)
    }

    override fun onBindViewHolder(holder: HistoryViewHolder, position: Int) {
        holder.bind(items[position], listener)
    }

    override fun getItemCount(): Int = items.size

    class HistoryViewHolder(
        private val binding: ItemHistoryBinding
    ) : RecyclerView.ViewHolder(binding.root) {

        fun bind(record: TranscriptionRecord, listener: HistoryItemListener?) {
            binding.dateTextView.text = record.getFormattedDate()
            // Texto completo (sem truncamento)
            binding.textPreviewTextView.text = record.text

            // Short press - copiar texto
            binding.root.setOnClickListener {
                listener?.onItemClick(record)
            }

            // Long press - menu popup
            binding.root.setOnLongClickListener {
                listener?.onItemLongClick(record)
                true
            }

            // Botão deletar
            binding.deleteButton.setOnClickListener {
                listener?.onDeleteClick(record)
            }
        }
    }
}
