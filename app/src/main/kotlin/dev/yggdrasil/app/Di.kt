package dev.yggdrasil.app

import android.content.Context
import androidx.room.Room
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import dev.yggdrasil.core.data.ContentPersistence
import dev.yggdrasil.core.data.ContentRepository
import dev.yggdrasil.core.data.FakeContentRepository
import dev.yggdrasil.core.data.FakeLibraryRepository
import dev.yggdrasil.core.data.LibraryRepository
import dev.yggdrasil.core.data.PrefsContentPersistence
import dev.yggdrasil.core.data.RealLibraryRepository
import dev.yggdrasil.core.data.SwitchingLibraryRepository
import dev.yggdrasil.core.data.db.LibraryDb
import dev.yggdrasil.core.data.db.MIGRATION_1_2
import dev.yggdrasil.core.data.db.MIGRATION_2_3
import dev.yggdrasil.core.data.db.MIGRATION_3_4
import dev.yggdrasil.core.data.db.MIGRATION_4_5
import dev.yggdrasil.core.data.db.MIGRATION_5_6
import dev.yggdrasil.core.data.db.MIGRATION_6_7
import dev.yggdrasil.core.data.emulator.EmulatorProfile
import dev.yggdrasil.core.data.scan.SystemDef
import dev.yggdrasil.core.data.scrape.MediaCache
import dev.yggdrasil.core.data.scrape.UrlConnectionFetcher
import dev.yggdrasil.core.display.DisplayMonitor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File
import javax.inject.Provider
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
@Suppress("TooManyFunctions")
object AppModule {
    @Provides
    @Singleton
    fun displayMonitor(
        @ApplicationContext context: Context,
    ): DisplayMonitor = DisplayMonitor(context)

    @Provides
    @Singleton
    fun persistence(
        @ApplicationContext context: Context,
    ): ContentPersistence = PrefsContentPersistence(context)

    @Provides
    @Singleton
    fun appScope(): CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @Provides
    @Singleton
    fun libraryDb(
        @ApplicationContext context: Context,
    ): LibraryDb =
        Room.databaseBuilder(
            context,
            LibraryDb::class.java,
            "library.db",
        ).addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7).build()

    /** Systems from `profiles/systems`, bundled as assets. */
    @Provides
    @Singleton
    fun systemDefs(
        @ApplicationContext context: Context,
    ): List<SystemDef> =
        context.assets.list("systems").orEmpty().filter { it.endsWith(".json") }.sorted()
            .map { name -> SystemDef.parse(context.assets.open("systems/$name").bufferedReader().use { it.readText() }) }

    /** Emulator profiles from `profiles/emulators`, bundled as assets. */
    @Provides
    @Singleton
    fun emulatorProfiles(
        @ApplicationContext context: Context,
    ): List<EmulatorProfile> =
        context.assets.list("emulators").orEmpty().filter { it.endsWith(".yaml") }.sorted()
            .flatMap { name -> EmulatorProfile.parseAll(context.assets.open("emulators/$name").bufferedReader().use { it.readText() }) }

    @Provides
    @Singleton
    fun realLibrary(db: LibraryDb, media: MediaCache, defs: List<SystemDef>, scope: CoroutineScope): RealLibraryRepository =
        RealLibraryRepository(db.games(), db.scrapes(), db.edits(), media, defs, scope)

    /** Downloaded art, kept in the app's own storage. */
    @Provides
    @Singleton
    fun mediaCache(
        @ApplicationContext context: Context,
    ): MediaCache = MediaCache(File(context.filesDir, "media"), UrlConnectionFetcher())

    @Provides
    @Singleton
    fun fakeLibrary(persistence: ContentPersistence): FakeLibraryRepository = FakeLibraryRepository(persistence = persistence)

    @Provides
    @Singleton
    fun library(
        fake: FakeLibraryRepository,
        real: RealLibraryRepository,
        control: Provider<LibraryControl>,
        scope: CoroutineScope,
    ): LibraryRepository =
        SwitchingLibraryRepository(fake, real, control.get().useFake, scope)

    @Provides
    @Singleton
    fun content(persistence: ContentPersistence): ContentRepository = FakeContentRepository(persistence)
}
