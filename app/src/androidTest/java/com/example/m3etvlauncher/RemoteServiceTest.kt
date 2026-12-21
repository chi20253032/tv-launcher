package com.example.m3etvlauncher

import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.m3etvlauncher.core.remote.RemoteProtocol
import com.example.m3etvlauncher.core.remote.RemoteServer
import com.example.m3etvlauncher.core.remote.RemoteStore
import com.example.m3etvlauncher.core.remote.Request
import com.example.m3etvlauncher.service.RemoteService
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.net.Socket
import kotlin.concurrent.thread

/** The remote's real service on a real system: starts, pairs, answers, and stops when turned off. */
@RunWith(AndroidJUnit4::class)
class RemoteServiceTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private fun waitFor(what: String, ok: () -> Boolean) { repeat(100) { if (ok()) return; Thread.sleep(100) }; assertTrue(what, ok()) }

    @After fun off() {
        RemoteServer.pairingOpen.value = false
        RemoteStore.update(ctx) { it.copy(enabled = false, phones = emptyList()) }
        RemoteService.sync(ctx)
    }

    @Test fun offByDefaultThenPairsAndAnswers() {
        assertFalse("must be off until turned on", RemoteStore.Data().enabled)
        ActivityScenario.launch(MainActivity::class.java).use {
            RemoteStore.update(ctx) { it.copy(enabled = true) }
            RemoteService.sync(ctx)
            waitFor("the service did not start") { RemoteServer.port != 0 }
            // Not on the pairing screen: refused without asking anyone.
            assertTrue(runCatching { RemoteProtocol.pairPhone(Socket("127.0.0.1", RemoteServer.port), "test", "Test") {} }.isFailure)

            RemoteServer.pairingOpen.value = true
            var shown = ""; var asked = ""
            thread { waitFor("nobody was asked") { RemoteServer.asking.value != null }; RemoteServer.asking.value!!.let { a -> asked = a.code; a.answer.complete(true) } }
            val peer = RemoteProtocol.pairPhone(Socket("127.0.0.1", RemoteServer.port), "test", "Test") { c -> shown = c }
            assertEquals(asked, shown)
            val link = RemoteProtocol.open(Socket("127.0.0.1", RemoteServer.port), peer, "test")
            assertFalse(link.ask(Request("shell", "id")).ok)
            assertFalse(link.ask(Request("theme", "not a theme")).ok)
            link.close()

            RemoteStore.update(ctx) { it.copy(enabled = false) }
            RemoteService.sync(ctx)
            waitFor("still listening after being turned off") { RemoteServer.port == 0 }
        }
    }
}
