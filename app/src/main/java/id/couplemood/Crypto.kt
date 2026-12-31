package id.couplemood

import com.google.crypto.tink.*
import com.google.crypto.tink.hybrid.HybridConfig
import com.google.crypto.tink.signature.SignatureConfig
import java.io.ByteArrayOutputStream
import java.util.Base64
import java.util.UUID
import org.json.JSONObject

internal fun obj(vararg values: Pair<String, Any>): JSONObject =
    JSONObject().apply { values.forEach { put(it.first, it.second) } }

internal fun uid() = UUID.randomUUID().toString()

internal fun enc(b: ByteArray) = Base64.getUrlEncoder().withoutPadding().encodeToString(b)

internal fun dec(s: String) = Base64.getUrlDecoder().decode(s)

internal fun JSONObject.str(k: String) = optString(k, "")

/** Uses Tink primitives. Serialized private keysets are encrypted at the Room storage boundary. */
@Suppress("DEPRECATION")
object Crypto {
    init {
        HybridConfig.register()
        SignatureConfig.register()
    }

    private val context = "couple-mood/v1".toByteArray()

    private fun bytes(k: KeysetHandle): ByteArray =
        ByteArrayOutputStream()
            .also { CleartextKeysetHandle.write(k, BinaryKeysetWriter.withOutputStream(it)) }
            .toByteArray()

    private fun key(s: String) = CleartextKeysetHandle.read(BinaryKeysetReader.withBytes(dec(s)))

    fun identity(): JSONObject {
        val encryption =
            KeysetHandle.generateNew(
                KeyTemplates.get("DHKEM_X25519_HKDF_SHA256_HKDF_SHA256_AES_256_GCM")
            )
        val signing = KeysetHandle.generateNew(KeyTemplates.get("ECDSA_P256"))
        return obj(
            "id" to uid(),
            "enc" to enc(bytes(encryption.publicKeysetHandle)),
            "sig" to enc(bytes(signing.publicKeysetHandle)),
            "privateEnc" to enc(bytes(encryption)),
            "privateSig" to enc(bytes(signing)),
        )
    }

    fun public(identity: JSONObject) =
        obj(
            "id" to identity.getString("id"),
            "enc" to identity.getString("enc"),
            "sig" to identity.getString("sig"),
            "fid" to identity.getString("fid"),
        )

    fun seal(identity: JSONObject, peer: JSONObject, body: JSONObject): String {
        val bytes = body.toString().toByteArray(Charsets.UTF_8)
        val signature =
            key(identity.getString("privateSig"))
                .getPrimitive(PublicKeySign::class.java)
                .sign(bytes)
        val wrapped =
            obj("body" to enc(bytes), "signature" to enc(signature))
                .toString()
                .toByteArray(Charsets.UTF_8)
        val payload =
            enc(
                key(peer.getString("enc"))
                    .getPrimitive(HybridEncrypt::class.java)
                    .encrypt(wrapped, context)
            )
        require(payload.length + 9 <= 4096) { "Pesan melebihi batas pengiriman" }
        return payload
    }

    fun open(identity: JSONObject, payload: String): Pair<JSONObject, JSONObject> {
        require(payload.length <= 4087)
        val plain =
            key(identity.getString("privateEnc"))
                .getPrimitive(HybridDecrypt::class.java)
                .decrypt(dec(payload), context)
        val wrapper = JSONObject(String(plain, Charsets.UTF_8))
        return JSONObject(String(dec(wrapper.getString("body")), Charsets.UTF_8)) to wrapper
    }

    fun validatePublic(peer: JSONObject) {
        require(peer.str("id").isNotBlank() && peer.str("fid").isNotBlank())
        KeysetHandle.readNoSecret(dec(peer.getString("enc")))
            .getPrimitive(HybridEncrypt::class.java)
        KeysetHandle.readNoSecret(dec(peer.getString("sig")))
            .getPrimitive(PublicKeyVerify::class.java)
    }

    fun verify(peer: JSONObject, wrapper: JSONObject) {
        key(peer.getString("sig"))
            .getPrimitive(PublicKeyVerify::class.java)
            .verify(dec(wrapper.getString("signature")), dec(wrapper.getString("body")))
    }
}
