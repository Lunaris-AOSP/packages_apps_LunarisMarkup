/*
 * Copyright (C) 2026 Lunaris AOSP
 * SPDX-License-Identifier: Apache-2.0
 */

package org.lunaris.markup

import android.app.Application
import android.app.PendingIntent
import android.net.Uri
import androidx.annotation.StringRes
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import org.lunaris.markup.data.DeleteResult
import org.lunaris.markup.data.ImageStore
import org.lunaris.markup.data.SharedImage

sealed interface Stage {
    data object Loading : Stage

    data object Failed : Stage

    class Editing(val editor: EditorState) : Stage
}

sealed interface MarkupEvent {
    class Saved(val uri: Uri) : MarkupEvent

    class Share(val image: SharedImage) : MarkupEvent

    class ConfirmDelete(val request: PendingIntent) : MarkupEvent

    data object Deleted : MarkupEvent
}

class MarkupViewModel(application: Application) : AndroidViewModel(application) {

    private val store = ImageStore(application)
    private val eventChannel = Channel<MarkupEvent>(Channel.BUFFERED)
    private var source: Uri? = null

    val events: Flow<MarkupEvent> = eventChannel.receiveAsFlow()

    var stage by mutableStateOf<Stage>(Stage.Loading)
        private set

    var busy by mutableStateOf(false)
        private set

    var error by mutableStateOf<Int?>(null)
        private set

    var canDelete by mutableStateOf(false)
        private set

    fun open(uri: Uri?) {
        if (source != null || stage != Stage.Loading) return
        if (uri == null) {
            stage = Stage.Failed
            return
        }
        source = uri
        canDelete = store.canDelete(uri)
        viewModelScope.launch {
            stage =
                attempt { Stage.Editing(EditorState(store.load(uri))) } ?: Stage.Failed
        }
    }

    fun save() = process(R.string.error_save) { uri, editor ->
        MarkupEvent.Saved(store.save(uri, editor.image, editor.document))
    }

    fun share() = process(R.string.error_share) { uri, editor ->
        MarkupEvent.Share(store.prepareShare(uri, editor.image, editor.document))
    }

    fun delete() = process(R.string.error_delete) { uri, _ ->
        when (val result = store.delete(uri)) {
            DeleteResult.Deleted -> MarkupEvent.Deleted
            is DeleteResult.NeedsConsent -> MarkupEvent.ConfirmDelete(result.request)
        }
    }

    fun onDeleteConfirmed() {
        eventChannel.trySend(MarkupEvent.Deleted)
    }

    fun clearError() {
        error = null
    }

    private fun process(
        @StringRes failure: Int,
        work: suspend (Uri, EditorState) -> MarkupEvent,
    ) {
        val uri = source ?: return
        val editor = (stage as? Stage.Editing)?.editor ?: return
        if (busy) return
        busy = true
        editor.endChange()
        viewModelScope.launch {
            val event = attempt { work(uri, editor) }
            busy = false
            if (event == null) error = failure else eventChannel.send(event)
        }
    }

    private suspend fun <T : Any> attempt(work: suspend () -> T): T? =
        try {
            work()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        } catch (_: OutOfMemoryError) {
            null
        }
}
