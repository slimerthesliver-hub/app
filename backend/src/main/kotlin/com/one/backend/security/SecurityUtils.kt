package com.one.backend.security

import com.auth0.jwt.JWT
import com.auth0.jwt.JWTVerifier
import com.auth0.jwt.algorithms.Algorithm
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import java.util.Date
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Hash seguro de senha usando PBKDF2WithHmacSHA256 com salt aleatório e comparação em tempo constante.
 */
object PasswordHasher {
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16
    private val secureRandom = SecureRandom()

    fun hash(password: String): String {
        val salt = ByteArray(SALT_BYTES).also { secureRandom.nextBytes(it) }
        val derived = derive(password.toCharArray(), salt, ITERATIONS)
        val saltB64 = Base64.getEncoder().encodeToString(salt)
        val hashB64 = Base64.getEncoder().encodeToString(derived)
        return "pbkdf2_sha256$$ITERATIONS$$saltB64$$hashB64"
    }

    fun verify(password: String, storedHash: String): Boolean {
        val parts = storedHash.split("$")
        if (parts.size != 4 || parts[0] != "pbkdf2_sha256") return false
        val iterations = parts[1].toIntOrNull() ?: return false
        val salt = runCatching { Base64.getDecoder().decode(parts[2]) }.getOrNull() ?: return false
        val expected = runCatching { Base64.getDecoder().decode(parts[3]) }.getOrNull() ?: return false
        val actual = derive(password.toCharArray(), salt, iterations)
        return MessageDigest.isEqual(expected, actual)
    }

    private fun derive(password: CharArray, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(password, salt, iterations, KEY_LENGTH_BITS)
        val factory = SecretKeyFactory.getInstance(ALGORITHM)
        return factory.generateSecret(spec).encoded
    }
}

data class JwtConfig(
    val secret: String,
    val issuer: String,
    val audience: String,
    val accessTokenTtlSeconds: Long = 3_600L,
    val refreshTokenTtlSeconds: Long = 30L * 24L * 3_600L,
)

class TokenService(
    private val config: JwtConfig,
    private val clockSeconds: () -> Long = { System.currentTimeMillis() / 1_000L },
) {
    private val algorithm = Algorithm.HMAC256(config.secret)
    private val secureRandom = SecureRandom()

    val verifier: JWTVerifier = JWT.require(algorithm)
        .withIssuer(config.issuer)
        .withAudience(config.audience)
        .build()

    fun issueAccessToken(userId: String, email: String): Pair<String, Long> {
        val nowSeconds = clockSeconds()
        val expiresAtSeconds = nowSeconds + config.accessTokenTtlSeconds
        val token = JWT.create()
            .withIssuer(config.issuer)
            .withAudience(config.audience)
            .withSubject(userId)
            .withClaim("email", email)
            .withIssuedAt(Date(nowSeconds * 1_000L))
            .withExpiresAt(Date(expiresAtSeconds * 1_000L))
            .sign(algorithm)
        return token to expiresAtSeconds
    }

    fun generateOpaqueRefreshToken(): String {
        val bytes = ByteArray(32).also { secureRandom.nextBytes(it) }
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    }

    fun refreshTokenExpiresAtEpochSeconds(): Long = clockSeconds() + config.refreshTokenTtlSeconds

    fun hashRefreshToken(rawToken: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(rawToken.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
