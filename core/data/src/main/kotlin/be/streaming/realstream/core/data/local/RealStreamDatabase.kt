package be.streaming.realstream.core.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import be.streaming.realstream.core.data.local.dao.FavoriteDao
import be.streaming.realstream.core.data.local.dao.MetadataCacheDao
import be.streaming.realstream.core.data.local.dao.TorrentDao
import be.streaming.realstream.core.data.local.dao.WatchHistoryDao
import be.streaming.realstream.core.data.local.entity.FavoriteEntity
import be.streaming.realstream.core.data.local.entity.MetadataCacheEntity
import be.streaming.realstream.core.data.local.entity.TorrentEntity
import be.streaming.realstream.core.data.local.entity.WatchHistoryEntity

@Database(
    entities = [
        TorrentEntity::class,
        WatchHistoryEntity::class,
        MetadataCacheEntity::class,
        FavoriteEntity::class,
    ],
    version = 4,
    exportSchema = true
)
abstract class RealStreamDatabase : RoomDatabase() {

    companion object {
        /** Schémas d'avant la première version publiée (1.1.0 = schéma 3) : jamais distribués, donc effaçables. */
        val UNPUBLISHED_VERSIONS = intArrayOf(1, 2)

        /**
         * Migrations depuis les schémas publiés. Monter `version` exige d'en ajouter une ici, sinon
         * `DatabaseMigrationTest` échoue : sans elle, les favoris et la reprise de lecture seraient perdus.
         */
        val MIGRATIONS: Array<Migration> = arrayOf(
            // 1.5.0 : le décalage des sous-titres d'une vidéo est retenu avec sa position
            object : Migration(3, 4) {
                override fun migrate(db: SupportSQLiteDatabase) =
                    db.execSQL("ALTER TABLE watch_history ADD COLUMN subtitleDelayMs INTEGER NOT NULL DEFAULT 0")
            }
        )

        /** Réglages communs à l'app et aux tests de migration. */
        fun Builder<RealStreamDatabase>.withMigrationPolicy(): Builder<RealStreamDatabase> =
            addMigrations(*MIGRATIONS)
                .fallbackToDestructiveMigrationFrom(true, *UNPUBLISHED_VERSIONS)
                .fallbackToDestructiveMigrationOnDowngrade(true)
    }

    abstract fun torrentDao(): TorrentDao
    abstract fun watchHistoryDao(): WatchHistoryDao
    abstract fun metadataCacheDao(): MetadataCacheDao
    abstract fun favoriteDao(): FavoriteDao
}
