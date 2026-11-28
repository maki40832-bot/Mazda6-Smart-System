package com.naseem.mazda6smart.ui

import android.content.Context
import android.graphics.Typeface
import android.text.InputType
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ArrayAdapter
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.annotation.ColorRes
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.naseem.mazda6smart.R

fun Int.dp(ctx: Context): Int = (this * ctx.resources.displayMetrics.density).toInt()

private fun LinearLayout.color(@ColorRes c: Int) = ContextCompat.getColor(context, c)

/** "label ........ value" row; returns the value view. */
fun LinearLayout.addValueRow(label: String, value: String, big: Boolean = false): TextView {
    val ctx = context
    val row = LinearLayout(ctx).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        minimumHeight = (if (big) 60 else 44).dp(ctx)
    }
    row.addView(TextView(ctx).apply {
        text = label
        textSize = if (big) 18f else 16f
        setTextColor(color(R.color.mz_text_dim))
    }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
    val valueView = TextView(ctx).apply {
        text = value
        textSize = if (big) 28f else 18f
        setTextColor(color(R.color.mz_text))
        setTypeface(typeface, Typeface.BOLD)
        gravity = Gravity.END
    }
    row.addView(valueView, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    addView(row)
    addView(View(ctx).apply { setBackgroundColor(0xFF2A2A2A.toInt()) },
        LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 1))
    return valueView
}

fun LinearLayout.addSection(text: String): TextView = TextView(context).apply {
    this.text = text
    textSize = 18f
    setTextColor(color(R.color.mz_red_bright))
    setTypeface(typeface, Typeface.BOLD)
    setPadding(0, 14.dp(context), 0, 6.dp(context))
}.also { addView(it) }

fun LinearLayout.addNote(text: String, @ColorRes colorRes: Int = R.color.mz_text_dim, size: Float = 14f): TextView = TextView(context).apply {
    this.text = text
    textSize = size
    setTextColor(color(colorRes))
    setPadding(0, 6.dp(context), 0, 6.dp(context))
}.also { addView(it) }

fun LinearLayout.addButton(text: String, outline: Boolean = false, onClick: (View) -> Unit): MaterialButton {
    val b = LayoutInflater.from(context).inflate(
        if (outline) R.layout.view_button_outline else R.layout.view_button, this, false) as MaterialButton
    b.text = text
    b.setOnClickListener(onClick)
    addView(b)
    return b
}

fun LinearLayout.addInput(hint: String, type: Int = InputType.TYPE_CLASS_TEXT): EditText {
    val e = LayoutInflater.from(context).inflate(R.layout.view_input, this, false) as EditText
    e.hint = hint
    e.inputType = type
    addView(e)
    return e
}

const val NUMBER = InputType.TYPE_CLASS_NUMBER
const val DECIMAL = InputType.TYPE_CLASS_NUMBER or InputType.TYPE_NUMBER_FLAG_DECIMAL

data class Row(val title: String, val sub: String, @ColorRes val titleColor: Int = R.color.mz_text)

/** Two-line list rows (title + subtitle). */
class RowAdapter(context: Context, private val rows: List<Row>) : ArrayAdapter<Row>(context, R.layout.item_row, rows) {
    override fun getView(position: Int, convertView: View?, parent: ViewGroup): View {
        val v = convertView ?: LayoutInflater.from(context).inflate(R.layout.item_row, parent, false)
        val r = rows[position]
        v.findViewById<TextView>(R.id.row_title).apply {
            text = r.title
            setTextColor(ContextCompat.getColor(context, r.titleColor))
        }
        v.findViewById<TextView>(R.id.row_sub).apply {
            text = r.sub
            visibility = if (r.sub.isEmpty()) View.GONE else View.VISIBLE
        }
        return v
    }
}
