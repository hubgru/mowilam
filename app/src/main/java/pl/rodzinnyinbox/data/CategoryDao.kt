package pl.rodzinnyinbox.data

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {

    @Query("SELECT * FROM custom_categories ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<CustomCategory>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(category: CustomCategory)

    @Query("DELETE FROM custom_categories WHERE name = :name")
    suspend fun delete(name: String)
}
