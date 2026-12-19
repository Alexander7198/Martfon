package com.example.martfon.domain.presentation.viewmodels

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.martfon.data.network.dto.UserDto
import com.example.martfon.data.network.retrofit.RetrofitInstance
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * Состояние экрана профиля ДРУГОГО пользователя (`GET /api/users/<userId>`).
 *
 * Загружает данные профиля (имя, аватар, статус, телефон, «О себе») и список
 * общих групповых чатов (`common_groups`). Экран только для чтения — отсюда
 * никаких мутаций, только загрузка.
 */
class UserProfileViewModel : ViewModel() {

    private val api = RetrofitInstance.messageApi
    private var token: String? = null
    private var userId: String? = null

    private val _profile = MutableStateFlow<UserDto?>(null)
    val profile: StateFlow<UserDto?> = _profile.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()

    fun setAuthToken(authToken: String) { token = authToken }

    fun setUserId(id: String) {
        // Смена просматриваемого пользователя — сбрасываем прошлые данные,
        // чтобы не «мелькал» профиль предыдущего человека.
        if (id != userId) _profile.value = null
        userId = id
    }

    /** Загружает профиль пользователя (`GET /api/users/<userId>`). */
    fun refresh() {
        val t = token ?: return
        val uid = userId ?: return
        viewModelScope.launch {
            _isLoading.value = true
            _error.value = null
            try {
                val resp = api.getUserProfile("Bearer $t", uid)
                if (resp.isSuccessful) {
                    _profile.value = resp.body()
                } else if (resp.code() == 404) {
                    _error.value = "Пользователь не найден"
                } else {
                    _error.value = "Не удалось загрузить профиль (${resp.code()})"
                }
            } catch (e: Exception) {
                _error.value = e.message ?: "Ошибка сети"
            } finally {
                _isLoading.value = false
            }
        }
    }
}
