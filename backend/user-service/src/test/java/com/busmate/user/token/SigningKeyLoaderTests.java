package com.busmate.user.token;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.security.spec.RSAPublicKeySpec;
import java.util.Base64;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class SigningKeyLoaderTests {

    /** The example key and its thumbprint from RFC 7638, section 3.1. */
    private static final String RFC_MODULUS = "0vx7agoebGcQSuuPiLJXZptN9nndrQmbXEps2aiAFbWhM78LhWx4cbbfAAtVT86zwu1RK7aPFFxuhDR1L6tSoc_BJECPebWKRXjBZCiFV4n3oknjhMstn64tZ_2W-5JsGY4Hc5n9yBXArwl93lqt7_RN5w6Cf0h4QyQ5v-65YGjQR0_FDW2QvzqY368QQMicAtaSqzs8KJZgnYb9c7d0zgdAZHzu6qMQvRL5hajrn1n91CbOpbISD08qNLyrdkt-bFTWhAI4vMQFh6WeZu0fM4lFd2NcRwr3XPksINHaQ-G_xBniIqbw0Ls1jF44-csFCur-kEgU8awapJzKnqDKgw";
    private static final String RFC_THUMBPRINT = "NzbLsXh8uDCcd-6MNwXF4W_7noWXFZAfHkxZsRGC9Xs";

    @TempDir
    Path dir;

    private static KeyPair newPair() throws GeneralSecurityException {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        return generator.generateKeyPair();
    }

    private static void writePem(Path file, String label, byte[] der) throws IOException {
        String body = Base64.getMimeEncoder(64, "\n".getBytes()).encodeToString(der);
        Files.writeString(file, "-----BEGIN " + label + "-----\n" + body + "\n-----END " + label + "-----\n");
    }

    @Test
    void thumbprintMatchesTheExampleInRfc7638() throws Exception {
        BigInteger modulus = new BigInteger(1, Base64.getUrlDecoder().decode(RFC_MODULUS));
        RSAPublicKey key = (RSAPublicKey) KeyFactory.getInstance("RSA")
                .generatePublic(new RSAPublicKeySpec(modulus, BigInteger.valueOf(65537)));

        assertThat(SigningKeyLoader.thumbprint(key)).isEqualTo(RFC_THUMBPRINT);
    }

    @Test
    void ephemeralKeyIs2048BitsAndItsIdIsTheThumbprint() {
        SigningKey key = SigningKeyLoader.generateEphemeral();

        assertThat(key.publicKey().getModulus().bitLength()).isEqualTo(2048);
        assertThat(key.privateKey().getModulus()).isEqualTo(key.publicKey().getModulus());
        assertThat(key.keyId()).isEqualTo(SigningKeyLoader.thumbprint(key.publicKey()));
    }

    @Test
    void loadsTheKeyPairFromPemFiles() throws Exception {
        KeyPair pair = newPair();
        writePem(dir.resolve("jwt-private.pem"), "PRIVATE KEY", pair.getPrivate().getEncoded());
        writePem(dir.resolve("jwt-public.pem"), "PUBLIC KEY", pair.getPublic().getEncoded());

        SigningKey key = SigningKeyLoader.fromPemFiles(dir);

        assertThat(key.publicKey()).isEqualTo(pair.getPublic());
        assertThat(key.keyId()).isEqualTo(SigningKeyLoader.thumbprint((RSAPublicKey) pair.getPublic()));
    }

    @Test
    void missingFilesGiveAMessageThatNamesTheScript() {
        assertThatThrownBy(() -> SigningKeyLoader.fromPemFiles(dir))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("scripts/make-keys.sh");
    }

    @Test
    void aPublicKeyFromAnotherPairIsRejected() throws Exception {
        writePem(dir.resolve("jwt-private.pem"), "PRIVATE KEY", newPair().getPrivate().getEncoded());
        writePem(dir.resolve("jwt-public.pem"), "PUBLIC KEY", newPair().getPublic().getEncoded());

        assertThatThrownBy(() -> SigningKeyLoader.fromPemFiles(dir))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("does not belong");
    }

    @Test
    void textThatIsNotAKeyIsRejected() throws Exception {
        Files.writeString(dir.resolve("jwt-private.pem"), "not a key");
        Files.writeString(dir.resolve("jwt-public.pem"), "not a key");

        assertThatThrownBy(() -> SigningKeyLoader.fromPemFiles(dir))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PEM format");
    }

    @Test
    void toStringDoesNotShowKeyMaterial() {
        SigningKey key = SigningKeyLoader.generateEphemeral();

        assertThat(key.toString()).isEqualTo("SigningKey[keyId=" + key.keyId() + "]");
    }
}
