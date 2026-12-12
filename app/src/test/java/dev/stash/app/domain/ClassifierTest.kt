package dev.stash.app.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class ClassifierTest {
    private fun type(s: String) = Classifier.classify(s).type

    @Test fun url() = assertEquals(ItemType.URL, type("https://developer.android.com/jetpack"))
    @Test fun command() = assertEquals(ItemType.COMMAND, type("git commit -m \"fix\""))
    @Test fun commandWithPrompt() = assertEquals(ItemType.COMMAND, type("\$ docker ps -a"))
    @Test fun error() = assertEquals(ItemType.ERROR, type("java.lang.NullPointerException: x\n\tat a.B.c(B.java:10)"))
    @Test fun idea() = assertEquals(ItemType.IDEA, type("Idea: video on Room FTS"))
    @Test fun plain() = assertEquals(ItemType.TEXT, type("Buy milk and call mom tomorrow"))
    @Test fun kotlin() {
        val c = Classifier.classify("data class User(val id: Int)\nfun main() { val u = User(1) }")
        assertEquals(ItemType.CODE, c.type); assertEquals("kotlin", c.language)
    }
    @Test fun python() = assertEquals("python", Classifier.classify("import os\ndef run(self):\n    print(os.getcwd())").language)
    @Test fun sql() = assertEquals("sql", Classifier.classify("SELECT id FROM users;\nINSERT INTO t VALUES (1)").language)
    @Test fun blank() = assertEquals(ItemType.TEXT, type("   "))
}
