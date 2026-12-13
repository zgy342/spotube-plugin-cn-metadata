package me.dsh.cnmetadata.net

/**
 * Holds the signed-in NetEase session (cookie header + user id) in memory.
 * Persisted to / restored from the plugin's PersistedStorage by RealCoreAPI.
 */
class NeSession {
    var cookieHeader: String? = null
        private set
    var uid: String? = null
        private set

    val hasLogin: Boolean get() = !cookieHeader.isNullOrBlank()

    fun update(cookie: String?) {
        cookieHeader = cookie
    }

    fun setUid(id: String?) {
        uid = id
    }

    fun clear() {
        cookieHeader = null
        uid = null
    }
}
