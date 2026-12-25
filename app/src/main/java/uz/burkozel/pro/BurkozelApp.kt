package uz.burkozel.pro

import android.app.Application
import android.content.Context
import androidx.room.Room
import uz.burkozel.pro.data.AppDatabase
import uz.burkozel.pro.data.Repository

/** Manual dependency container (no DI framework). */
class AppContainer(context: Context) {
    private val db: AppDatabase = Room.databaseBuilder(context.applicationContext, AppDatabase::class.java, "burkozel.db").build()
    val repo: Repository = Repository(db.dao())
}

class BurkozelApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
