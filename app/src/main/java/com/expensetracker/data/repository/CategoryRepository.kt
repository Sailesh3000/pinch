package com.expensetracker.data.repository

import android.database.sqlite.SQLiteConstraintException
import com.expensetracker.core.database.dao.CategoryDao
import com.expensetracker.core.database.entity.CategoryEntity
import com.expensetracker.core.model.Category
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class CategoryRepository @Inject constructor(
    private val categoryDao: CategoryDao,
) {

    fun observeAll(): Flow<List<Category>> =
        categoryDao.observeAll().map { list -> list.map { it.toDomain() } }

    suspend fun getByName(name: String): Category? =
        categoryDao.getByName(name)?.toDomain()

    suspend fun getAllOnce(): List<Category> =
        categoryDao.getAllOnce().map { it.toDomain() }

    suspend fun incrementUsage(categoryId: Long) = categoryDao.incrementUsage(categoryId)

    sealed interface NameResult {
        data object Ok : NameResult
        data object Blank : NameResult
        data object Taken : NameResult
    }

    private suspend fun validateName(name: String, exceptId: Long? = null): NameResult {
        if (name.isBlank()) return NameResult.Blank
        val existing = categoryDao.getAllOnce()
        val taken = existing.any { it.id != exceptId && it.name.equals(name, ignoreCase = true) }
        return if (taken) NameResult.Taken else NameResult.Ok
    }

    suspend fun createCustom(name: String, iconKey: String, colorHex: String): NameResult {
        val trimmed = name.trim()
        val check = validateName(trimmed)
        if (check != NameResult.Ok) return check
        return try {
            categoryDao.insert(
                CategoryEntity(name = trimmed, iconKey = iconKey, colorHex = colorHex, isSystemDefault = false),
            )
            NameResult.Ok
        } catch (_: SQLiteConstraintException) {
            // Lost a race with another save of the same name (unique index on name).
            NameResult.Taken
        }
    }

    suspend fun renameCustom(categoryId: Long, name: String): NameResult {
        val trimmed = name.trim()
        val check = validateName(trimmed, exceptId = categoryId)
        if (check != NameResult.Ok) return check
        return try {
            categoryDao.renameCustom(categoryId, trimmed)
            NameResult.Ok
        } catch (_: SQLiteConstraintException) {
            NameResult.Taken
        }
    }

    /** Deletes a user-created category; its transactions move to Uncategorized. */
    suspend fun deleteCustom(categoryId: Long) {
        val fallback = resolveCategoryId("Uncategorized")
        if (fallback == categoryId) return
        categoryDao.deleteCustom(categoryId, fallback)
    }

    suspend fun updateAppearance(categoryId: Long, iconKey: String, colorHex: String) =
        categoryDao.updateAppearance(categoryId, iconKey, colorHex)

    /**
     * Resolve the DB id for an extracted category name. Falls back to the
     * "Uncategorized" category (creating it on demand if absent).
     */
    suspend fun resolveCategoryId(categoryName: String, uncategorizedName: String = "Uncategorized"): Long {
        val byName = categoryDao.getByName(categoryName)
        if (byName != null) return byName.id
        val uncategorized = categoryDao.getByName(uncategorizedName)
        if (uncategorized != null) return uncategorized.id
        val created = categoryDao.insertAll(listOf(CategoryEntity(name = uncategorizedName, iconKey = "UNCATEGORIZED", colorHex = "#ADB5BD")))
        return categoryDao.getByName(uncategorizedName)?.id
            ?: categoryDao.getAllOnce().last().id
    }

    private fun CategoryEntity.toDomain(): Category = Category(
        id = id,
        name = name,
        iconKey = iconKey,
        colorHex = colorHex,
        isSystemDefault = isSystemDefault,
        usageCount = usageCount,
    )
}
