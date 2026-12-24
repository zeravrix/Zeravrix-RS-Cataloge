package org.zeravrix.cataloge.rs.site.ar

import at.favre.lib.hkdf.HKDF
import com.iwebpp.crypto.TweetNaclFast
import org.json.JSONObject
import java.math.BigInteger
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPublicKeySpec
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

// Dilar v17 interoperability, see Keiyoushi extensions-source 80bf780, ar/dilar.
// A fresh client key is used only for the response to a server-approved free chapter.
internal class DilarSession {
    private val keys = KeyPairGenerator.getInstance("EC").apply {
        initialize(ECGenParameterSpec("secp256r1"))
    }.generateKeyPair()
    private val client = keys.public as ECPublicKey
    private val raw = byteArrayOf(4) + coordinate(client.w.affineX) + coordinate(client.w.affineY)
    val publicKey: String = encode(raw)

    fun read(response: JSONObject, grant: String): Pair<String, JSONObject> {
        require(response.getInt("v") == 17)
        val epoch = response.getLong("e")
        val peer = response.bytes("epk")
        require(peer.size == 65 && peer[0] == 4.toByte())
        val point = ECPoint(BigInteger(1, peer.copyOfRange(1, 33)), BigInteger(1, peer.copyOfRange(33, 65)))
        val server = KeyFactory.getInstance("EC").generatePublic(ECPublicKeySpec(point, client.params))
        val shared = KeyAgreement.getInstance("ECDH").run {
            init(keys.private)
            doPhase(server, true)
            generateSecret()
        }
        val iv = response.bytes("iv")
        val salt = Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(peer + raw, "HmacSHA256"))
            doFinal(frame(iv))
        }
        val label = "dilar.response.ecies.v17"
        val digest = MessageDigest.getInstance("SHA-256")
        for (field in listOf(label.toByteArray(), "17".toByteArray(), epoch.toString().toByteArray(), peer, iv)) {
            digest.update(frame(field))
        }
        val info = "$label|$epoch|${encode(digest.digest())}".toByteArray()
        val hkdf = HKDF.fromHmacSha256()
        val material = hkdf.extractAndExpand(salt, shared, info, 56)
        val tag = response.bytes("tag")
        require(tag.size == 16)
        val box = TweetNaclFast.SecretBox(material.copyOfRange(0, 32))
        val message = box.open(tag + response.bytes("ct"), material.copyOfRange(32, 56))
            ?: throw java.security.GeneralSecurityException("Dilar response authentication failed")
        val release = JSONObject(String(message, Charsets.UTF_8))
        val media = release.getString("media_token")
        require(media.isNotBlank())
        val assets = release.getJSONObject("assets_enc")
        val context = "dilar.media.payload.v1|${assets.getLong("e")}".toByteArray()
        val key = hkdf.extractAndExpand(assets.bytes("s"), "$grant|$media".toByteArray(), context, 32)
        val payload = Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), GCMParameterSpec(128, assets.bytes("iv")))
            val auth = assets.bytes("tag")
            require(auth.size == 16)
            doFinal(assets.bytes("ct") + auth)
        }
        return media to JSONObject(String(payload, Charsets.UTF_8))
    }

    private fun JSONObject.bytes(name: String) = Base64.getUrlDecoder().decode(getString(name))
    private fun encode(bytes: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes)
    private fun frame(bytes: ByteArray): ByteArray {
        require(bytes.size <= 65535)
        return byteArrayOf((bytes.size ushr 8).toByte(), bytes.size.toByte()) + bytes
    }
    private fun coordinate(value: BigInteger): ByteArray = (ByteArray(32) + value.toByteArray()).takeLast(32).toByteArray()
}
