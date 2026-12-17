package com.amz.messenger.data

import org.junit.Assert.assertEquals
import org.junit.Test

class AuthUsernameMappingTest {
    @Test
    fun signupAndLoginUseTheSameCanonicalSyntheticEmailDomain() {
        assertEquals("ali@users.amz.chat", syntheticEmail("ali"))
        assertEquals("ali@users.amz.chat", syntheticEmail("ALI"))
    }
}
