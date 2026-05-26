package com.example.viewmodel

import android.app.Application
import android.util.Log
import androidx.compose.runtime.mutableStateListOf
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.api.GeminiService
import com.example.data.*
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import org.json.JSONObject

class LoanRecoveryViewModel(application: Application) : AndroidViewModel(application) {
    private val TAG = "LoanRecoveryViewModel"
    private val database = AppDatabase.getDatabase(application)
    private val repository = ClientRepository(database.clientDao())

    // UI state states
    val allClients = repository.allClients
    val allVisits = repository.allVisits
    val chatMessages = repository.chatMessages

    // Current agent location (default center city coordinates e.g., Bangalore center)
    val agentLatitude = MutableStateFlow(12.9716)
    val agentLongitude = MutableStateFlow(77.5946)

    // Filtering controls
    val selectedPortfolioTab = MutableStateFlow("Home Loan") // "Home Loan", "Personal Loan", "Auto Loan"
    val searchQuery = MutableStateFlow("")
    val sortByDistance = MutableStateFlow(true)
    val routeOptimized = MutableStateFlow(true)

    // Chatbot settings
    val isGeminiLoading = MutableStateFlow(false)
    val activeSimulatedSettings = MutableStateFlow<Map<String, Boolean>>(
        mapOf(
            "auto_route_optimize" to true,
            "whatsapp_link_direct" to true,
            "portfolio_business" to false,
            "sms_auto_broadcast" to false,
            "high_precision_gps" to false,
            "battery_save_theme" to false
        )
    )

    // CSV input helper states
    val csvInputText = MutableStateFlow("")
    val importStatusMessage = MutableStateFlow<String?>(null)

    init {
        // Log initializing & seed sample initial data if database is empty to ensure gorgeous first-run
        viewModelScope.launch {
            allClients.first().let { currentList ->
                if (currentList.isEmpty()) {
                    seedInitialData()
                }
            }
            // Add a welcome chat message if empty
            chatMessages.first().let { msgs ->
                if (msgs.isEmpty()) {
                    repository.insertChatMessage(
                        ChatMessage(
                            messageText = "Hello Field Marshall! I am your recovery companion bot. Propose upgrade requests like 'Enable Business Loans' or 'Auto SMS alerts' and I will dynamically upgrade your active configuration panel!",
                            isUser = false
                        )
                    )
                }
            }
        }
    }

    // Haversine formula to calculate real-world distance
    fun calculateDistanceToAgent(clientLat: Double, clientLng: Double): Double {
        val agentLat = agentLatitude.value
        val agentLng = agentLongitude.value
        val r = 6371.0 // Earth radius in km
        val dLat = Math.toRadians(clientLat - agentLat)
        val dLon = Math.toRadians(clientLng - agentLng)
        val a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
                Math.cos(Math.toRadians(agentLat)) * Math.cos(Math.toRadians(clientLat)) *
                Math.sin(dLon / 2) * Math.sin(dLon / 2)
        val c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a))
        return r * c
    }

    // Dynamic filtering logic
    val filteredClientsStateFlow: StateFlow<List<ClientProfile>> = combine(
        allClients,
        selectedPortfolioTab,
        searchQuery,
        sortByDistance
    ) { clients, tab, query, sortByDist ->
        var list = clients.filter { 
            // Support portfolios based on dynamic settings too
            val isBusinessTabSupported = activeSimulatedSettings.value["portfolio_business"] == true
            if (tab == "Business Loan" && !isBusinessTabSupported) {
                false
            } else {
                it.portfolio == tab
            }
        }

        if (query.isNotEmpty()) {
            list = list.filter {
                it.name.contains(query, ignoreCase = true) ||
                it.accountNumber.contains(query, ignoreCase = true) ||
                it.address.contains(query, ignoreCase = true)
            }
        }

        if (sortByDist) {
            list = list.sortedBy { calculateDistanceToAgent(it.latitude, it.longitude) }
        }

        list
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    // Multi-portfolios tabs list
    fun getAvailablePortfolios(): List<String> {
        val list = mutableListOf("Home Loan", "Personal Loan", "Auto Loan")
        if (activeSimulatedSettings.value["portfolio_business"] == true) {
            list.add("Business Loan")
        }
        return list
    }

    // Add client with simulated gps center variations
    fun addNewClient(
        name: String,
        accountNumber: String,
        phoneNumber: String,
        address: String,
        portfolio: String,
        loanAmount: Double,
        pendingAmount: Double,
        paymentStatus: String,
        customLat: Double?,
        customLng: Double?
    ) {
        viewModelScope.launch {
            // If GPS location parameters are not given, let's randomize close to agent coordinates
            val finalLat = customLat ?: (agentLatitude.value + (Math.random() - 0.5) * 0.05)
            val finalLng = customLng ?: (agentLongitude.value + (Math.random() - 0.5) * 0.05)

            val newClient = ClientProfile(
                name = name,
                accountNumber = accountNumber,
                phoneNumber = phoneNumber,
                address = address,
                portfolio = portfolio,
                loanAmount = loanAmount,
                pendingAmount = pendingAmount,
                paidAmount = loanAmount - pendingAmount,
                paymentStatus = paymentStatus,
                latitude = finalLat,
                longitude = finalLng,
                nextVisitDate = "Tomorrow",
                remarks = "New profile added to queue"
            )
            repository.insertClient(newClient)
        }
    }

    // Edit/Update client location coordinates
    fun updateClientLocation(clientId: Int, newLat: Double, newLng: Double) {
        viewModelScope.launch {
            val client = repository.getClientById(clientId)
            if (client != null) {
                val updated = client.copy(
                    latitude = newLat,
                    longitude = newLng,
                    remarks = "Location coordinate updated manual"
                )
                repository.updateClient(updated)
            }
        }
    }

    // Record agent visit
    fun logVisit(clientId: Int, outcome: String, collectedAmount: Double, remarksStr: String) {
        viewModelScope.launch {
            val client = repository.getClientById(clientId) ?: return@launch
            
            // Log into visits database
            val visit = VisitLog(
                clientId = clientId,
                clientName = client.name,
                visitTimestamp = System.currentTimeMillis(),
                outcomeStatus = outcome,
                amountCollected = collectedAmount,
                remarks = remarksStr,
                visitLatitude = agentLatitude.value,
                visitLongitude = agentLongitude.value
            )
            repository.insertVisit(visit)

            // Update client parameters
            val updatedPaid = client.paidAmount + collectedAmount
            val updatedPending = maxOf(0.0, client.pendingAmount - collectedAmount)
            val updatedStatus = when {
                updatedPending <= 0.0 -> "Paid"
                client.paymentStatus == "Overdue" -> "Overdue"
                else -> "Pending"
            }

            val updatedClient = client.copy(
                paidAmount = updatedPaid,
                pendingAmount = updatedPending,
                paymentStatus = updatedStatus,
                lastVisitedAt = System.currentTimeMillis(),
                remarks = "Visit Recorded ($outcome). Collected $$collectedAmount. Remarks: $remarksStr"
            )
            repository.updateClient(updatedClient)
        }
    }

    // Parse and Import CSV sheet data of active tab
    fun importCsvSheetData(input: String) {
        viewModelScope.launch {
            if (input.trim().isEmpty()) {
                importStatusMessage.value = "Error: Input sheet is empty"
                return@launch
            }

            val currentTab = selectedPortfolioTab.value
            var loadedCount = 0
            var errorCount = 0

            val lines = input.split("\n")
            for (line in lines) {
                if (line.trim().isEmpty() || line.startsWith("#")) continue
                val parts = line.split(",").map { it.trim() }

                if (parts.size < 4) {
                    errorCount++
                    continue
                }

                try {
                    val name = parts[0]
                    val account = parts[1]
                    val phone = parts[2]
                    val address = parts[3]
                    
                    // optional values with robust fallback defaults
                    val loanVal = if (parts.size > 4) parts[4].toDoubleOrNull() ?: 50000.0 else 50000.0
                    val pendingVal = if (parts.size > 5) parts[5].toDoubleOrNull() ?: 25000.0 else 25000.0
                    val paidVal = if (parts.size > 6) parts[6].toDoubleOrNull() ?: (loanVal - pendingVal) else (loanVal - pendingVal)
                    
                    val mapOffsetLat = (Math.random() - 0.5) * 0.03
                    val mapOffsetLng = (Math.random() - 0.5) * 0.03
                    val latVal = if (parts.size > 7) parts[7].toDoubleOrNull() ?: (agentLatitude.value + mapOffsetLat) else (agentLatitude.value + mapOffsetLat)
                    val lngVal = if (parts.size > 8) parts[8].toDoubleOrNull() ?: (agentLongitude.value + mapOffsetLng) else (agentLongitude.value + mapOffsetLng)

                    val statusVal = when {
                        pendingVal <= 0 -> "Paid"
                        pendingVal > (loanVal * 0.6) -> "Overdue"
                        else -> "Pending"
                    }

                    val profile = ClientProfile(
                        name = name,
                        accountNumber = account,
                        phoneNumber = phone,
                        address = address,
                        portfolio = currentTab,
                        loanAmount = loanVal,
                        pendingAmount = pendingVal,
                        paidAmount = paidVal,
                        paymentStatus = statusVal,
                        latitude = latVal,
                        longitude = lngVal,
                        nextVisitDate = "As Scheduled"
                    )
                    repository.insertClient(profile)
                    loadedCount++
                } catch (e: Exception) {
                    errorCount++
                }
            }

            importStatusMessage.value = "Success: Imported $loadedCount profiles inside $currentTab. (Skipped $errorCount rows)"
        }
    }

    // Reset status message helper
    fun clearImportStatus() {
        importStatusMessage.value = null
    }

    // Increment client notification counter
    fun incrementReminderCount(clientId: Int) {
        viewModelScope.launch {
            val client = repository.getClientById(clientId)
            if (client != null) {
                repository.updateClient(client.copy(reminderSentCount = client.reminderSentCount + 1))
            }
        }
    }

    // Update dynamically simulated agent location (e.g. dragging a center pin, or tapping location trigger)
    fun setAgentPosition(lat: Double, lng: Double) {
        agentLatitude.value = lat
        agentLongitude.value = lng
    }

    // Toggle simulated settings manually
    fun toggleSettingValue(key: String) {
        val current = activeSimulatedSettings.value.toMutableMap()
        current[key] = !(current[key] ?: false)
        activeSimulatedSettings.value = current
    }

    // Send chat prompt for Dynamic app Upgrade
    fun sendChatUpgradeMsg(text: String) {
        if (text.trim().isEmpty()) return
        viewModelScope.launch {
            // Log user message
            repository.insertChatMessage(ChatMessage(messageText = text, isUser = true))
            isGeminiLoading.value = true

            // Send to Gemini
            val botResponse = GeminiService.getUpgradeResponse(text)
            
            // Log bot message
            val cleanMsg = parseAndApplyUpgradeSettings(botResponse)
            repository.insertChatMessage(ChatMessage(messageText = cleanMsg, isUser = false))
            isGeminiLoading.value = false
        }
    }

    // Parse the JSON blocks injected by Gemini or fallback and apply switches live
    private fun parseAndApplyUpgradeSettings(response: String): String {
        try {
            if (response.contains("---")) {
                val parts = response.split("---")
                val textPart = parts[0].trim()
                val jsonPart = parts.getOrNull(1)?.trim() ?: ""
                
                if (jsonPart.startsWith("{") && jsonPart.endsWith("}")) {
                    val root = JSONObject(jsonPart)
                    val settingsArray = root.optJSONArray("settings")
                    if (settingsArray != null) {
                        val currentMap = activeSimulatedSettings.value.toMutableMap()
                        for (i in 0 until settingsArray.length()) {
                            val setting = settingsArray.getJSONObject(i)
                            val key = setting.optString("key")
                            val label = setting.optString("label")
                            val value = setting.optBoolean("value", false)
                            
                            if (key.isNotEmpty()) {
                                currentMap[key] = value
                                Log.d(TAG, "Applied Setting upgrade: $key: $value ($label)")
                            }
                        }
                        activeSimulatedSettings.value = currentMap
                    }
                }
                return textPart
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed parsing JSON settings upgrade template", e)
        }
        return response
    }

    // Reset whole SQLite database and populate with freshly seeded records
    fun resetDatabase() {
        viewModelScope.launch {
            repository.clearDatabase()
            seedInitialData()
            repository.insertChatMessage(
                ChatMessage(
                    messageText = "Hello Field Marshall! I am your recovery companion bot. Propose upgrade requests like 'Enable Business Loans' or 'Auto SMS alerts' and I will dynamically upgrade your active configuration panel!",
                    isUser = false
                )
            )
        }
    }

    // Seeding premium recovery portfolios mock data
    private suspend fun seedInitialData() {
        Log.d(TAG, "Seeding initial client data portfolios...")
        
        // Setup coordinates centered near Bangalore MG Road with specific walking variations
        val seedClients = listOf(
            // HOME LOANS PORTFOLIO
            ClientProfile(
                name = "Suresh Pillai",
                accountNumber = "HL-8829102",
                phoneNumber = "+919845012354",
                address = "Flat 4A, Landmark Residency, Trinity Circle",
                portfolio = "Home Loan",
                loanAmount = 4500000.0,
                pendingAmount = 125000.0,
                paidAmount = 4375000.0,
                paymentStatus = "Pending",
                latitude = 12.9730,
                longitude = 77.6010,
                nextVisitDate = "Today - Morning",
                remarks = "Home visit required. Claims electronic clearance failed."
            ),
            ClientProfile(
                name = "Meenakshi Sharma",
                accountNumber = "HL-3301928",
                phoneNumber = "+919934208112",
                address = "No. 45, Cross Road, Cambridge Layout",
                portfolio = "Home Loan",
                loanAmount = 6200000.0,
                pendingAmount = 380000.0,
                paidAmount = 5820000.0,
                paymentStatus = "Overdue",
                latitude = 12.9698,
                longitude = 77.6154,
                nextVisitDate = "Tomorrow",
                remarks = "Defaulter since 3 billing periods. High priority check."
            ),
            ClientProfile(
                name = "Robert D'Souza",
                accountNumber = "HL-4420192",
                phoneNumber = "+918803459128",
                address = "St. Thomas Villa, Victoria Road",
                portfolio = "Home Loan",
                loanAmount = 3500000.0,
                pendingAmount = 0.0,
                paidAmount = 3500000.0,
                paymentStatus = "Paid",
                latitude = 12.9621,
                longitude = 77.6105,
                nextVisitDate = "Completed",
                remarks = "Full settlement completed. Certificate dispatch pending."
            ),

            // PERSONAL LOANS PORTFOLIO
            ClientProfile(
                name = "Aravind Swamy",
                accountNumber = "PL-4402129",
                phoneNumber = "+919102540192",
                address = "Flat C-2, Brigade Gateway, Malleshwaram",
                portfolio = "Personal Loan",
                loanAmount = 80000.0,
                pendingAmount = 35000.0,
                paidAmount = 45000.0,
                paymentStatus = "Pending",
                latitude = 12.9745,
                longitude = 77.5890,
                nextVisitDate = "Today - Noon",
                remarks = "Promised cash pick up today. Short on credit."
            ),
            ClientProfile(
                name = "Priyanjali Sen",
                accountNumber = "PL-9910291",
                phoneNumber = "+917012304918",
                address = "Shanthi Niwas, Richmond Road",
                portfolio = "Personal Loan",
                loanAmount = 150000.0,
                pendingAmount = 90000.0,
                paidAmount = 60000.0,
                paymentStatus = "Overdue",
                latitude = 12.9654,
                longitude = 77.5982,
                nextVisitDate = "Immediate Visit",
                remarks = "Unreachable on mobile. Site inspection mandatory."
            ),

            // AUTO LOANS PORTFOLIO
            ClientProfile(
                name = "Karthik Gowda",
                accountNumber = "AL-1102910",
                phoneNumber = "+919502930491",
                address = "Auto Hub Compound, Koramangala 5th Block",
                portfolio = "Auto Loan",
                loanAmount = 850000.0,
                pendingAmount = 45000.0,
                paidAmount = 805000.0,
                paymentStatus = "Pending",
                latitude = 12.9515,
                longitude = 77.6180,
                nextVisitDate = "Weekend Visit",
                remarks = "Repayments missed once. Out of town till Friday."
            ),
            ClientProfile(
                name = "Vikram Aditya",
                accountNumber = "AL-7710291",
                phoneNumber = "+919420102934",
                address = "Pinnacle Tower Apt, Domlur Layout",
                portfolio = "Auto Loan",
                loanAmount = 1400000.0,
                pendingAmount = 240000.0,
                paidAmount = 1160000.0,
                paymentStatus = "Overdue",
                latitude = 12.9590,
                longitude = 77.6250,
                nextVisitDate = "Immediate Visit",
                remarks = "Vehicle tracking activated. Call agent support before recovery."
            )
        )

        for (client in seedClients) {
            repository.insertClient(client)
        }
    }
}
