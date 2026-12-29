package app.tourdeck

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.inputmethod.InputMethodManager
import android.widget.CheckBox
import android.widget.EditText
import android.widget.ListView
import android.widget.TextView
import androidx.lifecycle.lifecycleScope
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import java.util.Locale
import kotlinx.coroutines.launch

/** Fuel stops, with the mileage and cost they work out to. */
class FuelActivity : TourScreen() {
    private val store by lazy { TourStore.get(this) }
    private var fills = emptyList<Fill>()
    private var maths = FuelMaths(emptyList())

    private val rows = RowAdapter<Fill>(this) { _, fill ->
        val mileage = maths.mileage[fill.id]
        getString(R.string.td_fill_row, litres(fill.litres), money(fill.cost, 0), day(fill.at)) to when {
            mileage != null -> getString(R.string.td_fill_mileage, fill.odometerKm, mileage)
            fill.full -> getString(R.string.td_fill_plain, fill.odometerKm)
            else -> getString(R.string.td_fill_part, fill.odometerKm)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.tourdeck_fuel)
        findViewById<View>(R.id.td_back).setOnClickListener { finish() }
        findViewById<View>(R.id.td_save).setOnClickListener { save() }
        findViewById<ListView>(R.id.td_fills).apply {
            adapter = rows
            setOnItemClickListener { _, _, position, _ -> confirmDelete(rows.items[position]) }
        }
        load()
    }

    private fun load() {
        lifecycleScope.launch {
            fills = store.fills()
            maths = FuelMaths(fills)
            rows.items = fills.reversed()
            val none = getString(R.string.td_no_value)
            text(R.id.td_mileage, maths.averageMileage?.let { getString(R.string.td_kmpl, it) } ?: none)
            text(R.id.td_cost_km, maths.costPerKm?.let { money(it, 2) } ?: none)
            text(R.id.td_spent, money(maths.spent, 0))
            findViewById<View>(R.id.td_fuel_hint).visibility =
                if (maths.averageMileage == null) View.VISIBLE else View.GONE
        }
    }

    private fun save() {
        val odometerField = findViewById<EditText>(R.id.td_odometer)
        val litresField = findViewById<EditText>(R.id.td_litres)
        val costField = findViewById<EditText>(R.id.td_cost)
        val odometer = odometerField.text.toString().toIntOrNull()
        val last = fills.lastOrNull()?.odometerKm ?: 0
        if (odometer == null || odometer <= last) {
            odometerField.error = if (last > 0) getString(R.string.td_odometer_error, last) else getString(R.string.td_number_error)
            odometerField.requestFocus()
            return
        }
        val litres = number(litresField) ?: return
        val cost = number(costField) ?: return
        val full = findViewById<CheckBox>(R.id.td_full)
        store.addFill(Fill(System.currentTimeMillis(), odometer, litres, cost, full.isChecked))
        for (field in listOf(odometerField, litresField, costField)) { field.text.clear(); field.clearFocus() }
        full.isChecked = true
        getSystemService(InputMethodManager::class.java).hideSoftInputFromWindow(odometerField.windowToken, 0)
        load()
    }

    private fun number(field: EditText): Double? {
        val value = field.text.toString().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }
        if (value == null) {
            field.error = getString(R.string.td_number_error)
            field.requestFocus()
        }
        return value
    }

    private fun confirmDelete(fill: Fill) {
        MaterialAlertDialogBuilder(this, R.style.DarkAlertDialog)
            .setTitle(getString(R.string.td_delete_fill_title, day(fill.at)))
            .setMessage(R.string.td_delete_message)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.td_delete) { _, _ -> store.deleteFill(fill.id); load() }
            .show()
    }

    private fun text(id: Int, value: String) { findViewById<TextView>(id).text = value }
    private fun litres(value: Double) = String.format(Locale.getDefault(), "%.2f", value).trimEnd('0').trimEnd('.', ',')
    private fun money(value: Double, places: Int) =
        getString(R.string.td_money, String.format(Locale.getDefault(), "%,.${places}f", value))

    companion object {
        fun intent(context: Context) = Intent(context, FuelActivity::class.java)
    }
}
