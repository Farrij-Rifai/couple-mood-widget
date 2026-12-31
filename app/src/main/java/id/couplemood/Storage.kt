package id.couplemood

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import androidx.room.*
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

@Entity(tableName = "snapshots")
data class Snapshot(@PrimaryKey val id: Int, val encrypted: String)

@Dao
interface SnapshotDao {
    @Query("SELECT * FROM snapshots WHERE id=:id") fun read(id: Int): Snapshot?

    @Insert(onConflict = OnConflictStrategy.REPLACE) fun write(value: Snapshot)
}

@Database(entities = [Snapshot::class], version = 1, exportSchema = true)
abstract class MoodDatabase : RoomDatabase() {
    abstract fun snapshots(): SnapshotDao
}

class RoomSnapshot(private val dao: SnapshotDao, private val id: Int) : SnapshotStore {
    private val alias = "couple-mood-storage-v1"

    private fun key(): SecretKey =
        synchronized(keyLock) {
            val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
            (store.getKey(alias, null) as? SecretKey)
                ?: KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
                    .apply {
                        init(
                            KeyGenParameterSpec.Builder(
                                    alias,
                                    KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                                )
                                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                                .build()
                        )
                    }
                    .generateKey()
        }

    companion object {
        private val keyLock = Any()
    }

    override fun read(): String {
        val row = dao.read(id) ?: return "{}"
        val bytes = dec(row.encrypted)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, bytes.copyOfRange(0, 12)))
        cipher.updateAAD("snapshot-$id-v1".toByteArray())
        return String(cipher.doFinal(bytes.copyOfRange(12, bytes.size)), Charsets.UTF_8)
    }

    override fun write(value: String) {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key())
        cipher.updateAAD("snapshot-$id-v1".toByteArray())
        dao.write(Snapshot(id, enc(cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8)))))
    }
}
