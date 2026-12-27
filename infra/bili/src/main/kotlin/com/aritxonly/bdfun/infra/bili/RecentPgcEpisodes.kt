package com.aritxonly.bdfun.infra.bili

/** 刚换集就重进时，整季接口的进度可能还没追上心跳。只在当前进程短暂补齐这段延迟。 */
internal class RecentPgcEpisodes(private val now: () -> Long = System::nanoTime) {
    private data class Entry(val episode: Long, val time: Long)
    private val entries = linkedMapOf<Pair<Long, Long>, Entry>()

    @Synchronized
    fun record(mid: Long, season: Long, episode: Long) {
        val key = mid to season
        entries.remove(key)
        entries[key] = Entry(episode, now())
        if (entries.size > 32) entries.remove(entries.keys.first())
    }

    @Synchronized
    fun resolve(mid: Long, season: Long, cloud: Long): Long {
        val key = mid to season
        val entry = entries[key] ?: return cloud
        if (cloud == entry.episode || now() - entry.time >= 300_000_000_000L) {
            entries.remove(key)
            return cloud
        }
        return entry.episode
    }
}
