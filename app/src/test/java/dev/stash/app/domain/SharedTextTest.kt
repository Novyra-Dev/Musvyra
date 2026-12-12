package dev.stash.app.domain

import org.junit.Assert.*
import org.junit.Test

class SharedTextTest {
    @Test fun bodyOnly() = assertEquals("hello", SharedText.combine(" hello ", null, null))
    @Test fun subjectIsPrepended() = assertEquals("Title\n\nhttps://x.com/a", SharedText.combine("https://x.com/a", "Title", null))
    @Test fun subjectNotDuplicated() = assertEquals("Title https://x.com/a", SharedText.combine("Title https://x.com/a", "Title", null))
    @Test fun clipUsedWhenNoBody() = assertEquals("from clip", SharedText.combine(null, null, "from clip"))
    @Test fun nothingGivesNull() = assertNull(SharedText.combine(" ", "", null))
    @Test fun firstUrlTrimsPunctuation() = assertEquals("https://a.com/p?x=1", SharedText.firstUrl("see https://a.com/p?x=1)."))
    @Test fun referencePrefersUrl() = assertEquals("https://a.com", SharedText.reference("Great post\nhttps://a.com"))
    @Test fun referenceFallsBackToFirstLine() = assertEquals("Great post", SharedText.reference("Great post\nmore"))
    @Test fun taggerAddsDomainOfEmbeddedLink() {
        val t = "Nice read https://www.facebook.com/share/p/abc"
        assertTrue("facebook.com" in Tagger.tags(t, Classifier.classify(t)))
    }
}
