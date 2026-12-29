package com.ricodessau.buchhaltung.ui

import android.content.Context
import android.widget.ArrayAdapter
import android.widget.Filter

/**
 * Auswahlliste, die immer alle Einträge zeigt. Ein AutoCompleteTextView filtert sonst nach dem
 * eingetragenen Text, etwa wenn Android die Seite wiederherstellt; dann bliebe nur der aktuelle Wert.
 */
class FixedListAdapter(context: Context, private val options: List<String>) :
    ArrayAdapter<String>(context, android.R.layout.simple_dropdown_item_1line, options) {

    private val showAll = object : Filter() {
        override fun performFiltering(constraint: CharSequence?) = FilterResults().apply {
            values = options
            count = options.size
        }

        override fun publishResults(constraint: CharSequence?, results: FilterResults?) = notifyDataSetChanged()
    }

    override fun getFilter(): Filter = showAll
}
