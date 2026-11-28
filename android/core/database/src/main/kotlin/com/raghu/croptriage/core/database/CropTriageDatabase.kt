package com.raghu.croptriage.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Database(
    entities = [ScanEntity::class, CardEntity::class, CardFts::class, TelemetryEntity::class],
    version = 1,
    exportSchema = true,
)
abstract class CropTriageDatabase : RoomDatabase() {
    abstract fun scans(): ScanDao
    abstract fun cards(): CardDao
    abstract fun telemetry(): TelemetryDao
}

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides @Singleton
    fun database(@ApplicationContext context: Context): CropTriageDatabase =
        Room.databaseBuilder(context, CropTriageDatabase::class.java, "croptriage.db").build()

    @Provides fun scans(db: CropTriageDatabase) = db.scans()
    @Provides fun cards(db: CropTriageDatabase) = db.cards()
    @Provides fun telemetry(db: CropTriageDatabase) = db.telemetry()
}
