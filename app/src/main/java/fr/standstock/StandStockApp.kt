package fr.standstock

import android.app.Application
import fr.standstock.data.Prefs
import fr.standstock.data.Repository
import fr.standstock.payment.SumUpGateway

class StandStockApp : Application() {

    lateinit var repository: Repository
        private set
    lateinit var prefs: Prefs
        private set

    override fun onCreate() {
        super.onCreate()
        repository = Repository(this)
        prefs = Prefs(this)
        SumUpGateway.init(this)
    }
}
