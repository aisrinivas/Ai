package com.example.data

import android.content.Context
import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "clients")
data class ClientProfile(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val name: String,
    val accountNumber: String,
    val phoneNumber: String,
    val address: String,
    val portfolio: String, // "Home Loan", "Personal Loan", "Auto Loan"
    val loanAmount: Double,
    val pendingAmount: Double,
    val paidAmount: Double,
    val paymentStatus: String, // "Paid", "Pending", "Overdue"
    val latitude: Double,
    val longitude: Double,
    val lastVisitedAt: Long? = null,
    val nextVisitDate: String? = null,
    val remarks: String? = null,
    val reminderSentCount: Int = 0
)

@Entity(tableName = "visits")
data class VisitLog(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val clientId: Int,
    val clientName: String,
    val visitTimestamp: Long,
    val outcomeStatus: String, // "Collected", "Promise to Pay", "No Contact", "Refused"
    val amountCollected: Double,
    val remarks: String,
    val visitLatitude: Double,
    val visitLongitude: Double
)

@Entity(tableName = "chat_messages")
data class ChatMessage(
    @PrimaryKey(autoGenerate = true) val id: Int = 0,
    val messageText: String,
    val isUser: Boolean,
    val timestamp: Long = System.currentTimeMillis()
)

@Dao
interface ClientDao {
    @Query("SELECT * FROM clients ORDER BY name ASC")
    fun getAllClients(): Flow<List<ClientProfile>>

    @Query("SELECT * FROM clients WHERE id = :id LIMIT 1")
    suspend fun getClientById(id: Int): ClientProfile?

    @Query("SELECT * FROM clients WHERE portfolio = :portfolio ORDER BY name ASC")
    fun getClientsByPortfolio(portfolio: String): Flow<List<ClientProfile>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertClient(client: ClientProfile): Long

    @Update
    suspend fun updateClient(client: ClientProfile)

    @Delete
    suspend fun deleteClient(client: ClientProfile)

    @Query("SELECT * FROM visits ORDER BY visitTimestamp DESC")
    fun getAllVisits(): Flow<List<VisitLog>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertVisit(visit: VisitLog)

    @Query("SELECT * FROM chat_messages ORDER BY timestamp ASC")
    fun getChatMessages(): Flow<List<ChatMessage>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertChatMessage(message: ChatMessage)

    @Query("DELETE FROM clients")
    suspend fun deleteAllClients()

    @Query("DELETE FROM visits")
    suspend fun deleteAllVisits()

    @Query("DELETE FROM chat_messages")
    suspend fun deleteAllChatMessages()
}

@Database(
    entities = [ClientProfile::class, VisitLog::class, ChatMessage::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun clientDao(): ClientDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getDatabase(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "loan_recovery_db"
                )
                .fallbackToDestructiveMigration()
                .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

class ClientRepository(private val clientDao: ClientDao) {
    val allClients: Flow<List<ClientProfile>> = clientDao.getAllClients()
    val allVisits: Flow<List<VisitLog>> = clientDao.getAllVisits()
    val chatMessages: Flow<List<ChatMessage>> = clientDao.getChatMessages()

    fun getClientsByPortfolio(portfolio: String): Flow<List<ClientProfile>> {
        return clientDao.getClientsByPortfolio(portfolio)
    }

    suspend fun getClientById(id: Int): ClientProfile? {
        return clientDao.getClientById(id)
    }

    suspend fun insertClient(client: ClientProfile): Long {
        return clientDao.insertClient(client)
    }

    suspend fun updateClient(client: ClientProfile) {
        clientDao.updateClient(client)
    }

    suspend fun deleteClient(client: ClientProfile) {
        clientDao.deleteClient(client)
    }

    suspend fun insertVisit(visit: VisitLog) {
        clientDao.insertVisit(visit)
    }

    suspend fun insertChatMessage(message: ChatMessage) {
        clientDao.insertChatMessage(message)
    }

    suspend fun clearDatabase() {
        clientDao.deleteAllClients()
        clientDao.deleteAllVisits()
        clientDao.deleteAllChatMessages()
    }
}
