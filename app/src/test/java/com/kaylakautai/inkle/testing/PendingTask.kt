package com.kaylakautai.inkle.testing

import com.google.android.gms.tasks.OnCompleteListener
import com.google.android.gms.tasks.OnFailureListener
import com.google.android.gms.tasks.Task
import io.mockk.every
import io.mockk.mockk
import java.util.concurrent.Executor

/**
 * A [Task] that stays pending, like a Firestore write waiting for the server, until the test
 * calls [succeed] or [fail]. Listeners added after it has finished run straight away, as Firebase
 * does. Use [immediateTask] for a task that is already finished.
 */
class PendingTask<T> {
    private var finished = false
    private var result: T? = null
    private var error: Exception? = null
    private val completeListeners = mutableListOf<OnCompleteListener<T>>()
    private val failureListeners = mutableListOf<OnFailureListener>()

    val task: Task<T> = mockk<Task<T>>()

    init {
        every { task.isComplete } answers { finished }
        every { task.isSuccessful } answers { finished && error == null }
        every { task.isCanceled } returns false
        every { task.exception } answers { error }
        @Suppress("UNCHECKED_CAST")
        every { task.result } answers { result as T }

        every { task.addOnCompleteListener(any<OnCompleteListener<T>>()) } answers {
            onComplete(firstArg())
            task
        }
        every { task.addOnCompleteListener(any<Executor>(), any<OnCompleteListener<T>>()) } answers {
            onComplete(secondArg())
            task
        }
        every { task.addOnFailureListener(any<OnFailureListener>()) } answers {
            onFailure(firstArg())
            task
        }
    }

    /** Completes the task successfully with [value]. */
    fun succeed(value: T) {
        result = value
        finish()
    }

    /** Completes the task with [exception], as the server rejecting the write would. */
    fun fail(exception: Exception) {
        error = exception
        finish()
    }

    private fun onComplete(listener: OnCompleteListener<T>) {
        if (finished) listener.onComplete(task) else completeListeners += listener
    }

    private fun onFailure(listener: OnFailureListener) {
        val failure = error
        if (failure != null) listener.onFailure(failure) else failureListeners += listener
    }

    private fun finish() {
        finished = true
        val failure = error
        val completed = completeListeners.toList()
        val failed = failureListeners.toList()
        completeListeners.clear()
        failureListeners.clear()
        completed.forEach { it.onComplete(task) }
        if (failure != null) failed.forEach { it.onFailure(failure) }
    }
}
