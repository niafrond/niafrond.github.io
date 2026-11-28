package fr.jardin.app
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class) @Config(qualifiers = "w411dp-h700dp")
class ExpA : UiTest() {
    private fun dlg(v: Int) {
        rule.setContent { MaterialTheme { var t by remember { mutableStateOf("") }
            AlertDialog(onDismissRequest = {}, confirmButton = {}, text = {
                Column(Modifier.fillMaxWidth()) {
                    Row {
                        OutlinedButton({}, Modifier.heightIn(min = 44.dp), contentPadding = PaddingValues(horizontal = 8.dp)) { Text("−10") }
                        when (v) {
                            0 -> OutlinedTextField(t, { t = it }, Modifier.weight(1f), label = { Text("Largeur") }, singleLine = true, suffix = { Text("cm") })
                            1 -> OutlinedTextField(t, { t = it }, Modifier.weight(1f), label = { Text("Largeur") }, singleLine = true)
                            2 -> OutlinedTextField(t, { t = it }, Modifier.weight(1f), singleLine = true, suffix = { Text("cm") })
                            else -> OutlinedTextField(t, { t = it }, Modifier.weight(1f), label = { Text("Largeur") }, suffix = { Text("cm") })
                        }
                        OutlinedButton({}, Modifier.heightIn(min = 44.dp), contentPadding = PaddingValues(horizontal = 8.dp)) { Text("+10") }
                    }
                }
            }) } }
        settle(); println("OK variante $v")
    }
    @Test fun v0() = dlg(0)
    @Test fun v1() = dlg(1)
    @Test fun v2() = dlg(2)
    @Test fun v3() = dlg(3)
}
