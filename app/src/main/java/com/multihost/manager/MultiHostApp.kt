package com.multihost.manager

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.multihost.manager.core.database.AppDatabase
import com.multihost.manager.data.repository.HostingRepositoryImpl
import com.multihost.manager.domain.repository.HostingRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.HiltAndroidApp
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@HiltAndroidApp
class MultiHostApp : Application()

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {
    @Provides
    @Singleton
    fun database(@ApplicationContext context: Context): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, "multihost.db").build()
}

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {
    @Binds
    abstract fun hostingRepository(impl: HostingRepositoryImpl): HostingRepository
}
