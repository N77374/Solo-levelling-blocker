package com.system.soloblocker

import android.graphics.Paint
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.CheckBox
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

class QuestAdapter(
    private val quests: MutableList<Quest>,
    private val onToggle: (Quest, Boolean) -> Unit,
    private val onChangeRank: (Quest) -> Unit,
    private val onDelete: (Quest) -> Unit
) : RecyclerView.Adapter<QuestAdapter.QuestViewHolder>() {

    class QuestViewHolder(view: View) : RecyclerView.ViewHolder(view) {
        val cbDone: CheckBox = view.findViewById(R.id.cbQuestDone)
        val tvTitle: TextView = view.findViewById(R.id.tvQuestTitle)
        val tvMeta: TextView = view.findViewById(R.id.tvQuestMeta)
        val btnDelete: TextView = view.findViewById(R.id.btnDeleteQuest)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): QuestViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_quest, parent, false)
        return QuestViewHolder(view)
    }

    override fun onBindViewHolder(holder: QuestViewHolder, position: Int) {
        val quest = quests[position]
        holder.cbDone.setOnCheckedChangeListener(null)
        holder.cbDone.isChecked = quest.completed
        holder.tvTitle.text = quest.title
        holder.tvMeta.text = "[${quest.rank}] +${quest.xp} XP  •  TAP TO CHANGE RANK"

        if (quest.completed) {
            holder.tvTitle.paintFlags = holder.tvTitle.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            holder.tvTitle.alpha = 0.5f
        } else {
            holder.tvTitle.paintFlags = holder.tvTitle.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
            holder.tvTitle.alpha = 1.0f
        }

        holder.cbDone.setOnCheckedChangeListener { _, isChecked ->
            onToggle(quest, isChecked)
        }
        holder.tvMeta.setOnClickListener {
            onChangeRank(quest)
        }
        holder.tvTitle.setOnClickListener {
            onChangeRank(quest)
        }
        holder.btnDelete.setOnClickListener {
            onDelete(quest)
        }
    }

    override fun getItemCount(): Int = quests.size
}
