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
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.lunaris.markup.data.DeleteResult
import org.lunaris.markup.data.ImageStore
import org.lunaris.markup.data.SharedImage
import org.lunaris.markup.text.TextLine
import org.lunaris.markup.text.TextModels
import org.lunaris.markup.text.TextReader
import org.lunaris.markup.text.findPrivateText
import org.lunaris.markup.text.joinText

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

enum class TextAction {
    Copy,
    Blur,
}

class MarkupViewModel(application: Application) : AndroidViewModel(application) {

    private val store = ImageStore(application)
    private val eventChannel = Channel<MarkupEvent>(Channel.BUFFERED)
    private val textModels = TextModels(application)
    private val textReader = TextReader(textModels)
    private var source: Uri? = null
    private var replaceSource = false
    private var modelDownload: Job? = null

    private var pageText: Pair<Int, List<TextLine>>? = null

    val events: Flow<MarkupEvent> = eventChannel.receiveAsFlow()

    var stage by mutableStateOf<Stage>(Stage.Loading)
        private set

    var busy by mutableStateOf(false)
        private set

    var notice by mutableStateOf<String?>(null)
        private set

    var pendingTextAction by mutableStateOf<TextAction?>(null)
        private set

    var downloading by mutableStateOf(false)
        private set

    var downloadProgress by mutableFloatStateOf(0f)
        private set

    var copiedText by mutableStateOf<String?>(null)
        private set

    var canDelete by mutableStateOf(false)
        private set

    fun open(uri: Uri?, replaceOnSave: Boolean) {
        if (source != null || stage != Stage.Loading) return
        if (uri == null) {
            stage = Stage.Failed
            return
        }
        source = uri
        canDelete = store.canDelete(uri)
        replaceSource = replaceOnSave && canDelete
        viewModelScope.launch {
            stage =
                attempt { Stage.Editing(EditorState(store.load(uri))) } ?: Stage.Failed
        }
    }

    fun save() = process(R.string.error_save) { uri, editor ->
        val saved = store.save(uri, editor.image, editor.document)
        if (replaceSource) attempt { store.deleteIfGranted(uri) }
        MarkupEvent.Saved(saved)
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

    fun clearNotice() {
        notice = null
    }

    fun useText(action: TextAction) {
        if (busy) return
        if (!textModels.ready) {
            pendingTextAction = action
            return
        }
        val editor = (stage as? Stage.Editing)?.editor ?: return
        busy = true
        editor.endChange()
        viewModelScope.launch {
            val done = attempt {
                val lines = readText(editor)
                when (action) {
                    TextAction.Copy -> showText(editor, lines)
                    TextAction.Blur -> blurPrivateText(editor, lines)
                }
            }
            busy = false
            if (done == null) showNotice(R.string.error_text)
        }
    }

    fun downloadTextModel() {
        val action = pendingTextAction ?: return
        if (modelDownload != null) return
        downloadProgress = 0f
        downloading = true
        modelDownload =
            viewModelScope.launch {
                val done = attempt { textModels.download { downloadProgress = it } }
                endDownload()
                if (done == null) showNotice(R.string.error_download) else useText(action)
            }
    }

    fun cancelTextModel() {
        modelDownload?.cancel()
        endDownload()
    }

    fun closeText() {
        copiedText = null
    }

    private fun endDownload() {
        modelDownload = null
        downloading = false
        pendingTextAction = null
    }

    private suspend fun readText(editor: EditorState): List<TextLine> {
        val turns = editor.quarterTurns
        pageText?.let { (readAt, lines) -> if (readAt == turns) return lines }
        return textReader.read(editor.image, editor.document).also { pageText = turns to it }
    }

    private fun showText(editor: EditorState, lines: List<TextLine>) {
        val crop = editor.document.pageCrop
        val text = lines.filter { crop.contains(it.box.center) }.joinText()
        if (text.isEmpty()) showNotice(R.string.text_none) else copiedText = text
    }

    private suspend fun blurPrivateText(editor: EditorState, lines: List<TextLine>) {
        val areas =
            withContext(Dispatchers.Default) {
                lines.flatMap { line -> findPrivateText(line.text).map(line::part) }
            }
        if (areas.isEmpty()) {
            showNotice(R.string.auto_blur_none)
            return
        }
        editor.hideText(areas)
        notice =
            getApplication<Application>()
                .resources
                .getQuantityString(R.plurals.auto_blur_done, areas.size, areas.size)
    }

    private fun showNotice(@StringRes text: Int) {
        notice = getApplication<Application>().getString(text)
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
            if (event == null) showNotice(failure) else eventChannel.send(event)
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
