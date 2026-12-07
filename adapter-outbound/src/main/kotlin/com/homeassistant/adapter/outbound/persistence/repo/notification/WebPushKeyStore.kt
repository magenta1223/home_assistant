package com.homeassistant.adapter.outbound.persistence.repo.notification

import com.homeassistant.adapter.outbound.persistence.db.SqliteDatabases
import com.homeassistant.adapter.outbound.persistence.db.tables.WebPushKeyTable
import com.interaso.webpush.VapidKeys
import org.jetbrains.exposed.sql.insert
import org.jetbrains.exposed.sql.selectAll

/** Keeps the application's one VAPID key pair in the database. */
internal class WebPushKeyStore(private val db: SqliteDatabases) {
    /** The stored key pair; the first call makes and stores one. */
    fun findOrCreate(): VapidKeys = db.write {
        WebPushKeyTable.selectAll().singleOrNull()
            ?.let { VapidKeys.create(it[WebPushKeyTable.x509PublicKey], it[WebPushKeyTable.pkcs8PrivateKey]) }
            ?: VapidKeys.generate().also { keys ->
                WebPushKeyTable.insert {
                    it[id] = 1
                    it[x509PublicKey] = keys.x509PublicKey
                    it[pkcs8PrivateKey] = keys.pkcs8PrivateKey
                }
            }
    }
}
