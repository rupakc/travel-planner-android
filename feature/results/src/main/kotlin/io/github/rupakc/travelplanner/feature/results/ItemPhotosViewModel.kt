package io.github.rupakc.travelplanner.feature.results

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import io.github.rupakc.travelplanner.core.data.repository.ItemPhotosRepository
import javax.inject.Inject

/** Hands the result cards the photo finder (`LocalItemPhotos`). */
@HiltViewModel
internal class ItemPhotosViewModel
    @Inject
    constructor(val photos: ItemPhotosRepository) : ViewModel()
