package com.busmate.user.token;

import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;

/**
 * The RSA key pair that signs access tokens, with its key id (the "kid").
 * toString is overridden so that a stray log line can never print the private key.
 */
public record SigningKey(RSAPublicKey publicKey, RSAPrivateKey privateKey, String keyId) {

    @Override
    public String toString() {
        return "SigningKey[keyId=" + keyId + "]";
    }
}
