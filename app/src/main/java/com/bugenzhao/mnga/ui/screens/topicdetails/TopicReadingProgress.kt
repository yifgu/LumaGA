package com.bugenzhao.mnga.ui.screens.topicdetails

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.bugenzhao.mnga.LogicException
import com.bugenzhao.mnga.logicCall
import com.bugenzhao.mnga.model.appScope
import com.bugenzhao.mnga.protos.datamodel.Topic
import com.bugenzhao.mnga.protos.service.SyncRequest
import com.bugenzhao.mnga.protos.service.UpdateTopicProgressRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Snapshot on losing the foreground, even if the destination stays composed. */
@Composable
internal fun PersistTopicProgressOnPause(
    viewing: CurrentViewingFloor,
    topic: () -> Topic,
    save: (UpdateTopicProgressRequest) -> Unit = ::saveTopicProgress,
) {
    val latestTopic by rememberUpdatedState(topic)
    val saveProgress by rememberUpdatedState(save)
    LifecycleResumeEffect(viewing) {
        onPauseOrDispose {
            val currentTopic = latestTopic()
            val highestSeen = viewing.highestSeen
            // An unopened/loading topic must not clear an existing last floor.
            if (currentTopic.id.isNotEmpty() && !currentTopic.id.startsWith("mnga_") &&
                highestSeen != null
            ) {
                val progress = UpdateTopicProgressRequest.newBuilder()
                    .setTopicId(currentTopic.id)
                    .setHighestFloor(maxOf(currentTopic.highestViewedFloor, highestSeen))
                    .setCurrentFloor(
                        viewing.currentLowest
                            ?: currentTopic.lastViewingFloor.takeIf { currentTopic.hasLastViewingFloor() }
                            ?: highestSeen,
                    )
                    .build()
                saveProgress(progress)
            }
        }
    }
}

// Keep successive snapshots ordered so an older last-viewed floor cannot win.
private val progressWrites = Dispatchers.IO.limitedParallelism(1)

private fun saveTopicProgress(progress: UpdateTopicProgressRequest) {
    appScope.launch(progressWrites) {
        try {
            logicCall(SyncRequest.newBuilder().setUpdateTopicProgress(progress).build())
        } catch (error: LogicException) {
            Log.e("TopicProgress", "Failed to save reading progress for topic ${progress.topicId}", error)
        }
    }
}
