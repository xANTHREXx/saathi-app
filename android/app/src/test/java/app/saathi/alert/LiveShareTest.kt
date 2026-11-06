package app.saathi.alert

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LiveShareTest {
    @Test
    fun readsWhoIsOnItFromAPushReply() {
        assertEquals(listOf("Amma", "Riya"),
            LiveShare.ackNames("""{"ok":true,"acks":[{"name":"Amma","at":1},{"name":"Riya","at":2}]}"""))
        assertEquals(emptyList<String>(), LiveShare.ackNames("""{"ok":true,"acks":[]}"""))
    }

    @Test
    fun anOlderServerSaysNothing() {
        assertNull(LiveShare.ackNames("""{"ok":true}"""))
        assertNull(LiveShare.ackNames("not json"))
    }
}
