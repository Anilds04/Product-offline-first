1. Conceptual overview (offline-aware vs offline-first).

2. Core building blocks (prefetch, caching, background sync).

3. Architecture (Repository as single source of truth).

4. Code examples for Products (landing screen) + Profile (secondary screen).

5. UX patterns for handling loading/error/offline gracefully.


# **1. Offline-aware vs Offline-first**

## **Offline-aware:**

App knows when network is unavailable and adjusts UI (show cached data, notify user).

Example: "You’re offline, showing last updated data".

## **Offline-first:**

App always uses local DB as the single source of truth.

Network is only used to update the DB in background.

User flows never break if offline — they always see data (possibly stale).

👉 In practice, offline-first is built on top of offline-aware.



# **2. Core Building Blocks**

## **Prefetching**

Fetch data before the user needs it.

Landing screen → ViewModel init.

Other screens → on navigation, or opportunistically (predictive prefetch).

Periodic background prefetch via WorkManager.

## **Caching**

Room DB stores Products, Profile, etc.

Compose UI observes Room via Flow → always instant UI.

## **Background sync**

WorkManager handles sync when network is available (e.g., favorite toggle).

Periodic sync keeps DB warm.



# **3. Architecture**

UI (Compose)
↓ observes
ViewModel
↓ delegates
Repository (Single Source of Truth)
↙              ↘
Room (cache)     Retrofit (network)
↑              ↓
WorkManager (periodic + one-time sync)


UI always renders from Repository’s StateFlow (fed by Room).

Repository updates DB from network when possible.

WorkManager ensures background refresh/sync.


4. Code Examples
   A. Data layer (Room + Retrofit)

@Entity
data class Product(
@PrimaryKey val id: String,
val name: String,
val isFavorite: Boolean = false
)

@Entity
data class Profile(
@PrimaryKey val id: String,
val name: String,
val points: Int
)

@Dao
interface ProductDao {
@Query("SELECT * FROM Product")
fun getAllProducts(): Flow<List<Product>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(products: List<Product>)
}

@Dao
interface ProfileDao {
@Query("SELECT * FROM Profile LIMIT 1")
fun getProfile(): Flow<Profile?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(profile: Profile)
}

@Database(entities = [Product::class, Profile::class], version = 1)
abstract class AppDatabase : RoomDatabase() {
abstract fun productDao(): ProductDao
abstract fun profileDao(): ProfileDao
}



interface Api {
@GET("products") suspend fun getProducts(): List<Product>
@GET("profile") suspend fun getProfile(): Profile
@POST("products/{id}/favorite")
suspend fun updateFavorite(@Path("id") id: String, @Query("favorite") fav: Boolean)
}


B. Repository (single source of truth)

sealed class ProductUiState {
object Loading : ProductUiState()
data class Success(val products: List<Product>) : ProductUiState()
data class Error(val message: String) : ProductUiState()
}

class ProductRepository(
private val productDao: ProductDao,
private val api: Api,
scope: CoroutineScope
) {
private val _uiState = MutableStateFlow<ProductUiState>(ProductUiState.Loading)
val uiState: StateFlow<ProductUiState> = _uiState.asStateFlow()

    init {
        scope.launch {
            productDao.getAllProducts().collect { list ->
                if (list.isEmpty()) {
                    _uiState.value = ProductUiState.Loading
                } else {
                    _uiState.value = ProductUiState.Success(list)
                }
            }
        }
    }

    suspend fun refreshProducts() {
        try {
            val fresh = api.getProducts()
            productDao.insertAll(fresh) // updates DB → UI updates automatically
        } catch (e: Exception) {
            _uiState.value = ProductUiState.Error("Network failed, showing cached data")
        }
    }

    suspend fun toggleFavorite(product: Product) {
        val updated = product.copy(isFavorite = !product.isFavorite)
        productDao.insertAll(listOf(updated)) // update locally first
        FavoriteSyncWorker.enqueue(product.id, updated.isFavorite) // sync later
    }
}

class ProfileRepository(
private val profileDao: ProfileDao,
private val api: Api,
scope: CoroutineScope
) {
val profile: StateFlow<Profile?> = profileDao.getProfile()
.stateIn(scope, SharingStarted.Eagerly, null)

    suspend fun refreshProfile() {
        try {
            val fresh = api.getProfile()
            profileDao.insert(fresh)
        } catch (_: Exception) { /* offline, ignore */ }
    }
}


C. WorkManager (background sync + prefetch)

class FavoriteSyncWorker(ctx: Context, params: WorkerParameters)
: CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val id = inputData.getString("productId") ?: return Result.failure()
        val fav = inputData.getBoolean("isFavorite", false)
        return try {
            ApiClient.api.updateFavorite(id, fav)
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }

    companion object {
        fun enqueue(productId: String, isFavorite: Boolean) {
            val request = OneTimeWorkRequestBuilder<FavoriteSyncWorker>()
                .setInputData(workDataOf("productId" to productId, "isFavorite" to isFavorite))
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()

            WorkManager.getInstance(App.instance).enqueue(request)
        }
    }
}

class PrefetchWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
override suspend fun doWork(): Result {
val db = DatabaseProvider.getDatabase(applicationContext)
val repo = ProductRepository(db.productDao(), ApiClient.api, CoroutineScope(Dispatchers.IO))
repo.refreshProducts()
val profileRepo = ProfileRepository(db.profileDao(), ApiClient.api, CoroutineScope(Dispatchers.IO))
profileRepo.refreshProfile()
return Result.success()
}
}


val request = PeriodicWorkRequestBuilder<PrefetchWorker>(6, TimeUnit.HOURS)
.setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
.build()

WorkManager.getInstance(context).enqueueUniquePeriodicWork(
"PrefetchWork", ExistingPeriodicWorkPolicy.KEEP, request
)


D. ViewModels

class ProductViewModel(private val repo: ProductRepository) : ViewModel() {
val uiState = repo.uiState

    init {
        viewModelScope.launch { repo.refreshProducts() } // prefetch on landing
    }

    fun toggleFavorite(product: Product) {
        viewModelScope.launch { repo.toggleFavorite(product) }
    }
}

class ProfileViewModel(private val repo: ProfileRepository) : ViewModel() {
val profile = repo.profile

    @Composable
    fun fetchOnEnter() {
        LaunchedEffect(Unit) { repo.refreshProfile() } // fetch on navigation
    }
}


E. Composable Screens.


@Composable
fun ProductsScreen(viewModel: ProductViewModel) {
val state by viewModel.uiState.collectAsState()

    when (state) {
        is ProductUiState.Loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        is ProductUiState.Error -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("Offline: showing cached data")
        }
        is ProductUiState.Success -> {
            val products = (state as ProductUiState.Success).products
            LazyColumn {
                items(products) { product ->
                    Text(product.name, Modifier.clickable { viewModel.toggleFavorite(product) })
                }
            }
        }
    }
}

@Composable
fun ProfileScreen(viewModel: ProfileViewModel) {
viewModel.fetchOnEnter() // fetch when screen enters composition
val profile by viewModel.profile.collectAsState()
if (profile == null) {
CircularProgressIndicator()
} else {
Text("Hello, ${profile!!.name}, Points: ${profile!!.points}")
}
}




# **5. UX Patterns**

Landing screen (Products) → always prefetched in ViewModel.init.

Other screens (Profile) → fetch on navigation; cached in DB for offline use.

Background prefetch → WorkManager keeps DB warm.

Offline states → show cached data + offline banner; avoid blocking UX.

Write flows (favorites) → update DB immediately → enqueue sync worker.



# **✅ Summary**

An offline-first, offline-aware Android app using:

**Prefetching** → at screen entry + optional background jobs.

**Caching** → Room DB is the single source of truth.

**Background sync** → WorkManager for retries and periodic refresh.

**Compose UI** → always observes flows from DB/Repository.

**Repositor**y → encapsulates logic; UI never deals with networking directly.

