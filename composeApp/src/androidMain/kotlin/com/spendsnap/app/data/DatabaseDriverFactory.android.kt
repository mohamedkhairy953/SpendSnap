package com.spendsnap.app.data

import android.content.Context
import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.android.AndroidSqliteDriver
import com.spendsnap.app.db.SpendSnapDatabase

actual class DatabaseDriverFactory(private val context: Context) {
    actual fun createDriver(): SqlDriver {
        return AndroidSqliteDriver(
            schema = SpendSnapDatabase.Schema,
            context = context,
            name = "spendsnap.db"
        )
    }
}
