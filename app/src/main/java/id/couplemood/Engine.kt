package id.couplemood

import org.json.JSONArray
import org.json.JSONObject

const val DAY = 86400000L

interface SnapshotStore {
    fun read(): String

    fun write(value: String)
}

class MemorySnapshot : SnapshotStore {
    private var value = "{}"

    override fun read() = value

    override fun write(value: String) {
        this.value = value
    }
}

data class Mood(val id: String, val emoji: String, val name: String)

object Catalog {
    val moods =
        listOf(
                "😊|Senang",
                "😢|Sedih",
                "😠|Kesal",
                "🥰|Kangen",
                "😍|Jatuh cinta",
                "🤩|Antusias",
                "😆|Terhibur",
                "😩|Lelah",
                "😌|Tenang",
                "😟|Cemas",
                "😴|Ngantuk",
                "😔|Kecewa",
                "🤒|Sakit",
                "😐|Biasa saja",
                "😳|Malu",
                "🤗|Ingin dipeluk",
            )
            .mapIndexed { i, s ->
                val p = s.split('|')
                Mood("%02d".format(java.util.Locale.ROOT, i + 1), p[0], p[1])
            }
    val reactions = listOf("❤️", "😂", "😢", "😮", "🤗", "👍")

    fun get(id: String) = moods.first { it.id == id }
}

data class History(
    val id: String,
    val mood: String,
    val note: String,
    val own: Boolean,
    val at: Long,
    val status: String,
    val session: String,
)

data class Queued(val id: String, val fid: String, val payload: String, val kind: String)

data class Incoming(val kind: String, val title: String)

private fun JSONObject.array(key: String) = optJSONArray(key) ?: JSONArray().also { put(key, it) }

private fun JSONObject.map(key: String) = optJSONObject(key) ?: JSONObject().also { put(key, it) }

private fun JSONArray.items() = (0 until length()).map { getJSONObject(it) }

class Engine(
    private val store: SnapshotStore,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private fun <T> change(action: (JSONObject) -> T): T =
        synchronized(store) {
            val s = JSONObject(store.read())
            val result = action(s)
            store.write(s.toString())
            result
        }

    private fun <T> inspect(action: (JSONObject) -> T): T =
        synchronized(store) { action(JSONObject(store.read())) }

    private fun identity(s: JSONObject) = s.getJSONObject("identity")

    private fun newIdentity(s: JSONObject): JSONObject =
        Crypto.identity().put("fid", s.getString("fid")).also { s.put("identity", it) }

    private fun pair(s: JSONObject) = s.getJSONObject("pair")

    private fun quota(s: JSONObject): MoodQuota {
        val q = s.optJSONObject("moodQuota") ?: return MoodQuota()
        val oldReset = q.getLong("resetAt")
        // Snapshots before 1.1.4 stored a 60-minute deadline without a duration field.
        val oldDuration = q.optLong("periodMillis", 60 * 60 * 1000L)
        val resetAt = if (oldReset > 0) oldReset - oldDuration + MOOD_QUOTA_PERIOD_MILLIS else 0L
        return MoodQuota(
                q.getInt("base"),
                q.getInt("bonus"),
                resetAt,
                q.getBoolean("rewardClaimed"),
            )
            .at(clock())
    }

    private fun saveQuota(s: JSONObject, q: MoodQuota) {
        s.put(
            "moodQuota",
            obj(
                "base" to q.baseRemaining,
                "bonus" to q.bonusRemaining,
                "resetAt" to q.resetAt,
                "periodMillis" to MOOD_QUOTA_PERIOD_MILLIS,
                "rewardClaimed" to q.rewardClaimed,
            ),
        )
    }

    fun moodQuota(): MoodQuota = inspect(::quota)

    /** Called only from the rewarded SDK's earned-reward callback for this period. */
    fun grantMoodReward(expectedResetAt: Long): Boolean = change { s ->
        val q = quota(s)
        if (!s.has("pair") || !q.canWatchAd || q.resetAt != expectedResetAt) return@change false
        saveQuota(s, q.copy(bonusRemaining = 2, rewardClaimed = true))
        true
    }

    fun connected() = inspect { it.has("pair") }

    fun status() = inspect {
        if (it.has("pair")) "Terhubung"
        else
            when (it.str("role")) {
                "host" -> "Menunggu pasangan"
                "waiting" -> "Menunggu perangkat pembuat key"
                "rejected" -> "Key sudah digunakan"
                else -> "Belum terhubung"
            }
    }

    fun invitation() = inspect { it.str("invitation") }

    fun waitingSince() = inspect { it.optLong("waitingSince") }

    fun pairingProgress(): PairingProgress = inspect { s ->
        val stage =
            when {
                s.has("pair") -> PairingStage.CONNECTED
                s.str("role") == "rejected" -> PairingStage.REJECTED
                s.str("role") != "waiting" -> PairingStage.IDLE
                else -> {
                    val claim = s.array("outbox").items().firstOrNull { it.str("kind") == "claim" }
                    when {
                        claim == null || claim.str("status") == "failed" -> PairingStage.FAILED
                        claim.str("status") == "pending" &&
                            clock() - claim.getLong("queued") >= DAY -> PairingStage.FAILED
                        claim.str("status") == "waiting" -> PairingStage.WAITING
                        else -> PairingStage.QUEUED
                    }
                }
            }
        PairingProgress(stage, s.optLong("waitingSince"))
    }

    fun ready() = inspect { it.str("fid").isNotBlank() }

    fun address(fid: String) = change { s ->
        require(fid.isNotBlank())
        val old = s.str("fid")
        s.put("fid", fid)
        if (s.has("identity")) identity(s).put("fid", fid)
        if (old.isNotBlank() && old != fid && s.has("pair"))
            queueSession(s, "address", obj("fid" to fid))
        Unit
    }

    fun invite(): String = change { s ->
        require(!s.has("pair")) { "Putuskan pasangan terlebih dahulu" }
        require(s.str("fid").isNotBlank()) { "Pendaftaran perangkat belum selesai" }
        s.remove("join")
        s.remove("pairInbox")
        s.put("outbox", JSONArray())
        val me = newIdentity(s)
        val invite =
            obj(
                "v" to 1,
                "invite" to uid(),
                "secret" to enc(java.security.SecureRandom().generateSeed(24)),
                "expires" to clock() + DAY,
                "host" to Crypto.public(me),
            )
        s.put("hostInvite", invite)
        s.put("role", "host")
        ("cm1." + enc(invite.toString().toByteArray())).also { s.put("invitation", it) }
    }

    fun join(key: String) = change { s ->
        require(!s.has("pair")) { "Putuskan pasangan terlebih dahulu" }
        require(key.startsWith("cm1.") && key.length <= 4096) { "Format key tidak benar" }
        val invite =
            try {
                JSONObject(String(dec(key.removePrefix("cm1.")), Charsets.UTF_8))
            } catch (e: Exception) {
                throw IllegalArgumentException("Format key tidak benar")
            }
        require(
            invite.optInt("v") == 1 &&
                invite.str("invite").isNotBlank() &&
                invite.str("secret").matches(Regex("[A-Za-z0-9_-]{32}")) &&
                invite.optJSONObject("host") != null
        ) {
            "Format key tidak benar"
        }
        require(invite.optLong("expires") > clock()) { "Key sudah kedaluwarsa" }
        val host = invite.getJSONObject("host")
        try {
            Crypto.validatePublic(host)
        } catch (_: Exception) {
            throw IllegalArgumentException("Format key tidak benar")
        }
        require(
            host.str("fid") != s.str("fid") &&
                host.str("id") != s.optJSONObject("identity")?.str("id")
        ) {
            "Key milik perangkat ini"
        }
        require(s.str("fid").isNotBlank()) { "Pendaftaran perangkat belum selesai" }
        s.put("outbox", JSONArray())
        s.remove("pairInbox")
        s.remove("hostInvite")
        s.remove("invitation")
        val me = newIdentity(s)
        val request = uid()
        val body =
            obj(
                "v" to 1,
                "kind" to "claim",
                "request" to request,
                "invite" to invite.getString("invite"),
                "secret" to invite.getString("secret"),
                "peer" to Crypto.public(me),
            )
        s.put(
            "join",
            obj("request" to request, "host" to host, "invite" to invite.getString("invite")),
        )
        s.put("role", "waiting")
        s.put("waitingSince", clock())
        enqueue(s, host, body, "claim", request)
        Unit
    }

    private fun enqueue(
        s: JSONObject,
        peer: JSONObject,
        body: JSONObject,
        kind: String,
        id: String = uid(),
    ) {
        val payload = Crypto.seal(identity(s), peer, body)
        s.array("outbox")
            .put(
                obj(
                    "id" to id,
                    "fid" to peer.getString("fid"),
                    "payload" to payload,
                    "kind" to kind,
                    "created" to clock(),
                    "queued" to clock(),
                    "status" to "pending",
                )
            )
    }

    private fun queueSession(s: JSONObject, kind: String, data: JSONObject): String {
        val p = pair(s)
        val seq = s.optLong("seq") + 1
        s.put("seq", seq)
        val id = uid()
        val me = identity(s)
        val peer = p.getJSONObject("peer")
        val body =
            obj(
                "v" to 1,
                "kind" to kind,
                "id" to id,
                "seq" to seq,
                "time" to clock(),
                "from" to me.getString("id"),
                "to" to peer.getString("id"),
                "session" to p.getString("session"),
                "data" to data,
            )
        enqueue(s, peer, body, kind, id)
        when (kind) {
            "mood" ->
                s.array("history")
                    .put(
                        data
                            .put("id", id)
                            .put("seq", seq)
                            .put("time", clock())
                            .put("own", true)
                            .put("session", p.getString("session"))
                            .put("status", "pending")
                    )
            "reaction" ->
                s.map("reactions")
                    .put(
                        data.getString("ref"),
                        data
                            .put("seq", seq)
                            .put("time", clock())
                            .put("session", p.getString("session")),
                    )
        }
        return id
    }

    fun mood(mood: String, note: String): String = change { s ->
        Catalog.get(mood)
        require(
            note.codePointCount(0, note.length) <= 100 &&
                !note.contains('\n') &&
                !note.contains('\r')
        ) {
            "Catatan satu baris maksimal 100 karakter"
        }
        require(!s.has("lastSend") || clock() - s.getLong("lastSend") >= 1000) {
            "Tunggu sebentar sebelum mengirim lagi"
        }
        val q = quota(s)
        require(q.remaining > 0) {
            if (q.canWatchAd)
                "Kuota mood habis. Tonton iklan untuk 2 kiriman tambahan atau tunggu kuota pulih."
            else "Kuota mood periode ini habis. Tunggu kuota berikutnya."
        }
        val id =
            queueSession(s, "mood", obj("mood" to mood, "note" to if (note.isBlank()) "" else note))
        saveQuota(
            s,
            q.copy(
                baseRemaining = (q.baseRemaining - 1).coerceAtLeast(0),
                bonusRemaining =
                    if (q.baseRemaining == 0) q.bonusRemaining - 1 else q.bonusRemaining,
                resetAt = if (q.resetAt == 0L) clock() + MOOD_QUOTA_PERIOD_MILLIS else q.resetAt,
            ),
        )
        s.put("lastSend", clock())
        id
    }

    fun react(id: String, emoji: String) = change { s ->
        require(emoji.isEmpty() || emoji in Catalog.reactions)
        val h =
            s.array("history").items().find {
                it.str("id") == id &&
                    !it.optBoolean("own") &&
                    it.str("session") == pair(s).str("session") &&
                    it.getLong("time") > clock() - 30 * DAY
            }
        require(h != null) { "Mood sudah tidak tersedia" }
        queueSession(s, "reaction", obj("ref" to id, "emoji" to emoji))
        Unit
    }

    fun receive(payload: String): Incoming? = change { s -> receivePacket(s, payload) }

    private fun receivePacket(s: JSONObject, payload: String): Incoming? {
        if (!s.has("identity")) return null
        val (body, wrapper) =
            try {
                Crypto.open(identity(s), payload)
            } catch (e: Exception) {
                return null
            }
        val original = s.toString()
        return try {
            require(body.getInt("v") == 1)
            when (body.str("kind")) {
                "claim" -> {
                    val inv = s.optJSONObject("hostInvite") ?: return null
                    val peer = body.getJSONObject("peer")
                    Crypto.verify(peer, wrapper)
                    require(
                        body.str("invite") == inv.str("invite") &&
                            body.str("secret") == inv.str("secret")
                    )
                    val request = body.getString("request")
                    var p = s.optJSONObject("pair")
                    if (p == null) {
                        require(inv.getLong("expires") > clock())
                        p = obj("session" to uid(), "peer" to peer, "request" to request)
                        s.put("pair", p)
                        s.put("role", "connected")
                        s.put("seq", 0)
                    }
                    val winner = p.getJSONObject("peer")
                    val accepted =
                        winner.str("id") == peer.str("id") &&
                            winner.str("enc") == peer.str("enc") &&
                            winner.str("sig") == peer.str("sig") &&
                            request == p.str("request")
                    enqueue(
                        s,
                        peer,
                        obj(
                            "v" to 1,
                            "kind" to "result",
                            "request" to request,
                            "invite" to inv.getString("invite"),
                            "accepted" to accepted,
                            "session" to if (accepted) p.getString("session") else "",
                        ),
                        "result",
                    )
                    null
                }
                "result" -> {
                    val join = s.optJSONObject("join") ?: return null
                    if (s.str("role") != "waiting") return null
                    val host = join.getJSONObject("host")
                    Crypto.verify(host, wrapper)
                    require(
                        body.str("request") == join.str("request") &&
                            body.str("invite") == join.str("invite")
                    )
                    if (body.getBoolean("accepted")) {
                        s.put("pair", obj("session" to body.getString("session"), "peer" to host))
                        s.put("seq", 0)
                        s.put("role", "connected")
                    } else s.put("role", "rejected")
                    s.put("outbox", JSONArray())
                    val buffered = s.optJSONArray("pairInbox")?.items().orEmpty()
                    s.remove("pairInbox")
                    var event: Incoming? = null
                    if (s.has("pair"))
                        buffered
                            .filter { it.getLong("receivedAt") > clock() - DAY }
                            .forEach {
                                receivePacket(s, it.getString("payload"))?.let { received ->
                                    event = received
                                }
                            }
                    event
                }
                else -> {
                    val p = s.optJSONObject("pair")
                    if (p == null) {
                        // FCM may deliver session messages before the pairing result.
                        // Keep only packets signed by the host of the pending invitation.
                        val join = s.optJSONObject("join") ?: return null
                        if (s.str("role") != "waiting") return null
                        val host = join.getJSONObject("host")
                        Crypto.verify(host, wrapper)
                        require(
                            body.str("from") == host.str("id") &&
                                body.str("to") == identity(s).str("id")
                        )
                        require(
                            body.str("kind") in listOf("mood", "reaction", "address", "disconnect")
                        )
                        val id = body.getString("id")
                        val buffered =
                            s.array("pairInbox")
                                .items()
                                .filter {
                                    it.str("id") != id && it.getLong("receivedAt") > clock() - DAY
                                }
                                .takeLast(31)
                        s.put(
                            "pairInbox",
                            JSONArray(
                                buffered +
                                    obj("id" to id, "payload" to payload, "receivedAt" to clock())
                            ),
                        )
                        return null
                    }
                    val peer = p.getJSONObject("peer")
                    Crypto.verify(peer, wrapper)
                    require(
                        body.str("session") == p.str("session") &&
                            body.str("from") == peer.str("id") &&
                            body.str("to") == identity(s).str("id")
                    )
                    val seen = s.map("seen")
                    val id = body.getString("id")
                    if (seen.has(id)) return null
                    val kind = body.getString("kind")
                    val seq = body.getLong("seq")
                    require(seq > 0)
                    val at = minOf(body.getLong("time"), clock())
                    val data = body.getJSONObject("data")
                    if (at <= clock() - 30 * DAY) return null
                    var result: Incoming? = null
                    when (kind) {
                        "mood" -> {
                            val mood = Catalog.get(data.getString("mood"))
                            val note = data.getString("note")
                            require(
                                note.codePointCount(0, note.length) <= 100 &&
                                    !note.contains('\n') &&
                                    !note.contains('\r')
                            )
                            val item =
                                obj(
                                    "id" to id,
                                    "mood" to mood.id,
                                    "note" to note,
                                    "seq" to seq,
                                    "time" to at,
                                    "own" to false,
                                    "session" to p.getString("session"),
                                    "status" to "received",
                                )
                            s.array("history").put(item)
                            if (seq > s.optLong("widgetSeq")) {
                                s.put("widget", item)
                                s.put("widgetSeq", seq)
                                result =
                                    Incoming(
                                        kind,
                                        "${mood.emoji} Pasangan sedang ${mood.name.lowercase()}",
                                    )
                            }
                        }
                        "reaction" -> {
                            val ref = data.getString("ref")
                            val emoji = data.getString("emoji")
                            require(emoji.isEmpty() || emoji in Catalog.reactions)
                            val target =
                                s.array("history").items().find {
                                    it.str("id") == ref &&
                                        it.optBoolean("own") &&
                                        it.str("session") == p.str("session")
                                }
                            val old = s.map("reactions").optJSONObject(ref)
                            if (
                                (target == null || target.getLong("time") > clock() - 30 * DAY) &&
                                    seq > (old?.optLong("seq") ?: 0)
                            ) {
                                s.map("reactions")
                                    .put(
                                        ref,
                                        obj(
                                            "ref" to ref,
                                            "emoji" to emoji,
                                            "seq" to seq,
                                            "time" to at,
                                            "session" to p.getString("session"),
                                        ),
                                    )
                                if (target != null && emoji.isNotEmpty())
                                    result = Incoming(kind, "$emoji Reaction baru dari pasangan")
                            }
                        }
                        "address" ->
                            if (seq > s.optLong("addressSeq")) {
                                val fid = data.getString("fid")
                                require(fid.isNotBlank())
                                peer.put("fid", fid)
                                s.array("outbox")
                                    .items()
                                    .filter {
                                        it.str("kind") !in listOf("claim", "result", "disconnect")
                                    }
                                    .forEach { it.put("fid", fid) }
                                s.put("addressSeq", seq)
                            }
                        "disconnect" -> {
                            clearPair(s, false)
                            result = Incoming(kind, "Pasangan memutus hubungan")
                        }
                        else -> throw IllegalArgumentException()
                    }
                    seen.put(id, clock())
                    result
                }
            }
        } catch (e: Exception) {
            s.keys().asSequence().toList().forEach { s.remove(it) }
            val prior = JSONObject(original)
            prior.keys().forEach { k -> s.put(k, prior.get(k)) }
            null
        }
    }

    fun pending(): List<Queued> = change { s ->
        expire(s)
        s.array("outbox")
            .items()
            .filter { it.str("status") == "pending" }
            .map {
                Queued(
                    it.getString("id"),
                    it.getString("fid"),
                    it.getString("payload"),
                    it.getString("kind"),
                )
            }
    }

    private fun expire(s: JSONObject) {
        s.array("outbox")
            .items()
            .filter { it.str("status") == "pending" && clock() - it.getLong("queued") >= DAY }
            .forEach {
                it.put("status", "failed")
                mark(s, it.str("id"), "failed")
            }
    }

    private fun mark(s: JSONObject, id: String, status: String) {
        s.array("history").items().find { it.str("id") == id }?.put("status", status)
    }

    fun delivered(id: String) = change { s ->
        val q = s.array("outbox").items().firstOrNull { it.str("id") == id } ?: return@change
        if (q.str("kind") == "claim") q.put("status", "waiting")
        else s.put("outbox", JSONArray(s.array("outbox").items().filter { it.str("id") != id }))
        mark(s, id, "sent")
    }

    fun failed(id: String) = change { s ->
        s.array("outbox")
            .items()
            .filter { it.str("id") == id }
            .forEach { it.put("status", "failed") }
        mark(s, id, "failed")
    }

    fun retry(id: String) = change { s ->
        require(s.has("pair") || s.str("role") == "waiting")
        s.array("outbox")
            .items()
            .filter { it.str("id") == id }
            .forEach {
                it.put("queued", clock())
                it.put("status", "pending")
            }
        mark(s, id, "pending")
    }

    fun retryClaim() = change { s ->
        require(
            s.str("role") == "waiting" &&
                clock() - s.getLong("waitingSince") >= PAIRING_RETRY_MILLIS
        )
        s.array("outbox")
            .items()
            .filter { it.str("kind") == "claim" }
            .forEach {
                it.put("queued", clock())
                it.put("status", "pending")
            }
        s.put("waitingSince", clock())
    }

    private fun clearPair(s: JSONObject, delete: Boolean) {
        val old = s.optJSONObject("pair")?.str("session")
        if (delete && old != null)
            s.put(
                "history",
                JSONArray(
                    s.array("history").items().filter {
                        it.str("session") != old || it.optBoolean("own")
                    }
                ),
            )
        s.array("history")
            .items()
            .filter { it.str("status") == "pending" && it.str("session") == old }
            .forEach { it.put("status", "canceled") }
        listOf(
                "pair",
                "pairInbox",
                "identity",
                "join",
                "hostInvite",
                "invitation",
                "widget",
                "widgetSeq",
                "lastSend",
                "addressSeq",
                "seq",
                "waitingSince",
            )
            .forEach { s.remove(it) }
        s.put("role", "")
        s.put("outbox", JSONArray())
        s.put("reactions", JSONObject())
    }

    fun disconnect(delete: Boolean) = change { s ->
        val notification =
            if (s.has("pair")) {
                queueSession(s, "disconnect", JSONObject())
                s.array("outbox").items().last()
            } else null
        clearPair(s, delete)
        if (notification != null) s.array("outbox").put(notification)
    }

    private fun item(j: JSONObject) =
        History(
            j.getString("id"),
            j.getString("mood"),
            j.str("note"),
            j.getBoolean("own"),
            j.getLong("time"),
            j.str("status"),
            j.str("session"),
        )

    fun history(): List<History> = inspect { s ->
        s.array("history").items().sortedByDescending { it.getLong("time") }.map(::item)
    }

    fun latest(): History? = inspect { s ->
        s.optJSONObject("widget")?.takeIf { it.getLong("time") > clock() - 30 * DAY }?.let(::item)
    }

    fun reaction(ref: String) = inspect {
        it.map("reactions").optJSONObject(ref)?.str("emoji") ?: ""
    }

    fun currentSession() = inspect { it.optJSONObject("pair")?.str("session") ?: "" }

    fun clearHistory() = change {
        it.put("history", JSONArray())
        it.put("reactions", JSONObject())
        Unit
    }

    fun clean() = change { s ->
        expire(s)
        s.optJSONArray("pairInbox")?.let { buffered ->
            s.put(
                "pairInbox",
                JSONArray(buffered.items().filter { it.getLong("receivedAt") > clock() - DAY }),
            )
        }
        val cutoff = clock() - 30 * DAY
        val expired =
            s.array("history")
                .items()
                .filter { it.getLong("time") <= cutoff }
                .map { it.str("id") }
                .toSet()
        s.put(
            "history",
            JSONArray(s.array("history").items().filter { it.getLong("time") > cutoff }),
        )
        s.put(
            "outbox",
            JSONArray(
                s.array("outbox").items().filter {
                    it.optLong("created", it.getLong("queued")) > cutoff
                }
            ),
        )
        val r = s.map("reactions")
        r.keys()
            .asSequence()
            .toList()
            .filter { it in expired || r.getJSONObject(it).getLong("time") <= cutoff }
            .forEach { r.remove(it) }
        val seen = s.map("seen")
        seen
            .keys()
            .asSequence()
            .toList()
            .filter { seen.getLong(it) <= cutoff }
            .forEach { seen.remove(it) }
        if (s.optJSONObject("widget")?.optLong("time")?.let { it <= cutoff } == true)
            s.remove("widget")
        Unit
    }
}
