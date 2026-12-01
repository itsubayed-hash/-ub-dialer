package app.ubdialer.data

import android.app.Application
import app.ubdialer.data.db.AppDatabase
import app.ubdialer.data.settings.SettingsRepository
import app.ubdialer.data.update.SpamUpdater
import app.ubdialer.system.CallLogRepository
import app.ubdialer.system.ContactsRepository
import app.ubdialer.system.NumberInfoProvider
import app.ubdialer.system.RegionProvider
import app.ubdialer.system.SimRepository

/** Simple dependency container. Everything is created lazily the first time it is needed. */
class AppContainer(val app: Application) {
    val database: AppDatabase by lazy { AppDatabase.build(app) }
    val settings: SettingsRepository by lazy { SettingsRepository(app) }
    val numberInfo: NumberInfoProvider by lazy { NumberInfoProvider(app) }
    val contacts: ContactsRepository by lazy { ContactsRepository(app) }
    val callLog: CallLogRepository by lazy { CallLogRepository(app) }
    val sims: SimRepository by lazy { SimRepository(app) }
    val region: RegionProvider by lazy { RegionProvider(app, settings) }
    val updater: SpamUpdater by lazy { SpamUpdater(database.spamDao()) }
    val identity: IdentityService by lazy {
        IdentityService(numberInfo, contacts, database.spamDao(), database.userDao())
    }
    val identityCache: IdentityCache by lazy { IdentityCache(identity, region) }
}
