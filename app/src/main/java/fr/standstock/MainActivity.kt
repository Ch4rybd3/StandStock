package fr.standstock

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import fr.standstock.payment.SumUpGateway
import fr.standstock.ui.AppViewModel
import fr.standstock.ui.StandStockRoot
import fr.standstock.ui.theme.StandStockTheme

class MainActivity : ComponentActivity() {

    private val vm: AppViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            StandStockTheme {
                StandStockRoot(vm)
            }
        }
    }

    override fun onResume() {
        super.onResume()
        vm.refreshSumUpStatus()
    }

    // Le SDK SumUp renvoie ses résultats par l'API "startActivityForResult" classique.
    @Deprecated("Requis par le SDK SumUp")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        when (requestCode) {
            SumUpGateway.REQ_CHECKOUT ->
                vm.onCardPaymentResult(SumUpGateway.parseCheckoutResult(data))
            SumUpGateway.REQ_LOGIN, SumUpGateway.REQ_READER ->
                vm.refreshSumUpStatus(showLoginMessage = requestCode == SumUpGateway.REQ_LOGIN)
        }
    }
}
