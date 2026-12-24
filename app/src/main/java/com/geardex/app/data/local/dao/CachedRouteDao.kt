package com.geardex.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.geardex.app.data.local.entity.CachedRoute
import kotlinx.coroutines.flow.Flow

@Dao
interface CachedRouteDao {

    @Query("SELECT * FROM cached_routes ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<CachedRoute>>

    @Query("SELECT * FROM cached_routes WHERE isSaved = 1 ORDER BY updatedAtMs DESC")
    fun observeSaved(): Flow<List<CachedRoute>>

    @Query("SELECT * FROM cached_routes WHERE code = :code LIMIT 1")
    suspend fun getByCode(code: String): CachedRoute?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(route: CachedRoute)

    @Query("DELETE FROM cached_routes WHERE code = :code")
    suspend fun deleteByCode(code: String)
}
