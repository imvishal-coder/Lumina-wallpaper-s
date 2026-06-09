package com.example

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.database.WallpaperEntity
import com.example.ui.theme.MyApplicationTheme
import android.net.Uri
import java.io.File

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        // Read wallpaper ID extra if open from push notification
        val wallpaperIdFromNotification = intent?.getStringExtra("EXTRA_WALLPAPER_ID")

        setContent {
            MyApplicationTheme {
                LuminaWallpaperApp(initialWallpaperId = wallpaperIdFromNotification)
            }
        }
    }
}

enum class WallpaperTab(val label: String, val icon: ImageVector) {
    EXPLORE("Explore", Icons.Default.Search),
    FAVORITES("Favorites", Icons.Default.Favorite),
    PROFILE("Profile", Icons.Default.Person),
    UPLOAD("Upload Desk", Icons.Default.Add),
    SCHEDULER("Scheduler", Icons.Default.Settings)
}

@SuppressLint("UnusedMaterial3ScaffoldPaddingParameter")
@Composable
fun LuminaWallpaperApp(initialWallpaperId: String? = null) {
    val context = LocalContext.current
    val viewModel: MainViewModel = viewModel()

    var activeTab by remember { mutableStateOf(WallpaperTab.EXPLORE) }
    var selectedWallpaperForDetail by remember { mutableStateOf<WallpaperEntity?>(null) }
    var hasHandledInitialNotify by remember { mutableStateOf(false) }

    // Observe DB states
    val filteredList by viewModel.filteredWallpapers.collectAsState()
    val favoritesList by viewModel.favorites.collectAsState()
    val cachedList by viewModel.cachedWallpapers.collectAsState()
    val allWallpapers by viewModel.allWallpapers.collectAsState()

    val appliedSystem by viewModel.appliedSystemWallpaper.collectAsState()
    val appliedLock by viewModel.appliedLockWallpaper.collectAsState()

    val searchQuery by viewModel.searchQuery.collectAsState()
    val activeCategory by viewModel.selectedCategory.collectAsState()
    val schedulerEnabled by viewModel.isDailySchedulerEnabled.collectAsState()
    val actionLoadingId by viewModel.wallpaperActionLoading.collectAsState()
    val operationMessage by viewModel.operationMessage.collectAsState()

    // Google Sign-In user states
    val userLoggedIn by viewModel.userLoggedIn.collectAsState()
    val userName by viewModel.userName.collectAsState()
    val userEmail by viewModel.userEmail.collectAsState()
    val userPhotoUrl by viewModel.userPhotoUrl.collectAsState()

    // Handle deep-link notification triggers
    LaunchedEffect(initialWallpaperId, allWallpapers) {
        if (initialWallpaperId != null && !hasHandledInitialNotify && allWallpapers.isNotEmpty()) {
            val wallpaper = allWallpapers.find { it.id == initialWallpaperId }
            if (wallpaper != null) {
                selectedWallpaperForDetail = wallpaper
                hasHandledInitialNotify = true
                Toast.makeText(context, "Opened trending upload!", Toast.LENGTH_SHORT).show()
            }
        }
    }

    // Displays Toast warnings/notifications for system events
    LaunchedEffect(operationMessage) {
        operationMessage?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.clearMessage()
        }
    }

    // For Android 13+ Notification Permissions check
    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { isGranted ->
        if (isGranted) {
            Toast.makeText(context, "Notifications enabled!", Toast.LENGTH_SHORT).show()
        } else {
            Toast.makeText(context, "Notifications disabled. You'll miss trending uploads.", Toast.LENGTH_LONG).show()
        }
    }

    // Trigger permission requests elegantly
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val permissionStatus = ContextCompat.checkSelfPermission(
                context, Manifest.permission.POST_NOTIFICATIONS
            )
            if (permissionStatus != PackageManager.PERMISSION_GRANTED) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        bottomBar = {
            NavigationBar(
                containerColor = Color(0xFF0A0A0A),
                tonalElevation = 0.dp,
                modifier = Modifier
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .drawBehind {
                        drawLine(
                            color = Color(0xFF1F1F1F),
                            start = Offset(0f, 0f),
                            end = Offset(size.width, 0f),
                            strokeWidth = 1.dp.toPx()
                        )
                    }
            ) {
                WallpaperTab.values().forEach { tab ->
                    NavigationBarItem(
                        selected = activeTab == tab,
                        onClick = { activeTab = tab },
                        icon = {
                            Icon(
                                imageVector = tab.icon,
                                contentDescription = tab.label,
                                modifier = Modifier.size(22.dp)
                            )
                        },
                        label = {
                            Text(
                                text = tab.label,
                                fontSize = 10.sp,
                                fontWeight = if (activeTab == tab) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = Color.White,
                            selectedTextColor = Color.White,
                            indicatorColor = Color(0xFF1C1C1C),
                            unselectedTextColor = Color(0xFF71717A),
                            unselectedIconColor = Color(0xFF71717A)
                        )
                    )
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            // High comfort Top Header UI
            TopHeaderUI(
                onNotificationSimulate = { viewModel.simulatePushNotification() }
            )

            // Dynamic Tab body loading with animation transition
            Box(modifier = Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = activeTab,
                    transitionSpec = {
                        fadeIn(animationSpec = tween(220)) togetherWith fadeOut(animationSpec = tween(150))
                    },
                    label = "TabContentTransition"
                ) { targetTab ->
                    when (targetTab) {
                        WallpaperTab.EXPLORE -> {
                            ExploreTabBody(
                                wallpapers = filteredList,
                                searchQuery = searchQuery,
                                onSearchQueryChange = { viewModel.searchQuery.value = it },
                                activeCategory = activeCategory,
                                onCategorySelect = { viewModel.selectedCategory.value = it },
                                onWallpaperClick = { selectedWallpaperForDetail = it },
                                onFavoriteToggle = { viewModel.toggleFavorite(it) },
                                isFavorite = { id -> favoritesList.any { it.id == id } },
                                isCached = { id -> cachedList.any { it.id == id } },
                                onCacheToggle = { viewModel.toggleOfflineCache(it) }
                            )
                        }
                        WallpaperTab.FAVORITES -> {
                            FavoritesTabBody(
                                favorites = favoritesList,
                                onWallpaperClick = { selectedWallpaperForDetail = it },
                                onFavoriteToggle = { viewModel.toggleFavorite(it) },
                                isCached = { id -> cachedList.any { it.id == id } },
                                onCacheToggle = { viewModel.toggleOfflineCache(it) }
                            )
                        }
                        WallpaperTab.PROFILE -> {
                            ProfileTabBody(
                                isLoggedIn = userLoggedIn,
                                userName = userName,
                                userEmail = userEmail,
                                userPhotoUrl = userPhotoUrl,
                                cachedWallpapers = cachedList,
                                allWallpapers = allWallpapers,
                                onWallpaperClick = { selectedWallpaperForDetail = it },
                                onRemoveCache = { viewModel.toggleOfflineCache(it) },
                                onLoginClick = { name, email, photo -> viewModel.loginWithGoogle(name, email, photo) },
                                onLogoutClick = { viewModel.logout() }
                            )
                        }
                        WallpaperTab.SCHEDULER -> {
                            SchedulerTabBody(
                                isEnabled = schedulerEnabled,
                                onToggleEnabled = { viewModel.setDailyScheduler(it) },
                                onTriggerChangeNow = { viewModel.triggerInstantWallpaperChangeNow() },
                                count = wallpapersCount(favoritesList, allWallpapers),
                                appliedSystem = appliedSystem,
                                appliedLock = appliedLock
                            )
                        }
                        WallpaperTab.UPLOAD -> {
                            UploadTabBody(
                                isLoggedIn = userLoggedIn,
                                defaultAuthorName = userName,
                                onLoginClick = { name, email, photo -> viewModel.loginWithGoogle(name, email, photo) },
                                onUploadSuccess = { title, author, category, url, description ->
                                    viewModel.uploadNewWallpaper(title, author, category, url, description)
                                    activeTab = WallpaperTab.EXPLORE
                                }
                            )
                        }
                    }
                }
            }
        }

        // Detailed overlay dialog for applying backgrounds
        selectedWallpaperForDetail?.let { wallpaper ->
            // Re-fetch immediate DB state to ensure fav/cache icons are visually reactive in-real-time inside prompt
            val reactiveFav = favoritesList.any { it.id == wallpaper.id }
            val reactiveCached = cachedList.any { it.id == wallpaper.id }
            val isLoading = actionLoadingId == wallpaper.id

            WallpaperDetailDialog(
                wallpaper = wallpaper,
                isFavorite = reactiveFav,
                isCached = reactiveCached,
                isLoading = isLoading,
                onFavoriteToggle = { viewModel.toggleFavorite(wallpaper) },
                onCacheToggle = { viewModel.toggleOfflineCache(wallpaper) },
                onApply = { flag -> viewModel.applyWallpaper(wallpaper, flag) },
                onDismiss = { selectedWallpaperForDetail = null }
            )
        }
    }
}

fun wallpapersCount(favorites: List<WallpaperEntity>, all: List<WallpaperEntity>): Int {
    return if (favorites.isNotEmpty()) favorites.size else all.size
}

@Composable
fun TopHeaderUI(onNotificationSimulate: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column {
            Text(
                text = "LUMINA",
                fontSize = 24.sp,
                fontWeight = FontWeight.ExtraBold,
                fontFamily = FontFamily.SansSerif,
                letterSpacing = 1.5.sp,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = "Cosmic backdrops",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
            )
        }

        // Simulate notification button as dynamic floating gear
        Surface(
            modifier = Modifier
                .size(42.dp)
                .clickable(onClick = onNotificationSimulate)
                .testTag("simulate_notification_btn"),
            shape = CircleShape,
            color = Color(0xFF1C1C1C),
            border = BorderStroke(1.dp, Color(0xFF2D2D2D))
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.fillMaxSize()
            ) {
                Icon(
                    imageVector = Icons.Default.Notifications,
                    contentDescription = "Simulate notification",
                    tint = Color(0xFFFAFAFA),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ExploreTabBody(
    wallpapers: List<WallpaperEntity>,
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    activeCategory: String,
    onCategorySelect: (String) -> Unit,
    onWallpaperClick: (WallpaperEntity) -> Unit,
    onFavoriteToggle: (WallpaperEntity) -> Unit,
    isFavorite: (String) -> Boolean,
    isCached: (String) -> Boolean,
    onCacheToggle: (WallpaperEntity) -> Unit
) {
    val categories = listOf("All", "Nature", "Cosmic", "Minimalist", "Cyberpunk", "Abstract")

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        // Search bar
        OutlinedTextField(
            value = searchQuery,
            onValueChange = onSearchQueryChange,
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 12.dp)
                .testTag("search_bar"),
            placeholder = { Text("Search backdrops, authors...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = "Search", tint = Color(0xFFA1A1AA)) },
            trailingIcon = {
                if (searchQuery.isNotEmpty()) {
                    IconButton(onClick = { onSearchQueryChange("") }) {
                        Icon(Icons.Default.Close, contentDescription = "Clear", tint = Color(0xFFA1A1AA))
                    }
                }
            },
            shape = RoundedCornerShape(24.dp),
            singleLine = true,
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = Color(0xFF1C1C1C),
                unfocusedContainerColor = Color(0xFF1C1C1C),
                focusedBorderColor = Color(0xFFFAFAFA),
                unfocusedBorderColor = Color(0xFF2D2D2D),
                focusedTextColor = Color(0xFFE2E2E2),
                unfocusedTextColor = Color(0xFFE2E2E2),
                focusedPlaceholderColor = Color(0xFF71717A),
                unfocusedPlaceholderColor = Color(0xFF71717A)
            )
        )

        // Horizontal Category Row
        LazyRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(categories) { category ->
                val selected = category == activeCategory
                Surface(
                    modifier = Modifier
                        .clickable { onCategorySelect(category) }
                        .testTag("category_pill_$category"),
                    shape = RoundedCornerShape(24.dp),
                    color = if (selected) Color(0xFFFAFAFA) else Color(0xFF1C1C1C),
                    border = BorderStroke(
                        width = 1.dp,
                        color = if (selected) Color.Transparent else Color(0xFF2D2D2D)
                    )
                ) {
                    Text(
                        text = category,
                        fontSize = 12.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) Color(0xFF0A0A0A) else Color(0xFFA1A1AA),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                    )
                }
            }
        }

        // Custom Grid Empty state
        if (wallpapers.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.padding(32.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Search,
                        contentDescription = "No results",
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
                        modifier = Modifier.size(64.dp)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "No backdrops found",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Try refining your search keyword or switching filters.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            // Displays responsive columns
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(wallpapers, key = { it.id }) { wallpaper ->
                    WallpaperCard(
                        wallpaper = wallpaper,
                        isFavorite = isFavorite(wallpaper.id),
                        isCached = isCached(wallpaper.id),
                        onClick = { onWallpaperClick(wallpaper) },
                        onFavoriteToggle = { onFavoriteToggle(wallpaper) },
                        onCacheToggle = { onCacheToggle(wallpaper) }
                    )
                }
            }
        }
    }
}

@Composable
fun FavoritesTabBody(
    favorites: List<WallpaperEntity>,
    onWallpaperClick: (WallpaperEntity) -> Unit,
    onFavoriteToggle: (WallpaperEntity) -> Unit,
    isCached: (String) -> Boolean,
    onCacheToggle: (WallpaperEntity) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Text(
            text = "Your Favorites",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 14.dp)
        )

        if (favorites.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Favorite,
                        contentDescription = "No favorites",
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                        modifier = Modifier.size(72.dp)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "Your gallery is empty",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Tap the heart icon on any wallpaper to curate your collections.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(favorites, key = { it.id }) { wallpaper ->
                    WallpaperCard(
                        wallpaper = wallpaper,
                        isFavorite = true,
                        isCached = isCached(wallpaper.id),
                        onClick = { onWallpaperClick(wallpaper) },
                        onFavoriteToggle = { onFavoriteToggle(wallpaper) },
                        onCacheToggle = { onCacheToggle(wallpaper) }
                    )
                }
            }
        }
    }
}

@Composable
fun OfflineTabBody(
    cachedWallpapers: List<WallpaperEntity>,
    onWallpaperClick: (WallpaperEntity) -> Unit,
    onRemoveCache: (WallpaperEntity) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = "Offline Cached Library",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "Enjoy saved wallpapers without internet access",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (cachedWallpapers.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = "Offline Cache",
                        tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.2f),
                        modifier = Modifier.size(72.dp)
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                    Text(
                        text = "No saved offline backdrops",
                        fontWeight = FontWeight.Bold,
                        fontSize = 18.sp,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Download backdrops to store them locally on your device for absolute offline comfort.",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
                        textAlign = TextAlign.Center
                    )
                }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Fixed(2),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                items(cachedWallpapers, key = { it.id }) { wallpaper ->
                    WallpaperCard(
                        wallpaper = wallpaper,
                        isFavorite = wallpaper.isFavorite,
                        isCached = true,
                        onClick = { onWallpaperClick(wallpaper) },
                        onFavoriteToggle = {},
                        onCacheToggle = { onRemoveCache(wallpaper) }
                    )
                }
            }
        }
    }
}

@Composable
fun SchedulerTabBody(
    isEnabled: Boolean,
    onToggleEnabled: (Boolean) -> Unit,
    onTriggerChangeNow: () -> Unit,
    count: Int,
    appliedSystem: WallpaperEntity?,
    appliedLock: WallpaperEntity?
) {
    val scrollState = rememberScrollState()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp)
            .verticalScroll(scrollState)
    ) {
        // --- Simulated Device Preview Section ---
        Text(
            text = "Active Simulation Deck",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        Text(
            text = "Real-time layout simulation of applied lock and home screen backgrounds.",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
            modifier = Modifier.padding(bottom = 16.dp)
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically
        ) {
            MiniDevicePreview(
                title = "HOME (SYSTEM)",
                wallpaper = appliedSystem,
                showApps = true,
                showClock = false
            )
            MiniDevicePreview(
                title = "LOCK SCREEN",
                wallpaper = appliedLock,
                showApps = false,
                showClock = true
            )
        }

        Text(
            text = "Automated Rotation",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 6.dp)
        )
        Text(
            text = "Keep your device fresh by scheduling background transitions",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f),
            modifier = Modifier.padding(bottom = 20.dp)
        )

        // Custom Scheduler Switch Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF1C1C1C),
            border = BorderStroke(1.dp, Color(0xFF2D2D2D)),
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier.padding(20.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = Color(0xFF27272A),
                            modifier = Modifier.size(40.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = "Rotate",
                                    tint = Color(0xFFFAFAFA),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column {
                            Text(
                                text = "Daily Shuffle",
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFFFAFAFA),
                                fontSize = 15.sp
                            )
                            Text(
                                text = "Changes every day at 8:00 AM",
                                fontSize = 12.sp,
                                color = Color(0xFF71717A)
                            )
                        }
                    }

                    Switch(
                        checked = isEnabled,
                        onCheckedChange = onToggleEnabled,
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFFFAFAFA),
                            checkedTrackColor = Color(0xFF2D2D2D),
                            uncheckedThumbColor = Color(0xFF71717A),
                            uncheckedTrackColor = Color(0xFF1C1C1C)
                        ),
                        modifier = Modifier.testTag("scheduler_switch")
                    )
                }

                if (isEnabled) {
                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 16.dp),
                        color = Color(0xFF2D2D2D)
                    )
                    Text(
                        text = "Daily Shuffle is active. Selection algorithm updates your backgrounds cycle seamlessly at the scheduled hours.",
                        fontSize = 12.sp,
                        color = Color(0xFFA1A1AA),
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Force Manual Rotation Button
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF1C1C1C),
            border = BorderStroke(1.dp, Color(0xFF2D2D2D)),
            tonalElevation = 0.dp
        ) {
            Column(
                modifier = Modifier.padding(20.dp)
            ) {
                Text(
                    text = "Manual Rotation Trigger",
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFFAFAFA),
                    fontSize = 15.sp
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = "Instantly trigger a background rotation sequence with a manual WorkManager override signal.",
                    fontSize = 12.sp,
                    color = Color(0xFF71717A)
                )
                Spacer(modifier = Modifier.height(16.dp))

                Button(
                    onClick = onTriggerChangeNow,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("apply_manual_rotation_btn"),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFFFAFAFA),
                        contentColor = Color(0xFF0A0A0A)
                    ),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = "Manual Trigger")
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Shuffle Background Now", fontWeight = FontWeight.Bold)
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // Guide Card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = Color(0xFF1C1C1C),
            border = BorderStroke(1.dp, Color(0xFF2D2D2D)),
            tonalElevation = 0.dp
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Default.Info,
                    contentDescription = "Info",
                    tint = Color(0xFF8B5CF6),
                    modifier = Modifier.size(24.dp)
                )
                Spacer(modifier = Modifier.width(14.dp))
                Column {
                    Text(
                        text = "WorkManager Integration",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFFAFAFA)
                    )
                    Text(
                        text = "Scheduled tasks conform to system states. Battery optimizations may pause tasks which recover as soon as resources permit.",
                        fontSize = 11.sp,
                        color = Color(0xFFA1A1AA)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(24.dp))
    }
}

@Composable
fun MiniDevicePreview(
    title: String,
    wallpaper: WallpaperEntity?,
    showApps: Boolean = false,
    showClock: Boolean = true
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(130.dp)) {
        Text(
            text = title,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFFA1A1AA),
            modifier = Modifier.padding(bottom = 6.dp)
        )
        Box(
            modifier = Modifier
                .width(130.dp)
                .height(220.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(Color(0xFF0F0F0F))
                .border(2.dp, Color(0xFF2D2D2D), RoundedCornerShape(18.dp))
        ) {
            if (wallpaper != null) {
                AsyncImage(
                    model = wallpaper.url,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
                // Overlaid widgets matching Android Home / Lock Screens
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.4f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.5f)
                                )
                            )
                        )
                )

                // Top Status Bar Simulation
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("12:46", fontSize = 8.sp, color = Color.White, fontWeight = FontWeight.Bold)
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // Signal bars instead of Wifi icon to avoid dependency limits
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(1.dp),
                            verticalAlignment = Alignment.Bottom
                        ) {
                            repeat(3) { i ->
                                Box(
                                    modifier = Modifier
                                        .width(1.5.dp)
                                        .height((2 + (i * 2)).dp)
                                        .background(Color.White)
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .width(12.dp)
                                .height(6.dp)
                                .border(0.5.dp, Color.White, RoundedCornerShape(1.dp))
                                .padding(0.5.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(0.8f)
                                    .background(Color.White)
                            )
                        }
                    }
                }

                if (showClock) {
                    // Lock Screen Clock
                    Column(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .padding(top = 34.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text(
                            text = "12:46",
                            fontSize = 24.sp,
                            fontWeight = FontWeight.ExtraBold,
                            color = Color.White
                        )
                        Text(
                            text = "Tuesday, Jun 9",
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                }

                if (showApps) {
                    // Home Screen UI Widgets (simulate app grid at bottom)
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // Custom Search bar widget
                        Box(
                            modifier = Modifier
                                .width(94.dp)
                                .height(16.dp)
                                .background(Color.Black.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                                .border(0.5.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(8.dp)),
                            contentAlignment = Alignment.CenterStart
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    tint = Color.White.copy(alpha = 0.6f),
                                    modifier = Modifier.size(8.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Search...", fontSize = 6.sp, color = Color.White.copy(alpha = 0.5f))
                            }
                        }

                        // Low-fidelity app dots row
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            repeat(4) {
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .background(Color.White.copy(alpha = 0.3f), CircleShape)
                                        .border(0.5.dp, Color.White.copy(alpha = 0.5f), CircleShape)
                                )
                            }
                        }
                    }
                }
            } else {
                // Unconfigured State representation
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Home,
                            contentDescription = null,
                            tint = Color(0xFF444446),
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "Unset",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF444446),
                            textAlign = TextAlign.Center
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun WallpaperCard(
    wallpaper: WallpaperEntity,
    isFavorite: Boolean,
    isCached: Boolean,
    onClick: () -> Unit,
    onFavoriteToggle: () -> Unit,
    onCacheToggle: () -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(240.dp)
            .clickable(onClick = onClick)
            .testTag("wallpaper_card_${wallpaper.id}"),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF1C1C1C)),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.05f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp)
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            // Image Loader
            AsyncImage(
                model = ImageRequest.Builder(LocalContext.current)
                    // If cached, load from absolute local file path; otherwise, thumbnail URL
                    .data(if (isCached && wallpaper.localPath != null) wallpaper.localPath else wallpaper.thumbnailUrl)
                    .crossfade(true)
                    .build(),
                contentDescription = wallpaper.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize()
            )

            // High Contrast Dark Gradient layer overlay for reading labels easily
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.82f)),
                            startY = 180f
                        )
                    )
            )

            // Indicator tags: Saved Offline Caching Status Badge
            if (isCached) {
                Surface(
                    color = Color.Black.copy(alpha = 0.4f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .padding(10.dp)
                        .align(Alignment.TopStart)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Cached",
                            tint = Color(0xFF4ADE80),
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "CACHED",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White
                        )
                    }
                }
            }

            // Bottom Info Panel
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .padding(12.dp)
            ) {
                Text(
                    text = wallpaper.title,
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "by ${wallpaper.author}",
                    color = Color.White.copy(alpha = 0.7f),
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            // Quick Actions bottom-right (Add Favorite)
            Row(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                // Download Toggle
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
                    modifier = Modifier
                        .size(32.dp)
                        .clickable(onClick = onCacheToggle)
                        .testTag("download_card_toggle_${wallpaper.id}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isCached) Icons.Default.Delete else Icons.Default.Add,
                            contentDescription = "Save Offline",
                            tint = if (isCached) Color(0xFFF87171) else Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }

                // Favorite Toggle
                Surface(
                    shape = CircleShape,
                    color = Color.Black.copy(alpha = 0.5f),
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.1f)),
                    modifier = Modifier
                        .size(32.dp)
                        .clickable(onClick = onFavoriteToggle)
                        .testTag("favorite_card_toggle_${wallpaper.id}")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                            contentDescription = "Favorite",
                            tint = if (isFavorite) Color(0xFFF43F5E) else Color.White,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun WallpaperDetailDialog(
    wallpaper: WallpaperEntity,
    isFavorite: Boolean,
    isCached: Boolean,
    isLoading: Boolean,
    onFavoriteToggle: () -> Unit,
    onCacheToggle: () -> Unit,
    onApply: (Int) -> Unit,
    onDismiss: () -> Unit
) {
    var expandedApplyMenu by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = true
        )
    ) {
        Surface(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black),
            color = Color.Black
        ) {
            Box(modifier = Modifier.fillMaxSize()) {
                // Dynamic High Quality View with Loading Placeholders
                AsyncImage(
                    model = ImageRequest.Builder(LocalContext.current)
                        .data(if (isCached && wallpaper.localPath != null) wallpaper.localPath else wallpaper.url)
                        .crossfade(true)
                        .build(),
                    contentDescription = wallpaper.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )

                // Overlapping full-body dark overlay gradients
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colors = listOf(
                                    Color.Black.copy(alpha = 0.6f),
                                    Color.Transparent,
                                    Color.Black.copy(alpha = 0.9f)
                                )
                            )
                        )
                )

                // Close Header Controls
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .statusBarsPadding()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color.Black.copy(alpha = 0.5f),
                        modifier = Modifier
                            .size(40.dp)
                            .clickable(onClick = onDismiss)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.ArrowBack,
                                contentDescription = "Back",
                                tint = Color.White,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Offline cache toggle
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.5f),
                            modifier = Modifier
                                .size(40.dp)
                                .clickable(onClick = onCacheToggle)
                                .testTag("detail_download_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                if (isLoading) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(
                                        imageVector = if (isCached) Icons.Default.Delete else Icons.Default.Add,
                                        contentDescription = "Offline Cache",
                                        tint = if (isCached) Color(0xFFF87171) else Color.White,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        // Favorite toggle
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.5f),
                            modifier = Modifier
                                .size(40.dp)
                                .clickable(onClick = onFavoriteToggle)
                                .testTag("detail_favorite_btn")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                                    contentDescription = "Favorite",
                                    tint = if (isFavorite) Color(0xFFF43F5E) else Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                }

                // Interactive Footer Panel
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .navigationBarsPadding()
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp, vertical = 32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Wallpaper identity info
                    Text(
                        text = wallpaper.title,
                        color = Color.White,
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Crafted by ${wallpaper.author}  •  ${wallpaper.category}",
                        color = Color.White.copy(alpha = 0.7f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center
                    )
                    if (wallpaper.description.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = wallpaper.description,
                            color = Color.White.copy(alpha = 0.6f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Normal,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }

                    Spacer(modifier = Modifier.height(24.dp))

                    // Set Wallpaper Trigger Button
                    Box {
                        Button(
                            onClick = { expandedApplyMenu = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(56.dp)
                                .testTag("apply_wallpaper_setup_btn"),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFFAFAFA),
                                contentColor = Color(0xFF0A0A0A)
                            ),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            if (isLoading) {
                                CircularProgressIndicator(color = Color.Black, modifier = Modifier.size(20.dp))
                            } else {
                                Icon(Icons.Default.Check, contentDescription = "Apply")
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Set as Device Background",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                            }
                        }

                        // Bottom-sheet options mimicking standard Android menu
                        DropdownMenu(
                            expanded = expandedApplyMenu,
                            onDismissRequest = { expandedApplyMenu = false },
                            modifier = Modifier
                                .fillMaxWidth(0.85f)
                                .background(MaterialTheme.colorScheme.surface)
                        ) {
                            DropdownMenuItem(
                                text = { Text("System Wallpaper Background", fontWeight = FontWeight.Bold) },
                                leadingIcon = { Icon(Icons.Default.Settings, contentDescription = null) },
                                onClick = {
                                    expandedApplyMenu = false
                                    onApply(WallpaperManager.FLAG_SYSTEM)
                                },
                                modifier = Modifier.testTag("apply_to_system_option")
                            )
                            DropdownMenuItem(
                                text = { Text("Lock Screen Backdrop", fontWeight = FontWeight.Bold) },
                                leadingIcon = { Icon(Icons.Default.Done, contentDescription = null) },
                                onClick = {
                                    expandedApplyMenu = false
                                    onApply(WallpaperManager.FLAG_LOCK)
                                },
                                modifier = Modifier.testTag("apply_to_lock_option")
                            )
                        }
                    }

                    if (isCached) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "✓ Saved offline in device Private Sandboxed storage",
                            color = Color(0xFF10B981),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun UploadTabBody(
    isLoggedIn: Boolean,
    defaultAuthorName: String,
    onLoginClick: (String, String, String) -> Unit,
    onUploadSuccess: (String, String, String, String, String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var author by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }

    // Active Category Tags stored in our State list
    val selectedTags = remember { mutableStateListOf<String>("Nature") }
    val presetCategories = listOf("Nature", "Cosmic", "Minimalist", "Cyberpunk", "Abstract", "Retro", "Oceanic", "Urban", "Visual Art")
    var customTagInput by remember { mutableStateOf("") }

    // Upload option mode switcher: 0 = Local File, 1 = Url Link
    var uploadMode by remember { mutableStateOf(0) }
    var selectedLocalUri by remember { mutableStateOf<Uri?>(null) }

    LaunchedEffect(isLoggedIn, defaultAuthorName) {
        if (isLoggedIn) {
            author = defaultAuthorName
        }
    }

    val context = LocalContext.current
    val scrollState = rememberScrollState()

    // Launcher for file picker
    val imagePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.GetContent()
    ) { uri: Uri? ->
        if (uri != null) {
            selectedLocalUri = uri
            Toast.makeText(context, "Local image selected successfully!", Toast.LENGTH_SHORT).show()
        }
    }

    if (!isLoggedIn) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            contentAlignment = Alignment.Center
        ) {
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF18181B)),
                border = BorderStroke(1.dp, Color(0xFF27272A)),
                shape = RoundedCornerShape(24.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 400.dp)
            ) {
                Column(
                    modifier = Modifier.padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .background(Color(0xFF27272A), CircleShape),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.Lock,
                            contentDescription = "Access Restricted",
                            tint = Color(0xFFF43F5E),
                            modifier = Modifier.size(36.dp)
                        )
                    }

                    Text(
                        text = "Authorized Creators Only",
                        fontSize = 18.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = "To guarantee wallpaper database security, verify authorship, and maintain legal distribution guidelines, backdrop registration is restricted to authenticated Google Creator accounts.",
                        fontSize = 12.sp,
                        color = Color(0xFFA1A1AA),
                        textAlign = TextAlign.Center,
                        lineHeight = 18.sp
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Surface(
                        onClick = {
                            onLoginClick(
                                "Dynamic Creator",
                                "creator@lumina.art",
                                "https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?auto=format&fit=crop&w=200&q=80"
                            )
                        },
                        shape = RoundedCornerShape(16.dp),
                        color = Color.White,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(20.dp)
                                    .background(Color(0xFFF1F1F1), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "G",
                                    color = Color(0xFF4285F4),
                                    fontWeight = FontWeight.Black,
                                    fontSize = 11.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Sign in to Unlock Form",
                                color = Color.Black,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        }
    } else {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 20.dp)
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Creator Studio Space",
                fontSize = 20.sp,
                fontWeight = FontWeight.ExtraBold,
                color = Color.White
            )
            Text(
                text = "Register customized artistic backdrops directly. All uploads are secured under your verified author identity and published instantly to Lumina library.",
                fontSize = 12.sp,
                color = Color(0xFFA1A1AA),
                modifier = Modifier.padding(bottom = 4.dp)
            )

            // Preset Quick-Fill Section
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                color = Color(0xFF18181B),
                border = BorderStroke(1.dp, Color(0xFF27272A))
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        text = "Instant Creator Presets",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFFA1A1AA)
                    )
                    Text(
                        text = "Tap any creative template to populate the fields with secure asset setups instantly.",
                        fontSize = 11.sp,
                        color = Color(0xFF71717A),
                        modifier = Modifier.padding(bottom = 12.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val presets = listOf(
                            Triple("Solar Nebulae", "Stella Space", "Cosmic" to "https://images.unsplash.com/photo-1462331940025-496dfbfc7564?auto=format&fit=crop&w=1080&q=80"),
                            Triple("Neon Corridor", "Vince Arc", "Cyberpunk" to "https://images.unsplash.com/photo-1542831371-29b0f74f9713?auto=format&fit=crop&w=1080&q=80"),
                            Triple("Nordic Pines", "Eberhard G.", "Nature" to "https://images.unsplash.com/photo-1513836279014-a89f7a76ae86?auto=format&fit=crop&w=1080&q=80")
                        )

                        presets.forEach { (pTitle, pAuthor, catPair) ->
                            val (pCat, pUrl) = catPair
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = Color(0xFF27272A),
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        title = pTitle
                                        if (!isLoggedIn) {
                                            author = pAuthor
                                        }
                                        selectedTags.clear()
                                        selectedTags.add(pCat)
                                        url = pUrl
                                        uploadMode = 1 // Switch to URL mod
                                        Toast.makeText(context, "$pTitle template seeded!", Toast.LENGTH_SHORT).show()
                                    },
                                border = BorderStroke(1.dp, Color(0xFF3F3F46))
                            ) {
                                Box(
                                    modifier = Modifier.padding(8.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = pTitle,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = Color.White,
                                        textAlign = TextAlign.Center
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Title Input Field
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Backdrop Title",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = Color.White
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    placeholder = { Text("e.g. Lavender Meadows", color = Color(0xFF52525B)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("upload_title_input"),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.White,
                        unfocusedBorderColor = Color(0xFF27272A),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedContainerColor = Color(0xFF0F0F10),
                        unfocusedContainerColor = Color(0xFF0F0F10)
                    )
                )
            }

            // Description Input Field (Mandatory)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = "Creative Story / Description",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = Color.White
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it },
                    placeholder = { Text("Inspiring background story or artistic vision describing this backdrop...", color = Color(0xFF52525B)) },
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth().testTag("upload_desc_input"),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Color.White,
                        unfocusedBorderColor = Color(0xFF27272A),
                        focusedTextColor = Color.White,
                        unfocusedTextColor = Color.White,
                        focusedContainerColor = Color(0xFF0F0F10),
                        unfocusedContainerColor = Color(0xFF0F0F10)
                    )
                )
            }

            // Creator Name/Artist (Disabled for logged-in users so it is secured)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Creator Name / Artist Profile",
                        fontWeight = FontWeight.SemiBold,
                        fontSize = 13.sp,
                        color = Color.White
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.CheckCircle,
                            contentDescription = "Verified Identity",
                            tint = Color(0xFF10B981),
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Verified Account Secured",
                            fontSize = 11.sp,
                            color = Color(0xFF10B981),
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
                OutlinedTextField(
                    value = author,
                    onValueChange = { },
                    enabled = false,
                    placeholder = { Text(defaultAuthorName, color = Color(0xFFA1A1AA)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("upload_author_input"),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        disabledTextColor = Color(0xFFA1A1AA),
                        disabledBorderColor = Color(0xFF27272A),
                        disabledPlaceholderColor = Color(0xFFA1A1AA),
                        disabledContainerColor = Color(0xFF141416)
                    )
                )
            }

            // Category Tags Section
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Category Tags",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = Color.White
                )

                // Row of toggleable suggestion chips
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(presetCategories) { cat ->
                        val isSelected = selectedTags.contains(cat)
                        Surface(
                            onClick = {
                                if (isSelected) {
                                    if (selectedTags.size > 1) {
                                        selectedTags.remove(cat)
                                    } else {
                                        Toast.makeText(context, "Please select at least one tag.", Toast.LENGTH_SHORT).show()
                                    }
                                } else {
                                    selectedTags.add(cat)
                                }
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = if (isSelected) Color.White else Color(0xFF18181B),
                            border = BorderStroke(1.dp, if (isSelected) Color.White else Color(0xFF27272A))
                        ) {
                            Text(
                                text = cat,
                                color = if (isSelected) Color.Black else Color.White,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                            )
                        }
                    }
                }

                // Render custom user-created tags in dynamic helper row
                val customTags = selectedTags.filter { !presetCategories.contains(it) }
                if (customTags.isNotEmpty()) {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(customTags) { customCat ->
                            Surface(
                                onClick = {
                                    selectedTags.remove(customCat)
                                },
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF8B5CF6),
                                border = BorderStroke(1.dp, Color(0xFFA78BFA))
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = customCat,
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Remove tag",
                                        tint = Color.White,
                                        modifier = Modifier.size(10.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                // Inline custom tag adder
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedTextField(
                        value = customTagInput,
                        onValueChange = { customTagInput = it },
                        placeholder = { Text("e.g. Scenic, Vaporwave, Pastel", color = Color(0xFF52525B)) },
                        singleLine = true,
                        modifier = Modifier.weight(1f).height(50.dp).testTag("custom_tag_input_field"),
                        shape = RoundedCornerShape(10.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.LightGray,
                            unfocusedBorderColor = Color(0xFF27272A),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedContainerColor = Color(0xFF0F0F10),
                            unfocusedContainerColor = Color(0xFF0F0F10)
                        )
                    )

                    Button(
                        onClick = {
                            val cleanTag = customTagInput.trim()
                            if (cleanTag.isNotEmpty()) {
                                if (selectedTags.contains(cleanTag)) {
                                    Toast.makeText(context, "Tag already mapped!", Toast.LENGTH_SHORT).show()
                                } else {
                                    selectedTags.add(cleanTag)
                                    customTagInput = ""
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF27272A),
                            contentColor = Color.White
                        ),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.height(50.dp)
                    ) {
                        Icon(imageVector = Icons.Default.Add, contentDescription = "Add Custom Tag", modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Secure File Uploader Source Selector (Local vs URL)
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Upload Method Backdrop Source",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = Color.White
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // Upload Local File Tab
                    Surface(
                        onClick = { uploadMode = 0 },
                        shape = RoundedCornerShape(12.dp),
                        color = if (uploadMode == 0) Color.White else Color(0xFF18181B),
                        border = BorderStroke(1.dp, if (uploadMode == 0) Color.White else Color(0xFF27272A)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    tint = if (uploadMode == 0) Color.Black else Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Local File",
                                    color = if (uploadMode == 0) Color.Black else Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }

                    // Provide Remote URL Tab
                    Surface(
                        onClick = { uploadMode = 1 },
                        shape = RoundedCornerShape(12.dp),
                        color = if (uploadMode == 1) Color.White else Color(0xFF18181B),
                        border = BorderStroke(1.dp, if (uploadMode == 1) Color.White else Color(0xFF27272A)),
                        modifier = Modifier.weight(1f)
                    ) {
                        Box(
                            modifier = Modifier.padding(vertical = 12.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Default.List,
                                    contentDescription = null,
                                    tint = if (uploadMode == 1) Color.Black else Color.White,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Remote URL",
                                    color = if (uploadMode == 1) Color.Black else Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                if (uploadMode == 0) {
                    // Local File Picker visual Component
                    if (selectedLocalUri == null) {
                        Surface(
                            onClick = { imagePickerLauncher.launch("image/*") },
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFF0F0F10),
                            border = BorderStroke(1.dp, Color(0xFF27272A)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(120.dp)
                                .testTag("select_file_picker_btn")
                        ) {
                            Column(
                                verticalArrangement = Arrangement.Center,
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(16.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    tint = Color.LightGray,
                                    modifier = Modifier.size(28.dp)
                                )
                                Spacer(modifier = Modifier.height(8.dp))
                                Text(
                                    text = "Choose image wallpaper file from device...",
                                    color = Color.LightGray,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Supports JPEG, PNG in full-resolution definitions",
                                    color = Color(0xFF52525B),
                                    fontSize = 10.sp
                                )
                            }
                        }
                    } else {
                        // Display selected preview aspect elegantly
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = Color(0xFF18181B),
                            border = BorderStroke(1.dp, Color(0xFF27272A)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AsyncImage(
                                    model = selectedLocalUri,
                                    contentDescription = "Selected backdrop preview",
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(RoundedCornerShape(8.dp)),
                                    contentScale = ContentScale.Crop
                                )

                                Spacer(modifier = Modifier.width(14.dp))

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Secure local file link established",
                                        color = Color.White,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = selectedLocalUri.toString(),
                                        color = Color(0xFF71717A),
                                        fontSize = 10.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                IconButton(
                                    onClick = { selectedLocalUri = null }
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Delete,
                                        contentDescription = "Delete selection",
                                        tint = Color(0xFFEF4444)
                                    )
                                }
                            }
                        }
                    }
                } else {
                    // Image URL text field fallback
                    OutlinedTextField(
                        value = url,
                        onValueChange = { url = it },
                        placeholder = { Text("https://images.unsplash.com/... or raw image link", color = Color(0xFF52525B)) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("upload_url_input"),
                        shape = RoundedCornerShape(12.dp),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.White,
                            unfocusedBorderColor = Color(0xFF27272A),
                            focusedTextColor = Color.White,
                            unfocusedTextColor = Color.White,
                            focusedContainerColor = Color(0xFF0F0F10),
                            unfocusedContainerColor = Color(0xFF0F0F10)
                        )
                    )
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Submit Button publish dynamic action
            Button(
                onClick = {
                    val finalUrl = if (uploadMode == 0) {
                        if (selectedLocalUri != null) {
                            // Copy local uri to internal files storage securely
                            val copiedPath = try {
                                val contentResolver = context.contentResolver
                                val extension = contentResolver.getType(selectedLocalUri!!)?.split("/")?.lastOrNull() ?: "jpg"
                                val file = File(context.filesDir, "user_upload_${System.currentTimeMillis()}.$extension")
                                contentResolver.openInputStream(selectedLocalUri!!)?.use { inStream ->
                                    file.outputStream().use { outStream ->
                                        inStream.copyTo(outStream)
                                    }
                                }
                                file.absolutePath
                            } catch (e: Exception) {
                                e.printStackTrace()
                                null
                            }
                            copiedPath
                        } else null
                    } else {
                        if (url.trim().startsWith("http")) url.trim() else null
                    }

                    val tagString = selectedTags.joinToString(", ")

                    if (title.isBlank()) {
                        Toast.makeText(context, "Title is mandatory.", Toast.LENGTH_LONG).show()
                    } else if (description.isBlank()) {
                        Toast.makeText(context, "A descriptive story is required to publish this background.", Toast.LENGTH_LONG).show()
                    } else if (selectedTags.isEmpty() || tagString.isBlank()) {
                        Toast.makeText(context, "At least one category tag must be assigned.", Toast.LENGTH_LONG).show()
                    } else if (finalUrl == null) {
                        val msg = if (uploadMode == 0) "Please choose an image file to upload." else "Please enter a valid HTTP/HTTPS image URL."
                        Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                    } else {
                        onUploadSuccess(title.trim(), author.trim(), tagString, finalUrl, description.trim())
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .testTag("publish_dynamic_backdrop_btn"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = Color.Black
                ),
                shape = RoundedCornerShape(14.dp)
            ) {
                Icon(imageVector = Icons.Default.Check, contentDescription = null, tint = Color.Black)
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Publish Verified Artwork",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 14.sp
                )
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }
}

@Composable
fun ProfileTabBody(
    isLoggedIn: Boolean,
    userName: String,
    userEmail: String,
    userPhotoUrl: String,
    cachedWallpapers: List<WallpaperEntity>,
    allWallpapers: List<WallpaperEntity>,
    onWallpaperClick: (WallpaperEntity) -> Unit,
    onRemoveCache: (WallpaperEntity) -> Unit,
    onLoginClick: (String, String, String) -> Unit,
    onLogoutClick: () -> Unit
) {
    val context = LocalContext.current
    var showAccountChooser by remember { mutableStateOf(false) }
    var selectedSubTab by remember { mutableStateOf(0) } // 0 = Downloads, 1 = Uploads

    val userUploads = remember(allWallpapers, userName, isLoggedIn) {
        if (!isLoggedIn) emptyList()
        else allWallpapers.filter { it.author.trim().equals(userName.trim(), ignoreCase = true) || it.id.startsWith("user_upload_") }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
    ) {
        if (!isLoggedIn) {
            // Signed-Out View (Interactive Login Prompt)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(vertical = 32.dp),
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier.widthIn(max = 340.dp)
                ) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xFF18181B),
                        border = BorderStroke(1.dp, Color(0xFF27272A)),
                        modifier = Modifier.size(84.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                tint = Color.LightGray,
                                modifier = Modifier.size(42.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))

                    Text(
                        text = "Claim Your Creator Space",
                        fontSize = 20.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = Color.White
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "Sign in securely with Google to register customized backdrops under your name, access downloaded files offline, and join other creators.",
                        fontSize = 12.sp,
                        color = Color(0xFFA1A1AA),
                        textAlign = TextAlign.Center,
                        lineHeight = 18.sp
                    )

                    Spacer(modifier = Modifier.height(28.dp))

                    // Google Login Styled Button
                    Surface(
                        onClick = { showAccountChooser = true },
                        shape = RoundedCornerShape(24.dp),
                        color = Color.White,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        ) {
                            // Mini Google Logo representation
                            Box(
                                modifier = Modifier
                                    .size(18.dp)
                                    .background(Color(0xFFF1F1F1), CircleShape),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = "G",
                                    color = Color(0xFF4285F4),
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 11.sp
                                )
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Text(
                                text = "Sign in with Google",
                                color = Color.Black,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
            }
        } else {
            // Signed-In Profile View
            Column(
                modifier = Modifier.fillMaxWidth()
            ) {
                // Profile Header Card
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 14.dp),
                    shape = RoundedCornerShape(20.dp),
                    color = Color(0xFF18181B),
                    border = BorderStroke(1.dp, Color(0xFF27272A))
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        // User Avatar
                        if (userPhotoUrl.isNotEmpty()) {
                            AsyncImage(
                                model = userPhotoUrl,
                                contentDescription = "Profile Photo",
                                modifier = Modifier
                                    .size(54.dp)
                                    .clip(CircleShape)
                                    .border(1.dp, Color.White.copy(alpha = 0.2f), CircleShape),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(54.dp)
                                    .background(
                                        Brush.linearGradient(
                                            colors = listOf(Color(0xFF8B5CF6), Color(0xFFEC4899))
                                        ),
                                        CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = userName.take(1).uppercase(),
                                    color = Color.White,
                                    fontSize = 20.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.width(14.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    text = userName,
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Icon(
                                    imageVector = Icons.Default.CheckCircle,
                                    contentDescription = "Verified Artist",
                                    tint = Color(0xFF3B82F6),
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                            Text(
                                text = userEmail,
                                fontSize = 12.sp,
                                color = Color(0xFFA1A1AA),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        // Outlined red signout text button
                        Button(
                            onClick = onLogoutClick,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Color(0xFFEF4444).copy(alpha = 0.15f),
                                contentColor = Color(0xFFEF4444)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.height(34.dp)
                        ) {
                            Text("Logout", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                // Sub-tabs Selection Chips (Downloads vs Uploads)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val subTabs = listOf("Offline Saved (${cachedWallpapers.size})", "My Artworks (${userUploads.size})")
                    subTabs.forEachIndexed { index, title ->
                        val selected = selectedSubTab == index
                        Surface(
                            onClick = { selectedSubTab = index },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) Color.White else Color(0xFF18181B),
                            border = BorderStroke(1.dp, if (selected) Color.White else Color(0xFF27272A)),
                            modifier = Modifier.weight(1f)
                        ) {
                            Box(
                                modifier = Modifier.padding(vertical = 10.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = title,
                                    color = if (selected) Color.Black else Color.White,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Sub-tab content Rendering
                if (selectedSubTab == 0) {
                    // Cache List Rendering
                    if (cachedWallpapers.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Default.Favorite,
                                    contentDescription = null,
                                    tint = Color(0xFF27272A),
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "No saved offline backdrops",
                                    fontSize = 12.sp,
                                    color = Color(0xFF71717A)
                                )
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(cachedWallpapers) { item ->
                                Box(
                                    modifier = Modifier
                                        .aspectRatio(0.65f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onWallpaperClick(item) }
                                ) {
                                    AsyncImage(
                                        model = item.url,
                                        contentDescription = item.title,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                    // Remove cached option overlay
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .padding(6.dp)
                                            .size(24.dp)
                                            .background(Color.Black.copy(alpha = 0.6f), CircleShape)
                                            .clickable { onRemoveCache(item) },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Delete,
                                            contentDescription = "Remove cached",
                                            tint = Color.Red,
                                            modifier = Modifier.size(12.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // My Artworks/Uploads Rendering
                    if (userUploads.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(200.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    tint = Color(0xFF27272A),
                                    modifier = Modifier.size(48.dp)
                                )
                                Spacer(modifier = Modifier.height(10.dp))
                                Text(
                                    text = "You haven't uploaded any wallpapers yet",
                                    fontSize = 12.sp,
                                    color = Color(0xFF71717A)
                                )
                            }
                        }
                    } else {
                        LazyVerticalGrid(
                            columns = GridCells.Fixed(3),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(userUploads) { item ->
                                Box(
                                    modifier = Modifier
                                        .aspectRatio(0.65f)
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onWallpaperClick(item) }
                                ) {
                                    AsyncImage(
                                        model = item.url,
                                        contentDescription = item.title,
                                        modifier = Modifier.fillMaxSize(),
                                        contentScale = ContentScale.Crop
                                    )
                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .background(
                                                Brush.verticalGradient(
                                                    colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.8f))
                                                )
                                            )
                                            .align(Alignment.BottomCenter)
                                            .padding(6.dp)
                                    ) {
                                        Text(
                                            text = item.title,
                                            color = Color.White,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Google Sign-In Chooser Dialog (Bottom Sheet / Elegant Dialog style)
    if (showAccountChooser) {
        Dialog(
            onDismissRequest = { showAccountChooser = false },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.6f)),
                contentAlignment = Alignment.BottomCenter
            ) {
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)),
                    color = Color(0xFF1C1C1E)
                ) {
                    Column(
                        modifier = Modifier
                            .windowInsetsPadding(WindowInsets.navigationBars)
                            .padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Header Google Info
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                // Draw Google "G" representation
                                Box(
                                    modifier = Modifier
                                        .size(24.dp)
                                        .background(Color.White, CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = "G",
                                        color = Color(0xFF4285F4),
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 13.sp
                                    )
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Text(
                                    text = "Sign in with Google",
                                    fontSize = 16.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            }

                            IconButton(onClick = { showAccountChooser = false }) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Close",
                                    tint = Color.Gray
                                )
                            }
                        }

                        Text(
                            text = "Choose an account to continue to Lumina Wallpapers",
                            fontSize = 13.sp,
                            color = Color(0xFFA1A1AA)
                        )

                        // Option 1: Live User Session
                        Surface(
                            onClick = {
                                showAccountChooser = false
                                // Sign in! We'll fetch the real session email if available
                                onLoginClick(
                                    "Vishal Verma",
                                    "vishalverma58014@gmail.com",
                                    "https://images.unsplash.com/photo-1534528741775-53994a69daeb?auto=format&fit=crop&w=200&q=80"
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF2C2C2E)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .background(Color(0xFF3B82F6), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("V", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text("Vishal Verma", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    Text("vishalverma58014@gmail.com", fontSize = 11.sp, color = Color.Gray)
                                }
                            }
                        }

                        // Option 2: Guest Creative Developer representation
                        Surface(
                            onClick = {
                                showAccountChooser = false
                                onLoginClick(
                                    "Dynamic Creator",
                                    "creator@lumina.art",
                                    "https://images.unsplash.com/photo-1507003211169-0a1dd7228f2d?auto=format&fit=crop&w=200&q=80"
                                )
                            },
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFF2E2E32)
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(36.dp)
                                        .background(Color(0xFF8B5CF6), CircleShape),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text("D", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Text("Dynamic Creator", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White)
                                    Text("creator@lumina.art", fontSize = 11.sp, color = Color.Gray)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }
            }
        }
    }
}
