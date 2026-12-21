package com.multihost.manager

import com.multihost.manager.domain.usecase.AccountValidator
import com.multihost.manager.domain.usecase.AccountValidator.Field
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AccountValidatorTest {

    private fun validate(
        hostname: String = "ftpupload.net",
        port: String = "21",
        password: String = "secret",
        root: String = "/htdocs",
        required: Boolean = true,
    ) = AccountValidator.validate("Site", hostname, port, "user", password, root, required)

    @Test fun validInputHasNoErrors() = assertTrue(validate().isEmpty())

    @Test fun rejectsUrlsAndSpacesAsHost() {
        assertFalse(AccountValidator.isValidHost("ftp://example.com"))
        assertFalse(AccountValidator.isValidHost("example .com"))
        assertFalse(AccountValidator.isValidHost("example..com"))
        assertFalse(AccountValidator.isValidHost(""))
        assertTrue(AccountValidator.isValidHost("192.168.1.10"))
    }

    @Test fun rejectsBadPorts() {
        listOf("0", "65536", "abc", "").forEach { assertTrue(Field.PORT in validate(port = it)) }
    }

    @Test fun passwordOptionalOnlyWhenNotRequired() {
        assertTrue(Field.PASSWORD in validate(password = ""))
        assertTrue(validate(password = "", required = false).isEmpty())
    }

    @Test fun rejectsCommandInjectionAndTraversal() {
        assertTrue(Field.PASSWORD in validate(password = "a\r\nDELE x"))
        assertTrue(Field.ROOT in validate(root = "/htdocs/../etc"))
    }

    @Test fun normalizesDirectories() {
        assertEquals("/", AccountValidator.normalizeDirectory(""))
        assertEquals("/htdocs/site", AccountValidator.normalizeDirectory(" htdocs//./site/ "))
    }
}
