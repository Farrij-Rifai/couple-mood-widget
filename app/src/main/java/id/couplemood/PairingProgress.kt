package id.couplemood

const val PAIRING_RETRY_MILLIS = 30_000L

enum class PairingStage {
    IDLE,
    PREPARING,
    QUEUED,
    WAITING,
    DELAYED,
    FAILED,
    REJECTED,
    CONNECTED,
}

data class PairingProgress(val stage: PairingStage = PairingStage.IDLE, val since: Long = 0) {
    val busy: Boolean
        get() = stage in listOf(PairingStage.PREPARING, PairingStage.QUEUED, PairingStage.WAITING)

    val pending: Boolean
        get() =
            stage in
                listOf(
                    PairingStage.QUEUED,
                    PairingStage.WAITING,
                    PairingStage.DELAYED,
                    PairingStage.FAILED,
                )

    val message: String
        get() =
            when (stage) {
                PairingStage.IDLE -> ""
                PairingStage.PREPARING -> "Memeriksa key dan menyiapkan koneksi…"
                PairingStage.QUEUED ->
                    "Mengirim permintaan pairing. Jika sedang offline, pengiriman menunggu internet."
                PairingStage.WAITING ->
                    "Permintaan sudah dikirim. Menunggu konfirmasi otomatis dari HP pasangan…"
                PairingStage.DELAYED ->
                    "Belum ada konfirmasi setelah 30 detik. Pastikan kedua HP terhubung internet dan aplikasi pasangan dibuka, lalu coba lagi atau batalkan."
                PairingStage.FAILED ->
                    "Permintaan pairing gagal dikirim. Periksa koneksi dan key pasangan, lalu coba lagi atau batalkan."
                PairingStage.REJECTED ->
                    "Pairing gagal: key sudah digunakan perangkat lain. Minta pasangan membuat key baru."
                PairingStage.CONNECTED -> "Pairing berhasil. Kalian sudah terhubung."
            }

    fun at(now: Long): PairingProgress =
        if (
            stage in listOf(PairingStage.QUEUED, PairingStage.WAITING) &&
                now - since >= PAIRING_RETRY_MILLIS
        )
            copy(stage = PairingStage.DELAYED)
        else this

    fun canRetry(now: Long) = pending && now - since >= PAIRING_RETRY_MILLIS
}
