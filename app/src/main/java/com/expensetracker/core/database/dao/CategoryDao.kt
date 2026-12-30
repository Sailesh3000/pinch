package com.expensetracker.core.database.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import com.expensetracker.core.database.entity.CategoryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {

    @Query("SELECT * FROM categories ORDER BY usage_count DESC, id ASC")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories")
    suspend fun getAllOnce(): List<CategoryEntity>

    @Query("SELECT * FROM categories WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): CategoryEntity?

    @Query("SELECT * FROM categories WHERE name = :name LIMIT 1")
    suspend fun getByName(name: String): CategoryEntity?

    @Insert
    suspend fun insertAll(entities: List<CategoryEntity>)

    @Query("UPDATE categories SET usage_count = usage_count + 1 WHERE id = :categoryId")
    suspend fun incrementUsage(categoryId: Long)

    @Query("UPDATE categories SET icon_key = :iconKey, color_hex = :colorHex WHERE id = :categoryId")
    suspend fun updateAppearance(categoryId: Long, iconKey: String, colorHex: String)

    /** Adds a user-created category. Throws SQLiteConstraintException if the name is taken. */
    @Insert
    suspend fun insert(entity: CategoryEntity): Long

    /** Renames a user-created category; built-in categories are left untouched. */
    @Query("UPDATE categories SET name = :name WHERE id = :categoryId AND is_system_default = 0")
    suspend fun renameCustom(categoryId: Long, name: String)

    @Query("UPDATE transactions SET category_id = :toId WHERE category_id = :fromId")
    suspend fun moveTransactions(fromId: Long, toId: Long)

    /**
     * Learned templates for a deleted category are dropped, not re-pointed: a
     * template aimed at Uncategorized would keep auto-filing that merchant at
     * Tier-0 confidence and it would never reach review to be re-learned.
     */
    @Query("DELETE FROM template_cache WHERE default_category_id = :categoryId")
    suspend fun deleteTemplatesFor(categoryId: Long)

    @Query("DELETE FROM categories WHERE id = :categoryId AND is_system_default = 0")
    suspend fun deleteCustomRow(categoryId: Long)

    /**
     * Deletes a user-created category, first moving everything that pointed at
     * it to [fallbackId] (Uncategorized) so no transaction is orphaned, and
     * forgetting its learned templates.
     */
    @Transaction
    suspend fun deleteCustom(categoryId: Long, fallbackId: Long) {
        moveTransactions(categoryId, fallbackId)
        deleteTemplatesFor(categoryId)
        deleteCustomRow(categoryId)
    }

    @Query("DELETE FROM categories")
    suspend fun deleteAll()
}
