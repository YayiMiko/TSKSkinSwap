package io.github.yayimiko.tskskinswap.updater;

import android.content.Context;

import java.math.BigInteger;
import java.security.KeyPairGenerator;
import java.security.KeyStore;
import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.Calendar;
import java.util.Date;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;

final class SigningKey {
    private static final String ALIAS = "tskskinswap-game-signing-v1";
    final PrivateKey privateKey;
    final X509Certificate certificate;

    private SigningKey(PrivateKey privateKey, X509Certificate certificate) {
        this.privateKey = privateKey;
        this.certificate = certificate;
    }

    static SigningKey obtain(Context context) throws Exception {
        KeyStore store = KeyStore.getInstance("AndroidKeyStore");
        store.load(null);
        if (!store.containsAlias(ALIAS)) {
            Calendar expiry = Calendar.getInstance();
            expiry.add(Calendar.YEAR, 30);
            KeyPairGenerator generator = KeyPairGenerator.getInstance(
                    KeyProperties.KEY_ALGORITHM_RSA, "AndroidKeyStore");
            generator.initialize(new KeyGenParameterSpec.Builder(
                    ALIAS, KeyProperties.PURPOSE_SIGN | KeyProperties.PURPOSE_VERIFY)
                    .setKeySize(2048)
                    .setDigests(KeyProperties.DIGEST_SHA256, KeyProperties.DIGEST_SHA512)
                    .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                    .setCertificateSubject(new javax.security.auth.x500.X500Principal(
                            "CN=TSK Skin Swap local updater"))
                    .setCertificateSerialNumber(new BigInteger("54534b01", 16))
                    .setCertificateNotBefore(new Date(System.currentTimeMillis() - 86_400_000L))
                    .setCertificateNotAfter(expiry.getTime())
                    .build());
            generator.generateKeyPair();
            store.load(null);
        }
        PrivateKey key = (PrivateKey) store.getKey(ALIAS, null);
        X509Certificate certificate = (X509Certificate) store.getCertificate(ALIAS);
        if (key == null || certificate == null) {
            throw new IllegalStateException("无法读取本机签名密钥");
        }
        return new SigningKey(key, certificate);
    }

    String digest() throws Exception {
        return ApkInspector.sha256(certificate.getEncoded());
    }
}
