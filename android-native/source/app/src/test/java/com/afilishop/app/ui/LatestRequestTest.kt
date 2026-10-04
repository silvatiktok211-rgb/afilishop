package com.afilishop.app.ui

import org.junit.Assert.*
import org.junit.Test

class LatestRequestTest {
    @Test fun delayedOldSearchCannotReplaceTheLatestSearch() {
        val requests = LatestRequest()
        val old = requests.begin()
        val latest = requests.begin()
        var displayed = ""
        if (requests.isCurrent(latest)) displayed = "new"
        // Models a transport returning after cancellation was requested.
        if (requests.isCurrent(old)) displayed = "old"
        assertEquals("new", displayed)
    }

    @Test fun switchingToCategoryOrClearingInvalidatesPendingSearch() {
        val requests = LatestRequest()
        val search = requests.begin()
        val category = requests.begin()
        assertFalse(requests.isCurrent(search))
        assertTrue(requests.isCurrent(category))
        val clear = requests.begin()
        assertFalse(requests.isCurrent(category))
        assertTrue(requests.isCurrent(clear))
    }
}
