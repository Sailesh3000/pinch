package com.expensetracker.ui.categories

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.expensetracker.core.model.Category
import com.expensetracker.data.repository.CategoryRepository
import com.expensetracker.data.repository.CategoryRepository.NameResult
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@HiltViewModel
class CategoryThemesViewModel @Inject constructor(
    private val categoryRepository: CategoryRepository,
) : ViewModel() {

    /** Custom categories first (newest at the top), then built-ins alphabetically. */
    val categories: StateFlow<List<Category>> = categoryRepository.observeAll()
        .map { list ->
            list.filter { !it.isSystemDefault }.sortedByDescending { it.id } +
                list.filter { it.isSystemDefault }.sortedBy { it.name }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    /**
     * Saves the editor sheet. [existing] null means "create". Reports a
     * user-facing error string, or null on success, through [onResult].
     */
    fun save(
        existing: Category?,
        name: String,
        iconKey: String,
        colorHex: String,
        onResult: (error: String?) -> Unit,
    ) {
        viewModelScope.launch {
            val result = when {
                existing == null -> categoryRepository.createCustom(name, iconKey, colorHex)
                !existing.isSystemDefault && name.trim() != existing.name ->
                    categoryRepository.renameCustom(existing.id, name)
                else -> NameResult.Ok
            }
            if (result == NameResult.Ok && existing != null) {
                categoryRepository.updateAppearance(existing.id, iconKey, colorHex)
            }
            onResult(
                when (result) {
                    NameResult.Ok -> null
                    NameResult.Blank -> "Give the category a name."
                    NameResult.Taken -> "A category with that name already exists."
                },
            )
        }
    }

    fun delete(category: Category) {
        if (category.isSystemDefault) return
        viewModelScope.launch { categoryRepository.deleteCustom(category.id) }
    }
}
