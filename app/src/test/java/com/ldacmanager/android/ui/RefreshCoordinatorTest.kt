package com.ldacmanager.android.ui

import org.junit.Assert.*
import org.junit.Test

class RefreshCoordinatorTest {
    private val callbacks = mutableListOf<(Result<Int>) -> Unit>()
    private val results = mutableListOf<Result<Int>>()
    private val refresh = RefreshCoordinator<Int>({ callbacks.add(it) }, { results.add(it) })

    @Test fun redundantRequestsShareOneFetch() {
        repeat(5) { refresh.request() }
        assertEquals(1, callbacks.size)
        callbacks.first()(Result.success(1))
        assertFalse(refresh.running)
        assertEquals(1, results.size)
    }

    @Test fun changesQueueOneFetchAndRejectOldResults() {
        refresh.request()
        repeat(5) { refresh.request(changed = true) }
        assertEquals(1, callbacks.size)
        callbacks[0](Result.success(1))
        assertEquals(2, callbacks.size)
        callbacks[0](Result.success(2))
        assertTrue(results.isEmpty())
        callbacks[1](Result.success(3))
        assertEquals(3, results.single().getOrThrow())
    }

    @Test fun failureClearsBusyAndAllowsAnotherFetch() {
        refresh.request()
        callbacks[0](Result.failure(java.util.concurrent.TimeoutException()))
        assertFalse(refresh.running)
        assertTrue(results.single().isFailure)
        refresh.request()
        assertEquals(2, callbacks.size)
    }

    @Test fun disposedRefreshDiscardsPendingWork() {
        refresh.request()
        refresh.request(true)
        refresh.dispose()
        callbacks.single()(Result.success(1))
        assertTrue(results.isEmpty())
        assertFalse(refresh.running)
    }

    @Test fun permissionLossDropsPendingRefreshAndRegrantStartsFresh() {
        var granted = true
        val session = com.ldacmanager.android.bluetooth.PermissionSession { granted }
        session.onLoss(refresh::invalidate)
        val old = checkNotNull(session.current())
        refresh.request()
        refresh.request(true)
        granted = false
        assertNull(session.current())
        assertFalse(refresh.running)
        granted = true
        assertFalse(session.valid(old))
        refresh.request()
        callbacks[0](Result.success(1))
        assertTrue(results.isEmpty())
        callbacks[1](Result.success(2))
        assertEquals(2, results.single().getOrThrow())
    }
}
