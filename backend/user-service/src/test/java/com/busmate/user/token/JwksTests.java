package com.busmate.user.token;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigInteger;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.Test;

class JwksTests {

    private final SigningKey key = newKey("kid-1");

    @Test
    void thereIsOnePublicKeyWithTheContractFields() {
        Jwks jwks = Jwks.of(key);

        assertEquals(1, jwks.keys().size());
        Jwks.Jwk jwk = jwks.keys().get(0);
        assertEquals("RSA", jwk.kty());
        assertEquals("kid-1", jwk.kid());
        assertEquals("RS256", jwk.alg());
        assertEquals("sig", jwk.use());
    }

    @Test
    void theNumbersHaveNoPaddingAndNoSignByte() {
        Jwks.Jwk jwk = Jwks.of(key).keys().get(0);

        assertFalse(jwk.n().contains("="));
        assertFalse(jwk.e().contains("="));
        byte[] modulus = Base64.getUrlDecoder().decode(jwk.n());
        // 2048 bits are 256 bytes. BigInteger.toByteArray would give 257, with a leading zero.
        assertEquals(256, modulus.length);
        assertTrue((modulus[0] & 0x80) != 0);
        assertEquals("AQAB", jwk.e());
    }

    @Test
    void theModulusAndTheExponentRebuildTheSamePublicKey() throws Exception {
        Jwks.Jwk jwk = Jwks.of(key).keys().get(0);

        RSAPublicKey rebuilt = rebuild(jwk);

        assertEquals(key.publicKey().getModulus(), rebuilt.getModulus());
        assertEquals(key.publicKey().getPublicExponent(), rebuilt.getPublicExponent());
    }

    @Test
    void aSignatureMadeWithThePrivateKeyVerifiesWithThePublishedKey() throws Exception {
        byte[] data = "header.payload".getBytes();
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(key.privateKey());
        signer.update(data);
        byte[] signature = signer.sign();

        Signature verifier = Signature.getInstance("SHA256withRSA");
        verifier.initVerify(rebuild(Jwks.of(key).keys().get(0)));
        verifier.update(data);

        assertTrue(verifier.verify(signature));
    }

    @Test
    void aKeyThatIsNotTheSigningKeyDoesNotVerify() throws Exception {
        Signature signer = Signature.getInstance("SHA256withRSA");
        signer.initSign(newKey("other").privateKey());
        signer.update("header.payload".getBytes());
        byte[] signature = signer.sign();

        Signature verifier = Signature.getInstance("SHA256withRSA");
        verifier.initVerify(rebuild(Jwks.of(key).keys().get(0)));
        verifier.update("header.payload".getBytes());

        assertFalse(verifier.verify(signature));
    }

    @Test
    void aPublishedKeyHasNoMemberForAnyPrivatePart() {
        List<String> members = Arrays.stream(Jwks.Jwk.class.getRecordComponents())
                .map(component -> component.getName())
                .toList();

        assertEquals(List.of("kty", "kid", "alg", "use", "n", "e"), members);
    }

    @Test
    void numbersAreEncodedWithoutTheSignByte() {
        assertEquals("AQAB", Jwks.base64UrlUnsigned(BigInteger.valueOf(65537)));
        assertEquals("gA", Jwks.base64UrlUnsigned(BigInteger.valueOf(128)));
        assertEquals("_w", Jwks.base64UrlUnsigned(BigInteger.valueOf(255)));
        assertEquals("AQ", Jwks.base64UrlUnsigned(BigInteger.ONE));
    }

    private static RSAPublicKey rebuild(Jwks.Jwk jwk) throws Exception {
        BigInteger modulus = new BigInteger(1, Base64.getUrlDecoder().decode(jwk.n()));
        BigInteger exponent = new BigInteger(1, Base64.getUrlDecoder().decode(jwk.e()));
        return (RSAPublicKey) KeyFactory.getInstance("RSA").generatePublic(new RSAPublicKeySpec(modulus, exponent));
    }

    private static SigningKey newKey(String keyId) {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair pair = generator.generateKeyPair();
            return new SigningKey((RSAPublicKey) pair.getPublic(), (RSAPrivateKey) pair.getPrivate(), keyId);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
