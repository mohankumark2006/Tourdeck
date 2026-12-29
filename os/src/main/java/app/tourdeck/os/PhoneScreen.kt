package app.tourdeck.os

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.ContactsContract.CommonDataKinds.Phone
import android.telecom.TelecomManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class Person(val name: String, val number: String)

private val needed = arrayOf(Manifest.permission.READ_CONTACTS, Manifest.permission.CALL_PHONE)

private fun Context.allowed(permission: String) =
    checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

private fun loadPeople(context: Context): List<Person> {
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
    var number by remember { mutableStateOf("") }
    var contactsAllowed by remember { mutableStateOf(context.allowed(needed[0])) }
    var callsAllowed by remember { mutableStateOf(context.allowed(needed[1])) }
    var people by remember { mutableStateOf(emptyList<Person>()) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        contactsAllowed = context.allowed(needed[0])
        callsAllowed = context.allowed(needed[1])
    }
    LaunchedEffect(contactsAllowed) {
        if (contactsAllowed) people = withContext(Dispatchers.IO) { loadPeople(context) }
    }
    fun call(to: String) {
        if (to.isBlank()) return
        if (!callsAllowed) return ask.launch(needed)
        context.getSystemService(TelecomManager::class.java).placeCall(Uri.fromParts("tel", to, null), null)
    }

    Row(modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.weight(1f).fillMaxHeight().background(Panel, RoundedCornerShape(24.dp))) {
            if (!contactsAllowed) {
                BigButton("Allow contacts and calls", Modifier.align(Alignment.Center)) { ask.launch(needed) }
            } else if (people.isEmpty()) {
                Text("No contacts with numbers", Modifier.align(Alignment.Center), Color.LightGray, fontSize = 18.sp)
            } else LazyColumn(contentPadding = PaddingValues(8.dp)) {
                items(people) { person ->
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                            .clickable { call(person.number) }.padding(16.dp)
                    ) {
                        Text(person.name, color = Color.White, fontSize = 20.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(person.number, color = Color.LightGray, fontSize = 16.sp)
                    }
                }
            }
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                number.ifEmpty { "Enter a number" }, Modifier.padding(8.dp),
                if (number.isEmpty()) Color.Gray else Color.White, fontSize = 26.sp, maxLines = 1,
                overflow = TextOverflow.StartEllipsis
            )
            listOf("123", "456", "789", "*0#").forEach { row ->
                Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { digit ->
                        BigButton("$digit", Modifier.weight(1f).fillMaxHeight()) { number += digit }
                    }
                }
            }
            Row(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                BigButton("Delete", Modifier.weight(1f).fillMaxHeight()) { number = number.dropLast(1) }
                Box(
                    Modifier.weight(2f).fillMaxHeight().clip(RoundedCornerShape(16.dp))
                        .background(Color(0xFF1E8E4E)).clickable { call(number) },
                    contentAlignment = Alignment.Center
                ) { Icon(painterResource(R.drawable.os_ic_phone), "Call", tint = Color.White) }
            }
        }
    }
}
