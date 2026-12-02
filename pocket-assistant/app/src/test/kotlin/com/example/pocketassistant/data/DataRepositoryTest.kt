package com.example.pocketassistant.data

import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class DataRepositoryTest {

    @Test
    fun `default repository emits expected initial list`() = runTest {
        val repo: DataRepository = DefaultDataRepository()
        assertEquals(listOf("Android"), repo.data.first())
    }
}
