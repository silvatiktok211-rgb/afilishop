package com.afilishop.app

import androidx.test.core.app.ApplicationProvider
import android.content.Context
import com.afilishop.app.data.SessionStore
import com.afilishop.app.model.AuthSession
import com.afilishop.app.model.AuthUser
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class SessionStoreDeviceTest {
    @Test fun encryptedSessionRestoresAndLogoutClearsIt() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = SessionStore(context)
        val previous = store.read()
        try {
            val session = AuthSession("device-test-access", "device-test-refresh", user = AuthUser("device-test-user", "test@example.test"))
            store.write(session)
            assertEquals(session, SessionStore(context).read())
            store.clear()
            assertNull(SessionStore(context).read())
        } finally {
            if (previous == null) store.clear() else store.write(previous)
        }
    }
}
