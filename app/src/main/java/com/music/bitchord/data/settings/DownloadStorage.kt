package com.music.bitchord.data.settings

/** Where a download is kept. */
enum class DownloadStorage(val label: String, val detail: String) {
    /** The app's own storage, `files/downloads`. Gone when the app is uninstalled. */
    INTERNAL("Internal", "App storage (files/downloads). Removed when the app is uninstalled."),

    /** The shared Music folder, `Music/Verso`; nothing is kept internally. */
    EXTERNAL("External", "Music/Verso, a folder other apps can see. Internal copies are removed."),

    /** A copy in each, so a download survives an uninstall. */
    BOTH("Both", "A copy in each place, so downloads survive an uninstall."),
}
