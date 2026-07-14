package pl.rodzinnyinbox.domain

import kotlinx.coroutines.flow.Flow
import pl.rodzinnyinbox.data.CategoryDao
import pl.rodzinnyinbox.data.CustomCategory

class CategoryRepository(private val dao: CategoryDao) {
    fun observeCustom(): Flow<List<CustomCategory>> = dao.observeAll()
    suspend fun add(name: String) = dao.insert(CustomCategory(name = name.trim()))
    suspend fun delete(name: String) = dao.delete(name)
}
