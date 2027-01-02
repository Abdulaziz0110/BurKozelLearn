package uz.burkozel.online

import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.PrivateKey
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/** AES-GCM with the direction inside the seal, so a message can not be returned to its sender. */
internal object Aes {
    private val RANDOM = SecureRandom()

    fun seal(key: SecretKeySpec, plain: ByteArray, toHost: Boolean): ByteArray {
        val iv = ByteArray(12).also { RANDOM.nextBytes(it) }
        val c = Cipher.getInstance("AES/GCM/NoPadding")
        c.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        c.updateAAD(byteArrayOf(if (toHost) 1 else 2))
        return iv + c.doFinal(plain)
    }

    /** Null for a message that is foreign or damaged. */
    fun open(key: SecretKeySpec, sealed: ByteArray, toHost: Boolean): ByteArray? {
        if (sealed.size < 28) return null
        return try {
            val c = Cipher.getInstance("AES/GCM/NoPadding")
            c.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, sealed, 0, 12))
            c.updateAAD(byteArrayOf(if (toHost) 1 else 2))
            c.doFinal(sealed, 12, sealed.size - 12)
        } catch (e: GeneralSecurityException) {
            null
        }
    }
}

/**
 * Keys of one phone in one game. Everybody at the table knows the room code, so what the host tells one guest
 * is also closed with a key only these two have: nobody can look into the cards of another guest.
 */
internal class PairKeys private constructor(private val secret: PrivateKey, val pub: ByteArray) {
    fun encoded(): ByteArray = secret.encoded

    /** Null when the other key is damaged. */
    fun with(other: ByteArray): SecretKeySpec? = try {
        val a = KeyAgreement.getInstance("ECDH")
        a.init(secret)
        a.doPhase(KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(other)), true)
        SecretKeySpec(MessageDigest.getInstance("SHA-256").apply { update("burkozel pair ".toByteArray()) }.digest(a.generateSecret()), "AES")
    } catch (e: GeneralSecurityException) {
        null
    }

    companion object {
        fun new(): PairKeys {
            val g = KeyPairGenerator.getInstance("EC")
            g.initialize(ECGenParameterSpec("secp256r1"))
            val k = g.generateKeyPair()
            return PairKeys(k.private, k.public.encoded)
        }

        fun of(secret: ByteArray, pub: ByteArray): PairKeys = PairKeys(KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(secret)), pub)
    }
}

/** Everything that follows from the room code: where the players meet and how they hide their messages from the relay. */
class Room(val code: String) {
    private val secret: ByteArray = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        .generateSecret(PBEKeySpec(code.toCharArray(), "burkozel-internet-1".toByteArray(), ROUNDS, 384)).encoded

    private val key = SecretKeySpec(secret, 0, 32, "AES")

    /** Name of the meeting place: says nothing about the code. */
    val place = secret.copyOfRange(32, 48).joinToString("") { "%02x".format(it) }

    /** Topic the given side listens to. */
    fun topic(host: Boolean): String = "bkz1/$place/" + if (host) "h" else "g"

    fun seal(plain: ByteArray, toHost: Boolean): ByteArray = Aes.seal(key, plain, toHost)

    fun open(sealed: ByteArray, toHost: Boolean): ByteArray? = Aes.open(key, sealed, toHost)

    companion object {
        const val DIGITS = 6
        private const val ROUNDS = 20_000
        private val RANDOM = SecureRandom()

        fun newCode(): String = List(DIGITS) { if (it == 0) 1 + RANDOM.nextInt(9) else RANDOM.nextInt(10) }.joinToString("")

        fun isCode(s: String): Boolean = s.length == DIGITS && s.all { it in '0'..'9' }

        /** Finds a code inside a pasted message. */
        fun findCode(text: String): String? = Regex("(?<!\\d)(\\d{3})[ \\u00a0-]?(\\d{3})(?!\\d)").find(text)?.let { it.groupValues[1] + it.groupValues[2] }
    }
}

/**
 * A deck nobody can choose. The host fixes his seed first and shows only its hash, then every guest adds his own seed.
 * After the round the host shows the seeds and the phones of the guests check the whole round.
 */
object FairDeck {
    const val SEED = 16
    private val RANDOM = SecureRandom()

    fun newSeed(): ByteArray = ByteArray(SEED).also { RANDOM.nextBytes(it) }

    fun commit(hostSeed: ByteArray, game: Int, round: Int): ByteArray = sha("commit", hostSeed, game, round)

    fun deck(hostSeed: ByteArray, guestSeed: ByteArray, game: Int, round: Int, size: Int = 36): IntArray {
        val key = sha("deck", hostSeed + guestSeed, game, round)
        var block = ByteArray(0)
        var at = 0
        var counter = 0
        fun byte(): Int {
            if (at >= block.size) {
                block = sha("block", key, counter++, 0)
                at = 0
            }
            return block[at++].toInt() and 255
        }
        val deck = IntArray(size) { it }
        for (i in size - 1 downTo 1) {
            // values above the last full multiple are thrown away, so every order is equally likely
            val limit = 256 - 256 % (i + 1)
            var v = byte()
            while (v >= limit) v = byte()
            val j = v % (i + 1)
            val t = deck[i]
            deck[i] = deck[j]
            deck[j] = t
        }
        return deck
    }

    private fun sha(kind: String, data: ByteArray, a: Int, b: Int): ByteArray {
        val d = MessageDigest.getInstance("SHA-256")
        d.update("burkozel $kind $a $b ".toByteArray())
        return d.digest(data)
    }
}
