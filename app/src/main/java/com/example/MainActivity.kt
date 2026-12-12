package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.PieChart
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOutUser
import com.example.data.BudgetCategory
import com.example.data.FinanceRepository
import com.example.data.TransactionItem
import com.example.data.TransactionType
import com.example.ui.AuthScreen
import com.example.ui.BudgetPlannerScreen
import com.example.ui.FinanceViewModel
import com.example.ui.MonthlyDashboardData
import com.example.ui.OverviewScreen
import com.example.ui.PlannerTab
import com.example.ui.TransactionsScreen
import com.example.ui.UiState
import com.example.ui.components.AccountInfoDialog
import com.example.ui.components.MonthSwitcherBar
import com.example.ui.sheets.CategoryEditorSheet
import com.example.ui.sheets.MonthPlanEditorSheet
import com.example.ui.sheets.TransactionEditorSheet
import com.example.ui.theme.SakuBulanTheme
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SakuBulanTheme {
                AppNavigation()
            }
        }
    }
}

private fun FirebaseAuth.authStateFlow(): Flow<FirebaseUser?> = callbackFlow {
    val listener = FirebaseAuth.AuthStateListener { auth ->
        trySend(auth.currentUser)
    }
    addAuthStateListener(listener)
    awaitClose { removeAuthStateListener(listener) }
}

@Composable
fun AppNavigation(auth: FirebaseAuth = Firebase.auth) {
    val currentUser by auth.authStateFlow().collectAsStateWithLifecycle(initialValue = auth.currentUser)
    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = {})
    } else {
        key(user.uid) {
            SakuBulanApp(currentUser = user)
        }
    }
}

private data class TransactionSheetRequest(
    val initialType: TransactionType = TransactionType.EXPENSE,
    val initialCategoryId: String = "",
    val editingTransaction: TransactionItem? = null
)

private data class CategorySheetRequest(
    val editingCategory: BudgetCategory? = null
)

@Composable
fun SakuBulanApp(
    currentUser: FirebaseUser
) {
    val currentUserId = currentUser.uid
    val viewModel: FinanceViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                FinanceViewModel(
                    repository = FinanceRepository(db),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val dashboardState by viewModel.dashboardState.collectAsStateWithLifecycle()
    val selectedMonthKey by viewModel.selectedMonthKey.collectAsStateWithLifecycle()
    val isSaving by viewModel.isSaving.collectAsStateWithLifecycle()

    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    var currentTab by remember { mutableStateOf(PlannerTab.OVERVIEW) }
    var showAccountDialog by remember { mutableStateOf(false) }
    var showPlanSheet by remember { mutableStateOf(false) }
    var transactionSheetRequest by remember { mutableStateOf<TransactionSheetRequest?>(null) }
    var categorySheetRequest by remember { mutableStateOf<CategorySheetRequest?>(null) }

    BackHandler(enabled = currentTab != PlannerTab.OVERVIEW) {
        currentTab = PlannerTab.OVERVIEW
    }

    LaunchedEffect(viewModel) {
        viewModel.snackbarEvents.collect { message ->
            snackbarHostState.showSnackbar(message)
        }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.navigationBarsPadding()
                    ) {
                        NavItemsRow(
                            currentTab = currentTab,
                            onSelectTab = { currentTab = it }
                        )
                    }
                }
            },
            floatingActionButton = {
                if (dashboardState is UiState.Success) {
                    val isBudgetTab = currentTab == PlannerTab.BUDGET
                    ExtendedFloatingActionButton(
                        onClick = {
                            if (isBudgetTab) {
                                categorySheetRequest = CategorySheetRequest()
                            } else {
                                transactionSheetRequest = TransactionSheetRequest()
                            }
                        },
                        icon = {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = null
                            )
                        },
                        text = {
                            Text(if (isBudgetTab) "Kategori" else "Catat")
                        },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier
                            .then(if (useRail) Modifier.navigationBarsPadding() else Modifier)
                            .testTag("main_fab")
                    )
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier
                            .fillMaxHeight()
                            .statusBarsPadding()
                            .navigationBarsPadding()
                    ) {
                        Spacer(modifier = Modifier.height(12.dp))
                        NavItemsRail(
                            currentTab = currentTab,
                            onSelectTab = { currentTab = it }
                        )
                    }
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .fillMaxSize()
                        .statusBarsPadding()
                ) {
                    Column(
                        modifier = Modifier
                            .widthIn(max = 680.dp)
                            .fillMaxSize()
                    ) {
                        TopHeaderBar(
                            currentUser = currentUser,
                            monthKey = selectedMonthKey,
                            onPreviousMonth = viewModel::selectPreviousMonth,
                            onNextMonth = viewModel::selectNextMonth,
                            onOpenAccount = { showAccountDialog = true }
                        )

                        when (val state = dashboardState) {
                            is UiState.Loading -> {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.fillMaxSize()
                                ) {
                                    CircularProgressIndicator()
                                }
                            }
                            is UiState.Error -> {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(24.dp)
                                ) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.errorContainer,
                                        shape = MaterialTheme.shapes.medium
                                    ) {
                                        Text(
                                            text = state.message,
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.padding(16.dp)
                                        )
                                    }
                                }
                            }
                            is UiState.Success<MonthlyDashboardData> -> {
                                val data = state.data
                                when (currentTab) {
                                    PlannerTab.OVERVIEW -> {
                                        OverviewScreen(
                                            data = data,
                                            isSaving = isSaving,
                                            onAddTransaction = { type, categoryId ->
                                                transactionSheetRequest = TransactionSheetRequest(
                                                    initialType = type,
                                                    initialCategoryId = categoryId
                                                )
                                            },
                                            onEditTransaction = { tx ->
                                                transactionSheetRequest = TransactionSheetRequest(
                                                    editingTransaction = tx
                                                )
                                            },
                                            onEditCategory = { cat ->
                                                categorySheetRequest = CategorySheetRequest(editingCategory = cat)
                                            },
                                            onAddCategory = {
                                                categorySheetRequest = CategorySheetRequest()
                                            },
                                            onEditPlan = { showPlanSheet = true },
                                            onApplyStarterTemplate = viewModel::applyStarterCategories,
                                            onCopyPreviousMonth = viewModel::copyFromPreviousMonth,
                                            onNavigateToTransactions = { currentTab = PlannerTab.TRANSACTIONS },
                                            onNavigateToBudget = { currentTab = PlannerTab.BUDGET }
                                        )
                                    }
                                    PlannerTab.BUDGET -> {
                                        BudgetPlannerScreen(
                                            data = data,
                                            isSaving = isSaving,
                                            onEditPlan = { showPlanSheet = true },
                                            onAddCategory = {
                                                categorySheetRequest = CategorySheetRequest()
                                            },
                                            onEditCategory = { cat ->
                                                categorySheetRequest = CategorySheetRequest(editingCategory = cat)
                                            },
                                            onApplyStarterTemplate = viewModel::applyStarterCategories,
                                            onCopyPreviousMonth = viewModel::copyFromPreviousMonth
                                        )
                                    }
                                    PlannerTab.TRANSACTIONS -> {
                                        TransactionsScreen(
                                            data = data,
                                            onEditTransaction = { tx ->
                                                transactionSheetRequest = TransactionSheetRequest(
                                                    editingTransaction = tx
                                                )
                                            }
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

    val currentData = (dashboardState as? UiState.Success<MonthlyDashboardData>)?.data

    if (showAccountDialog) {
        AccountInfoDialog(
            displayName = currentUser.displayName,
            email = currentUser.email,
            onDismiss = { showAccountDialog = false },
            onSignOut = {
                showAccountDialog = false
                signOutUser(credentialManager = credentialManager, scope = scope)
            }
        )
    }

    if (showPlanSheet && currentData != null) {
        MonthPlanEditorSheet(
            monthKey = currentData.monthKey,
            currentPlan = currentData.monthPlan,
            totalAllocatedCategories = currentData.totalAllocated,
            isSaving = isSaving,
            onDismiss = { showPlanSheet = false },
            onSave = { income, savings, notes ->
                viewModel.saveMonthPlan(income, savings, notes) {
                    showPlanSheet = false
                }
            }
        )
    }

    transactionSheetRequest?.let { req ->
        if (currentData != null) {
            TransactionEditorSheet(
                monthKey = currentData.monthKey,
                categories = currentData.categories,
                initialType = req.initialType,
                initialCategoryId = req.initialCategoryId,
                editingTransaction = req.editingTransaction,
                isSaving = isSaving,
                onDismiss = { transactionSheetRequest = null },
                onSave = { txId, type, title, amount, catId, catName, day, note ->
                    viewModel.saveTransaction(
                        transactionId = txId,
                        type = type,
                        title = title,
                        amount = amount,
                        categoryId = catId,
                        categoryName = catName,
                        dayOfMonth = day,
                        note = note
                    ) {
                        transactionSheetRequest = null
                    }
                },
                onDelete = { txId ->
                    viewModel.deleteTransaction(txId) {
                        transactionSheetRequest = null
                    }
                }
            )
        }
    }

    categorySheetRequest?.let { req ->
        if (currentData != null) {
            CategoryEditorSheet(
                editingCategory = req.editingCategory,
                defaultSortOrder = currentData.categories.size.toLong(),
                isSaving = isSaving,
                onDismiss = { categorySheetRequest = null },
                onSave = { catId, name, amount, iconKey, colorHex, sortOrder ->
                    viewModel.saveBudgetCategory(
                        categoryId = catId,
                        name = name,
                        allocatedAmount = amount,
                        iconKey = iconKey,
                        colorHex = colorHex,
                        sortOrder = sortOrder
                    ) {
                        categorySheetRequest = null
                    }
                },
                onDelete = { catId ->
                    viewModel.deleteBudgetCategory(catId) {
                        categorySheetRequest = null
                    }
                }
            )
        }
    }
}

@Composable
private fun TopHeaderBar(
    currentUser: FirebaseUser,
    monthKey: String,
    onPreviousMonth: () -> Unit,
    onNextMonth: () -> Unit,
    onOpenAccount: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 10.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
            modifier = Modifier.fillMaxWidth()
        ) {
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary
                )
                val greetingName = currentUser.displayName?.split(" ")?.firstOrNull()
                if (!greetingName.isNullOrBlank()) {
                    Text(
                        text = "Halo, $greetingName",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            val initial = (currentUser.displayName?.firstOrNull()
                ?: currentUser.email?.firstOrNull()
                ?: 'S').uppercaseChar().toString()

            IconButton(
                onClick = onOpenAccount,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("account_button")
            ) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Text(
                        text = initial,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        MonthSwitcherBar(
            monthKey = monthKey,
            onPreviousMonth = onPreviousMonth,
            onNextMonth = onNextMonth
        )
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.NavItemsRow(
    currentTab: PlannerTab,
    onSelectTab: (PlannerTab) -> Unit
) {
    NavigationBarItem(
        selected = currentTab == PlannerTab.OVERVIEW,
        onClick = { onSelectTab(PlannerTab.OVERVIEW) },
        icon = {
            Icon(
                imageVector = if (currentTab == PlannerTab.OVERVIEW) Icons.Rounded.Home else Icons.Outlined.Home,
                contentDescription = null
            )
        },
        label = { Text(stringResource(R.string.tab_overview)) }
    )
    NavigationBarItem(
        selected = currentTab == PlannerTab.BUDGET,
        onClick = { onSelectTab(PlannerTab.BUDGET) },
        icon = {
            Icon(
                imageVector = if (currentTab == PlannerTab.BUDGET) Icons.Rounded.PieChart else Icons.Outlined.PieChart,
                contentDescription = null
            )
        },
        label = { Text(stringResource(R.string.tab_budget)) }
    )
    NavigationBarItem(
        selected = currentTab == PlannerTab.TRANSACTIONS,
        onClick = { onSelectTab(PlannerTab.TRANSACTIONS) },
        icon = {
            Icon(
                imageVector = if (currentTab == PlannerTab.TRANSACTIONS) Icons.Rounded.ReceiptLong else Icons.Outlined.ReceiptLong,
                contentDescription = null
            )
        },
        label = { Text(stringResource(R.string.tab_transactions)) }
    )
}

@Composable
private fun NavItemsRail(
    currentTab: PlannerTab,
    onSelectTab: (PlannerTab) -> Unit
) {
    NavigationRailItem(
        selected = currentTab == PlannerTab.OVERVIEW,
        onClick = { onSelectTab(PlannerTab.OVERVIEW) },
        icon = {
            Icon(
                imageVector = if (currentTab == PlannerTab.OVERVIEW) Icons.Rounded.Home else Icons.Outlined.Home,
                contentDescription = null
            )
        },
        label = { Text(stringResource(R.string.tab_overview)) }
    )
    NavigationRailItem(
        selected = currentTab == PlannerTab.BUDGET,
        onClick = { onSelectTab(PlannerTab.BUDGET) },
        icon = {
            Icon(
                imageVector = if (currentTab == PlannerTab.BUDGET) Icons.Rounded.PieChart else Icons.Outlined.PieChart,
                contentDescription = null
            )
        },
        label = { Text(stringResource(R.string.tab_budget)) }
    )
    NavigationRailItem(
        selected = currentTab == PlannerTab.TRANSACTIONS,
        onClick = { onSelectTab(PlannerTab.TRANSACTIONS) },
        icon = {
            Icon(
                imageVector = if (currentTab == PlannerTab.TRANSACTIONS) Icons.Rounded.ReceiptLong else Icons.Outlined.ReceiptLong,
                contentDescription = null
            )
        },
        label = { Text(stringResource(R.string.tab_transactions)) }
    )
}
