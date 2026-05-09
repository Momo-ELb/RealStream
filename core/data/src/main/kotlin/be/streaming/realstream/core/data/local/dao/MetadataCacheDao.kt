package be.streaming.realstream.core.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import be.streaming.realstream.core.data.local.entity.MetadataCacheEntity

/**
 * DAO Room pour le cache des metadonnees TMDB.
 */
@Dao
interface MetadataCacheDao {

    /**
     * Recupere une entree en cache par nom de fichier.
     * Retourne null si aucune entree n'existe.
     */
    @Query("SELECT * FROM metadata_cache WHERE filename = :filename")
    suspend fun get(filename: String): MetadataCacheEntity?

    /**
     * Insere ou remplace une entree en cache (upsert).
     * En cas de conflit sur la cle primaire [filename], l'entree existante est remplacee.
     */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: MetadataCacheEntity)
}
