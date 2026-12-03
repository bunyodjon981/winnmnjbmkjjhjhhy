package com.example

import android.app.Application
import com.example.data.AppDatabase
import com.example.data.ImageStorageHelper
import com.example.data.RuleRepository
import com.example.data.UserPreferencesRepository

class EkranTahlilApp : Application() {
    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val imageHelper: ImageStorageHelper by lazy { ImageStorageHelper(this) }
    val ruleRepository: RuleRepository by lazy { RuleRepository(database.screenRuleDao(), imageHelper) }
    val preferencesRepository: UserPreferencesRepository by lazy { UserPreferencesRepository(this) }
}
