package com.example.pocketassistant.service

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TaskStateHubTest {

    @Test
    fun testRequestCancelEmitsEvent() = runTest {
        val received = mutableListOf<Unit>()
        val job = backgroundScope.launch {
            TaskStateHub.cancelRequested.collect {
                received.add(it)
            }
        }
        runCurrent()

        TaskStateHub.requestCancel()
        runCurrent()

        assertEquals(1, received.size)
        job.cancel()
    }

    @Test
    fun testMultipleRequestCancelEmits() = runTest {
        val received = mutableListOf<Unit>()
        val job = backgroundScope.launch {
            TaskStateHub.cancelRequested.collect {
                received.add(it)
            }
        }
        runCurrent()

        TaskStateHub.requestCancel()
        TaskStateHub.requestCancel()
        runCurrent()

        assertTrue(received.isNotEmpty())
        job.cancel()
    }
}
