package com.busmate.user.token;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.security.spec.X509EncodedKeySpec;
import java.util.Arrays;
import java.util.Base64;

/**
 * Reads the signing key pair that scripts/make-keys.sh writes, or makes a
 * throw-away pair for tests. Uses only the JDK.
 */
public final class SigningKeyLoader {

    public static final String PRIVATE_KEY_FILE = "jwt-private.pem";
    public static final String PUBLIC_KEY_FILE = "jwt-public.pem";

    private SigningKeyLoader() {
    }

    public static SigningKey fromPemFiles(Path dir) {
        Path privateFile = dir.resolve(PRIVATE_KEY_FILE);
        Path publicFile = dir.resolve(PUBLIC_KEY_FILE);
        if (!Files.isReadable(privateFile) || !Files.isReadable(publicFile)) {
            throw new IllegalStateException("JWT key files not found in " + dir.toAbsolutePath().normalize()
                    + ". Run scripts/make-keys.sh, or point JWT_KEY_DIR at the folder that holds "
                    + PRIVATE_KEY_FILE + " and " + PUBLIC_KEY_FILE + ".");
        }
        RSAPrivateKey privateKey;
        RSAPublicKey publicKey;
        try {
            KeyFactory factory = KeyFactory.getInstance("RSA");
            privateKey = (RSAPrivateKey) factory.generatePrivate(
                    new PKCS8EncodedKeySpec(decodePem(Files.readString(privateFile), "PRIVATE KEY")));
            publicKey = (RSAPublicKey) factory.generatePublic(
                    new X509EncodedKeySpec(decodePem(Files.readString(publicFile), "PUBLIC KEY")));
        } catch (IOException | GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalStateException("Cannot read the JWT keys in " + dir.toAbsolutePath().normalize()
                    + " (" + e.getClass().getSimpleName() + "). Expected an RSA key pair in PEM format,"
                    + " as written by scripts/make-keys.sh.", e);
        }
        if (!privateKey.getModulus().equals(publicKey.getModulus())) {
            throw new IllegalStateException(PUBLIC_KEY_FILE + " does not belong to " + PRIVATE_KEY_FILE
                    + ". Run scripts/make-keys.sh on an empty folder to make a new pair.");
        }
        return new SigningKey(publicKey, privateKey, thumbprint(publicKey));
    }

    public static SigningKey generateEphemeral() {
        try {
            KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
            generator.initialize(2048);
            KeyPair pair = generator.generateKeyPair();
            RSAPublicKey publicKey = (RSAPublicKey) pair.getPublic();
            return new SigningKey(publicKey, (RSAPrivateKey) pair.getPrivate(), thumbprint(publicKey));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Cannot generate a signing key", e);
        }
    }

    /** The key id: the SHA-256 thumbprint of the public key, as defined in RFC 7638. */
    public static String thumbprint(RSAPublicKey key) {
        String json = "{\"e\":\"" + base64Url(unsigned(key.getPublicExponent()))
                + "\",\"kty\":\"RSA\",\"n\":\"" + base64Url(unsigned(key.getModulus())) + "\"}";
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(json.getBytes(StandardCharsets.UTF_8));
            return base64Url(digest);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("SHA-256 is not available", e);
        }
    }

    private static byte[] decodePem(String pem, String label) {
        String begin = "-----BEGIN " + label + "-----";
        String end = "-----END " + label + "-----";
        int start = pem.indexOf(begin);
        int stop = pem.indexOf(end);
        if (start < 0 || stop < 0) {
            throw new IllegalArgumentException("not a PEM " + label);
        }
        String body = pem.substring(start + begin.length(), stop).replaceAll("\\s", "");
        return Base64.getDecoder().decode(body);
    }

    private static byte[] unsigned(BigInteger value) {
        byte[] bytes = value.toByteArray();
        if (bytes.length > 1 && bytes[0] == 0) {
            return Arrays.copyOfRange(bytes, 1, bytes.length);
        }
        return bytes;
    }

    private static String base64Url(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
