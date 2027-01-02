package id.couplemood

const val MOOD_QUOTA_PERIOD_MILLIS = 30 * 60 * 1000L

/** A 30-minute period starts with the first mood; unused allowance never accumulates. */
data class MoodQuota(
    val baseRemaining: Int = 2,
    val bonusRemaining: Int = 0,
    val resetAt: Long = 0,
    val rewardClaimed: Boolean = false,
) {
    val remaining: Int
        get() = baseRemaining + bonusRemaining

    val canWatchAd: Boolean
        get() = resetAt > 0 && remaining == 0 && !rewardClaimed

    fun at(now: Long): MoodQuota = if (resetAt > 0 && now >= resetAt) MoodQuota() else this
}
