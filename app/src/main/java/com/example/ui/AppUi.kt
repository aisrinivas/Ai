package com.example.ui

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.draw.scale
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.ClientProfile
import com.example.data.VisitLog
import com.example.ui.theme.*
import com.example.viewmodel.LoanRecoveryViewModel
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MainRecoveryScreen(viewModel: LoanRecoveryViewModel) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    // ViewModel Flows
    val clients by viewModel.filteredClientsStateFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val visits by viewModel.allVisits.collectAsStateWithLifecycle(initialValue = emptyList())
    val chatMessages by viewModel.chatMessages.collectAsStateWithLifecycle(initialValue = emptyList())
    
    val selectedTab by viewModel.selectedPortfolioTab.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val sortByDist by viewModel.sortByDistance.collectAsStateWithLifecycle()
    val routeOpt by viewModel.routeOptimized.collectAsStateWithLifecycle()
    
    val agentLat by viewModel.agentLatitude.collectAsStateWithLifecycle()
    val agentLng by viewModel.agentLongitude.collectAsStateWithLifecycle()
    
    val isGeminiLoading by viewModel.isGeminiLoading.collectAsStateWithLifecycle()
    val activeSettings by viewModel.activeSimulatedSettings.collectAsStateWithLifecycle()
    val importMessage by viewModel.importStatusMessage.collectAsStateWithLifecycle()

    var activeScreenSection by remember { mutableStateOf("dashboard") } // "dashboard", "contacts", "reminders", "sheets", "chat"
    var selectedClientDetails by remember { mutableStateOf<ClientProfile?>(null) }
    var showAddClientDialog by remember { mutableStateOf(false) }
    var showLogVisitDialog by remember { mutableStateOf<ClientProfile?>(null) }
    var showSettingsDialog by remember { mutableStateOf(false) }

    // Floating message popup logic
    LaunchedEffect(importMessage) {
        importMessage?.let { msg ->
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
            viewModel.clearImportStatus()
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Default.Security,
                            contentDescription = "App Icon",
                            tint = PrimaryBlueLight,
                            modifier = Modifier.padding(end = 8.dp)
                        )
                        Column {
                            Text(
                                "DebtCollect",
                                fontWeight = FontWeight.Bold,
                                fontSize = 18.sp,
                                color = TextPrimary
                            )
                            Text(
                                "Field Companion • Portfolio Recovery",
                                fontSize = 11.sp,
                                color = TextSecondary
                            )
                        }
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            // Seed random current agent coordinate variations to simulate field movement
                            val newLat = agentLat + (Math.random() - 0.5) * 0.015
                            val newLng = agentLng + (Math.random() - 0.5) * 0.015
                            viewModel.setAgentPosition(newLat, newLng)
                            Toast.makeText(context, "GPS Relocated. Recalculating path...", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.testTag("gps_trigger")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MyLocation,
                            contentDescription = "Simulate active GPS Coordinates",
                            tint = PrimaryBlueLight
                        )
                    }
                    IconButton(
                        onClick = { showSettingsDialog = true },
                        modifier = Modifier.testTag("settings_trigger")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Settings,
                            contentDescription = "Open Settings Menu",
                            tint = PrimaryBlueLight
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = SlateDark,
                    titleContentColor = TextPrimary
                )
            )
        },
        bottomBar = {
            NavigationBar(
                containerColor = CardDark,
                windowInsets = WindowInsets.navigationBars,
                modifier = Modifier.height(72.dp)
            ) {
                val screens = listOf(
                    Triple("dashboard", "Dashboard", Icons.Default.Route),
                    Triple("contacts", "Profiles", Icons.Default.People),
                    Triple("reminders", "Reminders", Icons.Default.Send),
                    Triple("sheets", "Sheets", Icons.Default.TableChart),
                    Triple("chat", "AI Upgrade", Icons.Default.AutoAwesome)
                )
                
                screens.forEach { (sec, label, icon) ->
                    NavigationBarItem(
                        selected = activeScreenSection == sec,
                        onClick = { activeScreenSection = sec },
                        icon = { Icon(icon, contentDescription = label) },
                        label = { Text(label, fontSize = 10.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = TextPrimary,
                            unselectedIconColor = TextSecondary,
                            selectedTextColor = TextPrimary,
                            unselectedTextColor = TextSecondary,
                            indicatorColor = PrimaryBlue
                        ),
                        modifier = Modifier.testTag("nav_btn_$sec")
                    )
                }
            }
        },
        containerColor = SlateDark
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // Summary Banner containing key portfolio metrics
            PortfolioSummaryBanner(clients = clients)

            // Dynamic screen selector
            Box(modifier = Modifier.weight(1f)) {
                when (activeScreenSection) {
                    "dashboard" -> DashboardScreenContent(
                        viewModel = viewModel,
                        clients = clients,
                        agentLat = agentLat,
                        agentLng = agentLng,
                        selectedTab = selectedTab,
                        searchQuery = searchQuery,
                        sortByDist = sortByDist,
                        routeOpt = routeOpt,
                        visits = visits,
                        onSelectClient = { selectedClientDetails = it },
                        onLogVisit = { showLogVisitDialog = it }
                    )
                    "contacts" -> ClientProfilesScreenContent(
                        viewModel = viewModel,
                        clients = clients,
                        onAddProfile = { showAddClientDialog = true },
                        onLogVisit = { showLogVisitDialog = it }
                    )
                    "reminders" -> RemindersScreenContent(
                        viewModel = viewModel,
                        clients = clients
                    )
                    "sheets" -> SheetImporterScreenContent(
                        viewModel = viewModel,
                        selectedTab = selectedTab
                    )
                    "chat" -> UpgradeConfigScreenContent(
                        viewModel = viewModel,
                        chatMessages = chatMessages,
                        isGeminiLoading = isGeminiLoading,
                        activeSettings = activeSettings
                    )
                }
            }
        }
    }

    // Modal details dialog
    if (selectedClientDetails != null) {
        val client = selectedClientDetails!!
        AlertDialog(
            onDismissRequest = { selectedClientDetails = null },
            confirmButton = {
                TextButton(onClick = { selectedClientDetails = null }) {
                    Text("Close")
                }
            },
            dismissButton = {
                Button(
                    onClick = {
                        showLogVisitDialog = client
                        selectedClientDetails = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) {
                    Icon(Icons.Default.AddComment, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Log Visit")
                }
            },
            title = { Text(client.name, fontWeight = FontWeight.Bold, color = TextPrimary) },
            text = {
                val distance = viewModel.calculateDistanceToAgent(client.latitude, client.longitude)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Account Number:", color = TextSecondary, fontSize = 12.sp)
                        Text(client.accountNumber, color = TextPrimary, fontWeight = FontWeight.Medium)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Portfolio:", color = TextSecondary, fontSize = 12.sp)
                        Text(client.portfolio, color = TextPrimary)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Total Loan:", color = TextSecondary, fontSize = 12.sp)
                        Text("$${String.format(Locale.US, "%,.2f", client.loanAmount)}", color = TextPrimary)
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Pending Overdue:", color = TextSecondary, fontSize = 12.sp)
                        Text(
                            "$${String.format(Locale.US, "%,.2f", client.pendingAmount)}",
                            color = if (client.paymentStatus == "Overdue") AlertRed else WarningOrange,
                            fontWeight = FontWeight.Bold
                        )
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Visits Distance:", color = TextSecondary, fontSize = 12.sp)
                        Text(String.format(Locale.US, "%.2f km away", distance), color = PrimaryBlueLight, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.height(4.dp))
                    Text("Primary Fields Info:", color = TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SlateDark),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(10.dp)) {
                            Text("Address: ${client.address}", color = TextPrimary, fontSize = 13.sp)
                            Spacer(Modifier.height(6.dp))
                            Text("Last visited notes: ${client.remarks ?: "No prior onsite remarks Recorded. Primary target visit."}", color = TextSecondary, fontSize = 12.sp)
                        }
                    }
                    
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = {
                                val mapsUrl = "https://maps.google.com/?q=${client.latitude},${client.longitude}"
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(ClipData.newPlainText("Location Link", mapsUrl))
                                Toast.makeText(context, "Location URL copied to Clipboard!", Toast.LENGTH_SHORT).show()
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = BorderGray),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(4.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Copy URL", fontSize = 11.sp, maxLines = 1)
                        }

                        Button(
                            onClick = {
                                val uri = Uri.parse("geo:${client.latitude},${client.longitude}?q=${client.latitude},${client.longitude}(${client.name})")
                                val intent = Intent(Intent.ACTION_VIEW, uri)
                                intent.setPackage("com.google.android.apps.maps")
                                try {
                                    context.startActivity(intent)
                                } catch (e: Exception) {
                                    // Fallback to web maps open
                                    try {
                                        val webIntent = Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/maps/search/?api=1&query=${client.latitude},${client.longitude}"))
                                        context.startActivity(webIntent)
                                    } catch (ex: Exception) {
                                        Toast.makeText(context, "No web browser or map application found on system.", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                            modifier = Modifier.weight(1f),
                            contentPadding = PaddingValues(4.dp)
                        ) {
                            Icon(Icons.Default.Directions, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Open Map", fontSize = 11.sp, maxLines = 1)
                        }
                    }
                }
            },
            containerColor = CardDark,
            titleContentColor = TextPrimary,
            textContentColor = TextPrimary
        )
    }

    // Modal adding client dialog
    if (showAddClientDialog) {
        var newName by remember { mutableStateOf("") }
        var newAccount by remember { mutableStateOf("") }
        var newPhone by remember { mutableStateOf("") }
        var newAddress by remember { mutableStateOf("") }
        var newPortfolio by remember { mutableStateOf(selectedTab) }
        var newAmount by remember { mutableStateOf("") }
        var newOutstanding by remember { mutableStateOf("") }
        var locationLatitudeText by remember { mutableStateOf("") }
        var locationLongitudeText by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddClientDialog = false },
            confirmButton = {
                Button(
                    onClick = {
                        if (newName.isNotBlank() && newAccount.isNotBlank()) {
                            val total = newAmount.toDoubleOrNull() ?: 20000.0
                            val outstanding = newOutstanding.toDoubleOrNull() ?: 12000.0
                            val lat = locationLatitudeText.toDoubleOrNull()
                            val lng = locationLongitudeText.toDoubleOrNull()
                            
                            viewModel.addNewClient(
                                name = newName,
                                accountNumber = newAccount,
                                phoneNumber = newPhone,
                                address = newAddress,
                                portfolio = newPortfolio,
                                loanAmount = total,
                                pendingAmount = outstanding,
                                paymentStatus = if (outstanding > 15000) "Overdue" else "Pending",
                                customLat = lat,
                                customLng = lng
                            )
                            showAddClientDialog = false
                            Toast.makeText(context, "Added profile to queue!", Toast.LENGTH_SHORT).show()
                        } else {
                            Toast.makeText(context, "Please enter profile name & account", Toast.LENGTH_SHORT).show()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) {
                    Text("Add Client")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddClientDialog = false }) {
                    Text("Cancel")
                }
            },
            title = { Text("Add Client Profile", fontWeight = FontWeight.Bold, color = TextPrimary) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = newName,
                        onValueChange = { newName = it },
                        label = { Text("Contractor/Client Name") },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PrimaryBlue, unfocusedBorderColor = BorderGray),
                        modifier = Modifier.fillMaxWidth().testTag("add_client_name")
                    )
                    OutlinedTextField(
                        value = newAccount,
                        onValueChange = { newAccount = it },
                        label = { Text("Account Identifier (e.g. PL-5029)") },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PrimaryBlue, unfocusedBorderColor = BorderGray),
                        modifier = Modifier.fillMaxWidth().testTag("add_client_account")
                    )
                    OutlinedTextField(
                        value = newPhone,
                        onValueChange = { newPhone = it },
                        label = { Text("Operational Mobile Phone") },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PrimaryBlue, unfocusedBorderColor = BorderGray),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newAddress,
                        onValueChange = { newAddress = it },
                        label = { Text("Geographic Address Site") },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PrimaryBlue, unfocusedBorderColor = BorderGray),
                        modifier = Modifier.fillMaxWidth()
                    )
                    
                    // Portfolio select
                    Text("Portfolio Group:", color = TextSecondary, fontSize = 12.sp)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        viewModel.getAvailablePortfolios().forEach { p ->
                            val selected = newPortfolio == p
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(if (selected) PrimaryBlue else BorderGray)
                                    .clickable { newPortfolio = p }
                                    .padding(vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(p.split(" ").first(), color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    OutlinedTextField(
                        value = newAmount,
                        onValueChange = { newAmount = it },
                        label = { Text("Aggregate Loan Principal Size ($)") },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PrimaryBlue, unfocusedBorderColor = BorderGray),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = newOutstanding,
                        onValueChange = { newOutstanding = it },
                        label = { Text("Installment Pending Amount ($)") },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PrimaryBlue, unfocusedBorderColor = BorderGray),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.fillMaxWidth()
                    )

                    // GPS inputs / Auto geolocation fetch simulation
                    Card(
                        colors = CardDefaults.cardColors(containerColor = SlateDark),
                        border = BorderStroke(1.dp, BorderGray),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Site Geolocation Controls", color = TextPrimary, fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                OutlinedTextField(
                                    value = locationLatitudeText,
                                    onValueChange = { locationLatitudeText = it },
                                    label = { Text("Latitude") },
                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PrimaryBlue, unfocusedBorderColor = BorderGray),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = locationLongitudeText,
                                    onValueChange = { locationLongitudeText = it },
                                    label = { Text("Longitude") },
                                    colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PrimaryBlue, unfocusedBorderColor = BorderGray),
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Button(
                                    onClick = {
                                        // Simulate checking current location and adding deviation offsets
                                        val generatedLat = agentLat + (Math.random() - 0.5) * 0.04
                                        val generatedLng = agentLng + (Math.random() - 0.5) * 0.04
                                        locationLatitudeText = String.format(Locale.US, "%.5f", generatedLat)
                                        locationLongitudeText = String.format(Locale.US, "%.5f", generatedLng)
                                        Toast.makeText(context, "Live Location coordinates fetched!", Toast.LENGTH_SHORT).show()
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(2.dp)
                                ) {
                                    Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Sim GPS", fontSize = 11.sp)
                                }

                                Button(
                                    onClick = {
                                        locationLatitudeText = ""
                                        locationLongitudeText = ""
                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = BorderGray),
                                    modifier = Modifier.weight(1f),
                                    contentPadding = PaddingValues(2.dp)
                                ) {
                                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(14.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Reload/Clear", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            },
            containerColor = CardDark,
            titleContentColor = TextPrimary,
            textContentColor = TextPrimary
        )
    }

    // Modal visit logging dialog
    if (showLogVisitDialog != null) {
        val client = showLogVisitDialog!!
        var visitOutcome by remember { mutableStateOf("Collected") } // "Collected", "Promise to Pay", "No Contact", "Refused"
        var collectedInput by remember { mutableStateOf("") }
        var notesInput by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showLogVisitDialog = null },
            confirmButton = {
                Button(
                    onClick = {
                        val collectedAmt = collectedInput.toDoubleOrNull() ?: 0.0
                        viewModel.logVisit(
                            clientId = client.id,
                            outcome = visitOutcome,
                            collectedAmount = collectedAmt,
                            remarksStr = notesInput.ifBlank { "Recorded visit outcome: $visitOutcome" }
                        )
                        showLogVisitDialog = null
                        Toast.makeText(context, "Logged visit details successfully", Toast.LENGTH_SHORT).show()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) {
                    Text("Record visit")
                }
            },
            dismissButton = {
                TextButton(onClick = { showLogVisitDialog = null }) {
                    Text("Cancel")
                }
            },
            title = { Text("Log visit Context: ${client.name}", fontWeight = FontWeight.Bold, color = TextPrimary) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text("Visit Outcome State:", color = TextSecondary, fontSize = 12.sp)
                    val outcomes = listOf("Collected", "Promise to Pay", "No Contact", "Refused")
                    outcomes.forEach { o ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    visitOutcome = o
                                    if (o != "Collected") collectedInput = ""
                                }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = visitOutcome == o,
                                onClick = { 
                                    visitOutcome = o
                                    if (o != "Collected") collectedInput = ""
                                }
                            )
                            Text(o, color = TextPrimary, modifier = Modifier.padding(start = 4.dp))
                        }
                    }

                    if (visitOutcome == "Collected") {
                        OutlinedTextField(
                            value = collectedInput,
                            onValueChange = { collectedInput = it },
                            label = { Text("Collected Amount ($)") },
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PrimaryBlue, unfocusedBorderColor = BorderGray),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.fillMaxWidth().testTag("logged_amount_field")
                        )
                    }

                    OutlinedTextField(
                        value = notesInput,
                        onValueChange = { notesInput = it },
                        label = { Text("Site Observations & Remarks") },
                        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PrimaryBlue, unfocusedBorderColor = BorderGray),
                        modifier = Modifier.fillMaxWidth().testTag("logged_remarks_field")
                    )
                }
            },
            containerColor = CardDark,
            titleContentColor = TextPrimary,
            textContentColor = TextPrimary
        )
    }

    // Modal Settings Menu dialog
    if (showSettingsDialog) {
        AlertDialog(
            onDismissRequest = { showSettingsDialog = false },
            confirmButton = {
                Button(
                    onClick = { showSettingsDialog = false },
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue)
                ) {
                    Text("Close")
                }
            },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = null,
                        tint = PrimaryBlueLight,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Settings Portal", fontWeight = FontWeight.Bold, color = TextPrimary)
                }
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp)
                ) {
                    Text(
                        "Configure operational settings and databases simulators.",
                        color = TextSecondary,
                        fontSize = 12.sp
                    )

                    Divider(color = BorderGray, modifier = Modifier.padding(vertical = 4.dp))

                    Text("Active Configuration Toggles", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 13.sp)

                    activeSettings.entries.forEach { entry ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.toggleSettingValue(entry.key) }
                                .padding(vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    entry.key.replace("_", " ").replaceFirstChar { it.uppercase() },
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                val desc = when (entry.key) {
                                    "auto_route_optimize" -> "Enable automated route distance optimization"
                                    "whatsapp_link_direct" -> "Direct launcher link queries for reminders"
                                    "portfolio_business" -> "Add Business Loans recovery department portfolio"
                                    "sms_auto_broadcast" -> "Automatic simulated reminders dispatch setup"
                                    "high_precision_gps" -> "High fidelity coordinates simulation"
                                    "battery_save_theme" -> "Optimized screen theme for mobile battery life"
                                    else -> "Custom simulated environment settings toggle"
                                }
                                Text(desc, color = TextSecondary, fontSize = 10.sp)
                            }
                            Switch(
                                checked = entry.value,
                                onCheckedChange = { viewModel.toggleSettingValue(entry.key) },
                                modifier = Modifier.scale(0.85f).testTag("settings_modal_toggle_${entry.key}")
                            )
                        }
                    }

                    Divider(color = BorderGray, modifier = Modifier.padding(vertical = 4.dp))

                    Text("System Utilities", fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 13.sp)

                    // DB Reset Button
                    Button(
                        onClick = {
                            viewModel.resetDatabase()
                            showSettingsDialog = false
                            Toast.makeText(context, "Database was completely reset to seed profiles!", Toast.LENGTH_LONG).show()
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = AlertRed),
                        modifier = Modifier.fillMaxWidth().testTag("settings_reset_database_btn")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Reset Simulation Database", color = Color.White)
                    }

                    // Chat Log Clear Button
                    OutlinedButton(
                        onClick = {
                            viewModel.resetDatabase() // Resets DB and sets welcoming chat message
                            showSettingsDialog = false
                            Toast.makeText(context, "Chat transcripts cleared!", Toast.LENGTH_SHORT).show()
                        },
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextPrimary),
                        border = BorderStroke(1.dp, BorderGray),
                        modifier = Modifier.fillMaxWidth().testTag("settings_clear_chat_btn")
                    ) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Clear Chat Transcripts", color = TextPrimary)
                    }
                }
            },
            containerColor = CardDark,
            titleContentColor = TextPrimary,
            textContentColor = TextPrimary
        )
    }
}

@Composable
fun PortfolioSummaryBanner(clients: List<ClientProfile>) {
    val totalOutstanding = clients.sumOf { it.pendingAmount }
    val totalCollected = clients.sumOf { it.paidAmount }
    val pendingCount = clients.count { it.paymentStatus != "Paid" }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(CardDark)
            .padding(vertical = 8.dp, horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        SummaryCardItem(
            label = "Pending Recoveries",
            value = "$${String.format(Locale.US, "%,.0f", totalOutstanding)}",
            backgroundAccent = AlertRed.copy(alpha = 0.15f),
            textColor = AlertRed,
            modifier = Modifier.weight(1f)
        )
        SummaryCardItem(
            label = "Total Collected",
            value = "$${String.format(Locale.US, "%,.0f", totalCollected)}",
            backgroundAccent = SafeGreen.copy(alpha = 0.15f),
            textColor = SafeGreen,
            modifier = Modifier.weight(1f)
        )
        SummaryCardItem(
            label = "Under Visit Active",
            value = "$pendingCount Clients",
            backgroundAccent = WarningOrange.copy(alpha = 0.15f),
            textColor = WarningOrange,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
fun SummaryCardItem(
    label: String,
    value: String,
    backgroundAccent: Color,
    textColor: Color,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(backgroundAccent)
            .padding(8.dp)
    ) {
        Column {
            Text(label, color = TextSecondary, fontSize = 9.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Text(value, color = textColor, fontSize = 13.sp, fontWeight = FontWeight.Black, overflow = TextOverflow.Ellipsis, maxLines = 1)
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DashboardScreenContent(
    viewModel: LoanRecoveryViewModel,
    clients: List<ClientProfile>,
    agentLat: Double,
    agentLng: Double,
    selectedTab: String,
    searchQuery: String,
    sortByDist: Boolean,
    routeOpt: Boolean,
    visits: List<VisitLog>,
    onSelectClient: (ClientProfile) -> Unit,
    onLogVisit: (ClientProfile) -> Unit
) {
    val context = LocalContext.current
    var isMapDialogFocused by remember { mutableStateOf<ClientProfile?>(null) }
    var activePortfolioTabSelected by remember { mutableStateOf(0) } // 0: Live Routing Map, 1: Visit Log Rollbook
    val availableTabs = viewModel.getAvailablePortfolios()

    Column(modifier = Modifier.fillMaxSize()) {
        // Tab row for portfolios selection
        ScrollableTabRow(
            selectedTabIndex = availableTabs.indexOf(selectedTab).coerceAtLeast(0),
            containerColor = SlateDark,
            contentColor = TextPrimary,
            edgePadding = 8.dp,
            modifier = Modifier.fillMaxWidth().height(48.dp)
        ) {
            availableTabs.forEach { tab ->
                val selected = selectedTab == tab
                Tab(
                    selected = selected,
                    onClick = { viewModel.selectedPortfolioTab.value = tab },
                    text = { Text(tab, fontSize = 12.sp, fontWeight = FontWeight.Bold) },
                    selectedContentColor = PrimaryBlueLight,
                    unselectedContentColor = TextSecondary
                )
            }
        }

        // Sub tab control
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp, vertical = 6.dp)
                .background(CardDark, RoundedCornerShape(8.dp))
                .padding(4.dp)
        ) {
            listOf("Live Maps Routing", "Active Queue Log").forEachIndexed { index, title ->
                val active = activePortfolioTabSelected == index
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(if (active) SlateDark else Color.Transparent)
                        .clickable { activePortfolioTabSelected = index }
                        .padding(vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        title,
                        color = if (active) TextPrimary else TextSecondary,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        if (activePortfolioTabSelected == 0) {
            // Interactive Map & Sorting Option Checkboxes
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = sortByDist,
                        onCheckedChange = { viewModel.sortByDistance.value = it }
                    )
                    Text("Nearest my location priority", color = TextPrimary, fontSize = 11.sp)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(
                        checked = routeOpt,
                        onCheckedChange = { viewModel.routeOptimized.value = it }
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Navigation, contentDescription = null, tint = PrimaryBlueLight, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(2.dp))
                        Text("Optimized path routing", color = TextPrimary, fontSize = 11.sp)
                    }
                }
            }

            // Visual route statistic widget
            if (routeOpt && clients.isNotEmpty()) {
                val orderedClients = clients.sortedBy { viewModel.calculateDistanceToAgent(it.latitude, it.longitude) }
                val totalDistance = orderedClients.indices.sumOf { i ->
                    if (i == 0) {
                        viewModel.calculateDistanceToAgent(orderedClients[0].latitude, orderedClients[0].longitude)
                    } else {
                        val prev = orderedClients[i - 1]
                        val curr = orderedClients[i]
                        val dLat = Math.abs(curr.latitude - prev.latitude)
                        val dLng = Math.abs(curr.longitude - prev.longitude)
                        // approximation for small distances
                        Math.sqrt(dLat * dLat + dLng * dLng) * 111.0
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 4.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(PrimaryBlue.copy(alpha = 0.12f))
                        .border(1.dp, PrimaryBlue.copy(alpha = 0.3f), RoundedCornerShape(8.dp))
                        .padding(8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Route, contentDescription = null, tint = PrimaryBlueLight, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = String.format(Locale.US, "Optimized stops: %d • Total: %.2f km on route", clients.count { it.paymentStatus != "Paid" }, totalDistance),
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = TextPrimary
                        )
                    }
                    Button(
                        onClick = {
                            if (clients.isNotEmpty()) {
                                // Compile dynamic waypoint Google Maps URI
                                val pendingClients = clients.filter { it.paymentStatus != "Paid" }
                                if (pendingClients.isNotEmpty()) {
                                    val destination = pendingClients.last()
                                    val waypoints = pendingClients.dropLast(1).joinToString("|") { "${it.latitude},${it.longitude}" }
                                    val url = "https://www.google.com/maps/dir/?api=1" +
                                            "&origin=$agentLat,$agentLng" +
                                            "&destination=${destination.latitude},${destination.longitude}" +
                                            "&waypoints=$waypoints"
                                    val intent = Intent(Intent.ACTION_VIEW, Uri.parse(url))
                                    intent.setPackage("com.google.android.apps.maps")
                                    try {
                                        context.startActivity(intent)
                                    } catch (e: Exception) {
                                        try {
                                            context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                        } catch (ex: Exception) {
                                            Toast.makeText(context, "No web browser or map application found on system.", Toast.LENGTH_SHORT).show()
                                        }
                                    }
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                        modifier = Modifier.height(28.dp)
                    ) {
                        Text("Launch Maps", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }

            // Canvas Map Widget with fully interactive drawing
            InteractiveCanvasMap(
                clients = clients,
                agentLat = agentLat,
                agentLng = agentLng,
                routeOpt = routeOpt,
                viewModel = viewModel,
                selectedMapFocus = isMapDialogFocused,
                onPinSelected = { isMapDialogFocused = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(8.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(CardDark)
                    .border(2.dp, BorderGray, RoundedCornerShape(12.dp))
            )
        } else {
            // Rollbook Visitation Log
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 8.dp)
            ) {
                if (clients.isEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = Icons.Default.FilterNone,
                            contentDescription = "Empty",
                            tint = TextSecondary,
                            modifier = Modifier.size(64.dp)
                        )
                        Spacer(Modifier.height(12.dp))
                        Text("No active clients inside $selectedTab portfolio.", color = TextSecondary, fontSize = 13.sp)
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(vertical = 8.dp)
                    ) {
                        items(clients) { client ->
                            val distance = viewModel.calculateDistanceToAgent(client.latitude, client.longitude)
                            ClientRecoveryRollCard(
                                client = client,
                                distance = distance,
                                onSelectDetails = { onSelectClient(client) },
                                onLogVisitDetails = { onLogVisit(client) }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun InteractiveCanvasMap(
    clients: List<ClientProfile>,
    agentLat: Double,
    agentLng: Double,
    routeOpt: Boolean,
    viewModel: LoanRecoveryViewModel,
    selectedMapFocus: ClientProfile?,
    onPinSelected: (ClientProfile?) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = androidx.compose.ui.platform.LocalDensity.current
    var mapWidth by remember { mutableStateOf(800f) }
    var mapHeight by remember { mutableStateOf(800f) }

    // Coordinates bounding box to map double coordinates to Canvas pixels
    val minLat = minOf(agentLat, if (clients.isEmpty()) agentLat - 0.05 else clients.minOf { it.latitude }) - 0.01
    val maxLat = maxOf(agentLat, if (clients.isEmpty()) agentLat + 0.05 else clients.maxOf { it.latitude }) + 0.01
    val minLng = minOf(agentLng, if (clients.isEmpty()) agentLng - 0.05 else clients.minOf { it.longitude }) - 0.01
    val maxLng = maxOf(agentLng, if (clients.isEmpty()) agentLng + 0.05 else clients.maxOf { it.longitude }) + 0.01

    fun getX(lng: Double): Float {
        val span = maxLng - minLng
        val ratio = (lng - minLng) / if (span == 0.0) 1.0 else span
        return (ratio * (mapWidth - 60f) + 30f).toFloat()
    }

    fun getY(lat: Double): Float {
        val span = maxLat - minLat
        val ratio = (lat - minLat) / if (span == 0.0) 1.0 else span
        // invert Y for Android canvas coordination orientation mapping
        return ((1.0 - ratio) * (mapHeight - 60f) + 30f).toFloat()
    }

    Box(
        modifier = modifier
            .onSizeChanged { size ->
                if (size.width > 0 && size.height > 0) {
                    mapWidth = size.width.toFloat()
                    mapHeight = size.height.toFloat()
                }
            }
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .clickable {
                    // Clicking background resets focus
                    onPinSelected(null)
                }
        ) {

            // Calculate grid lines
            for (i in 1..4) {
                drawLine(
                    color = BorderGray.copy(alpha = 0.5f),
                    start = Offset(0f, (mapHeight / 5) * i),
                    end = Offset(mapWidth, (mapHeight / 5) * i),
                    strokeWidth = 1f
                )
                drawLine(
                    color = BorderGray.copy(alpha = 0.5f),
                    start = Offset((mapWidth / 5) * i, 0f),
                    end = Offset((mapWidth / 5) * i, mapHeight),
                    strokeWidth = 1f
                )
            }

            // Draw route connection path lines if optimized
            if (routeOpt && clients.isNotEmpty()) {
                val orderedStops = clients.filter { it.paymentStatus != "Paid" }
                    .sortedBy { viewModel.calculateDistanceToAgent(it.latitude, it.longitude) }

                if (orderedStops.isNotEmpty()) {
                    // Start from agent position
                    var lastX = getX(agentLng)
                    var lastY = getY(agentLat)

                    orderedStops.forEachIndexed { idx, client ->
                        val nextX = getX(client.longitude)
                        val nextY = getY(client.latitude)

                        // Draw path arrow or line
                        drawLine(
                            color = MapRouteColor,
                            start = Offset(lastX, lastY),
                            end = Offset(nextX, nextY),
                            strokeWidth = 4f,
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 10f), 0f)
                        )
                        
                        lastX = nextX
                        lastY = nextY
                    }
                }
            }

            // Draw Client Pins
            clients.forEach { client ->
                val px = getX(client.longitude)
                val py = getY(client.latitude)

                val pinColor = when (client.paymentStatus) {
                    "Paid" -> SafeGreen
                    "Overdue" -> AlertRed
                    else -> WarningOrange
                }

                // Draw outer ripple
                drawCircle(
                    color = pinColor.copy(alpha = 0.15f),
                    radius = 20f,
                    center = Offset(px, py)
                )

                // Draw central pin backing
                drawCircle(
                    color = pinColor,
                    radius = 8f,
                    center = Offset(px, py)
                )

                // Highlight active focus item
                if (selectedMapFocus?.id == client.id) {
                    drawCircle(
                        color = TextPrimary,
                        radius = 12f,
                        center = Offset(px, py),
                        style = Stroke(width = 2f)
                    )
                }
            }

            // Draw Agent location marker
            val ax = getX(agentLng)
            val ay = getY(agentLat)
            drawCircle(
                color = PrimaryBlue.copy(alpha = 0.25f),
                radius = 30f,
                center = Offset(ax, ay)
            )
            drawCircle(
                color = PrimaryBlue,
                radius = 12f,
                center = Offset(ax, ay)
            )
            drawCircle(
                color = TextPrimary,
                radius = 6f,
                center = Offset(ax, ay)
            )
        }

        // Overlay Interactive overlay coordinates detect logic
        clients.forEach { client ->
            val px = getX(client.longitude)
            val py = getY(client.latitude)
            
            // Generate floating button overlays directly on pins to receive standard Android click inputs
            Box(
                modifier = Modifier
                    .offset(
                        x = with(density) { px.toDp() - 20.dp },
                        y = with(density) { py.toDp() - 20.dp }
                    )
                    .size(40.dp)
                    .clickable {
                        onPinSelected(client)
                    }
            )
        }

        // Floating Map Marker Details Card
        AnimatedVisibility(
            visible = selectedMapFocus != null,
            enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it }) + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(12.dp)
        ) {
            if (selectedMapFocus != null) {
                val focusItem = selectedMapFocus
                val dist = viewModel.calculateDistanceToAgent(focusItem.latitude, focusItem.longitude)
                
                Card(
                    colors = CardDefaults.cardColors(containerColor = SlateDark),
                    elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.5.dp, PrimaryBlue),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(130.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(11.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when (focusItem.paymentStatus) {
                                                "Paid" -> SafeGreen
                                                "Overdue" -> AlertRed
                                                else -> WarningOrange
                                            }
                                        )
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    focusItem.name,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = TextPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text("Acc ID: ${focusItem.accountNumber}", color = TextSecondary, fontSize = 11.sp)
                            Text("Pending Collection:", color = TextSecondary, fontSize = 11.sp)
                            Text(
                                "$${String.format(Locale.US, "%,.2f", focusItem.pendingAmount)}",
                                color = if (focusItem.paymentStatus == "Overdue") AlertRed else WarningOrange,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                        
                        Column(
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                String.format(Locale.US, "%.2f km", dist),
                                color = PrimaryBlueLight,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                            Spacer(Modifier.weight(1f))
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Button(
                                    onClick = {
                                        val geoUri = "geo:${focusItem.latitude},${focusItem.longitude}?q=${focusItem.latitude},${focusItem.longitude}(${focusItem.name})"
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(geoUri))
                                         intent.setPackage("com.google.android.apps.maps")
                                         try {
                                             context.startActivity(intent)
                                         } catch (e: Exception) {
                                             val webUrl = "https://www.google.com/maps/search/?api=1&query=${focusItem.latitude},${focusItem.longitude}"
                                             try {
                                                 context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(webUrl)))
                                             } catch (ex: Exception) {
                                                 Toast.makeText(context, "Could not open map locator", Toast.LENGTH_SHORT).show()
                                             }
                                         }



                                    },
                                    colors = ButtonDefaults.buttonColors(containerColor = BorderGray),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                    modifier = Modifier.height(26.dp)
                                ) {
                                    Icon(Icons.Default.Navigation, contentDescription = null, modifier = Modifier.size(12.dp))
                                    Spacer(Modifier.width(2.dp))
                                    Text("Nav", fontSize = 10.sp)
                                }

                                Button(
                                    onClick = { onPinSelected(null) },
                                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp),
                                    modifier = Modifier.height(26.dp)
                                ) {
                                    Text("Close", fontSize = 10.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ClientRecoveryRollCard(
    client: ClientProfile,
    distance: Double,
    onSelectDetails: () -> Unit,
    onLogVisitDetails: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(10.dp),
        colors = CardDefaults.cardColors(containerColor = CardDark),
        border = BorderStroke(1.dp, BorderGray),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onSelectDetails() }
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(
                                when (client.paymentStatus) {
                                    "Paid" -> SafeGreen
                                    "Overdue" -> AlertRed
                                    else -> WarningOrange
                                }
                            )
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        client.name,
                        fontWeight = FontWeight.Bold,
                        color = TextPrimary,
                        fontSize = 15.sp
                    )
                }
                
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(4.dp))
                        .background(
                            when (client.paymentStatus) {
                                "Paid" -> SafeGreen.copy(alpha = 0.12f)
                                "Overdue" -> AlertRed.copy(alpha = 0.12f)
                                else -> WarningOrange.copy(alpha = 0.12f)
                            }
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        client.paymentStatus,
                        color = when (client.paymentStatus) {
                            "Paid" -> SafeGreen
                            "Overdue" -> AlertRed
                            else -> WarningOrange
                        },
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Black
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column {
                    Text("Acc Ref: ${client.accountNumber}", color = TextSecondary, fontSize = 12.sp)
                    Text("Add: ${client.address}", color = TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(
                        String.format(Locale.US, "%.2f km away", distance),
                        color = PrimaryBlueLight,
                        fontWeight = FontWeight.Bold,
                        fontSize = 11.sp
                    )
                    Text(
                        "$${String.format(Locale.US, "%,.2f", client.pendingAmount)} due",
                        color = if (client.paymentStatus == "Overdue") AlertRed else TextPrimary,
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                }
            }

            Spacer(Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                TextButton(
                    onClick = onSelectDetails,
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text("Details", fontSize = 12.sp, color = PrimaryBlueLight)
                }
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = onLogVisitDetails,
                    colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    shape = RoundedCornerShape(6.dp),
                    modifier = Modifier.height(32.dp).testTag("log_visit_btn_${client.id}")
                ) {
                    Icon(Icons.Default.AddComment, contentDescription = null, modifier = Modifier.size(12.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Log Visit", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
fun ClientProfilesScreenContent(
    viewModel: LoanRecoveryViewModel,
    clients: List<ClientProfile>,
    onAddProfile: () -> Unit,
    onLogVisit: (ClientProfile) -> Unit
) {
    val context = LocalContext.current
    var queryText by remember { mutableStateOf("") }
    
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Client Profiles", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
            Button(
                onClick = onAddProfile,
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.testTag("add_client_trigger")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Add Profile", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }

        Spacer(Modifier.height(8.dp))

        OutlinedTextField(
            value = queryText,
            onValueChange = {
                queryText = it
                viewModel.searchQuery.value = it
            },
            placeholder = { Text("Search by name, site, or account...") },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = TextSecondary) },
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PrimaryBlue, unfocusedBorderColor = BorderGray),
            modifier = Modifier.fillMaxWidth().testTag("profile_search")
        )

        Spacer(Modifier.height(10.dp))

        if (clients.isEmpty()) {
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Default.FolderOpen, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(64.dp))
                Spacer(Modifier.height(8.dp))
                Text("No matching profiles found.", color = TextSecondary, fontSize = 13.sp)
            }
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                items(clients) { client ->
                    val distance = viewModel.calculateDistanceToAgent(client.latitude, client.longitude)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = CardDark),
                        border = BorderStroke(1.dp, BorderGray),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(client.name, fontWeight = FontWeight.Bold, color = TextPrimary, fontSize = 15.sp)
                                Text(
                                    client.portfolio,
                                    color = PrimaryBlueLight,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 11.sp
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text("Account: ${client.accountNumber} • Phone: ${client.phoneNumber}", color = TextSecondary, fontSize = 12.sp)
                            Text("Site Address: ${client.address}", color = TextSecondary, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            
                            Divider(color = BorderGray, modifier = Modifier.padding(vertical = 8.dp))
                            
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column {
                                    Text("Simulated coordinates:", color = TextSecondary, fontSize = 10.sp)
                                    Text(
                                        String.format(Locale.US, "%.4f, %.4f", client.latitude, client.longitude),
                                        color = TextPrimary,
                                        fontSize = 11.sp,
                                        fontFamily = FontFamily.Monospace
                                    )
                                }
                                
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    IconButton(
                                        onClick = {
                                            // Trigger updating coordinates of client to current agent position + slight displacement
                                            val displacementLat = (Math.random() - 0.5) * 0.008
                                            val displacementLng = (Math.random() - 0.5) * 0.008
                                            viewModel.updateClientLocation(
                                                clientId = client.id,
                                                newLat = viewModel.agentLatitude.value + displacementLat,
                                                newLng = viewModel.agentLongitude.value + displacementLng
                                            )
                                            Toast.makeText(context, "Updated position to near active agent site!", Toast.LENGTH_SHORT).show()
                                        },
                                        modifier = Modifier.size(32.dp).background(BorderGray, CircleShape)
                                    ) {
                                        Icon(Icons.Default.PinDrop, contentDescription = "Update site coordinate GPS", tint = TextPrimary, modifier = Modifier.size(16.dp))
                                    }
                                    
                                    Button(
                                        onClick = { onLogVisit(client) },
                                        colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Text("Log visit", fontSize = 11.sp)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun RemindersScreenContent(viewModel: LoanRecoveryViewModel, clients: List<ClientProfile>) {
    val context = LocalContext.current
    var selectedClientReminder by remember { mutableStateOf<ClientProfile?>(null) }
    var reminderTextTemplate by remember { mutableStateOf("") }
    val unpaidClients = clients.filter { it.paymentStatus != "Paid" }

    LaunchedEffect(selectedClientReminder) {
        if (selectedClientReminder != null) {
            val c = selectedClientReminder!!
            val mapsLink = "https://maps.google.com/?q=${c.latitude},${c.longitude}"
            reminderTextTemplate = "DEBT RECOVERY ALERT: Dear ${c.name}, your portfolio account ${c.accountNumber} outstanding balance of $${String.format(Locale.US, "%,.2f", c.pendingAmount)} is past due. To prevent continuous default registration, clear payments immediately. Site link: $mapsLink"
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        Text("Payment Reminders Broadcaster", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text("Draft and export direct automated reminders to client channels.", color = TextSecondary, fontSize = 11.sp)

        Spacer(Modifier.height(8.dp))

        if (unpaidClients.isEmpty()) {
            Column(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(Icons.Default.CardGiftcard, contentDescription = null, tint = SafeGreen, modifier = Modifier.size(64.dp))
                Spacer(Modifier.height(8.dp))
                Text("All clients cleared! Outstanding queue size is zero.", color = TextSecondary, fontSize = 13.sp)
            }
        } else {
            Row(modifier = Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // Left client picker list
                LazyColumn(
                    modifier = Modifier
                        .weight(1.2f)
                        .fillMaxHeight(),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(unpaidClients) { client ->
                        val selected = selectedClientReminder?.id == client.id
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = if (selected) PrimaryBlue.copy(alpha = 0.22f) else CardDark
                            ),
                            border = BorderStroke(1.dp, if (selected) PrimaryBlue else BorderGray),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedClientReminder = client }
                        ) {
                            Column(Modifier.padding(8.dp)) {
                                Text(client.name, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(client.accountNumber, fontSize = 10.sp, color = TextSecondary)
                                    Text("$${String.format(Locale.US, "%,.0f", client.pendingAmount)}", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = AlertRed)
                                }
                                if (client.reminderSentCount > 0) {
                                    Text("Broadcast logs: ${client.reminderSentCount} sent", color = SafeGreen, fontSize = 9.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                // Right template/action builder list
                Column(
                    modifier = Modifier
                        .weight(1.8f)
                        .fillMaxHeight()
                        .background(CardDark, RoundedCornerShape(10.dp))
                        .padding(10.dp)
                ) {
                    if (selectedClientReminder == null) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.Center,
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(Icons.Default.Sms, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(36.dp))
                            Spacer(Modifier.height(6.dp))
                            Text("Select client on left to load template", color = TextSecondary, fontSize = 11.sp, textAlign = TextAlign.Center)
                        }
                    } else {
                        val selectedClient = selectedClientReminder!!
                        Text("Drafting for ${selectedClient.name}", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = TextPrimary)
                        Spacer(Modifier.height(4.dp))
                        
                        // Select presets
                        Text("Template Presets:", fontSize = 10.sp, color = TextSecondary)
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf("Mild", "Strict", "Legal").forEach { preset ->
                                Box(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(4.dp))
                                        .background(BorderGray)
                                        .clickable {
                                            val mapsUrl = "https://maps.google.com/?q=${selectedClient.latitude},${selectedClient.longitude}"
                                            reminderTextTemplate = when (preset) {
                                                "Mild" -> "Dear ${selectedClient.name}, your ${selectedClient.portfolio} payment of $${String.format(Locale.US, "%,.2f", selectedClient.pendingAmount)} is due. Kindly clear to ensure zero penalties."
                                                "Strict" -> "URGENT ACTION REQUIRED: Account ${selectedClient.accountNumber} has an overdue outstanding balance of $${String.format(Locale.US, "%,.2f", selectedClient.pendingAmount)}. Agent visit scheduled. Maps link: $mapsUrl"
                                                else -> "LEGAL ESCALATION: Final notices served to ${selectedClient.name} regarding default balance of $${String.format(Locale.US, "%,.2f", selectedClient.pendingAmount)}. Settle immediately."
                                            }
                                        }
                                        .padding(vertical = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(preset, color = TextPrimary, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        Spacer(Modifier.height(8.dp))

                        OutlinedTextField(
                            value = reminderTextTemplate,
                            onValueChange = { reminderTextTemplate = it },
                            textStyle = TextStyle(fontSize = 11.sp, color = TextPrimary),
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PrimaryBlue, unfocusedBorderColor = BorderGray),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(130.dp)
                        )

                        Spacer(Modifier.height(10.dp))

                        // Trigger action buttons
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Button(
                                onClick = {
                                    val clip = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clip.setPrimaryClip(ClipData.newPlainText("Recovery text template", reminderTextTemplate))
                                    viewModel.incrementReminderCount(selectedClient.id)
                                    Toast.makeText(context, "Copied template to clipboard", Toast.LENGTH_SHORT).show()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = BorderGray),
                                modifier = Modifier.weight(1f),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(2.dp))
                                Text("Copy Msg", fontSize = 9.sp)
                            }

                            Button(
                                onClick = {
                                    // Direct intent launching to communication applications
                                    val intent = Intent(Intent.ACTION_SENDTO).apply {
                                        data = Uri.parse("smsto:${selectedClient.phoneNumber}")
                                        putExtra("sms_body", reminderTextTemplate)
                                    }
                                    try {
                                        context.startActivity(intent)
                                        viewModel.incrementReminderCount(selectedClient.id)
                                    } catch (e: Exception) {
                                        Toast.makeText(context, "Standard SMS apps not found. Copied to Clipboard.", Toast.LENGTH_SHORT).show()
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                                modifier = Modifier.weight(1.5f),
                                contentPadding = PaddingValues(horizontal = 4.dp, vertical = 2.dp)
                            ) {
                                Icon(Icons.Default.ChatBubble, contentDescription = null, modifier = Modifier.size(14.dp))
                                Spacer(Modifier.width(2.dp))
                                Text("Send SMS", fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun SheetImporterScreenContent(viewModel: LoanRecoveryViewModel, selectedTab: String) {
    val context = LocalContext.current
    var textSheetInput by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        Text("Import Portfolio CSV spreadsheet", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text("Upload client portfolios securely. Insert comma separated values into the parser block below.", color = TextSecondary, fontSize = 11.sp)

        Spacer(Modifier.height(8.dp))

        Card(
            colors = CardDefaults.cardColors(containerColor = CardDark),
            border = BorderStroke(1.dp, BorderGray)
        ) {
            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    "Selected Portfolio Target: $selectedTab",
                    color = PrimaryBlueLight,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp
                )
                Text(
                    "Format required: Name, AccountRef, Phone, Address, [LoanAmt], [OutstandingAmt], [Latitude], [Longitude]",
                    color = TextSecondary,
                    fontSize = 10.sp
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        OutlinedTextField(
            value = textSheetInput,
            onValueChange = { textSheetInput = it },
            placeholder = {
                Text(
                    "Example entries:\n" +
                    "Rahul Verma, PL-99201, +919830192831, 89 Crescent Road, 45000, 15000\n" +
                    "Ananya Rao, PL-10294, +919812239401, 12 Park Line Block, 80000, 35000, 12.9640, 77.5840"
                )
            },
            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PrimaryBlue, unfocusedBorderColor = BorderGray),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag("csv_input_box")
        )

        Spacer(Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Button(
                onClick = {
                    val templateText = when (selectedTab) {
                        "Home Loan" -> "Ram Chandra, HL-10103, +919401293041, 10 Villa Colony Sarjapur, 5000000, 220000, 12.9691, 77.6103\nSeema Sen, HL-33041, +919502930128, Flat 5B Concord Towers, 3400000, 185000, 12.9810, 77.6040"
                        "Personal Loan" -> "John Miller, PL-44021, +919839481023, 72 Outer Ring Road Bellandur, 120000, 48000, 12.9515, 77.6015\nTariq Hussain, PL-77129, +919501392810, No 16 Masjid Gali Shivajinagar, 65000, 25000, 12.9785, 77.5855"
                        else -> "Amit Gowda, AL-99827, +919012391029, No 5 Cross Hebbal Flyover, 900000, 110000, 12.9915, 77.5910\nSarah Grace, AL-11029, +919810293405, Flat 2G Green Garden Lane, 1400000, 45000, 12.9420, 77.6231"
                    }
                    textSheetInput = templateText
                    Toast.makeText(context, "Mock sheet template loaded index!", Toast.LENGTH_SHORT).show()
                },
                colors = ButtonDefaults.buttonColors(containerColor = BorderGray),
                modifier = Modifier.weight(1.2f)
            ) {
                Icon(Icons.Default.FileCopy, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(Modifier.width(4.dp))
                Text("Mock Sheet", fontSize = 11.sp)
            }

            Button(
                onClick = {
                    viewModel.importCsvSheetData(textSheetInput)
                    textSheetInput = ""
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                modifier = Modifier.weight(1.8f).testTag("execute_import_trigger")
            ) {
                Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text("Process upload Parser", fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
fun UpgradeConfigScreenContent(
    viewModel: LoanRecoveryViewModel,
    chatMessages: List<com.example.data.ChatMessage>,
    isGeminiLoading: Boolean,
    activeSettings: Map<String, Boolean>
) {
    var userChatPrompt by remember { mutableStateOf("") }
    val listState = rememberScrollState()

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(12.dp)
    ) {
        Text("AI Settings Pilot & Companion", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 18.sp)
        Text("Propose structural settings upgrades dynamically (Live settings configure).", color = TextSecondary, fontSize = 11.sp)

        Spacer(Modifier.height(8.dp))

        // Dynamic Settings Frame (renders switches immediately added on-the-fly!)
        Card(
            colors = CardDefaults.cardColors(containerColor = CardDark),
            border = BorderStroke(1.2.dp, PrimaryBlue.copy(alpha = 0.5f)),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(Modifier.padding(10.dp)) {
                Text("Live Simulated Settings configurations:", color = TextPrimary, fontWeight = FontWeight.Bold, fontSize = 12.sp)
                Spacer(Modifier.height(6.dp))
                
                activeSettings.entries.forEach { entry ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            entry.key.replace("_", " ").replaceFirstChar { it.uppercase() },
                            color = TextPrimary,
                            fontSize = 11.sp
                        )
                        Switch(
                            checked = entry.value,
                            onCheckedChange = { viewModel.toggleSettingValue(entry.key) },
                            modifier = Modifier.scale(0.8f).testTag("setting_toggle_${entry.key}")
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(10.dp))

        // Chat logs holder
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .background(SlateDark, RoundedCornerShape(8.dp))
                .border(1.dp, BorderGray, RoundedCornerShape(8.dp))
                .padding(6.dp)
        ) {
            Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                chatMessages.forEach { msg ->
                    val isUsr = msg.isUser
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = if (isUsr) Arrangement.End else Arrangement.Start
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isUsr) PrimaryBlue else CardDark)
                                .padding(10.dp)
                                .widthIn(max = 240.dp)
                        ) {
                            Text(
                                text = msg.messageText,
                                color = TextPrimary,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
                
                if (isGeminiLoading) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp),
                        horizontalArrangement = Arrangement.Start
                    ) {
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(CardDark)
                                .padding(10.dp)
                        ) {
                            Text("Analyzing code upgrade pathways...", color = TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))

        // User Chat input controls
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = userChatPrompt,
                onValueChange = { userChatPrompt = it },
                placeholder = { Text("Ask to 'Enable Business Loans' or 'Auto SMS'...", fontSize = 11.sp) },
                colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = PrimaryBlue, unfocusedBorderColor = BorderGray),
                modifier = Modifier.weight(1f).testTag("chat_input_bar")
            )
            Button(
                onClick = {
                    if (userChatPrompt.isNotBlank()) {
                        viewModel.sendChatUpgradeMsg(userChatPrompt)
                        userChatPrompt = ""
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = PrimaryBlue),
                modifier = Modifier.testTag("chat_send_trigger")
            ) {
                Icon(Icons.Default.Send, contentDescription = "Submit settings proposal")
            }
        }
    }
}


