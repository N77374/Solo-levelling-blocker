            onDelete = { quest ->
                val maxDeletes = QuestRepository.MAX_MONTHLY_TASK_DELETES
                val deletesLeft = QuestRepository.getRemainingTaskDeletes(this)
                if (deletesLeft <= 0) {
                    AlertDialog.Builder(this)
                        .setTitle("DELETE LOCKED (0/$maxDeletes LEFT)")
                        .setMessage(
                            "Player ${QuestRepository.PLAYER_NAME}: You have already used all $maxDeletes monthly task deletions.\n\n" +
                            "Task deletions reset on ${QuestRepository.nextMonthResetDate()}."
                        )
                        .setPositiveButton("UNDERSTOOD", null)
                        .show()
                } else {
                    AlertDialog.Builder(this)
                        .setTitle("DELETE QUEST? ($deletesLeft/$maxDeletes LEFT)")
                        .setMessage(
                            "Delete \"${quest.title}\"? This uses 1 of your $maxDeletes allowed task deletions for this month."
                        )
                        .setPositiveButton("DELETE") { _, _ ->
                            if (QuestRepository.tryConsumeTaskDelete(this)) {
                                if (quest.completed) {
                                    QuestRepository.addXp(this, -quest.xp)
                                }
                                quests.remove(quest)
                                QuestRepository.saveQuests(this, quests)
                                adapter.notifyDataSetChanged()
                                refreshPlayerHud()
                                val nowLeft = QuestRepository.getRemainingTaskDeletes(this)
                                Toast.makeText(
                                    this,
                                    "Quest deleted ($nowLeft/$maxDeletes monthly deletes left)",
                                    Toast.LENGTH_SHORT
                                ).show()
                            }
                        }
                        .setNegativeButton("CANCEL", null)
                        .show()
                }
            }
            
