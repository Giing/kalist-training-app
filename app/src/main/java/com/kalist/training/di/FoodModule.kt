package com.kalist.training.di

import android.content.Context
import com.kalist.training.data.food.FoodLookup
import com.kalist.training.data.food.HttpFoodLookup
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object FoodModule {
    /** Open Food Facts asks apps to identify themselves with a User-Agent ("AppName/Version"). */
    @Provides
    @Singleton
    fun provideFoodLookup(@ApplicationContext context: Context): FoodLookup {
        val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull() ?: "dev"
        return HttpFoodLookup(userAgent = "Kalist/$version (Android)")
    }
}
