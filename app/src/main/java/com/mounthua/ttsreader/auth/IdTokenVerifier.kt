package com.mounthua.ttsreader.auth

import org.json.JSONArray
import org.json.JSONObject
import java.math.BigInteger
import java.security.KeyFactory
import java.security.Signature
import java.security.spec.RSAPublicKeySpec
import java.util.Base64

internal object IdTokenVerifier {
    private val decoder = Base64.getUrlDecoder()

    fun verify(token: String, keys: JSONArray, clientId: String, nonce: String?): JSONObject {
        val parts = token.split('.')
        require(parts.size == 3)
        val header = JSONObject(String(decoder.decode(parts[0]), Charsets.UTF_8))
        require(header.getString("alg") == "RS256" && !header.has("crit"))
        val kid = header.getString("kid")
        require(kid.isNotBlank())
        val jwk = (0 until keys.length()).map { keys.getJSONObject(it) }
            .single { it.optString("kid") == kid }
        require(jwk.getString("kty") == "RSA" && jwk.optString("use", "sig") == "sig")
        require(jwk.optString("alg", "RS256") == "RS256")
        fun number(field: String) = BigInteger(1, decoder.decode(jwk.getString(field)))
        val spec = RSAPublicKeySpec(number("n"), number("e"))
        require(spec.modulus.bitLength() >= 2048)
        val signature = Signature.getInstance("SHA256withRSA")
        signature.initVerify(KeyFactory.getInstance("RSA").generatePublic(spec))
        signature.update((parts[0] + "." + parts[1]).toByteArray(Charsets.US_ASCII))
        require(signature.verify(decoder.decode(parts[2])))

        val claims = JSONObject(String(decoder.decode(parts[1]), Charsets.UTF_8))
        require(claims.getString("iss") == "https://auth.openai.com")
        val aud = claims.get("aud")
        val audiences = if (aud is JSONArray) List(aud.length()) { aud.getString(it) } else listOf(aud)
        require(clientId in audiences)
        if (audiences.size > 1 || claims.has("azp")) require(claims.getString("azp") == clientId)
        val now = System.currentTimeMillis() / 1000
        require(claims.getLong("exp") > now)
        if (claims.has("nbf")) require(claims.getLong("nbf") <= now)
        if (nonce != null) require(claims.getString("nonce") == nonce)
        require((claims.get("sub") as? String)?.isNotBlank() == true)
        return claims
    }
}
