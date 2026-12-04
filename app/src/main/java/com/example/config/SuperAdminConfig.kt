package com.example.config

/**
 * SUPER ADMIN CONFIGURATION
 *
 * The Super Admin is identified strictly by this exact Firebase Authentication User UID
 * (never by email or Gmail address). All sensitive permissions are also enforced server-side
 * in `firestore.rules` and `storage.rules`.
 */
object SuperAdminConfig {
    const val SUPER_ADMIN_UID: String = "KGLvr7nWonW3VS0cFDwktZBOF8C2"

    fun isSuperAdmin(uid: String?): Boolean {
        return SUPER_ADMIN_UID.isNotBlank() && !uid.isNullOrBlank() && uid == SUPER_ADMIN_UID
    }
}
