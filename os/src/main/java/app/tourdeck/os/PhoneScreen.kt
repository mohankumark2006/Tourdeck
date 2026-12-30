package app.tourdeck.os

import android.Manifest
import android.content.Context
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.telecom.TelecomManager
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.tourdeck.os.design.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class Person(val name: String, val number: String)

private val needed = arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE)

/** Null when the permission was taken back in the meantime. */
private fun loadPeople(context: Context): List<Person>? = try {
    readPeople(context)
} catch (_: SecurityException) {
    null
}

private fun readPeople(context: Context): List<Person> {
    val people = LinkedHashMap<String, Person>()
    context.contentResolver.query(
        Phone.CONTENT_URI, arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER), null, null,
        "${Phone.STARRED} DESC, ${Phone.DISPLAY_NAME} COLLATE NOCASE"
    )?.use {
        while (it.moveToNext()) {
            val number = it.getString(1) ?: continue
            val name = it.getString(0) ?: number
            people.putIfAbsent(name + number.filter(Char::isDigit), Person(name, number))
        }
    }
    return people.values.toList()
}

@Composable
fun PhoneScreen(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    var number by rememberSaveable { mutableStateOf("") }
    var contactsAllowed by remember { mutableStateOf(Access.has(context, needed[0])) }
    var callsAllowed by remember { mutableStateOf(Access.has(context, needed[1])) }
    /** Null while they are being read. */
    var people by remember { mutableStateOf<List<Person>?>(null) }
    fun check() {
        contactsAllowed = Access.has(context, needed[0])
        callsAllowed = Access.has(context, needed[1])
    }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        Access.onAnswer(context, it)
        check()
    }
    // The user may come back from Android's settings.
    LifecycleResumeEffect(Unit) {
        check()
        onPauseOrDispose {}
    }
    val activity = LocalActivity.current
    fun ask(permission: String) {
        if (activity != null && Access.onlyInSettings(activity, permission)) Access.openSettings(context)
        else launcher.launch(arrayOf(permission))
    }
    LaunchedEffect(contactsAllowed) {
        if (contactsAllowed) people = withContext(Dispatchers.IO) { loadPeople(context) }.also { if (it == null) check() }
    }
    var question by rememberSaveable { mutableStateOf<CallQuestion?>(null) }
    val callLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        Access.onAnswer(context, it)
        CallHub.check()
    }
    fun askFor(which: CallQuestion) {
        val wanted = if (which == CallQuestion.Caller) arrayOf(AndroidCalls.CALLER) else arrayOf(AndroidCalls.STATE, AndroidCalls.ANSWER)
        if (activity != null && wanted.any { Access.onlyInSettings(activity, it) }) Access.openSettings(context)
        else callLauncher.launch(wanted)
    }
    fun call(to: String) {
        if (to.isBlank()) return
        if (!callsAllowed) return ask(needed[1])
        try {
            context.getSystemService(TelecomManager::class.java)?.placeCall(Uri.fromParts("tel", to, null), null)
        } catch (_: SecurityException) {
            check()
        }
    }

    val calls by CallHub.now.collectAsState()
    Box(modifier) {
        Row(Modifier.fillMaxSize().deckBehind(question != null), Arrangement.spacedBy(DeckSpace.M.u)) {
            Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(DeckSpace.S.u)) {
                CallSetup(calls, remember { AndroidCalls.canAskForCaller(context) }, onCalls = { question = CallQuestion.Calls }) {
                    question = CallQuestion.Caller
                }
                DeckCard(Modifier.weight(1f).fillMaxWidth()) {
                    val list = people
                    val middle = Modifier.align(Alignment.Center)
                    when {
                        !contactsAllowed -> DeckMessage(
                            "Contacts are not allowed", middle, "Needed to show them here. They stay on this phone.", R.drawable.os_ic_phone,
                            action = "Allow contacts"
                        ) { ask(needed[0]) }
                        list == null -> DeckMessage("Loading contacts", middle, loading = true)
                        list.isEmpty() -> DeckMessage("No contacts with numbers", middle, icon = R.drawable.os_ic_phone)
                        else -> Column(Modifier.padding(DeckSpace.M.u)) {
                            DeckSectionHeader("Contacts")
                            LazyColumn(verticalArrangement = Arrangement.spacedBy(DeckSpace.S.u)) {
                                items(list) { person -> DeckListRow(person.name, person.number, tapLabel = "Call") { call(person.number) } }
                            }
                        }
                    }
                }
            }
            Column(Modifier.weight(1f), Arrangement.spacedBy(DeckSpace.S.u)) {
                Text(
                    number.ifEmpty { "Enter a number" },
                    Modifier.padding(horizontal = DeckSpace.M.u, vertical = DeckSpace.S.u).semantics {
                        contentDescription = if (number.isEmpty()) "No number entered" else number.toList().joinToString(" ")
                    },
                    // The last digits are the ones being typed.
                    maxLines = 1, overflow = TextOverflow.StartEllipsis,
                    style = DeckType.Display.toTextStyle(if (number.isEmpty()) Deck.TextSoft else Deck.Text)
                )
                listOf("123", "456", "789", "*0#").forEach { row ->
                    Row(Modifier.weight(1f), Arrangement.spacedBy(DeckSpace.S.u)) {
                        row.forEach { digit -> DeckButton("$digit", Modifier.weight(1f).fillMaxHeight()) { number += digit } }
                    }
                }
                Row(Modifier.weight(1f), Arrangement.spacedBy(DeckSpace.S.u)) {
                    DeckButton("Delete", Modifier.weight(1f).fillMaxHeight(), enabled = number.isNotEmpty()) { number = number.dropLast(1) }
                    DeckButton(
                        "Call", Modifier.weight(2f).fillMaxHeight(), DeckKind.Call, R.drawable.os_ic_phone, number.isNotEmpty()
                    ) { call(number) }
                }
            }
        }
        question?.let { which ->
            CallQuestionDialog(which, onNo = { question = null }) {
                question = null
                askFor(which)
            }
        }
    }
}
