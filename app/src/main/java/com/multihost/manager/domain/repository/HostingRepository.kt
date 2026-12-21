package com.multihost.manager.domain.repository

import com.multihost.manager.domain.model.Activity
import com.multihost.manager.domain.model.HostingAccount
import com.multihost.manager.domain.model.Transfer
import com.multihost.manager.domain.model.Website
import kotlinx.coroutines.flow.Flow

interface HostingRepository {
    val accounts: Flow<List<HostingAccount>>
    val websiteCount: Flow<Int>
    val activities: Flow<List<Activity>>
    val recentTransfers: Flow<List<Transfer>>

    suspend fun account(id: Long): HostingAccount?
    suspend fun websites(accountId: Long): List<Website>
    suspend fun save(account: HostingAccount, password: String?, websites: List<Website>)
    suspend fun delete(id: Long)
}
