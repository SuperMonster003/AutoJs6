package org.autojs.autojs.ui.edit.editor.service

import android.view.View
import io.reactivex.Observable
import org.autojs.autojs.ui.edit.editor.engine.EditorEngineNotRespondingException
import org.autojs.autojs.ui.edit.editor.engine.ScriptEditorEngine
import org.autojs.autojs6.R

class EditorTextProvider(
    private val hostView: View,
    private val currentEditor: () -> ScriptEditorEngine,
) {

    fun getTextForSaving(): Observable<String> {
        return Observable.create<String> { emitter ->
            hostView.post {
                runCatching {
                    currentEditor().getTextForSaving(
                        callback = { latestText ->
                            if (!emitter.isDisposed) {
                                emitter.onNext(latestText)
                                emitter.onComplete()
                            }
                        },
                        onError = { error ->
                            if (!emitter.isDisposed) {
                                emitter.onError(localize(error))
                            }
                        },
                    )
                }.onFailure { error ->
                    if (!emitter.isDisposed) {
                        emitter.onError(error)
                    }
                }
            }
        }
    }

    private fun localize(error: Throwable): Throwable = when {
        error is EditorEngineNotRespondingException && error.message == null ->
            EditorEngineNotRespondingException(hostView.context.getString(R.string.error_editor_engine_not_responding))
        else -> error
    }
}
