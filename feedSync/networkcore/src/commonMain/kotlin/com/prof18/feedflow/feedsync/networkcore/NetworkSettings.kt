package com.prof18.feedflow.feedsync.networkcore

import com.prof18.feedflow.core.model.ServerCertificate
import com.prof18.feedflow.core.model.SyncAccounts
import com.russhwolf.settings.Settings
import com.russhwolf.settings.set

class NetworkSettings(
    private val settings: Settings,
) {
    fun getSyncPwd(): String =
        settings.getString(SettingsField.SYNC_PWD.name, "")

    fun setSyncPwd(value: String) =
        settings.set(SettingsField.SYNC_PWD.name, value)

    fun setSyncUsername(value: String) =
        settings.set(SettingsField.SYNC_USERNAME.name, value)

    fun getSyncUsername(): String =
        settings.getString(SettingsField.SYNC_USERNAME.name, "")

    fun getSyncUrl(): String =
        settings.getString(SettingsField.SYNC_URL.name, "")

    fun setSyncUrl(value: String) =
        settings.set(SettingsField.SYNC_URL.name, value)

    fun getLastSyncDate(): Long? =
        settings.getLongOrNull(SettingsField.LAST_SYNC_DATE.name)

    fun setLastSyncDate(value: Long) =
        settings.set(SettingsField.LAST_SYNC_DATE.name, value)

    fun clearLastSyncDate() {
        settings.remove(SettingsField.LAST_SYNC_DATE.name)
    }

    fun getSyncAccountType(): SyncAccounts? =
        settings.getStringOrNull(SettingsField.SYNC_ACCOUNT_TYPE.name)?.let {
            runCatching { SyncAccounts.valueOf(it) }.getOrNull()
        }

    fun setSyncAccountType(value: SyncAccounts) =
        settings.set(SettingsField.SYNC_ACCOUNT_TYPE.name, value.name)

    /** Trusts one certificate for one server, replacing the previous one. [deleteAll] forgets it. */
    fun trustCertificate(certificate: ServerCertificate) {
        settings[SettingsField.TRUSTED_CERTIFICATE_SERVER.name] = certificate.server
        settings[SettingsField.TRUSTED_CERTIFICATE_SHA256.name] = certificate.sha256Fingerprint
    }

    fun isCertificateTrusted(certificate: ServerCertificate): Boolean =
        certificate.server == getTrustedCertificateServer() &&
            certificate.sha256Fingerprint ==
            settings.getStringOrNull(SettingsField.TRUSTED_CERTIFICATE_SHA256.name)

    /** Whether the user trusted a certificate of this server. [authority] is `host` or `host:port`. */
    fun hasTrustedCertificate(authority: String): Boolean {
        val server = getTrustedCertificateServer() ?: return false
        return authority == server || "$authority:$HTTPS_PORT" == server
    }

    private fun getTrustedCertificateServer(): String? =
        settings.getStringOrNull(SettingsField.TRUSTED_CERTIFICATE_SERVER.name)

    fun deleteAll() {
        SettingsField.entries.forEach {
            settings.remove(it.name)
        }
    }

    private companion object {
        const val HTTPS_PORT = 443
    }
}

internal enum class SettingsField {
    SYNC_PWD,
    SYNC_USERNAME,
    SYNC_URL,
    LAST_SYNC_DATE,
    SYNC_ACCOUNT_TYPE,
    TRUSTED_CERTIFICATE_SERVER,
    TRUSTED_CERTIFICATE_SHA256,
}
