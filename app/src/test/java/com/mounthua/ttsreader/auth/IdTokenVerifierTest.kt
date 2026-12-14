package com.mounthua.ttsreader.auth

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPairGenerator
import java.security.Signature
import java.security.interfaces.RSAPublicKey
import java.util.Base64

class IdTokenVerifierTest {
    private fun encode(bytes: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)

    @Test fun verifySignatureAndClaims() {
        val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val key = pair.public as RSAPublicKey
        val keys = JSONArray().put(JSONObject().put("kid", "test").put("kty", "RSA")
            .put("n", encode(key.modulus.toByteArray())).put("e", encode(key.publicExponent.toByteArray())))
        val claims = JSONObject().put("iss", "https://auth.openai.com").put("sub", "user")
            .put("aud", "client").put("nonce", "nonce").put("exp", System.currentTimeMillis() / 1000 + 600)
        fun sign(): String {
            val header = encode("""{"alg":"RS256","kid":"test"}""".toByteArray())
            val input = header + "." + encode(claims.toString().toByteArray())
            val signer = Signature.getInstance("SHA256withRSA")
            signer.initSign(pair.private)
            signer.update(input.toByteArray())
            return input + "." + encode(signer.sign())
        }
        fun verify(token: String) = IdTokenVerifier.verify(token, keys, "client", "nonce")
        val valid = sign()
        assertEquals("user", verify(valid).getString("sub"))
        val fake = valid.substringBeforeLast('.') + "." + encode(ByteArray(256))
        assertTrue(runCatching { verify(fake) }.isFailure)
        for ((field, value) in mapOf("iss" to "other", "aud" to "other", "nonce" to "other", "exp" to 0, "sub" to "")) {
            val saved = claims.get(field)
            claims.put(field, value)
            val invalid = sign()
            assertTrue(field, runCatching { verify(invalid) }.isFailure)
            claims.put(field, saved)
        }
    }
}
