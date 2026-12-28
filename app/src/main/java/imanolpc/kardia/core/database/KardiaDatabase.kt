package imanolpc.kardia.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [DeckEntity::class, FlashcardEntity::class],
    version = 2,
    exportSchema = false
)
abstract class KardiaDatabase : RoomDatabase() {

    abstract fun deckDao(): DeckDao
    abstract fun flashcardDao(): FlashcardDao

    companion object {
        @Volatile
        private var INSTANCE: KardiaDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE flashcards ADD COLUMN cardType TEXT NOT NULL DEFAULT 'QA'")
                db.execSQL("ALTER TABLE flashcards ADD COLUMN optionsJson TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE flashcards ADD COLUMN topic TEXT NOT NULL DEFAULT ''")
            }
        }

        fun getInstance(context: Context): KardiaDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    KardiaDatabase::class.java,
                    "kardia_database.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}
