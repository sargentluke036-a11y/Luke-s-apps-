package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.LocalOffer
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.data.Gig
import com.example.data.GigRepository
import com.example.data.ServiceOffering
import com.example.data.UiState
import com.example.data.UserProfile
import com.example.ui.GigViewModel
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOutUser
import com.example.ui.components.GigEditorSheet
import com.example.ui.components.ServiceEditorSheet
import com.example.ui.components.ShareRequestSheet
import com.example.ui.screens.GigsScreen
import com.example.ui.screens.OverviewScreen
import com.example.ui.screens.ServicesScreen
import com.example.ui.screens.SettingsScreen
import com.example.ui.theme.GigLedgerTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch

enum class AppDestination(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
) {
    OVERVIEW("overview", R.string.nav_overview, Icons.Filled.Home, Icons.Outlined.Home),
    GIGS("gigs", R.string.nav_gigs, Icons.Filled.ReceiptLong, Icons.Outlined.ReceiptLong),
    SERVICES("services", R.string.nav_services, Icons.Filled.LocalOffer, Icons.Outlined.LocalOffer),
    PAYOUT("payout", R.string.nav_payout, Icons.Filled.Tune, Icons.Outlined.Tune),
}

internal fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            GigLedgerTheme {
                AppNavigation()
            }
        }
    }
}

@Composable
fun AppNavigation(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            GigLedgerShell(
                currentUserId = user.uid,
                userEmail = user.email,
                initialDisplayName = user.displayName.orEmpty(),
            )
        }
    }
}

@Composable
private fun GigLedgerShell(
    currentUserId: String,
    userEmail: String?,
    initialDisplayName: String,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val viewModel: GigViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                GigViewModel(
                    repository = GigRepository(db),
                    currentUserId = currentUserId,
                    initialDisplayName = initialDisplayName,
                )
            }
        },
    )

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val gigsState by viewModel.gigsState.collectAsStateWithLifecycle()
    val servicesState by viewModel.servicesState.collectAsStateWithLifecycle()
    val isBusy by viewModel.isBusy.collectAsStateWithLifecycle()

    LaunchedEffect(viewModel) {
        viewModel.events.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    var currentTab by remember { mutableStateOf(AppDestination.OVERVIEW) }
    var showGigSheet by remember { mutableStateOf(false) }
    var editingGig by remember { mutableStateOf<Gig?>(null) }
    var prefillServiceForGig by remember { mutableStateOf<ServiceOffering?>(null) }
    var showServiceSheet by remember { mutableStateOf(false) }
    var editingService by remember { mutableStateOf<ServiceOffering?>(null) }
    var selectedGigForShare by remember { mutableStateOf<Gig?>(null) }

    // Return to Overview when pressing Back from secondary tabs
    BackHandler(enabled = currentTab != AppDestination.OVERVIEW) {
        currentTab = AppDestination.OVERVIEW
    }

    val openNewGig: (ServiceOffering?) -> Unit = { service ->
        editingGig = null
        prefillServiceForGig = service
        showGigSheet = true
    }

    val latestProfile = (profileState as? UiState.Success)?.data ?: UserProfile(userId = currentUserId)

    // Keep selected gig fresh if Firestore updates while share sheet is open
    val activeShareGig = selectedGigForShare?.let { selected ->
        val list = (gigsState as? UiState.Success)?.data
        list?.firstOrNull { it.id == selected.id } ?: selected
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            containerColor = MaterialTheme.colorScheme.background,
            floatingActionButton = {
                when (currentTab) {
                    AppDestination.OVERVIEW, AppDestination.GIGS -> {
                        ExtendedFloatingActionButton(
                            onClick = { openNewGig(null) },
                            icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                            text = { Text("Log Gig") },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_log_gig"),
                        )
                    }
                    AppDestination.SERVICES -> {
                        ExtendedFloatingActionButton(
                            onClick = {
                                editingService = null
                                showServiceSheet = true
                            },
                            icon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                            text = { Text("Add Service") },
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                            modifier = Modifier.testTag("fab_add_service"),
                        )
                    }
                    AppDestination.PAYOUT -> {}
                }
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        tonalElevation = 2.dp,
                    ) {
                        AppDestination.entries.forEach { dest ->
                            val selected = currentTab == dest
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes),
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag("nav_${dest.route}"),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding),
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        AppDestination.entries.forEach { dest ->
                            val selected = currentTab == dest
                            NavigationRailItem(
                                selected = selected,
                                onClick = { currentTab = dest },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) dest.selectedIcon else dest.unselectedIcon,
                                        contentDescription = stringResource(dest.labelRes),
                                    )
                                },
                                label = { Text(stringResource(dest.labelRes)) },
                                modifier = Modifier.testTag("rail_${dest.route}"),
                            )
                        }
                    }
                }

                Box(modifier = Modifier.weight(1f).fillMaxSize()) {
                    when (currentTab) {
                        AppDestination.OVERVIEW -> OverviewScreen(
                            profileState = profileState,
                            gigsState = gigsState,
                            onNewGig = { openNewGig(null) },
                            onOpenServices = { currentTab = AppDestination.SERVICES },
                            onOpenGigs = { currentTab = AppDestination.GIGS },
                            onOpenPayoutSettings = { currentTab = AppDestination.PAYOUT },
                            onSelectGig = { selectedGigForShare = it },
                        )
                        AppDestination.GIGS -> GigsScreen(
                            gigsState = gigsState,
                            onNewGig = { openNewGig(null) },
                            onShareGig = { selectedGigForShare = it },
                            onEditGig = {
                                editingGig = it
                                prefillServiceForGig = null
                                showGigSheet = true
                            },
                            onDeleteGig = { viewModel.deleteGig(it) },
                        )
                        AppDestination.SERVICES -> ServicesScreen(
                            servicesState = servicesState,
                            profileState = profileState,
                            isBusy = isBusy,
                            onAddService = {
                                editingService = null
                                showServiceSheet = true
                            },
                            onEditService = {
                                editingService = it
                                showServiceSheet = true
                            },
                            onDeleteService = { viewModel.deleteService(it) },
                            onInvoiceService = { openNewGig(it) },
                            onLoadStarters = { viewModel.addStarterServices() },
                        )
                        AppDestination.PAYOUT -> SettingsScreen(
                            profileState = profileState,
                            userEmail = userEmail,
                            isBusy = isBusy,
                            onSaveProfile = { name, handle, platform, goalCents, note ->
                                viewModel.saveProfile(name, handle, platform, goalCents, note)
                            },
                            onSignOut = {
                                signOutUser(context = context, scope = scope)
                            },
                        )
                    }
                }
            }
        }
    }

    if (showGigSheet) {
        GigEditorSheet(
            editingGig = editingGig,
            prefillService = prefillServiceForGig,
            isBusy = isBusy,
            onDismiss = {
                showGigSheet = false
                editingGig = null
                prefillServiceForGig = null
            },
            onSave = { title, client, category, amountCents, hours, notes, markRequested ->
                val target = editingGig
                if (target != null) {
                    viewModel.updateGigDetails(
                        gigId = target.id,
                        title = title,
                        clientName = client,
                        category = category,
                        amountCents = amountCents,
                        hoursWorked = hours,
                        notes = notes,
                    ) { ok ->
                        if (ok) {
                            showGigSheet = false
                            editingGig = null
                        }
                    }
                } else {
                    viewModel.createGig(
                        title = title,
                        clientName = client,
                        category = category,
                        amountCents = amountCents,
                        hoursWorked = hours,
                        notes = notes,
                        markRequestedImmediately = markRequested,
                    ) { ok ->
                        if (ok) {
                            showGigSheet = false
                            prefillServiceForGig = null
                        }
                    }
                }
            },
        )
    }

    if (showServiceSheet) {
        ServiceEditorSheet(
            editingService = editingService,
            isBusy = isBusy,
            onDismiss = {
                showServiceSheet = false
                editingService = null
            },
            onSave = { title, category, rateCents, unit, desc, mins ->
                val target = editingService
                if (target != null) {
                    viewModel.updateService(
                        serviceId = target.id,
                        title = title,
                        category = category,
                        rateCents = rateCents,
                        billingUnit = unit,
                        description = desc,
                        estimatedMinutes = mins,
                    ) { ok ->
                        if (ok) {
                            showServiceSheet = false
                            editingService = null
                        }
                    }
                } else {
                    viewModel.createService(
                        title = title,
                        category = category,
                        rateCents = rateCents,
                        billingUnit = unit,
                        description = desc,
                        estimatedMinutes = mins,
                    ) { ok ->
                        if (ok) {
                            showServiceSheet = false
                        }
                    }
                }
            },
        )
    }

    if (activeShareGig != null) {
        ShareRequestSheet(
            gig = activeShareGig,
            profile = latestProfile,
            onDismiss = { selectedGigForShare = null },
            onCopied = {
                scope.launch { snackbarHostState.showSnackbar("Payment request copied") }
            },
            onMarkRequested = { viewModel.markGigRequested(activeShareGig) },
            onMarkPaid = { viewModel.markGigPaid(activeShareGig) },
            onOpenPayoutSettings = { currentTab = AppDestination.PAYOUT },
        )
    }
}
