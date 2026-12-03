package jr.brian.jarnfe.library

import jr.brian.jarnfe.R
import org.junit.Assert.assertEquals
import org.junit.Test

class LibraryCollectionEmptyCopyTest {
    @Test
    fun `an empty collection asks for games and apps`() {
        assertEquals(
            LibraryEmptyCopy(R.string.jarnfe_collection_empty_title, R.string.jarnfe_collection_empty_message),
            collectionEmptyCopy(hiddenCount = 0),
        )
    }

    @Test
    fun `a collection whose items are all hidden points to Hidden items`() {
        assertEquals(
            LibraryEmptyCopy(R.string.jarnfe_collection_hidden_title, R.string.jarnfe_collection_hidden_message),
            collectionEmptyCopy(hiddenCount = 2),
        )
    }
}
