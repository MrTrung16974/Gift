package vn.personal.sochitieu.data

import android.content.Context
import androidx.room.AutoMigration
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [
        TransactionEntity::class, RawNotificationEntity::class, RejectedPairEntity::class, OwnAccountEntity::class,
        CategoryEntity::class, CategoryRuleEntity::class, BudgetEntity::class, AlertStateEntity::class,
        ReceiptEntity::class, BankSourceEntity::class, MonthlyBillEntity::class, BalanceCheckEntity::class, PlanGroupEntity::class,
        GoalEntity::class,
    ],
    version = 17,
    autoMigrations = [AutoMigration(from = 1, to = 2), AutoMigration(from = 2, to = 3), AutoMigration(from = 3, to = 4), AutoMigration(from = 4, to = 5), AutoMigration(from = 5, to = 6), AutoMigration(from = 6, to = 7), AutoMigration(from = 7, to = 8), AutoMigration(from = 8, to = 9), AutoMigration(from = 9, to = 10), AutoMigration(from = 10, to = 11), AutoMigration(from = 11, to = 12), AutoMigration(from = 12, to = 13), AutoMigration(from = 13, to = 14), AutoMigration(from = 14, to = 15), AutoMigration(from = 15, to = 16), AutoMigration(from = 16, to = 17)],
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun dao(): AppDao

    companion object {
        fun open(context: Context): AppDatabase {
            System.loadLibrary("sqlcipher")
            return Room.databaseBuilder(context, AppDatabase::class.java, "sochitieu.db")
                .openHelperFactory(SupportOpenHelperFactory(DatabaseKey.get(context)))
                .build()
        }
    }
}
