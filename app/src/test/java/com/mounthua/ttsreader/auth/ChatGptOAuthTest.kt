package com.mounthua.ttsreader.auth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChatGptOAuthTest {
    @Test fun registrationRequiresIssuedId() {
        val dynamic = ChatGptOAuthManager.DYNAMIC_CLIENT_ID
        assertEquals("issued", ChatGptOAuthManager.resolveClientId(dynamic, "issued"))
        assertTrue(runCatching { ChatGptOAuthManager.resolveClientId(dynamic, null) }.isFailure)
    }

    @Test fun returningClientCannotChangeRegistration() {
        assertEquals("saved", ChatGptOAuthManager.resolveClientId("saved", null))
        assertTrue(runCatching { ChatGptOAuthManager.resolveClientId("saved", "other") }.isFailure)
    }

    @Test fun directAccessMustBeRequestedAndGranted() {
        ChatGptOAuthManager.requirePlanAccess(ChatGptOAuthManager.PLAN_USAGE_SCOPES)
        assertTrue(runCatching { ChatGptOAuthManager.requirePlanAccess("openid resource.invoke") }.isFailure)
    }
}
