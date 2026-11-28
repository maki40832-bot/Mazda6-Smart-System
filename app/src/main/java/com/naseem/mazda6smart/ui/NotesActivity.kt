package com.naseem.mazda6smart.ui

import android.content.ActivityNotFoundException
import android.content.Intent
import android.os.Bundle
import android.provider.Settings
import android.text.format.DateFormat
import android.widget.LinearLayout
import android.widget.ListView
import com.naseem.mazda6smart.R
import com.naseem.mazda6smart.info.Note
import com.naseem.mazda6smart.info.NotesHub
import com.naseem.mazda6smart.media.MediaHelper
import java.util.Date

/** Notifications received from Infocar (driving warnings, trip info…), shown here and on the dashboard ticker. */
class NotesActivity : BaseActivity(), NotesHub.Listener {
    private lateinit var list: ListView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_split)
        setupHeader(R.string.menu_notes)
        val left = findViewById<LinearLayout>(R.id.panel_left)
        left.addSection(getString(R.string.notes_how))
        left.addNote(getString(R.string.notes_explain), R.color.mz_text, 15f)
        val access = left.addButton(getString(R.string.notes_grant)) {
            try { startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)) } catch (e: ActivityNotFoundException) { }
        }
        if (MediaHelper(this).hasSessionAccess()) access.setText(R.string.notes_granted)
        left.addButton(getString(R.string.notes_open_infocar), outline = true) {
            val i = packageManager.getInstalledApplications(0).firstOrNull { it.packageName.contains("infocar", true) }
                ?.let { packageManager.getLaunchIntentForPackage(it.packageName) }
            if (i != null) startActivity(i) else android.widget.Toast.makeText(this, R.string.notes_no_infocar, android.widget.Toast.LENGTH_SHORT).show()
        }
        left.addNote(getString(R.string.notes_obd_share), R.color.mz_warn, 13f)

        val right = findViewById<LinearLayout>(R.id.panel_right)
        right.addSection(getString(R.string.notes_received))
        list = ListView(this).apply { divider = null }
        right.addView(list, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f))
    }

    override fun onStart() { super.onStart(); NotesHub.observe(this, this) }
    override fun onStop() { NotesHub.remove(this); super.onStop() }

    override fun onNotes(notes: List<Note>) {
        val tf = DateFormat.getTimeFormat(this)
        val df = DateFormat.getMediumDateFormat(this)
        list.adapter = RowAdapter(this, if (notes.isEmpty()) listOf(Row(getString(R.string.notes_none), ""))
            else notes.map { Row(listOf(it.title, it.text).filter { s -> s.isNotBlank() }.joinToString(" — "),
                "${it.app} · ${df.format(Date(it.time))} ${tf.format(Date(it.time))}") })
    }
}
