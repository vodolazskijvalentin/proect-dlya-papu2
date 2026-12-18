package ru.tutor.schedule

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Entity
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "lessons")
data class Lesson(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val student: String,
    val start: Long,        // начало урока, epoch millis
    val durationMin: Int,   // длительность, минут
    val price: Int,         // цена урока, ₽
    val done: Boolean = false,
)

@Dao
interface LessonDao {
    @Insert
    suspend fun insertAll(lessons: List<Lesson>): List<Long>

    @Update
    suspend fun update(lesson: Lesson)

    @Delete
    suspend fun delete(lesson: Lesson)

    @Query("UPDATE lessons SET done = :done WHERE id = :id")
    suspend fun setDone(id: Long, done: Boolean)

    @Query("SELECT * FROM lessons WHERE start >= :from ORDER BY start")
    fun observeFrom(from: Long): Flow<List<Lesson>>

    @Query("SELECT * FROM lessons WHERE start >= :from AND start < :to ORDER BY start")
    fun observeRange(from: Long, to: Long): Flow<List<Lesson>>

    @Query("SELECT * FROM lessons WHERE start >= :from AND start < :to ORDER BY start")
    suspend fun getRange(from: Long, to: Long): List<Lesson>

    @Query("SELECT * FROM lessons WHERE start >= :from AND done = 0")
    suspend fun futureUndone(from: Long): List<Lesson>

    @Query("SELECT DISTINCT student FROM lessons ORDER BY student")
    fun observeStudents(): Flow<List<String>>

    @Query("SELECT price FROM lessons WHERE student = :student ORDER BY start DESC LIMIT 1")
    suspend fun lastPrice(student: String): Int?
}

@Database(entities = [Lesson::class], version = 1, exportSchema = false)
abstract class AppDb : RoomDatabase() {
    abstract fun dao(): LessonDao

    companion object {
        @Volatile
        private var instance: AppDb? = null

        fun get(context: Context): AppDb = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(
                context.applicationContext,
                AppDb::class.java,
                "tutor.db"
            ).build().also { instance = it }
        }
    }
}

object Prefs {
    private fun sp(c: Context) = c.getSharedPreferences("tutor", Context.MODE_PRIVATE)

    fun minutesBefore(c: Context): Int = sp(c).getInt("min_before", 30)
    fun eveningEnabled(c: Context): Boolean = sp(c).getBoolean("evening_on", true)
    fun eveningHour(c: Context): Int = sp(c).getInt("evening_hour", 21)
    fun lastPrice(c: Context): Int = sp(c).getInt("last_price", 1000)
    fun lastDuration(c: Context): Int = sp(c).getInt("last_duration", 60)

    fun saveSettings(c: Context, minutesBefore: Int, eveningOn: Boolean, eveningHour: Int) {
        sp(c).edit()
            .putInt("min_before", minutesBefore)
            .putBoolean("evening_on", eveningOn)
            .putInt("evening_hour", eveningHour)
            .apply()
    }

    fun saveLast(c: Context, price: Int, duration: Int) {
        sp(c).edit().putInt("last_price", price).putInt("last_duration", duration).apply()
    }
}
