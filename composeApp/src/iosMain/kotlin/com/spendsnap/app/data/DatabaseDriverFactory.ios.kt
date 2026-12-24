package com.spendsnap.app.data

import app.cash.sqldelight.db.SqlDriver
import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.spendsnap.app.db.SpendSnapDatabase

actual class DatabaseDriverFactory {
    actual fun createDriver(): SqlDriver {
        return NativeSqliteDriver(
            schema = SpendSnapDatabase.Schema,
            name = "spendsnap.db"
        )
    }
}
