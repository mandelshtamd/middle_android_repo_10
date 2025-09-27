package ru.yandex.buggyweatherapp.viewmodel

import android.os.Handler
import android.os.Looper
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import ru.yandex.buggyweatherapp.model.Location
import ru.yandex.buggyweatherapp.model.WeatherData
import ru.yandex.buggyweatherapp.repository.LocationRepository
import ru.yandex.buggyweatherapp.repository.WeatherRepository
import java.util.Timer
import java.util.TimerTask
import javax.inject.Inject

@HiltViewModel
class WeatherViewModel @Inject constructor(
    private val weatherRepository: WeatherRepository,
    private val locationRepository: LocationRepository,
) : ViewModel() {

    private val _weatherData = MutableStateFlow<WeatherData?>(null)
    val weatherData = _weatherData.asStateFlow()

    private val _currentLocation = MutableStateFlow<Location?>(null)
    val currentLocation = _currentLocation.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading = _isLoading.asStateFlow()

    private val _error = MutableStateFlow("")
    val error = _error.asStateFlow()

    private val _cityName = MutableStateFlow("")
    val cityName = _cityName.asStateFlow()


    private val coroutineScope = CoroutineScope(Dispatchers.IO)


    private var refreshTimer: Timer? = null


    fun initialize() {
        fetchCurrentLocationWeather()
        startAutoRefresh()
    }


    fun fetchCurrentLocationWeather() {
        _isLoading.value = true
        _error.value = ""

        locationRepository.getCurrentLocation { location ->
            viewModelScope.launch {
                if (location != null) {
                    _currentLocation.value = location
                    val cityNameFromLocation = locationRepository.getCityNameFromLocation(location)
                    _cityName.value = cityNameFromLocation ?: ""
                    getWeatherForLocation(location)
                } else {
                    _isLoading.value = false
                    _error.value = ERROR_LOCATION
                }
            }
        }
    }

    fun getWeatherForLocation(location: Location) {
        _isLoading.value = true
        _error.value = ""

        coroutineScope.launch {
            weatherRepository.getWeatherData(location) { data, exception ->

                Handler(Looper.getMainLooper()).post {
                    _isLoading.value = false

                    if (data != null) {
                        _weatherData.value = data
                    } else {
                        _error.value = exception?.message ?: UNKNOWN_ERROR
                    }
                }
            }
        }
    }

    fun searchWeatherByCity(city: String) {
        if (city.isBlank()) {
            _error.value = ERROR_EMPTY_CITY
            return
        }

        _isLoading.value = true
        _error.value = ""

        coroutineScope.launch {
            weatherRepository.getWeatherByCity(city) { data, exception ->

                _isLoading.value = false

                if (data != null) {
                    _weatherData.value = data
                    _cityName.value = data.cityName
                    _currentLocation.value = Location(0.0, 0.0, data.cityName)
                } else {
                    _error.value = exception?.message ?: UNKNOWN_ERROR
                }
            }
        }
    }

    fun formatTemperature(temp: Double): String {
        return "${temp.toInt()}°C"
    }

    private fun startAutoRefresh() {
        refreshTimer = Timer()
        refreshTimer?.schedule(object : TimerTask() {
            override fun run() {
                _currentLocation.value?.let { location ->
                    getWeatherForLocation(location)
                }
            }
        }, AUTO_REFRESH_DELAY, AUTO_REFRESH_DELAY)
    }


    fun toggleFavorite() {
        _weatherData.update { current ->
            current?.copy(isFavorite = !current.isFavorite)
        }
    }

    override fun onCleared() {
        super.onCleared()
        refreshTimer?.cancel()
        locationRepository.removeLocationUpdates()
    }

    private companion object {
        private const val AUTO_REFRESH_DELAY = 60000L
        private const val ERROR_LOCATION = "Unable to get current location"
        private const val ERROR_EMPTY_CITY = "City name cannot be empty"
        private const val UNKNOWN_ERROR = "Unknown error"
    }
}