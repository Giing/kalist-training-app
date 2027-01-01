package com.kalist.training.ui.food

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.toRoute
import com.kalist.training.data.db.Food
import com.kalist.training.data.db.FoodEntry
import com.kalist.training.data.db.FoodSource
import com.kalist.training.data.db.Meal
import com.kalist.training.data.food.RemoteFood
import com.kalist.training.data.food.SearchResult
import com.kalist.training.data.repo.BarcodeResult
import com.kalist.training.data.repo.FoodRepository
import com.kalist.training.data.settings.SettingsRepository
import com.kalist.training.domain.Macros
import com.kalist.training.domain.Nutrition
import com.kalist.training.domain.NutritionGoals
import com.kalist.training.ui.navigation.FoodAddRoute
import com.kalist.training.ui.navigation.FoodEditRoute
import com.kalist.training.ui.navigation.FoodEntryRoute
import com.kalist.training.ui.navigation.FoodScanRoute
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Clock
import java.time.LocalDate
import javax.inject.Inject

/** Where to go after a food was picked, scanned or created. */
sealed interface FoodNav {
    data class LogFood(val foodId: Long) : FoodNav
    data class EditFood(val foodId: Long, val incomplete: Boolean) : FoodNav
    data class CreateFood(val barcode: String?) : FoodNav
    data object Done : FoodNav
}

/** Transient problems shown in a snackbar. */
enum class FoodMessage { OFFLINE, FAILED, NOT_FOUND, INVALID_BARCODE, QUICK_ADDED }

// ---------------------------------------------------------------- Diary

data class FoodDayUi(
    val date: LocalDate,
    val today: LocalDate,
    val entries: Map<Meal, List<FoodEntry>>,
    val total: Macros,
    val goals: NutritionGoals,
) {
    fun mealTotal(meal: Meal): Macros = Nutrition.total(entries[meal].orEmpty())
    val isEmpty: Boolean get() = entries.values.all { it.isEmpty() }
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class FoodDiaryViewModel @Inject constructor(
    private val foods: FoodRepository,
    settings: SettingsRepository,
    private val clock: Clock,
    private val savedState: SavedStateHandle,
) : ViewModel() {
    private val today get() = LocalDate.now(clock)
    private val date = MutableStateFlow(savedState.get<Long>(KEY_DATE)?.let(LocalDate::ofEpochDay) ?: today)

    /** Meal preselected by the "add" and "scan" buttons, from the time of day. */
    val defaultMeal: Meal get() = mealForHour(java.time.LocalTime.now(clock).hour)

    val ui: StateFlow<FoodDayUi?> = date.flatMapLatest { d ->
        combine(foods.observeDay(d), settings.settings) { entries, s ->
            FoodDayUi(d, today, entries.groupBy { it.meal }, Nutrition.total(entries), s.nutritionGoals)
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _messages = Channel<Int>(Channel.BUFFERED)
    /** Number of entries copied from the previous day. */
    val copied = _messages.receiveAsFlow()

    fun previousDay() = setDate(date.value.minusDays(1))
    fun nextDay() = setDate(date.value.plusDays(1))
    fun goToToday() = setDate(today)

    private fun setDate(d: LocalDate) {
        date.value = d
        savedState[KEY_DATE] = d.toEpochDay()
    }

    fun deleteEntry(id: Long) = viewModelScope.launch { foods.deleteEntry(id) }

    fun copyPreviousDay(meal: Meal) = viewModelScope.launch {
        _messages.send(foods.copyMeal(date.value.minusDays(1), date.value, meal))
    }

    private companion object { const val KEY_DATE = "date" }
}

// ---------------------------------------------------------------- Add (search / recent / quick add)

sealed interface RemoteState {
    data object Idle : RemoteState
    data object Loading : RemoteState
    data class Results(val query: String, val foods: List<RemoteFood>) : RemoteState
    data object Offline : RemoteState
    data object Failed : RemoteState
}

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
@HiltViewModel
class FoodAddViewModel @Inject constructor(
    private val foods: FoodRepository,
    savedState: SavedStateHandle,
) : ViewModel() {
    private val route = savedState.toRoute<FoodAddRoute>()
    val date: LocalDate = LocalDate.ofEpochDay(route.date)
    val meal: Meal = Meal.valueOf(route.meal)

    val query = MutableStateFlow("")
    val remote = MutableStateFlow<RemoteState>(RemoteState.Idle)

    val local: StateFlow<List<Food>> = query.debounce(150).flatMapLatest { q ->
        if (q.isBlank()) foods.recent() else foods.searchLocal(q)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _nav = Channel<FoodNav>(Channel.BUFFERED)
    val nav = _nav.receiveAsFlow()
    private val _messages = Channel<FoodMessage>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    fun setQuery(q: String) {
        query.value = q
        if (remote.value !is RemoteState.Loading) remote.value = RemoteState.Idle
    }

    /** Searches Open Food Facts (on demand only: the public API is rate-limited). */
    fun searchOnline() {
        val q = query.value.trim()
        if (q.isEmpty()) return
        // A typed barcode is looked up directly.
        if (q.all(Char::isDigit) && q.length >= 8) return lookupBarcode(q)
        remote.value = RemoteState.Loading
        viewModelScope.launch {
            remote.value = when (val r = foods.searchRemote(q)) {
                is SearchResult.Success -> RemoteState.Results(q, r.foods)
                SearchResult.Offline -> RemoteState.Offline
                SearchResult.Failed -> RemoteState.Failed
            }
        }
    }

    fun pickRemote(food: RemoteFood) = viewModelScope.launch {
        val id = foods.importRemote(food)
        _nav.send(if (food.complete) FoodNav.LogFood(id) else FoodNav.EditFood(id, incomplete = true))
    }

    fun lookupBarcode(code: String) {
        remote.value = RemoteState.Loading
        viewModelScope.launch {
            val result = foods.lookupBarcode(code)
            remote.value = RemoteState.Idle
            handleBarcode(result, _nav::send, _messages::send)
        }
    }

    fun quickAdd(name: String, macros: Macros, fallbackName: String) = viewModelScope.launch {
        foods.quickAdd(date, meal, name.ifBlank { fallbackName }, macros)
        _messages.send(FoodMessage.QUICK_ADDED)
        _nav.send(FoodNav.Done)
    }
}

internal suspend fun handleBarcode(result: BarcodeResult, nav: suspend (FoodNav) -> Unit, message: suspend (FoodMessage) -> Unit) {
    when (result) {
        is BarcodeResult.Ready -> nav(FoodNav.LogFood(result.foodId))
        is BarcodeResult.Incomplete -> nav(FoodNav.EditFood(result.foodId, incomplete = true))
        is BarcodeResult.NotFound -> { message(FoodMessage.NOT_FOUND); nav(FoodNav.CreateFood(result.barcode)) }
        BarcodeResult.Invalid -> message(FoodMessage.INVALID_BARCODE)
        BarcodeResult.Offline -> message(FoodMessage.OFFLINE)
        BarcodeResult.Failed -> message(FoodMessage.FAILED)
    }
}

// ---------------------------------------------------------------- Scan

@HiltViewModel
class FoodScanViewModel @Inject constructor(
    private val foods: FoodRepository,
    savedState: SavedStateHandle,
) : ViewModel() {
    private val route = savedState.toRoute<FoodScanRoute>()
    val date: LocalDate = LocalDate.ofEpochDay(route.date)
    val meal: Meal = Meal.valueOf(route.meal)

    val busy = MutableStateFlow(false)
    private var lastCode: String? = null

    private val _nav = Channel<FoodNav>(Channel.BUFFERED)
    val nav = _nav.receiveAsFlow()
    private val _messages = Channel<FoodMessage>(Channel.BUFFERED)
    val messages = _messages.receiveAsFlow()

    /** Called for every frame with a barcode: only the first read of a code is looked up. */
    fun onBarcode(code: String, manual: Boolean = false) {
        if (busy.value || (!manual && code == lastCode)) return
        lastCode = code
        busy.value = true
        viewModelScope.launch {
            try {
                handleBarcode(foods.lookupBarcode(code), _nav::send, _messages::send)
            } finally {
                busy.value = false
            }
        }
    }
}

// ---------------------------------------------------------------- Log one food (quantity)

data class FoodEntryUi(
    val food: Food?,
    /** Quick-add entry being edited (no food). */
    val entry: FoodEntry?,
    val grams: Double,
    val meal: Meal,
    val inServings: Boolean,
) {
    val servingGrams: Double? get() = food?.servingGrams
    val macros: Macros get() = when {
        food != null -> Nutrition.forGrams(food, grams)
        entry != null && entry.grams > 0 -> Nutrition.of(entry) * (grams / entry.grams)
        entry != null -> Nutrition.of(entry)
        else -> Macros()
    }
    val isQuickAdd: Boolean get() = food == null && entry != null && entry.grams == 0.0
    val canSave: Boolean get() = isQuickAdd || grams > 0
}

@HiltViewModel
class FoodEntryViewModel @Inject constructor(
    private val foods: FoodRepository,
    savedState: SavedStateHandle,
) : ViewModel() {
    private val route = savedState.toRoute<FoodEntryRoute>()
    val date: LocalDate = LocalDate.ofEpochDay(route.date)
    val isEdit: Boolean = route.entryId != 0L

    private val state = MutableStateFlow<FoodEntryUi?>(null)
    val ui: StateFlow<FoodEntryUi?> = state

    private val _done = Channel<Unit>(Channel.BUFFERED)
    val done = _done.receiveAsFlow()

    init {
        viewModelScope.launch {
            val entry = route.entryId.takeIf { it != 0L }?.let { foods.getEntry(it) }
            val food = (entry?.foodId ?: route.foodId.takeIf { it != 0L })?.let { foods.get(it) }
            val grams = entry?.grams ?: food?.let { foods.lastGrams(it.id) ?: it.servingGrams } ?: DEFAULT_GRAMS
            state.value = FoodEntryUi(
                food = food,
                entry = entry,
                grams = grams,
                meal = entry?.meal ?: Meal.valueOf(route.meal),
                inServings = entry == null && food?.servingGrams != null && grams == food.servingGrams,
            )
            // Keep the favorite star in sync.
            food?.let { f -> foods.observe(f.id).collect { updated -> state.value = state.value?.copy(food = updated ?: state.value?.food) } }
        }
    }

    fun setGrams(grams: Double) { state.value = state.value?.copy(grams = grams.coerceIn(0.0, MAX_GRAMS)) }
    fun setServings(servings: Double) {
        val s = state.value ?: return
        s.servingGrams?.let { setGrams(servings * it) }
    }
    fun setUnitServings(servings: Boolean) { state.value = state.value?.copy(inServings = servings) }
    fun setMeal(meal: Meal) { state.value = state.value?.copy(meal = meal) }

    fun toggleFavorite() = viewModelScope.launch {
        state.value?.food?.let { foods.setFavorite(it.id, !it.favorite) }
    }

    fun save() = viewModelScope.launch {
        val s = state.value ?: return@launch
        if (!s.canSave) return@launch
        val grams = Math.round(s.grams * 10) / 10.0
        when {
            s.entry != null -> foods.updateEntry(s.entry.id, grams, s.meal)
            s.food != null -> foods.addEntry(date, s.meal, s.food, grams)
        }
        _done.send(Unit)
    }

    fun delete() = viewModelScope.launch {
        state.value?.entry?.let { foods.deleteEntry(it.id) }
        _done.send(Unit)
    }

    companion object {
        const val DEFAULT_GRAMS = 100.0
        const val MAX_GRAMS = 5_000.0
    }
}

// ---------------------------------------------------------------- Create / edit a food

data class FoodForm(
    val name: String = "",
    val brand: String = "",
    val barcode: String = "",
    val kcal: String = "",
    val protein: String = "",
    val carbs: String = "",
    val fat: String = "",
    val fiber: String = "",
    val sugars: String = "",
    val salt: String = "",
    val servingGrams: String = "",
    val servingLabel: String = "",
) {
    fun number(s: String): Double? = s.trim().replace(',', '.').takeIf { it.isNotEmpty() }?.toDoubleOrNull()

    val proteinValue get() = number(protein)
    val carbsValue get() = number(carbs)
    val fatValue get() = number(fat)
    /** Calories typed, or estimated from the macros when left empty. */
    val kcalValue: Double? get() = number(kcal) ?: if (kcal.isBlank() && listOf(protein, carbs, fat).any { it.isNotBlank() }) {
        Nutrition.kcalFromMacros(proteinValue ?: 0.0, carbsValue ?: 0.0, fatValue ?: 0.0)
    } else null

    /** Field names (keys) with an invalid value. */
    val errors: Set<String> get() = buildSet {
        if (name.isBlank()) add("name")
        listOf("protein" to protein, "carbs" to carbs, "fat" to fat, "fiber" to fiber, "sugars" to sugars, "salt" to salt, "kcal" to kcal)
            .forEach { (key, v) -> if (v.isNotBlank() && (number(v) == null || number(v)!! < 0)) add(key) }
        if (number(kcal)?.let { it > 900 } == true) add("kcal")
        val macroSum = (proteinValue ?: 0.0) + (carbsValue ?: 0.0) + (fatValue ?: 0.0)
        if (macroSum > 100.5) add("macros")
        if (kcalValue == null) add("kcal")
        if (servingGrams.isNotBlank() && (number(servingGrams) == null || number(servingGrams)!! <= 0)) add("serving")
        if (barcode.isNotBlank() && barcode.filter(Char::isDigit).length !in 8..14) add("barcode")
    }

    fun toFood(base: Food?) = (base ?: Food(name = "", kcal = 0.0, protein = 0.0, carbs = 0.0, fat = 0.0)).copy(
        name = name.trim(),
        brand = brand.trim().ifEmpty { null },
        barcode = barcode.filter(Char::isDigit).ifEmpty { null },
        kcal = Math.round((kcalValue ?: 0.0) * 10) / 10.0,
        protein = proteinValue ?: 0.0,
        carbs = carbsValue ?: 0.0,
        fat = fatValue ?: 0.0,
        fiber = number(fiber),
        sugars = number(sugars),
        salt = number(salt),
        servingGrams = number(servingGrams),
        servingLabel = servingLabel.trim().ifEmpty { null },
    )

    companion object {
        private fun Double?.text(): String = this?.let { if (it == Math.floor(it)) it.toLong().toString() else it.toString() }.orEmpty()

        fun of(food: Food) = FoodForm(
            name = food.name, brand = food.brand.orEmpty(), barcode = food.barcode.orEmpty(),
            kcal = food.kcal.text(), protein = food.protein.text(), carbs = food.carbs.text(), fat = food.fat.text(),
            fiber = food.fiber.text(), sugars = food.sugars.text(), salt = food.salt.text(),
            servingGrams = food.servingGrams.text(), servingLabel = food.servingLabel.orEmpty(),
        )
    }
}

enum class FoodSaveError { BARCODE_TAKEN }

@HiltViewModel
class FoodEditViewModel @Inject constructor(
    private val foods: FoodRepository,
    savedState: SavedStateHandle,
) : ViewModel() {
    private val route = savedState.toRoute<FoodEditRoute>()
    val isNew: Boolean = route.id == 0L
    val incomplete: Boolean = route.incomplete
    /** Set when the food is created while adding to the diary: it is logged right after. */
    val logDate: LocalDate? = route.date.takeIf { it != NO_DATE }?.let(LocalDate::ofEpochDay)
    val logMeal: Meal? = route.meal?.let(Meal::valueOf)

    private var base: Food? = null
    val form = MutableStateFlow(FoodForm(barcode = route.barcode.orEmpty()))
    val source = MutableStateFlow(FoodSource.CUSTOM)
    val showErrors = MutableStateFlow(false)
    val saveError = MutableStateFlow<FoodSaveError?>(null)

    private val _saved = Channel<Long?>(Channel.BUFFERED)
    /** The saved food's id, or null after a delete. */
    val saved = _saved.receiveAsFlow()

    init {
        if (!isNew) viewModelScope.launch {
            foods.get(route.id)?.let { food ->
                base = food
                form.value = FoodForm.of(food)
                source.value = food.source
            }
        }
    }

    fun update(transform: (FoodForm) -> FoodForm) {
        form.value = transform(form.value)
        saveError.value = null
    }

    fun save() = viewModelScope.launch {
        val f = form.value
        if (f.errors.isNotEmpty()) { showErrors.value = true; return@launch }
        if (f.barcode.isNotBlank() && foods.isBarcodeTaken(f.barcode, base?.id ?: 0L)) {
            saveError.value = FoodSaveError.BARCODE_TAKEN
            return@launch
        }
        _saved.send(foods.saveFood(f.toFood(base)))
    }

    fun delete() = viewModelScope.launch {
        base?.let { foods.deleteFood(it.id) }
        _saved.send(null)
    }

    companion object { const val NO_DATE = Long.MIN_VALUE }
}

// ---------------------------------------------------------------- Goals

@HiltViewModel
class NutritionGoalsViewModel @Inject constructor(
    private val settings: SettingsRepository,
) : ViewModel() {
    val goals: StateFlow<NutritionGoals?> = settings.settings.map { it.nutritionGoals }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    fun set(goals: NutritionGoals) = viewModelScope.launch { settings.setNutritionGoals(goals) }

    fun applySplit(split: MacroSplit) = viewModelScope.launch {
        val kcal = settings.settings.first().nutritionGoals.kcal
        settings.setNutritionGoals(Nutrition.split(kcal, split.protein, split.carbs, split.fat))
    }
}

/** Percentages of calories from protein, carbs and fat. */
enum class MacroSplit(val protein: Int, val carbs: Int, val fat: Int) {
    BALANCED(25, 50, 25),
    HIGH_PROTEIN(35, 40, 25),
    LOW_CARB(35, 25, 40),
}
