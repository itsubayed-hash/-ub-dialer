package app.ubdialer.core

object Format {
    /** 75 -> "1:15", 3725 -> "1:02:05". Negative values are treated as zero. */
    fun duration(totalSeconds: Long): String {
        val t = if (totalSeconds < 0) 0 else totalSeconds
        val h = t / 3600
        val m = (t % 3600) / 60
        val s = t % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }
}
