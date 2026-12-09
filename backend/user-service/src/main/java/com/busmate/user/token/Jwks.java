package com.busmate.user.token;

import java.math.BigInteger;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

/**
 * The public keys that verify access tokens, as a JSON Web Key Set (RFC 7517), for
 * GET /api/v1/auth/jwks.json (docs/api/user-service.md, section 4). Only public data
 * is in here: the Jwk record has no member for any private part of a key.
 */
public record Jwks(List<Jwk> keys) {

    /** One RSA public key: kty, kid, alg, use, and the modulus n and the exponent e in base64url. */
    public record Jwk(String kty, String kid, String alg, String use, String n, String e) {
    }

    public static Jwks of(SigningKey key) {
        Jwk jwk = new Jwk("RSA", key.keyId(), "RS256", "sig",
                base64UrlUnsigned(key.publicKey().getModulus()),
                base64UrlUnsigned(key.publicKey().getPublicExponent()));
        return new Jwks(List.of(jwk));
    }

    /**
     * The big-endian bytes of a positive number, without the sign byte that BigInteger
     * adds and without padding, as RFC 7518 (section 6.3.1) asks.
     */
    static String base64UrlUnsigned(BigInteger value) {
        byte[] bytes = value.toByteArray();
        int start = bytes.length > 1 && bytes[0] == 0 ? 1 : 0;
        return Base64.getUrlEncoder().withoutPadding().encodeToString(Arrays.copyOfRange(bytes, start, bytes.length));
    }
}
