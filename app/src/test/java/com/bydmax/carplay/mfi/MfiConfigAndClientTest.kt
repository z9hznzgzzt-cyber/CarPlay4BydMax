package com.bydmax.carplay.mfi

import com.shilapi.xcertplay.mfi.MfiInvalidDataException
import org.bouncycastle.asn1.ASN1Integer
import org.bouncycastle.asn1.DERSequence
import org.bouncycastle.asn1.x500.X500Name
import org.bouncycastle.asn1.x509.AlgorithmIdentifier
import org.bouncycastle.asn1.x509.SubjectPublicKeyInfo
import org.bouncycastle.asn1.x509.Time
import org.bouncycastle.asn1.x509.V3TBSCertificateGenerator
import org.bouncycastle.asn1.x9.X9ObjectIdentifiers
import org.bouncycastle.jce.provider.BouncyCastleProvider
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.math.BigInteger
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.Security
import java.security.Signature
import java.security.cert.CertificateFactory
import java.security.spec.ECGenParameterSpec
import java.util.Date

class MfiConfigAndClientTest {
    @Test
    fun validatesLocalDocumentUris() {
        val valid = MfiConfig.LocalDocumentFiles(
            certificateUri = "content://com.android.externalstorage.documents/document/primary%3Acert.p7b",
            privateKeyUri = "content://com.android.externalstorage.documents/document/primary%3Akey.pk8",
        )
        assertTrue(valid.validate().isValid)

        assertFalse(MfiConfig.LocalDocumentFiles("", "content://host/key.pk8").validate().isValid)
        assertFalse(MfiConfig.LocalDocumentFiles("content://host/cert.p7b", "").validate().isValid)
        assertFalse(
            MfiConfig.LocalDocumentFiles("file:///sdcard/cert.p7b", "content://host/key.pk8").validate().isValid,
        )
        assertFalse(
            MfiConfig.LocalDocumentFiles("content://host/same", "content://host/same").validate().isValid,
        )
    }

    @Test
    fun validatesUsbCh341AndMatcher() {
        val defaultConfig = MfiConfig.UsbCh341()
        assertEquals("1a86:5512", defaultConfig.hexId)
        assertTrue(defaultConfig.validate().isValid)

        val matcher = RuntimeMfiProvider.ch341Matcher(defaultConfig)
        assertTrue(matcher.matches(0x1A86, 0x5512))
        assertFalse(matcher.matches(0x1A86, 0x7523))
        assertFalse(matcher.matches(0x05AC, 0x12A8))

        assertFalse(MfiConfig.UsbCh341(vendorId = 0, productId = 0x5512).validate().isValid)
        assertFalse(MfiConfig.UsbCh341(vendorId = 0x1A86, productId = 0x10000).validate().isValid)
    }

    @Test
    fun validatesLinuxI2cPaths() {
        assertTrue(MfiConfig.LinuxI2c("/dev/i2c-0").validate().isValid)
        assertTrue(MfiConfig.LinuxI2c("/dev/i2c-1").validate().isValid)
        assertTrue(MfiConfig.LinuxI2c("/dev/i2c-12").validate().isValid)

        assertFalse(MfiConfig.LinuxI2c("").validate().isValid)
        assertFalse(MfiConfig.LinuxI2c("/dev/i2c-").validate().isValid)
        assertFalse(MfiConfig.LinuxI2c("/dev/i2c-1/../null").validate().isValid)
        assertFalse(MfiConfig.LinuxI2c("/dev/ttyUSB0").validate().isValid)
    }

    @Test
    fun validatesRemoteMfiHttpsAndPrivateNetworkRules() {
        assertTrue(MfiConfig.RemoteHttp("https://mfi.example.com:8443", "tok-123").validate().isValid)
        assertTrue(MfiConfig.RemoteHttp("http://192.168.1.50:8080").validate().isValid)
        assertTrue(MfiConfig.RemoteHttp("http://10.0.0.12:8000").validate().isValid)
        assertTrue(MfiConfig.RemoteHttp("http://127.0.0.1:8000").validate().isValid)
        assertTrue(MfiConfig.RemoteHttp("http://localhost:8000").validate().isValid)
        assertTrue(MfiConfig.RemoteHttp("http://mfi-server.local:8080").validate().isValid)

        assertFalse(MfiConfig.RemoteHttp("").validate().isValid)
        assertFalse(MfiConfig.RemoteHttp("ftp://192.168.1.10").validate().isValid)
        assertFalse(MfiConfig.RemoteHttp("http://mfi.example.com").validate().isValid)
        assertFalse(MfiConfig.RemoteHttp("http://8.8.8.8:8080").validate().isValid)
        assertFalse(MfiConfig.RemoteHttp("https://mfi.example.com", "bad\ntoken").validate().isValid)
    }

    @Test
    fun localDocumentMfiClientLoadsAndSignsSyntheticEcP256Pair() {
        val pair = generateEcP256KeyPair()
        val certDer = buildSelfSignedX509Der(pair)
        val keyDer = pair.private.encoded

        val client = LocalDocumentMfiClient.load(
            certificateInput = ByteArrayInputStream(certDer),
            privateKeyInput = ByteArrayInputStream(keyDer),
        )

        assertEquals(3, client.protocolMajor())
        assertArrayEquals(certDer, client.readCertificate(certDer.size))

        val challenge = ByteArray(32) { (it * 7 + 3).toByte() }
        val rawSig = client.signChallenge(challenge)
        assertEquals(64, rawSig.size)

        // Verify the returned raw 64-byte (r || s) signature using the X.509 certificate public key.
        val cert = CertificateFactory.getInstance("X.509").generateCertificate(ByteArrayInputStream(certDer))
        val derSig = rawEcdsaToDer(rawSig)
        val valid = Signature.getInstance("NONEwithECDSA").run {
            initVerify(cert.publicKey)
            update(challenge)
            verify(derSig)
        }
        assertTrue(valid)
    }

    @Test
    fun localDocumentMfiClientRejectsMismatchedOrInvalidInputs() {
        val pairA = generateEcP256KeyPair()
        val pairB = generateEcP256KeyPair()
        val certA = buildSelfSignedX509Der(pairA)

        // Mismatched private key
        assertThrowsMfiInvalid {
            LocalDocumentMfiClient.fromBytes(certA, pairB.private.encoded)
        }
        // Empty documents
        assertThrowsMfiInvalid {
            LocalDocumentMfiClient.load(ByteArrayInputStream(ByteArray(0)), ByteArrayInputStream(pairA.private.encoded))
        }
        // Wrong challenge length for AuthV3 (expects 32 bytes)
        val client = LocalDocumentMfiClient.fromBytes(certA, pairA.private.encoded)
        assertThrowsMfiInvalid { client.signChallenge(ByteArray(16)) }
    }

    private fun generateEcP256KeyPair(): KeyPair {
        if (Security.getProvider("BC") == null) {
            Security.addProvider(BouncyCastleProvider())
        }
        return KeyPairGenerator.getInstance("EC").apply {
            initialize(ECGenParameterSpec("secp256r1"))
        }.generateKeyPair()
    }

    /** Generates a minimal DER-encoded self-signed X.509 v3 certificate in memory for tests only. */
    private fun buildSelfSignedX509Der(pair: KeyPair): ByteArray {
        val issuer = X500Name("CN=CarPlay4BydMax-Synthetic-Test")
        val now = System.currentTimeMillis()
        val sigAlg = AlgorithmIdentifier(X9ObjectIdentifiers.ecdsa_with_SHA256)
        val tbs = V3TBSCertificateGenerator().apply {
            setSerialNumber(ASN1Integer(BigInteger.valueOf(1L)))
            setIssuer(issuer)
            setSubject(issuer)
            setStartDate(Time(Date(now - 60_000L)))
            setEndDate(Time(Date(now + 86_400_000L)))
            setSignature(sigAlg)
            setSubjectPublicKeyInfo(SubjectPublicKeyInfo.getInstance(pair.public.encoded))
        }.generateTBSCertificate()

        val tbsDer = tbs.encoded
        val signatureBytes = Signature.getInstance("SHA256withECDSA").run {
            initSign(pair.private)
            update(tbsDer)
            sign()
        }
        return DERSequence(
            arrayOf(
                tbs,
                sigAlg,
                org.bouncycastle.asn1.DERBitString(signatureBytes),
            ),
        ).encoded
    }

    private fun rawEcdsaToDer(raw: ByteArray): ByteArray {
        val r = BigInteger(1, raw.copyOfRange(0, 32))
        val s = BigInteger(1, raw.copyOfRange(32, 64))
        return DERSequence(arrayOf(ASN1Integer(r), ASN1Integer(s))).encoded
    }

    private fun assertThrowsMfiInvalid(block: () -> Unit) {
        try {
            block()
            throw AssertionError("Expected MfiInvalidDataException")
        } catch (_: MfiInvalidDataException) {
            // Expected
        }
    }
}
