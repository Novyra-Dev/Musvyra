package dev.stash.app.domain

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecretDetectorTest {
    private fun yes(s: String) = assertTrue(s, SecretDetector.looksSensitive(s))
    private fun no(s: String) = assertFalse(s, SecretDetector.looksSensitive(s))

    @Test fun privateKey() = yes("-----BEGIN OPENSSH " + "PRIVATE KEY-----\nabc\n-----END OPENSSH PRIVATE KEY-----")
    @Test fun awsKey() = yes("key AKIAIOSFODNN7EXAMPLE")
    @Test fun githubToken() = yes("ghp_" + "a1B2".repeat(9))
    @Test fun jwt() = yes("eyJhbGciOiJIUzI1NiJ9.eyJzdWIiOiIxMjM0NTY3ODkwIn0.dozjgNryP4J3jVmNHl0w5N_XgL0n3I9PlFUP0THsR8U")
    @Test fun passwordAssignment() = yes("password: hunter2!")
    @Test fun apiKeyAssignment() = yes("API_KEY = \"abc123def456\"")

    @Test fun codeMentioningPasswordIsNotFlagged() = no("val password = readLine()")
    @Test fun plainSentence() = no("Remember to rotate the password policy next week")
    @Test fun command() = no("git commit -m 'fix login'")
    @Test fun urlWithTokenParamIsNotFlagged() = no("https://example.com/cb?token=abc")
    @Test fun blank() = no("")
}
